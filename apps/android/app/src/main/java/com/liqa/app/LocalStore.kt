package com.liqa.app

import android.content.Context
import android.content.SharedPreferences

/** Simple persistent store for profile, coins and settings. */
class LocalStore(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("liqa_prefs", Context.MODE_PRIVATE)

    var ageConfirmed: Boolean
        get() = prefs.getBoolean("age_confirmed", false)
        set(v) = prefs.edit().putBoolean("age_confirmed", v).apply()

    var displayName: String
        get() = prefs.getString("display_name", "") ?: ""
        set(v) = prefs.edit().putString("display_name", v).apply()

    var gender: String // "male", "female", "other"
        get() = prefs.getString("gender", "other") ?: "other"
        set(v) = prefs.edit().putString("gender", v).apply()

    var region: String // free-form region key, "world" default
        get() = prefs.getString("region", "world") ?: "world"
        set(v) = prefs.edit().putString("region", v).apply()

    var idToken: String
        get() = prefs.getString("id_token", "") ?: ""
        set(v) = prefs.edit().putString("id_token", v).apply()

    var email: String
        get() = prefs.getString("email", "") ?: ""
        set(v) = prefs.edit().putString("email", v).apply()

    var coins: Int
        get() = prefs.getInt("coins", 50) // starter balance
        set(v) = prefs.edit().putInt("coins", v).apply()

    /** Notice ids already announced by the background poller, so nothing is announced twice. */
    /** Master switch for system notifications. Off means nothing is posted, even when push arrives. */
    var notificationsOn: Boolean
        get() = prefs.getBoolean("notifications_on", true)
        set(v) = prefs.edit().putBoolean("notifications_on", v).apply()

    var notifiedNoticeIds: Set<String>
        get() = prefs.getStringSet("notified_notice_ids", emptySet()) ?: emptySet()
        set(v) = prefs.edit().putStringSet("notified_notice_ids", v).apply()

    /** Posts feed filters, remembered between visits: "" = all countries, gender "any"/"male"/"female". */
    var postsCountry: String
        get() = prefs.getString("posts_country", "") ?: ""
        set(v) = prefs.edit().putString("posts_country", v).apply()

    var postsGender: String
        get() = prefs.getString("posts_gender", "any") ?: "any"
        set(v) = prefs.edit().putString("posts_gender", v).apply()

    var postsLocal: Boolean
        get() = prefs.getBoolean("posts_local", false)
        set(v) = prefs.edit().putBoolean("posts_local", v).apply()

    /** Last chosen camera beauty filter (MFilter.name). */
    var beautyFilter: String
        get() = prefs.getString("beauty_filter", "NONE") ?: "NONE"
        set(v) = prefs.edit().putString("beauty_filter", v).apply()

    /** Auto-translation of incoming chat messages: on until the user turns it off, and remembered. */
    var autoTranslate: Boolean
        get() = prefs.getBoolean("auto_translate", true)
        set(v) = prefs.edit().putBoolean("auto_translate", v).apply()

    var serverUrl: String
        get() = prefs.getString("server_url", "") ?: ""
        set(v) = prefs.edit().putString("server_url", v).apply()

    var genderFilter: String // "any", "male", "female"
        get() = prefs.getString("gender_filter", "any") ?: "any"
        set(v) = prefs.edit().putString("gender_filter", v).apply()

    var regionFilter: String // "world" or region key
        get() = prefs.getString("region_filter", "world") ?: "world"
        set(v) = prefs.edit().putString("region_filter", v).apply()

    var birthDate: String // YYYY-MM-DD, cached copy of what the server holds
        get() = prefs.getString("birth_date", "") ?: ""
        set(v) = prefs.edit().putString("birth_date", v).apply()

    var interests: List<String>
        get() = (prefs.getString("interests", "") ?: "").split("\n").filter { it.isNotBlank() }
        set(v) = prefs.edit().putString("interests", v.joinToString("\n")).apply()

    var country: String
        get() = prefs.getString("country", "") ?: ""
        set(v) = prefs.edit().putString("country", v).apply()

    var countrySource: String // "auto" (inferred from phone settings) or "user"
        get() = prefs.getString("country_source", "auto") ?: "auto"
        set(v) = prefs.edit().putString("country_source", v).apply()

    var language: String
        get() = prefs.getString("language", "") ?: ""
        set(v) = prefs.edit().putString("language", v).apply()

    var languageSource: String
        get() = prefs.getString("language_source", "auto") ?: "auto"
        set(v) = prefs.edit().putString("language_source", v).apply()

    var matchFiltersJson: String
        get() = prefs.getString("match_filters", "") ?: ""
        set(v) = prefs.edit().putString("match_filters", v).apply()

    fun blockedSubs(): MutableSet<String> =
        (prefs.getString("blocked_subs", "") ?: "")
            .split(",").filter { it.isNotBlank() }.toMutableSet()

    fun addBlockedSub(sub: String) {
        val set = blockedSubs()
        set.add(sub)
        prefs.edit().putString("blocked_subs", set.joinToString(",")).apply()
    }

    fun signOut() {
        prefs.edit()
            .remove("id_token").remove("email").remove("display_name").remove("birth_date").remove("interests").remove("country").remove("language")
            .apply()
    }
}
