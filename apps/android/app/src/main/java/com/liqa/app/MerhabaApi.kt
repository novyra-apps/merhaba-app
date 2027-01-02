package com.liqa.app

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class MTokens(val access: String, val refresh: String)
/** Where tokens live between launches. The app uses private SharedPreferences; tests use memory. */
interface MTokenStore { fun load(): MTokens?; fun save(t: MTokens?) }
class MemoryTokenStore(var tokens: MTokens? = null) : MTokenStore {
    override fun load() = tokens
    override fun save(t: MTokens?) { tokens = t }
}

data class MPrefs(val preferredCountry: String?, val preferredLanguage: String?, val preferredGender: String, val interests: List<String>)
data class MInvite(val code: String, val url: String, val text: String)
data class MCoins(val coins: Int, val claimAvailableAt: String?, val dailyAmount: Int, val giftPrices: Map<String, Int>)
data class MProfile(
    val id: String, val displayName: String, val bio: String?, val country: String?, val language: String?,
    val gender: String?, val genderVisible: Boolean, val birthYear: Int?, val profileImage: String?, val prefs: MPrefs?,
    val coins: Int = 50, val lastCoinClaim: String? = null,
) {
    /** A profile is ready for matching once it has a name, country, language and gender. */
    val complete get() = displayName.isNotBlank() && country != null && language != null && gender != null && birthYear != null
}
data class MPeer(val id: String, val displayName: String, val bio: String?, val country: String?, val language: String?, val gender: String?, val profileImage: String?)
data class MSession(val id: String, val status: String, val peer: MPeer)
data class MSignIn(val isNewUser: Boolean)
data class MNotice(
    val id: String, val type: String, val title: String, val message: String, val read: Boolean, val createdAt: String,
    /** What the notice is about, so tapping it opens the post or the conversation it names. */
    val postId: String? = null, val peerId: String? = null,
)
data class MFriends(val friends: List<MPeer>, val incoming: List<MPeer>, val outgoing: List<MPeer>)
/** One person on the cafe shelf: what the card shows, and the id the add button sends. */
data class MCafePerson(val id: String, val displayName: String, val age: Int?, val country: String?, val profileImage: String?, val bio: String?)
/** The shelf and when it turns over. The server decides both; the app only counts down. */
data class MCafe(val people: List<MCafePerson>, val nextRotationAt: String)
/** A coffee: an offer to talk. [peer] is the other side of it. */
data class MCoffee(val id: String, val status: String, val at: String, val peer: MPeer)
data class MCoffees(val incoming: List<MCoffee>, val outgoing: List<MCoffee>)
data class MHistory(val id: String, val peerId: String?, val peerName: String?, val peerCountry: String?, val peerGender: String?, val peerBirthYear: Int?, val connectedAt: String, val durationSeconds: Int?)
data class MSanction(val id: String, val type: String, val reason: String, val expiresAt: String?, val status: String)
data class MPost(val id: String, val owner: MPeer?, val caption: String, val createdAt: String, val likes: Int, val likedByMe: Boolean, val comments: Int, val mine: Boolean, val photoUrl: String? = null, val visibility: String = "public", val commentsEnabled: Boolean = true)
/** A post of mine that is held for review, and when it goes out by itself. */
data class MPendingPost(val id: String, val caption: String, val publishesAt: String?)

/** A published post, and whether it is waiting for a moderator before anyone else sees it. */
data class PostCreated(val id: String, val pendingReview: Boolean)

data class MComment(
    val id: String, val author: MPeer?, val text: String, val at: String,
    /** The comment this one answers, if it is a reply. */
    val parentId: String? = null,
    val likes: Int = 0, val likedByMe: Boolean = false,
)
/** Another person's page: the public fields, their interests, and how I relate to them. */
data class MUserView(
    val id: String, val displayName: String, val bio: String?, val country: String?, val language: String?,
    val gender: String?, val profileImage: String?, val age: Int?, val interests: List<String>,
    val joinedAt: String?, val postsCount: Int, val friendStatus: String, val blockedByMe: Boolean,
)
/** One row of the blocked list: a name and a face, not a bare id. */
data class MBlockedUser(val id: String, val displayName: String, val profileImage: String?)
/** Who may ask to be my friend, and what of mine is shown. */
data class MPrivacy(val friendRequestPolicy: String, val lastSeenVisible: Boolean, val countryVisible: Boolean)
data class MChat(
    val with: MPeer?, val last: String, val at: String, val unread: Int = 0, val online: Boolean = false,
    val lastSeenAt: String? = null, val lastKind: String = "text",
)
/** One message. [kind] is "text", "image", "video" or "gift"; [mediaUrl] is a signed link that needs no token. */
data class MMessage(
    val id: Long, val mine: Boolean, val text: String, val at: String,
    val kind: String = "text", val gift: String? = null,
    val mediaUrl: String? = null, val mediaMime: String? = null, val mediaSize: Int? = null,
    /** Taken back by its sender: the line stays, the words and the media are gone. */
    val deleted: Boolean = false,
    /** The message this one answers, if it is a reply: id, whose it is, and the words to quote. */
    val replyToId: Long? = null,
    val replyText: String? = null,
    val replyMine: Boolean = false,
    val replyKind: String? = null,
)
/** One photo or video in a conversation, for the shared media screen. */
data class MChatMedia(val id: Long, val mine: Boolean, val kind: String, val mime: String?, val size: Int, val at: String, val url: String)
/**
 * One call between me and a friend, for the history inside the conversation. [mine] says I rang;
 * [status] is completed, missed, declined or cancelled; [durationSeconds] is 0 unless it completed.
 */
