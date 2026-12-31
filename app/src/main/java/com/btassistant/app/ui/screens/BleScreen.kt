package com.btassistant.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Bluetooth
import top.yukonga.miuix.kmp.icon.symbol.BluetoothConnected
import top.yukonga.miuix.kmp.icon.symbol.BluetoothSignal
import top.yukonga.miuix.kmp.icon.symbol.Stop
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.btassistant.app.data.BleDevice
import com.btassistant.app.data.BleEvent
import com.btassistant.app.data.BleEventKind
import com.btassistant.app.data.ConnectionState
import com.btassistant.app.data.DiscoveryState
import com.btassistant.app.data.GattCharacteristicInfo
import com.btassistant.app.data.GattServiceInfo
import com.btassistant.app.ui.components.EmptyState
import com.btassistant.app.ui.components.SectionTitle
import com.btassistant.app.ui.components.StateChip
import com.btassistant.app.util.formatMac
import com.btassistant.app.util.formatTime

@Composable
fun BleScreen(
    bleSupported: Boolean,
    adapterEnabled: Boolean,
    permissionsGranted: Boolean,
    scanState: DiscoveryState,
    bleDevices: List<BleDevice>,
    bleState: ConnectionState,
    bleDevice: BleDevice?,
    services: List<GattServiceInfo>,
    events: List<BleEvent>,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onConnect: (String) -> Unit,
    onDisconnect: () -> Unit,
    onRead: (String, String) -> Unit,
    onWrite: (String, String, String, Boolean) -> Unit,
    onSetNotify: (String, String, Boolean, Boolean) -> Unit,
    onReadRssi: () -> Unit,
    onRequestMtu: (Int) -> Unit,
    onClearEvents: () -> Unit,
    backdrop: Backdrop?,
    listState: LazyListState,
    scrollBehavior: ScrollBehavior,
    modifier: Modifier = Modifier,
) {
    val scanning = scanState == DiscoveryState.SCANNING
    var writeTarget by remember { mutableStateOf<Triple<String, String, GattCharacteristicInfo>?>(null) }
    val writeInputState = rememberTextFieldState()
    var writeAsHex by remember { mutableStateOf(false) }
    var expandedServices by remember { mutableStateOf(setOf<String>()) }
    val notifying = remember { mutableStateOf(setOf<String>()) }

    LaunchedEffect(bleDevice?.address) {
        expandedServices = emptySet()
        notifying.value = emptySet()
    }
    LaunchedEffect(bleState) {
        if (bleState != ConnectionState.CONNECTED) notifying.value = emptySet()
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 130.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!bleSupported) {
            item {
                Card(
                    colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.errorContainer),
                ) {
                    Text(
                        "当前设备不支持 BLE（低功耗蓝牙）",
                        color = MiuixTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = if (scanning) onStopScan else onStartScan,
                    enabled = bleSupported && adapterEnabled && permissionsGranted &&
                        bleState != ConnectionState.CONNECTED,
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        painter = rememberSymbolPainter(
                            if (scanning) MiuixIcons.Symbol.Stop else MiuixIcons.Symbol.BluetoothSignal,
                        ),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(if (scanning) "停止扫描" else "扫描 BLE 设备")
                }
                if (bleDevice != null && bleState != ConnectionState.DISCONNECTED) {
                    StateChip(bleState)
                    IconButton(onClick = onDisconnect) {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.BluetoothConnected),
                            contentDescription = "断开",
                        )
                    }
                }
            }
            if (scanning) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }

        if (bleDevice != null && bleState != ConnectionState.DISCONNECTED) {
            item {
                Card(
                    colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.secondaryContainer),
                ) {
                    Column(Modifier.fillMaxWidth().padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Bluetooth),
                                contentDescription = null,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                bleDevice?.displayName ?: "",
                                style = MiuixTheme.textStyles.title3,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            StateChip(bleState)
                        }
                        Text(
                            "${formatMac(bleDevice?.address)} · RSSI ${bleDevice?.rssi ?: "--"} dBm",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onReadRssi, modifier = Modifier.weight(1f)) {
                                Text("读取 RSSI")
                            }
                            Button(onClick = { onRequestMtu(247) }, modifier = Modifier.weight(1f)) {
                                Text("请求 MTU 247")
                            }
                        }
                    }
                }
            }
        }

        if (bleState == ConnectionState.CONNECTED) {
            item { SectionTitle("GATT 服务 (${services.size})") }
            if (services.isEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("正在发现服务…", style = MiuixTheme.textStyles.footnote1)
                    }
                }
            }
            services.forEach { service ->
                item(key = "svc_" + service.uuid) {
                    ServiceCard(
                        service = service,
                        expanded = service.uuid in expandedServices,
                        notifying = notifying.value,
                        onToggleExpand = {
                            expandedServices = if (service.uuid in expandedServices) {
                                expandedServices - service.uuid
                            } else expandedServices + service.uuid
                        },
                        onRead = { ch -> onRead(service.uuid, ch.uuid) },
                        onWrite = { ch -> writeTarget = Triple(service.uuid, ch.uuid, ch) },
                        onToggleNotify = { ch, enabled ->
                            onSetNotify(service.uuid, ch.uuid, enabled, ch.canIndicate && !ch.canNotify)
                            notifying.value = if (enabled) notifying.value + ch.uuid else notifying.value - ch.uuid
                        },
                    )
                }
            }

            item {
                SectionTitle("BLE 事件 (${events.size})") {
                    TextButton(
                        text = "清空",
                        onClick = onClearEvents,
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                    )
                }
            }
            if (events.isEmpty()) {
                item {
                    Text(
                        "暂无事件，操作特征后结果显示在这里",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
            } else {
                items(events.takeLast(60).reversed(), key = { it.id }) { event ->
                    BleEventRow(event)
                }
            }
        } else {
            item { SectionTitle("附近 BLE 设备 (${bleDevices.size})") }
            if (bleDevices.isEmpty()) {
                item {
                    EmptyState(
                        icon = MiuixIcons.Symbol.BluetoothSignal.toImageVector(),
                        title = if (scanning) "正在扫描…" else "未发现 BLE 设备",
                        subtitle = if (scanning) "等待广播包…" else "点击「扫描 BLE 设备」开始发现周边设备",
                    )
                }
            } else {
                items(bleDevices.sortedBy { it.rssi }, key = { it.address }) { device ->
                    BleDeviceRow(device, onConnect = { onConnect(device.address) })
                }
            }
        }
    }

    writeTarget?.let { (serviceUuid, charUuid, ch) ->
        GlassDialog(
            show = true,
            onDismissRequest = { writeTarget = null },
            backdrop = backdrop,
            title = "写入特征值",
        ) {
            Column {
                Text(
                    ch.uuid,
                    style = MiuixTheme.textStyles.footnote1,
                    fontFamily = FontFamily.Monospace,
                    color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                )
                Spacer(Modifier.height(8.dp))
                TextButton(
                    text = if (writeAsHex) "HEX 模式 ✓" else "HEX 模式",
                    onClick = { writeAsHex = !writeAsHex },
                    colors = if (writeAsHex) ButtonDefaults.textButtonColorsPrimary()
                    else ButtonDefaults.textButtonColors(),
                )
                Spacer(Modifier.height(8.dp))
                TextField(
                    state = writeInputState,
                    label = if (writeAsHex) "例如：01 A4 FF" else "文本数据",
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassDialogButton(
                    onClick = { writeTarget = null },
                    modifier = Modifier.weight(1f),
                    role = GlassDialogButtonRole.Normal,
                ) {
                    Text("取消", style = MiuixTheme.textStyles.button)
                }
                GlassDialogButton(
                    onClick = {
                        val text = writeInputState.text.toString()
                        if (text.isNotBlank()) {
                            onWrite(serviceUuid, charUuid, text, writeAsHex)
                            writeTarget = null
                        }
                    },
                    modifier = Modifier.weight(1f),
                    role = GlassDialogButtonRole.Primary,
                ) {
                    Text("写入", style = MiuixTheme.textStyles.button)
                }
            }
        }
    }
}

