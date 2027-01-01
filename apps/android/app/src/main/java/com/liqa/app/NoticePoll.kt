package com.liqa.app

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * Which unread notices still need a system notification. Pure and unit-tested off-device.
 * Remembering ids (not a count) means a notice is announced once, and a new one is announced even
 * after an earlier batch was read.
 */
object NoticeRules {
    const val MAX_REMEMBERED = 100

    fun freshIds(unread: List<Pair<String, Boolean>>, notified: Set<String>): List<String> =
        unread.filter { (id, read) -> !read && id !in notified }.map { it.first }

    fun remember(notified: Set<String>, fresh: List<String>): Set<String> =
        (notified + fresh).toList().takeLast(MAX_REMEMBERED).toSet()
}

/**
 * Notices while the app is closed, without any paid service: a 15-minute WorkManager poll of the
 * signed-in user's notices. Text is generic and never carries a message body, matching the push rules.
 */
class NoticeWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        val ctx = applicationContext
        val api = MerhabaSession.api(ctx) ?: return Result.success()
        if (!api.signedIn) return Result.success()
        val store = LocalStore(ctx)
        return when (val r = api.notices()) {
            is Api.Ok -> {
                val (_, items) = r.value
                val known = store.notifiedNoticeIds
                val fresh = NoticeRules.freshIds(items.map { it.id to it.read }, known)
                if (fresh.isEmpty()) return Result.success()
                store.notifiedNoticeIds = NoticeRules.remember(known, fresh)
                show(ctx, fresh.size)
                Result.success()
            }
            // A refused or unreachable server is retried with WorkManager's own backoff.
            is Api.Err -> if (r.status in 500..599 || r.status < 0) Result.retry() else Result.success()
        }
    }

    private fun show(ctx: Context, count: Int) {
        if (!Push.canPost(ctx)) return
        Push.ensureChannel(ctx)
        // A notification outlives the process, so its tap must be a system PendingIntent and the
        // activity must arrive in its own task: never a direct startActivity from a worker.
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val text = if (count == 1) Str.s(R.string.noticepoll_001) else "عندك $count إشعارات جديدة"
        val n = NotificationCompat.Builder(ctx, Push.CHANNEL_ID).setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(Push.GENERIC_TITLE).setContentText(text)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setAutoCancel(true).setContentIntent(open).build()
        NotificationManagerCompat.from(ctx).notify(NOTICE_ID, n)
    }

    companion object { const val NOTICE_ID = 1002 }
}

object NoticePoll {
    private const val UNIQUE = "merhaba-notice-poll"

    /**
     * Safe to call on every start: KEEP means one schedule no matter how often the app opens.
     *
     * The poll exists only for builds without push. When Firebase is configured the server already
     * pushes, and a 15-minute alarm would wake the process 96 times a day for nothing: each of those
     * wakes is a process start that the system can kill under memory pressure (the "INVALID START"
     * exits Ahmad saw), so the poll is skipped entirely and the period is an hour otherwise.
     */
    fun schedule(ctx: Context) {
        if (Push.configured()) {
            WorkManager.getInstance(ctx).cancelUniqueWork(UNIQUE)
            return
        }
        val req = PeriodicWorkRequestBuilder<NoticeWorker>(60, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(UNIQUE, ExistingPeriodicWorkPolicy.KEEP, req)
    }
}
