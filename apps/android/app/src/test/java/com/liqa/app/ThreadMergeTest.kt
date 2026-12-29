package com.liqa.app

import org.junit.Assert.*
import org.junit.Test

/** One message must appear once, even when two polls fetch the same window. Pure logic, no device. */
class ThreadMergeTest {
    private fun m(id: Long, text: String = "رسالة $id") = MMessage(id, mine = true, text = text, at = "2026-12-30T10:00:00Z")

    @Test fun appendsNewMessagesInOrder() {
        assertEquals(listOf(1L, 2L), mergeThread(emptyList(), listOf(m(1), m(2))).map { it.id })
        assertEquals(listOf(1L, 2L, 3L), mergeThread(listOf(m(1), m(2)), listOf(m(3))).map { it.id })
    }

    @Test fun aPollThatRepeatsTheSameMessageAddsNothing() {
        // This is the bug: send a message, then a poll returns it, and it showed up twice.
        val afterSend = listOf(m(1), m(2))
        val poll = listOf(m(2))
        assertEquals(listOf(1L, 2L), mergeThread(afterSend, poll).map { it.id })
        // Two polls in flight, both returning the same window.
        val both = mergeThread(mergeThread(afterSend, poll), poll)
        assertEquals(2, both.size)
    }

    @Test fun keepsTheOrderEvenWhenAPollReturnsOutOfOrder() {
        assertEquals(listOf(1L, 2L, 3L), mergeThread(listOf(m(1), m(3)), listOf(m(2))).map { it.id })
    }

    @Test fun anEmptyPollChangesNothing() {
        val existing = listOf(m(1))
        assertSame(existing, mergeThread(existing, emptyList()))
    }

    @Test fun mediaAndGiftMessagesDedupeByTheSameId() {
        val photo = MMessage(5, mine = true, text = "", at = "2026-12-30T10:00:00Z", kind = "image", mediaUrl = "/v1/chats/media/5")
        val gift = MMessage(6, mine = false, text = "", at = "2026-12-30T10:01:00Z", kind = "gift", gift = "🌹")
        val once = mergeThread(emptyList(), listOf(photo, gift))
        val again = mergeThread(once, listOf(photo, gift))
        assertEquals(2, again.size)
        assertEquals("image", again[0].kind)
        assertEquals("gift", again[1].kind)
    }
}
