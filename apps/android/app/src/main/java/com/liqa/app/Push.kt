package com.liqa.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * Push for account notices. The server sends the notice type and nothing else: the Arabic words live
 * here, so the phone can honour the user's own switch and never shows a text nobody wrote for it.
 */
object Push {
    const val CHANNEL_ID = "merhaba_notices"
    /** Calls get their own high-importance channel: a ring must not wait behind a like. */
    const val CHANNEL_CALLS = "merhaba_calls"
    const val EXTRA_CALL_ID = "callId"
    /** Set on the accept action: the activity that opens must answer the call, not just show it. */
    const val EXTRA_ACCEPT = "call_accept"
    private const val CALL_NOTIFICATION_ID = 3001
    /** A second request code, so the accept intent never overwrites the plain open intent. */
    private const val ACCEPT_REQUEST = 3002
    val GENERIC_TITLE = Str.s(R.string.push_001)
    val GENERIC_TEXT = Str.s(R.string.noticepoll_001)

    /** Title and body per notice type. An unknown type falls back to the generic line. */
    private val TEXTS = mapOf(
        "message" to (Str.s(R.string.push_002) to Str.s(R.string.push_003)),
        "post_like" to (Str.s(R.string.push_004) to Str.s(R.string.push_005)),
        "post_comment" to (Str.s(R.string.push_006) to Str.s(R.string.push_007)),
        "friend_request" to (Str.s(R.string.push_008) to Str.s(R.string.push_009)),
        "friend_accepted" to (Str.s(R.string.push_010) to Str.s(R.string.push_011)),
        "invite_claimed" to (Str.s(R.string.push_012) to Str.s(R.string.push_013)),
        "sanction" to (Str.s(R.string.push_014) to Str.s(R.string.push_015)),
        "appeal" to (Str.s(R.string.push_016) to Str.s(R.string.push_017)),
        "report" to (Str.s(R.string.push_018) to Str.s(R.string.push_019)),
    )

    fun textFor(type: String?): Pair<String, String> = TEXTS[type] ?: (GENERIC_TITLE to GENERIC_TEXT)

    /** Push is configured only when a Firebase API key was supplied at build time. */
    fun configured(apiKey: String = BuildConfig.FIREBASE_API_KEY) = apiKey.isNotBlank()

