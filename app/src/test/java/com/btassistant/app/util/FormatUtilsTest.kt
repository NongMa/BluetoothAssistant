package com.btassistant.app.util

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatUtilsTest {

    @Test
    fun hexRoundTrip() {
        val bytes = byteArrayOf(0x00, 0x01, 0x7F, 0x80.toByte(), 0xFF.toByte())
        val hex = bytes.toHexString()
        assertEquals("00 01 7F 80 FF", hex)
        assertArrayEquals(bytes, hex.parseHex())
    }

    @Test
    fun parseHexAcceptsCommonSeparators() {
        assertArrayEquals(
            byteArrayOf(0x01, 0xA2.toByte(), 0xFF.toByte()),
            "0x01,0xA2:FF".parseHex(),
        )
        assertArrayEquals(byteArrayOf(0xDE.toByte(), 0xAD.toByte()), "DE-AD".parseHex())
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseHexRejectsOddLength() {
        "1A3".parseHex()
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseHexRejectsInvalidChars() {
        "ZZ".parseHex()
    }

    @Test
    fun safeTextReplacesControlCharacters() {
        assertEquals("A.B\n", byteArrayOf(0x41, 0x00, 0x42, 0x0A).toSafeText(Charsets.US_ASCII))
    }
}
