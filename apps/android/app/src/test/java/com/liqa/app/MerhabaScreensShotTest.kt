package com.liqa.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.liqa.app.ui.CallChrome
import com.liqa.app.ui.MerhabaBg
import com.liqa.app.ui.MerhabaConsentScreen
import com.liqa.app.ui.MerhabaFriendsScreen
import com.liqa.app.ui.MerhabaHomeContent
import com.liqa.app.ui.MerhabaNoticesScreen
import com.liqa.app.ui.MerhabaMyProfileScreen
import com.liqa.app.ui.PeerProfileDialog
import com.liqa.app.ui.MerhabaProfileScreen
import com.liqa.app.ui.MerhabaSignInScreen
import com.liqa.app.ui.MerhabaSupportScreen
import com.liqa.app.ui.MerhabaTheme
import com.liqa.app.ui.SearchingContent
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Renders the Merhaba screens under MerhabaTheme and saves a PNG per screen to build/shots2. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w390dp-h844dp-xhdpi")
class MerhabaScreensShotTest {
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
        rule.setContent { MerhabaTheme { Surface(color = MerhabaBg, modifier = Modifier.fillMaxSize()) { content() } } }
    }

    private val profile = MProfile("u1", "أحمد", "أحب القهوة والسفر", "TR", "ar", "male", true, 1996, null,
        MPrefs(null, null, "any", listOf("سفر", "موسيقى")))

    @Test fun signIn() { screen { MerhabaSignInScreen(false, null, onGoogle = {}) }; shot("m-signin") }

    @Test fun myProfile() {
        val posts = (1..6).map { i -> MPost("p$i", null, "صورة $i", "2026-12-2${i}T10:00:00Z", i, false, 0, true, null) }
        screen {
            MerhabaMyProfileScreen(
                profile = profile, posts = posts, photos = emptyMap(), avatar = null, friendsCount = 12,
                onEdit = {}, onSettings = {}, onPost = {}, onRefresh = {},
            )
        }
        shot("m-myprofile")
    }

    @Test fun peerProfile() {
        val peer = PeerInfo("u9", "سارة", "female", 27, "TR", listOf("سفر", "موسيقى", "قهوة"))
        screen {
            Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                com.liqa.app.ui.MerhabaCard {
                    com.liqa.app.ui.PeerProfileCard(peer = peer, fallbackName = "", avatar = null, friendStatus = "none",
                        onFriend = {}, onMessage = {}, onBlock = {})
                }
            }
        }
        shot("m-peerprofile")
    }

    @Test fun myProfileEmpty() {
        screen {
            MerhabaMyProfileScreen(
                profile = profile, posts = emptyList(), photos = emptyMap(), avatar = null, friendsCount = 12,
                onEdit = {}, onSettings = {}, onPost = {}, onRefresh = {},
            )
        }
        shot("m-myprofile-empty")
    }

    @Test fun consent() { screen { MerhabaConsentScreen {} }; shot("m-consent") }

    @Test fun home() {
        screen {
            androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
                androidx.compose.foundation.layout.Box(Modifier.weight(1f)) {
                    MerhabaHomeContent(profile, MatchFilters(), ConnState(), null, {}, {}, {}, {}, {}, {}, {}, {}, avatar = null, unread = 2)
                }
                com.liqa.app.ui.theme.BlatShamiTheme {
                    androidx.compose.foundation.layout.Box(Modifier.background(com.liqa.app.ui.theme.Blat.t.video)) {
                        com.liqa.app.ui.theme.BlatNavBar("home", 0) {}
                    }
                }
            }
        }
        shot("m-home")
    }

    @Test fun searching() { screen { SearchingContent(ConnState(ConnPhase.Queued, 1, 4), "أحمد", null, filtersLine = "بحث عالمي: مع الجميع") {} }; shot("m-searching") }

    private val sara = PeerInfo(id = "ab12ab12ab12ab12", name = "Sara", gender = "female", age = 24, country = "TR", interests = listOf("Music"))

    @Test fun signInAfterDeletion() {
        screen { MerhabaSignInScreen(false, null, onGoogle = {}, notice = "حُذف حسابك. عندك 14 يوماً ترجع إذا سجّلت الدخول بجوجل بنفس الحساب، وبعدها تُمسح بياناتك نهائياً.") }
        shot("m-signin-deleted")
    }

    @Test fun callFriendBadge() {
        screen {
            Box(Modifier.fillMaxSize()) {
                CallChrome(
                    CallPhase.Connected, sara, "Sara", 83, true, true, true, false, "أصبحتما صديقين.", emptyList(), emptyMap(), 0, false, null, emptyList(), "أحمد", null,
                    remote = { Box(Modifier.fillMaxSize().background(Color(0xFF1E3A30)), contentAlignment = Alignment.Center) { androidx.compose.material3.Text("فيديو الطرف الآخر", color = Color.White) } },
                    onMic = {}, onCam = {}, onFlip = {}, onNext = {}, onEnd = {}, onChat = {}, onSendChat = {},
                    onFriend = {}, friendStatus = "friends", onGift = {}, onReport = {}, onProfile = {}, onToggleFilters = {},
                )
            }
        }
        shot("m-call-friend")
    }

    @Test fun friends() {
        val data = MFriends(
            friends = listOf(MPeer("f1", "Sara", "بحب الموسيقى", "TR", "ar", "female", null), MPeer("f2", "Omar", null, "SY", "ar", null, null)),
            incoming = listOf(MPeer("i1", "Lina", "أهلاً", "LB", "ar", "female", null)),
            outgoing = listOf(MPeer("o1", "Kareem", null, "EG", "ar", null, null)),
        )
        screen { MerhabaFriendsScreen(data, {}, {}, {}) }
        shot("m-friends")
    }

    @Test fun notices() {
        val items = listOf(
            MNotice("n1", "friend_accepted", "Friend request accepted", "Sara accepted your friend request.", false, "2026-12-06T04:30:00"),
            MNotice("n2", "friend_request", "Friend request", "Lina sent you a friend request.", true, "2026-12-05T22:10:00"),
        )
        screen { MerhabaNoticesScreen(items, onBack = {}) }
        shot("m-notices")
    }

    @Test fun profileEdit() { screen { MerhabaProfileScreen(profile, null, false, {}, {}, {}, {}) }; shot("m-profile") }

    @Test fun support() { screen { MerhabaSupportScreen({}, {}) }; shot("m-support") }

    @Test fun onboarding() { screen { com.liqa.app.ui.MerhabaOnboardingFlow(profile.copy(birthYear = null), null, { _, _ -> }, {}) }; shot("m-onboarding") }

    @Test fun messages() {
        val data = MFriends(
            friends = listOf(MPeer("f1", "Sara", null, "TR", "ar", "female", null)),
            incoming = listOf(MPeer("i1", "Lina", null, "LB", "ar", "female", null)),
            outgoing = emptyList(),
        )
        screen { com.liqa.app.ui.MerhabaMessagesScreen(MerhabaSocial({ null }, { it() }), data, {}, {}, {}, {}) }
        shot("m-messages")
    }

    @Test fun posts() { screen { com.liqa.app.ui.MerhabaPostsScreen(MerhabaSocial({ null }, { it() }), emptySet(), {}, {}) }; shot("m-posts") }

    @Test fun thread() {
        val peer = MPeer("f1", "سارة", null, "TR", "ar", "female", null)
        val social = MerhabaSocial({ null }, { it() })
        social.seedThreadForPreview(peer, listOf(
            MMessage(1, false, "أهلاً! شو أخبارك؟", "2026-12-06T12:00:00Z"),
            MMessage(2, true, "الحمدلله تمام، جرّبت النسخة الجديدة؟", "2026-12-06T12:01:00Z"),
            MMessage(3, false, "إي والله، المنشورات حلوة كتير", "2026-12-06T12:02:00Z"),
        ))
        screen { com.liqa.app.ui.MerhabaThreadScreen(social, peer, {}) }
        shot("m-thread")
    }

    @Test fun coins() { screen { com.liqa.app.ui.MerhabaCoinsScreen(123, false, {}, {}) }; shot("m-coins") }

    @Test fun history() {
        val items = listOf(
            MHistory("h1", "u2", "Sara", "TR", "female", 2002, "2026-12-06T04:30:00", 183),
            MHistory("h2", "u3", "Omar", "SY", "male", 1999, "2026-12-05T22:10:00", 47),
        )
        screen { com.liqa.app.ui.MerhabaHistoryScreen(items, {}) }
        shot("m-history")
    }

    @Test fun settings() {
        val social = MerhabaSocial({ null }, { it() })
        screen { com.liqa.app.ui.MerhabaSettingsScreen(social, {}, {}) }
        shot("m-settings")
    }
}
