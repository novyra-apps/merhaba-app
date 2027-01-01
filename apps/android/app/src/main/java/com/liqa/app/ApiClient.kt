package com.liqa.app

import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class PublicUser(val id: String, val displayName: String, val gender: String, val age: Int, val country: String?, val interests: List<String>, val avatarVersion: Int)
data class MyProfile(
    val publicId: String, val displayName: String, val birthDate: String, val age: Int, val gender: String,
    val country: String?, val countrySource: String, val language: String?, val languageSource: String,
    val interests: List<String>, val avatarVersion: Int,
)
data class Post(val id: String, val owner: PublicUser?, val caption: String, val createdAt: String, val likes: Int, val likedByMe: Boolean, val comments: Int, val mine: Boolean)
data class Comment(val author: PublicUser?, val text: String, val at: String)
data class FriendLists(val friends: List<PublicUser>, val incoming: List<PublicUser>, val outgoing: List<PublicUser>)
data class ChatSummary(val with: PublicUser?, val last: String, val at: String)
data class ChatMessage(val id: Long, val mine: Boolean, val text: String, val at: String)
data class Notice(val id: Long, val kind: String, val actor: PublicUser?, val postId: String?, val at: String, val read: Boolean)
data class DevNotice(val id: Long, val title: String, val body: String, val at: String)
data class Notices(val items: List<Notice>, val developer: List<DevNotice>)

/** Result of an API call: [error] is the server's error code (e.g. "underage") or a transport marker. */
sealed class Api<out T> {
    data class Ok<T>(val value: T) : Api<T>()
    /** [reason] is the server's finer explanation when it has one, e.g. why a text was blocked. */
    data class Err(val status: Int, val error: String, val reason: String? = null) : Api<Nothing>()
}

/**
 * Blocking HTTP client for the Liqa server's /api. Call from a background thread.
 * [auth] returns the Google ID token (production) or "" (local dev server, which then needs [devSub]).
 */
