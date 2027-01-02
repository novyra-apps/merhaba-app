package com.liqa.app

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The ring notification has to behave like a call, not like a notice: it stays in the shade until it
 * is answered or refused, it is allowed to take over the screen, and it never clears itself.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w390dp-h844dp-xhdpi")
class IncomingCallNotificationTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val nm get() = context.getSystemService(NotificationManager::class.java)

    private fun allowNotifications() {
        shadowOf(context).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        LocalStore(context).notificationsOn = true
    }

    @Test fun theRingIsOngoingAndNeverAutoCancels() {
        allowNotifications()
        Push.showIncomingCall(context, "call-1", "سارة")

        val posted = shadowOf(nm).allNotifications
        assertEquals("one notification for a call", 1, posted.size)
        val n = posted.first()
        assertTrue("a ring is ongoing", (n.flags and Notification.FLAG_ONGOING_EVENT) != 0)
        assertTrue("a ring must not clear on tap", (n.flags and Notification.FLAG_AUTO_CANCEL) == 0)
        assertEquals(Notification.CATEGORY_CALL, n.category)
        assertNotNull("a call wants the screen", n.fullScreenIntent)
        assertEquals("answer and decline", 2, n.actions.size)
    }

    /**
     * The accept button has to bring the app up itself: a receiver that starts an activity is what
     * Android 12+ refuses, and that is why the call screen never opened from the notification.
     */
    @Test fun theAnswerButtonOpensTheAppWithTheCallAndTheIntentToAnswer() {
        allowNotifications()
        Push.showIncomingCall(context, "call-7", "ليان")
        val n = shadowOf(nm).allNotifications.first()
        val answer = n.actions[0]
        val pi = answer.actionIntent
        val saved = shadowOf(pi).savedIntent
        assertEquals("the answer action opens the activity", MainActivity::class.java.name, saved.component?.className)
        assertEquals("call-7", saved.getStringExtra(Push.EXTRA_CALL_ID))
        assertTrue("the action carries the answer", saved.getBooleanExtra(Push.EXTRA_ACCEPT, false))
    }

    /** Only the ring that is over comes down: clearing a stale id must not wipe a newer ring. */
    @Test fun clearingTheWrongCallLeavesTheRingAlone() {
        allowNotifications()
        Push.showIncomingCall(context, "call-8", "هدى")
        Push.clearRing(context, "call-old")
        assertEquals("another call's clear does not touch this ring", 1, shadowOf(nm).allNotifications.size)
        Push.clearRing(context, "call-8")
        assertEquals("its own call clears it", 0, shadowOf(nm).allNotifications.size)
    }

    @Test fun aNoticeStillClearsWhenTappedAndNeedsNoScreen() {
        allowNotifications()
        Push.show(context, "message")

        val notice = shadowOf(nm).allNotifications.first()
        assertTrue("a notice clears when tapped", (notice.flags and Notification.FLAG_AUTO_CANCEL) != 0)
        assertNull("a notice does not take the screen", notice.fullScreenIntent)
    }

    @Test fun refusingTheRingTakesItAway() {
        allowNotifications()
        Push.showIncomingCall(context, "call-3", "عمر")
        assertEquals(1, shadowOf(nm).allNotifications.size)
        Push.cancelIncomingCall(context)
        assertEquals("a refused or answered call leaves no ring", 0, shadowOf(nm).allNotifications.size)
    }
}
