package com.liqa.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import com.liqa.app.ui.MerhabaBg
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

    private fun shot(name: String) {
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        v.measure(android.view.View.MeasureSpec.makeMeasureSpec(1170, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(2532, android.view.View.MeasureSpec.EXACTLY))
        v.layout(0, 0, v.measuredWidth, v.measuredHeight)
        val bmp = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        val out = File("build/shots2/$name.png").apply { parentFile?.mkdirs() }
        java.io.FileOutputStream(out).use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun feedWithPostsRenders() {
        val bmp = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888).asImageBitmap()
        val list = listOf(
            MPost("p1", sara, "أول صورة", "2026-12-12T06:00:00.000Z", 3, true, 2, false),
            MPost("p2", sara, "", "2026-12-11T06:00:00.000Z", 0, false, 0, false),
        )
        rule.setContent { MerhabaTheme { MerhabaPostsScreen(social(list, mapOf("p:p1" to bmp)), setOf("u1"), {}, {}) } }
        rule.waitForIdle()
        shot("m-posts-feed")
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

/** The nav bar on its own, so the raised centre button can be checked without the whole app shell. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class NavBarShotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun navBarRenders() {
        rule.setContent {
            MerhabaTheme {
                androidx.compose.foundation.layout.Box(
                    androidx.compose.ui.Modifier.fillMaxSize().background(MerhabaBg),
                    contentAlignment = androidx.compose.ui.Alignment.BottomCenter,
                ) { com.liqa.app.ui.MerhabaNavBar("posts") {} }
            }
        }
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        v.measure(android.view.View.MeasureSpec.makeMeasureSpec(1170, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(2532, android.view.View.MeasureSpec.EXACTLY))
        v.layout(0, 0, v.measuredWidth, v.measuredHeight)
        val bmp = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        val out = File("build/shots2/nav-bar.png").apply { parentFile?.mkdirs() }
        java.io.FileOutputStream(out).use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }
}
