package com.plclite.capture

/**
 * Splits a raw byte stream into display frames by idle gap or maximum size.
 *
 * A "frame" here is only a burst boundary. Real Modbus framing needs a protocol
 * decoder and will be added in D3; this class must not be presented as one.
 */
class FrameAssembler(
    gapMs: Int,
    private val maxFrameBytes: Int = 512,
) {
    private val gapNanos = gapMs.toLong() * 1_000_000L
    private val buffer = ByteArray(maxFrameBytes)
    private var size = 0
    private var firstNanos = 0L
    private var firstEpochMs = 0L
    private var lastNanos = 0L
    private var previousEndNanos = 0L
    private var sequence = 0L

    init {
        require(gapMs in 1..2_000) { "gapMs must be 1..2000" }
        require(maxFrameBytes >= 8) { "maxFrameBytes must be >= 8" }
    }

    fun accept(
        data: ByteArray,
        length: Int,
        nowNanos: Long,
        epochMs: Long,
    ): List<CapturedFrame> {
        val n = minOf(length, data.size)
        if (n <= 0) return emptyList()
        val out = ArrayList<CapturedFrame>(2)
        var offset = 0
        while (offset < n) {
            if (size > 0 && nowNanos - lastNanos > gapNanos) {
                out += flushFrame()
            }
            if (size == 0) {
                firstNanos = nowNanos
                firstEpochMs = epochMs
            }
            val copy = minOf(maxFrameBytes - size, n - offset)
            System.arraycopy(data, offset, buffer, size, copy)
            size += copy
            lastNanos = nowNanos
            offset += copy
            if (size == maxFrameBytes) {
                out += flushFrame()
            }
        }
        return out
    }

    fun flushIfIdle(nowNanos: Long): CapturedFrame? {
        if (size == 0) return null
        if (nowNanos - lastNanos <= gapNanos) return null
        return flushFrame()
    }

    fun flush(): CapturedFrame? {
        if (size == 0) return null
        return flushFrame()
    }

    private fun flushFrame(): CapturedFrame {
        val gap = if (previousEndNanos == 0L) {
            0
        } else {
            ((firstNanos - previousEndNanos) / 1_000_000L).coerceAtLeast(0L).toInt()
        }
        val frame = CapturedFrame(
            sequence = sequence++,
            startedAtMillis = firstEpochMs,
            gapMs = gap,
            bytes = buffer.copyOf(size),
        )
        previousEndNanos = lastNanos
        size = 0
        return frame
    }
}
