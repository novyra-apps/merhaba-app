package com.liqa.app

import org.junit.Assert.assertEquals
import org.junit.Test

class SignalGateTest {
    @Test fun offerBeforeOpenIsBufferedThenDeliveredInOrder() {
        val got = mutableListOf<String>()
        val g = SignalGate<String> { got.add(it) }
        g.offer("offer"); g.offer("ice1"); g.offer("ice2")
        assertEquals(emptyList<String>(), got)
        g.open()
        assertEquals(listOf("offer", "ice1", "ice2"), got)
        g.offer("ice3")
        assertEquals(listOf("offer", "ice1", "ice2", "ice3"), got)
    }

    /** Defect 3: after "next", signals for the new peer must wait for the rebuilt connection. */
    @Test fun nextLifecycleBuffersAgainAndDropsStaleSignals() {
        val got = mutableListOf<String>()
        val g = SignalGate<String> { got.add(it) }
        g.open(); g.offer("A-offer")
        g.reset()                       // nextMatch()
        g.offer("B-offer")              // arrives before new peer connection
        assertEquals(listOf("A-offer"), got)
        g.close()                       // onMatched for peer B
        g.open()                        // startPeer finished
        assertEquals(listOf("A-offer", "B-offer"), got)
    }

    @Test fun resetDropsStaleQueued() {
        val got = mutableListOf<String>()
        val g = SignalGate<String> { got.add(it) }
        g.offer("stale"); g.reset(); g.open()
        assertEquals(emptyList<String>(), got)
    }
}
