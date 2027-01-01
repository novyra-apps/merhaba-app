package com.liqa.app

import android.content.Context
import androidx.annotation.StringRes

/**
 * Every user-facing line lives in res/values (Arabic, the app's own language) with a complete
 * res/values-en beside it. Compose screens and plain classes both call [s]: the application object
 * installs the context once at startup, and Robolectric creates the same application object, so
 * unit tests read the real strings too.
 */
object Str {
    @Volatile private var ctx: Context? = null

    fun install(c: Context) { ctx = c.applicationContext }

    fun s(@StringRes id: Int): String = ctx?.getString(id) ?: ""

    /**
     * A string with its placeholders filled. Numbers stay in Latin digits, the same ones the server
     * sends for counts, so a screen never mixes ٢٥ with 25.
     */
    fun f(@StringRes id: Int, vararg args: Any): String {
        val c = ctx ?: return ""
        return try {
            String.format(java.util.Locale.ROOT, c.getString(id), *args)
        } catch (e: Exception) {
            c.getString(id, *args)
        }
    }

    /** The language the app is showing, so a name from the platform (a country, a language) matches it. */
    fun locale(): java.util.Locale {
        val l = ctx?.resources?.configuration?.locales?.get(0)?.language
        return if (l.isNullOrBlank()) java.util.Locale("ar") else java.util.Locale(l)
    }
}
