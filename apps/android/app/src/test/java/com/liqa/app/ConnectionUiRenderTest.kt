package com.liqa.app

import android.graphics.Bitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performClick
import com.liqa.app.ui.ConnectionNotice
import com.liqa.app.ui.LiqaBackground
import com.liqa.app.ui.LiqaTheme
import com.liqa.app.ui.SearchingContent
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w390dp-h844dp-xhdpi")
class ConnectionUiRenderTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun shot(name: String) {
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        v.measure(android.view.View.MeasureSpec.makeMeasureSpec(1170, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(2532, android.view.View.MeasureSpec.EXACTLY))
        v.layout(0, 0, v.measuredWidth, v.measuredHeight)
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        val dir = File(System.getProperty("liqa.shots") ?: "build/shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun host(content: @androidx.compose.runtime.Composable () -> Unit) {
        rule.setContent {
            LiqaTheme {
                androidx.compose.material3.Surface(color = LiqaBackground, modifier = Modifier.fillMaxSize()) { content() }
            }
        }
    }

    @Test fun searchingWaking() {
        host { SearchingContent(ConnState(ConnPhase.Waking, 2, 4), "Ahmad", null) {} }
        rule.onNodeWithText("الخادم يستيقظ...").assertIsDisplayed()
        shot("searching-waking")
    }

    @Test fun searchingQueued() {
        rule.mainClock.autoAdvance = false
        host { SearchingContent(ConnState(ConnPhase.Queued, 1, 4), "Ahmad", null) {} }
        rule.onNodeWithText("ندور على شخص مناسب...").assertIsDisplayed()
        shot("searching-queued")
    }

    @Test fun failureRetryable() {
        var retried = 0
        val st = ConnState(ConnPhase.Failed, 4, 4, ServerErrors.failureFor("connection_failed"))
        host { Column(Modifier.padding(20.dp)) { Spacer(Modifier.height(60.dp)); ConnectionNotice(st, null, { retried++ }, {}) } }
        rule.onNodeWithText("حاول مرة أخرى").assertIsDisplayed().performClick()
        assertEquals(1, retried)
        shot("failure-retryable")
    }

    @Test fun failureNotAllowedHasNoRetry() {
        val st = ConnState(ConnPhase.Failed, 1, 4, ServerErrors.failureFor("not_allowed"))
        host { Column(Modifier.padding(20.dp)) { Spacer(Modifier.height(60.dp)); ConnectionNotice(st, null, {}, {}) } }
        rule.onNodeWithText("إغلاق").assertIsDisplayed()
        rule.onNodeWithText("حاول مرة أخرى").assertDoesNotExist()
        shot("failure-not-allowed")
    }
}
