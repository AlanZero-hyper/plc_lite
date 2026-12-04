package com.plclite.capture

/**
 * Blocking receiver loop. It never calls write() on the serial port.
 *
 * The caller owns the port and runs this on a background thread. Every received byte is
 * appended to the raw file; UI callbacks are best-effort and never gate the file stream.
 */
fun interface CaptureInput {
    fun read(buffer: ByteArray, timeoutMs: Int): Int
}

class SerialCaptureEngine(
    private val input: CaptureInput,
    private val writer: CaptureFileWriter,
    private val config: CaptureConfig,
    private val startedAtMillis: Long,
    private val onFrame: (CapturedFrame) -> Unit = {},
    private val onStats: (CaptureStats) -> Unit = {},
    private val onError: (String) -> Unit = {},
    private val shouldStop: () -> Boolean = { false },
    private val clock: () -> Long = { System.nanoTime() },
) {
    fun run() {
        val startNanos = clock()
        val assembler = FrameAssembler(config.frameGapMs, config.maxFrameBytes)
        val buffer = ByteArray(READ_BUFFER_BYTES)
        var totalBytes = 0L
        var frameCount = 0L
        var lastStatsNanos = startNanos
        var error: String? = null

        fun emit(frame: CapturedFrame) {
            frameCount++
            writer.writeText(frame)
            runCatching { onFrame(frame) }
        }

        fun snapshot(errorText: String?): CaptureStats {
            val elapsedMs = ((clock() - startNanos) / 1_000_000L).coerceAtLeast(0L)
            val seconds = elapsedMs / 1_000.0
            return CaptureStats(
                totalBytes = totalBytes,
                frames = frameCount,
                startedAtMillis = startedAtMillis,
                elapsedMs = elapsedMs,
                bytesPerSecond = if (seconds > 0) totalBytes / seconds else 0.0,
                fileBytes = writer.rawBytes,
                error = errorText,
            )
        }

        try {
            while (!shouldStop()) {
                val n = input.read(buffer, READ_TIMEOUT_MS)
                val now = clock()
                if (n > 0) {
                    writer.writeRaw(buffer, n)
                    totalBytes += n
                    val frames = assembler.accept(
                        data = buffer,
                        length = n,
                        nowNanos = now,
                        epochMs = System.currentTimeMillis(),
                    )
                    frames.forEach { emit(it) }
                } else {
                    assembler.flushIfIdle(now)?.let { emit(it) }
                }

                if (now - lastStatsNanos >= STATS_INTERVAL_NANOS) {
                    lastStatsNanos = now
                    writer.flush()
                    runCatching { onStats(snapshot(error)) }
                }
            }
        } catch (t: Throwable) {
            error = t.message?.take(200)?.takeIf { it.isNotBlank() } ?: t.javaClass.simpleName
            runCatching { onError(error!!) }
        } finally {
            runCatching { assembler.flush()?.let { emit(it) } }
            runCatching { writer.flush() }
            val final = snapshot(error)
            runCatching { onStats(final) }
            writer.close()
        }
    }

    private companion object {
        const val READ_BUFFER_BYTES = 4 * 1024
        const val READ_TIMEOUT_MS = 50
        const val STATS_INTERVAL_NANOS = 250_000_000L
    }
}
