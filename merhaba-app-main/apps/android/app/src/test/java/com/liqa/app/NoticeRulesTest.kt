package com.liqa.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoticeRulesTest {
    @Test fun announcesOnlyUnreadAndUnannounced() {
        val items = listOf("a" to false, "b" to true, "c" to false)
        assertEquals(listOf("a", "c"), NoticeRules.freshIds(items, emptySet()))
        assertEquals(listOf("c"), NoticeRules.freshIds(items, setOf("a")))
        assertEquals(emptyList<String>(), NoticeRules.freshIds(items, setOf("a", "c")))
    }

    @Test fun aNewNoticeIsAnnouncedAfterAnEarlierBatchWasAnnounced() {
        val first = NoticeRules.freshIds(listOf("a" to false, "b" to false), emptySet())
        val known = NoticeRules.remember(emptySet(), first)
        assertEquals(listOf("z"), NoticeRules.freshIds(listOf("a" to true, "b" to true, "z" to false), known))
    }

    @Test fun rememberedIdsStayBounded() {
        val many = (1..250).map { "n$it" }
        val known = NoticeRules.remember(emptySet(), many)
        assertTrue(known.size <= NoticeRules.MAX_REMEMBERED)
        assertTrue("n250" in known)
    }
}
