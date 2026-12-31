package com.btassistant.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.lazy.items
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.File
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.btassistant.app.data.LogEntry
import com.btassistant.app.data.LogLevel
import com.btassistant.app.ui.components.EmptyState
import com.btassistant.app.util.formatTime

@Composable
fun LogsScreen(
    logs: List<LogEntry>,
    onClear: () -> Unit,
    listState: LazyListState,
    scrollBehavior: ScrollBehavior,
    modifier: Modifier = Modifier,
) {
    var filter by remember { mutableStateOf<LogLevel?>(null) }
    val visible = when (filter) {
        null -> logs
        LogLevel.WARN -> logs.filter { it.level == LogLevel.WARN || it.level == LogLevel.ERROR }
        else -> logs.filter { it.level == filter }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LogFilterChip("全部", selected = filter == null) { filter = null }
            LogFilterChip("信息", selected = filter == LogLevel.INFO) { filter = LogLevel.INFO }
            LogFilterChip("成功", selected = filter == LogLevel.SUCCESS) { filter = LogLevel.SUCCESS }
            LogFilterChip("异常", selected = filter == LogLevel.WARN || filter == LogLevel.ERROR) {
                filter = LogLevel.WARN
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onClear) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Delete),
                    contentDescription = "清空日志",
                )
            }
        }
        HorizontalDivider()

        if (visible.isEmpty()) {
            EmptyState(
                icon = MiuixIcons.Symbol.File.toImageVector(),
                title = "暂无日志",
                subtitle = "蓝牙连接、扫描和数据收发事件会记录在这里",
                modifier = Modifier.weight(1f),
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 130.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(visible.reversed(), key = { it.id }) { entry ->
                    LogRow(entry)
                }
            }
        }
    }
}

@Composable
private fun RowScope.LogFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    TextButton(
        text = if (selected) "$label ✓" else label,
        onClick = onClick,
        colors = if (selected) ButtonDefaults.textButtonColorsPrimary()
        else ButtonDefaults.textButtonColors(),
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun LogRow(entry: LogEntry) {
    val color = when (entry.level) {
        LogLevel.INFO -> MiuixTheme.colorScheme.onBackground
        LogLevel.SUCCESS -> MiuixTheme.colorScheme.primary
        LogLevel.WARN -> MiuixTheme.colorScheme.primaryVariant
        LogLevel.ERROR -> MiuixTheme.colorScheme.error
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            formatTime(entry.timestamp, true),
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.65f),
            modifier = Modifier.width(76.dp),
        )
        Text(
            "[${entry.tag}]",
            style = MiuixTheme.textStyles.footnote2,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.width(72.dp),
        )
        Text(
            entry.message,
            style = MiuixTheme.textStyles.footnote1,
            color = color,
            modifier = Modifier.weight(1f),
        )
    }
}
