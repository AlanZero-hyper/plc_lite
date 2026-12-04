package com.plclite.bench

/**
 * Minimal transport surface needed by [LoopbackRunner].
 *
 * Implemented by the Android USB port in production and by an in-memory fake in tests.
 */
interface LoopbackTransport {
    fun write(bytes: ByteArray, timeoutMs: Int)
    fun read(buffer: ByteArray, timeoutMs: Int): Int
    fun purge()
}

/**
 * Runs N request/echo transactions and records success, timeouts, corruption, and RTT.
 *
 * Blocking by design: the caller runs this on a background thread. [shouldStop] is checked
 * between transactions, so stopping takes at most one serial timeout (plus one in-flight
 * read), not the full test duration.
 */
class LoopbackRunner(
    private val transport: LoopbackTransport,
    private val target: Int,
    private val timeoutMs: Int = 500,
    private val frameSize: Int = LoopbackFrame.DEFAULT_SIZE,
    private val clock: () -> Long = { System.nanoTime() },
    private val sleeper: (Long) -> Unit = { Thread.sleep(it) },
) {

    init {
        require(target > 0) { "target must be positive" }
        require(timeoutMs > 0) { "timeout must be positive" }
    }

    fun run(
        shouldStop: () -> Boolean = { false },
        onProgress: (LoopbackStatsSnapshot) -> Unit = {},
        onLog: (String) -> Unit = {},
    ): LoopbackOutcome {
        val stats = LoopbackStats(target)
        val started = clock()
        var lastProgressAt = started
        var consecutiveFailures = 0
        var aborted = false
        var abortReason: String? = null

        runCatching { transport.purge() }
        onLog("开始：目标 $target 次，${frameSize} B/帧，超时 ${timeoutMs} ms")

        for (sequence in 1..target) {
            if (shouldStop()) {
                aborted = true
                abortReason = "用户停止"
                break
            }

            val payload = LoopbackFrame.build(sequence, frameSize)
            val rx = ByteArray(payload.size)
            val chunk = ByteArray(minOf(256, payload.size))
            var received = 0
            var timedOut = false
            val txStarted = clock()
            var failure: String? = null

            try {
                transport.write(payload, WRITE_TIMEOUT_MS)
                while (received < rx.size) {
                    val elapsedMs = ((clock() - txStarted) / 1_000_000L).toInt()
                    val remainingMs = timeoutMs - elapsedMs
                    if (remainingMs <= 0) {
                        timedOut = true
                        break
                    }
                    val ask = minOf(remainingMs, 100)
                    val n = transport.read(chunk, ask)
                    if (n <= 0) {
                        // A short read timeout is not the transaction deadline. Keep
                        // waiting until the remaining budget is exhausted.
                        continue
                    }
                    val copy = minOf(n, chunk.size, rx.size - received)
                    System.arraycopy(chunk, 0, rx, received, copy)
                    received += copy
                }

                if (timedOut || received < rx.size) {
                    failure = "超时（>${timeoutMs} ms）"
                } else if (!LoopbackFrame.matches(payload, rx)) {
                    failure = LoopbackFrame.mismatch(payload, rx)
                }
            } catch (e: Exception) {
                failure = e.message?.take(160)?.takeIf { it.isNotBlank() }
                    ?: e.javaClass.simpleName
            }

            val rtt = clock() - txStarted
            if (failure == null) {
                stats.record(success = true, rttNanos = rtt)
                consecutiveFailures = 0
            } else {
                stats.record(success = false, rttNanos = rtt, error = failure)
                consecutiveFailures++
                onLog("第 $sequence 次失败：$failure")
                runCatching { transport.purge() }
                if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
                    aborted = true
                    abortReason = "连续失败 $consecutiveFailures 次，已自动中止"
                    break
                }
                try {
                    sleeper(10)
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    aborted = true
                    abortReason = "线程被中断"
                    break
                }
            }

            val now = clock()
            if (sequence % PROGRESS_EVERY == 0 || now - lastProgressAt >= PROGRESS_INTERVAL_NANOS) {
                lastProgressAt = now
                onProgress(stats.snapshot((now - started) / 1_000_000L))
            }
        }

        val elapsed = (clock() - started) / 1_000_000L
        val snapshot = stats.snapshot(elapsed)
        onProgress(snapshot)
        if (aborted) {
            onLog("已中止：${abortReason ?: "未知原因"}（完成 ${snapshot.attempts}/${snapshot.target}）")
        } else {
            onLog("完成：${snapshot.attempts} 次，失败 ${snapshot.failures} 次")
        }
        return LoopbackOutcome(snapshot, aborted, abortReason)
    }

    private companion object {
        const val WRITE_TIMEOUT_MS = 1_000
        const val MAX_CONSECUTIVE_FAILURES = 20
        const val PROGRESS_EVERY = 25
        const val PROGRESS_INTERVAL_NANOS = 250_000_000L
    }
}
