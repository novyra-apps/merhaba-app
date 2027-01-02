package com.liqa.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.liqa.app.ui.CallChrome
import com.liqa.app.ui.MerhabaTheme
import com.liqa.app.ui.theme.BlatShamiTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The call screen over a stand-in camera frame, saved as a PNG so the chrome can be looked at. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w390dp-h844dp-xhdpi")
class CallShotsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String, content: @Composable () -> Unit) {
        rule.setContent { BlatShamiTheme { content() } }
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

    /** A stand-in for the camera frame: a gradient, because a test has no camera. */
    @Composable
    private fun fakeVideo() {
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF4A5A52), Color(0xFF22302B)))))
    }

    @Test fun connected() {
        val peer = PeerInfo(id = "u2", name = "سارة", gender = "female", age = 24, country = "TR")
        shot("call-connected") {
            MerhabaTheme {
                CallChrome(
                    phase = CallPhase.Connected,
                    peer = peer, peerName = "سارة", seconds = 134,
                    micOn = true, camOn = true, remoteCamOn = true, slow = false, notice = null,
                    chat = listOf(ChatLine(mine = true, text = "مرحبا! من إسطنبول 🇹🇷", id = 1)),
                    chatUnread = 0, chatOpen = false, gift = null,
                    myName = "أحمد", myAvatar = null,
                    remote = { fakeVideo() }, selfView = { fakeVideo() },
                    onMic = {}, onCam = {}, onFlip = {}, onNext = {}, onEnd = {}, onChat = {}, onSendChat = {},
                    onFriend = {}, friendStatus = "none", onGift = {}, onReport = {}, onProfile = {},
                    showFilters = false, onToggleFilters = {},
                )
            }
        }
    }

    /** The filter line the owner asked for: does the beauty processor sit in the outgoing path? */
    @Test fun filterLine() {
        val peer = PeerInfo(id = "u2", name = "سارة", gender = "female", age = 24, country = "TR")
        shot("call-filter-line") {
            MerhabaTheme {
                CallChrome(
                    phase = CallPhase.Connected,
                    peer = peer, peerName = "سارة", seconds = 42,
                    micOn = true, camOn = true, remoteCamOn = true, slow = false, notice = null,
                    chat = emptyList(), chatUnread = 0, chatOpen = false, gift = null,
                    myName = "أحمد", myAvatar = null,
                    remote = { fakeVideo() }, selfView = { fakeVideo() },
                    onMic = {}, onCam = {}, onFlip = {}, onNext = {}, onEnd = {}, onChat = {}, onSendChat = {},
                    onFriend = {}, friendStatus = "none", onGift = {}, onReport = {}, onProfile = {},
                    showFilters = false, onToggleFilters = {},
                    filterState = "attached",
                )
            }
        }
    }
}
