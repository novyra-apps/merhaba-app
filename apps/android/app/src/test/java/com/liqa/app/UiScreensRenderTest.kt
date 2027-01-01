package com.liqa.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.liqa.app.ui.BlockDialog
import com.liqa.app.ui.CallChrome
import com.liqa.app.ui.GiftDialog
import com.liqa.app.ui.PeerProfileDialog
import com.liqa.app.ui.WaitingScreen
import androidx.compose.ui.test.performTextInput
import com.liqa.app.ui.MatchingContent
import com.liqa.app.ui.ShellScaffold
import com.liqa.app.ui.LiqaBackground
import com.liqa.app.ui.LiqaTheme
import com.liqa.app.ui.MoreDialog
import com.liqa.app.ui.ReportDialog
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
class UiScreensRenderTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String) {
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        v.measure(android.view.View.MeasureSpec.makeMeasureSpec(1170, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(2532, android.view.View.MeasureSpec.EXACTLY))
        v.layout(0, 0, v.measuredWidth, v.measuredHeight)
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        val dir = File("build/shots2").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun screen(content: @Composable () -> Unit) {
        rule.setContent { LiqaTheme { Surface(color = LiqaBackground, modifier = Modifier.fillMaxSize()) { content() } } }
    }

    private fun home(conn: ConnState = ConnState(), msg: String? = null, expanded: Boolean = false, onStart: () -> Unit = {}, onRetry: () -> Unit = {}) = screen {
        ShellScaffold("Sample User", null, 50, 0, if (expanded) 2 else 0, Tab.Matching, {}, {}, {}, {}, {}, {}) {
            MatchingContent(if (expanded) MatchFilters(gender = "female", localOnly = true) else MatchFilters(), conn, msg, onStart, onRetry, {})
        }
    }

    @Test fun homeDefault() {
        var started = 0
        home(onStart = { started++ })
        rule.onNodeWithText("ابدأ\nالدردشة").performClick(); assertEquals(1, started)
        rule.onNodeWithText("نمنع لقطات الشاشة داخل المكالمة، لكن هذا لا يمنع الطرف الآخر من تسجيلك بوسائل أخرى.").assertIsDisplayed()
        shot("home-default")
    }

    @Test fun homeWithFiltersShowsSummaryAndBadge() { home(expanded = true); rule.onNodeWithText("إناث · من بلدي فقط").assertIsDisplayed(); rule.onNodeWithText("فلاتر المطابقة (2)").assertIsDisplayed(); shot("home-filters") }

    @Test fun homeConnectionFailed() {
        var retried = 0
        home(ConnState(ConnPhase.Failed, 4, 4, ServerErrors.failureFor("connection_failed")), onRetry = { retried++ })
        rule.onNodeWithText("حاول مرة أخرى").performClick(); assertEquals(1, retried)
        shot("home-failed")
    }

    @Test fun homeNotAllowed() {
        home(ConnState(ConnPhase.Failed, 1, 4, ServerErrors.failureFor("not_allowed")))
        rule.onNodeWithText("حاول مرة أخرى").assertDoesNotExist()
        shot("home-not-allowed")
    }

    @Test fun searching() {
        screen { SearchingContent(ConnState(ConnPhase.Waking, 2, 4), "Ahmad", null) {} }
        shot("searching-waking")
    }

    private val sara = PeerInfo(id = "ab12ab12ab12ab12", name = "Sara", gender = "female", age = 24, country = "TR", interests = listOf("Music", "Travel"))

    private fun call(
        phase: CallPhase, peer: PeerInfo = sara, name: String = "Sara", seconds: Int = 0, slow: Boolean = false, notice: String? = null,
        micOn: Boolean = true, camOn: Boolean = true, remoteCamOn: Boolean = true, chat: List<ChatLine> = emptyList(), chatOpen: Boolean = false,
        unread: Int = 0, gift: GiftBurst? = null, hearts: List<HeartFx> = emptyList(), clicks: MutableList<String> = mutableListOf(), sent: MutableList<String> = mutableListOf(),
    ) {
        rule.setContent { LiqaTheme {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF3B3560), Color(0xFF1C1A2E))))) {
                CallChrome(
                    phase, peer, name, seconds, micOn, camOn, remoteCamOn, slow, notice, chat, emptyMap(), unread, chatOpen, gift, hearts, "Ahmad", null,
                    remote = { Box(Modifier.fillMaxSize().background(Color(0xFF6B5FA8)), contentAlignment = Alignment.Center) { androidx.compose.material3.Text("فيديو الطرف الآخر", color = Color.White) } },
                    selfView = { Box(Modifier.fillMaxSize().background(Color(0xFF334155))) },
                    onMic = { clicks += "mic" }, onCam = { clicks += "cam" }, onFlip = { clicks += "flip" }, onNext = { clicks += "next" }, onEnd = { clicks += "end" },
                    onChat = { clicks += "chat" }, onSendChat = { sent += it }, onFriend = { clicks += "friend" }, onGift = { clicks += "gift" },
                    onReport = { clicks += "report" }, onProfile = { clicks += "profile" },
                )
            }
        } }
    }

    @Test fun callConnecting() { call(CallPhase.Connecting); rule.onNodeWithText("جارِ الاتصال بـ Sara...").assertIsDisplayed(); shot("call-connecting") }
    @Test fun callSlow() { call(CallPhase.Connecting, slow = true); rule.onNodeWithText("الاتصال بطيء. انتظر قليلاً أو انتقل لشخص آخر.").assertIsDisplayed(); shot("call-slow") }
    @Test fun callConnectedShowsEveryRequestedControlAndFiresIt() {
        val clicks = mutableListOf<String>()
        call(CallPhase.Connected, seconds = 83, notice = "فشل الاتصال بالطرف الآخر", clicks = clicks)
        rule.onNodeWithText("01:23").assertIsDisplayed()
        // The identity line reads name · age · gender mark · flag, the same shape the rest of the app uses.
        rule.onNodeWithText("Sara · 24 سنة · \u2640 · \uD83C\uDDF9\uD83C\uDDF7", substring = true).assertIsDisplayed()
        rule.onNodeWithText("فيديو الطرف الآخر").assertIsDisplayed()
        rule.onNodeWithContentDescription("Sara", substring = true).performClick()
        assertEquals("profile", clicks.last())
        listOf("إضافة صديق" to "friend", "هدية" to "gift", "إبلاغ" to "report", "تبديل" to "flip",
            "التالي" to "next", "كاميرا" to "cam", "مايك" to "mic", "محادثة" to "chat", "خروج" to "end").forEach { (label, id) ->
            rule.onNodeWithText(label).performClick()
            assertEquals(id, clicks.last())
        }
        assertEquals(10, clicks.size)
        shot("call-connected")
    }
    @Test fun callMutedAndCameraOffShowTurnOnLabelsAndPlaceholders() {
        call(CallPhase.Connected, seconds = 12, micOn = false, camOn = false, remoteCamOn = false)
        // A muted control is labelled with what tapping it does, so both toggles read "stop" in this state.
        rule.onNodeWithText("إيقاف").assertIsDisplayed(); rule.onNodeWithText("كتم").assertIsDisplayed()
        rule.onNodeWithText("كاميراك مطفأة").assertIsDisplayed(); rule.onNodeWithText("الكاميرا مطفأة").assertIsDisplayed()
        shot("call-cams-off")
    }
    /** With the chat closed the messages float over the video, so they are readable without opening it. */
    @Test fun callChatBubblesShowTheMessages() {
        call(CallPhase.Connected, seconds = 5, chat = listOf(ChatLine(false, "هلا"), ChatLine(true, "أهلين")))
        rule.onNodeWithText("هلا").assertExists(); rule.onNodeWithText("أهلين").assertExists()
        shot("call-chat-bubbles")
    }
    /** Opening the chat gives one line to type in, and the send button hands the words to the call. */
    @Test fun callQuickChatSends() {
        val sent = mutableListOf<String>()
        call(CallPhase.Connected, seconds = 5, chat = listOf(ChatLine(false, "هلا"), ChatLine(true, "أهلين")), chatOpen = true, sent = sent)
        rule.onNodeWithText("اكتب رسالة...").performTextInput("مرحبا")
        rule.onNodeWithText("إرسال").performClick()
        assertEquals(listOf("مرحبا"), sent)
        shot("call-chat")
    }
    @Test fun callUnreadBadgeAndEffects() {
        rule.mainClock.autoAdvance = false
        call(CallPhase.Connected, seconds = 9, unread = 3, gift = GiftBurst("\uD83C\uDF39", false, 1), hearts = listOf(HeartFx(1, 0.3f, 0.6f, false), HeartFx(2, 0.7f, 0.4f, true)))
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithText("3").assertIsDisplayed()
        rule.onNodeWithText("وصلتك هدية").assertIsDisplayed()
        shot("call-effects")
    }
    @Test fun callWithoutSavedProfileStillShowsName() {
        call(CallPhase.Connected, peer = PeerInfo(name = "Guest"), name = "Guest", seconds = 3)
        rule.onNodeWithText("Guest").assertIsDisplayed()
    }
    @Test fun callPeerLeft() { call(CallPhase.PeerLeft); rule.onNodeWithText("غادر الطرف الآخر").assertIsDisplayed(); shot("call-peer-left") }
    @Test fun waitingScreenForNextMatch() {
        var cancelled = 0
        rule.mainClock.autoAdvance = false
        screen { WaitingScreen("ندور على شخص جديد...", "", "Ahmad", null, onCancel = { cancelled++ }) }
        rule.mainClock.advanceTimeBy(1200)
        rule.onNodeWithText("ندور على شخص جديد...").assertIsDisplayed()
        shot("waiting-next")
        rule.onNodeWithText("إلغاء البحث").performClick(); assertEquals(1, cancelled)
    }
    @Test fun giftDialogShowsPricesAndPicks() {
        val picked = mutableListOf<String>()
        rule.setContent { LiqaTheme { GiftDialog({ picked += it }, {}) } }
        rule.onNodeWithText("الهدية بتظهر على شاشة الطرف الآخر وبتنخصم من رصيدك بالعملات.").assertIsDisplayed()
        rule.onNodeWithText("\uD83C\uDF39").performClick(); assertEquals(listOf("\uD83C\uDF39"), picked)
    }
    @Test fun peerProfileDialogShowsFactsAndFriendButton() {
        var friend = 0
        rule.setContent { LiqaTheme { PeerProfileDialog(sara, "Sara", null, "none", { friend++ }, null, {}, {}) } }
        rule.onNodeWithText("أنثى").assertIsDisplayed()
        rule.onNodeWithText("24 سنة").assertIsDisplayed()
        rule.onNodeWithText("الاهتمامات: Music، Travel").assertIsDisplayed()
        rule.onNodeWithText("إضافة صديق").performClick(); assertEquals(1, friend)
        shot("peer-profile")
    }

    @Test fun moreDialogOffersReportAndBlock() {
        var report = 0; var block = 0
        rule.setContent { LiqaTheme { MoreDialog("Sara", { report++ }, { block++ }, {}) } }
        rule.onNodeWithText("إبلاغ عن مخالفة").performClick(); rule.onNodeWithText("حظر").performClick()
        assertEquals(1, report); assertEquals(1, block)
    }

    @Test fun blockNeedsConfirmationAndStatesScope() {
        var blocked = 0
        rule.setContent { LiqaTheme { BlockDialog("Sara", { blocked++ }, {}) } }
        rule.onNodeWithText("حظر Sara؟").assertIsDisplayed()
        rule.onNodeWithText("لن تتم مطابقتك معه مرة أخرى، وننتقل لشخص آخر. يُحفظ الحظر على جهازك ويُرسل للخادم عند كل اتصال.").assertIsDisplayed()
        assertEquals(0, blocked)
        rule.onNodeWithText("حظر").performClick(); assertEquals(1, blocked)
    }

    @Test fun reportDialogHasNoUnsupportedPromises() {
        var picked = ""
        rule.setContent { LiqaTheme { ReportDialog("Sara", { picked = it }, {}) } }
        rule.onNodeWithText("تحرش أو إساءة").performClick(); assertEquals("تحرش أو إساءة", picked)
        rule.onNodeWithText("يُسجَّل البلاغ على الخادم. وصول بلاغات من عدة أشخاص مختلفين يوقف الحساب مؤقتاً بشكل تلقائي. بعد الإبلاغ ننتقل لشخص آخر.").assertIsDisplayed()
    }
}