data class MCallLog(val id: String, val mine: Boolean, val status: String, val at: String, val durationSeconds: Int = 0)

/** One poll of a conversation: the messages, how far the other side has read, and their presence. */
data class MThread(val messages: List<MMessage>, val peerLastReadId: Long = 0, val peerOnline: Boolean = false, val peerLastSeenAt: String? = null)
/** A friend call invite: ringing, accepted, declined, expired or cancelled. */
data class MCall(val id: String, val status: String, val mine: Boolean, val peer: MPeer, val expiresAt: String)

/** Server report categories. The call screen shows Arabic labels; this maps each to the category the server accepts. */
fun reportCategory(label: String) = when (label) {
    Str.s(R.string.merhabaapi_001) -> "inappropriate"; Str.s(R.string.merhabaapi_002) -> "harassment"; Str.s(R.string.merhabaapi_003) -> "fake_identity"; Str.s(R.string.merhabaapi_004) -> "underage"; Str.s(R.string.merhabaapi_005) -> "scam"; else -> "other"
}

/**
 * Blocking client for the Merhaba server (/v1). Call from a background thread.
 * Access tokens last 15 minutes. On a 401 the client rotates the refresh token once and retries;
 * if the refresh is refused the tokens are wiped and the call returns Err(401, "signed_out").
 */
class MerhabaApi(private val baseUrl: String, private val store: MTokenStore, client: OkHttpClient? = null) {
    private val http = client ?: OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()
    private val json = "application/json".toMediaType()
    private class Raw(val code: Int, val body: JSONObject?)

    val signedIn get() = store.load() != null
    /** Set when a sign-in was refused because the account is suspended or banned. Only good for the appeal calls below, about 15 minutes. */
    @Volatile var appealToken: String? = null; private set

    private fun call(method: String, path: String, body: JSONObject?, bearer: String?): Raw {
        val rb = if (method == "GET") null else (body?.toString() ?: "{}").toRequestBody(json)
        val b = Request.Builder().url(baseUrl.trimEnd('/') + path).method(method, rb)
        if (bearer != null) b.header("Authorization", "Bearer $bearer")
        return try {
            http.newCall(b.build()).execute().use { r -> Raw(r.code, try { JSONObject(r.body?.string() ?: "") } catch (e: Exception) { null }) }
        } catch (e: Exception) { Raw(-1, null) }
    }

    private fun <T> result(r: Raw, parse: (JSONObject) -> T): Api<T> {
        if (r.code == -1) return Api.Err(-1, "network")
        val o = r.body ?: return Api.Err(r.code, "bad_response")
        if (r.code !in 200..299 || !o.optBoolean("ok")) return Api.Err(r.code, o.optJSONObject("error")?.optString("code") ?: "error", o.optJSONObject("error")?.optString("reason")?.takeIf { it.isNotBlank() })
        // A shape mismatch must surface as a typed error, never as an uncaught
        // throw on a background thread (that kills the whole app on Android).
        return try { Api.Ok(parse(o)) } catch (e: Exception) { Api.Err(r.code, "bad_response") }
    }

    @Synchronized private fun refresh(failedAccess: String): Boolean {
        val cur = store.load() ?: return false
        if (cur.access != failedAccess) return true          // another call already rotated it
        val r = call("POST", "/v1/auth/refresh", JSONObject().put("refreshToken", cur.refresh), null)
        val d = r.body?.optJSONObject("data")
        if (r.code in 200..299 && d != null) { store.save(MTokens(d.getString("accessToken"), d.getString("refreshToken"))); return true }
        if (r.code != -1) store.save(null)                    // refused: sign in again. Network trouble keeps the tokens.
        return false
    }

    private fun callRaw(method: String, path: String, body: ByteArray?, contentType: String?, headers: Map<String, String>, bearer: String?): Pair<Int, ByteArray> {
        val rb = if (method == "GET") null else (body ?: ByteArray(0)).toRequestBody((contentType ?: "application/json").toMediaType())
        val b = Request.Builder().url(baseUrl.trimEnd('/') + path).method(method, rb)
        if (bearer != null) b.header("Authorization", "Bearer $bearer")
        headers.forEach { (k, v) -> b.header(k, v) }
        return try {
            http.newCall(b.build()).execute().use { r -> r.code to (r.body?.bytes() ?: ByteArray(0)) }
        } catch (e: Exception) { -1 to ByteArray(0) }
    }

