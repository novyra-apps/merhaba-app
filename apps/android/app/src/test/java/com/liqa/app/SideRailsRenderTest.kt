package com.liqa.app

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import com.liqa.app.ui.CallSideRails
import com.liqa.app.ui.theme.BlatShamiTheme
import org.junit.Rule
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Draws only the side rails, at the middle band's real size on Ahmad's phone: 2400px tall minus the
 * header and the control bar. The full call chrome animates forever, so it is not rendered here.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "ar-rEG-w393dp-h669dp-xxhdpi")
class SideRailsRenderTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun railsDoNotOverlap() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            BlatShamiTheme {
                Box(Modifier.fillMaxSize().background(Color(0xFF0E1B14))) {
                    CallSideRails(
                        friendStatus = "none", filter = MFilter.NONE,
                        onFriend = {}, onGift = {}, onReport = {}, onFlip = {}, onToggleFilters = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        rule.mainClock.advanceTimeBy(2000)
        // The point of this test is that no two rail actions land on top of each other, so the boxes
        // are compared instead of the pixels: the rails animate forever and never go idle.
        val boxes = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().map { it.boundsInRoot }
        assertTrue("expected the rail actions, found ${boxes.size}", boxes.size >= 5)
        for (i in boxes.indices) for (j in i + 1 until boxes.size) {
            assertFalse("rail $i overlaps rail $j", boxes[i].overlaps(boxes[j]))
        }
    }
}
