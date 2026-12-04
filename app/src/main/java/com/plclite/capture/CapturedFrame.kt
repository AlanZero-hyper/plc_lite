package com.plclite.capture

/**
 * One contiguous burst of received bytes, split by an idle gap or a size cap.
 *
 * This is deliberately not a protocol frame: without a PLC and a register map we do
 * not know what a "frame" is. The gap is only a display/storage boundary.
 */
class CapturedFrame(
    val sequence: Long,
    val startedAtMillis: Long,
    val gapMs: Int,
    val bytes: ByteArray,
) {
    val size: Int get() = bytes.size

    fun hex(): String = toHex(bytes, bytes.size)

    fun ascii(): String = toAscii(bytes, bytes.size)

    fun previewHex(limit: Int = 64): String {
        if (bytes.size <= limit) return toHex(bytes, bytes.size)
        return toHex(bytes, limit) + " … +${bytes.size - limit} B"
    }

    fun previewAscii(limit: Int = 32): String {
        if (bytes.size <= limit) return toAscii(bytes, limit)
        return toAscii(bytes, limit) + "…"
    }

    companion object {
        private val HEX = "0123456789ABCDEF".toCharArray()

        fun toHex(bytes: ByteArray, length: Int): String {
            val n = minOf(length, bytes.size)
            if (n == 0) return ""
            val out = CharArray(n * 3 - 1)
            var p = 0
            for (i in 0 until n) {
                val v = bytes[i].toInt() and 0xFF
                out[p++] = HEX[v ushr 4]
                out[p++] = HEX[v and 0x0F]
                if (i != n - 1) out[p++] = ' '
            }
            return String(out)
        }

        fun toAscii(bytes: ByteArray, length: Int): String {
            val n = minOf(length, bytes.size)
            val out = CharArray(n)
            for (i in 0 until n) {
                val v = bytes[i].toInt() and 0xFF
                out[i] = if (v in 0x20..0x7E) v.toChar() else '.'
            }
            return String(out)
        }
    }
}