    /** authed() for byte bodies (post photo upload). Refreshes once on 401 like authed(). */
    private fun <T> authedBytes(method: String, path: String, body: ByteArray, contentType: String, headers: Map<String, String>, parse: (JSONObject) -> T): Api<T> {
        val t = store.load() ?: return Api.Err(401, "signed_out")
        var r = callRaw(method, path, body, contentType, headers, t.access)
        if (r.first == 401) {
            if (!refresh(t.access)) return if (store.load() == null) Api.Err(401, "signed_out") else Api.Err(-1, "network")
            r = callRaw(method, path, body, contentType, headers, store.load()!!.access)
        }
        if (r.first == -1) return Api.Err(-1, "network")
        val o = try { JSONObject(String(r.second)) } catch (e: Exception) { return Api.Err(r.first, "bad_response") }
        if (r.first !in 200..299 || !o.optBoolean("ok")) return Api.Err(r.first, o.optJSONObject("error")?.optString("code") ?: "error", o.optJSONObject("error")?.optString("reason")?.takeIf { it.isNotBlank() })
        return try { Api.Ok(parse(o)) } catch (e: Exception) { Api.Err(r.first, "bad_response") }
    }

    private fun <T> authed(method: String, path: String, body: JSONObject? = null, parse: (JSONObject) -> T): Api<T> {
        val t = store.load() ?: return Api.Err(401, "signed_out")
        var r = call(method, path, body, t.access)
        if (r.code == 401) {
            if (!refresh(t.access)) return if (store.load() == null) Api.Err(401, "signed_out") else Api.Err(-1, "network")
            r = call(method, path, body, store.load()!!.access)
        }
        return result(r, parse)
    }

    /** Google-only sign-in. [age18] must be true the first time (a new account is refused without it). */
    fun signInWithGoogle(idToken: String, age18: Boolean): Api<MSignIn> {
        val r = call("POST", "/v1/auth/google", JSONObject().put("idToken", idToken).put("age18", age18), null)
        appealToken = if (r.code == 403) r.body?.optString("appealToken")?.takeIf { it.isNotEmpty() } else null
        val res = result(r) { o -> val d = o.getJSONObject("data"); store.save(MTokens(d.getString("accessToken"), d.getString("refreshToken"))); MSignIn(d.optBoolean("isNewUser")) }
        return res
    }

    /**
     * An access token good for at least [skewSeconds] more seconds, refreshing first when it is about to expire.
     * Null when signed out, when the refresh is refused, or on a network failure. Blocking: call off the main thread.
     */
    fun freshAccessToken(skewSeconds: Long = 60, nowMs: Long = System.currentTimeMillis()): String? {
        val t = store.load() ?: return null
        if (jwtExpiresAtMs(t.access) - nowMs > skewSeconds * 1000) return t.access
        return if (refresh(t.access)) store.load()?.access else null
    }

    fun signOut() {
        val t = store.load()
        store.save(null)
        if (t != null) call("POST", "/v1/auth/logout", JSONObject().put("refreshToken", t.refresh), null)
    }

    /** True when the server answers /v1/health. Blocking. */
    fun historyList(): Api<List<MHistory>> = authed("GET", "/v1/match-history") {
        val arr = it.getJSONObject("data").getJSONArray("items")
        (0 until arr.length()).map { i -> val o = arr.getJSONObject(i)
            MHistory(o.getString("id"), o.optString("peerId").ifBlank { null }, o.optString("peerName").ifBlank { null }, o.optString("peerCountry").ifBlank { null }, o.optString("peerGender").ifBlank { null }, if (o.isNull("peerBirthYear")) null else o.optInt("peerBirthYear"), o.getString("connectedAt"), if (o.isNull("durationSeconds")) null else o.optInt("durationSeconds")) }
    }

    fun historyRecord(peer: MPeer?, birthYear: Int?, durationSeconds: Int?): Api<Boolean> = authed("POST", "/v1/match-history", JSONObject()
        .put("peerId", peer?.id ?: JSONObject.NULL).put("peerName", peer?.displayName ?: JSONObject.NULL)
        .put("peerCountry", peer?.country ?: JSONObject.NULL).put("peerGender", peer?.gender ?: JSONObject.NULL)
        .put("peerBirthYear", birthYear ?: JSONObject.NULL).put("durationSeconds", durationSeconds ?: JSONObject.NULL)) { true }

    fun health(): Boolean { val r = call("GET", "/v1/health", null, null); return r.code in 200..299 && r.body?.optBoolean("ok") == true }

    fun me(): Api<MProfile> = authed("GET", "/v1/me") { profile(it.getJSONObject("data")) }

