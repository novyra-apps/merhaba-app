package com.liqa.app

import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

/**
 * Chat photos, short videos and in-chat gifts on the client side, against a scripted local HTTP
 * server that follows apps/server/src/routes/chats.ts. Not the real server, not a phone.
 */
class ChatMediaApiTest {
    private val log = java.util.Collections.synchronizedList(mutableListOf<String>())
    private var lastCaption: String? = null
    private var lastBodyLen = -1
    private var lastContentType: String? = null
    private val ss = ServerSocket(0, 50, java.net.InetAddress.getByName("127.0.0.1"))

    private val threadJson = """{"ok":true,"data":{"messages":[
        {"id":1,"mine":true,"text":"مرحبا","at":"2026-12-30T10:00:00Z","kind":"text","gift":null,"mediaMime":null,"mediaSize":null,"mediaUrl":null},
        {"id":2,"mine":true,"text":"","at":"2026-12-30T10:01:00Z","kind":"image","gift":null,"mediaMime":"image/jpeg","mediaSize":1234,"mediaUrl":"/v1/chats/media/2?exp=1&sig=abc"},
        {"id":3,"mine":false,"text":"","at":"2026-12-30T10:02:00Z","kind":"gift","gift":"🌹","mediaMime":null,"mediaSize":null,"mediaUrl":null}
        ],"peerLastReadId":2,"peerOnline":true,"peerLastSeenAt":"2026-12-30T10:02:00Z"}}"""

    private fun handle(sock: Socket) = sock.use { s ->
        val inp = s.getInputStream().buffered()
        fun line(): String {
            val sb = StringBuilder()
            while (true) { val c = inp.read(); if (c < 0 || c == '\n'.code) break; if (c != '\r'.code) sb.append(c.toChar()) }
            return sb.toString()
        }
        val first = line().split(" ")
        val method = first[0]
        val path = first[1]
        val headers = HashMap<String, String>()
        while (true) {
            val h = line()
            if (h.isEmpty()) break
            val p = h.split(":", limit = 2)
            if (p.size == 2) headers[p[0].lowercase()] = p[1].trim()
        }
        val len = headers["content-length"]?.toIntOrNull() ?: 0
        val body = if (len > 0) inp.readNBytes(len) else ByteArray(0)
        log += "$method $path"
        fun send(code: Int, text: String) {
            val b = text.toByteArray()
            s.getOutputStream().apply {
                write("HTTP/1.1 $code X\r\nContent-Type: application/json\r\nContent-Length: ${b.size}\r\nConnection: close\r\n\r\n".toByteArray())
                write(b); flush()
            }
        }
        when {
            path.startsWith("/v1/chats/u2/messages") -> send(200, threadJson)
            path == "/v1/chats/u2/attachment" -> {
                lastCaption = headers["x-caption"]; lastBodyLen = body.size; lastContentType = headers["content-type"]
                send(200, """{"ok":true,"data":{"id":42,"kind":"image"}}""")
            }
            path == "/v1/chats/u2/gift" -> {
                val gift = JSONObject(String(body)).getString("gift")
                if (gift == "⭐") send(402, """{"ok":false,"error":{"code":"insufficient_coins","message":"x","coins":0,"price":20}}""")
                else send(200, """{"ok":true,"data":{"id":43,"coins":35,"price":10}}""")
            }
            else -> send(404, """{"ok":false,"error":{"code":"not_found","message":"x"}}""")
        }
    }

    init { thread(isDaemon = true) { while (true) { val c = try { ss.accept() } catch (e: Exception) { break }; try { handle(c) } catch (e: Exception) {} } } }
    private val base get() = "http://127.0.0.1:${ss.localPort}"
    private fun api() = MerhabaApi(base, MemoryTokenStore(MTokens("A1", "R1")))

    @After fun stop() { ss.close() }

    @Test fun threadCarriesKindGiftAndMedia() {
        val t = (api().thread("u2") as Api.Ok).value
        assertEquals(3, t.messages.size)
        assertEquals("text", t.messages[0].kind)
        assertNull(t.messages[0].mediaUrl)
        assertEquals("image", t.messages[1].kind)
        assertEquals("image/jpeg", t.messages[1].mediaMime)
        assertEquals(1234, t.messages[1].mediaSize ?: -1)
        assertEquals("/v1/chats/media/2?exp=1&sig=abc", t.messages[1].mediaUrl)
        assertEquals("gift", t.messages[2].kind)
        assertEquals("🌹", t.messages[2].gift)
        assertEquals(2L, t.peerLastReadId)
        assertTrue(t.peerOnline)
    }

    @Test fun attachmentSendsRawBytesAndCaption() {
        val bytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 1, 2, 3)
        assertEquals(42L, (api().sendAttachment("u2", bytes, "من الرحلة") as Api.Ok).value)
        assertEquals(bytes.size, lastBodyLen)
        assertEquals("application/octet-stream", lastContentType)
        assertEquals("من الرحلة", java.net.URLDecoder.decode(lastCaption ?: "", "UTF-8"))
    }

    @Test fun giftReturnsBalanceAndRefusalIsTyped() {
        val ok = api().sendChatGift("u2", "🌹")
        assertEquals(35, (ok as Api.Ok).value)
        val short = api().sendChatGift("u2", "⭐") as Api.Err
        assertEquals(402, short.status)
        assertEquals("insufficient_coins", short.error)
    }

    @Test fun absoluteUrlIsUsableByTheSystemPlayer() {
        val a = api()
        assertEquals(base + "/v1/chats/media/2?exp=1&sig=abc", a.absoluteUrl("/v1/chats/media/2?exp=1&sig=abc"))
        assertEquals("https://cdn.example/x.mp4", a.absoluteUrl("https://cdn.example/x.mp4"))
    }
}
