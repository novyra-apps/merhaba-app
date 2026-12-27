package com.liqa.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
        MerhabaSocial({ null }, { it() }).also { it.seedPostsForPreview(posts, imgs) }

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
        val s = MerhabaSocial({ null }, { it() })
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

/**
 * The posts screen opened the way the phone opens it: Arabic locale, a full page of posts with
 * photos and avatars. The crash Ahmad sees on the device is a composition/layout failure that the
 * English-locale shot test never exercised.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w390dp-h844dp-xhdpi")
class PostsArabicLocaleTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun postsOpenInArabicWithAFullFeed() {
        val bmp = Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888).asImageBitmap()
        val owner = MPeer("u9", "ليان", "هلا", "SA", "ar", "female", null)
        val posts = (1..25).map { i ->
            MPost("p$i", if (i % 4 == 0) null else owner.copy(id = "u${i % 3}", displayName = "عضو $i"),
                if (i % 5 == 0) "" else "منشور رقم $i — نص عربي طويل شوي عشان نتأكد إن السطر بيلتف بلا كسر",
                "2026-12-2${i % 9}T0${i % 9}:15:00.000Z", i % 7, i % 2 == 0, i % 3, i % 6 == 0)
        }
        val imgs = posts.associate { "p:${it.id}" to bmp } + posts.mapNotNull { it.owner?.id }.associate { "u:$it" to bmp }
        val social = MerhabaSocial({ null }, { it() }).also { it.seedPostsForPreview(posts, imgs) }
        rule.setContent { MerhabaTheme { MerhabaPostsScreen(social, setOf("u1", "u2"), {}, {}) } }
        rule.waitForIdle()
        // Nothing thrown: the screen composed, measured and laid out with the Arabic locale active.
        rule.onNodeWithText("المنشورات").assertExists()
    }

    @Test fun duplicateAndBlankIdsStillRender() {
        // The device crash: two rows with the same id -> LazyColumn throws "Key ... was already used".
        val dup = listOf(
            MPost("same", null, "أ", "2026-12-12T06:00:00.000Z", 0, false, 0, false),
            MPost("same", null, "ب", "2026-12-12T06:00:00.000Z", 0, false, 0, false),
            MPost("", null, "ج", "2026-12-12T06:00:00.000Z", 0, false, 0, false),
            MPost("", null, "د", "2026-12-12T06:00:00.000Z", 0, false, 0, false),
        )
        val social = MerhabaSocial({ null }, { it() }).also { it.seedPostsForPreview(dup, emptyMap()) }
        rule.setContent { MerhabaTheme { MerhabaPostsScreen(social, emptySet(), {}, {}) } }
        rule.waitForIdle()
        rule.onNodeWithText("المنشورات").assertExists()
    }

    @Test fun navBarSwitchesToPosts() {
        val page = androidx.compose.runtime.mutableStateOf("home")
        rule.setContent {
            MerhabaTheme {
                androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxSize().background(MerhabaBg)) {
                    androidx.compose.material3.Text("page=" + page.value)
                    com.liqa.app.ui.MerhabaNavBar(page.value) { page.value = it }
                }
            }
        }
        rule.onNodeWithText("المنشورات").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("page=posts").assertExists()
    }
}
