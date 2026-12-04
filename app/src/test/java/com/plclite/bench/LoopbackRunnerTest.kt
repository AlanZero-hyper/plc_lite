package com.plclite.bench

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LoopbackRunnerTest {

    @Test
    fun echoTransportCompletesAllTransactions() {
        val transport = EchoTransport()
        val outcome = LoopbackRunner(transport, target = 100).run()

        assertEquals(LoopbackVerdict.PASS, outcome.verdict)
        assertEquals(100, outcome.snapshot.attempts)
        assertEquals(100, outcome.snapshot.successes)
        assertEquals(0, outcome.snapshot.failures)
        assertFalse(outcome.aborted)
    }

    @Test
    fun persistentCorruptionAbortsAfterConsecutiveFailureLimit() {
        val transport = EchoTransport(corruptEveryRead = true)
        val outcome = LoopbackRunner(transport, target = 100).run()

        assertEquals(LoopbackVerdict.ABORTED, outcome.verdict)
        assertTrue(outcome.aborted)
        assertEquals(20, outcome.snapshot.attempts)
        assertEquals(20, outcome.snapshot.failures)
    }

    @Test
    fun stopRequestEndsAfterCurrentTransaction() {
        val transport = EchoTransport()
        var reads = 0
        val outcome = LoopbackRunner(transport, target = 100).run(
            shouldStop = {
                if (reads >= 5) true else {
                    reads++
                    false
                }
            },
        )

        assertEquals(LoopbackVerdict.ABORTED, outcome.verdict)
        assertEquals(5, outcome.snapshot.attempts)
        assertTrue(outcome.aborted)
    }

    @Test
    fun readTimeoutIsRecordedAsFailure() {
        val transport = EchoTransport(neverRespond = true)
        val outcome = LoopbackRunner(transport, target = 1, timeoutMs = 20).run()

        assertEquals(1, outcome.snapshot.attempts)
        assertEquals(1, outcome.snapshot.failures)
        assertTrue(outcome.snapshot.firstFailure!!.contains("超时"))
    }

    private class EchoTransport(
        private val corruptEveryRead: Boolean = false,
        private val neverRespond: Boolean = false,
    ) : LoopbackTransport {
        private var lastWrite: ByteArray? = null
        private var reads = 0

        override fun write(bytes: ByteArray, timeoutMs: Int) {
            lastWrite = bytes.copyOf()
        }

        override fun read(buffer: ByteArray, timeoutMs: Int): Int {
            if (neverRespond) return 0
            reads++
            val payload = lastWrite ?: return 0
            val copy = payload.copyOf()
            if (corruptEveryRead) copy[0] = (copy[0] + 1).toByte()
            val n = minOf(copy.size, buffer.size)
            System.arraycopy(copy, 0, buffer, 0, n)
            return n
        }

        override fun purge() = Unit
    }
}
