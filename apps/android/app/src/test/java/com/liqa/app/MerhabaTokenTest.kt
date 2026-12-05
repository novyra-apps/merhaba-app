package com.liqa.app

import org.junit.Assert.*
import org.junit.Test
import java.util.Base64

class MerhabaTokenTest {
    private fun jwt(expSec: Long): String {
        val e = Base64.getUrlEncoder().withoutPadding()
        return e.encodeToString("""{"alg":"HS256"}""".toByteArray()) + "." + e.encodeToString("""{"sub":"u","exp":$expSec}""".toByteArray()) + ".sig"
    }
    @Test fun readsExpiry() { assertEquals(1_000_000L, jwtExpiresAtMs(jwt(1000))); assertEquals(0L, jwtExpiresAtMs("garbage")) }
    @Test fun validTokenIsReturnedWithoutRefresh() {
        val store = MemoryTokenStore(MTokens(jwt(10_000), "R"))
        val api = MerhabaApi("http://127.0.0.1:1", store)    // unreachable: a refresh attempt would fail
        assertEquals(jwt(10_000), api.freshAccessToken(60, nowMs = 5_000_000))
    }
    @Test fun expiringTokenTriggersRefreshAndFailureReturnsNull() {
        val store = MemoryTokenStore(MTokens(jwt(10_000), "R"))
        val api = MerhabaApi("http://127.0.0.1:1", store)
        assertNull(api.freshAccessToken(60, nowMs = 9_990_000))   // within the skew, refresh cannot reach the server
        assertNotNull(store.tokens)                                // network trouble keeps the tokens
    }
    @Test fun signedOutHasNoToken() { assertNull(MerhabaApi("http://x", MemoryTokenStore()).freshAccessToken()) }
    @Test fun signalingUrlFromApiBase() {
        assertEquals("wss://api.example.com/ws", merhabaSignalingUrl("https://api.example.com/"))
        assertEquals("ws://192.168.1.5:8080/ws", merhabaSignalingUrl("http://192.168.1.5:8080"))
    }
}
