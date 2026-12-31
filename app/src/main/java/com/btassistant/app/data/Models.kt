package com.btassistant.app.data

import android.bluetooth.BluetoothDevice

enum class ConnectionState { DISCONNECTED, CONNECTING, CONNECTED, ERROR }

enum class DiscoveryState { IDLE, SCANNING }

enum class TerminalDirection { SENT, RECEIVED, SYSTEM }

enum class LogLevel { INFO, SUCCESS, WARN, ERROR }

enum class BleEventKind { READ, WRITE, NOTIFY, SYSTEM }

data class ClassicDevice(
    val address: String,
    val name: String?,
    val bondState: Int,
    val rssi: Int? = null,
    val deviceClass: Int? = null,
    val type: Int = BluetoothDevice.DEVICE_TYPE_UNKNOWN,
    /** null when the device has not published its SDP UUID list yet. */
    val supportsSpp: Boolean? = null,
) {
    val displayName: String get() = name?.takeIf { it.isNotBlank() } ?: "未知设备"
}

data class BleDevice(
    val address: String,
    val name: String?,
    val rssi: Int,
    val serviceUuids: List<String> = emptyList(),
    val lastSeenMs: Long = System.currentTimeMillis(),
) {
    val displayName: String get() = name?.takeIf { it.isNotBlank() } ?: "未知 BLE 设备"
}

data class TerminalEntry(
    val id: Long,
    val timestamp: Long,
    val direction: TerminalDirection,
    val hex: String,
    val text: String,
    val length: Int,
)

data class LogEntry(
    val id: Long,
    val timestamp: Long,
    val level: LogLevel,
    val tag: String,
    val message: String,
)

data class GattCharacteristicInfo(
    val uuid: String,
    val properties: Int,
    val descriptors: List<String>,
) {
    val canRead: Boolean get() = properties and 0x02 != 0
    val canWrite: Boolean get() = properties and 0x08 != 0
    val canWriteNoResponse: Boolean get() = properties and 0x04 != 0
    val canNotify: Boolean get() = properties and 0x10 != 0
    val canIndicate: Boolean get() = properties and 0x20 != 0
}

data class GattServiceInfo(
    val uuid: String,
    val characteristics: List<GattCharacteristicInfo>,
)

data class BleEvent(
    val id: Long,
    val timestamp: Long,
    val kind: BleEventKind,
    val message: String,
    val hex: String? = null,
)
