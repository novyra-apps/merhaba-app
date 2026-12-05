package com.liqa.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class MerhabaAuthRenderTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun googleButtonNeedsTheAgeBox() {
        var got: Boolean? = null
        rule.setContent { MerhabaSignInScreen(false, null) { got = it } }
        rule.onNodeWithText("المتابعة بحساب Google").assertIsNotEnabled()
        rule.onNodeWithText("أؤكد أن عمري 18 سنة أو أكثر").performClick()
        rule.onNodeWithText("المتابعة بحساب Google").assertIsEnabled().performClick()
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
        rule.onNodeWithText("حفظ").assertIsEnabled().performClick()
        assert(sent!!.contains("\"country\":\"TR\"") && sent!!.contains("\"gender\":\"male\""))
        rule.onNodeWithText("تسجيل الخروج").assertIsEnabled()
    }
}
