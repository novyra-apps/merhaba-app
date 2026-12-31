package com.liqa.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.liqa.app.ui.MerhabaBg
import com.liqa.app.ui.MerhabaTheme
import com.liqa.app.ui.MerhabaUserProfileScreen
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/**
 * The other person's page: the API calls it makes, and what it shows.
 *
 * The server here is a scripted local HTTP server, not the real backend and not a phone: it proves
 * the client sends what the route expects and reads what the route returns.
 */
class UserProfileApiTest {
    private val log = java.util.Collections.synchronizedList(mutableListOf<String>())
    private val ss = ServerSocket(0, 50, java.net.InetAddress.getByName("127.0.0.1"))

    private val view = """{"ok":true,"data":{"user":{"id":"u2","displayName":"ليلى","bio":"مرحبا","country":"DE","language":"de","gender":"female","profileImage":null,"age":27},"interests":["موسيقى","سفر"],"joinedAt":"2026-12-01T10:00:00Z","postsCount":3,"friendStatus":"none","blockedByMe":false}}"""

    private fun handle(sock: Socket) = sock.use {
        val inp = it.getInputStream().buffered()
        fun line(): String { val sb = StringBuilder(); while (true) { val c = inp.read(); if (c < 0 || c == '\n'.code) break; if (c != '\r'.code) sb.append(c.toChar()) }; return sb.toString() }
        val first = line().split(" "); val method = first[0]; val path = first[1]
        var len = 0
        while (true) { val h = line(); if (h.isEmpty()) break
            if (h.lowercase().startsWith("content-length:")) len = h.substringAfter(":").trim().toInt() }
        val body = String(ByteArray(len).also { b -> var n = 0; while (n < len) n += inp.read(b, n, len - n) })
        log += "$method $path $body"
        fun send(code: Int, s: String) { val b = s.toByteArray(); it.getOutputStream().apply { write("HTTP/1.1 $code X\r\nContent-Type: application/json\r\nContent-Length: ${b.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(b); flush() } }
        when {
            path.startsWith("/v1/users/") && method == "GET" -> send(200, view)
            path == "/v1/users/u2/posts" -> send(200, """{"ok":true,"data":{"posts":[]}}""")
            path == "/v1/reports" && method == "POST" -> send(200, """{"ok":true,"data":{"reference":"R-2"}}""")
            path == "/v1/blocks" && method == "GET" -> send(200, """{"ok":true,"data":[{"id":"u9","displayName":"سامر","profileImage":null}]}""")
            else -> send(404, """{"ok":false,"error":{"code":"not_found","message":"x"}}""")
        }
    }
    init { thread(isDaemon = true) { while (true) { val c = try { ss.accept() } catch (e: Exception) { break }; try { handle(c) } catch (e: Exception) {} } } }
    private val base get() = "http://127.0.0.1:${ss.localPort}"

    private fun api(): MerhabaApi {
        val store = MemoryTokenStore(MTokens("A1", "R1"))
        return MerhabaApi(base, store)
    }

    @Test fun readsTheOtherPersonsPage() {
        val r = api().userView("u2")
        assertTrue(r is Api.Ok)
        val v = (r as Api.Ok).value
        assertEquals("ليلى", v.displayName)
        assertEquals(27, v.age)
        assertEquals("female", v.gender)
        assertEquals(listOf("موسيقى", "سفر"), v.interests)
        assertEquals(3, v.postsCount)
        assertEquals("none", v.friendStatus)
        assertEquals(false, v.blockedByMe)
    }

    @Test fun reportsAPersonWithNoSession() {
        val r = api().reportUser("u2", "harassment")
        assertTrue(r is Api.Ok)
        val sent = log.last { it.startsWith("POST /v1/reports") }
        val o = JSONObject(sent.substringAfter("POST /v1/reports").trim())
        assertEquals("u2", o.getString("targetUserId"))
        assertEquals("harassment", o.getString("category"))
        assertTrue(!o.has("sessionId"))
    }

    @Test fun readsTheBlockedListWithNames() {
        val r = api().blocked()
        assertTrue(r is Api.Ok)
        val list = (r as Api.Ok).value
        assertEquals(1, list.size)
        assertEquals("سامر", list[0].displayName)
    }
}

/** The page itself, rendered under the real theme: the safety actions must be on it, not hidden behind a menu. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w390dp-h844dp-xhdpi")
class UserProfileScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val v = MUserView(
        id = "u2", displayName = "ليلى", bio = "مرحبا، أنا ليلى", country = "DE", language = "de",
        gender = "female", profileImage = null, age = 27, interests = listOf("موسيقى", "سفر"),
        joinedAt = "2026-12-01T10:00:00Z", postsCount = 3, friendStatus = "none", blockedByMe = false,
    )

    @Test fun showsThePersonAndTheSafetyActions() {
        val social = MerhabaSocial({ null }, { it() })
        rule.setContent {
            MerhabaTheme {
                Surface(color = MerhabaBg, modifier = Modifier.fillMaxSize()) {
                    MerhabaUserProfileScreen(
                        social, "u2", onBack = {}, onMessage = {}, initialView = v,
                        initialPosts = List(3) { i -> MPost("p$i", null, "", "2026-12-30T10:0$i:00Z", 0, false, 0, false) },
                    )
                }
            }
        }
        rule.waitForIdle()
        rule.onAllNodesWithText("ليلى")[0].assertExists()
        rule.onNodeWithText("إضافة صديق").assertExists()
        rule.onNodeWithText("إبلاغ").assertExists()
        rule.onNodeWithText("حظر").assertExists()
        rule.onNodeWithText("الأمان").assertExists()

        val view = rule.activity.window.decorView
        view.measure(android.view.View.MeasureSpec.makeMeasureSpec(1170, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(2532, android.view.View.MeasureSpec.EXACTLY))
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        val dir = File("build/shots2").apply { mkdirs() }
        File(dir, "user-profile.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
