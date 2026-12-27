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
import androidx.core.content.ContextCompat
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/** Push for account notices. Lock-screen text is always generic: the reason is shown only inside the app. */
object Push {
    const val CHANNEL_ID = "merhaba_notices"
    const val GENERIC_TITLE = "مرحبا"
    const val GENERIC_TEXT = "عندك إشعار جديد"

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

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, "إشعارات الحساب", NotificationManager.IMPORTANCE_DEFAULT).apply {
            lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
        })
    }

    /** The permission alone is not enough: the owner's own switch in Settings must be on too. */
    fun canPost(context: Context) = LocalStore(context).notificationsOn && (Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    /** Gets the device token and tells the server. Call after sign-in. Must run off the main thread for the server call. */
    fun register(context: Context, api: MerhabaApi) {
        if (!init(context)) return
        FirebaseMessaging.getInstance().token.addOnSuccessListener { t ->
            if (!t.isNullOrBlank()) Thread { api.registerDevice(t) }.start()
        }
    }

    fun showGeneric(context: Context) {
        if (!canPost(context)) return
        ensureChannel(context)
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(context, CHANNEL_ID).setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(GENERIC_TITLE).setContentText(GENERIC_TEXT).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true).setContentIntent(open).build()
        context.getSystemService(NotificationManager::class.java).notify(1001, n)
    }
}

class MerhabaMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        val api = MerhabaSession.api(applicationContext) ?: return
        if (api.signedIn) Thread { api.registerDevice(token) }.start()
    }
    /** Foreground pushes are not shown by the system, so show the same generic notice. Server data is ignored on purpose. */
    override fun onMessageReceived(message: RemoteMessage) { Push.showGeneric(applicationContext) }
}
