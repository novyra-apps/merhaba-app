package com.liqa.app

import org.json.JSONArray

/** One ICE server entry (STUN or TURN) as sent by the signaling server. */
data class IceEntry(val urls: List<String>, val username: String? = null, val credential: String? = null)

/**
 * Optional relay list from the server's "ready" message. The server decides
 * which TURN relay to hand out, so credentials never live in the APK.
 * Invalid entries are dropped; the app always keeps its built-in STUN.
 */
object IceConfig {
    private val allowed = Regex("^(stun|stuns|turn|turns):[^\\s]+$")

    fun parse(arr: JSONArray?): List<IceEntry> {
        if (arr == null) return emptyList()
        val out = mutableListOf<IceEntry>()
        for (i in 0 until minOf(arr.length(), 8)) {
            val o = arr.optJSONObject(i) ?: continue
            val urls = mutableListOf<String>()
            val u = o.opt("urls")
            if (u is String) urls.add(u)
            else if (u is JSONArray) for (j in 0 until u.length()) u.optString(j).takeIf { it.isNotEmpty() }?.let { urls.add(it) }
            val good = urls.filter { allowed.matches(it) }
            if (good.isEmpty()) continue
            val isTurn = good.any { it.startsWith("turn") }
            val user = o.optString("username").ifEmpty { null }
            val cred = o.optString("credential").ifEmpty { null }
            if (isTurn && (user == null || cred == null)) continue
            out.add(IceEntry(good, user, cred))
        }
        return out
    }
}
