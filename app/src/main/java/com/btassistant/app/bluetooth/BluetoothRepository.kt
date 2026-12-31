package com.btassistant.app.bluetooth

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.core.content.ContextCompat
import com.btassistant.app.data.BleDevice
import com.btassistant.app.data.BleEvent
import com.btassistant.app.data.BleEventKind
import com.btassistant.app.data.ClassicDevice
import com.btassistant.app.data.ConnectionState
import com.btassistant.app.data.DiscoveryState
import com.btassistant.app.data.GattServiceInfo
import com.btassistant.app.data.LogEntry
import com.btassistant.app.data.LogLevel
import com.btassistant.app.data.SettingsStore
import com.btassistant.app.data.TerminalDirection
import com.btassistant.app.data.TerminalEntry
import com.btassistant.app.service.ConnectionForegroundService
import com.btassistant.app.util.formatMac
import com.btassistant.app.util.hasBluetoothPermissions
import com.btassistant.app.util.hasConnectPermission
import com.btassistant.app.util.hasScanPermission
import com.btassistant.app.util.isLocationEnabled
import com.btassistant.app.util.parseHex
import com.btassistant.app.util.toHexString
import com.btassistant.app.util.toSafeText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

/** Single source of truth for all Bluetooth state and operations. */
class BluetoothRepository private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val settingsStore = SettingsStore.get(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val idGen = AtomicLong(0)
    private fun nextId() = idGen.incrementAndGet()

    private val adapter: BluetoothAdapter? get() = resolveAdapter()

    private fun resolveAdapter(): BluetoothAdapter? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.getSystemService(appContext, BluetoothManager::class.java)?.adapter
        } else {
            @Suppress("DEPRECATION")
            BluetoothAdapter.getDefaultAdapter()
        }

    // --- Exposed state ---
    private val _permissionsGranted = MutableStateFlow(false)
    val permissionsGranted: StateFlow<Boolean> = _permissionsGranted.asStateFlow()

    private val _adapterEnabled = MutableStateFlow(false)
    val adapterEnabled: StateFlow<Boolean> = _adapterEnabled.asStateFlow()

    private val _bleSupported = MutableStateFlow(false)
    val bleSupported: StateFlow<Boolean> = _bleSupported.asStateFlow()

    private val _discoveryState = MutableStateFlow(DiscoveryState.IDLE)
    val discoveryState: StateFlow<DiscoveryState> = _discoveryState.asStateFlow()

    private val _bondedDevices = MutableStateFlow<List<ClassicDevice>>(emptyList())
    val bondedDevices: StateFlow<List<ClassicDevice>> = _bondedDevices.asStateFlow()

    private val _foundDevices = MutableStateFlow<List<ClassicDevice>>(emptyList())
    val foundDevices: StateFlow<List<ClassicDevice>> = _foundDevices.asStateFlow()

    /** Addresses that currently hold an active ACL link (system-level connection). */
    private val _connectedAddresses = MutableStateFlow<Set<String>>(emptySet())
    val connectedAddresses: StateFlow<Set<String>> = _connectedAddresses.asStateFlow()

    private val _sppState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val sppState: StateFlow<ConnectionState> = _sppState.asStateFlow()

    private val _sppDevice = MutableStateFlow<ClassicDevice?>(null)
    val sppDevice: StateFlow<ClassicDevice?> = _sppDevice.asStateFlow()

    private val _terminalEntries = MutableStateFlow<List<TerminalEntry>>(emptyList())
    val terminalEntries: StateFlow<List<TerminalEntry>> = _terminalEntries.asStateFlow()

    private val _bleScanState = MutableStateFlow(DiscoveryState.IDLE)
    val bleScanState: StateFlow<DiscoveryState> = _bleScanState.asStateFlow()

    private val _bleDevices = MutableStateFlow<List<BleDevice>>(emptyList())
    val bleDevices: StateFlow<List<BleDevice>> = _bleDevices.asStateFlow()

    private val _bleState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val bleState: StateFlow<ConnectionState> = _bleState.asStateFlow()

    private val _bleDevice = MutableStateFlow<BleDevice?>(null)
    val bleDevice: StateFlow<BleDevice?> = _bleDevice.asStateFlow()

    private val _bleServices = MutableStateFlow<List<GattServiceInfo>>(emptyList())
    val bleServices: StateFlow<List<GattServiceInfo>> = _bleServices.asStateFlow()

    private val _bleEvents = MutableStateFlow<List<BleEvent>>(emptyList())
    val bleEvents: StateFlow<List<BleEvent>> = _bleEvents.asStateFlow()

    private val _logs = MutableStateFlow<List<LogEntry>>(emptyList())
    val logs: StateFlow<List<LogEntry>> = _logs.asStateFlow()

    // --- Internal state ---
    private var sppConnection: SppConnection? = null
    private var bleConnection: BleConnection? = null
    private var bluetoothManager: BluetoothManager? = null
    private var manualSppDisconnect = false
    private var manualBleDisconnect = false
    private var sppRetryCount = 0
    private var bleRetryCount = 0
    private var autoStopBleJob: Job? = null

    private val foundMap = LinkedHashMap<String, ClassicDevice>()
    private val bleMap = LinkedHashMap<String, BleDevice>()

    companion object {
        @Volatile
        private var instance: BluetoothRepository? = null

        fun get(context: Context): BluetoothRepository =
            instance ?: synchronized(this) {
                instance ?: BluetoothRepository(context).also {
                    instance = it
                    it.refreshState()
                }
            }
    }

    private val bluetoothReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                    val enabled = state == BluetoothAdapter.STATE_ON
                    _adapterEnabled.value = enabled
                    addLog(
                        if (enabled) LogLevel.SUCCESS else LogLevel.WARN,
                        "适配器",
                        if (enabled) "蓝牙已开启" else "蓝牙已关闭",
                    )
                    if (!enabled) {
                        _discoveryState.value = DiscoveryState.IDLE
                        _bleScanState.value = DiscoveryState.IDLE
                        refreshBondedDevices()
                    }
                }

                BluetoothAdapter.ACTION_DISCOVERY_STARTED -> {
                    _discoveryState.value = DiscoveryState.SCANNING
                    foundMap.clear()
                    mergeBondedIntoFound()
                    _foundDevices.value = foundMap.values.toList()
                    addLog(LogLevel.INFO, "经典蓝牙", "开始搜索附近设备 (广播)")
                }

                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    _discoveryState.value = DiscoveryState.IDLE
                    addLog(LogLevel.INFO, "经典蓝牙", "搜索完成，共发现 ${foundMap.size} 台设备 (含已配对)")
                }

                BluetoothDevice.ACTION_FOUND -> {
                    val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                    if (device == null) return
                    if (!hasConnectPermission(appContext)) {
                        addLog(LogLevel.WARN, "经典蓝牙", "ACTION_FOUND 收到但缺少连接权限，跳过 ${device.address}")
                        return
                    }
                    val rssi = try {
                        intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE).toInt()
                    } catch (_: Exception) {
                        null
                    }
                    val btClass: BluetoothClass? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_CLASS, BluetoothClass::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_CLASS)
                    }
                    upsertFound(device, rssi, btClass?.deviceClass)
                    addLog(LogLevel.INFO, "经典蓝牙", "发现设备: ${device.displayNameSafe()} (${device.address})")
                }

                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                    val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                    val bondState = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR)
                    if (device != null && hasConnectPermission(appContext)) {
                        when (bondState) {
                            BluetoothDevice.BOND_BONDED ->
                                addLog(LogLevel.SUCCESS, "配对", "${device.displayNameSafe()} 配对成功")
                            BluetoothDevice.BOND_NONE ->
                                addLog(LogLevel.WARN, "配对", "${device.displayNameSafe()} 配对失败或已取消")
                        }
                    }
                    refreshBondedDevices()
                    if (device != null && hasConnectPermission(appContext)) {
                        upsertFound(device, foundMap[device.address]?.rssi, null)
                    }
                }

                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                    if (device != null && hasConnectPermission(appContext)) {
                        _connectedAddresses.value = _connectedAddresses.value + device.address
                        addLog(LogLevel.SUCCESS, "连接", "${device.displayNameSafe()} 链路已连接")
                    }
                }

                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                    if (device != null && hasConnectPermission(appContext)) {
                        _connectedAddresses.value = _connectedAddresses.value - device.address
                        addLog(LogLevel.INFO, "连接", "${device.displayNameSafe()} 链路已断开")
                    }
                }
            }
        }
    }

    init {
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        ContextCompat.registerReceiver(
            appContext,
            bluetoothReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED,
        )
        addLog(LogLevel.INFO, "初始化", "蓝牙助手已启动")
    }

    private fun BluetoothDevice.displayNameSafe(): String =
        try {
            name ?: formatMac(address)
        } catch (_: SecurityException) {
            formatMac(address)
        }

    /** Returns null when the device has not published its SDP UUID list. */
    private fun BluetoothDevice.sppSupport(): Boolean? = try {
        val uuids = uuids
        if (uuids.isNullOrEmpty()) null
        else uuids.any { it.uuid == SppConnection.SPP_UUID }
    } catch (_: Exception) {
        null
    }

    fun refreshState() {
        bluetoothManager = ContextCompat.getSystemService(appContext, BluetoothManager::class.java)
        val hasPerms = hasBluetoothPermissions(appContext)
        _permissionsGranted.value = hasPerms
        _adapterEnabled.value = adapter?.isEnabled == true
        val scannerAvailable = try {
            adapter?.bluetoothLeScanner != null
        } catch (_: SecurityException) {
            false
        }
        _bleSupported.value = appContext.packageManager.hasSystemFeature("android.hardware.bluetooth_le") &&
            scannerAvailable
        refreshBondedDevices()
        seedSystemConnections()
    }

    /** Queries A2DP / HFP / LE Audio profiles so already-connected devices are marked immediately. */
    private fun seedSystemConnections() {
        if (!hasConnectPermission(appContext)) {
            addLog(LogLevel.WARN, "连接", "缺少连接权限，跳过已连接设备探测")
            return
        }
        val activeAdapter = adapter ?: run {
            addLog(LogLevel.WARN, "连接", "蓝牙适配器不可用，跳过已连接设备探测")
            return
        }
        activeAdapter.getProfileProxy(appContext, a2dpListener, BluetoothProfile.A2DP)
        activeAdapter.getProfileProxy(appContext, headsetListener, BluetoothProfile.HEADSET)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activeAdapter.getProfileProxy(appContext, leAudioListener, BluetoothProfile.LE_AUDIO)
        }
    }

    private fun seedConnectedDevices(devices: List<BluetoothDevice>) {
        if (devices.isEmpty()) return
        _connectedAddresses.value = _connectedAddresses.value +
            devices.map { it.address }.toSet()
        addLog(
            LogLevel.INFO,
            "连接",
            "配置文件探测到已连接: ${devices.map { it.displayNameSafe() }.joinToString()}",
        )
    }

    private val a2dpListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (profile == BluetoothProfile.A2DP) {
                seedConnectedDevices(proxy.connectedDevices)
                adapter?.closeProfileProxy(profile, proxy)
            }
        }
        override fun onServiceDisconnected(profile: Int) {}
    }

    private val headsetListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (profile == BluetoothProfile.HEADSET) {
                seedConnectedDevices(proxy.connectedDevices)
                adapter?.closeProfileProxy(profile, proxy)
            }
        }
        override fun onServiceDisconnected(profile: Int) {}
    }

    private val leAudioListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (profile == BluetoothProfile.LE_AUDIO) {
                seedConnectedDevices(proxy.connectedDevices)
                adapter?.closeProfileProxy(profile, proxy)
            }
        }
        override fun onServiceDisconnected(profile: Int) {}
    }

    private fun refreshBondedDevices() {
        if (!hasConnectPermission(appContext)) {
            _bondedDevices.value = emptyList()
            return
        }
        val paired = try {
            adapter?.bondedDevices?.map { device ->
                ClassicDevice(
                    address = device.address,
                    name = try { device.name } catch (_: SecurityException) { null },
                    bondState = device.bondState,
                    deviceClass = device.bluetoothClass?.deviceClass,
                    type = device.type,
                    supportsSpp = device.sppSupport(),
                )
            } ?: emptyList()
        } catch (_: SecurityException) {
            emptyList()
        }
        _bondedDevices.value = paired.sortedBy { it.displayName }
    }

    private fun mergeBondedIntoFound() {
        _bondedDevices.value.forEach { device ->
            foundMap[device.address] = device
        }
    }

    private fun upsertFound(device: BluetoothDevice, rssi: Int?, deviceClass: Int?) {
        val existing = foundMap[device.address]
        val record = ClassicDevice(
            address = device.address,
            name = try { device.name } catch (_: SecurityException) { null },
            bondState = device.bondState,
            rssi = if (rssi == null || rssi == Short.MIN_VALUE.toInt()) existing?.rssi else rssi,
            deviceClass = deviceClass ?: existing?.deviceClass
                ?: try { device.bluetoothClass?.deviceClass } catch (_: Exception) { null },
            type = device.type,
            supportsSpp = device.sppSupport() ?: existing?.supportsSpp,
        )
        foundMap[device.address] = record
        _foundDevices.value = foundMap.values.toList()
    }

    // --- Classic Bluetooth discovery & pairing ---

    fun startClassicDiscovery(): String? {
        if (!hasBluetoothPermissions(appContext)) return "请先授予蓝牙权限"
        if (adapter?.isEnabled != true) return "请先开启蓝牙"
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && !isLocationEnabled(appContext)) {
            return "Android 11 及以下需要开启定位服务才能搜索蓝牙设备"
        }
        val active = adapter ?: return "设备不支持蓝牙"
        // Only cancel when a scan is actually running; cancelling right before starting
        // can make the stack reject the new discovery (async teardown race).
        if (_discoveryState.value == DiscoveryState.SCANNING) {
            try {
                active.cancelDiscovery()
            } catch (_: SecurityException) {
            }
        }
        refreshBondedDevices()
        mergeBondedIntoFound()
        _foundDevices.value = foundMap.values.toList()
        return try {
            if (active.startDiscovery()) {
                _discoveryState.value = DiscoveryState.SCANNING
                addLog(LogLevel.INFO, "经典蓝牙", "startDiscovery() 返回 true，开始搜索")
                null
            } else {
                // The Bluetooth stack can be in a transient state (e.g. still tearing
                // down a previous inquiry). Retry with escalating backoff before giving up.
                _discoveryState.value = DiscoveryState.SCANNING
                scope.launch {
                    val delays = longArrayOf(600L, 1500L, 3000L)
                    for (delayMs in delays) {
                        delay(delayMs)
                        val retried = try {
                            active.startDiscovery()
                        } catch (_: SecurityException) {
                            false
                        }
                        if (retried) {
                            addLog(LogLevel.INFO, "经典蓝牙", "重试后开始搜索附近设备")
                            return@launch
                        }
                    }
                    _discoveryState.value = DiscoveryState.IDLE
                    addLog(
                        LogLevel.ERROR,
                        "经典蓝牙",
                        "启动蓝牙搜索失败：蓝牙栈暂时不可用，请关闭蓝牙再重新开启后重试",
                    )
                }
                null
            }
        } catch (_: SecurityException) {
            "没有蓝牙扫描权限"
        }
    }

    fun stopClassicDiscovery() {
        if (_discoveryState.value == DiscoveryState.SCANNING) {
            try {
                adapter?.cancelDiscovery()
            } catch (_: SecurityException) {
            }
            _discoveryState.value = DiscoveryState.IDLE
        }
    }

    fun pairDevice(address: String): String? {
        if (!hasConnectPermission(appContext)) return "缺少蓝牙连接权限"
        val device = findBluetoothDevice(address) ?: return "找不到设备"
        return try {
            val ok = device.createBond()
            if (ok) {
                addLog(LogLevel.INFO, "配对", "正在与 ${device.displayNameSafe()} 配对…")
                null
            } else {
                "发起配对失败"
            }
        } catch (_: SecurityException) {
            "没有配对权限"
        }
    }

    private fun findBluetoothDevice(address: String): BluetoothDevice? {
        if (!hasConnectPermission(appContext)) return null
        return try {
            adapter?.getRemoteDevice(address)
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    // --- SPP connection ---

    fun connectSpp(address: String) {
        val device = findBluetoothDevice(address)
        if (device == null) {
            addLog(LogLevel.ERROR, "SPP", "找不到设备 $address 或缺少连接权限")
            return
        }
        if (_sppState.value == ConnectionState.CONNECTED && _sppDevice.value?.address == address) return
        val spp = device.sppSupport()
        if (spp == false) {
            val info = ClassicDevice(
                address = device.address,
                name = device.displayNameSafe(),
                bondState = device.bondState,
                deviceClass = try { device.bluetoothClass?.deviceClass } catch (_: Exception) { null },
                type = device.type,
                supportsSpp = false,
            )
            val message = "${info.displayName} 未提供 SPP 串口服务 (00001101)，仅支持音频/控制等协议，无法通过串口终端连接"
            _sppDevice.value = info
            _sppState.value = ConnectionState.ERROR
            addLog(LogLevel.ERROR, "SPP", message)
            addTerminal(TerminalDirection.SYSTEM, message)
            return
        }
        scope.launch {
            disconnectSppInternal(notify = false)
            stopBleScanInternal()
            try {
                adapter?.cancelDiscovery()
            } catch (_: SecurityException) {
            }
            manualSppDisconnect = false
            sppRetryCount = 0
            val info = ClassicDevice(
                address = device.address,
                name = device.displayNameSafe(),
                bondState = device.bondState,
                deviceClass = try { device.bluetoothClass?.deviceClass } catch (_: Exception) { null },
                type = device.type,
                supportsSpp = spp,
            )
            _sppDevice.value = info
            addTerminal(
                TerminalDirection.SYSTEM,
                "正在连接 ${info.displayName} (${formatMac(info.address)})…",
            )
            addLog(LogLevel.INFO, "SPP", "连接 ${info.displayName} (SPP 串口)")
            val connection = SppConnection(
                device = device,
                onData = { bytes -> handleSppData(bytes) },
                onStateChange = { state, message -> handleSppState(info, state, message) },
            )
            sppConnection = connection
            connection.connect()
        }
    }

    private fun handleSppData(bytes: ByteArray) {
        addTerminal(TerminalDirection.RECEIVED, bytes.toHexString(), bytes.toSafeText(), bytes.size)
    }

    private fun handleSppState(device: ClassicDevice, state: ConnectionState, message: String?) {
        _sppState.value = state
        when (state) {
            ConnectionState.CONNECTED -> {
                sppRetryCount = 0
                addTerminal(TerminalDirection.SYSTEM, "已连接到 ${device.displayName}")
                addLog(LogLevel.SUCCESS, "SPP", "已连接 ${device.displayName}")
                ConnectionForegroundService.start(appContext, device.displayName, "SPP")
            }
            ConnectionState.DISCONNECTED -> {
                sppConnection = null
                addLog(LogLevel.INFO, "SPP", message ?: "连接已断开")
                if (!manualSppDisconnect) addTerminal(TerminalDirection.SYSTEM, message ?: "连接已断开")
                syncForegroundService()
                maybeAutoReconnectSpp(device.address)
            }
            ConnectionState.ERROR -> {
                sppConnection = null
                val raw = message ?: "连接出错"
                val looksUnsupported = raw.contains("read failed", ignoreCase = true) ||
                    raw.contains("Service discovery failed", ignoreCase = true) ||
                    raw.contains("Connection refused", ignoreCase = true)
                val friendly = if (looksUnsupported) {
                    "${device.displayName} 无法建立 SPP 串口连接：通常是因为该设备不支持 SPP 串口服务 (00001101)，" +
                        "或设备未开机/未配对。耳机、音箱等音频设备不能用串口终端通信。($raw)"
                } else raw
                addLog(LogLevel.ERROR, "SPP", friendly)
                addTerminal(TerminalDirection.SYSTEM, friendly)
                syncForegroundService()
                if (!looksUnsupported) maybeAutoReconnectSpp(device.address)
            }
            ConnectionState.CONNECTING -> Unit
        }
    }

    private fun maybeAutoReconnectSpp(address: String) {
        if (manualSppDisconnect || !settingsStore.settings.value.autoReconnect) return
        if (sppRetryCount >= 3) return
        sppRetryCount++
        scope.launch {
            delay(2000L)
            if (_sppState.value == ConnectionState.DISCONNECTED || _sppState.value == ConnectionState.ERROR) {
                addLog(LogLevel.WARN, "SPP", "尝试自动重连 ($sppRetryCount/3)…")
                connectSpp(address)
            }
        }
    }

    fun sendSppText(input: String): String? {
        val settings = settingsStore.settings.value
        val payload = if (settings.hexSend) {
            try {
                input.parseHex()
            } catch (e: IllegalArgumentException) {
                return e.message
            }
        } else {
            (input + if (settings.appendCrlf) "\r\n" else "").toByteArray(Charsets.UTF_8)
        }
        return sendSppBytes(payload)
    }

    fun sendSppBytes(bytes: ByteArray): String? {
        val connection = sppConnection
        if (connection == null || _sppState.value != ConnectionState.CONNECTED) return "尚未建立 SPP 连接"
        val result = connection.send(bytes)
        return if (result.isSuccess) {
            addTerminal(TerminalDirection.SENT, bytes.toHexString(), bytes.toSafeText(), bytes.size)
            null
        } else {
            val msg = "发送失败：${result.exceptionOrNull()?.message}"
            addLog(LogLevel.ERROR, "SPP", msg)
            addTerminal(TerminalDirection.SYSTEM, msg)
            msg
        }
    }

    fun disconnectSpp() = disconnectSppInternal(notify = true)

    private fun disconnectSppInternal(notify: Boolean) {
        manualSppDisconnect = true
        sppRetryCount = 0
        sppConnection?.disconnect()
        sppConnection = null
        if (_sppState.value != ConnectionState.DISCONNECTED) {
            _sppState.value = ConnectionState.DISCONNECTED
        }
        if (notify) {
            addTerminal(TerminalDirection.SYSTEM, "已断开 SPP 连接")
            addLog(LogLevel.INFO, "SPP", "已主动断开连接")
        }
        syncForegroundService()
    }

    // --- BLE scanning ---

    fun startBleScan(): String? {
        if (!hasBluetoothPermissions(appContext)) return "请先授予蓝牙权限"
        if (adapter?.isEnabled != true) return "请先开启蓝牙"
        if (!_bleSupported.value) return "当前设备不支持 BLE"
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && !isLocationEnabled(appContext)) {
            return "Android 11 及以下需要开启定位服务才能扫描 BLE 设备"
        }
        if (!hasScanPermission(appContext)) return "没有 BLE 扫描权限"
        val scanner = try {
            adapter?.bluetoothLeScanner
        } catch (_: SecurityException) {
            return "没有 BLE 扫描权限"
        } ?: return "无法获取 BLE 扫描器"

        bleMap.clear()
        _bleDevices.value = emptyList()
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        return try {
            scanner.startScan(emptyList<ScanFilter>(), settings, bleScanCallback)
            _bleScanState.value = DiscoveryState.SCANNING
            addLog(LogLevel.INFO, "BLE", "开始扫描 BLE 设备")
            autoStopBleJob?.cancel()
            autoStopBleJob = scope.launch {
                delay(settingsStore.settings.value.bleScanDurationSec * 1000L)
                if (_bleScanState.value == DiscoveryState.SCANNING) {
                    stopBleScanInternal()
                    addLog(LogLevel.INFO, "BLE", "扫描超时已自动停止")
                }
            }
            null
        } catch (_: SecurityException) {
            "没有 BLE 扫描权限"
        }
    }

    fun stopBleScan() {
        stopBleScanInternal()
        addLog(LogLevel.INFO, "BLE", "已停止 BLE 扫描")
    }

    private fun stopBleScanInternal() {
        autoStopBleJob?.cancel()
        autoStopBleJob = null
        if (_bleScanState.value == DiscoveryState.SCANNING) {
            try {
                adapter?.bluetoothLeScanner?.stopScan(bleScanCallback)
            } catch (_: SecurityException) {
            }
            _bleScanState.value = DiscoveryState.IDLE
        }
    }

    private val bleScanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device: BluetoothDevice = result.device
            val name = try { device.name } catch (_: SecurityException) { null }
            val uuids = result.scanRecord?.serviceUuids?.map { it.uuid.toString().uppercase() }
                ?: emptyList()
            val entry = BleDevice(
                address = device.address,
                name = name,
                rssi = result.rssi,
                serviceUuids = uuids,
                lastSeenMs = System.currentTimeMillis(),
            )
            // Prefer the record with a name if one arrives later.
            val existing = bleMap[device.address]
            if (existing == null || (existing.name == null && entry.name != null) || entry.rssi > existing.rssi) {
                bleMap[device.address] = entry.copy(
                    name = entry.name ?: existing?.name,
                    serviceUuids = entry.serviceUuids.ifEmpty { existing?.serviceUuids ?: emptyList() },
                )
                _bleDevices.value = bleMap.values.toList()
            }
        }

        override fun onScanFailed(errorCode: Int) {
            _bleScanState.value = DiscoveryState.IDLE
            val reason = when (errorCode) {
                SCAN_FAILED_ALREADY_STARTED -> "扫描已在进行中"
                SCAN_FAILED_APPLICATION_REGISTRATION_FAILED -> "应用注册扫描失败"
                SCAN_FAILED_FEATURE_UNSUPPORTED -> "设备不支持该扫描模式"
                SCAN_FAILED_INTERNAL_ERROR -> "蓝牙内部错误"
                else -> "未知错误 ($errorCode)"
            }
            addLog(LogLevel.ERROR, "BLE", "扫描失败：$reason")
        }
    }

    // --- BLE GATT connection ---

    fun connectBle(address: String) {
        val device = findBluetoothDevice(address)
        if (device == null) {
            addLog(LogLevel.ERROR, "BLE", "找不到 BLE 设备 $address 或缺少连接权限")
            return
        }
        scope.launch {
            disconnectBleInternal(notify = false)
            stopBleScanInternal()
            manualBleDisconnect = false
            bleRetryCount = 0
            val info = bleMap[address] ?: BleDevice(address = device.address, name = device.displayNameSafe(), rssi = 0)
            _bleDevice.value = info
            addLog(LogLevel.INFO, "BLE", "连接 ${info.displayName} (${formatMac(info.address)})")
            addBleEvent(BleEventKind.SYSTEM, "正在连接 ${info.displayName}…")
            val connection = BleConnection(device, bleCallbacks)
            bleConnection = connection
            connection.connect(appContext)
        }
    }

    private val bleCallbacks = object : BleConnection.Callbacks {
        override fun onConnectionState(state: ConnectionState, message: String?) {
            _bleState.value = state
            val info = _bleDevice.value ?: return
            when (state) {
                ConnectionState.CONNECTED -> {
                    bleRetryCount = 0
                    addLog(LogLevel.SUCCESS, "BLE", "已连接 ${info.displayName}")
                    addBleEvent(BleEventKind.SYSTEM, "GATT 已连接，正在发现服务…")
                    ConnectionForegroundService.start(appContext, info.displayName, "BLE")
                }
                ConnectionState.DISCONNECTED -> {
                    bleConnection = null
                    _bleServices.value = emptyList()
                    addLog(LogLevel.INFO, "BLE", message ?: "BLE 连接已断开")
                    if (!manualBleDisconnect) addBleEvent(BleEventKind.SYSTEM, message ?: "BLE 连接已断开")
                    syncForegroundService()
                    maybeAutoReconnectBle(info.address)
                }
                ConnectionState.ERROR -> {
                    bleConnection = null
                    _bleServices.value = emptyList()
                    addLog(LogLevel.ERROR, "BLE", message ?: "BLE 连接出错")
                    addBleEvent(BleEventKind.SYSTEM, message ?: "BLE 连接出错")
                    syncForegroundService()
                }
                ConnectionState.CONNECTING -> Unit
            }
        }

        override fun onServicesDiscovered(services: List<GattServiceInfo>) {
            _bleServices.value = services
            val count = services.sumOf { it.characteristics.size }
            addLog(LogLevel.SUCCESS, "BLE", "发现 ${services.size} 个服务、$count 个特征")
            addBleEvent(BleEventKind.SYSTEM, "发现 ${services.size} 个服务、$count 个特征")
        }

        @Suppress("DEPRECATION")
        override fun onCharacteristicRead(ch: BluetoothGattCharacteristic, status: Int) {
            val value = ch.value ?: byteArrayOf()
            val uuid = ch.uuid.toString().uppercase()
            if (status == BluetoothGatt.GATT_SUCCESS) {
                addBleEvent(
                    BleEventKind.READ,
                    "读取 $uuid 成功 (${value.size} 字节)",
                    value.toHexString(),
                )
                addLog(LogLevel.INFO, "BLE", "读取 $uuid: ${value.toHexString()}")
            } else {
                addBleEvent(BleEventKind.READ, "读取 $uuid 失败 (状态 $status)")
                addLog(LogLevel.ERROR, "BLE", "读取特征 $uuid 失败 ($status)")
            }
        }

        @Suppress("DEPRECATION")
        override fun onCharacteristicWrite(ch: BluetoothGattCharacteristic, status: Int) {
            val uuid = ch.uuid.toString().uppercase()
            if (status == 0) {
                addBleEvent(BleEventKind.WRITE, "写入 $uuid 成功")
            } else {
                addBleEvent(BleEventKind.WRITE, "写入 $uuid 失败 (状态 $status)")
                addLog(LogLevel.ERROR, "BLE", "写入特征 $uuid 失败 ($status)")
            }
        }

        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(ch: BluetoothGattCharacteristic) {
            val value = ch.value ?: byteArrayOf()
            addBleEvent(
                BleEventKind.NOTIFY,
                "通知 ${ch.uuid.toString().uppercase()} (${value.size} 字节)",
                value.toHexString(),
            )
            addLog(LogLevel.INFO, "BLE", "收到通知 ${ch.uuid}: ${value.toHexString()}")
        }

        @Suppress("DEPRECATION")
        override fun onDescriptorRead(descriptor: BluetoothGattDescriptor, status: Int) {
            val value = descriptor.value ?: byteArrayOf()
            addBleEvent(
                BleEventKind.READ,
                "读取描述符 ${descriptor.uuid.toString().uppercase()} (状态 $status)",
                value.toHexString(),
            )
        }

        @Suppress("DEPRECATION")
        override fun onDescriptorWrite(descriptor: BluetoothGattDescriptor, status: Int) {
            val isCccd = descriptor.uuid == BleConnection.CCCD_UUID
            val message = if (isCccd) {
                val value = descriptor.value ?: byteArrayOf()
                if (status == 0 && value.contentEquals(BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE)) {
                    "已关闭通知/指示"
                } else if (status == 0) {
                    "已开启通知/指示"
                } else {
                    "设置通知失败 (状态 $status)"
                }
            } else {
                "写入描述符 ${descriptor.uuid} ${if (status == 0) "成功" else "失败 ($status)"}"
            }
            addBleEvent(BleEventKind.WRITE, message)
            if (status != 0) addLog(LogLevel.ERROR, "BLE", message)
        }

        override fun onRssiRead(rssi: Int, status: Int) {
            if (status == 0) {
                addBleEvent(BleEventKind.SYSTEM, "当前 RSSI: $rssi dBm")
                _bleDevice.value = _bleDevice.value?.copy(rssi = rssi)
            } else {
                addLog(LogLevel.ERROR, "BLE", "读取 RSSI 失败 ($status)")
            }
        }

        override fun onMtuChanged(mtu: Int, status: Int) {
            if (status == 0) {
                addBleEvent(BleEventKind.SYSTEM, "MTU 已协商为 $mtu")
                addLog(LogLevel.SUCCESS, "BLE", "MTU = $mtu")
            } else {
                addLog(LogLevel.ERROR, "BLE", "MTU 协商失败 ($status)")
            }
        }
    }

    private fun maybeAutoReconnectBle(address: String) {
        if (manualBleDisconnect || !settingsStore.settings.value.autoReconnect || bleRetryCount >= 3) return
        bleRetryCount++
        scope.launch {
            delay(2000L)
            if (_bleState.value == ConnectionState.DISCONNECTED) {
                addLog(LogLevel.WARN, "BLE", "尝试自动重连 ($bleRetryCount/3)…")
                connectBle(address)
            }
        }
    }

    fun bleRead(serviceUuid: String, charUuid: String): String? {
        val connection = bleConnection
        if (connection == null || _bleState.value != ConnectionState.CONNECTED) return "BLE 未连接"
        return if (connection.readCharacteristic(UUID.fromString(serviceUuid), UUID.fromString(charUuid))) {
            null
        } else {
            "读取请求失败（特征可能不可读）"
        }
    }

    fun bleWrite(serviceUuid: String, charUuid: String, input: String, asHex: Boolean): String? {
        val connection = bleConnection
        if (connection == null || _bleState.value != ConnectionState.CONNECTED) return "BLE 未连接"
        val bytes = if (asHex) {
            try {
                input.parseHex()
            } catch (e: IllegalArgumentException) {
                return e.message
            }
        } else {
            input.toByteArray(Charsets.UTF_8)
        }
        return if (connection.writeCharacteristic(UUID.fromString(serviceUuid), UUID.fromString(charUuid), bytes)) {
            addBleEvent(
                BleEventKind.WRITE,
                "写入 ${charUuid.uppercase()} (${bytes.size} 字节)",
                bytes.toHexString(),
            )
            null
        } else {
            "写入失败（特征可能不可写）"
        }
    }

    fun bleSetNotify(serviceUuid: String, charUuid: String, enabled: Boolean, indicate: Boolean): String? {
        val connection = bleConnection
        if (connection == null || _bleState.value != ConnectionState.CONNECTED) return "BLE 未连接"
        return if (connection.setNotification(
                UUID.fromString(serviceUuid),
                UUID.fromString(charUuid),
                enabled,
                indicate,
            )
        ) {
            null
        } else {
            "设置通知失败（缺少 CCCD 描述符）"
        }
    }

    fun bleReadRssi(): String? {
        val connection = bleConnection
        if (connection == null || _bleState.value != ConnectionState.CONNECTED) return "BLE 未连接"
        return if (connection.readRssi()) null else "读取 RSSI 失败"
    }

    fun bleRequestMtu(mtu: Int): String? {
        val connection = bleConnection
        if (connection == null || _bleState.value != ConnectionState.CONNECTED) return "BLE 未连接"
        return if (connection.requestMtu(mtu)) null else "请求 MTU 失败"
    }

    fun disconnectBle() = disconnectBleInternal(notify = true)

    private fun disconnectBleInternal(notify: Boolean) {
        manualBleDisconnect = true
        bleRetryCount = 0
        bleConnection?.disconnect()
        bleConnection = null
        _bleServices.value = emptyList()
        if (_bleState.value != ConnectionState.DISCONNECTED) {
            _bleState.value = ConnectionState.DISCONNECTED
        }
        if (notify) {
            addBleEvent(BleEventKind.SYSTEM, "已主动断开 BLE 连接")
            addLog(LogLevel.INFO, "BLE", "已主动断开 BLE 连接")
        }
        syncForegroundService()
    }

    fun disconnectAll() {
        disconnectSppInternal(notify = true)
        disconnectBleInternal(notify = false)
        stopBleScanInternal()
        stopClassicDiscovery()
        ConnectionForegroundService.stop(appContext)
        addLog(LogLevel.INFO, "系统", "所有连接与扫描已停止")
    }

    private fun syncForegroundService() {
        if (_sppState.value != ConnectionState.CONNECTED && _bleState.value != ConnectionState.CONNECTED) {
            ConnectionForegroundService.stop(appContext)
        }
    }

    // --- Data helpers ---

    private fun addTerminal(direction: TerminalDirection, content: String) {
        addTerminal(direction, "", content, content.length)
    }

    private fun addTerminal(direction: TerminalDirection, hex: String, text: String, length: Int) {
        _terminalEntries.value = (_terminalEntries.value + TerminalEntry(
            id = nextId(),
            timestamp = System.currentTimeMillis(),
            direction = direction,
            hex = hex,
            text = text,
            length = length,
        )).takeLast(500)
    }

    private fun addBleEvent(kind: BleEventKind, message: String, hex: String? = null) {
        _bleEvents.value = (_bleEvents.value + BleEvent(
            id = nextId(),
            timestamp = System.currentTimeMillis(),
            kind = kind,
            message = message,
            hex = hex,
        )).takeLast(300)
    }

    fun addLog(level: LogLevel, tag: String, message: String) {
        _logs.value = (_logs.value + LogEntry(
            id = nextId(),
            timestamp = System.currentTimeMillis(),
            level = level,
            tag = tag,
            message = message,
        )).takeLast(500)
    }

    fun clearTerminal() {
        _terminalEntries.value = emptyList()
        addLog(LogLevel.INFO, "终端", "已清空终端记录")
    }

    fun clearBleEvents() {
        _bleEvents.value = emptyList()
        addLog(LogLevel.INFO, "BLE", "已清空 BLE 事件")
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }
}