    /** Balance, next-claim time and server gift prices. */
    fun coins(): Api<MCoins> = authed("GET", "/v1/coins") { coinsInfo(it.getJSONObject("data")) }
    /** +25 once per interval; Err("claim_too_early") when not ready. */
    fun claimDaily(): Api<MCoins> = authed("POST", "/v1/coins/claim-daily") { coinsInfo(it.getJSONObject("data")) }
    /** Debit the gift price; Err("insufficient_coins") when short. Returns the new balance. */
    fun spendGift(gift: String): Api<Int> = authed("POST", "/v1/coins/spend", JSONObject().put("gift", gift)) { it.getJSONObject("data").getInt("coins") }
    /** [fields] holds only changed fields: displayName, bio, country, language, gender, genderVisible, birthYear, profileImage. */
    fun saveMe(fields: JSONObject): Api<MProfile> = authed("PATCH", "/v1/me", fields) { profile(it.getJSONObject("data")) }
    fun savePrefs(fields: JSONObject): Api<Boolean> = authed("PUT", "/v1/me/preferences", fields) { true }
    fun deleteMe(): Api<Boolean> = authed("DELETE", "/v1/me") { store.save(null); true }
    fun currentSession(): Api<MSession?> = authed("GET", "/v1/sessions/current") { o -> o.optJSONObject("data")?.let { session(it) } }
    /** Reports the other person of session [sessionId]. The server derives who that is; the app never names a user id. */
    fun report(sessionId: String, category: String): Api<Boolean> = authed("POST", "/v1/reports", JSONObject().put("sessionId", sessionId).put("category", category)) { true }
    /** Same report, but the id comes back so the caller can attach one frame of the call to it. */
    fun reportWithId(sessionId: String, category: String): Api<String?> = authed("POST", "/v1/reports", JSONObject().put("sessionId", sessionId).put("category", category)) { o ->
        val d = o.optJSONObject("data"); if (d == null || d.isNull("id")) null else d.getString("id")
    }
    /** One JPEG of what the reporter saw. The server keeps the first one and refuses a second. */
    /** Stores a photo on our own server and returns the path it can be loaded from. */
    fun uploadAvatar(image: ByteArray): Api<String> =
        authedBytes("POST", "/v1/me/photo", image, "application/octet-stream", emptyMap()) { o -> o.getJSONObject("data").getString("profileImage") }
    fun reportFrame(reportId: String, jpeg: ByteArray): Api<Boolean> =
        authedBytes("POST", "/v1/reports/" + java.net.URLEncoder.encode(reportId, "UTF-8") + "/frame", jpeg, "application/octet-stream", emptyMap()) { true }
    /** Sanctions and appeals work for suspended users: [token] is the signed-in access token, or the appeal token after a refused sign-in. */
    fun sanctions(token: String? = appealToken): Api<List<MSanction>> {
        val r = if (token != null) call("GET", "/v1/me/sanctions", null, token) else return authed("GET", "/v1/me/sanctions") { sanctionList(it) }
        return result(r) { sanctionList(it) }
    }
    fun appeal(sanctionId: String, reason: String, token: String? = appealToken): Api<Boolean> {
        val b = JSONObject().put("sanctionId", sanctionId).put("reason", reason)
        if (token == null) return authed("POST", "/v1/appeals", b) { true }
        return result(call("POST", "/v1/appeals", b, token)) { true }
    }
    private fun sanctionList(o: JSONObject): List<MSanction> { val a = o.getJSONArray("data")
        return (0 until a.length()).map { val x = a.getJSONObject(it); MSanction(x.getString("id"), x.getString("type"), x.getString("reason"), s(x, "expiresAt"), x.getString("status")) } }
    /** Notices work for restricted users too: the sanction notice explains why. */
    fun notices(token: String? = appealToken): Api<Pair<Int, List<MNotice>>> {
        val parse = { o: JSONObject -> val d = o.getJSONObject("data"); val a = d.getJSONArray("items")
            d.getInt("unread") to (0 until a.length()).map { val x = a.getJSONObject(it); val d2 = x.optJSONObject("data")
                MNotice(x.getString("id"), x.getString("type"), x.getString("title"), x.getString("message"), x.getBoolean("read"), x.getString("createdAt"),
                    d2?.optString("postId")?.takeIf { it.isNotBlank() }, d2?.optString("peerId")?.takeIf { it.isNotBlank() }) } }
        return if (token != null) result(call("GET", "/v1/me/notifications", null, token), parse) else authed("GET", "/v1/me/notifications", null, parse)
    }
    fun markNoticesRead(): Api<Boolean> = authed("POST", "/v1/me/notifications/read", JSONObject()) { true }
    /** Registers a push token. Used once Firebase is set up; harmless before that. */
    /** How many people are in the app right now. A count only, no identities. */
    fun onlineCount(): Api<Int> = authed("GET", "/v1/online") { o -> o.getJSONObject("data").getInt("online") }

    fun registerDevice(pushToken: String): Api<Boolean> = authed("PUT", "/v1/me/device", JSONObject().put("token", pushToken)) { true }
    fun endSession(id: String): Api<Boolean> = authed("POST", "/v1/sessions/$id/end") { true }

    /** Friend requests. [requestFriend] returns "requested", "accepted" (they had asked us first) or "friends". */
    /** My invite code, its public page and share-ready text. */
    fun createInvite(): Api<MInvite> = authed("POST", "/v1/invites") { o -> val d = o.getJSONObject("data")
        MInvite(d.getString("code"), d.getString("url"), d.getString("text")) }
    /** Claim a friend's code: the two become friends. */
    fun claimInvite(code: String): Api<Boolean> = authed("POST", "/v1/invites/claim", JSONObject().put("code", code.trim().uppercase())) { true }

