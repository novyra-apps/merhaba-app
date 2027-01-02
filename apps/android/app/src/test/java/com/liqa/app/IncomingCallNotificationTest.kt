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
