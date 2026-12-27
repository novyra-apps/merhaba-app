package com.liqa.app

/**
 * When to try to rescue a live call after the network moves (wifi to mobile data, a tunnel, a
 * dropped packet burst) instead of letting the user stare at a frozen frame.
 *
 * Pure and unit-tested: WebRtcClient feeds it the ICE connection state and a clock, and it answers
 * with what to do. Disconnected is normal and often heals itself, so it gets a grace period before
 * anything is restarted; a restart re-offers with fresh ICE credentials (a new TURN allocation too).
 */
class ReconnectPolicy(
    private val graceMs: Long = 3_000,
    private val maxAttempts: Int = 2,
    private val backoffMs: Long = 4_000,
) {
    enum class Action { NONE, SCHEDULE_RESTART, RESTART_NOW, GIVE_UP }

    private var disconnectedAt: Long? = null
    private var attempts = 0
    private var lastAttemptAt: Long? = null
    private var connected = false

    /** True while the call is being rescued, for the "reconnecting" line on the call screen. */
    val recovering: Boolean get() = attempts > 0 && !connected

    fun reset() {
        disconnectedAt = null
        attempts = 0
        lastAttemptAt = null
        connected = false
    }

    /**
     * @param state one of connected, disconnected, failed, closed.
     * @return the action to take now, and the delay to wait first when the action is scheduled.
     */
    fun onState(state: String, now: Long): Pair<Action, Long> = when (state) {
        "connected" -> {
            connected = true
            disconnectedAt = null
            attempts = 0
            lastAttemptAt = null
            Action.NONE to 0L
        }
        "disconnected" -> {
            connected = false
            if (disconnectedAt == null) disconnectedAt = now
            val since = now - (disconnectedAt ?: now)
            when {
                attempts >= maxAttempts -> Action.GIVE_UP to 0L
                since < graceMs -> Action.SCHEDULE_RESTART to (graceMs - since)
                else -> {
                    val wait = lastAttemptAt?.let { backoffMs - (now - it) } ?: 0L
                    if (wait > 0) Action.SCHEDULE_RESTART to wait
                    else { attempts++; lastAttemptAt = now; Action.RESTART_NOW to 0L }
                }
            }
        }
        "failed" -> {
            connected = false
            if (attempts >= maxAttempts) Action.GIVE_UP to 0L
            else { attempts++; lastAttemptAt = now; Action.RESTART_NOW to 0L }
        }
        else -> Action.NONE to 0L
    }
}
