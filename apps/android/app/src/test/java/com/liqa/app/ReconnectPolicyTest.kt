package com.liqa.app

import org.junit.Assert.assertEquals
import org.junit.Test

class ReconnectPolicyTest {

    @Test fun aShortDropIsLeftToHealItself() {
        val p = ReconnectPolicy(graceMs = 3000)
        assertEquals(ReconnectPolicy.Action.NONE, p.onState("connected", 0).first)
        val (action, wait) = p.onState("disconnected", 1000)
        assertEquals(ReconnectPolicy.Action.SCHEDULE_RESTART, action)
        assertEquals(3000L, wait)
        // Coming back inside the grace period clears everything: no restart at all.
        assertEquals(ReconnectPolicy.Action.NONE, p.onState("connected", 2500).first)
        assertEquals(ReconnectPolicy.Action.SCHEDULE_RESTART, p.onState("disconnected", 6000).first)
    }

    @Test fun aLongDropRestartsIce() {
        val p = ReconnectPolicy(graceMs = 3000)
        p.onState("connected", 0)
        p.onState("disconnected", 0)
        val (action, wait) = p.onState("disconnected", 3500)
        assertEquals(ReconnectPolicy.Action.RESTART_NOW, action)
        assertEquals(0L, wait)
    }

    @Test fun restartsAreSpacedAndCapped() {
        val p = ReconnectPolicy(graceMs = 3000, maxAttempts = 2, backoffMs = 4000)
        p.onState("connected", 0)
        p.onState("disconnected", 0)
        assertEquals(ReconnectPolicy.Action.RESTART_NOW, p.onState("disconnected", 3000).first)   // attempt 1
        // Too soon for the second: it is scheduled instead of hammering the network.
        val (scheduled, wait) = p.onState("disconnected", 4000)
        assertEquals(ReconnectPolicy.Action.SCHEDULE_RESTART, scheduled)
        assertEquals(3000L, wait)
        assertEquals(ReconnectPolicy.Action.RESTART_NOW, p.onState("disconnected", 7000).first)   // attempt 2
        assertEquals(ReconnectPolicy.Action.GIVE_UP, p.onState("disconnected", 11000).first)
    }

    @Test fun aFailedConnectionRestartsImmediatelyThenGivesUp() {
        val p = ReconnectPolicy(maxAttempts = 1)
        p.onState("connected", 0)
        assertEquals(ReconnectPolicy.Action.RESTART_NOW, p.onState("failed", 100).first)
        assertEquals(ReconnectPolicy.Action.GIVE_UP, p.onState("failed", 200).first)
    }

    @Test fun recoveryClearsTheCounterSoTheNextDropStartsFresh() {
        val p = ReconnectPolicy(graceMs = 1000, maxAttempts = 1)
        p.onState("connected", 0)
        p.onState("disconnected", 0)
        assertEquals(ReconnectPolicy.Action.RESTART_NOW, p.onState("disconnected", 1500).first)
        assertEquals(ReconnectPolicy.Action.NONE, p.onState("connected", 2000).first)
        p.onState("disconnected", 5000)
        assertEquals(ReconnectPolicy.Action.RESTART_NOW, p.onState("disconnected", 6500).first)
    }
}
