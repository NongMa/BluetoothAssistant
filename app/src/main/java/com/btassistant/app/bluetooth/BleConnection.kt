package com.btassistant.app.bluetooth

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothProfile
import android.content.Context
import com.btassistant.app.data.ConnectionState
import com.btassistant.app.data.GattCharacteristicInfo
import com.btassistant.app.data.GattServiceInfo
import java.util.UUID

/** BLE GATT client wrapper. */
class BleConnection(
    private val device: BluetoothDevice,
    private val callbacks: Callbacks,
) {
    interface Callbacks {
        fun onConnectionState(state: ConnectionState, message: String?)
        fun onServicesDiscovered(services: List<GattServiceInfo>)
        fun onCharacteristicRead(characteristic: BluetoothGattCharacteristic, status: Int)
        fun onCharacteristicWrite(characteristic: BluetoothGattCharacteristic, status: Int)
        fun onCharacteristicChanged(characteristic: BluetoothGattCharacteristic)
        fun onDescriptorRead(descriptor: BluetoothGattDescriptor, status: Int)
        fun onDescriptorWrite(descriptor: BluetoothGattDescriptor, status: Int)
        fun onRssiRead(rssi: Int, status: Int)
        fun onMtuChanged(mtu: Int, status: Int)
    }

    companion object {
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805F9B34FB")
    }

    private var gatt: BluetoothGatt? = null
    val address: String get() = device.address

    @Suppress("MissingPermission")
    fun connect(context: Context): Boolean = try {
        callbacks.onConnectionState(ConnectionState.CONNECTING, null)
        gatt = device.connectGatt(context.applicationContext, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        true
    } catch (e: SecurityException) {
        callbacks.onConnectionState(ConnectionState.ERROR, "没有蓝牙连接权限 (${e.message})")
        false
    }

    private val gattCallback = object : BluetoothGattCallback() {

        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    if (status == BluetoothGatt.GATT_SUCCESS) {
                        callbacks.onConnectionState(ConnectionState.CONNECTED, null)
                        gatt.discoverServices()
                    } else {
                        callbacks.onConnectionState(
                            ConnectionState.ERROR,
                            "连接失败，状态码 $status",
                        )
                        gatt.close()
                    }
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    val message = if (status == BluetoothGatt.GATT_SUCCESS) "BLE 连接已断开" else "BLE 异常断开 ($status)"
                    callbacks.onConnectionState(ConnectionState.DISCONNECTED, message)
                    gatt.close()
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                callbacks.onConnectionState(ConnectionState.ERROR, "服务发现失败 ($status)")
                return
            }
            val services = gatt.services.map { service ->
                GattServiceInfo(
                    uuid = service.uuid.toString().uppercase(),
                    characteristics = service.characteristics.map { ch ->
                        GattCharacteristicInfo(
                            uuid = ch.uuid.toString().uppercase(),
                            properties = ch.properties,
                            descriptors = ch.descriptors.map { it.uuid.toString().uppercase() },
                        )
                    },
                )
            }
            callbacks.onServicesDiscovered(services)
        }

        @Suppress("DEPRECATION")
        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            callbacks.onCharacteristicRead(characteristic, status)
        }

        @Suppress("DEPRECATION")
        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            callbacks.onCharacteristicWrite(characteristic, status)
        }

        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
        ) {
            callbacks.onCharacteristicChanged(characteristic)
        }

        @Suppress("DEPRECATION")
        override fun onDescriptorRead(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int,
        ) {
            callbacks.onDescriptorRead(descriptor, status)
        }

        @Suppress("DEPRECATION")
        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int,
        ) {
            callbacks.onDescriptorWrite(descriptor, status)
        }

        override fun onReadRemoteRssi(gatt: BluetoothGatt, rssi: Int, status: Int) {
            callbacks.onRssiRead(rssi, status)
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            callbacks.onMtuChanged(mtu, status)
        }
    }

    @Suppress("DEPRECATION")
    private fun findCharacteristic(serviceUuid: UUID, characteristicUuid: UUID): BluetoothGattCharacteristic? =
        gatt?.getService(serviceUuid)?.getCharacteristic(characteristicUuid)

    @Suppress("DEPRECATION")
    fun readCharacteristic(serviceUuid: UUID, characteristicUuid: UUID): Boolean {
        val ch = findCharacteristic(serviceUuid, characteristicUuid) ?: return false
        return gatt?.readCharacteristic(ch) == true
    }

    @Suppress("DEPRECATION")
    fun writeCharacteristic(serviceUuid: UUID, characteristicUuid: UUID, value: ByteArray): Boolean {
        val ch = findCharacteristic(serviceUuid, characteristicUuid) ?: return false
        ch.value = value
        ch.writeType = when {
            ch.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0 ->
                BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            ch.properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0 ->
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            else -> return false
        }
        return gatt?.writeCharacteristic(ch) == true
    }

    @Suppress("DEPRECATION")
    fun setNotification(
        serviceUuid: UUID,
        characteristicUuid: UUID,
        enabled: Boolean,
        useIndication: Boolean = false,
    ): Boolean {
        val activeGatt = gatt ?: return false
        val ch = findCharacteristic(serviceUuid, characteristicUuid) ?: return false
        if (!activeGatt.setCharacteristicNotification(ch, enabled)) return false
        val descriptor = ch.getDescriptor(CCCD_UUID) ?: return false
        descriptor.value = when {
            !enabled -> BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE
            useIndication -> BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
            else -> BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        }
        return activeGatt.writeDescriptor(descriptor)
    }

    fun readRssi(): Boolean = gatt?.readRemoteRssi() == true

    fun requestMtu(mtu: Int): Boolean =
        gatt != null && gatt?.requestMtu(mtu) == true

    fun disconnect() {
        val active = gatt
        gatt = null
        active?.disconnect()
        active?.close()
    }
}
