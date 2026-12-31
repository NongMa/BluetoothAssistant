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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListState
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Bluetooth
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Send
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.btassistant.app.data.AppSettings
import com.btassistant.app.data.ClassicDevice
import com.btassistant.app.data.ConnectionState
import com.btassistant.app.data.TerminalDirection
import com.btassistant.app.data.TerminalEntry
import com.btassistant.app.ui.components.EmptyState
import com.btassistant.app.ui.components.StateChip
import com.btassistant.app.util.formatMac
import com.btassistant.app.util.formatTime

@Composable
fun TerminalScreen(
    listState: LazyListState,
    scrollBehavior: ScrollBehavior,
    sppState: ConnectionState,
    sppDevice: ClassicDevice?,
    entries: List<TerminalEntry>,
    settings: AppSettings,
    onSend: (String) -> String?,
    onDisconnect: () -> Unit,
    onClear: () -> Unit,
    onCopy: (String) -> Unit,
    onToggleHexDisplay: () -> Unit,
    onToggleHexSend: () -> Unit,
    onGoToDevices: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var errorText by remember { mutableStateOf<String?>(null) }
    val inputState = rememberTextFieldState()

    LaunchedEffect(entries.size, settings.autoScroll) {
        if (settings.autoScroll && entries.isNotEmpty()) {
            listState.animateScrollToItem(entries.lastIndex)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    sppDevice?.displayName ?: "SPP 串口终端",
                    style = MiuixTheme.textStyles.title3,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    sppDevice?.let { formatMac(it.address) } ?: "经典蓝牙串口通信 (RFCOMM)",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                )
            }
            StateChip(sppState)
            if (sppState == ConnectionState.CONNECTED) {
                IconButton(onClick = onDisconnect) {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Delete),
                        contentDescription = "断开连接",
                    )
                }
            }
            IconButton(onClick = onClear) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Delete),
                    contentDescription = "清空记录",
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                text = if (settings.hexDisplay) "HEX 显示 ✓" else "HEX 显示",
                onClick = onToggleHexDisplay,
                colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.textButtonColorsPrimary(),
            )
            Spacer(Modifier.width(8.dp))
            TextButton(
                text = if (settings.hexSend) "HEX 发送 ✓" else "HEX 发送",
                onClick = onToggleHexSend,
                colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.textButtonColorsPrimary(),
            )
            Spacer(Modifier.weight(1f))
            IconButton(onClick = {
                onCopy(entries.joinToString("\n") {
                    "${formatTime(it.timestamp, true)} [${it.direction.name}] " +
                        if (settings.hexDisplay && it.hex.isNotEmpty()) it.hex else it.text
                })
            }) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Copy),
                    contentDescription = "复制全部",
                )
            }
        }

        if (entries.isEmpty()) {
            EmptyState(
                icon = MiuixIcons.Symbol.Bluetooth.toImageVector(),
                title = if (sppState == ConnectionState.CONNECTED) "暂无收发数据" else "尚未连接设备",
                subtitle = if (sppState == ConnectionState.CONNECTED) {
                    "在下方输入内容并发送，或等待设备上报数据"
                } else {
                    "请先在「设备」页连接支持 SPP 的蓝牙设备"
                },
                action = if (sppState != ConnectionState.CONNECTED) {
                    {
                        TextButton(
                            text = "去连接设备",
                            onClick = onGoToDevices,
                            colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.textButtonColorsPrimary(),
                        )
                    }
                } else null,
                modifier = Modifier.weight(1f),
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 130.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(entries, key = { it.id }) { entry ->
                    TerminalMessage(
                        entry = entry,
                        hexDisplay = settings.hexDisplay,
                        showTimestamp = settings.showTimestamp,
                    )
                }
            }
        }

        if (errorText != null) {
            Text(
                errorText ?: "",
                color = MiuixTheme.colorScheme.error,
                style = MiuixTheme.textStyles.footnote1,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MiuixTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .padding(bottom = 110.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            TextField(
                state = inputState,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp, max = 140.dp),
                useLabelAsPlaceholder = true,
                label = if (settings.hexSend) "例如：01 A4 FF 0D" else "输入要发送的文本…",
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier.size(52.dp).clickable {
                    val text = inputState.text.toString()
                    if (text.isBlank()) return@clickable
                    val error = onSend(text)
                    if (error == null) {
                        inputState.edit { replace(0, length, "") }
                        errorText = null
                    } else {
                        errorText = error
                    }
                },
            ) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            if (sppState == ConnectionState.CONNECTED) {
                                MiuixTheme.colorScheme.primary
                            } else MiuixTheme.colorScheme.surfaceContainer,
                            RoundedCornerShape(16.dp),
                        ),
                ) {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Send),
                        contentDescription = "发送",
                        tint = if (sppState == ConnectionState.CONNECTED) {
                            MiuixTheme.colorScheme.onPrimary
                        } else MiuixTheme.colorScheme.onBackground,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(24.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TerminalMessage(
    entry: TerminalEntry,
    hexDisplay: Boolean,
    showTimestamp: Boolean,
) {
    val isSystem = entry.direction == TerminalDirection.SYSTEM
    val label = when (entry.direction) {
        TerminalDirection.SENT -> "发送"
        TerminalDirection.RECEIVED -> "接收"
        TerminalDirection.SYSTEM -> "系统"
    }
    val tint = when (entry.direction) {
        TerminalDirection.SENT -> MiuixTheme.colorScheme.primaryVariant
        TerminalDirection.RECEIVED -> MiuixTheme.colorScheme.onSecondaryContainer
        TerminalDirection.SYSTEM -> MiuixTheme.colorScheme.onBackground.copy(alpha = 0.65f)
    }
    val alignment = if (entry.direction == TerminalDirection.SENT) Alignment.End else Alignment.Start
    val body = if (isSystem || !hexDisplay || entry.hex.isEmpty()) entry.text else entry.hex

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (showTimestamp) {
                Text(
                    formatTime(entry.timestamp, true),
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                "$label${if (!isSystem) " · ${entry.length}B" else ""}",
                style = MiuixTheme.textStyles.footnote2,
                color = tint,
            )
        }
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .fillMaxWidth()
                .background(
                    if (isSystem) {
                        MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.5f)
                    } else {
                        MiuixTheme.colorScheme.surfaceContainer
                    },
                    RoundedCornerShape(12.dp),
                ),
        ) {
            Text(
                text = body,
                style = if (hexDisplay && !isSystem) {
                    MiuixTheme.textStyles.footnote1.copy(fontFamily = FontFamily.Monospace)
                } else MiuixTheme.textStyles.body1,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}
