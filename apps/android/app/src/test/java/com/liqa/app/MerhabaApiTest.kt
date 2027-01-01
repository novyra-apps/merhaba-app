package com.liqa.app

import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.Executor

/** MerhabaApi and MerhabaAuthModel against a scripted local HTTP server that follows docs/API-phase03.md. Not the real server, not a phone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w390dp-h844dp-xhdpi")
class MerhabaApiTest {
    private val log = java.util.Collections.synchronizedList(mutableListOf<String>())
    private var accessOk = "A1"            // the only access token the fake accepts
    private var refreshCalls = 0
    private var refreshAnswer = 200
    private val ss = ServerSocket(0, 50, java.net.InetAddress.getByName("127.0.0.1"))
    private val server = ss
    private fun handle(sock: Socket) = sock.use {
        val inp = it.getInputStream().buffered()
        fun line(): String { val sb = StringBuilder(); while (true) { val c = inp.read(); if (c < 0 || c == '\n'.code) break; if (c != '\r'.code) sb.append(c.toChar()) }; return sb.toString() }
        val first = line().split(" "); val method = first[0]; val path = first[1]
        var len = 0; var auth: String? = null
        while (true) { val h = line(); if (h.isEmpty()) break
            val (k, v) = h.split(":", limit = 2).let { p -> p[0].lowercase() to p[1].trim() }
            if (k == "content-length") len = v.toInt(); if (k == "authorization") auth = v }
        val body = String(ByteArray(len).also { b -> var n = 0; while (n < len) n += inp.read(b, n, len - n) })
        log += "$method $path auth=$auth"
        fun send(code: Int, s: String) { val b = s.toByteArray(); it.getOutputStream().apply { write("HTTP/1.1 $code X\r\nContent-Type: application/json\r\nContent-Length: ${b.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(b); flush() } }
        fun err(code: Int, c: String) = send(code, """{"ok":false,"error":{"code":"$c","message":"x"}}""")
        val me = """{"ok":true,"data":{"id":"u1","displayName":"Ali","bio":null,"country":null,"language":null,"gender":null,"genderVisible":false,"birthYear":null,"profileImage":null,"preferences":{"preferredCountry":null,"preferredLanguage":null,"preferredGender":"any","interests":[]}}}"""
        when {
            path == "/v1/auth/google" -> { val o = JSONObject(body)
                if (o.getString("idToken") == "bad") err(401, "invalid_token")
                else if (o.getString("idToken") == "sus") send(403, """{"ok":false,"error":{"code":"account_suspended","message":"x"},"appealToken":"AP"}""")
                else if (!o.optBoolean("age18")) err(403, "age_declaration_required")
                else send(200, """{"ok":true,"data":{"accessToken":"A1","refreshToken":"R1","expiresIn":900,"isNewUser":true}}""") }
            path == "/v1/auth/refresh" -> { refreshCalls++
                if (refreshAnswer != 200) err(refreshAnswer, "token_reused") else { accessOk = "A2"; send(200, """{"ok":true,"data":{"accessToken":"A2","refreshToken":"R2","expiresIn":900}}""") } }
            path == "/v1/auth/logout" -> send(200, """{"ok":true,"data":{}}""")
            auth != "Bearer $accessOk" -> err(401, "unauthorized")
            path == "/v1/me" && method == "GET" -> send(200, me)
            path == "/v1/me" && method == "PATCH" -> send(200, me.replace("\"country\":null", "\"country\":\"TR\"").replace("\"language\":null", "\"language\":\"ar\"").replace("\"gender\":null", "\"gender\":\"male\"").replace("\"birthYear\":null", "\"birthYear\":1996"))
            path == "/v1/reports" -> { val o = JSONObject(body); if (o.getString("category") == "dup") err(409, "duplicate_report") else send(200, """{"ok":true,"data":{"reference":"R-1"}}""") }
            path == "/v1/me/sanctions" -> send(200, """{"ok":true,"data":[{"id":"s1","type":"suspension","reason":"r","issuedAt":"x","expiresAt":null,"status":"active"}]}""")
            path == "/v1/me/notifications" && method == "GET" -> send(200, """{"ok":true,"data":{"unread":1,"items":[{"id":"n1","type":"sanction","title":"T","message":"M","read":false,"createdAt":"2026-12-05T10:00:00Z"}]}}""")
            path == "/v1/me/notifications/read" || path == "/v1/me/device" -> send(200, """{"ok":true,"data":{}}""")
            path == "/v1/appeals" -> send(200, """{"ok":true,"data":{}}""")
            path == "/v1/sessions/current" -> send(200, """{"ok":true,"data":null}""")
            else -> err(404, "not_found")
        }
    }
    init { thread(isDaemon = true) { while (true) { val c = try { ss.accept() } catch (e: Exception) { break }; try { handle(c) } catch (e: Exception) {} } } }
    private val base get() = "http://127.0.0.1:${ss.localPort}"
    @After fun stop() { ss.close() }

    @Test fun googleSignInStoresTokensAndNeedsAge() {
        val store = MemoryTokenStore(); val api = MerhabaApi(base, store)
        assertEquals("invalid_token", (api.signInWithGoogle("bad", true) as Api.Err).error)
        assertNull(store.tokens)
        assertEquals("age_declaration_required", (api.signInWithGoogle("good", false) as Api.Err).error)
        assertNull(store.tokens)
        assertTrue((api.signInWithGoogle("good", true) as Api.Ok).value.isNewUser)
        assertEquals(MTokens("A1", "R1"), store.tokens)
    }

    @Test fun expiredAccessTokenIsRefreshedOnceAndRetried() {
        val store = MemoryTokenStore(MTokens("OLD", "R1")); val api = MerhabaApi(base, store)
        val me = api.me() as Api.Ok
        assertEquals("Ali", me.value.displayName); assertFalse(me.value.complete)
        assertEquals(1, refreshCalls)
        assertEquals(MTokens("A2", "R2"), store.tokens)
        api.me(); assertEquals(1, refreshCalls)   // new token works, no second refresh
    }

    @Test fun refusedRefreshWipesTokens() {
        refreshAnswer = 401
        val store = MemoryTokenStore(MTokens("OLD", "R1")); val api = MerhabaApi(base, store)
        assertEquals("signed_out", (api.me() as Api.Err).error)
        assertNull(store.tokens); assertFalse(api.signedIn)
    }

    @Test fun networkFailureKeepsTokens() {
        val store = MemoryTokenStore(MTokens("A1", "R1")); val api = MerhabaApi("http://127.0.0.1:1", store)
        assertEquals("network", (api.me() as Api.Err).error)
        assertNotNull(store.tokens)
    }

    @Test fun signOutClearsLocallyAndTellsServer() {
        val store = MemoryTokenStore(MTokens("A1", "R1")); val api = MerhabaApi(base, store)
        api.signOut(); assertNull(store.tokens); assertTrue(log.any { it.startsWith("POST /v1/auth/logout") })
        assertEquals("signed_out", (api.me() as Api.Err).error)
    }

    private val direct = Executor { it.run() }
    @Test fun modelNeverCallsServerWithoutAgeAndLandsOnProfileSetup() {
        val m = MerhabaAuthModel(MerhabaApi(base, MemoryTokenStore()), direct)
        assertTrue(m.state is MState.SignedOut)
        m.googleSignIn("good", false)
        assertTrue(log.none { it.contains("/v1/auth/google") }); assertNotNull(m.error)
        m.googleSignIn("good", true)
        assertTrue(m.state is MState.NeedsProfile)            // server profile has no country/language/gender yet
        m.saveProfile(JSONObject().put("country", "TR"))
        assertTrue(m.state is MState.Ready)
        m.signOut(); assertTrue(m.state is MState.SignedOut)
    }

    @Test fun modelShowsArabicErrorOnRejectedGoogleToken() {
        val m = MerhabaAuthModel(MerhabaApi(base, MemoryTokenStore()), direct)
        m.googleSignIn("bad", true)
        assertTrue(m.state is MState.SignedOut); assertEquals(mMessage("invalid_token"), m.error)
    }

    @Test fun restoreWithSavedTokensGoesToServer() {
        val m = MerhabaAuthModel(MerhabaApi(base, MemoryTokenStore(MTokens("A1", "R1"))), direct)
        m.restore(); assertTrue(m.state is MState.NeedsProfile)
    }

    @Test fun reportMapsLabelsAndTreatsDuplicateAsDone() {
        val api = MerhabaApi(base, MemoryTokenStore(MTokens("A1", "R1")))
        assertEquals("harassment", reportCategory("تحرش أو إساءة")); assertEquals("other", reportCategory("???"))
        assertTrue(api.report("5b0f0c1e-0000-4000-8000-000000000000", "scam") is Api.Ok)
        assertEquals(409, (api.report("5b0f0c1e-0000-4000-8000-000000000000", "dup") as Api.Err).status)
        assertTrue(log.any { it.startsWith("POST /v1/reports auth=Bearer A1") })
    }
    @Test fun suspendedSignInLandsOnAppealAndSendsIt() {
        accessOk = "AP"
        val m = MerhabaAuthModel(MerhabaApi(base, MemoryTokenStore()), direct)
        m.googleSignIn("sus", true)
        val st = m.state as MState.Restricted
        assertEquals("s1", st.sanctions[0].id)
        m.appeal("s1", "  "); assertFalse((m.state as MState.Restricted).sent)
        m.appeal("s1", "mistake"); assertTrue((m.state as MState.Restricted).sent)
        assertTrue(log.any { it.startsWith("POST /v1/appeals auth=Bearer AP") })
    }

    @Test fun onlyGooglePhotoHostsAreFetched() {
        assertTrue(isGooglePhotoUrl("https://lh3.googleusercontent.com/a/abc=s96-c"))
        for (u in listOf("http://lh3.googleusercontent.com/a", "https://evil.com/lh3.googleusercontent.com", "https://googleusercontent.com.evil.com/a",
            "https://x@lh3.googleusercontent.com/a", "https://lh3.googleusercontent.com:8443/a", "file:///etc/passwd", "", null)) assertFalse(u.toString(), isGooglePhotoUrl(u))
    }

    @Test fun noticesAndDeviceRegistration() {
        val api = MerhabaApi(base, MemoryTokenStore(MTokens("A1", "R1")))
        val r = api.notices(null) as Api.Ok
        assertEquals(1, r.value.first); assertEquals("n1", r.value.second[0].id); assertFalse(r.value.second[0].read)
        assertTrue(api.markNoticesRead() is Api.Ok); assertTrue(api.registerDevice("x".repeat(30)) is Api.Ok)
        assertTrue(log.any { it.startsWith("PUT /v1/me/device auth=Bearer A1") })
    }
}