    fun friends(): Api<MFriends> = authed("GET", "/v1/friends") { o -> val d = o.getJSONObject("data")
        MFriends(peers(d.getJSONArray("friends")), peers(d.getJSONArray("incoming")), peers(d.getJSONArray("outgoing"))) }
    /** The cafe: thirty people to add, a fresh shelf every half hour. */
    fun cafe(): Api<MCafe> = authed("GET", "/v1/cafe") { o ->
        val d = o.getJSONObject("data")
        val a = d.getJSONArray("people")
        MCafe((0 until a.length()).map { i ->
            val x = a.getJSONObject(i)
            MCafePerson(
                x.getString("id"), x.optString("displayName"),
                if (x.isNull("age")) null else x.optInt("age"),
                if (x.isNull("country")) null else x.optString("country"),
                x.optString("profileImage").takeIf { u -> u.isNotBlank() },
                if (x.isNull("bio")) null else x.optString("bio"),
            )
        }, d.optString("nextRotationAt"))
    }
    /** Coffee: an offer to talk, which the other side accepts or declines. */
    fun coffees(): Api<MCoffees> = authed("GET", "/v1/coffee") { o ->
        val d = o.getJSONObject("data")
        fun one(a: JSONArray) = (0 until a.length()).map { i ->
            val x = a.getJSONObject(i)
            MCoffee(x.getString("id"), x.optString("status"), x.optString("at"), peer(x.getJSONObject("peer")))
        }
        MCoffees(one(d.getJSONArray("incoming")), one(d.getJSONArray("outgoing")))
    }
    /** "pending", "accepted" (they had already offered one) — the status the tile shows. */
    fun sendCoffee(id: String): Api<String> = authed("POST", "/v1/coffee/$id") { it.getJSONObject("data").getString("status") }
    fun acceptCoffee(id: String): Api<Boolean> = authed("POST", "/v1/coffee/$id/accept") { true }
    fun declineCoffee(id: String): Api<Boolean> = authed("POST", "/v1/coffee/$id/decline") { true }
    fun requestFriend(id: String): Api<String> = authed("POST", "/v1/friends/$id") { it.getJSONObject("data").getString("status") }
    fun acceptFriend(id: String): Api<String> = authed("POST", "/v1/friends/$id/accept") { it.getJSONObject("data").getString("status") }
    /** Declines an incoming request, cancels my own, or unfriends: one call for all three. */
    fun removeFriend(id: String): Api<Boolean> = authed("DELETE", "/v1/friends/$id") { true }

    /** Declined/cancelled/unfriended; blocks are one call per side. */
    fun block(id: String): Api<Boolean> = authed("POST", "/v1/blocks/$id") { true }
    /** The accounts this one has blocked, with the name and photo the settings page shows. */
    fun blocked(): Api<List<MBlockedUser>> = authed("GET", "/v1/blocks") { o ->
        val a = o.getJSONArray("data")
        (0 until a.length()).map { i -> val x = a.getJSONObject(i)
            MBlockedUser(x.getString("id"), x.optString("displayName"), s(x, "profileImage")) }
    }
    fun unblock(id: String): Api<Boolean> = authed("DELETE", "/v1/blocks/$id") { true }

    // ---- posts (photo feed)
    fun feed(before: String? = null, country: String = "", gender: String = "any", local: Boolean = false): Api<List<MPost>> {
        val q = ArrayList<String>()
        if (before != null) q.add("before=" + java.net.URLEncoder.encode(before, "UTF-8"))
        if (local) q.add("local=1") else if (country.isNotBlank()) q.add("country=" + java.net.URLEncoder.encode(country, "UTF-8"))
        if (gender == "male" || gender == "female") q.add("gender=" + gender)
        val path = "/v1/posts" + if (q.isEmpty()) "" else "?" + q.joinToString("&")
        return authed("GET", path) { o ->
            val a = o.getJSONObject("data").getJSONArray("posts")
            (0 until a.length()).map { i ->
                val x = a.getJSONObject(i)
                MPost(x.getString("id"), x.optJSONObject("owner")?.let { peer(it) }, x.optString("caption"), x.getString("createdAt"), x.getInt("likes"), x.getBoolean("likedByMe"), x.getInt("comments"), x.getBoolean("mine"), x.optString("photoUrl").takeIf { u -> u.isNotBlank() }, x.optString("visibility").ifBlank { "public" }, x.optBoolean("commentsEnabled", true))
            }
        }
    }
    /** One person's own posts, for the profile grid. */
    /** Another person's profile page. Ids come from posts, chats, calls and the blocked list. */
    fun userView(id: String): Api<MUserView> = authed("GET", "/v1/users/" + java.net.URLEncoder.encode(id, "UTF-8")) { o ->
        val d = o.getJSONObject("data"); val u = d.getJSONObject("user")
        MUserView(
            id = u.getString("id"), displayName = u.optString("displayName"), bio = s(u, "bio"),
            country = s(u, "country"), language = s(u, "language"), gender = s(u, "gender"),
            profileImage = s(u, "profileImage"), age = if (u.isNull("age")) null else u.optInt("age"),
            interests = strs(d.optJSONArray("interests")), joinedAt = s(d, "joinedAt"),
            postsCount = d.optInt("postsCount"), friendStatus = d.optString("friendStatus", "none"),
            blockedByMe = d.optBoolean("blockedByMe"),
        )
    }
    /** Privacy switches: who may ask, last seen, country. */
    fun privacy(): Api<MPrivacy> = authed("GET", "/v1/me/privacy") { o ->
        val d = o.getJSONObject("data")
        MPrivacy(d.optString("friendRequestPolicy", "everyone"), d.optBoolean("lastSeenVisible", true), d.optBoolean("countryVisible", true))
    }
    fun savePrivacy(fields: JSONObject): Api<MPrivacy> = authed("PUT", "/v1/me/privacy", fields) { o ->
        val d = o.getJSONObject("data")
        MPrivacy(d.optString("friendRequestPolicy", "everyone"), d.optBoolean("lastSeenVisible", true), d.optBoolean("countryVisible", true))
    }

