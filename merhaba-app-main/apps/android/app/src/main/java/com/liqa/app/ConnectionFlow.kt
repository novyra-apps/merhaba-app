package com.liqa.app

/**
 * Pure connection state machine for the search flow. No Android types, so it
 * is unit-tested on the JVM. It exists because the free server host sleeps when
 * idle and takes up to about a minute to wake: a single short connect attempt
 * used to fail or hang with a stale "connecting" label.
 */
enum class ConnPhase { Idle, Connecting, Waking, Searching, Queued, Matched, Failed }

data class Failure(val message: String, val retryable: Boolean)

data class ConnState(
    val phase: ConnPhase = ConnPhase.Idle,
    val attempt: Int = 0,
    val maxAttempts: Int = 0,
    val failure: Failure? = null,
)

object ServerErrors {
    /** Maps a server code (or local transport code) to a plain Arabic message. */
    fun failureFor(code: String): Failure = when (code) {
        "auth_required" -> Failure("تعذّر تأكيد حساب Google. سجّل الخروج من الإعدادات ثم ادخل مرة ثانية.", false)
        "not_allowed" -> Failure("التجربة الحالية خاصة بحسابات مصرّح لها فقط، وحسابك غير مضاف بعد.", false)
        "suspended" -> Failure("هذا الحساب موقوف مؤقتاً بسبب بلاغات. جرّب لاحقاً.", false)
        "banned" -> Failure("هذا الحساب محظور من استخدام الخدمة.", false)
        else -> Failure("تعذّر الاتصال بالخادم. تأكد من الإنترنت وحاول مرة أخرى.", true)
    }

    /** Codes that mean the server answered and said no: retrying cannot help. */
    fun isFinal(code: String): Boolean = !failureFor(code).retryable
}

interface FlowScheduler {
    /** Runs [action] after [delayMs]; returns a handle whose cancel() stops it. */
    fun schedule(delayMs: Long, action: () -> Unit): () -> Unit
}

class ConnectionFlow(
    private val scheduler: FlowScheduler,
    private val connect: () -> Unit,
    private val disconnect: () -> Unit,
    private val onState: (ConnState) -> Unit,
    private val maxAttempts: Int = 4,
    private val wakingHintMs: Long = 8_000L,
    private val retryDelayMs: (attempt: Int) -> Long = { it * 2_000L },
) {
    var state = ConnState()
        private set

    private var cancelHint: (() -> Unit)? = null
    private var cancelRetry: (() -> Unit)? = null

    private fun set(s: ConnState) { state = s; onState(s) }

    private fun clearTimers() {
        cancelHint?.invoke(); cancelHint = null
        cancelRetry?.invoke(); cancelRetry = null
    }

    fun start() {
        clearTimers()
        attemptConnect(1)
    }

    private fun attemptConnect(n: Int) {
        set(ConnState(ConnPhase.Connecting, n, maxAttempts))
        cancelHint = scheduler.schedule(wakingHintMs) {
            if (state.phase == ConnPhase.Connecting) set(state.copy(phase = ConnPhase.Waking))
        }
        connect()
    }

    /** Server accepted hello; the caller sends "find" now. */
    fun onReady() {
        if (state.phase != ConnPhase.Connecting && state.phase != ConnPhase.Waking) return
        clearTimers()
        set(state.copy(phase = ConnPhase.Searching, failure = null))
    }

    fun onQueued() {
        if (state.phase == ConnPhase.Searching || state.phase == ConnPhase.Queued) {
            set(state.copy(phase = ConnPhase.Queued))
        }
    }

    fun onMatched() {
        clearTimers()
        set(state.copy(phase = ConnPhase.Matched, failure = null))
    }

    /** A server error code or a transport failure code ("connection_failed"). */
    fun onError(code: String) {
        if (state.phase == ConnPhase.Idle || state.phase == ConnPhase.Matched || state.phase == ConnPhase.Failed) return
        if (ServerErrors.isFinal(code)) fail(ServerErrors.failureFor(code)) else dropped()
    }

    /** Socket closed. Before ready or while searching, that is a dropped connection. */
    fun onClosed() {
        when (state.phase) {
            ConnPhase.Connecting, ConnPhase.Waking -> dropped()
            ConnPhase.Searching, ConnPhase.Queued ->
                fail(Failure("انقطع الاتصال بالخادم. حاول مرة أخرى.", true))
            else -> Unit
        }
    }

    private fun dropped() {
        clearTimers()
        val n = state.attempt
        if (state.phase in listOf(ConnPhase.Connecting, ConnPhase.Waking) && n < maxAttempts) {
            disconnect()
            set(state.copy(phase = ConnPhase.Waking))
            cancelRetry = scheduler.schedule(retryDelayMs(n)) { attemptConnect(n + 1) }
        } else {
            fail(ServerErrors.failureFor("connection_failed"))
        }
    }

    private fun fail(f: Failure) {
        clearTimers()
        disconnect()
        set(ConnState(ConnPhase.Failed, state.attempt, state.maxAttempts, f))
    }

    /** User cancelled, the call ended, or the screen was left. */
    fun cancel() {
        clearTimers()
        set(ConnState())
    }
}
