package com.liqa.app

import org.junit.Assert.*
import org.junit.Test

/** Translation rules and language guessing. Pure logic: no device, no model download, no network. */
class TranslateTest {
    private fun msg(id: Long, mine: Boolean, text: String = "hello", kind: String = "text") =
        MMessage(id, mine = mine, text = text, at = "2026-12-30T10:00:00Z", kind = kind)

    @Test fun myOwnMessagesAreNeverTranslated() {
        assertFalse(shouldTranslate(msg(1, mine = true), emptySet(), emptySet()))
    }

    @Test fun aMessageIsNeverTranslatedTwice() {
        assertTrue(shouldTranslate(msg(2, mine = false), emptySet(), emptySet()))
        assertFalse(shouldTranslate(msg(2, mine = false), setOf(2L), emptySet()))   // already translated
        assertFalse(shouldTranslate(msg(2, mine = false), emptySet(), setOf(2L)))   // in flight
    }

    @Test fun emptyAndMediaMessagesAreSkipped() {
        assertFalse(shouldTranslate(msg(3, mine = false, text = "  "), emptySet(), emptySet()))
        assertFalse(shouldTranslate(msg(4, mine = false, kind = "gift"), emptySet(), emptySet()))
        assertFalse(shouldTranslate(msg(5, mine = false, kind = "image"), emptySet(), emptySet()))
    }

    @Test fun theLanguageIsGuessedFromTheScript() {
        assertEquals("ar", Translate.guessLanguage("شلونك يا صاحبي"))
        assertEquals("ru", Translate.guessLanguage("привет"))
        assertEquals("he", Translate.guessLanguage("שלום"))
        assertEquals("en", Translate.guessLanguage("hello there"))
        assertNull(Translate.guessLanguage("123 456"))
    }

    @Test fun aMixedMessageGoesByTheMajorityOfItsLetters() {
        // One Arabic word inside an English sentence is an English sentence.
        assertEquals("latin", Translate.dominantScript("are you coming tonight? مرحبا"))
        assertEquals("ar", Translate.dominantScript("مرحبا شلونك اليوم ok"))
        // Emoji, digits and punctuation are not letters and settle nothing.
        assertNull(Translate.dominantScript("123 🙂 !!!"))
    }

    @Test fun theButtonOnlyAppearsWhenThereIsSomethingToTranslate() {
        assertTrue(Translate.needsTranslation("hello", "ar"))       // English into Arabic: yes
        assertFalse(Translate.needsTranslation("مرحبا", "ar"))      // already my language
        assertFalse(Translate.needsTranslation("merhaba", "tr"))    // Turkish into Turkish
        assertFalse(Translate.needsTranslation("123 456", "ar"))    // nothing to translate
        assertFalse(Translate.needsTranslation("🙂🙂", "ar"))
        assertTrue(Translate.needsTranslation("merhaba", "ar"))     // Turkish into Arabic: yes
    }

    @Test fun aStatedLanguageIsOnlyUsedWhenItsScriptMatches() {
        assertEquals("latin", Translate.scriptOf("tr"))
        assertEquals("ar", Translate.scriptOf("ar"))
        assertEquals("ru", Translate.scriptOf("ru"))
        assertEquals("other", Translate.scriptOf("ja"))
        assertNull(Translate.scriptOf(""))
        assertNull(Translate.scriptOf(null))
    }
}
