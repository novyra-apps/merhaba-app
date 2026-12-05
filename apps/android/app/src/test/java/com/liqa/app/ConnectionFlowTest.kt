package com.liqa.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeScheduler : FlowScheduler {
    var now = 0L
    private class Job(val at: Long, val action: () -> Unit) { var cancelled = false }
    private val jobs = mutableListOf<Job>()
    override fun schedule(delayMs: Long, action: () -> Unit): () -> Unit {
        val j = Job(now + delayMs, action); jobs += j
        return { j.cancelled = true }
    }
    fun advance(ms: Long) {
        val target = now + ms
        while (true) {
            val next = jobs.filter { !it.cancelled && it.at <= target }.minByOrNull { it.at } ?: break
            jobs.remove(next); now = next.at; next.action()
        }
        now = target
    }
}

class ConnectionFlowTest {
    private val sched = FakeScheduler()
    private var connects = 0
    private var disconnects = 0
    private val states = mutableListOf<ConnState>()
    private val flow = ConnectionFlow(sched, { connects++ }, { disconnects++ }, { states += it })

    @Test fun happyPathReachesQueued() {
        flow.start(); assertEquals(ConnPhase.Connecting, flow.state.phase)
        flow.onReady(); assertEquals(ConnPhase.Searching, flow.state.phase)
        flow.onQueued(); assertEquals(ConnPhase.Queued, flow.state.phase)
        flow.onMatched(); assertEquals(ConnPhase.Matched, flow.state.phase)
        assertEquals(1, connects)
    }

    @Test fun slowServerShowsWakingHintThenConnects() {
        flow.start()
        sched.advance(7_999); assertEquals(ConnPhase.Connecting, flow.state.phase)
        sched.advance(2); assertEquals(ConnPhase.Waking, flow.state.phase)
        flow.onReady(); assertEquals(ConnPhase.Searching, flow.state.phase)
        sched.advance(60_000); assertEquals(ConnPhase.Searching, flow.state.phase)
    }

    @Test fun coldStartDropIsRetriedAutomatically() {
        flow.start()
        flow.onError("connection_failed")
        assertEquals(ConnPhase.Waking, flow.state.phase)
        sched.advance(2_000)
        assertEquals(2, connects); assertEquals(2, flow.state.attempt)
        flow.onReady(); assertEquals(ConnPhase.Searching, flow.state.phase)
    }

    @Test fun closeBeforeReadyWithNoErrorIsRetriedNotLeftStuck() {
        flow.start(); flow.onClosed()
        assertEquals(ConnPhase.Waking, flow.state.phase)
        sched.advance(2_000); assertEquals(2, connects)
    }

    @Test fun givesUpAfterMaxAttemptsWithRetryableFailure() {
        flow.start()
        repeat(4) { flow.onError("connection_failed"); sched.advance(10_000) }
        assertEquals(ConnPhase.Failed, flow.state.phase)
        assertEquals(4, connects)
        assertTrue(flow.state.failure!!.retryable)
    }

    @Test fun serverRefusalsAreFinalAndNeverRetried() {
        for (code in listOf("auth_required", "not_allowed", "suspended", "banned")) {
            val f = ConnectionFlow(sched, { connects++ }, { disconnects++ }, { })
            val before = connects
            f.start(); f.onError(code)
            assertEquals(code, ConnPhase.Failed, f.state.phase)
            assertFalse(code, f.state.failure!!.retryable)
            sched.advance(60_000); assertEquals(code, before + 1, connects)
        }
    }

    @Test fun distinctMessagesPerRefusal() {
        val msgs = listOf("auth_required", "not_allowed", "suspended", "banned", "x").map { ServerErrors.failureFor(it).message }
        assertEquals(msgs.size, msgs.toSet().size)
    }

    @Test fun dropWhileQueuedIsAFailureNotAStaleLabel() {
        flow.start(); flow.onReady(); flow.onQueued(); flow.onClosed()
        assertEquals(ConnPhase.Failed, flow.state.phase); assertNotNull(flow.state.failure)
    }

    @Test fun cancelStopsPendingRetry() {
        flow.start(); flow.onError("connection_failed"); flow.cancel()
        sched.advance(60_000)
        assertEquals(1, connects); assertEquals(ConnPhase.Idle, flow.state.phase)
    }

    @Test fun lateCallbacksAfterMatchOrFailureAreIgnored() {
        flow.start(); flow.onReady(); flow.onQueued(); flow.onMatched()
        flow.onClosed(); flow.onError("connection_failed")
        assertEquals(ConnPhase.Matched, flow.state.phase)
    }
}
