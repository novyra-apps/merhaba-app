package com.liqa.app

import org.json.JSONObject

/** What the server tells us about the person we were matched with (saved-profile facts only). */
data class PeerInfo(
    val id: String = "",
    val name: String = "",
    val gender: String = "other",
    val age: Int = 0,
    val country: String? = null,
    val interests: List<String> = emptyList(),
    val profileImage: String? = null,
) {
    val hasProfile: Boolean get() = id.isNotBlank()

    companion object {
        fun fromJson(o: JSONObject): PeerInfo {
            val ints = o.optJSONArray("interests")
            return PeerInfo(
                id = o.optString("id", ""),
                name = o.optString("displayName", "").ifBlank { o.optString("name", "") }.ifBlank { Str.s(R.string.appviewmodel_016) },
                gender = o.optString("gender", "other"),
                age = o.optInt("age", 0),   // 0 means the server did not say
                country = o.optString("country", "").takeIf { it.length == 2 },
                interests = if (ints == null) emptyList() else (0 until ints.length()).map { ints.optString(it) }.filter { it.isNotBlank() },
                profileImage = o.optString("profileImage", "").takeIf { it.isNotBlank() },
            )
        }
    }
}

/** Country code to flag emoji ("TR" gives the Turkish flag). Empty for anything that is not two ASCII letters. */
fun flagEmoji(cc: String?): String {
    val c = cc?.trim()?.uppercase(java.util.Locale.ROOT) ?: return ""
    if (c.length != 2 || c.any { it !in 'A'..'Z' }) return ""
    return c.map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")
}

fun genderMark(g: String): String = when (g.lowercase()) { "male" -> "♂"; "female" -> "♀"; else -> "" }

/**
 * The gender as a word. The Arabic font has no ♀/♂ glyph, so a glyph on screen is an empty box;
 * every screen that shows a person's gender uses this, and [genderMark] stays for old callers.
 */
fun genderWord(g: String): String = when (g.lowercase()) { "male" -> Str.s(R.string.peerinfo_001); "female" -> Str.s(R.string.peerinfo_002); else -> "" }
