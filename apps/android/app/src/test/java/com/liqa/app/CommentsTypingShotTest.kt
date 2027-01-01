package com.liqa.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.liqa.app.ui.CommentsSheetBody
import com.liqa.app.ui.MerhabaTheme
import com.liqa.app.ui.MerhabaThreadScreen
import com.liqa.app.ui.theme.BlatShamiTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The two screens this build adds: a comment list where a reply names its parent and a like shows
 * its count, and a conversation whose header says the other person is typing.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w390dp-h844dp-xhdpi")
class CommentsTypingShotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val sara = MPeer("u1", "سارة", "مرحبا", "TR", "ar", "female", null)
    private val omar = MPeer("u3", "عمر", "مرحبا", "TR", "ar", "male", null)

    private fun save(name: String, bmp: Bitmap) {
        val dir = File("build/shots2").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun drawDecor(name: String) {
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        v.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(1170, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(2532, android.view.View.MeasureSpec.EXACTLY),
        )
        v.layout(0, 0, v.measuredWidth, v.measuredHeight)
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        save(name, bmp)
    }

    @Test fun commentsWithLikesAndARepliedToComment() {
        val first = MComment("c1", omar, "شكلها زاكية، من وين؟", "2026-12-31T06:10:00.000Z", likes = 2, likedByMe = true)
        val answer = MComment("c2", sara, "من مقهى بالكورة", "2026-12-31T06:12:00.000Z", parentId = "c1", likes = 1)
        val third = MComment("c3", omar, "بمرّ عليه بكرا", "2026-12-31T06:20:00.000Z")
        // The sheet itself opens in its own window, which Robolectric never draws, so the shot is the
        // sheet's own content composable inside the same surface the sheet uses.
        rule.setContent {
            MerhabaTheme {
                Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxWidth().padding(top = 40.dp)) {
                        CommentsSheetBody(
                            comments = listOf(first, answer, third),
                            onSend = {}, onLike = {}, onReply = {}, replyTo = first, onCancelReply = {},
                        )
                    }
                }
            }
        }
        drawDecor("m-comments")
    }

    @Test fun threadHeaderSaysTheOtherPersonIsTyping() {
        val social = MerhabaSocial({ null }, { it() })
        val msgs = listOf(
            MMessage(1, false, "مرحبا! كيفك؟", "2026-12-31T00:10:00Z"),
            MMessage(2, true, "تمام، إنت كيفك؟", "2026-12-31T00:11:00Z"),
        )
        social.seedThreadForPreview(sara, msgs)
        social.peerTyping()
        rule.setContent {
            BlatShamiTheme {
                Surface(color = com.liqa.app.ui.theme.Blat.t.bg, modifier = Modifier.fillMaxSize()) {
                    MerhabaThreadScreen(social, sara, onBack = {}, initialMessages = msgs)
                }
            }
        }
        drawDecor("m-typing")
    }
}
