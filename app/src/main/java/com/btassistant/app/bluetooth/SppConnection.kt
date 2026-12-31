package com.btassistant.app.bluetooth

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import com.btassistant.app.data.ConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.IOException
import java.util.UUID

/** Classic Bluetooth Serial Port Profile (RFCOMM) connection. */
class SppConnection(
    private val device: BluetoothDevice,
    private val onData: (ByteArray) -> Unit,
    private val onStateChange: (ConnectionState, String?) -> Unit,
) {
    companion object {
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeLock = Any()
    private var socket: BluetoothSocket? = null
    private var readJob: Job? = null
    @Volatile private var running = false

    val address: String get() = device.address

    suspend fun connect() = withContext(Dispatchers.IO) {
        if (running) return@withContext
        onStateChange(ConnectionState.CONNECTING, null)
        var created: BluetoothSocket? = null
        try {
            created = device.createRfcommSocketToServiceRecord(SPP_UUID)
            socket = created
            created.connect()
            running = true
            onStateChange(ConnectionState.CONNECTED, null)
            readJob = scope.launch(Dispatchers.IO) { readLoop(created) }
        } catch (e: SecurityException) {
            closeQuietly(created)
            onStateChange(ConnectionState.ERROR, "没有蓝牙连接权限 (${e.message})")
        } catch (e: IOException) {
            closeQuietly(created)
            onStateChange(
                ConnectionState.ERROR,
                "连接失败：请确认设备已配对且支持 SPP 串口服务 (${e.message})",
            )
        }
    }

    private fun readLoop(activeSocket: BluetoothSocket) {
        val buffer = ByteArray(4096)
        try {
            val input = activeSocket.inputStream
            while (running && scope.isActive) {
                val count = input.read(buffer)
                if (count > 0) {
                    onData(buffer.copyOfRange(0, count))
                } else if (count < 0) {
                    break
                }
            }
            if (running) {
                running = false
                onStateChange(ConnectionState.DISCONNECTED, "远端设备已断开连接")
            }
        } catch (e: IOException) {
            if (running) {
                running = false
                onStateChange(ConnectionState.ERROR, "读取失败：${e.message}")
            }
        } finally {
            closeQuietly(activeSocket)
            socket = null
        }
    }

    fun send(data: ByteArray): Result<Unit> = synchronized(writeLock) {
        val active = socket
        if (!running || active == null) {
            return@synchronized Result.failure(IllegalStateException("尚未建立 SPP 连接"))
        }
        return try {
            val output = active.outputStream
            output.write(data)
            output.flush()
            Result.success(Unit)
        } catch (e: IOException) {
            Result.failure(e)
        }
    }

    fun disconnect() {
        running = false
        readJob?.cancel()
        readJob = null
        closeQuietly(socket)
        socket = null
        scope.cancel()
        onStateChange(ConnectionState.DISCONNECTED, "已主动断开 SPP 连接")
    }

    private fun closeQuietly(closeable: Closeable?) {
        try {
            closeable?.close()
        } catch (_: IOException) {
        }
    }
}
