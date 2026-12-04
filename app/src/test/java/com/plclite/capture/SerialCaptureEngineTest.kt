package com.plclite.capture

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class SerialCaptureEngineTest {

    @Test
    fun receivedBytesGoToRawAndTextFilesWithoutWritingBack() {
        val dir = Files.createTempDirectory("plclite-capture").toFile()
        val bin = dir.resolve("sample.bin")
        val text = dir.resolve("sample.txt")
        val writer = CaptureFileWriter(bin, text, listOf("test header"))
        val payload = byteArrayOf(0x01, 0x03, 0x00, 0x00, 0x00, 0x0A, 0xC5.toByte(), 0xCD.toByte())
        var calls = 0
        var stats: CaptureStats? = null

        val input = CaptureInput { buffer, _ ->
            calls++
            if (calls == 1) {
                System.arraycopy(payload, 0, buffer, 0, payload.size)
                payload.size
            } else {
                0
            }
        }
        val engine = SerialCaptureEngine(
            input = input,
            writer = writer,
            config = CaptureConfig(frameGapMs = 10),
            startedAtMillis = 123L,
            onStats = { stats = it },
            shouldStop = { calls >= 2 },
        )

        engine.run()

        assertArrayEquals(payload, bin.readBytes())
        val textBody = text.readText()
        assertTrue(textBody.contains("# test header"))
        assertTrue(textBody.contains("01 03 00 00 00 0A C5 CD"))
        assertEquals(8L, stats!!.totalBytes)
        assertEquals(1L, stats!!.frames)
        assertEquals(8L, stats!!.fileBytes)
    }

    @Test
    fun noBytesMeansNoFrames() {
        val dir = Files.createTempDirectory("plclite-capture-empty").toFile()
        val bin = dir.resolve("empty.bin")
        val text = dir.resolve("empty.txt")
        val writer = CaptureFileWriter(bin, text, emptyList())
        var calls = 0
        var stats: CaptureStats? = null
        val engine = SerialCaptureEngine(
            input = CaptureInput { _, _ ->
                calls++
                0
            },
            writer = writer,
            config = CaptureConfig(),
            startedAtMillis = 1L,
            onStats = { stats = it },
            shouldStop = { calls >= 2 },
        )

        engine.run()

        assertEquals(0L, bin.length())
        assertEquals(0L, stats!!.totalBytes)
        assertEquals(0L, stats!!.frames)
    }
}
