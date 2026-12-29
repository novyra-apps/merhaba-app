package com.liqa.app

/**
 * How much video to send. The call used to run one fixed profile no matter the network, which is
 * how a cellular connection turns into a frozen picture; the bitrate ceiling and the capture size
 * now follow the transport and the ICE state.
 *
 * Pure so it can be tested without a phone: WebRtcClient asks for a profile and applies it.
 */
object VideoQuality {
    data class Profile(val label: String, val maxBitrateBps: Int, val width: Int, val height: Int, val fps: Int)

    val WIFI = Profile("wifi", 1_500_000, 1280, 720, 30)
    val CELLULAR = Profile("cellular", 600_000, 640, 480, 24)
    val WEAK = Profile("weak", 250_000, 480, 360, 20)

    /**
     * @param cellular the active network is mobile data
     * @param recovering the connection dropped and a restart is in flight
     * @param poor a previous profile was already the weak one and the call is still struggling
     */
    fun forNetwork(cellular: Boolean, recovering: Boolean, poor: Boolean = false): Profile = when {
        poor || recovering -> WEAK
        cellular -> CELLULAR
        else -> WIFI
    }
}