    /** Report a person from their page: no call session needed. */
    fun reportUser(id: String, category: String): Api<Boolean> =
        authed("POST", "/v1/reports", JSONObject().put("targetUserId", id).put("category", category)) { true }

    fun userPosts(userId: String): Api<List<MPost>> = authed("GET", "/v1/users/" + java.net.URLEncoder.encode(userId, "UTF-8") + "/posts") { o ->
        val a = o.getJSONObject("data").getJSONArray("posts")
        (0 until a.length()).map { i ->
            val x = a.getJSONObject(i)
            MPost(x.getString("id"), x.optJSONObject("owner")?.let { peer(it) }, x.optString("caption"), x.getString("createdAt"), x.getInt("likes"), x.getBoolean("likedByMe"), x.getInt("comments"), x.getBoolean("mine"), x.optString("photoUrl").takeIf { u -> u.isNotBlank() }, x.optString("visibility").ifBlank { "public" }, x.optBoolean("commentsEnabled", true))
        }
    }

    /** Raw image bytes (JPEG/PNG) plus a caption; returns the new post id. */
    fun createPost(image: ByteArray, caption: String, idemKey: String? = null): Api<PostCreated> {
        val cap = java.net.URLEncoder.encode(caption, "UTF-8")
        val h = if (idemKey != null) mapOf("x-caption" to cap, "x-idempotency-key" to idemKey) else mapOf("x-caption" to cap)
        return authedBytes("POST", "/v1/posts", image, "application/octet-stream", h) { o ->
            val d = o.getJSONObject("data")
            PostCreated(d.getString("id"), d.optBoolean("pendingReview", false))
        }
    }
    /** My own posts that are waiting for review, newest first. */
    fun pendingPosts(): Api<List<MPendingPost>> = authed("GET", "/v1/posts/mine/pending") { o ->
        val arr = o.getJSONObject("data").getJSONArray("posts")
        (0 until arr.length()).map { i ->
            val p = arr.getJSONObject(i)
            MPendingPost(p.getString("id"), p.optString("caption"), p.optString("publishesAt").takeIf { it.isNotBlank() && it != "null" })
        }
    }

    /** Photo bytes of a post, or null on 404/network. */
    fun postPhoto(id: String): ByteArray? = postPhotoWithCode(id).second

    /** Downloads a signed photo URL (no auth header: the signature is the permission). */
    fun fetchSigned(path: String): Pair<Int, ByteArray?> {
        val url = if (path.startsWith("http")) path else baseUrl.trimEnd('/') + path
        return try {
            val req = okhttp3.Request.Builder().url(url).get().build()
            http.newCall(req).execute().use { r -> r.code to (if (r.isSuccessful) r.body?.bytes() else null) }
        } catch (t: Throwable) { 0 to null }
    }

    /** Same fetch, but the HTTP code comes back too: a photo that never loads must say why. */
    fun postPhotoWithCode(id: String): Pair<Int, ByteArray?> {
        val t = store.load() ?: return 0 to null
        var r = callRaw("GET", "/v1/posts/$id/photo", null, null, emptyMap(), t.access)
        if (r.first == 401 && refresh(t.access)) r = callRaw("GET", "/v1/posts/$id/photo", null, null, emptyMap(), store.load()!!.access)
        return r.first to (if (r.first == 200) r.second else null)
    }
    fun deletePost(id: String): Api<Boolean> = authed("DELETE", "/v1/posts/$id") { true }

    /** Who sees a post, and whether it takes comments. The owner only; the server enforces that. */
    fun updatePost(id: String, visibility: String? = null, commentsEnabled: Boolean? = null): Api<Boolean> {
        val body = org.json.JSONObject()
        visibility?.let { body.put("visibility", it) }
        commentsEnabled?.let { body.put("commentsEnabled", it) }
        return authed("PATCH", "/v1/posts/$id", body) { true }
    }
    fun likePost(id: String, on: Boolean): Api<Int> = authed(if (on) "POST" else "DELETE", "/v1/posts/$id/like") { it.getJSONObject("data").getInt("likes") }
    /** Like or unlike one comment. Returns the new count and whether I like it now. */
    fun likeComment(postId: String, commentId: String): Api<Pair<Boolean, Int>> =
        authed("POST", "/v1/posts/$postId/comments/$commentId/like", JSONObject()) { o ->
            val d = o.getJSONObject("data"); d.getBoolean("liked") to d.getInt("likes")
        }

