package com.liqa.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoQualityTest {
    @Test fun wifiGetsTheFullProfile() {
        val p = VideoQuality.forNetwork(cellular = false, recovering = false)
        assertEquals(VideoQuality.WIFI, p)
        assertEquals(1280, p.width)
    }

    @Test fun cellularIsCappedLowerThanWifi() {
        val cell = VideoQuality.forNetwork(cellular = true, recovering = false)
        assertEquals(VideoQuality.CELLULAR, cell)
        assertTrue("cellular ceiling must be below wifi", cell.maxBitrateBps < VideoQuality.WIFI.maxBitrateBps)
        assertTrue("and the frame must be smaller", cell.width < VideoQuality.WIFI.width)
    }

    @Test fun aReconnectingCallDropsToTheWeakProfile() {
        assertEquals(VideoQuality.WEAK, VideoQuality.forNetwork(cellular = false, recovering = true))
        assertEquals(VideoQuality.WEAK, VideoQuality.forNetwork(cellular = true, recovering = true))
    }

    @Test fun aStillStrugglingCallStaysWeak() {
        assertEquals(VideoQuality.WEAK, VideoQuality.forNetwork(cellular = false, recovering = false, poor = true))
    }

    @Test fun profilesAreOrderedAndSane() {
        assertTrue(VideoQuality.WEAK.maxBitrateBps < VideoQuality.CELLULAR.maxBitrateBps)
        assertTrue(VideoQuality.CELLULAR.maxBitrateBps < VideoQuality.WIFI.maxBitrateBps)
        listOf(VideoQuality.WIFI, VideoQuality.CELLULAR, VideoQuality.WEAK).forEach {
            assertTrue(it.fps in 15..30)
            assertEquals(0, it.width % 2)
            assertEquals(0, it.height % 2)
        }
    }
}