class ApiClient(
    private val baseUrl: String,
    private val auth: () -> String,
    private val devSub: String? = null,
    client: OkHttpClient? = null,
) {
    private val http = client ?: OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).writeTimeout(30, TimeUnit.SECONDS).build()

    class Raw(val code: Int, val body: ByteArray)

    /**
     * Stable Idempotency-Key per user action. A write whose answer was lost (network, 5xx such as 503 storage_unavailable)
     * keeps its key, so retrying the identical action cannot create a second post/comment/message/report on the server.
     * The key is dropped once the server answers 2xx or a final 4xx (429 keeps it).
     */
    private val pendingKeys = HashMap<String, String>()
    private fun keyFor(sig: String): String = synchronized(pendingKeys) { pendingKeys.getOrPut(sig) { java.util.UUID.randomUUID().toString() } }
    private fun settle(sig: String, code: Int) { if (code in 200..299 || (code in 400..499 && code != 429)) synchronized(pendingKeys) { pendingKeys.remove(sig) } }
    private fun sha(b: ByteArray) = java.security.MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
    /** Run [call] as an idempotent write identified by method, path and body. */
    private fun idem(method: String, path: String, body: ByteArray?, call: (Map<String, String>) -> Raw): Raw {
        val sig = "$method $path ${sha(body ?: ByteArray(0))}"
        val r = call(mapOf("Idempotency-Key" to keyFor(sig)))
        settle(sig, r.code); return r
    }

    private fun raw(method: String, path: String, body: ByteArray? = null, type: String = "application/json", headers: Map<String, String> = emptyMap()): Raw {
        val rb: RequestBody? = if (method == "GET") null else (body ?: ByteArray(0)).toRequestBody(type.toMediaTypeOrNull())
        val b = Request.Builder().url(baseUrl.trimEnd('/') + path).method(method, rb)
        val t = auth()
        if (t.isNotEmpty()) b.header("Authorization", "Bearer $t") else if (devSub != null) b.header("x-dev-sub", devSub)
        headers.forEach { (k, v) -> b.header(k, v) }
        return try {
            http.newCall(b.build()).execute().use { Raw(it.code, it.body?.bytes() ?: ByteArray(0)) }
        } catch (e: Exception) { Raw(-1, (e.message ?: "network").toByteArray()) }
    }

    private fun <T> json(method: String, path: String, body: JSONObject? = null, parse: (JSONObject) -> T): Api<T> {
        val bytes = body?.toString()?.toByteArray()
        val r = if (method == "POST" && bytes != null) idem(method, path, bytes) { h -> raw(method, path, bytes, headers = h) } else raw(method, path, bytes)
        if (r.code == -1) return Api.Err(-1, "network")
        val o = try { JSONObject(String(r.body)) } catch (e: Exception) { return Api.Err(r.code, "bad_response") }
        return if (r.code in 200..299) Api.Ok(parse(o)) else Api.Err(r.code, o.optString("error", "error"))
    }

    private fun pu(o: JSONObject?): PublicUser? = o?.let {
        PublicUser(it.getString("id"), it.getString("displayName"), it.getString("gender"), it.getInt("age"),
            if (it.isNull("country")) null else it.getString("country"), strs(it.optJSONArray("interests")), it.optInt("avatarVersion"))
    }
    private fun strs(a: JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { a.getString(it) }
    private fun <T> list(a: JSONArray?, f: (JSONObject) -> T) = if (a == null) emptyList() else (0 until a.length()).map { f(a.getJSONObject(it)) }
    private fun nullable(o: JSONObject, k: String) = if (o.isNull(k)) null else o.getString(k)

    private fun me(o: JSONObject) = MyProfile(o.getString("publicId"), o.getString("displayName"), o.getString("birthDate"), o.getInt("age"), o.getString("gender"),
        nullable(o, "country"), o.getString("countrySource"), nullable(o, "language"), o.getString("languageSource"), strs(o.optJSONArray("interests")), o.optInt("avatarVersion"))

    private fun post(o: JSONObject) = Post(o.getString("id"), pu(o.optJSONObject("owner")), o.optString("caption"), o.getString("createdAt"),
        o.getInt("likes"), o.getBoolean("likedByMe"), o.getInt("comments"), o.getBoolean("mine"))

    // ---- profile
    fun getMe() = json("GET", "/api/me") { me(it) }
    /** [fields] holds only the changed fields, e.g. displayName, birthDate, gender, country + countrySource, language + languageSource, interests. */
    fun saveMe(fields: JSONObject) = json("PUT", "/api/me", fields) { me(it) }
    fun deleteMe() = json("DELETE", "/api/me") { true }
    fun putAvatar(jpegOrPng: ByteArray): Api<Int> {
        val r = raw("PUT", "/api/me/avatar", jpegOrPng, "application/octet-stream")
        return if (r.code in 200..299) Api.Ok(JSONObject(String(r.body)).getInt("avatarVersion")) else Api.Err(r.code, errOf(r))
    }
    fun avatarBytes(publicId: String?): ByteArray? {
        val r = raw("GET", if (publicId == null) "/api/me/avatar" else "/api/users/$publicId/avatar")
        return if (r.code == 200) r.body else null
    }
    // ---- posts
    fun feed(before: String? = null) = json("GET", "/api/posts" + (if (before != null) "?before=" + URLEncoder.encode(before, "UTF-8") else "")) { o -> list(o.getJSONArray("posts")) { post(it) } }
    fun createPost(image: ByteArray, caption: String): Api<String> {
        val cap = URLEncoder.encode(caption, "UTF-8").replace("+", "%20")
        val r = idem("POST", "/api/posts?c=" + sha(cap.toByteArray()), image) { h -> raw("POST", "/api/posts", image, "application/octet-stream", h + mapOf("x-caption" to cap)) }
        return if (r.code in 200..299) Api.Ok(JSONObject(String(r.body)).getString("id")) else Api.Err(r.code, errOf(r))
    }
    fun deletePost(id: String) = json("DELETE", "/api/posts/$id") { true }
    fun postPhoto(id: String): ByteArray? { val r = raw("GET", "/api/posts/$id/photo"); return if (r.code == 200) r.body else null }
    fun like(id: String, on: Boolean) = json(if (on) "POST" else "DELETE", "/api/posts/$id/like") { it.getInt("likes") }
    fun comments(id: String) = json("GET", "/api/posts/$id/comments") { o -> list(o.getJSONArray("comments")) { Comment(pu(it.optJSONObject("author")), it.getString("text"), it.getString("at")) } }
    fun addComment(id: String, text: String) = json("POST", "/api/posts/$id/comments", JSONObject().put("text", text)) { true }
    fun reportPost(id: String, reason: String) = json("POST", "/api/posts/$id/report", JSONObject().put("reason", reason)) { true }
    // ---- friends, blocks
    fun friends() = json("GET", "/api/friends") { o -> FriendLists(list(o.getJSONArray("friends")) { pu(it)!! }, list(o.getJSONArray("incoming")) { pu(it)!! }, list(o.getJSONArray("outgoing")) { pu(it)!! }) }
    fun requestFriend(id: String) = json("POST", "/api/friends/$id") { it.getString("status") }
    fun acceptFriend(id: String) = json("POST", "/api/friends/$id/accept") { it.getString("status") }
    fun removeFriend(id: String) = json("DELETE", "/api/friends/$id") { true }
    fun block(id: String) = json("POST", "/api/blocks/$id") { true }
    // ---- messages
    fun chats() = json("GET", "/api/chats") { o -> list(o.getJSONArray("chats")) { ChatSummary(pu(it.optJSONObject("with")), it.getString("last"), it.getString("at")) } }
    fun thread(withId: String, afterId: Long = 0) = json("GET", "/api/chats/$withId/messages?after=$afterId") { o -> list(o.getJSONArray("messages")) { ChatMessage(it.getLong("id"), it.getBoolean("mine"), it.getString("text"), it.getString("at")) } }
    fun send(withId: String, text: String) = json("POST", "/api/chats/$withId/messages", JSONObject().put("text", text)) { true }
    // ---- notifications
    fun notices() = json("GET", "/api/notifications") { o ->
        Notices(list(o.getJSONArray("notifications")) { Notice(it.getLong("id"), it.getString("kind"), pu(it.optJSONObject("actor")), nullable(it, "postId"), it.getString("at"), it.getBoolean("read")) },
            list(o.getJSONArray("developerNotices")) { DevNotice(it.getLong("id"), it.getString("title"), it.getString("body"), it.getString("at")) })
    }
    fun markNoticesRead() = json("POST", "/api/notifications/read") { true }

    private fun errOf(r: Raw) = try { JSONObject(String(r.body)).optString("error", "error") } catch (e: Exception) { "error" }

    companion object {
        /** wss://host/ws -> https://host ; ws://lan:port/ws -> http://lan:port */
        fun baseFromSignaling(url: String): String =
            url.replaceFirst("wss://", "https://").replaceFirst("ws://", "http://").substringBefore("/ws").trimEnd('/')
    }
}
