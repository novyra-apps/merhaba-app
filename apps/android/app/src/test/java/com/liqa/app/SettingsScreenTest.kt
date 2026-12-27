package com.liqa.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.liqa.app.ui.MerhabaSettingsScreen
import com.liqa.app.ui.MerhabaTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w390dp-h844dp-xhdpi")
class SettingsScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun settingsShowTheSwitchAndTheEmptyBlockList() {
        val social = MerhabaSocial({ null }, { it() })
        rule.setContent { MerhabaTheme { MerhabaSettingsScreen(social, {}, {}) } }
        rule.waitForIdle()
        rule.onNodeWithText("الإعدادات").assertExists()
        rule.onNodeWithText("الإشعارات").assertExists()
        rule.onNodeWithText("قائمة الحظر").assertExists()
        rule.onNodeWithText("ما حظرت حدا.").assertExists()
        rule.onNodeWithText("حسابك").assertExists()
    }
}
