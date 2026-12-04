package com.plclite.capture

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameAssemblerTest {

    @Test
    fun idleGapFlushesAndNextFrameRecordsGap() {
        val assembler = FrameAssembler(gapMs = 20)
        val first = assembler.accept(
            data = byteArrayOf(0x01, 0x02, 0x03),
            length = 3,
            nowNanos = 1_000_000_000L,
            epochMs = 1_000L,
        )
        assertTrue(first.isEmpty())

        val flushed = assembler.flushIfIdle(1_100_000_000L)
        assertEquals(3, flushed!!.size)
        assertEquals(0, flushed.gapMs)
        assertArrayEquals(byteArrayOf(0x01, 0x02, 0x03), flushed.bytes)

        assembler.accept(
            data = byteArrayOf(0x04, 0x05),
            length = 2,
            nowNanos = 1_200_000_000L,
            epochMs = 2_000L,
        )
        val second = assembler.flush()!!
        assertEquals(2, second.size)
        assertEquals(200, second.gapMs)
        assertEquals(1L, second.sequence)
    }

    @Test
    fun maxSizeSplitsAContinuousChunk() {
        val assembler = FrameAssembler(gapMs = 20, maxFrameBytes = 8)
        val data = ByteArray(20) { it.toByte() }

        val frames = assembler.accept(data, data.size, 5_000_000_000L, 9_000L)

        assertEquals(2, frames.size)
        assertEquals(8, frames[0].size)
        assertEquals(8, frames[1].size)
        val tail = assembler.flush()!!
        assertEquals(4, tail.size)
        assertEquals(2L, tail.sequence)
    }

    @Test
    fun aGapInsideOneReadSplitsBeforeAppending() {
        val assembler = FrameAssembler(gapMs = 20, maxFrameBytes = 64)
        assembler.accept(byteArrayOf(1, 2), 2, 1_000_000_000L, 100L)

        val frames = assembler.accept(byteArrayOf(3, 4, 5), 3, 1_100_000_000L, 200L)

        assertEquals(1, frames.size)
        assertEquals(2, frames[0].size)
        val second = assembler.flush()!!
        assertEquals(3, second.size)
        assertArrayEquals(byteArrayOf(3, 4, 5), second.bytes)
    }

    @Test
    fun emptyAssemblerFlushesNothing() {
        val assembler = FrameAssembler(gapMs = 20)
        assertNull(assembler.flush())
        assertNull(assembler.flushIfIdle(9_999_999_999L))
    }
}
