package com.liqa.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.liqa.app.ui.MerhabaMyProfileScreen
import com.liqa.app.ui.MerhabaTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant

/** The profile of an account whose first posts are waiting for a moderator. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w390dp-h844dp-xhdpi")
class PendingPostsShotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val me = MProfile("u1", "أحمد", "أحب القهوة والمشي", "TR", "ar", "male", false, 1996, null, null)

    private fun shot(name: String) {
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        v.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(1170, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(2532, android.view.View.MeasureSpec.EXACTLY),
        )
        v.layout(0, 0, v.measuredWidth, v.measuredHeight)
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        val dir = File("build/shots2").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun profileShowsThePostsWaitingForReview() {
        val pending = listOf(
            MPendingPost("p1", "قهوة الصبح", Instant.now().plusSeconds(3 * 3600).toString()),
            MPendingPost("p2", "غروب من الكورنيش", Instant.now().plusSeconds(40 * 60).toString()),
            MPendingPost("p3", "", Instant.now().plusSeconds(30).toString()),
        )
        rule.setContent {
            MerhabaTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    MerhabaMyProfileScreen(
                        profile = me, posts = emptyList(), photos = emptyMap(), avatar = null, friendsCount = 4,
                        onEdit = {}, onSettings = {}, onPost = {}, onRefresh = {}, onAddPhoto = {},
                        pending = pending,
                    )
                }
            }
        }
        shot("m-profile-pending")
    }
}
