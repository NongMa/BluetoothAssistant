package com.btassistant.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

@Composable
fun BluetoothAssistantTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    // false = 跟随系统深浅色；true = 强制深色。darkTheme 变化时重建 controller。
    val controller = remember(darkTheme) {
        ThemeController(ColorSchemeMode.System, isDark = if (darkTheme) true else null)
    }
    MiuixTheme(controller = controller, content = content)
}
