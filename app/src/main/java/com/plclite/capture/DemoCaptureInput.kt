package com.plclite.capture

/**
 * Debug-only synthetic source. It exercises the capture/export path on a phone with no
 * USB serial hardware. The UI labels it as fake data; it must never be used as evidence
 * that a real bus was measured.
 */
class DemoCaptureInput(
    private val frameCount: Int = 120,
    private val intervalMs: Long = 120L,
    private val sleeper: (Long) -> Unit = { Thread.sleep(it) },
) : CaptureInput {

    private var sequence = 0

    override fun read(buffer: ByteArray, timeoutMs: Int): Int {
        sleeper(intervalMs)
        if (sequence >= frameCount) return 0

        val text = "PLC-LITE DEMO #$sequence 01 03 00 00 00 0A\r\n"
        val textBytes = text.toByteArray(Charsets.US_ASCII)
        val tail = byteArrayOf(
            0x01,
            0x03,
            (sequence and 0xFF).toByte(),
            ((sequence * 7) and 0xFF).toByte(),
            0x00,
            0x0A,
            0xC5.toByte(),
            0xCD.toByte(),
        )
        val n = minOf(buffer.size, textBytes.size + tail.size)
        val textN = minOf(textBytes.size, n)
        System.arraycopy(textBytes, 0, buffer, 0, textN)
        System.arraycopy(tail, 0, buffer, textN, minOf(tail.size, n - textN))
        sequence++
        return n
    }
}
