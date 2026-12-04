package com.plclite.bench

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LoopbackFrameTest {

    @Test
    fun frameHasMagicAndSequence() {
        val frame = LoopbackFrame.build(sequence = 7, size = 32)

        assertEquals(32, frame.size)
        assertEquals('P'.code.toByte(), frame[0])
        assertEquals('L'.code.toByte(), frame[1])
        assertEquals('C'.code.toByte(), frame[2])
        assertEquals('1'.code.toByte(), frame[3])
        assertEquals(7, (frame[4].toInt() and 0xFF))
        assertEquals(0, (frame[5].toInt() and 0xFF))
    }

    @Test
    fun frameIsDeterministicForSameSequence() {
        assertTrue(
            LoopbackFrame.build(42).contentEquals(LoopbackFrame.build(42)),
        )
    }

    @Test
    fun differentSequencesProduceDifferentPayloads() {
        assertFalse(
            LoopbackFrame.build(1).contentEquals(LoopbackFrame.build(2)),
        )
    }

    @Test
    fun mismatchReportsFirstDifferentByte() {
        val expected = LoopbackFrame.build(3)
        val actual = expected.copyOf()
        actual[10] = (actual[10] + 1).toByte()

        val message = LoopbackFrame.mismatch(expected, actual)

        assertTrue(message.contains("第 10 字节不同"))
    }

    @Test
    fun mismatchedLengthIsReported() {
        val expected = LoopbackFrame.build(3)
        val actual = expected.copyOf(10)

        val message = LoopbackFrame.mismatch(expected, actual)

        assertTrue(message.contains("长度不符"))
    }
}
