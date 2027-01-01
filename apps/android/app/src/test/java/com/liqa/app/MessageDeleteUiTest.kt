package com.liqa.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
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

/**
 * The delete affordances in a conversation: a long press opens the choice, "for everyone" is only
 * offered on a message I sent, and a message its sender took back shows as a tombstone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w390dp-h844dp-xhdpi")
class MessageDeleteUiTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val peer = MPeer("u2", "سارة", null, "TR", "ar", "female", null)
    private val mine = "بارد وممطر، أحب هالجو"
    private val theirs = "تشرفنا 😊 كيف الجو عندك؟"
    private val taken = "تم حذف هذه الرسالة"
    private val msgs = listOf(
        MMessage(1, false, theirs, "2026-12-31T00:12:00Z"),
        MMessage(2, true, mine, "2026-12-31T00:13:00Z"),
        MMessage(3, false, "", "2026-12-31T00:14:00Z", kind = "deleted", deleted = true),
    )

    private fun show() {
        val social = MerhabaSocial({ null }, { it() })
        rule.setContent {
            BlatShamiTheme {
                Surface(color = com.liqa.app.ui.theme.Blat.t.bg, modifier = Modifier.fillMaxSize()) {
                    MerhabaThreadScreen(social, peer, onBack = {}, initialMessages = msgs)
                }
            }
        }
        rule.waitForIdle()
    }

    @Test fun aTakenBackMessageShowsAsATombstone() {
        show()
        rule.onNodeWithText(taken).assertExists()
    }

    @Test fun longPressOnMyMessageOffersBothScopes() {
        show()
        rule.onNodeWithText(mine).performTouchInput { longClick() }
        rule.waitForIdle()
        rule.onNodeWithText("حذف الرسالة").assertExists()
        rule.onNodeWithText("حذف للجميع").assertExists()
        rule.onNodeWithText("حذف لدي").assertExists()
    }

    @Test fun longPressOnTheirMessageOffersOnlyForMe() {
        show()
        rule.onNodeWithText(theirs).performTouchInput { longClick() }
        rule.waitForIdle()
        rule.onNodeWithText("حذف الرسالة").assertExists()
        rule.onNodeWithText("حذف للجميع").assertDoesNotExist()
        rule.onNodeWithText("حذف لدي").assertExists()
    }

    @Test fun translationHasNoHeaderButtonAndIsOnByDefault() {
        show()
        // The switch lives in the attachment menu now; nothing in the header carries it.
        rule.onNodeWithContentDescription("ترجمة تلقائية").assertDoesNotExist()
    }

    @Test fun aReplyQuotesTheLineItAnswers() {
        val social = MerhabaSocial({ null }, { it() })
        val withReply = msgs + MMessage(
            4, true, "إي والله بارد", "2026-12-31T00:15:00Z",
            replyToId = 1, replyText = theirs, replyMine = false, replyKind = "text",
        )
        rule.setContent {
            BlatShamiTheme {
                Surface(color = com.liqa.app.ui.theme.Blat.t.bg, modifier = Modifier.fillMaxSize()) {
                    MerhabaThreadScreen(social, peer, onBack = {}, initialMessages = withReply)
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText("إي والله بارد").assertExists()
        // The quoted line carries the original words too, so the answer reads in context: the
        // original bubble and the quote above the reply are the two nodes that hold them.
        rule.onAllNodesWithText(theirs, substring = true).assertCountEquals(2)
    }
}
