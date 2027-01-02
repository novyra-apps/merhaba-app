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

    @Volatile private var appCtx: Context? = null

    fun install(context: Context) {
        appCtx = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            record(context, throwable, thread.name)
            // The next launch may never happen: push the stack now, on this dying thread.
            try {
                val t = Thread { Diag.uploadCrashBlocking((peek(context) ?: "") + "\n-- thread --\n" + (thread.name ?: "?")) }
                t.isDaemon = true
                t.start()
                t.join(1500)
            } catch (_: Throwable) {
            }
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
     *
     * Blocking: asks the system server for exit history and reads the exit trace
     * stream, which for an ANR is megabytes. Never call it on the main thread
     * (that is what turned one bad exit into a boot-time ANR); use
     * [lastAbnormalExitAsync] from the UI and keep the result cached.
     */
    fun lastAbnormalExit(context: Context): String? {
        if (Build.VERSION.SDK_INT < 30) return null
        val prefs = context.getSharedPreferences("crash_guard", Context.MODE_PRIVATE)
        val shownUpTo = prefs.getLong("shown_up_to", 0L)
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val exits = try {
            am.getHistoricalProcessExitReasons(context.packageName, 0, 5)
        } catch (_: Throwable) {
            null
        } ?: return null
        // Only exits that mean something went wrong. REASON_OTHER and REASON_FREEZER are the system
        // reclaiming a backgrounded app, which is normal on a modern Android and is not a crash.
        val interesting = setOf(
            ApplicationExitInfo.REASON_SIGNALED,
            ApplicationExitInfo.REASON_LOW_MEMORY,
            ApplicationExitInfo.REASON_CRASH,
            ApplicationExitInfo.REASON_CRASH_NATIVE,
            ApplicationExitInfo.REASON_ANR,
            ApplicationExitInfo.REASON_INITIALIZATION_FAILURE,
            ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE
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
            // Bounded read: an ANR trace can be several megabytes and reading it all
            // stalls whoever is waiting, so stop at what we actually display.
            latest.traceInputStream?.use { stream ->
                val buf = ByteArray(12288)
                var n = 0
                while (n < buf.size) {
                    val read = stream.read(buf, n, buf.size - n)
                    if (read <= 0) break
                    n += read
                }
                sb.append(String(buf, 0, n, Charsets.UTF_8))
            }
        } catch (_: Exception) {
        }
        return sb.toString()
    }

    private val io = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "crashguard-io").apply { isDaemon = true }
    }

    @Volatile private var exitLoaded = false
    @Volatile private var exitCache: String? = null

    /**
     * [lastAbnormalExit] off the main thread, read at most once per process.
     * The callback runs on the main thread; a null result means nothing to report.
     */
    fun lastAbnormalExitAsync(context: Context, onResult: (String?) -> Unit) {
        if (exitLoaded) {
            onResult(exitCache)
            return
        }
        val app = context.applicationContext
        io.execute {
            val value = synchronized(this) {
                if (exitLoaded) exitCache else lastAbnormalExit(app).also { exitCache = it; exitLoaded = true }
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post { onResult(value) }
        }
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

    /** A step marker from code that has no Context at hand. */
    fun mark(label: String) {
        appCtx?.let { crumb(it, label) }
    }

    private const val CRUMBS = "crumbs.txt"

    /** Appends a step marker; survives native crashes because it is written immediately. */
    @Synchronized
    fun crumb(context: Context, label: String) {
        try {
            val f = File(context.applicationContext.filesDir, CRUMBS)
            if (f.exists() && f.length() > 8000) f.writeText(f.readLines().takeLast(30).joinToString("\n") + "\n")
            f.appendText(System.currentTimeMillis().toString() + " " + label + "\n")
        } catch (_: Exception) {
        }
    }

    /**
     * What, if anything, is worth showing as a crash on this launch.
     *
     * Only evidence of a real failure counts: an uncaught exception on disk, or an exit the system
     * itself recorded as a crash or an ANR. Step markers are context for that report, never a report
     * of their own: a phone that reclaims a backgrounded app leaves markers behind every time, and
     * treating those as a crash is what put "the app stopped" on screen for an app that was fine.
     *
     * Returns null when there is nothing to tell the user, so the caller shows nothing at all.
     */
    fun crashReport(trace: String?, exit: String?, crumbs: String?): String? {
        val evidence = listOfNotNull(trace?.takeIf { it.isNotBlank() }, exit?.takeIf { it.isNotBlank() })
        if (evidence.isEmpty()) return null
        val head = "run: previous\n"
        return head + evidence.joinToString("\n\n") + (crumbs?.let { "\n\n" + it } ?: "")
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
