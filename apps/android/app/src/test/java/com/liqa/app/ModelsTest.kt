package com.liqa.app

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w390dp-h844dp-xhdpi")
class ModelsTest {
    private val now = AgeRules.Ymd(2026, 11, 28)
    @Test fun ageBoundaries() {
        assertEquals(18, AgeRules.ageOn("2008-11-28", now)); assertEquals(17, AgeRules.ageOn("2008-11-29", now))
        assertEquals(18, AgeRules.ageOn("2008-11-27", now)); assertEquals(17, AgeRules.ageOn("2008-12-31", now)); assertEquals(18, AgeRules.ageOn("2008-01-01", now))
        assertEquals(17, AgeRules.ageOn("2008-02-29", AgeRules.Ymd(2026, 2, 28))); assertEquals(18, AgeRules.ageOn("2008-02-29", AgeRules.Ymd(2026, 3, 1)))
        for (bad in listOf("2008-02-30", "2007-02-29", "2008-13-01", "08-01-01", "", "2008-1-1", "x", "2999-01-01")) assertEquals(bad, -1, AgeRules.ageOn(bad, now))
        assertTrue(AgeRules.isAdult("2000-01-01", now)); assertFalse(AgeRules.isAdult("2008-11-29", now))
        assertEquals("2008-02-09", AgeRules.format(2008, 2, 9))
    }
    @Test fun localeInferenceIsOnlyAnEstimate() {
        assertEquals(LocaleInference.Inferred("TR", "tr"), LocaleInference.infer(Locale("tr", "TR")))
        assertEquals(LocaleInference.Inferred(null, "ar"), LocaleInference.infer(Locale("ar")))
        assertEquals(LocaleInference.Inferred("US", "en"), LocaleInference.infer(Locale.US))
        assertTrue(LocaleInference.mayOverwrite("auto")); assertFalse(LocaleInference.mayOverwrite("user"))
        assertTrue(LocaleInference.INFERRED_LABEL.contains("ليس موقعك"))
        assertTrue(LocaleInference.countries().any { it.first == "TR" })
    }
    @Test fun matchFiltersRoundTripAndContradictions() {
        val f = MatchFilters(gender = "female", localOnly = true, countriesInclude = setOf("TR", "DE"), countriesExclude = setOf("DE"), languages = setOf("ar"))
        val n = f.normalized(); assertEquals(setOf("TR"), n.countriesInclude)
        val back = MatchFilters.fromJson(n.toJson()); assertEquals(n, back)
        assertEquals(5, n.activeCount); assertTrue(MatchFilters().isDefault); assertEquals(0, MatchFilters().activeCount)
        assertEquals("any", MatchFilters.fromJson(org.json.JSONObject().put("genderFilter", "zzz")).gender)
        assertEquals("female", n.toJson().getString("genderFilter"))
    }
    @Test fun apiBaseFromSignalingUrl() {
        assertEquals("https://marhaba-server-5qxf.onrender.com", ApiClient.baseFromSignaling("wss://marhaba-server-5qxf.onrender.com/ws"))
        assertEquals("http://192.168.1.5:8080", ApiClient.baseFromSignaling("ws://192.168.1.5:8080/ws"))
    }
}
