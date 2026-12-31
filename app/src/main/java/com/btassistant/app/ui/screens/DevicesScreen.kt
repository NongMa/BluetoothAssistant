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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Bluetooth
import top.yukonga.miuix.kmp.icon.symbol.BluetoothConnected
import top.yukonga.miuix.kmp.icon.symbol.Computer
import top.yukonga.miuix.kmp.icon.symbol.BluetoothHeadphones
import top.yukonga.miuix.kmp.icon.symbol.Phone
import top.yukonga.miuix.kmp.icon.symbol.Device
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.btassistant.app.data.AppSettings
import com.btassistant.app.data.ClassicDevice
import com.btassistant.app.data.ConnectionState
import com.btassistant.app.data.DiscoveryState
import com.btassistant.app.ui.components.EmptyState
import com.btassistant.app.ui.components.SectionTitle
import com.btassistant.app.ui.components.StateChip
import com.btassistant.app.util.describeBondState
import com.btassistant.app.util.describeDeviceClass
import com.btassistant.app.util.formatMac

@Composable
fun DevicesScreen(
    adapterEnabled: Boolean,
    permissionsGranted: Boolean,
    discoveryState: DiscoveryState,
    bondedDevices: List<ClassicDevice>,
    foundDevices: List<ClassicDevice>,
    connectedAddresses: Set<String>,
    sppState: ConnectionState,
    sppDevice: ClassicDevice?,
    settings: AppSettings,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onDeviceClick: (ClassicDevice) -> Unit,
    onPair: (String) -> Unit,
    onConnectSpp: (String) -> Unit,
    onDisconnectSpp: () -> Unit,
    onOpenTerminal: () -> Unit,
    onToggleBondedFilter: () -> Unit,
    listState: LazyListState,
    scrollBehavior: ScrollBehavior,
    modifier: Modifier = Modifier,
) {
    val bondedAddresses = bondedDevices.map { it.address }.toSet()
    val scanning = discoveryState == DiscoveryState.SCANNING
    var showUnnamed by remember { mutableStateOf(false) }
    val nearbyAll = foundDevices.filter { it.address !in bondedAddresses }
    val unnamedCount = nearbyAll.count { it.name.isNullOrBlank() }
    val nearby = if (showUnnamed) nearbyAll
        else nearbyAll.filter { !it.name.isNullOrBlank() }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 130.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (sppDevice != null && sppState != ConnectionState.DISCONNECTED) {
            item {
                ActiveSppCard(
                    device = sppDevice,
                    state = sppState,
                    onDisconnect = onDisconnectSpp,
                    onOpenTerminal = onOpenTerminal,
                )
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
                    enabled = adapterEnabled && permissionsGranted,
                    modifier = Modifier.weight(1f),
                ) {
                    if (scanning) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .background(MiuixTheme.colorScheme.onPrimary, RoundedCornerShape(2.dp)),
                        )
                    } else {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Bluetooth),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(if (scanning) "停止搜索" else "搜索蓝牙设备")
                }
                TextButton(
                    text = if (settings.filterBondedOnly) "仅已配对 ✓" else "仅已配对",
                    onClick = onToggleBondedFilter,
                    colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.textButtonColorsPrimary(),
                )
            }
            if (scanning) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }

        if (bondedDevices.isNotEmpty()) {
            item {
                SectionTitle("已配对设备 (${bondedDevices.size})")
            }
            items(bondedDevices, key = { "bonded_" + it.address }) { device ->
                DeviceRow(
                    device = device,
                    isConnected = sppState == ConnectionState.CONNECTED &&
                        sppDevice?.address == device.address,
                    systemConnected = device.address in connectedAddresses,
                    onConnect = { onConnectSpp(device.address) },
                    onDisconnect = onDisconnectSpp,
                    onPair = null,
                    onClick = { onDeviceClick(device) },
                )
            }
        }

        item {
            val titleText = when {
                scanning -> "附近设备 (扫描中…)"
                unnamedCount > 0 -> "附近设备${if (showUnnamed) " · 含无名称 $unnamedCount" else " · 隐藏无名称 $unnamedCount"}"
                else -> "附近设备 (${nearby.size})"
            }
            SectionTitle(text = titleText) {
                if (unnamedCount > 0) {
                    Text(
                        text = if (showUnnamed) "隐藏无名称" else "显示无名称",
                        style = MiuixTheme.textStyles.footnote2,
                        color = if (showUnnamed) MiuixTheme.colorScheme.primaryVariant
                        else MiuixTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                        modifier = Modifier
                            .clickable { showUnnamed = !showUnnamed }
                            .padding(horizontal = 4.dp),
                    )
                } else if (!scanning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                }
            }
        }

        val displayNearby = if (settings.filterBondedOnly) emptyList() else nearby
        if (displayNearby.isEmpty() && unnamedCount == 0) {
            item {
                EmptyState(
                    icon = MiuixIcons.Symbol.Bluetooth.toImageVector(),
                    title = if (scanning) "正在搜索…" else "暂无附近设备",
                    subtitle = if (scanning) "请确保目标设备处于可被发现状态" else "点击上方按钮开始搜索新设备",
                )
            }
        } else {
            if (displayNearby.isEmpty() && unnamedCount > 0) {
                item {
                    EmptyState(
                        icon = MiuixIcons.Symbol.Bluetooth.toImageVector(),
                        title = "已隐藏 $unnamedCount 台无名称设备",
                        subtitle = "点击标题右侧「显示无名称」查看",
                    )
                }
            }
            items(displayNearby, key = { "found_" + it.address }) { device ->
                DeviceRow(
                    device = device,
                    isConnected = sppState == ConnectionState.CONNECTED &&
                        sppDevice?.address == device.address,
                    systemConnected = device.address in connectedAddresses,
                    onConnect = { onConnectSpp(device.address) },
                    onDisconnect = onDisconnectSpp,
                    onPair = if (device.bondState != android.bluetooth.BluetoothDevice.BOND_BONDED) {
                        { onPair(device.address) }
                    } else null,
                    onClick = { onDeviceClick(device) },
                )
            }
        }
    }
}