@Composable
private fun BleDeviceRow(device: BleDevice, onConnect: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(MiuixTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp)),
            ) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Bluetooth),
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(8.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    device.displayName,
                    style = MiuixTheme.textStyles.body1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    formatMac(device.address),
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                )
                Text(
                    "RSSI ${device.rssi} dBm${if (device.serviceUuids.isNotEmpty()) " · ${device.serviceUuids.size} 个服务 UUID" else ""}",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.primary,
                )
            }
            TextButton(
                text = "连接",
                onClick = onConnect,
                colors = ButtonDefaults.textButtonColorsPrimary(),
            )
        }
    }
}

@Composable
private fun ServiceCard(
    service: GattServiceInfo,
    expanded: Boolean,
    notifying: Set<String>,
    onToggleExpand: () -> Unit,
    onRead: (GattCharacteristicInfo) -> Unit,
    onWrite: (GattCharacteristicInfo) -> Unit,
    onToggleNotify: (GattCharacteristicInfo, Boolean) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "服务 ${service.uuid}",
                        style = MiuixTheme.textStyles.body1,
                        fontFamily = FontFamily.Monospace,
                    )
                    Text(
                        "${service.characteristics.size} 个特征",
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                    )
                }
                Text(
                    if (expanded) "收起" else "展开",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.primary,
                )
            }
            if (expanded) {
                HorizontalDivider()
                service.characteristics.forEach { ch ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Text(
                            "特征 ${ch.uuid}",
                            style = MiuixTheme.textStyles.footnote1,
                            fontFamily = FontFamily.Monospace,
                        )
                        val flags = buildList {
                            if (ch.canRead) add("读")
                            if (ch.canWrite) add("写")
                            if (ch.canWriteNoResponse) add("无响应写")
                            if (ch.canNotify) add("通知")
                            if (ch.canIndicate) add("指示")
                        }.joinToString(" / ")
                        Text(
                            "$flags · ${ch.descriptors.size} 个描述符",
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (ch.canRead) {
                                Button(onClick = { onRead(ch) }, modifier = Modifier.weight(1f)) {
                                    Text("读取")
                                }
                            }
                            if (ch.canWrite || ch.canWriteNoResponse) {
                                Button(onClick = { onWrite(ch) }, modifier = Modifier.weight(1f)) {
                                    Text("写入")
                                }
                            }
                            if (ch.canNotify || ch.canIndicate) {
                                val isOn = ch.uuid in notifying
                                TextButton(
                                    text = if (isOn) "通知中 ✓" else "订阅",
                                    onClick = { onToggleNotify(ch, !isOn) },
                                    colors = if (isOn) ButtonDefaults.textButtonColorsPrimary()
                                    else ButtonDefaults.textButtonColors(),
                                )
                            }
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun BleEventRow(event: BleEvent) {
    val tag = when (event.kind) {
        BleEventKind.READ -> "读"
        BleEventKind.WRITE -> "写"
        BleEventKind.NOTIFY -> "通知"
        BleEventKind.SYSTEM -> "系统"
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            formatTime(event.timestamp, true),
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.65f),
            modifier = Modifier.width(76.dp),
        )
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(MiuixTheme.colorScheme.secondaryContainer),
        ) {
            Text(
                tag,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(event.message, style = MiuixTheme.textStyles.footnote1)
            event.hex?.let {
                Text(
                    it,
                    style = MiuixTheme.textStyles.footnote2.copy(fontFamily = FontFamily.Monospace),
                    color = MiuixTheme.colorScheme.primary,
                )
            }
        }
    }
}
