package com.btassistant.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.input.nestedscroll.nestedScroll
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.btassistant.app.data.AppSettings
import com.btassistant.app.ui.components.SectionTitle

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onDisconnectAll: () -> Unit,
    listState: LazyListState,
    scrollBehavior: ScrollBehavior,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 130.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { SectionTitle("串口终端") }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column {
                    SwitchPreference(
                        title = "HEX 显示",
                        summary = "以十六进制展示收发数据",
                        checked = settings.hexDisplay,
                        onCheckedChange = { onUpdate { it.copy(hexDisplay = !it.hexDisplay) } },
                    )
                    SwitchPreference(
                        title = "HEX 发送",
                        summary = "将输入框内容按十六进制解析发送",
                        checked = settings.hexSend,
                        onCheckedChange = { onUpdate { it.copy(hexSend = !it.hexSend) } },
                    )
                    SwitchPreference(
                        title = "追加 CRLF",
                        summary = "文本发送时自动追加回车换行",
                        checked = settings.appendCrlf,
                        onCheckedChange = { onUpdate { it.copy(appendCrlf = !it.appendCrlf) } },
                    )
                    SwitchPreference(
                        title = "显示时间戳",
                        summary = "在终端消息旁显示时间",
                        checked = settings.showTimestamp,
                        onCheckedChange = { onUpdate { it.copy(showTimestamp = !it.showTimestamp) } },
                    )
                    SwitchPreference(
                        title = "自动滚动",
                        summary = "收到新数据时滚动到底部",
                        checked = settings.autoScroll,
                        onCheckedChange = { onUpdate { it.copy(autoScroll = !it.autoScroll) } },
                    )
                }
            }
        }

        item { SectionTitle("扫描与连接") }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column {
                    SwitchPreference(
                        title = "仅显示已配对设备",
                        summary = "经典蓝牙列表隐藏未配对设备",
                        checked = settings.filterBondedOnly,
                        onCheckedChange = { onUpdate { it.copy(filterBondedOnly = !it.filterBondedOnly) } },
                    )
                    SwitchPreference(
                        title = "断线自动重连",
                        summary = "异常断开后最多重试 3 次",
                        checked = settings.autoReconnect,
                        onCheckedChange = { onUpdate { it.copy(autoReconnect = !it.autoReconnect) } },
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Text("BLE 扫描时长", style = MiuixTheme.textStyles.body1)
                        Text(
                            "到达时长后自动停止扫描以省电",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(10, 15, 30, 60).forEach { seconds ->
                                val selected = settings.bleScanDurationSec == seconds
                                TextButton(
                                    text = if (selected) "$seconds 秒 ✓" else "$seconds 秒",
                                    onClick = { onUpdate { it.copy(bleScanDurationSec = seconds) } },
                                    colors = if (selected) ButtonDefaults.textButtonColorsPrimary()
                                    else ButtonDefaults.textButtonColors(),
                                )
                            }
                        }
                    }
                }
            }
        }

        item { SectionTitle("外观与维护") }
        item {
            Card(Modifier.fillMaxWidth()) {
                SwitchPreference(
                    title = "深色主题",
                    summary = "跟随系统深浅色",
                    checked = settings.darkTheme,
                    onCheckedChange = { onUpdate { it.copy(darkTheme = !it.darkTheme) } },
                )
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                    Text("连接管理", style = MiuixTheme.textStyles.title3)
                    Text(
                        "断开当前所有 SPP / BLE 连接并停止扫描",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onDisconnectAll,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("断开全部并停止扫描")
                    }
                }
            }
        }
        item {
            Text(
                "蓝牙助手 v1.1.0 · 原生 Android (Kotlin / Jetpack Compose)",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                modifier = Modifier.padding(vertical = 12.dp),
            )
        }
    }
}
