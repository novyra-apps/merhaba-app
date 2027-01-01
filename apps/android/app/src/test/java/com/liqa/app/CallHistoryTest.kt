package com.liqa.app

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The call history words and the duration format. Robolectric, because the words are resources. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w390dp-h844dp-xhdpi")
class CallHistoryTest {
    @Test fun durationIsMinutesAndSeconds() {
        assertEquals("0:08", callDurationText(8))
        assertEquals("1:05", callDurationText(65))
        assertEquals("10:00", callDurationText(600))
        assertEquals("0:00", callDurationText(-3))
    }

    @Test fun statusAndDirectionWords() {
        assertEquals("لم تُرد", callStatusText("missed"))
        assertEquals("مرفوضة", callStatusText("declined"))
        assertEquals("ملغاة", callStatusText("cancelled"))
        assertEquals("انتهت", callStatusText("completed"))
        assertEquals("مكالمة صادرة", callDirectionText(true))
        assertEquals("مكالمة واردة", callDirectionText(false))
    }
}
