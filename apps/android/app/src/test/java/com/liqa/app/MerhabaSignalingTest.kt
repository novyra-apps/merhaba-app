package com.liqa.app

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class MerhabaSignalingTest {
    @Test fun parsesMerhabaMatched() {
        val m = SignalingClient.Matched.parse(JSONObject("""{"type":"matched","session":"s-1","initiator":true,"peer":{"id":"u-2","displayName":"Sara","country":"DE","gender":null}}"""))
        assertEquals("s-1", m.room); assertTrue(m.initiator); assertEquals("Sara", m.peerName); assertEquals("u-2", m.peerSub)
        val info = PeerInfo.fromJson(m.peerJson)
        assertEquals("Sara", info.name); assertEquals("DE", info.country); assertTrue(info.hasProfile)
    }
    @Test fun stillParsesLiqaMatched() {
        val m = SignalingClient.Matched.parse(JSONObject("""{"type":"matched","room":"room-7","initiator":false,"peer":{"name":"Omar","sub":"g:1"}}"""))
        assertEquals("room-7", m.room); assertFalse(m.initiator); assertEquals("Omar", m.peerName); assertEquals("g:1", m.peerSub)
    }
    @Test fun missingPeerFallsBackToGuest() {
        val m = SignalingClient.Matched.parse(JSONObject("""{"type":"matched","session":"s","initiator":true}"""))
        assertEquals("ضيف", m.peerName); assertEquals("", m.peerSub)
    }
}
