package com.btassistant.app.util

import android.bluetooth.BluetoothClass
import java.nio.charset.Charset
import java.text.SimpleDateFormat
import java.util.Locale

private val hexTimeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault())
private val logTimeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

/** Formats bytes as uppercase hex separated by [separator]. */
fun ByteArray.toHexString(separator: String = " ", uppercase: Boolean = true): String {
    if (isEmpty()) return ""
    val digits = if (uppercase) "0123456789ABCDEF" else "0123456789abcdef"
    val sb = StringBuilder(size * 3)
    for ((index, byte) in this.withIndex()) {
        if (index > 0) sb.append(separator)
        val value = byte.toInt() and 0xFF
        sb.append(digits[value ushr 4]).append(digits[value and 0x0F])
    }
    return sb.toString()
}

/**
 * Parses a hex string such as "01 A2 FF", "0x01,0xA2" or "01:A2:FF".
 * Whitespace and separators (space, comma, colon, dash) are ignored.
 */
fun String.parseHex(): ByteArray {
    val cleaned = trim()
        .replace("0x", "", ignoreCase = true)
        .replace(Regex("[\\s,:\\-]"), "")
    require(cleaned.isNotEmpty()) { "请输入要发送的十六进制数据" }
    require(cleaned.length % 2 == 0) { "十六进制长度必须为偶数" }
    require(cleaned.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }) {
        "包含非法十六进制字符"
    }
    val result = ByteArray(cleaned.length / 2)
    for (i in result.indices) {
        val hi = Character.digit(cleaned[i * 2], 16)
        val lo = Character.digit(cleaned[i * 2 + 1], 16)
        result[i] = ((hi shl 4) or lo).toByte()
    }
    return result
}

/** Replaces non-printable control bytes with '.' for safe text display. */
fun ByteArray.toSafeText(charset: Charset = Charsets.UTF_8): String =
    String(this, charset).map { ch ->
        if (ch == '\n' || ch == '\r' || ch == '\t' || ch.code >= 0x20 && ch != '\u007F') ch else '.'
    }.joinToString("")

fun formatTime(ms: Long, millis: Boolean = false): String =
    (if (millis) hexTimeFormat else logTimeFormat).format(java.util.Date(ms))

fun formatMac(address: String?): String {
    if (address == null) return "未知地址"
    return address.uppercase(Locale.getDefault())
}

/** Returns a human-friendly description of the Bluetooth major device class. */
fun describeDeviceClass(deviceClass: Int?): String? {
    if (deviceClass == null) return null
    // Major device class occupies bits 8..12 of the Bluetooth Class of Device.
    return when (deviceClass and 0x1F00) {
        BluetoothClass.Device.Major.MISC -> "misc"
        BluetoothClass.Device.Major.COMPUTER -> "电脑"
        BluetoothClass.Device.Major.PHONE -> "手机"
        BluetoothClass.Device.Major.NETWORKING -> "网络设备"
        BluetoothClass.Device.Major.AUDIO_VIDEO -> "音频/视频"
        BluetoothClass.Device.Major.PERIPHERAL -> "外设"
        BluetoothClass.Device.Major.IMAGING -> "图像设备"
        BluetoothClass.Device.Major.WEARABLE -> "穿戴设备"
        BluetoothClass.Device.Major.TOY -> "玩具"
        BluetoothClass.Device.Major.HEALTH -> "医疗设备"
        else -> null
    }
}

fun describeBondState(state: Int): String = when (state) {
    android.bluetooth.BluetoothDevice.BOND_BONDED -> "已配对"
    android.bluetooth.BluetoothDevice.BOND_BONDING -> "配对中"
    else -> "未配对"
}
