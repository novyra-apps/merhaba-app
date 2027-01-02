package com.liqa.app

/**
 * Pure connection state machine for the search flow. No Android types, so it
 * is unit-tested on the JVM. It exists because the free server host sleeps when
 * idle and takes up to about a minute to wake: a single short connect attempt
 * used to fail or hang with a stale "connecting" label.
 *
 * It also owns the healing of a socket that drops later on. A drop while the user is searching or
 * waiting in the queue is not an error the user should have to tap away: the flow backs off and
 * rejoins the queue on its own. A drop during a call is healed in the background so the call, whose
 * media runs peer to peer, is never torn down by a signaling hiccup.
 */
enum class ConnPhase { Idle, Connecting, Waking, Searching, Queued, Matched, Failed }

data class Failure(val message: String, val retryable: Boolean, val messageId: Int = 0)

data class ConnState(
    val phase: ConnPhase = ConnPhase.Idle,
    val attempt: Int = 0,
    val maxAttempts: Int = 0,
    val failure: Failure? = null,
    /** The socket dropped while searching or in a call, and a retry is pending or running. */
    val reconnecting: Boolean = false,
    val reconnectAttempt: Int = 0,
    /** Every retry ran out during a call: the media may still flow, but signaling is gone. */
    val signalingDown: Boolean = false,
)

object ServerErrors {
    /** Maps a server code (or local transport code) to a plain Arabic message. */
    fun failureFor(code: String): Failure = when (code) {
        "auth_required" -> Failure(Str.s(R.string.connectionflow_001), false, R.string.connectionflow_001)
        // A call is ringing or running: the search was refused on purpose and retrying cannot help.
        "in_call" -> Failure(Str.s(R.string.connectionflow_001), false, R.string.connectionflow_001)
        "not_allowed" -> Failure(Str.s(R.string.connectionflow_002), false, R.string.connectionflow_002)
        "suspended" -> Failure(Str.s(R.string.connectionflow_003), false, R.string.connectionflow_003)
        "banned" -> Failure(Str.s(R.string.connectionflow_004), false, R.string.connectionflow_004)
        else -> Failure(Str.s(R.string.connectionflow_005), true, R.string.connectionflow_005)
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
    /** 1s, 2s, 4s, 8s, then every 10s: the ladder the web test client proved against the live server. */
    private val reconnectDelayMs: (attempt: Int) -> Long = { n ->
        val ladder = longArrayOf(1_000L, 2_000L, 4_000L, 8_000L)
        if (n <= ladder.size) ladder[n - 1] else 10_000L
    },
    private val maxReconnects: Int = 10,
) {
    var state = ConnState()
        private set

    /**
     * True when the ready that just arrived is a healed socket during a live call, not a fresh
     * search. The caller must not re-enter the queue on it.
     */
    var resumingCall = false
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
        resumingCall = false
        attemptConnect(1)
    }

    private fun attemptConnect(n: Int) {
        set(ConnState(ConnPhase.Connecting, n, maxAttempts))
        cancelHint = scheduler.schedule(wakingHintMs) {
            if (state.phase == ConnPhase.Connecting) set(state.copy(phase = ConnPhase.Waking))
        }
        connect()
    }

    /** Server accepted hello; the caller sends "find" now, unless [resumingCall]. */
    fun onReady() {
        when (state.phase) {
            ConnPhase.Matched -> {
                // The socket came back while a call is up: keep the call, just stop healing.
                clearTimers()
                resumingCall = true
                set(state.copy(reconnecting = false, reconnectAttempt = 0, signalingDown = false))
            }
            ConnPhase.Connecting, ConnPhase.Waking, ConnPhase.Searching, ConnPhase.Queued -> {
                clearTimers()
                resumingCall = false
                set(state.copy(phase = ConnPhase.Searching, failure = null, reconnecting = false, reconnectAttempt = 0, signalingDown = false))
            }
            else -> Unit
        }
    }

    fun onQueued() {
        if (state.phase == ConnPhase.Searching || state.phase == ConnPhase.Queued) {
            set(state.copy(phase = ConnPhase.Queued, reconnecting = false, reconnectAttempt = 0))
        }
    }

    fun onMatched() {
        clearTimers()
        resumingCall = false
        set(state.copy(phase = ConnPhase.Matched, failure = null, reconnecting = false, reconnectAttempt = 0, signalingDown = false))
    }

    /** A server error code or a transport failure code ("connection_failed"). */
    fun onError(code: String) {
        if (state.phase == ConnPhase.Idle || state.phase == ConnPhase.Failed) return
        if (state.phase == ConnPhase.Matched) { heal(); return }
        if (ServerErrors.isFinal(code)) { fail(ServerErrors.failureFor(code)); return }
        when (state.phase) {
            ConnPhase.Connecting, ConnPhase.Waking -> dropped()
            ConnPhase.Searching, ConnPhase.Queued -> heal()
            else -> Unit
        }
    }

    /**
     * Socket closed. Before ready that is a cold-start drop and gets the connect ladder. While
     * searching or queued it is healed in place, so the queue is rejoined without a tap. During a
     * call it is healed too, without ever leaving the call.
     */
    fun onClosed() {
        when (state.phase) {
            ConnPhase.Connecting, ConnPhase.Waking -> dropped()
            ConnPhase.Searching, ConnPhase.Queued, ConnPhase.Matched -> heal()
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

    /** Back off, redial, and let the ready handler put the user back where they were. */
    private fun heal() {
        clearTimers()
        val n = state.reconnectAttempt + 1
        if (state.reconnectAttempt >= maxReconnects) {
            if (state.phase == ConnPhase.Matched) {
                set(state.copy(reconnecting = false, signalingDown = true))
            } else {
                fail(Failure(Str.s(R.string.connectionflow_006), true))
            }
            return
        }
        disconnect()
        set(state.copy(reconnecting = true, reconnectAttempt = n, failure = null))
        cancelRetry = scheduler.schedule(reconnectDelayMs(n)) {
            if (state.reconnecting) connect()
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
        resumingCall = false
        set(ConnState())
    }
}
