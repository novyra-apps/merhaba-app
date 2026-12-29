package com.liqa.app

import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test

/** ApiClient sends a stable Idempotency-Key across retries of the same write. JVM test with a fake HTTP layer, not a device test. */
class IdempotencyKeyTest {
    private val seen = mutableListOf<Pair<String, String?>>() // path to key
    private var answers = ArrayDeque<Int>()
    private fun api(): ApiClient {
        val c = OkHttpClient.Builder().addInterceptor(Interceptor { ch ->
            val rq = ch.request(); seen.add(rq.url.encodedPath to rq.header("Idempotency-Key"))
            val code = answers.removeFirst()
            val body = if (code in 200..299) """{"id":"p1","likes":0}""" else """{"error":"storage_unavailable"}"""
            Response.Builder().request(rq).protocol(Protocol.HTTP_1_1).code(code).message("x").body(body.toResponseBody("application/json".toMediaType())).build()
        }).build()
        return ApiClient("http://x", { "" }, "u", c)
    }

    @Test fun retryAfter503ReusesKeyAndNewActionGetsNewKey() {
        val a = api(); answers = ArrayDeque(listOf(503, 200, 200))
        assertTrue(a.addComment("p1", "hi") is Api.Err)            // 503
        assertTrue(a.addComment("p1", "hi") is Api.Ok)             // identical retry
        assertTrue(a.addComment("p1", "hi") is Api.Ok)             // user comments the same text again after success
        assertNotNull(seen[0].second)
        assertEquals("retry after 503 reuses the key", seen[0].second, seen[1].second)
        assertNotEquals("a new action after success gets a new key", seen[1].second, seen[2].second)
    }

    @Test fun differentTextDifferentKeyAndPostPhotoSendsKey() {
        val a = api(); answers = ArrayDeque(listOf(503, 503, 503, 200))
        a.addComment("p1", "one"); a.addComment("p1", "two")
        assertNotEquals(seen[0].second, seen[1].second)
        a.createPost(byteArrayOf(1, 2, 3), "cap"); a.createPost(byteArrayOf(1, 2, 3), "cap")
        assertNotNull(seen[2].second); assertEquals(seen[2].second, seen[3].second)
    }
}
