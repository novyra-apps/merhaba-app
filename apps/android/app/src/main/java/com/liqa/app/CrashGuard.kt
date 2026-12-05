package com.liqa.app

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Debug builds only: capture uncaught exceptions (and guarded call-start
 * failures) to a file so the next launch can show the trace. Privacy: the
 * file stays on the device, is never uploaded, and is deleted once shown.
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
}
