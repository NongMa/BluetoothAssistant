package com.btassistant.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.btassistant.app.bluetooth.BluetoothRepository
import com.btassistant.app.data.AppSettings
import com.btassistant.app.data.SettingsStore
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch

class BluetoothViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = BluetoothRepository.get(application)
    private val store = SettingsStore.get(application)

    val settings = store.settings
    val permissionsGranted = repo.permissionsGranted
    val adapterEnabled = repo.adapterEnabled
    val bleSupported = repo.bleSupported
    val discoveryState = repo.discoveryState
    val bondedDevices = repo.bondedDevices
    val foundDevices = repo.foundDevices
    val connectedAddresses = repo.connectedAddresses
    val sppState = repo.sppState
    val sppDevice = repo.sppDevice
    val terminalEntries = repo.terminalEntries
    val bleScanState = repo.bleScanState
    val bleDevices = repo.bleDevices
    val bleState = repo.bleState
    val bleDevice = repo.bleDevice
    val bleServices = repo.bleServices
    val bleEvents = repo.bleEvents
    val logs = repo.logs

    private val _message = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val message: SharedFlow<String> = _message

    fun notify(text: String) {
        viewModelScope.launch { _message.emit(text) }
    }

    fun refresh() = repo.refreshState()

    fun updateSettings(transform: (AppSettings) -> AppSettings) = store.update(transform)

    fun startClassicDiscovery() {
        repo.startClassicDiscovery()?.let(::notify)
    }

    fun stopClassicDiscovery() = repo.stopClassicDiscovery()

    fun pairDevice(address: String) {
        repo.pairDevice(address)?.let(::notify)
    }

    fun connectSpp(address: String) = repo.connectSpp(address)

    fun disconnectSpp() = repo.disconnectSpp()

    fun sendSppText(input: String): String? = repo.sendSppText(input)

    fun clearTerminal() = repo.clearTerminal()

    fun startBleScan() {
        repo.startBleScan()?.let(::notify)
    }

    fun stopBleScan() = repo.stopBleScan()

    fun connectBle(address: String) = repo.connectBle(address)

    fun disconnectBle() = repo.disconnectBle()

    fun bleRead(serviceUuid: String, charUuid: String) = repo.bleRead(serviceUuid, charUuid)?.let(::notify)

    fun bleWrite(serviceUuid: String, charUuid: String, input: String, asHex: Boolean) =
        repo.bleWrite(serviceUuid, charUuid, input, asHex)?.let(::notify)

    fun bleSetNotify(serviceUuid: String, charUuid: String, enabled: Boolean, indicate: Boolean) =
        repo.bleSetNotify(serviceUuid, charUuid, enabled, indicate)?.let(::notify)

    fun bleReadRssi() = repo.bleReadRssi()?.let(::notify)

    fun bleRequestMtu(mtu: Int) = repo.bleRequestMtu(mtu)?.let(::notify)

    fun clearBleEvents() = repo.clearBleEvents()

    fun clearLogs() = repo.clearLogs()

    fun disconnectAll() = repo.disconnectAll()
}
