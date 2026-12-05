package com.liqa.app

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class CallMessagesTest {
    private fun rt(m: CallMsg) = CallWire.decode(CallWire.encode(m))

    @Test fun roundTrips() {
        assertEquals(CallMsg.Chat("مرحبا"), rt(CallMsg.Chat("مرحبا")))
        assertEquals(CallMsg.Gift("🌹"), rt(CallMsg.Gift("🌹")))
        assertEquals(CallMsg.Cam(false), rt(CallMsg.Cam(false)))
        assertEquals(CallMsg.Heart(0.25f, 0.75f), rt(CallMsg.Heart(0.25f, 0.75f)))
    }

    @Test fun hostileOrMalformedInputIsDropped() {
        listOf("", "not json", "[]", "{}", """{"t":"chat"}""", """{"t":"chat","x":"   "}""", """{"t":"gift","e":"💰"}""", """{"t":"gift","e":"<script>"}""",
            """{"t":"cam"}""", """{"t":"heart","x":1}""", """{"t":"unknown"}""", "x".repeat(3000)).forEach { assertNull(it, CallWire.decode(it)) }
    }

    @Test fun chatIsCappedAndHeartsAreClamped() {
        val long = JSONObject().put("t", "chat").put("x", "a".repeat(2000)).toString().take(2000)
        val m = CallWire.decode(JSONObject().put("t", "chat").put("x", "b".repeat(600)).toString()) as CallMsg.Chat
        assertEquals(CallWire.MAX_CHAT, m.text.length)
        assertNotNull(long)
        assertEquals(CallMsg.Heart(1f, 0f), CallWire.decode("""{"t":"heart","x":9,"y":-3}"""))
    }

    @Test fun onlyFreeGiftsExist() { assertEquals(listOf("🌹", "❤️", "⭐", "🎉"), CallWire.Gifts) }

    @Test fun peerInfoParsesSavedProfileFactsAndFlag() {
        val p = PeerInfo.fromJson(JSONObject("""{"id":"ab12ab12ab12ab12","name":"Sara","gender":"female","age":24,"country":"TR","interests":["Music"],"sub":"x"}"""))
        assertTrue(p.hasProfile); assertEquals(24, p.age); assertEquals("TR", p.country); assertEquals(listOf("Music"), p.interests)
        assertEquals("\uD83C\uDDF9\uD83C\uDDF7", flagEmoji("tr")); assertEquals("", flagEmoji("T")); assertEquals("", flagEmoji("1Z")); assertEquals("", flagEmoji(null))
        assertEquals("♀", genderMark("female")); assertEquals("♂", genderMark("male")); assertEquals("", genderMark("other"))
    }

    @Test fun peerWithoutSavedProfileHasNoId() {
        val p = PeerInfo.fromJson(JSONObject("""{"name":"G","gender":"male","region":"world"}"""))
        assertFalse(p.hasProfile); assertEquals(0, p.age); assertNull(p.country)
    }
}
