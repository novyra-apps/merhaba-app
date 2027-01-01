package com.liqa.app

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The words and the chat list line of the notification batch. Pure logic, no device. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w390dp-h844dp-xhdpi")
class NoticeBatchTest {
    @Test fun everyNoticeTypeHasItsOwnArabicText() {
        assertEquals("رسالة جديدة", Push.textFor("message").first)
        assertEquals("إعجاب جديد", Push.textFor("post_like").first)
        assertEquals("تعليق جديد", Push.textFor("post_comment").first)
        assertEquals("طلب صداقة", Push.textFor("friend_request").first)
        assertEquals("قبلوا صداقتك", Push.textFor("friend_accepted").first)
        assertEquals("دعوة انقبلت", Push.textFor("invite_claimed").first)
        assertEquals("إشعار عن حسابك", Push.textFor("sanction").first)
        assertEquals("قرار الاستئناف", Push.textFor("appeal").first)
        // An unknown or missing type still says something readable, and never an English line.
        assertEquals(Push.GENERIC_TITLE, Push.textFor(null).first)
        assertEquals(Push.GENERIC_TITLE, Push.textFor("something_new").first)
        val all = listOf("message", "post_like", "post_comment", "friend_request", "friend_accepted", "invite_claimed", "sanction", "appeal")
        assertEquals(all.size, all.map { Push.textFor(it).first }.toSet().size)   // no two types share a title
        val longDash = "\u2014"
        all.forEach { assertFalse(Push.textFor(it).second.contains(longDash)) }   // no long dash in anything the user sees
    }

    @Test fun chatListLineNamesTheKindWhenThereIsNoText() {
        assertEquals("مرحبا", chatPreview("مرحبا", "text"))
        assertEquals("صورة", chatPreview("", "image"))
        assertEquals("فيديو", chatPreview("", "video"))
        assertEquals("هدية", chatPreview("", "gift"))
        assertEquals("مرفق", chatPreview("", "text"))
        assertEquals("مرفق", chatPreview("", "unknown_kind"))
        // A caption always wins over the kind: it is what the sender wrote.
        assertEquals("شوف هاد", chatPreview("شوف هاد", "image"))
    }
}
