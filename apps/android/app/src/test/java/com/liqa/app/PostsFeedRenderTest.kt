package com.liqa.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.liqa.app.ui.MerhabaPostsScreen
import com.liqa.app.ui.MerhabaTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The photo feed with actual posts in it. The older shot test only ever rendered the empty state,
 * so a crash inside the post card would never have been caught before a device did.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PostsFeedRenderTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun social(posts: List<MPost>, imgs: Map<String, androidx.compose.ui.graphics.ImageBitmap> = emptyMap()) =
        MerhabaSocial({ null }) { it() }.also { it.seedPostsForPreview(posts, imgs) }

    private val sara = MPeer("u1", "Sara", "مرحبا", "TR", "ar", "female", null)

    @Test fun feedWithPostsRenders() {
        val bmp = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888).asImageBitmap()
        val list = listOf(
            MPost("p1", sara, "أول صورة", "2026-12-12T06:00:00.000Z", 3, true, 2, false),
            MPost("p2", sara, "", "2026-12-11T06:00:00.000Z", 0, false, 0, false),
        )
        rule.setContent { MerhabaTheme { MerhabaPostsScreen(social(list, mapOf("p:p1" to bmp)), setOf("u1"), {}, {}) } }
        rule.waitForIdle()
    }

    @Test fun feedWithAnOwnerlessPostAndLongCaptionRenders() {
        val list = listOf(
            MPost("p3", null, "ب".repeat(500), "2026-12-12T06:00:00.000Z", 0, false, 0, true),
            MPost("p4", sara.copy(country = null, gender = null, profileImage = null), "x", "2026-12-10T06:00:00.000Z", 12, false, 9, false),
        )
        rule.setContent { MerhabaTheme { MerhabaPostsScreen(social(list), emptySet(), {}, {}) } }
        rule.waitForIdle()
    }

    @Test fun feedSurvivesALargePhoto() {
        val big = Bitmap.createBitmap(1600, 1600, Bitmap.Config.ARGB_8888).asImageBitmap()
        val list = listOf(MPost("p5", sara, "كبيرة", "2026-12-12T06:00:00.000Z", 1, false, 0, false))
        rule.setContent { MerhabaTheme { MerhabaPostsScreen(social(list, mapOf("p:p5" to big)), emptySet(), {}, {}) } }
        rule.waitForIdle()
    }
}

/** The decode budget: big photos must be sampled down, small ones left alone. */
class PhotoSampleTest {
    @org.junit.Test fun samplesLargePhotosDownToScreenSize() {
        val s = MerhabaSocial({ null }) { it() }
        org.junit.Assert.assertEquals(1, s.sampleFor(1080, 800))
        org.junit.Assert.assertEquals(2, s.sampleFor(2160, 1600))
        org.junit.Assert.assertEquals(2, s.sampleFor(4000, 3000))   // 2000px long edge, still >= 1080
        org.junit.Assert.assertEquals(1, s.sampleFor(640, 480))
    }
}
