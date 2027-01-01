package com.liqa.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * The Str.s(R.string.declinecallrec_001) button on a ringing notification. Declining must work without opening the app, so this
 * runs the one API call itself and clears the notification either way.
 */
class DeclineCallReceiver : BroadcastReceiver() {
    companion object { const val ACTION = "com.liqa.app.DECLINE_CALL" }

    override fun onReceive(context: Context, intent: Intent) {
        val callId = intent.getStringExtra(Push.EXTRA_CALL_ID) ?: return
        Push.cancelIncomingCall(context)
        val pending = goAsync()
        Thread {
            try { MerhabaSession.api(context)?.declineCall(callId) } catch (_: Throwable) { }
            finally { pending.finish() }
        }.apply { isDaemon = true }.start()
    }
}
