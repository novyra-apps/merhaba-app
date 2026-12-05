package com.liqa.app

import java.util.Locale

/**
 * Country and language are INFERRED from the phone's regional settings. This is
 * the region the user chose for the device, not their physical location: no
 * location permission and no IP lookup is used. The result is shown to the user
 * as an estimate and can always be changed; a value the user set is never
 * replaced by a new inference.
 */
object LocaleInference {
    data class Inferred(val country: String?, val language: String?)

    fun infer(locale: Locale): Inferred {
        val c = locale.country.uppercase()
        val l = locale.language.lowercase()
        return Inferred(
            country = if (Regex("^[A-Z]{2}$").matches(c)) c else null,
            language = if (Regex("^[a-z]{2,3}$").matches(l)) l else null,
        )
    }

    const val INFERRED_LABEL = "تقدير من إعدادات هاتفك، وليس موقعك الفعلي. يمكنك تغييره."
    const val USER_LABEL = "اخترته بنفسك"

    /** All ISO countries with Arabic names, sorted by name, for pickers. */
    fun countries(display: Locale = Locale("ar")): List<Pair<String, String>> =
        Locale.getISOCountries().map { it to Locale("", it).getDisplayCountry(display) }
            .filter { it.second.isNotBlank() && it.second != it.first }
            .sortedBy { it.second }

    fun languageName(code: String, display: Locale = Locale("ar")): String =
        Locale(code).getDisplayLanguage(display).ifBlank { code }

    val CommonLanguages = listOf("ar", "tr", "en", "fr", "de", "es", "ru", "fa", "ku", "ur")

    /** True when a fresh inference may replace the stored value (only when the user has not set it). */
    fun mayOverwrite(source: String) = source != "user"
}