@Composable
private fun ActiveSppCard(
    device: ClassicDevice,
    state: ConnectionState,
    onDisconnect: () -> Unit,
    onOpenTerminal: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = top.yukonga.miuix.kmp.basic.CardDefaults.defaultColors(
            color = MiuixTheme.colorScheme.primaryContainer,
        ),
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.BluetoothConnected),
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    device.displayName,
                    style = MiuixTheme.textStyles.title3,
                    color = MiuixTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                StateChip(state)
            }
            Text(
                formatMac(device.address),
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onOpenTerminal,
                    modifier = Modifier.weight(1f),
                    colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Text("打开终端")
                }
                Button(
                    onClick = onDisconnect,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("断开")
                }
            }
        }
    }
}

@Composable
private fun DeviceRow(
    device: ClassicDevice,
    isConnected: Boolean,
    systemConnected: Boolean,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onPair: (() -> Unit)?,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .background(MiuixTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp)),
            ) {
                Icon(
                    painter = rememberSymbolPainter(deviceIcon(device.deviceClass)),
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(9.dp),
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
                Row {
                    Text(
                        formatMac(device.address),
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                    )
                    device.rssi?.let { rssi ->
                        if (rssi > -120) {
                            Text(
                                "  ·  $rssi dBm",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                            )
                        }
                    }
                }
                val details = listOfNotNull(
                    if (systemConnected) "系统已连接" else describeBondState(device.bondState),
                    describeDeviceClass(device.deviceClass),
                    if (device.supportsSpp == false) "不支持 SPP" else null,
                ).joinToString(" · ")
                Text(
                    details,
                    style = MiuixTheme.textStyles.footnote2,
                    color = when {
                        systemConnected -> MiuixTheme.colorScheme.primaryVariant
                        device.supportsSpp == false -> MiuixTheme.colorScheme.error
                        else -> MiuixTheme.colorScheme.primaryVariant
                    },
                )
            }
            if (isConnected || systemConnected) {
                TextButton(
                    text = "断开",
                    onClick = onDisconnect,
                    minHeight = 32.dp,
                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                )
            } else {
                if (onPair != null) {
                    IconButton(
                        onClick = onPair,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Add),
                            contentDescription = "配对",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                TextButton(
                    text = when {
                        device.supportsSpp == false -> "不可串口"
                        systemConnected -> "连接 SPP"
                        else -> "连接"
                    },
                    onClick = onConnect,
                    enabled = device.supportsSpp != false,
                    minHeight = 32.dp,
                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                )
            }
        }
    }
}

private fun deviceIcon(deviceClass: Int?): VariableSymbol {
    val major = deviceClass?.and(0xFF00) ?: return MiuixIcons.Symbol.Bluetooth
    return when (major) {
        0x0100 -> MiuixIcons.Symbol.Computer
        0x0200 -> MiuixIcons.Symbol.Phone
        0x0400 -> MiuixIcons.Symbol.BluetoothHeadphones
        0x0500, 0x0700 -> MiuixIcons.Symbol.Device
        else -> MiuixIcons.Symbol.Bluetooth
    }
}
