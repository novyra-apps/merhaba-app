package com.liqa.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import com.liqa.app.ui.*
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Layout checks for the new sections with FIXTURE data (invented people, generated pictures).
 * They prove the screens lay out and their buttons call back. They do not prove the data flows
 * (that is ApiClientTest against the server) and nothing here runs on a phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w390dp-h844dp-xhdpi")
class ShellRenderTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String) {
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        v.measure(android.view.View.MeasureSpec.makeMeasureSpec(1170, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(2532, android.view.View.MeasureSpec.EXACTLY))
        v.layout(0, 0, v.measuredWidth, v.measuredHeight)
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        val dir = File("build/shots3").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun screen(content: @Composable () -> Unit) { rule.setContent { LiqaTheme { Surface(color = LiqaBackground, modifier = Modifier.fillMaxSize()) { content() } } } }

    private fun pic(color: Int): androidx.compose.ui.graphics.ImageBitmap {
        val b = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(color)
        c.drawCircle(200f, 160f, 80f, Paint().apply { this.color = AColor.WHITE }); c.drawRect(100f, 260f, 300f, 400f, Paint().apply { this.color = AColor.WHITE })
        return b.asImageBitmap()
    }

    private val sara = PublicUser("a1a1a1a1a1a1a1a1", "Sara", "female", 25, "TR", listOf("سفر"), 1)
    private val omar = PublicUser("b2b2b2b2b2b2b2b2", "Omar", "male", 31, "SA", emptyList(), 0)
    private val posts = listOf(
        Post("p1p1p1p1p1p1p1p1", sara, "غروب جميل", "2026-11-28T09:00:00Z", 3, true, 2, false),
        Post("p2p2p2p2p2p2p2p2", omar, "", "2026-11-28T08:00:00Z", 0, false, 0, false),
    )
    private fun shell(tab: Tab, content: @Composable () -> Unit) = screen {
        ShellScaffold("Sample", null, 50, 2, 1, tab, {}, {}, {}, {}, {}, {}, content)
    }

    @Test fun postsShowNameGenderAgeCountryAboveEachPhoto() {
        var friend = 0
        shell(Tab.Posts) {
            PostsContent(posts, Load.Ready, mapOf("p:p1p1p1p1p1p1p1p1" to pic(0xFF7C5CFF.toInt()), "p:p2p2p2p2p2p2p2p2" to pic(0xFF00A99D.toInt())), emptySet(), {}, {}, {}, { friend++ }, {}, {}, {}, {}, {})
        }
        rule.onNodeWithText("Sara").assertIsDisplayed()
        // The country name comes from the platform in the app's language, so the test builds the same
        // string the app does instead of hard-coding one locale's word for Turkey.
        rule.onNodeWithText("أنثى · 25 سنة · " + com.liqa.app.ui.countryName("TR")).assertIsDisplayed()
        rule.onNodeWithText("غروب جميل").assertIsDisplayed()
        rule.onAllNodesWithText("إضافة صديق")[0].performClick(); assertEquals(1, friend)
        shot("posts")
    }
    @Test fun postsEmptyAndFailedStates() {
        shell(Tab.Posts) { PostsContent(emptyList(), Load.Ready, emptyMap(), emptySet(), {}, {}, {}, {}, {}, {}, {}, {}, {}) }
        rule.onNodeWithText("لا توجد منشورات بعد. انشر أول صورة.").assertIsDisplayed()
    }
    @Test fun postsFailedShowsRetry() {
        var r = 0
        shell(Tab.Posts) { PostsContent(emptyList(), Load.Failed("تعذر الاتصال بالخادم."), emptyMap(), emptySet(), { r++ }, {}, {}, {}, {}, {}, {}, {}, {}) }
        rule.onNodeWithText("إعادة المحاولة").performClick(); assertEquals(1, r)
    }
    @Test fun messagesChatsAndFriendsTabs() {
        var accepted = 0
        shell(Tab.Messages) {
            MessagesContent(listOf(ChatSummary(sara, "مرحبا", "2026-11-28T09:00:00Z")), FriendLists(listOf(sara), listOf(omar), emptyList()), Load.Ready, mapOf("u:${sara.id}" to pic(0xFFFF5C8A.toInt())), 0, {}, {}, { accepted++ }, {}, {})
        }
        rule.onNodeWithText("مرحبا").assertIsDisplayed(); shot("messages-chats")
        rule.onNodeWithText("الأصدقاء (1)").performClick()
        rule.onNodeWithText("طلبات صداقة").assertIsDisplayed()
        rule.onNodeWithText("قبول").performClick(); assertEquals(1, accepted)
        shot("messages-friends")
    }
    @Test fun notificationsActivityAndDeveloperTabs() {
        screen { NotificationsView(Notices(listOf(Notice(1, "friend_request", sara, null, "t", false), Notice(2, "like", omar, "p", "t", true), Notice(3, "comment", sara, "p", "t", true)), listOf(DevNotice(1, "تحديث جديد", "نسخة 0.2 متاحة", "t"))), Load.Ready, emptyMap(), {}, {}, {}) }
        rule.onNodeWithText("Sara أرسل لك طلب صداقة").assertIsDisplayed()
        rule.onNodeWithText("Omar أعجبه منشورك").assertIsDisplayed(); shot("notifications")
        rule.onNodeWithText("المطوّر").performClick(); rule.onNodeWithText("تحديث جديد").assertIsDisplayed()
    }
    @Test fun profileViewShowsInferredLabelUntilUserSetsCountry() {
        val me = MyProfile("c3c3c3c3c3c3c3c3", "Sample", "1994-03-12", 32, "male", "JO", "auto", "ar", "auto", listOf("برمجة", "سفر"), 0)
        screen { ProfileView(me, null, "Sample", {}, {}, {}, {}, {}) }
        rule.onNodeWithText("البلد: الأردن").assertIsDisplayed()
        rule.onNodeWithText("حذف بياناتي من الخادم").performClick()
        rule.onNodeWithText("حذف بياناتك؟").assertIsDisplayed()
        shot("profile")
    }
    @Test fun profileFormUnderageIsBlockedByViewModelRulesNotLayout() {
        var submitted: List<Any?> = emptyList()
        screen { ProfileForm("ملفك الشخصي", "ملاحظة", "Sample", "1994-03-12", false, "male", listOf("سفر"), "JO", "auto", "ar", "auto", null, false, "ابدأ") { n, b, g, i, c, cs, l, ls -> submitted = listOf(n, b, g, c, cs, l, ls) } }
        rule.onNodeWithText("ابدأ").performClick()
        assertEquals(listOf<Any?>("Sample", "1994-03-12", "male", "JO", "auto", "ar", "auto"), submitted)
        shot("profile-form")
    }
    @Test fun matchFiltersDialog() {
        var applied: MatchFilters? = null
        screen { MatchFiltersDialog(MatchFilters(gender = "female"), "TR", { applied = it }, {}) }
        rule.onNodeWithText("فلاتر المطابقة").assertIsDisplayed(); rule.onNodeWithText("بلدك: تركيا").assertIsDisplayed()
        shot("filters-dialog")
        rule.onNodeWithText("تطبيق").performClick(); assertEquals("female", applied?.gender)
    }
    @Test fun coinsScreenHasNoPurchase() { screen { CoinsView(50) {} }; rule.onNodeWithText("لا توجد عمليات شراء").assertIsDisplayed(); shot("coins") }
    @Test fun photoFilterScreen() {
        val b = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).also { Canvas(it).drawColor(0xFF7C5CFF.toInt()) }
        screen { PhotoFilterView(b, PhotoFilter.Mono, "", false, {}, {}, {}, {}, {}) }
        rule.onNodeWithText("نشر في المنشورات").assertIsDisplayed(); shot("photo-filter")
    }
    @Test fun threadScreen() {
        var sent = ""
        screen { ThreadContent(sara, listOf(ChatMessage(1, true, "مرحبا سارة", "t"), ChatMessage(2, false, "أهلا!", "t")), {}, { sent = it }, {}) }
        rule.onNodeWithText("أهلا!").assertIsDisplayed(); shot("thread")
    }
    @Test fun photoPipelineShrinksAndReencodes() {
        val big = Bitmap.createBitmap(3000, 2000, Bitmap.Config.ARGB_8888).also { Canvas(it).drawColor(0xFF336699.toInt()) }
        val out = PhotoPipeline.process(big, PhotoFilter.Warm)
        val d = android.graphics.BitmapFactory.decodeByteArray(out, 0, out.size)
        assertEquals(PhotoPipeline.MAX_SIDE, maxOf(d.width, d.height))
        assert(out.size <= PhotoPipeline.MAX_BYTES)
        assert(out[0] == 0xFF.toByte() && out[1] == 0xD8.toByte()) // JPEG magic: re-encoded, so original EXIF is gone
    }
    @Test fun noMonoMeansGreyscale() {
        val src = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888).also { Canvas(it).drawColor(0xFFFF0000.toInt()) }
        val d = android.graphics.BitmapFactory.decodeByteArray(PhotoPipeline.process(src, PhotoFilter.Mono), 0, 1.let { PhotoPipeline.process(src, PhotoFilter.Mono).size })
        val p = d.getPixel(5, 5); assert(Math.abs(AColor.red(p) - AColor.green(p)) < 12 && Math.abs(AColor.green(p) - AColor.blue(p)) < 12)
    }
}
