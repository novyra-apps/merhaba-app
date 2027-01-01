package com.liqa.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import com.liqa.app.ui.MerhabaThreadScreen
import com.liqa.app.ui.theme.BlatShamiTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Renders the conversation with a tombstone in it, so the header and the deleted line can be looked at. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w390dp-h844dp-xhdpi")
class ThreadDeleteShotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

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
        val dir = File("build/shots3").apply { mkdirs() }
        File(dir, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun show() {
        val social = MerhabaSocial({ null }, { it() })
        val peer = MPeer("u2", "سارة", null, "TR", "ar", "female", null)
        val msgs = listOf(
            MMessage(1, false, "تشرفنا 😊 كيف الجو عندك؟", "2026-12-31T00:12:00Z"),
            MMessage(2, true, "بارد وممطر، أحب هالجو", "2026-12-31T00:13:00Z"),
            MMessage(3, false, "", "2026-12-31T00:14:00Z", kind = "deleted", deleted = true),
        )
        rule.setContent {
            BlatShamiTheme {
                Surface(color = com.liqa.app.ui.theme.Blat.t.bg, modifier = Modifier.fillMaxSize()) {
                    MerhabaThreadScreen(social, peer, onBack = {}, initialMessages = msgs)
                }
            }
        }
        rule.waitForIdle()
    }

    @Test fun threadWithATombstone() {
        show()
        shot("thread-tombstone.png")
    }

    @Test fun deleteDialog() {
        show()
        rule.onNodeWithText("بارد وممطر، أحب هالجو").performTouchInput { longClick() }
        rule.waitForIdle()
        shot("thread-delete-dialog.png")
    }
}
