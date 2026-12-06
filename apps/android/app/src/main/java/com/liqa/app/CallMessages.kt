package com.liqa.app

import org.json.JSONObject

/** Messages sent phone to phone over the call's data channel. Never stored, never sent to the server. */
sealed class CallMsg {
    data class Chat(val text: String) : CallMsg()
    data class Gift(val emoji: String) : CallMsg()
    data class Cam(val on: Boolean) : CallMsg()
    /** A tap on the screen: where (0..1 of width and height) hearts should float up on the other phone. */
    data class Heart(val x: Float, val y: Float) : CallMsg()
}

object CallWire {
    const val MAX_CHAT = 500
    /** Free visual gifts only. Anything else received is dropped. */
    val Gifts = listOf("🌹", "❤️", "⭐", "🎉")
    /** Display prices; the server owns the real price list and balance. */
    val GiftPrices = mapOf("❤️" to 5, "🌹" to 10, "🎉" to 15, "⭐" to 20)

    fun encode(m: CallMsg): String = when (m) {
        is CallMsg.Chat -> JSONObject().put("t", "chat").put("x", m.text.take(MAX_CHAT)).toString()
        is CallMsg.Gift -> JSONObject().put("t", "gift").put("e", m.emoji).toString()
        is CallMsg.Cam -> JSONObject().put("t", "cam").put("on", m.on).toString()
        is CallMsg.Heart -> JSONObject().put("t", "heart").put("x", m.x.toDouble()).put("y", m.y.toDouble()).toString()
    }

    /** Null for anything malformed, oversized, empty or not allowed: the other side is untrusted input. */
    fun decode(raw: String): CallMsg? {
        if (raw.length > 2048) return null
        return try {
            val o = JSONObject(raw)
            when (o.optString("t")) {
                "chat" -> o.optString("x").trim().take(MAX_CHAT).takeIf { it.isNotEmpty() }?.let { CallMsg.Chat(it) }
                "gift" -> o.optString("e").takeIf { it in Gifts }?.let { CallMsg.Gift(it) }
                "cam" -> if (o.has("on")) CallMsg.Cam(o.optBoolean("on", true)) else null
                "heart" -> if (o.has("x") && o.has("y")) CallMsg.Heart(o.optDouble("x", 0.5).toFloat().coerceIn(0f, 1f), o.optDouble("y", 0.5).toFloat().coerceIn(0f, 1f)) else null
                else -> null
            }
        } catch (_: Exception) { null }
    }
}
