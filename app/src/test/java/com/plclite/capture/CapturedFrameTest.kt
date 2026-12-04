package com.plclite.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CapturedFrameTest {

    @Test
    fun hexAndAsciiFormatting() {
        val frame = CapturedFrame(
            sequence = 1,
            startedAtMillis = 0,
            gapMs = 0,
            bytes = byteArrayOf(0x01, 0x03, 0x41, 0x7F, 0x00),
        )

        assertEquals("01 03 41 7F 00", frame.hex())
        assertEquals("..A..", frame.ascii())
    }

    @Test
    fun previewTruncatesAndReportsRemainder() {
        val frame = CapturedFrame(1, 0, 0, ByteArray(100) { it.toByte() })

        val preview = frame.previewHex(16)

        assertTrue(preview.startsWith("00 01 02"))
        assertTrue(preview.endsWith("+84 B"))
    }
}
