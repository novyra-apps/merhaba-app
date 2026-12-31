package com.liqa.app

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.util.concurrent.Executor

sealed class MState {
    object SignedOut : MState()
    object Busy : MState()
    /** The server did not answer /v1/health at launch. */
    object Offline : MState()
    /** Sign-in refused: suspended or banned. The appeal screen uses the short token the server returned. */
    data class Restricted(val sanctions: List<MSanction>, val sent: Boolean = false) : MState()
    data class NeedsProfile(val profile: MProfile) : MState()
    data class Ready(val profile: MProfile) : MState()
}

/** Arabic text for the server's error codes. Unknown codes get a generic message. */
fun mMessage(code: String) = when (code) {
    "network" -> "ما في اتصال بالسيرفر. جرّب مرة ثانية."
    "age_declaration_required" -> "لازم تأكد إنك 18 سنة أو أكثر."
    "invalid_token" -> "تعذّر تسجيل الدخول بحساب Google."
    "account_suspended", "account_banned" -> "هذا الحساب موقوف."
    "appeal_pending" -> "اعتراضك قيد المراجعة."
    "under_age" -> "لازم يكون عمرك 18 سنة أو أكثر."
    "invalid_request" -> "في معلومة غير صحيحة. راجع الحقول."
    "signed_out" -> "انتهت الجلسة. سجّل دخول من جديد."
    else -> "صار خطأ. جرّب مرة ثانية."
}

/** State holder for sign-in and profile. Network work runs on [io]; results are written back to Compose state. */
class MerhabaAuthModel(private val api: MerhabaApi, private val io: Executor) {
    var state by mutableStateOf<MState>(if (api.signedIn) MState.Busy else MState.SignedOut); private set
    var error by mutableStateOf<String?>(null); private set
    /** Shown on the sign-in screen after a deliberate sign-out or deletion. Not an error. */
    var notice by mutableStateOf<String?>(null); private set

    private val mainHandler = Handler(Looper.getMainLooper())

    private fun onMain(action: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            action()
        } else {
            mainHandler.post(action)
        }
    }

    private fun landing(p: MProfile) = if (p.complete) MState.Ready(p) else MState.NeedsProfile(p)

    /** Runs body on io; an uncaught throw becomes a state error instead of killing the app. */
    private fun safe(where: String, body: () -> Unit) {
        io.execute {
            CrashGuard.mark("auth_" + where + "_begin")
            try {
                body()
                CrashGuard.mark("auth_" + where + "_done")
            } catch (t: Throwable) {
                CrashGuard.mark("auth_" + where + "_fail_" + t.javaClass.simpleName)
                Diag.send("event", "auth_throw:" + where + ":" + t.javaClass.simpleName + ":" + (t.message ?: "").take(100))
                onMain {
                    error = "صار خطأ غير متوقع. جرّب مرة ثانية."
                    if (state == MState.Busy) state = MState.SignedOut
                }
            }
        }
    }

    fun start() {
        onMain { state = MState.Busy }
        safe("start") {
            CrashGuard.mark("auth_health_begin")
            val up = api.health()
            CrashGuard.mark("auth_health_" + if (up) "ok" else "down")
            if (!up) {
                onMain { state = MState.Offline }
            } else {
                CrashGuard.mark("auth_restore_call_begin")
                restore()
            }
        }
    }

    fun saveInterests(list: List<String>) {
        safe("interests") {
            val clean = list.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(10)
            when (val r = api.savePrefs(JSONObject().put("interests", org.json.JSONArray(clean)))) {
                is Api.Err -> onMain { error = mMessage(r.error) }
                is Api.Ok -> (api.me() as? Api.Ok)?.let { res -> onMain { state = landing(res.value) } }
            }
        }
    }

    /** Called at launch: restores a saved session. */
    fun restore() {
        if (!api.signedIn) {
            onMain { state = MState.SignedOut }
            return
        }
        safe("restore") {
            when (val r = api.me()) {
                is Api.Ok -> onMain { state = landing(r.value) }
                is Api.Err -> onMain {
                    if (r.error == "signed_out") state = MState.SignedOut else { error = mMessage(r.error); state = MState.SignedOut }
                }
            }
        }
    }

    fun googleSignIn(idToken: String, age18: Boolean) {
        if (!age18) {
            onMain { error = mMessage("age_declaration_required") }
            return
        }
        onMain { error = null; state = MState.Busy }
        safe("google") {
            when (val r = api.signInWithGoogle(idToken, age18)) {
                is Api.Err -> onMain {
                    if ((r.error == "account_suspended" || r.error == "account_banned") && api.appealToken != null) {
                        val list = (api.sanctions() as? Api.Ok)?.value?.filter { it.status == "active" } ?: emptyList()
                        error = mMessage(r.error); state = MState.Restricted(list)
                    } else { error = mMessage(r.error); state = MState.SignedOut }
                }
                is Api.Ok -> when (val m = api.me()) {
                    is Api.Ok -> onMain { state = landing(m.value) }
                    is Api.Err -> onMain { error = mMessage(m.error); state = MState.SignedOut }
                }
            }
        }
    }

    fun appeal(sanctionId: String, reason: String) {
        val cur = state as? MState.Restricted ?: return
        if (reason.isBlank()) {
            onMain { error = "اكتب سبب الاعتراض." }
            return
        }
        onMain { error = null }
        safe("appeal") {
            when (val r = api.appeal(sanctionId, reason.trim())) {
                is Api.Ok -> onMain { state = cur.copy(sent = true) }
                is Api.Err -> onMain { error = if (r.error == "appeal_pending") "اعتراضك قيد المراجعة." else mMessage(r.error) }
            }
        }
    }

    fun leaveRestricted() {
        onMain { error = null; state = MState.SignedOut }
    }

    fun googleFailed(reason: String? = null) {
        onMain {
            error = "تعذّر تسجيل الدخول بحساب Google." + (reason?.let { "\n$it" } ?: "")
            state = MState.SignedOut
        }
    }

    fun saveProfile(fields: JSONObject, prefs: JSONObject? = null) {
        onMain { error = null }
        safe("save") {
            when (val r = api.saveMe(fields)) {
                is Api.Err -> onMain { error = mMessage(r.error) }
                is Api.Ok -> {
                    if (prefs != null) api.savePrefs(prefs)
                    onMain { state = landing(r.value) }
                }
            }
        }
    }

    fun signOut() {
        safe("signout") {
            api.signOut()
            onMain { state = MState.SignedOut }
        }
    }

    /** Uploads a chosen photo, then reloads the profile so every screen shows the new one. */
    fun uploadAvatar(image: ByteArray) {
        safe("avatar") {
            when (val r = api.uploadAvatar(image)) {
                is Api.Ok -> onMain { state = state }        // recompose with the new profileImage
                is Api.Err -> onMain { error = mMessage(r.error) }
            }
        }
    }

    fun deleteAccount() {
        safe("delete") {
            when (val r = api.deleteMe()) {
                is Api.Ok -> onMain {
                    notice = "حُذف حسابك. عندك 14 يوماً ترجع إذا سجّلت الدخول بجوجل بنفس الحساب، وبعدها تُمسح بياناتك نهائياً."
                    state = MState.SignedOut
                }
                is Api.Err -> onMain { error = mMessage(r.error) }
            }
        }
    }
}