    fun comments(id: String): Api<List<MComment>> = authed("GET", "/v1/posts/$id/comments") { o ->
        val a = o.getJSONObject("data").getJSONArray("comments")
        (0 until a.length()).map { i ->
            val x = a.getJSONObject(i)
            MComment(x.optString("id"), x.optJSONObject("author")?.let { peer(it) }, x.getString("text"), x.getString("at"),
                x.optString("parentId").takeIf { it.isNotBlank() && it != "null" }, x.optInt("likes", 0), x.optBoolean("likedByMe", false))
        }
    }
    fun addComment(id: String, text: String, replyTo: String? = null): Api<Boolean> {
        val body = JSONObject().put("text", text)
        if (replyTo != null) body.put("replyTo", replyTo)
        return authed("POST", "/v1/posts/$id/comments", body) { true }
    }
    fun reportPost(id: String, reason: String): Api<Boolean> = authed("POST", "/v1/posts/$id/report", JSONObject().put("reason", reason)) { true }

    // ---- friend-to-friend messaging
    fun chats(): Api<List<MChat>> = authed("GET", "/v1/chats") { o ->
        val a = o.getJSONObject("data").getJSONArray("chats")
        (0 until a.length()).map { i -> val x = a.getJSONObject(i)
            MChat(x.optJSONObject("with")?.let { peer(it) }, x.getString("last"), x.getString("at"), x.optInt("unread", 0),
                x.optBoolean("online", false), s(x, "lastSeenAt"), x.optString("lastKind").ifBlank { "text" }) }
    }
    /** Tell the server I have read this conversation up to [lastId]. */
    fun markChatRead(withId: String, lastId: Long): Api<Boolean> =
        authed("POST", "/v1/chats/$withId/read", JSONObject().put("lastId", lastId)) { true }

    fun thread(withId: String, afterId: Long = 0): Api<MThread> = authed("GET", "/v1/chats/$withId/messages?after=$afterId") { o ->
        val d = o.getJSONObject("data")
        val a = d.getJSONArray("messages")
        MThread(
            (0 until a.length()).map { i ->
                val x = a.getJSONObject(i)
                val q = x.optJSONObject("replyTo")
                MMessage(x.getLong("id"), x.getBoolean("mine"), x.getString("text"), x.getString("at"),
                    x.optString("kind").ifBlank { "text" }, s(x, "gift"), s(x, "mediaUrl"), s(x, "mediaMime"),
                    if (x.isNull("mediaSize")) null else x.optInt("mediaSize"), x.optBoolean("deleted", false),
                    q?.optLong("id"), if (q == null) null else q.optString("text"),
                    q?.optBoolean("mine", false) ?: false, if (q == null) null else q.optString("kind"))
            },
            d.optLong("peerLastReadId", 0),
            d.optBoolean("peerOnline", false),
            s(d, "peerLastSeenAt"),
        )
    }
    fun sendMessage(withId: String, text: String, replyTo: Long? = null): Api<Boolean> {
        val body = JSONObject().put("text", text)
        if (replyTo != null) body.put("replyTo", replyTo)
        return authed("POST", "/v1/chats/$withId/messages", body) { true }
    }

    /** Deletes a message for both sides (the sender, inside the window) or only for me. */
    fun deleteMessage(withId: String, mid: Long, forEveryone: Boolean): Api<Boolean> =
        authed("DELETE", "/v1/chats/$withId/messages/$mid?scope=${if (forEveryone) "all" else "me"}") { true }

    /** Every photo and video exchanged with one person, newest first. */
    fun chatMedia(withId: String): Api<List<MChatMedia>> = authed("GET", "/v1/chats/$withId/media") { o ->
        val a = o.getJSONObject("data").getJSONArray("media")
        (0 until a.length()).map { i ->
            val x = a.getJSONObject(i)
            MChatMedia(x.getLong("id"), x.getBoolean("mine"), x.getString("kind"), s(x, "mime"),
                x.optInt("size", 0), x.getString("at"), x.getString("url"))
        }
    }

    /** The calls between me and one friend, newest first: the call history inside the conversation. */
    fun chatCalls(withId: String): Api<List<MCallLog>> = authed("GET", "/v1/chats/$withId/calls") { o ->
        val a = o.getJSONObject("data").getJSONArray("calls")
        (0 until a.length()).map { i ->
            val x = a.getJSONObject(i)
            MCallLog(x.getString("id"), x.getBoolean("mine"), x.getString("status"), x.getString("at"), x.optInt("durationSeconds", 0))
        }
    }

    /**
     * A photo or a short video in the conversation: raw bytes, caption in a header, exactly like a post photo.
     * The server reads the real format from the bytes, so the content type here is only a container.
     * Returns the new message id.
     */
    fun sendAttachment(withId: String, media: ByteArray, caption: String): Api<Long> {
        val h = mapOf("x-caption" to java.net.URLEncoder.encode(caption.take(500), "UTF-8"))
        return authedBytes("POST", "/v1/chats/$withId/attachment", media, "application/octet-stream", h) { o ->
            o.getJSONObject("data").getLong("id")
        }
    }

