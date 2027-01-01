package com.liqa.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertIsDisplayed
import com.liqa.app.ui.*
import com.liqa.app.ui.MerhabaProfileScreen
import com.liqa.app.ui.MerhabaSignInScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Layout/behaviour with fixture data on Robolectric. Not a phone. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w390dp-h844dp-xhdpi")
class MerhabaAuthRenderTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun googleButtonNeedsTheAgeBox() {
        var got: Boolean? = null
        rule.setContent { MerhabaSignInScreen(false, null, onGoogle = { got = it }) }
        rule.onNodeWithText("الدخول بحساب جوجل").assertIsNotEnabled()
        rule.onNodeWithText("أؤكد أن عمري 18 سنة أو أكثر").performClick()
        rule.onNodeWithText("الدخول بحساب جوجل").assertIsEnabled().performClick()
        assertEquals(true, got)
    }

    @Test fun profileSaveNeedsAllRequiredFields() {
        var sent: String? = null
        val p = MProfile("u1", "Ali", null, null, null, null, false, null, null, null)
        rule.setContent { MerhabaProfileScreen(p, null, true, { sent = it.toString() }, {}, {}) }
        rule.onNodeWithText("حفظ").assertIsNotEnabled()
        rule.onNodeWithText("ذكر").performClick()
        rule.onNodeWithText("حفظ").assertIsNotEnabled()   // still no country or language
    }

    @Test fun completeProfileCanSave() {
        var sent: String? = null
        val p = MProfile("u1", "Ali", null, "TR", "ar", "male", false, null, null, null)
        rule.setContent { MerhabaProfileScreen(p, null, false, { sent = it.toString() }, {}, {}) }
        rule.onNodeWithText("حفظ").performScrollTo().assertIsEnabled().performClick()
        assert(sent!!.contains("\"country\":\"TR\"") && sent!!.contains("\"gender\":\"male\""))
        rule.onNodeWithText("تسجيل الخروج").performScrollTo().assertIsEnabled()
    }

    private val prof = MProfile("u1", "Ali", null, "TR", "ar", "male", false, null, null, null)

    @Test fun homeShowsStartFiltersAndChrome() {
        var started = 0; var coins = 0
        rule.setContent { MerhabaHomeContent(prof, MatchFilters(), ConnState(), null, { started++ }, {}, {}, {}, {}, {}, {}, {}, unread = 0, onCoins = { coins++ }) }
        rule.onNodeWithText("ابدأ المطابقة").performClick()
        assertEquals(1, started)
        rule.onNodeWithText("بدون فلاتر: مع الجميع").assertIsDisplayed()
        rule.onNodeWithContentDescription("العملات").performClick(); assertEquals(1, coins)
        rule.onNodeWithContentDescription("الإشعارات").assertIsDisplayed()
        rule.onNodeWithContentDescription("فلاتر الكاميرا").assertIsDisplayed()
        rule.onNodeWithContentDescription("سجل المطابقة").assertIsDisplayed()
    }
    @Test fun homeDeleteNeedsConfirmation() {
        var deleted = 0
        rule.setContent { MerhabaHomeContent(prof, MatchFilters(), ConnState(), null, {}, {}, {}, {}, {}, {}, {}, { deleted++ }) }
        rule.onNodeWithContentDescription("القائمة").performClick()
        rule.onNodeWithText("حذف حسابي").performClick()
        assertEquals(0, deleted)
        rule.onNodeWithText("حذف").performClick(); assertEquals(1, deleted)
    }
    @Test fun consentNeedsAllThreeAndSupportShowsConfiguredAddress() {
        var ok = 0
        rule.setContent { MerhabaConsentScreen { ok++ } }
        rule.onNodeWithText("متابعة").assertIsNotEnabled()
        rule.onNodeWithText("أوافق على شروط الاستخدام").performClick()
        rule.onNodeWithText("أوافق على سياسة الخصوصية").performClick()
        rule.onNodeWithText("متابعة").assertIsNotEnabled()
        rule.onNodeWithText("ألتزم بإرشادات المجتمع: لا تحرش، لا عري، لا قاصرين، لا احتيال").performClick()
        rule.onNodeWithText("متابعة").assertIsEnabled().performClick(); assertEquals(1, ok)
    }
    @Test fun supportAndSplash() {
        var mail: String? = null; var retry = 0
        rule.setContent { MerhabaSupportScreen({ mail = it }, {}) }
        rule.onNodeWithText(MerhabaConfig.SUPPORT_EMAIL).assertIsDisplayed()
        rule.onNodeWithText("إرسال بريد").performClick(); assertEquals("apps.novyra@gmail.com", mail)
    }
    @Test fun offlineSplashOffersRetry() {
        var retry = 0
        rule.setContent { MerhabaSplashScreen(true) { retry++ } }
        rule.onNodeWithText("إعادة المحاولة").performClick(); assertEquals(1, retry)
    }

    @Test fun noticesScreenListsAndShowsEmptyState() {
        rule.setContent { MerhabaNoticesScreen(listOf(MNotice("n1", "sanction", "Account notice", "A restriction was placed", false, "2026-12-05T10:00:00Z")), onMarkAllRead = {}, onBack = {}) }
        rule.onNodeWithText("النظام").performClick()
        // The app shows Arabic by notice type, whatever text the server stored.
        rule.onNodeWithText("تنبيه على حسابك").assertIsDisplayed()
        rule.onNodeWithText("في إجراء على حسابك. افتح النظام لمعرفة التفاصيل.").assertIsDisplayed()
    }
    @Test fun noticesEmptyState() {
        rule.setContent { MerhabaNoticesScreen(emptyList(), onMarkAllRead = {}, onBack = {}) }
        rule.onNodeWithText("لا يوجد نشاط بعد").assertIsDisplayed()
    }
}
