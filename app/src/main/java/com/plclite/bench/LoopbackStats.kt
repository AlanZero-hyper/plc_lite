package com.plclite.bench

import kotlin.math.ceil

enum class LoopbackVerdict { IDLE, RUNNING, PASS, FAIL, ABORTED }

data class LoopbackStatsSnapshot(
    val target: Int,
    val attempts: Int,
    val successes: Int,
    val failures: Int,
    val errorRate: Double,
    val p50Ms: Double?,
    val p95Ms: Double?,
    val p99Ms: Double?,
    val minMs: Double?,
    val maxMs: Double?,
    val avgMs: Double?,
    val elapsedMs: Long,
    val throughput: Double,
    val firstFailure: String?,
    val lastFailure: String?,
    val errorCounts: Map<String, Int>,
) {
    val progress: Float
        get() = if (target <= 0) 0f else (attempts.toFloat() / target).coerceIn(0f, 1f)

    val verdict: LoopbackVerdict
        get() = when {
            attempts == 0 -> LoopbackVerdict.IDLE
            attempts < target -> LoopbackVerdict.RUNNING
            errorRate < PASS_ERROR_RATE -> LoopbackVerdict.PASS
            else -> LoopbackVerdict.FAIL
        }

    companion object {
        const val PASS_ERROR_RATE = 0.001
    }
}

data class LoopbackOutcome(
    val snapshot: LoopbackStatsSnapshot,
    val aborted: Boolean,
    val abortReason: String?,
) {
    val verdict: LoopbackVerdict
        get() = if (aborted) LoopbackVerdict.ABORTED else snapshot.verdict
}

/**
 * Accumulates D2 transaction results.
 *
 * Latencies are recorded only for successful transactions; failures are accounted for
 * separately in [errorRate] and [errorCounts]. This prevents timeouts from silently
 * making a broken link look "fast".
 */
class LoopbackStats(val target: Int) {

    init {
        require(target > 0) { "target must be positive" }
    }

    private val latenciesNanos = ArrayList<Long>(target)
    private val errors = LinkedHashMap<String, Int>()

    var attempts: Int = 0
        private set
    var successes: Int = 0
        private set
    var failures: Int = 0
        private set

    var firstFailure: String? = null
        private set
    var lastFailure: String? = null
        private set

    fun record(success: Boolean, rttNanos: Long, error: String? = null) {
        attempts++
        if (success) {
            successes++
            latenciesNanos += rttNanos.coerceAtLeast(0)
        } else {
            failures++
            val label = error?.takeIf { it.isNotBlank() } ?: "未知错误"
            errors[label] = (errors[label] ?: 0) + 1
            if (firstFailure == null) firstFailure = label
            lastFailure = label
        }
    }

    fun snapshot(elapsedMs: Long): LoopbackStatsSnapshot {
        val sorted = latenciesNanos.sorted()
        val p50 = percentileMs(sorted, 50.0)
        val p95 = percentileMs(sorted, 95.0)
        val p99 = percentileMs(sorted, 99.0)
        val min = sorted.firstOrNull()?.div(1_000_000.0)
        val max = sorted.lastOrNull()?.div(1_000_000.0)
        val avg = if (sorted.isEmpty()) null else sorted.average() / 1_000_000.0
        val safeElapsed = elapsedMs.coerceAtLeast(0)
        val rate = if (attempts == 0) 0.0 else failures.toDouble() / attempts
        val throughput = if (safeElapsed <= 0) 0.0 else attempts * 1_000.0 / safeElapsed
        return LoopbackStatsSnapshot(
            target = target,
            attempts = attempts,
            successes = successes,
            failures = failures,
            errorRate = rate,
            p50Ms = p50,
            p95Ms = p95,
            p99Ms = p99,
            minMs = min,
            maxMs = max,
            avgMs = avg,
            elapsedMs = safeElapsed,
            throughput = throughput,
            firstFailure = firstFailure,
            lastFailure = lastFailure,
            errorCounts = LinkedHashMap(errors),
        )
    }

    private fun percentileMs(sorted: List<Long>, percentile: Double): Double? {
        if (sorted.isEmpty()) return null
        // Nearest-rank percentile: p95 of 100 samples is sample #95, not an interpolation.
        val rank = ceil(percentile / 100.0 * sorted.size).toInt().coerceIn(1, sorted.size)
        return sorted[rank - 1] / 1_000_000.0
    }
}
