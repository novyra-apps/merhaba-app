package com.liqa.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.liqa.app.ui.MerhabaAppealScreen
import com.liqa.app.ui.MerhabaBg
import com.liqa.app.ui.MerhabaNoticesScreen
import com.liqa.app.ui.MerhabaPrivacyScreen
import com.liqa.app.ui.MerhabaSettingsScreen
import com.liqa.app.ui.MerhabaTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Renders the moderation screens the seven fixes added, one PNG each, into build/shots2. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w390dp-h844dp-xhdpi")
class ModerationShotsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String, content: @Composable () -> Unit) {
        rule.setContent { MerhabaTheme { Surface(color = MerhabaBg, modifier = Modifier.fillMaxSize()) { content() } } }
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        v.measure(android.view.View.MeasureSpec.makeMeasureSpec(1170, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(2532, android.view.View.MeasureSpec.EXACTLY))
        v.layout(0, 0, v.measuredWidth, v.measuredHeight)
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        val dir = File("build/shots2").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun appeal() {
        val s = listOf(MSanction("s1", "suspension", "٣ بلاغات من أشخاص مختلفين", "2026-12-31T10:00:00Z", "active"))
        shot("moderation-appeal") { MerhabaAppealScreen(MState.Restricted(s), null, { _, _ -> }, {}) }
    }

    @Test fun noticesWithAppeal() {
        val items = listOf(
            MNotice("n1", "sanction", "Sanction", "Your account is suspended pending review.", false, "2026-12-31T00:30:00Z"),
            MNotice("n2", "friend_request", "Friend request", "Lina sent you a friend request.", true, "2026-12-30T22:10:00Z"),
        )
        shot("moderation-notices") { MerhabaNoticesScreen(items, onBack = {}, onAppeal = {}, initialTab = 1) }
    }

    @Test fun settingsWithBlockedNames() {
        val social = MerhabaSocial({ null }, { it() })
        shot("moderation-settings") { MerhabaSettingsScreen(social, {}, {}, onAppeal = {}) }
    }
}

/** The privacy page, rendered in both token sets. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w390dp-h844dp-xhdpi")
class PrivacyShotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String, content: @Composable () -> Unit) {
        rule.setContent { Surface(color = com.liqa.app.ui.theme.BlatLight.bg, modifier = Modifier.fillMaxSize()) { content() } }
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        v.measure(android.view.View.MeasureSpec.makeMeasureSpec(1170, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(2532, android.view.View.MeasureSpec.EXACTLY))
        v.layout(0, 0, v.measuredWidth, v.measuredHeight)
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        val dir = File("build/shots2").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun privacy() {
        val social = MerhabaSocial({ null }, { it() })
        shot("privacy") {
            MerhabaPrivacyScreen(social, onBack = {}, initial = MPrivacy("friends_of_friends", true, false))
        }
    }
}
