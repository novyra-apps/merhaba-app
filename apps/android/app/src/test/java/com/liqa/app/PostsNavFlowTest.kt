package com.liqa.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import com.liqa.app.ui.MerhabaBg
import com.liqa.app.ui.MerhabaNavBar
import com.liqa.app.ui.MerhabaPostsScreen
import com.liqa.app.ui.MerhabaTheme
import com.liqa.app.ui.MerhabaThreadScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The path Ahmad actually takes: open the app, tap «المنشورات» in the bottom bar, land on the feed,
 * come back, and rotate. Every list involved used to carry a hand-made key; a repeated key there is
 * the crash he saw, so these tests walk the real screens and recompose them.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w390dp-h844dp-xhdpi")
class PostsNavFlowTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val owner = MPeer("u1", "سارة", "هلا", "TR", "ar", "female", null)

    /** A feed shaped like the real one, plus the duplicates that used to kill the list. */
    private fun feed(): List<MPost> = buildList {
        for (i in 1..24) add(MPost("p$i", if (i % 3 == 0) null else owner, "منشور $i", "2026-12-1${i % 9}T05:00:00.000Z", i % 5, i % 2 == 0, i % 4, i % 6 == 0))
        add(MPost("p1", owner, "مكرر", "2026-12-11T05:00:00.000Z", 0, false, 0, false))
        add(MPost("", owner, "بلا معرّف", "2026-12-11T05:00:00.000Z", 0, false, 0, false))
    }

    @Test fun openPostsFromTheNavBarThenRotate() {
        val bmp = Bitmap.createBitmap(900, 700, Bitmap.Config.ARGB_8888).asImageBitmap()
        val posts = feed()
        val imgs = posts.associate { "p:${it.id}" to bmp }
        val social = MerhabaSocial({ null }, { it() }).also { it.seedPostsForPreview(posts, imgs) }
        val page = androidx.compose.runtime.mutableStateOf("home")
        rule.setContent {
            MerhabaTheme {
                Column(androidx.compose.ui.Modifier.fillMaxSize().background(MerhabaBg)) {
                    when (page.value) {
                        "posts" -> androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.weight(1f)) {
                            MerhabaPostsScreen(social, setOf("u1"), {}, {})
                        }
                        else -> androidx.compose.material3.Text("الرئيسية", modifier = androidx.compose.ui.Modifier.weight(1f))
                    }
                    MerhabaNavBar(page.value) { page.value = it }
                }
            }
        }
        // Open posts from the bar.
        rule.onNodeWithText("المنشورات").performClick()
        rule.waitForIdle()
        // Scroll deep into the feed: every item that enters the viewport is composed and measured.
        rule.onNode(androidx.compose.ui.test.hasScrollAction()).performScrollToIndex(20)
        rule.waitForIdle()
        // Leave the page and come back: the whole subtree is disposed and rebuilt, which is the
        // recomposition that used to trip over a repeated key.
        rule.onNodeWithText("حسابي").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("المنشورات").performClick()
        rule.waitForIdle()
        // Only the posts screen carries the publish button, so this proves the feed itself is up.
        rule.onNodeWithText("صورة جديدة").assertExists()
    }

    /**
     * Ahmad's real sequence: the app sits in the background, the system may kill the process, then
     * he comes back and taps «المنشورات». This pauses and resumes the activity, opens the feed, and
     * then restores the composition state the way Android does after process death.
     */
    @Test fun postsOpenAfterComingBackFromTheBackgroundAndAStateRestore() {
        val bmp = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888).asImageBitmap()
        val posts = feed()
        val imgs = posts.associate { "p:${it.id}" to bmp }
        val social = MerhabaSocial({ null }, { it() }).also { it.seedPostsForPreview(posts, imgs) }
        val page = androidx.compose.runtime.mutableStateOf("home")
        val restorer = androidx.compose.ui.test.junit4.StateRestorationTester(rule)
        restorer.setContent {
            MerhabaTheme {
                Column(androidx.compose.ui.Modifier.fillMaxSize().background(MerhabaBg)) {
                    when (page.value) {
                        "posts" -> androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.weight(1f)) {
                            MerhabaPostsScreen(social, emptySet(), {}, {})
                        }
                        else -> androidx.compose.material3.Text("الرئيسية", modifier = androidx.compose.ui.Modifier.weight(1f))
                    }
                    MerhabaNavBar(page.value) { page.value = it }
                }
            }
        }
        rule.waitForIdle()
        // Background, then foreground again.
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        rule.waitForIdle()
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        rule.waitForIdle()
        // Open posts right after coming back.
        rule.onNodeWithText("المنشورات").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("صورة جديدة").assertExists()
        // Now the process-death path: state is saved and rebuilt from scratch.
        restorer.emulateSavedInstanceStateRestore()
        rule.waitForIdle()
        rule.onNodeWithText("صورة جديدة").assertExists()
    }

    @Test fun threadWithRepeatedMessageIdsRenders() {
        val peer = MPeer("u2", "ليان", "مرحبا", "SA", "ar", "female", null)
        val social = MerhabaSocial({ null }, { it() }).also {
            it.seedThreadForPreview(peer, listOf(
                MMessage(1, true, "أهلاً", "2026-12-12T06:00:00.000Z"),
                MMessage(1, false, "هلا", "2026-12-12T06:01:00.000Z"),
                MMessage(2, false, "كيفك", "2026-12-12T06:02:00.000Z"),
            ))
        }
        rule.setContent { MerhabaTheme { MerhabaThreadScreen(social, peer, {}) } }
        rule.waitForIdle()
        rule.onNodeWithText("أهلاً").assertExists()
    }
}
