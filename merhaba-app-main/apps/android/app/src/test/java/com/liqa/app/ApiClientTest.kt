package com.liqa.app

import org.junit.After
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.json.JSONObject
import java.io.File
import java.net.Socket

/** Real ApiClient (OkHttp) against the real dev-mode Node server on localhost. Not a device test. Needs LIQA_NODE and LIQA_SERVER_DIR. */
class ApiClientTest {
    private var proc: Process? = null
    private fun start(port: Int, db: String) {
        val pb = ProcessBuilder(System.getenv("LIQA_NODE")!!, "--experimental-sqlite", "--no-warnings", "index.js")
        pb.directory(File(System.getenv("LIQA_SERVER_DIR")!!))
        pb.environment()["REQUIRE_VERIFIED_TOKEN"] = "0"; pb.environment()["PORT"] = port.toString(); pb.environment()["DB_PATH"] = db
        pb.redirectErrorStream(true); proc = pb.start()
        val end = System.currentTimeMillis() + 15000
        while (System.currentTimeMillis() < end) { try { Socket("127.0.0.1", port).close(); return } catch (e: Exception) { Thread.sleep(100) } }
        fail("server did not start")
    }
    @After fun stop() { proc?.destroy() }
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a) + ByteArray(40) { 3 }

    @Test fun profilesPostsFriendsMessages() {
        assumeTrue(System.getenv("LIQA_NODE") != null && System.getenv("LIQA_SERVER_DIR") != null)
        val port = 20000 + (Math.random() * 9000).toInt()
        val db = File.createTempFile("liqa-api", ".db").also { it.delete() }.absolutePath
        start(port, db)
        val base = "http://127.0.0.1:$port"
        val a = ApiClient(base, { "" }, "alice-kt"); val b = ApiClient(base, { "" }, "bob-kt"); val c = ApiClient(base, { "" }, "carl-kt")
        // 18+ gate: one day short is refused and nothing is stored
        val t = AgeRules.today()
        val almost = AgeRules.format(t.y - 18, t.m, t.d).let { AgeRules.parse(it)!! }
        val tomorrow = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { add(java.util.Calendar.DAY_OF_MONTH, 1) }
        val under = AgeRules.format(tomorrow.get(java.util.Calendar.YEAR) - 18, tomorrow.get(java.util.Calendar.MONTH) + 1, tomorrow.get(java.util.Calendar.DAY_OF_MONTH))
        val r0 = c.saveMe(JSONObject().put("displayName", "Carl").put("birthDate", under).put("gender", "male"))
        assertTrue(r0 is Api.Err && (r0 as Api.Err).error == "underage")
        assertTrue((c.getMe() as Api.Err).status == 404)
        // profile with inferred country, then user correction wins
        val pa = a.saveMe(JSONObject().put("displayName", "Alice").put("birthDate", "1994-03-12").put("gender", "female").put("country", "TR").put("countrySource", "auto").put("language", "ar").put("languageSource", "auto").put("interests", org.json.JSONArray(listOf("موسيقى", "سفر")))) as Api.Ok
        assertEquals("TR", pa.value.country); assertEquals("auto", pa.value.countrySource)
        val fixed = a.saveMe(JSONObject().put("country", "DE").put("countrySource", "user")) as Api.Ok
        assertEquals("user", fixed.value.countrySource)
        val again = a.saveMe(JSONObject().put("country", "TR").put("countrySource", "auto")) as Api.Ok
        assertEquals("DE", again.value.country)
        val pb = b.saveMe(JSONObject().put("displayName", "Bob").put("birthDate", "1990-01-01").put("gender", "male")) as Api.Ok
        // avatar round trip
        assertTrue(a.putAvatar(png) is Api.Ok)
        assertArrayEquals(png, b.avatarBytes(pa.value.publicId))
        assertTrue(a.putAvatar("<html>".toByteArray() + ByteArray(20)) is Api.Err)
        // post + feed shows the owner's fields
        val id = (a.createPost(png, "مرحبا") as Api.Ok).value
        val feed = (b.feed() as Api.Ok).value
        assertEquals(1, feed.size)
        assertEquals("Alice", feed[0].owner?.displayName); assertEquals("female", feed[0].owner?.gender); assertEquals("DE", feed[0].owner?.country)
        assertEquals("مرحبا", feed[0].caption)
        assertArrayEquals(png, b.postPhoto(id))
        // like, comment, notices
        assertEquals(1, (b.like(id, true) as Api.Ok).value)
        assertTrue(b.addComment(id, "جميل") is Api.Ok)
        val n = (a.notices() as Api.Ok).value.items.map { it.kind }
        assertTrue(n.contains("like") && n.contains("comment"))
        // friend request -> accept -> chat
        assertEquals("pending", (a.requestFriend(pb.value.publicId) as Api.Ok).value)
        assertEquals(1, (b.friends() as Api.Ok).value.incoming.size)
        assertEquals("accepted", (b.acceptFriend(pa.value.publicId) as Api.Ok).value)
        assertTrue(a.send(pb.value.publicId, "مرحبا بوب") is Api.Ok)
        assertEquals("مرحبا بوب", (b.thread(pa.value.publicId) as Api.Ok).value[0].text)
        assertTrue(c.getMe() is Api.Err) // carl has no profile and cannot read anything of theirs
        assertTrue((a.thread(pb.value.publicId) as Api.Ok).value.size == 1)
        // block cuts everything
        assertTrue(b.block(pa.value.publicId) is Api.Ok)
        assertEquals(0, (b.feed() as Api.Ok).value.size)
        assertTrue(a.send(pb.value.publicId, "x") is Api.Err)
        // delete account data
        assertTrue(a.deleteMe() is Api.Ok)
        assertTrue((a.getMe() as Api.Err).status == 404)
        // transport failure is reported, not thrown
        assertEquals("network", ((ApiClient("http://127.0.0.1:1", { "" }, "x").getMe()) as Api.Err).error)
    }
}
