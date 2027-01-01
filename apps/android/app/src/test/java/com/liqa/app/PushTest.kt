package com.liqa.app

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w390dp-h844dp-xhdpi")
class PushTest {
    @Test fun pushIsOffWithoutAnApiKey() { assertFalse(Push.configured("")); assertFalse(Push.configured("  ")); assertTrue(Push.configured("k")) }
    @Test fun channelMatchesTheServer() {
        assertEquals("merhaba_notices", Push.CHANNEL_ID)
        // The server sends a data-only message on purpose: the app draws the notice itself, on this
        // channel, so it can honour its own switch and use the phone's language. A notification block
        // on the server would bypass both.
        val server = java.io.File("../../server/src/notify.ts").takeIf { it.exists() }?.readText()
        if (server != null) {
            assertTrue(server.contains("priority: 'HIGH'"))
            assertFalse(server.contains("notification: {"))
        }
    }
    @Test fun lockScreenTextIsGeneric() { assertFalse(Push.GENERIC_TEXT.contains("حظر")); assertFalse(Push.GENERIC_TEXT.contains("إيقاف")); assertTrue(Push.GENERIC_TEXT.length < 30) }
}
