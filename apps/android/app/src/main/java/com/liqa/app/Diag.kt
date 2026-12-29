package com.liqa.app

import android.content.Context
import android.os.Build
import java.util.concurrent.Executors

/**
 * Best-effort diagnostics: short lifecycle events and crash traces uploaded to
 * our own server (/v1/crash-report) so a crash on a real phone is visible to us.
 * Never throws, never blocks the caller, never includes message content.
 */
object Diag {
    private val exec = Executors.newSingleThreadExecutor()
    @Volatile private var api: MerhabaApi? = null
    @Volatile private var appCtx: Context? = null

    /** The client, built again if an earlier attempt came back empty. Diagnostics must not
     *  stay switched off for the whole session because of one failed build at launch. */
    private fun client(): MerhabaApi? {
        api?.let { return it }
        val ctx = appCtx ?: return null
        return MerhabaSession.api(ctx)?.also { api = it }
    }
    /** Recent events kept in memory so a later crash trace carries what led up to it. */
    private val recent = ArrayDeque<String>()
    private const val KEEP = 30

    fun init(context: Context) {
        appCtx = context.applicationContext
        if (api == null) api = MerhabaSession.api(context.applicationContext)
    }

    /** Log a short event (e.g. "thread_open"). Sent to the server and kept for crash context. */
    fun event(name: String) {
        val line = "${System.currentTimeMillis()} $name"
        synchronized(recent) { recent.addLast(line); while (recent.size > KEEP) recent.removeFirst() }
        send("event", name)
    }

    /** The buffered recent events, oldest first, for attaching to a crash trace. */
    fun recentEvents(): String = synchronized(recent) { recent.joinToString("\n") }

    fun send(kind: String, trace: String) {
        val c = client() ?: return
        exec.execute {
            try {
                c.report(kind, BuildConfig.VERSION_NAME, Build.VERSION.SDK_INT, trace)
            } catch (_: Throwable) { /* diagnostics must never crash the app */ }
        }
    }

    /** Upload a crash trace that CrashGuard captured on a previous run. */
    fun uploadCrash(trace: String) = send("crash", trace + "\n-- recent events --\n" + recentEvents())

    /**
     * Uploads a crash trace on the calling thread with a short timeout. Called from the uncaught
     * exception handler, where the process is about to die: waiting for the next launch is not
     * guaranteed to happen, so this is the only chance to get the stack off the phone.
     */
    fun uploadCrashBlocking(trace: String) {
        val c = client() ?: return
        try {
            c.report("crash", BuildConfig.VERSION_NAME, Build.VERSION.SDK_INT, trace + "\n-- recent events --\n" + recentEvents())
        } catch (_: Throwable) {
        }
    }
}
