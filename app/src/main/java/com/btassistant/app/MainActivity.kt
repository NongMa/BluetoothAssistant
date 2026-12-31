package com.btassistant.app

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.view.WindowCompat
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Bluetooth
import top.yukonga.miuix.kmp.icon.symbol.BluetoothConnected
import top.yukonga.miuix.kmp.icon.symbol.File
import top.yukonga.miuix.kmp.icon.symbol.GameConsole

import top.yukonga.miuix.kmp.icon.symbol.BluetoothSignal
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.btassistant.app.data.ClassicDevice
import com.btassistant.app.ui.BluetoothViewModel
import com.btassistant.app.ui.components.StatusBanner
import com.btassistant.app.ui.screens.BleScreen
import com.btassistant.app.ui.screens.DevicesScreen
import com.btassistant.app.ui.screens.LogsScreen
import com.btassistant.app.ui.screens.SettingsScreen
import com.btassistant.app.ui.screens.TerminalScreen
import com.btassistant.app.ui.theme.BluetoothAssistantTheme
import com.btassistant.app.util.describeBondState
import com.btassistant.app.util.describeDeviceClass
import com.btassistant.app.util.formatMac
import com.btassistant.app.util.hasBluetoothPermissions
import com.btassistant.app.util.hasNotificationPermission
import com.btassistant.app.util.requiredBluetoothPermissions
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: BluetoothViewModel = viewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()
            BluetoothAssistantTheme(darkTheme = settings.darkTheme) {
                BluetoothAssistantApp(vm)
            }
        }
    }
}

private data class TabItem(val title: String, val icon: ImageVector)

private val tabs = listOf(
    TabItem("设备", MiuixIcons.Symbol.Bluetooth.toImageVector()),
    TabItem("终端", MiuixIcons.Symbol.GameConsole.toImageVector()),
    TabItem("BLE", MiuixIcons.Symbol.BluetoothSignal.toImageVector()),
    TabItem("日志", MiuixIcons.Symbol.File.toImageVector()),
    TabItem("设置", MiuixIcons.Symbol.Settings.toImageVector()),
)

