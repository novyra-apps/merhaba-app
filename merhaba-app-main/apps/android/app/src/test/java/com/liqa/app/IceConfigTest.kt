package com.liqa.app

import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test

class IceConfigTest {
    @Test fun parsesTurnWithCreds() {
        val r = IceConfig.parse(JSONArray("""[{"urls":["turn:a.example:443?transport=tcp","turns:a.example:443"],"username":"u","credential":"p"}]"""))
        assertEquals(1, r.size); assertEquals(2, r[0].urls.size); assertEquals("u", r[0].username)
    }
    @Test fun dropsTurnWithoutCreds() { assertTrue(IceConfig.parse(JSONArray("""[{"urls":"turn:a.example:3478"}]""")).isEmpty()) }
    @Test fun dropsBadSchemes() { assertTrue(IceConfig.parse(JSONArray("""[{"urls":"http://evil"}]""")).isEmpty()) }
    @Test fun nullIsEmpty() { assertTrue(IceConfig.parse(null).isEmpty()) }
    @Test fun stunNeedsNoCreds() { assertEquals(1, IceConfig.parse(JSONArray("""[{"urls":"stun:s.example:3478"}]""")).size) }
}
