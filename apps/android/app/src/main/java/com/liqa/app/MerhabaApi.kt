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
data class MProfile(
    val id: String, val displayName: String, val bio: String?, val country: String?, val language: String?,
    val gender: String?, val genderVisible: Boolean, val birthYear: Int?, val profileImage: String?, val prefs: MPrefs?,
) {
    /** A profile is ready for matching once it has a name, country, language and gender. */
    val complete get() = displayName.isNotBlank() && country != null && language != null && gender != null
}
data class MPeer(val id: String, val displayName: String, val bio: String?, val country: String?, val language: String?, val gender: String?, val profileImage: String?)
data class MSession(val id: String, val status: String, val peer: MPeer)
data class MSignIn(val isNewUser: Boolean)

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
        return if (r.code in 200..299 && o.optBoolean("ok")) Api.Ok(parse(o)) else Api.Err(r.code, o.optJSONObject("error")?.optString("code") ?: "error")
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
        val res = result(r) { o -> val d = o.getJSONObject("data"); store.save(MTokens(d.getString("accessToken"), d.getString("refreshToken"))); MSignIn(d.optBoolean("isNewUser")) }
        return res
    }

    fun signOut() {
        val t = store.load()
        store.save(null)
        if (t != null) call("POST", "/v1/auth/logout", JSONObject().put("refreshToken", t.refresh), null)
    }

    fun me(): Api<MProfile> = authed("GET", "/v1/me") { profile(it.getJSONObject("data")) }
    /** [fields] holds only changed fields: displayName, bio, country, language, gender, genderVisible, birthYear, profileImage. */
    fun saveMe(fields: JSONObject): Api<MProfile> = authed("PATCH", "/v1/me", fields) { profile(it.getJSONObject("data")) }
    fun savePrefs(fields: JSONObject): Api<Boolean> = authed("PUT", "/v1/me/preferences", fields) { true }
    fun deleteMe(): Api<Boolean> = authed("DELETE", "/v1/me") { store.save(null); true }
    fun currentSession(): Api<MSession?> = authed("GET", "/v1/sessions/current") { o -> o.optJSONObject("data")?.let { session(it) } }
    fun endSession(id: String): Api<Boolean> = authed("POST", "/v1/sessions/$id/end") { true }

    private fun s(o: JSONObject, k: String) = if (o.isNull(k)) null else o.getString(k)
    private fun profile(o: JSONObject) = MProfile(o.getString("id"), o.getString("displayName"), s(o, "bio"), s(o, "country"), s(o, "language"), s(o, "gender"),
        o.optBoolean("genderVisible"), if (o.isNull("birthYear")) null else o.getInt("birthYear"), s(o, "profileImage"),
        o.optJSONObject("preferences")?.let { p -> MPrefs(s(p, "preferredCountry"), s(p, "preferredLanguage"), p.getString("preferredGender"), strs(p.optJSONArray("interests"))) })
    private fun strs(a: JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { a.getString(it) }
    private fun session(o: JSONObject): MSession { val p = o.getJSONObject("peer")
        return MSession(o.getString("id"), o.getString("status"), MPeer(p.getString("id"), p.getString("displayName"), s(p, "bio"), s(p, "country"), s(p, "language"), s(p, "gender"), s(p, "profileImage"))) }
}