@Composable
private fun BluetoothAssistantApp(vm: BluetoothViewModel) {
    // 全屏背景：系统状态栏/导航栏区域透出应用背景色（沉浸式）
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface),
    ) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val clipboardManager = LocalClipboardManager.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var currentTab by rememberSaveable { mutableIntStateOf(0) }
    var selectedDevice by remember { mutableStateOf<ClassicDevice?>(null) }

    val permissionsGranted by vm.permissionsGranted.collectAsStateWithLifecycle()
    val adapterEnabled by vm.adapterEnabled.collectAsStateWithLifecycle()
    val bleSupported by vm.bleSupported.collectAsStateWithLifecycle()
    val discoveryState by vm.discoveryState.collectAsStateWithLifecycle()
    val bondedDevices by vm.bondedDevices.collectAsStateWithLifecycle()
    val foundDevices by vm.foundDevices.collectAsStateWithLifecycle()
    val connectedAddresses by vm.connectedAddresses.collectAsStateWithLifecycle()
    val sppState by vm.sppState.collectAsStateWithLifecycle()
    val sppDevice by vm.sppDevice.collectAsStateWithLifecycle()
    val terminalEntries by vm.terminalEntries.collectAsStateWithLifecycle()
    val bleScanState by vm.bleScanState.collectAsStateWithLifecycle()
    val bleDevices by vm.bleDevices.collectAsStateWithLifecycle()
    val bleState by vm.bleState.collectAsStateWithLifecycle()
    val bleDevice by vm.bleDevice.collectAsStateWithLifecycle()
    val bleServices by vm.bleServices.collectAsStateWithLifecycle()
    val bleEvents by vm.bleEvents.collectAsStateWithLifecycle()
    val logs by vm.logs.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()

    val backdrop = rememberLayerBackdrop()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val allGranted = result.values.all { it }
        if (!allGranted) {
            scope.launch { snackbarHostState.showSnackbar("部分蓝牙权限被拒绝，功能可能受限") }
        }
        vm.refresh()
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) {
            scope.launch { snackbarHostState.showSnackbar("未授予通知权限，后台连接通知将不可见") }
        }
    }

    val enableBluetoothLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) {
            scope.launch { snackbarHostState.showSnackbar("蓝牙未开启") }
        }
        vm.refresh()
    }

    fun requestBluetoothPermissions() {
        permissionLauncher.launch(requiredBluetoothPermissions())
    }

    fun requestEnableBluetooth() {
        val intent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
        try {
            enableBluetoothLauncher.launch(intent)
        } catch (_: Exception) {
            scope.launch { snackbarHostState.showSnackbar("无法请求开启蓝牙，请到系统设置中开启") }
        }
    }

    LaunchedEffect(Unit) {
        vm.refresh()
        if (!hasBluetoothPermissions(context)) {
            requestBluetoothPermissions()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !hasNotificationPermission(context)
        ) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        vm.message.collect { snackbarHostState.showSnackbar(it) }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !settings.darkTheme
    }

    val anyConnected = sppState != com.btassistant.app.data.ConnectionState.DISCONNECTED ||
        bleState != com.btassistant.app.data.ConnectionState.DISCONNECTED

    // 滚动折叠标题：大标题随内容滚动收起为固定顶栏
    val listState = rememberLazyListState()
    val scrollBehavior = MiuixScrollBehavior()

    Scaffold(
        topBar = {
            GlassTopAppBar(
                title = tabs[currentTab].title,
                largeTitle = tabs[currentTab].title,
                isContentScrolled = listState.canScrollBackward,
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                actions = {
                    if (anyConnected) {
                        GlassIconButton(onClick = { vm.disconnectAll() }) {
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.BluetoothConnected),
                                contentDescription = "断开全部",
                            )
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(state = snackbarHostState) },
        contentWindowInsets = WindowInsets(0),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .layerBackdrop(backdrop)
                .background(MiuixTheme.colorScheme.surface),
        ) {
            StatusBanner(
                adapterEnabled = adapterEnabled,
                permissionsGranted = permissionsGranted,
                onEnableBluetooth = ::requestEnableBluetooth,
                onRequestPermissions = ::requestBluetoothPermissions,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )

            when (currentTab) {
                0 -> DevicesScreen(
                    listState = listState,
                    scrollBehavior = scrollBehavior,
                    adapterEnabled = adapterEnabled,
                    permissionsGranted = permissionsGranted,
                    discoveryState = discoveryState,
                    bondedDevices = bondedDevices,
                    foundDevices = foundDevices,
                    connectedAddresses = connectedAddresses,
                    sppState = sppState,
                    sppDevice = sppDevice,
                    settings = settings,
                    onStartScan = vm::startClassicDiscovery,
                    onStopScan = vm::stopClassicDiscovery,
                    onDeviceClick = { selectedDevice = it },
                    onPair = vm::pairDevice,
                    onConnectSpp = { address ->
                        vm.connectSpp(address)
                        currentTab = 1
                    },
                    onDisconnectSpp = vm::disconnectSpp,
                    onOpenTerminal = { currentTab = 1 },
                    onToggleBondedFilter = {
                        vm.updateSettings { it.copy(filterBondedOnly = !it.filterBondedOnly) }
                    },
                )

                1 -> TerminalScreen(
                    listState = listState,
                    scrollBehavior = scrollBehavior,
                    sppState = sppState,
                    sppDevice = sppDevice,
                    entries = terminalEntries,
                    settings = settings,
                    onSend = vm::sendSppText,
                    onDisconnect = vm::disconnectSpp,
                    onClear = vm::clearTerminal,
                    onCopy = { text ->
                        clipboardManager.setText(AnnotatedString(text))
                        vm.notify("已复制终端内容到剪贴板 (${text.length} 字符)")
                    },
                    onToggleHexDisplay = {
                        vm.updateSettings { it.copy(hexDisplay = !it.hexDisplay) }
                    },
                    onToggleHexSend = {
                        vm.updateSettings { it.copy(hexSend = !it.hexSend) }
                    },
                    onGoToDevices = { currentTab = 0 },
                )

                2 -> BleScreen(
                    listState = listState,
                    scrollBehavior = scrollBehavior,
                    bleSupported = bleSupported,
                    adapterEnabled = adapterEnabled,
                    permissionsGranted = permissionsGranted,
                    scanState = bleScanState,
                    bleDevices = bleDevices,
                    bleState = bleState,
                    bleDevice = bleDevice,
                    services = bleServices,
                    events = bleEvents,
                    onStartScan = vm::startBleScan,
                    onStopScan = vm::stopBleScan,
                    onConnect = vm::connectBle,
                    onDisconnect = vm::disconnectBle,
                    onRead = vm::bleRead,
                    onWrite = vm::bleWrite,
                    onSetNotify = vm::bleSetNotify,
                    onReadRssi = vm::bleReadRssi,
                    onRequestMtu = vm::bleRequestMtu,
                    onClearEvents = vm::clearBleEvents,
                    backdrop = backdrop,
                )

                3 -> LogsScreen(
                    listState = listState,
                    scrollBehavior = scrollBehavior,
                    logs = logs, onClear = vm::clearLogs)

                4 -> SettingsScreen(
                    listState = listState,
                    scrollBehavior = scrollBehavior,
                    settings = settings,
                    onUpdate = vm::updateSettings,
                    onDisconnectAll = vm::disconnectAll,
                )
            }
        }
    }

    // 悬浮玻璃导航栏：覆盖在全屏内容之上（HyperOS 原生样式）
    GlassNavigationBar(
        items = tabs.map { GlassNavigationItem(it.icon, label = it.title) },
        selectedIndex = currentTab,
        onSelect = { currentTab = it },
        backdrop = backdrop,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(horizontal = 24.dp),
    )

    val device = selectedDevice
    GlassDialog(
        show = device != null,
        onDismissRequest = { selectedDevice = null },
        backdrop = backdrop,
        title = device?.displayName,
    ) {
        device?.let { d ->
            Column {
                Text(
                    formatMac(d.address),
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                )
                val details = listOfNotNull(
                    describeBondState(d.bondState),
                    describeDeviceClass(d.deviceClass),
                    d.rssi?.let { "$it dBm" },
                ).joinToString(" · ")
                if (details.isNotEmpty()) {
                    Spacer(Modifier.padding(top = 4.dp))
                    Text(
                        details,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                    )
                }
                if (d.supportsSpp == false) {
                    Spacer(Modifier.padding(top = 8.dp))
                    Text(
                        "该设备未声明 SPP 串口服务 (00001101)，通常是耳机/音箱/键鼠等音频或 HID 设备，无法用串口终端收发数据。",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.error,
                    )
                }
            }
            Spacer(Modifier.padding(top = 16.dp))
            Column {
                GlassDialogButton(
                    onClick = {
                        vm.connectSpp(d.address)
                        selectedDevice = null
                        currentTab = 1
                    },
                    enabled = d.supportsSpp != false,
                    role = GlassDialogButtonRole.Primary,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("连接 SPP 串口", style = MiuixTheme.textStyles.button)
                }
                if (d.bondState != android.bluetooth.BluetoothDevice.BOND_BONDED) {
                    GlassDialogButton(
                        onClick = {
                            vm.pairDevice(d.address)
                            selectedDevice = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("发起配对", style = MiuixTheme.textStyles.button)
                    }
                }
                GlassDialogButton(
                    onClick = {
                        vm.notify(formatMac(d.address))
                        selectedDevice = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("复制地址", style = MiuixTheme.textStyles.button)
                }
                GlassDialogButton(
                    onClick = { selectedDevice = null },
                    role = GlassDialogButtonRole.Normal,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("取消", style = MiuixTheme.textStyles.button)
                }
            }
        }
    }
    }
}
