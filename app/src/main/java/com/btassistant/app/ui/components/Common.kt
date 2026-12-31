package com.btassistant.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Bluetooth
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.btassistant.app.data.ConnectionState

@Composable
fun StatusBanner(
    adapterEnabled: Boolean,
    permissionsGranted: Boolean,
    onEnableBluetooth: () -> Unit,
    onRequestPermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ready = adapterEnabled && permissionsGranted
    if (!ready) {
    Card(
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = rememberSymbolPainter(MiuixIcons.Symbol.Bluetooth),
                contentDescription = null,
                tint = MiuixTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(28.dp),
            )
            Spacer(Modifier.width(12.dp))
            ColumnWeighted(
                title = when {
                    !permissionsGranted -> "需要蓝牙权限"
                    !adapterEnabled -> "蓝牙未开启"
                    else -> "蓝牙已就绪"
                },
                subtitle = when {
                    !permissionsGranted -> "授予权限后可搜索、配对和连接设备"
                    !adapterEnabled -> "开启蓝牙以使用全部功能"
                    else -> "可以搜索经典蓝牙与 BLE 设备"
                },
                contentColor = MiuixTheme.colorScheme.onErrorContainer,
            )
            if (!permissionsGranted) {
                Spacer(Modifier.width(8.dp))
                Button(onClick = onRequestPermissions) {
                    Text("授权")
                }
            } else if (!adapterEnabled) {
                Spacer(Modifier.width(8.dp))
                Button(onClick = onEnableBluetooth) {
                    Text("开启")
                }
            }
        }
    }
    }
}

@Composable
private fun RowScope.ColumnWeighted(
    title: String,
    subtitle: String,
    contentColor: Color,
) {
    Column(modifier = Modifier.weight(1f)) {
        Text(title, style = MiuixTheme.textStyles.subtitle, color = contentColor)
        Text(
            subtitle,
            style = MiuixTheme.textStyles.footnote1,
            color = contentColor.copy(alpha = 0.8f),
        )
    }
}

@Composable
fun SectionTitle(
    text: String,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.subtitle,
            color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.65f),
        )
        trailing?.invoke()
    }
}

@Composable
fun StateChip(state: ConnectionState, modifier: Modifier = Modifier) {
    val (label, container, content) = when (state) {
        ConnectionState.CONNECTED -> Triple(
            "已连接",
            MiuixTheme.colorScheme.primaryContainer,
            MiuixTheme.colorScheme.onPrimaryContainer,
        )
        ConnectionState.CONNECTING -> Triple(
            "连接中",
            MiuixTheme.colorScheme.secondaryContainer,
            MiuixTheme.colorScheme.onSecondaryContainer,
        )
        ConnectionState.ERROR -> Triple(
            "错误",
            MiuixTheme.colorScheme.errorContainer,
            MiuixTheme.colorScheme.onErrorContainer,
        )
        ConnectionState.DISCONNECTED -> Triple(
            "未连接",
            MiuixTheme.colorScheme.surfaceContainer,
            MiuixTheme.colorScheme.onBackground,
        )
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(container),
    ) {
        Text(
            text = label,
            color = content,
            style = MiuixTheme.textStyles.footnote2,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    action: @Composable (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.65f),
            modifier = Modifier.size(56.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(title, style = MiuixTheme.textStyles.title4)
        Spacer(Modifier.height(4.dp))
        Text(
            subtitle,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.65f),
        )
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            action.invoke()
        }
    }
}
