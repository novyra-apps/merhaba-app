package com.liqa.app

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Captures uncaught exceptions (and last abnormal system exit) to a private file.
 * The next launch uploads it once as diagnostics via Diag (/v1/crash-report,
 * 30-day retention, own account only) and deletes the local copy after upload.
 * Traces are stack traces and fixed event names only: no message content,
 * no contact identifiers, no profile data.
 */
object CrashGuard {
    private const val FILE = "last_crash.txt"

    fun install(context: Context) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            record(context, throwable, thread.name)
            if (previous != null) {
                previous.uncaughtException(thread, throwable)
            } else {
                android.os.Process.killProcess(android.os.Process.myPid())
            }
        }
    }

    @Synchronized
    fun record(context: Context, throwable: Throwable, threadName: String? = null) {
        try {
            val sw = StringWriter()
            throwable.printStackTrace(PrintWriter(sw))
            val body = (threadName?.let { "thread: $it\n" } ?: "") + sw.toString()
            context.applicationContext.openFileOutput(FILE, Context.MODE_PRIVATE).use {
                it.write(body.toByteArray())
            }
        } catch (_: Exception) {
        }
    }

    /**
     * Last abnormal process exit reported by the system (API 30+), including
     * the native tombstone text for native crashes. Shown once per exit.
     */
    fun lastAbnormalExit(context: Context): String? {
        if (Build.VERSION.SDK_INT < 30) return null
        val prefs = context.getSharedPreferences("crash_guard", Context.MODE_PRIVATE)
        val shownUpTo = prefs.getLong("shown_up_to", 0L)
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val exits = am.getHistoricalProcessExitReasons(context.packageName, 0, 5) ?: return null
        val interesting = setOf(
            ApplicationExitInfo.REASON_SIGNALED,
            ApplicationExitInfo.REASON_LOW_MEMORY,
            ApplicationExitInfo.REASON_CRASH,
            ApplicationExitInfo.REASON_CRASH_NATIVE,
            ApplicationExitInfo.REASON_ANR,
            ApplicationExitInfo.REASON_INITIALIZATION_FAILURE,
            ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE,
            ApplicationExitInfo.REASON_OTHER,
            ApplicationExitInfo.REASON_FREEZER
        )
        val latest = exits.filter { it.reason in interesting && it.timestamp > shownUpTo }
            .maxByOrNull { it.timestamp } ?: return null
        prefs.edit().putLong("shown_up_to", latest.timestamp).apply()
        val sb = StringBuilder()
        sb.append("exit reason=").append(latest.reason)
            .append(" (").append(reasonName(latest.reason)).append(")")
            .append(" importance=").append(latest.importance).append('\n')
        latest.description?.let { sb.append("desc: ").append(it).append('\n') }
        try {
            latest.traceInputStream?.use { stream ->
                sb.append(stream.readBytes().toString(Charsets.UTF_8).take(12000))
            }
        } catch (_: Exception) {
        }
        return sb.toString()
    }

    private fun reasonName(reason: Int): String = when (reason) {
        ApplicationExitInfo.REASON_SIGNALED -> "SIGNALED"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY"
        ApplicationExitInfo.REASON_CRASH -> "CRASH"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH_NATIVE"
        ApplicationExitInfo.REASON_ANR -> "ANR"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "INIT_FAILURE"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "RESOURCE_USAGE"
        ApplicationExitInfo.REASON_FREEZER -> "FREEZER"
        else -> "OTHER"
    }

    private const val CRUMBS = "crumbs.txt"

    /** Appends a step marker; survives native crashes because it is written immediately. */
    @Synchronized
    fun crumb(context: Context, label: String) {
        try {
            val f = File(context.applicationContext.filesDir, CRUMBS)
            if (f.exists() && f.length() > 8000) f.writeText(f.readLines().takeLast(30).joinToString("\n") + "\n")
            f.appendText(System.currentTimeMillis().toString().takeLast(7) + " " + label + "\n")
        } catch (_: Exception) {
        }
    }

    /** Last steps of a previous run that did not end cleanly; deleted once read. */
    fun takeCrumbs(context: Context): String? {
        val f = File(context.filesDir, CRUMBS)
        if (!f.exists()) return null
        val lines = try { f.readLines() } catch (_: Exception) { emptyList() }
        f.delete()
        if (lines.isEmpty()) return null
        val last = lines.last()
        if (last.endsWith("call_closed") || last.endsWith("app_start")) return null
        return "last steps before exit:\n" + lines.takeLast(15).joinToString("\n")
    }

    /** Returns and deletes the stored trace, or null when there is none. */
    fun take(context: Context): String? {
        val f = File(context.filesDir, FILE)
        if (!f.exists()) return null
        val text = try {
            f.readText()
        } catch (_: Exception) {
            null
        }
        f.delete()
        return text
    }

    /** Drops the stored trace once the user has actually sent it. */
    fun clear(context: Context) {
        try { File(context.applicationContext.filesDir, FILE).delete() } catch (_: Exception) { }
    }

    /** The stored trace without deleting it (for server upload alongside the on-device dialog). */
    fun peek(context: Context): String? {
        val f = File(context.filesDir, FILE)
        if (!f.exists()) return null
        return try { f.readText() } catch (_: Exception) { null }
    }
}
