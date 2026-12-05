package com.liqa.app

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regression: on a phone with an Arabic (or Persian) language, "%d" printed non-ASCII digits and the age check rejected a valid date. */
class AgeRulesLocaleTest {
    private fun withLocale(tag: String, block: () -> Unit) {
        val old = Locale.getDefault()
        try { Locale.setDefault(Locale.forLanguageTag(tag)); block() } finally { Locale.setDefault(old) }
    }

    @Test fun formatIsAsciiInArabicAndPersianLocales() {
        for (tag in listOf("ar", "ar-SA", "ar-EG", "ar-SY", "fa", "en")) withLocale(tag) {
            assertEquals(tag, "2000-09-05", AgeRules.format(2000, 9, 5))
        }
    }

    @Test fun validAdultDateIsAcceptedInArabicLocale() {
        withLocale("ar-SA") {
            val birth = AgeRules.format(2000, 9, 5)
            assertTrue(birth, AgeRules.isAdult(birth, AgeRules.Ymd(2026, 11, 28)))
            assertEquals(26, AgeRules.ageOn(birth, AgeRules.Ymd(2026, 11, 28)))
        }
    }
}