    /** Sends a gift inside the conversation. The price comes off the balance server-side; returns the new balance. */
    fun sendChatGift(withId: String, gift: String): Api<Int> =
        authed("POST", "/v1/chats/$withId/gift", JSONObject().put("gift", gift)) { it.getJSONObject("data").getInt("coins") }

    /** Rings a friend. Err("busy") when either side is already in a call, Err("too_soon") on a repeat. */
    fun inviteCall(toId: String): Api<MCall> =
        authed("POST", "/v1/calls/invite", JSONObject().put("toId", toId)) { call(it.getJSONObject("data")) }
    fun acceptCall(id: String): Api<MCall> = authed("POST", "/v1/calls/$id/accept") { call(it.getJSONObject("data")) }
    fun declineCall(id: String): Api<Boolean> = authed("POST", "/v1/calls/$id/decline") { true }
    fun cancelCall(id: String): Api<Boolean> = authed("POST", "/v1/calls/$id/cancel") { true }
    /** Hang up a call that is already up. The socket does this too; this path survives a dead socket. */
    fun endCall(id: String): Api<Boolean> = authed("POST", "/v1/calls/$id/end") { true }
    /** One call by id, for an app that a notification opened. */
    fun callInfo(id: String): Api<MCall> = authed("GET", "/v1/calls/$id") { call(it.getJSONObject("data")) }
    /** The ring reached this phone. Sent before anything is drawn, so the server can tell arrival from display. */
    fun callSeen(id: String): Api<Boolean> = authed("POST", "/v1/calls/$id/seen") { true }
    /** The ring arrived and the phone cannot draw it: the reason is the diagnosis. */
    fun callBlocked(id: String, reason: String): Api<Boolean> = authed("POST", "/v1/calls/$id/blocked", JSONObject().put("reason", reason)) { true }

    /** Absolute URL for a server path such as a signed media link, so the system player can open it. */
    fun absoluteUrl(path: String): String = if (path.startsWith("http")) path else baseUrl.trimEnd('/') + path

    /** On-device diagnostics (crash traces, lifecycle events). Best effort; the app never depends on it. */
    fun report(kind: String, appVersion: String, androidSdk: Int, trace: String): Api<Boolean> =
        authed("POST", "/v1/crash-report", JSONObject().put("kind", kind).put("appVersion", appVersion).put("androidSdk", androidSdk).put("trace", trace.take(19000))) { true }

    private fun s(o: JSONObject, k: String) = if (o.isNull(k)) null else o.getString(k)
    private fun profile(o: JSONObject) = MProfile(o.getString("id"), o.getString("displayName"), s(o, "bio"), s(o, "country"), s(o, "language"), s(o, "gender"),
        o.optBoolean("genderVisible"), if (o.isNull("birthYear")) null else o.getInt("birthYear"), s(o, "profileImage"),
        o.optJSONObject("preferences")?.let { p -> MPrefs(s(p, "preferredCountry"), s(p, "preferredLanguage"), p.getString("preferredGender"), strs(p.optJSONArray("interests"))) },
        o.optInt("coins", 50), s(o, "lastCoinClaim"))
    private fun coinsInfo(o: JSONObject): MCoins {
        val prices = o.optJSONObject("giftPrices")?.let { p -> p.keys().asSequence().associateWith { k -> p.getInt(k) } } ?: emptyMap()
        return MCoins(o.getInt("coins"), s(o, "claimAvailableAt"), o.optInt("dailyAmount", 25), prices)
    }
    private fun strs(a: JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { a.getString(it) }
    private fun call(o: JSONObject) = MCall(o.getString("id"), o.getString("status"), o.optBoolean("mine"),
        peer(o.getJSONObject("peer")), o.optString("expiresAt"))
    private fun peer(o: JSONObject) = MPeer(o.getString("id"), o.getString("displayName"), s(o, "bio"), s(o, "country"), s(o, "language"), s(o, "gender"), s(o, "profileImage"))
    private fun peers(a: JSONArray) = (0 until a.length()).map { peer(a.getJSONObject(it)) }
    private fun session(o: JSONObject): MSession { val p = o.getJSONObject("peer")
        return MSession(o.getString("id"), o.getString("status"), peer(p)) }
}

/** Expiry of a JWT in epoch ms, or 0 when it cannot be read (then the caller treats it as expired). */
fun jwtExpiresAtMs(jwt: String): Long = try {
    val payload = jwt.split('.')[1]
    val json = String(java.util.Base64.getUrlDecoder().decode(payload))
    JSONObject(json).getLong("exp") * 1000
} catch (e: Exception) { 0L }

/** https://host -> wss://host/ws ; http://lan:port -> ws://lan:port/ws */
fun merhabaSignalingUrl(apiBase: String): String =
    apiBase.trimEnd('/').replaceFirst("https://", "wss://").replaceFirst("http://", "ws://") + "/ws"