    fun init(context: Context): Boolean {
        if (!configured()) return false
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context, FirebaseOptions.Builder()
                .setApiKey(BuildConfig.FIREBASE_API_KEY).setApplicationId(BuildConfig.FIREBASE_APP_ID)
                .setProjectId(BuildConfig.FIREBASE_PROJECT_ID).setGcmSenderId(BuildConfig.FIREBASE_SENDER_ID).build())
        }
        ensureChannel(context)
        return true
    }

    fun ensureCallChannel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL_CALLS, Str.s(R.string.push_020), NotificationManager.IMPORTANCE_HIGH).apply {
            lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
            enableVibration(true)
            setSound(
                android.provider.Settings.System.DEFAULT_NOTIFICATION_URI,
                android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build(),
            )
        })
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, Str.s(R.string.push_021), NotificationManager.IMPORTANCE_DEFAULT).apply {
            lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
        })
    }

    /** Whether the phone lets this app post at all. Asking for it is the caller's job. */
    fun hasPermission(context: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** The permission and the owner's own switch in Settings, both. */
    fun canPost(context: Context) = LocalStore(context).notificationsOn && hasPermission(context)

    /**
     * Why a ring would be dropped on this phone, or null when it can be drawn. A ring that is thrown
     * away silently is the bug this names: the reason goes to the server with the ring's own id.
     */
    fun whySilent(context: Context): String? {
        if (!hasPermission(context)) return "no_permission"
        if (!LocalStore(context).notificationsOn) return "channel_off"
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = context.getSystemService(NotificationManager::class.java)?.getNotificationChannel(CHANNEL_CALLS)
            if (ch == null || ch.importance == NotificationManager.IMPORTANCE_NONE) return "channel_off"
        }
        return null
    }

    /** Gets the device token and tells the server. Call after sign-in. Must run off the main thread for the server call. */
    fun register(context: Context, api: MerhabaApi) {
        if (!init(context)) return
        FirebaseMessaging.getInstance().token.addOnSuccessListener { t ->
            if (!t.isNullOrBlank()) Thread { api.registerDevice(t) }.start()
        }
    }

    /** The call the notification currently on screen belongs to, so only that ring gets cleared. */
    @Volatile private var ringCallId: String? = null

    fun showGeneric(context: Context) = show(context, null)

    /**
     * A friend is ringing. Full screen when the phone allows it, and a heads-up with two buttons when it
     * does not: a refused full-screen intent must never cost the call, only the jump to the front.
     */
    fun showIncomingCall(context: Context, callId: String, name: String?) {
        if (!canPost(context)) return
        ensureCallChannel(context)
        val open = PendingIntent.getActivity(context, CALL_NOTIFICATION_ID, Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_CALL_ID, callId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        // Accepting is a tap on the notification, so the system lets the app come to the front for it:
        // the activity opens and the extra tells it to answer this exact call. No receiver in between,
        // because a receiver starting an activity is what Android 12+ refuses.
        val accept = PendingIntent.getActivity(context, ACCEPT_REQUEST, Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_CALL_ID, callId).putExtra(EXTRA_ACCEPT, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val decline = PendingIntent.getBroadcast(context, CALL_NOTIFICATION_ID, Intent(context, DeclineCallReceiver::class.java)
            .setAction(DeclineCallReceiver.ACTION).putExtra(EXTRA_CALL_ID, callId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val builder = NotificationCompat.Builder(context, CHANNEL_CALLS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(Str.s(R.string.push_022) + (name?.takeIf { it.isNotBlank() } ?: Str.s(R.string.push_023)))
            .setContentText(Str.s(R.string.push_024))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            // A ring ends when it is answered or refused, never because it was tapped or swiped away:
            // ongoing keeps it in the shade, and no auto-cancel means a tap opens the call instead of
            // clearing the only sign that somebody is calling.
            .setOngoing(true).setAutoCancel(false)
            .setContentIntent(open)
            .addAction(0, Str.s(R.string.push_025), accept)
            .addAction(0, Str.s(R.string.declinecallrec_001), decline)
        // Android 14 lets the user refuse full-screen intents. Ask, and fall back to the heads-up.
        // The full-screen intent is always attached. Android 14 may refuse to use it and show the
        // heads-up instead, which is the fallback we want; asking first only meant that a user who had
        // never granted it got no jump to the call at all.
        builder.setFullScreenIntent(open, true)
        ringCallId = callId
        NotificationManagerCompat.from(context).notify(CALL_NOTIFICATION_ID, builder.build())
    }

    fun cancelIncomingCall(context: Context) {
        try { NotificationManagerCompat.from(context).cancel(CALL_NOTIFICATION_ID) } catch (_: Throwable) { }
    }

    /** The ring is over (answered, refused, cancelled, or timed out): take the notification down now. */
    fun clearRing(context: Context, callId: String?) {
        try {
            if (callId.isNullOrBlank() || callId == ringCallId) cancelIncomingCall(context)
        } catch (_: Throwable) { }
    }

    /**
     * One notice of [type]. A background push is a data message, so it lands here even when the app is
     * closed, and the switch above is checked on this path too: turning notifications off stops
     * everything, not only what the app draws while it is open.
     */
    fun show(context: Context, type: String?) {
        if (!canPost(context)) return
        ensureChannel(context)
        val (title, text) = textFor(type)
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(context, CHANNEL_ID).setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title).setContentText(text).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true).setContentIntent(open).build()
        NotificationManagerCompat.from(context).notify(noticeId(type), n)
    }

    /** One id per type, so a new message does not erase a notice about the account. 2000+ keeps clear of the worker's id. */
    private fun noticeId(type: String?): Int = when (type) {
        "message" -> 2001
        "post_like" -> 2002
        "post_comment" -> 2003
        "friend_request" -> 2004
        "friend_accepted" -> 2005
        "invite_claimed" -> 2006
        "sanction" -> 2007
        "appeal" -> 2008
        "report" -> 2009
        else -> 2000
    }
}

class MerhabaMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        val api = MerhabaSession.api(applicationContext) ?: return
        if (api.signedIn) Thread { api.registerDevice(token) }.start()
    }
    /** A data-only push: the type decides the Arabic text, and the app's own switch decides whether to show it. */
    override fun onMessageReceived(message: RemoteMessage) {
        val type = message.data["type"]
        val callId = message.data["callId"]
        // A ring is not a notice: it gets its own channel and two buttons.
        if (type == "call_invite" && !callId.isNullOrBlank()) {
            val api = MerhabaSession.api(applicationContext)
            // Say the ring arrived before drawing anything: a ring with no "seen" on the server is a push
            // that never reached this phone, which is a different problem from a phone that refused it.
            if (api != null && api.signedIn) Thread { api.callSeen(callId) }.start()
            val silent = Push.whySilent(applicationContext)
            if (silent != null && api != null && api.signedIn) Thread { api.callBlocked(callId, silent) }.start()
            Push.showIncomingCall(applicationContext, callId, message.data["name"])
        } else Push.show(applicationContext, type)
    }
}
