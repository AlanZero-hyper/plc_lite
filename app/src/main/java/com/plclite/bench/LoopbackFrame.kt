package com.plclite.bench

/**
 * Deterministic payload used for D2.
 *
 * The first four bytes are a magic marker, the next four hold the sequence number,
 * and the rest is a simple LCG pattern. Any dropped, duplicated, or bit-flipped byte
 * changes the comparison result.
 */
object LoopbackFrame {

    const val DEFAULT_SIZE = 32
    private const val MIN_SIZE = 8

    fun build(sequence: Int, size: Int = DEFAULT_SIZE): ByteArray {
        require(size >= MIN_SIZE) { "frame size must be >= $MIN_SIZE" }
        val out = ByteArray(size)
        out[0] = 'P'.code.toByte()
        out[1] = 'L'.code.toByte()
        out[2] = 'C'.code.toByte()
        out[3] = '1'.code.toByte()
        out[4] = (sequence and 0xFF).toByte()
        out[5] = ((sequence ushr 8) and 0xFF).toByte()
        out[6] = ((sequence ushr 16) and 0xFF).toByte()
        out[7] = ((sequence ushr 24) and 0xFF).toByte()

        var x = sequence * 1_664_525 + 1_013_904_223
        for (i in MIN_SIZE until size) {
            x = x * 1_664_525 + 1_013_904_223
            out[i] = (x ushr 24).toByte()
        }
        return out
    }

    fun matches(expected: ByteArray, actual: ByteArray): Boolean =
        expected.contentEquals(actual)

    fun mismatch(expected: ByteArray, actual: ByteArray): String {
        if (actual.isEmpty()) return "未收到任何字节"
        val limit = minOf(expected.size, actual.size)
        for (i in 0 until limit) {
            if (expected[i] != actual[i]) {
                return "第 $i 字节不同：期望 0x${hex(expected[i])}，实际 0x${hex(actual[i])}；" +
                    "收到 ${actual.size}/${expected.size} B"
            }
        }
        return "长度不符：收到 ${actual.size}/${expected.size} B"
    }

    private fun hex(value: Byte): String =
        (value.toInt() and 0xFF).toString(16).padStart(2, '0').uppercase()
}
