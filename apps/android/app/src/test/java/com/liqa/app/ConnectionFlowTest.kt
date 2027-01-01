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
        // A plain JVM test has no Context, so compare the resource each code maps to.
        val ids = listOf("auth_required", "not_allowed", "suspended", "banned", "x").map { ServerErrors.failureFor(it).messageId }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test fun dropWhileQueuedHealsItselfAndRejoinsTheQueue() {
        flow.start(); flow.onReady(); flow.onQueued()
        flow.onClosed()
        assertEquals(ConnPhase.Queued, flow.state.phase)
        assertTrue(flow.state.reconnecting)
        assertEquals(1, flow.state.reconnectAttempt)
        sched.advance(1_000)
        assertEquals(2, connects)
        flow.onReady()
        assertEquals(ConnPhase.Searching, flow.state.phase)
        assertFalse(flow.state.reconnecting)
        assertFalse(flow.resumingCall)
    }

    @Test fun dropWhileSearchingBacksOffOneTwoFourEight() {
        flow.start(); flow.onReady()
        val gaps = mutableListOf<Long>()
        repeat(4) {
            flow.onClosed()
            val before = connects
            var waited = 0L
            while (connects == before && waited < 20_000) { sched.advance(500); waited += 500 }
            gaps += waited
            assertEquals(ConnPhase.Searching, flow.state.phase)
            assertTrue(flow.state.reconnecting)
        }
        assertEquals(listOf(1_000L, 2_000L, 4_000L, 8_000L), gaps)
    }

    @Test fun dropWhileSearchingStopsAfterTheLadderWithARetryableFailure() {
        flow.start(); flow.onReady()
        repeat(11) { flow.onClosed(); sched.advance(20_000) }
        assertEquals(ConnPhase.Failed, flow.state.phase)
        assertTrue(flow.state.failure!!.retryable)
        val connectsAtGiveUp = connects
        sched.advance(120_000)
        assertEquals(connectsAtGiveUp, connects)
    }

    @Test fun dropDuringACallIsHealedWithoutLeavingTheCall() {
        flow.start(); flow.onReady(); flow.onQueued(); flow.onMatched()
        flow.onClosed()
        assertEquals(ConnPhase.Matched, flow.state.phase)
        assertTrue(flow.state.reconnecting)
        sched.advance(1_000)
        assertEquals(2, connects)
        flow.onReady()
        assertEquals(ConnPhase.Matched, flow.state.phase)
        assertTrue(flow.resumingCall)
        assertFalse(flow.state.reconnecting)
    }

    @Test fun aCallWhoseSignalingNeverCameBackStaysUpAndSaysSo() {
        flow.start(); flow.onReady(); flow.onQueued(); flow.onMatched()
        repeat(11) { flow.onClosed(); sched.advance(20_000) }
        assertEquals(ConnPhase.Matched, flow.state.phase)
        assertTrue(flow.state.signalingDown)
        assertFalse(flow.state.reconnecting)
    }

    @Test fun cancelStopsPendingRetry() {
        flow.start(); flow.onError("connection_failed"); flow.cancel()
        sched.advance(60_000)
        assertEquals(1, connects); assertEquals(ConnPhase.Idle, flow.state.phase)
    }

    @Test fun lateCallbacksAfterFailureAreIgnored() {
        flow.start()
        repeat(4) { flow.onError("connection_failed"); sched.advance(10_000) }
        assertEquals(ConnPhase.Failed, flow.state.phase)
        flow.onClosed(); flow.onError("connection_failed")
        assertEquals(ConnPhase.Failed, flow.state.phase)
    }
}
