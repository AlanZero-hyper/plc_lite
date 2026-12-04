package com.plclite.bench

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LoopbackStatsTest {

    @Test
    fun nearestRankPercentilesUseSortedSuccessfulLatencies() {
        val stats = LoopbackStats(100)
        for (ms in 1..100) {
            stats.record(success = true, rttNanos = ms * 1_000_000L)
        }

        val snapshot = stats.snapshot(elapsedMs = 1_000)

        assertEquals(50.0, snapshot.p50Ms!!, 0.0001)
        assertEquals(95.0, snapshot.p95Ms!!, 0.0001)
        assertEquals(99.0, snapshot.p99Ms!!, 0.0001)
        assertEquals(1.0, snapshot.minMs!!, 0.0001)
        assertEquals(100.0, snapshot.maxMs!!, 0.0001)
        assertEquals(50.5, snapshot.avgMs!!, 0.0001)
        assertEquals(100.0, snapshot.throughput, 0.0001)
    }

    @Test
    fun tenFailuresInTenThousandIsExactlyTheThresholdAndFails() {
        val stats = statsWith(successes = 9_990, failures = 10)

        val snapshot = stats.snapshot(elapsedMs = 10_000)

        assertEquals(0.001, snapshot.errorRate, 0.0000001)
        assertEquals(LoopbackVerdict.FAIL, snapshot.verdict)
    }

    @Test
    fun oneFailureInTenThousandPasses() {
        val stats = statsWith(successes = 9_999, failures = 1)

        val snapshot = stats.snapshot(elapsedMs = 10_000)

        assertEquals(LoopbackVerdict.PASS, snapshot.verdict)
        assertEquals(1, snapshot.failures)
    }

    @Test
    fun incompleteSampleIsRunningNotPass() {
        val stats = LoopbackStats(10_000)
        repeat(100) { stats.record(success = true, rttNanos = 1_000_000L) }

        assertEquals(LoopbackVerdict.RUNNING, stats.snapshot(100).verdict)
    }

    @Test
    fun timeoutDoesNotPolluteSuccessfulLatency() {
        val stats = LoopbackStats(10)
        stats.record(success = true, rttNanos = 2_000_000L)
        stats.record(success = false, rttNanos = 500_000_000L, error = "超时")

        val snapshot = stats.snapshot(1_000)

        assertEquals(2.0, snapshot.p50Ms!!, 0.0001)
        assertEquals(2.0, snapshot.maxMs!!, 0.0001)
        assertEquals(1, snapshot.failures)
        assertEquals("超时", snapshot.firstFailure)
    }

    @Test
    fun emptyStatsHaveNoLatencyAndNoVerdict() {
        val snapshot = LoopbackStats(10).snapshot(0)

        assertNull(snapshot.p50Ms)
        assertEquals(0, snapshot.attempts)
        assertEquals(LoopbackVerdict.IDLE, snapshot.verdict)
    }

    private fun statsWith(successes: Int, failures: Int): LoopbackStats {
        val stats = LoopbackStats(successes + failures)
        repeat(successes) { stats.record(true, 1_000_000L) }
        repeat(failures) { stats.record(false, 500_000_000L, "超时") }
        return stats
    }
}
