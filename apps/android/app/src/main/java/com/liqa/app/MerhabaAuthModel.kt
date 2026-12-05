package com.liqa.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.util.concurrent.Executor

sealed class MState {
    object SignedOut : MState()
    object Busy : MState()
    data class NeedsProfile(val profile: MProfile) : MState()
    data class Ready(val profile: MProfile) : MState()
}

/** Arabic text for the server's error codes. Unknown codes get a generic message. */
fun mMessage(code: String) = when (code) {
    "network" -> "ما في اتصال بالسيرفر. جرّب مرة ثانية."
    "age_declaration_required" -> "لازم تأكد إنك 18 سنة أو أكثر."
    "invalid_token" -> "تعذّر تسجيل الدخول بحساب Google."
    "account_suspended", "account_banned" -> "هذا الحساب موقوف."
    "under_age" -> "لازم يكون عمرك 18 سنة أو أكثر."
    "invalid_request" -> "في معلومة غير صحيحة. راجع الحقول."
    "signed_out" -> "انتهت الجلسة. سجّل دخول من جديد."
    else -> "صار خطأ. جرّب مرة ثانية."
}

/** State holder for sign-in and profile. Network work runs on [io]; results are written back to Compose state. */
class MerhabaAuthModel(private val api: MerhabaApi, private val io: Executor) {
    var state by mutableStateOf<MState>(if (api.signedIn) MState.Busy else MState.SignedOut); private set
    var error by mutableStateOf<String?>(null); private set

    private fun landing(p: MProfile) = if (p.complete) MState.Ready(p) else MState.NeedsProfile(p)

    /** Called at launch: restores a saved session. */
    fun restore() { if (!api.signedIn) { state = MState.SignedOut; return }
        io.execute { when (val r = api.me()) {
            is Api.Ok -> state = landing(r.value)
            is Api.Err -> { if (r.error == "signed_out") state = MState.SignedOut else { error = mMessage(r.error); state = MState.SignedOut } }
        } } }

    fun googleSignIn(idToken: String, age18: Boolean) {
        if (!age18) { error = mMessage("age_declaration_required"); return }   // never even call the server without it
        error = null; state = MState.Busy
        io.execute {
            when (val r = api.signInWithGoogle(idToken, age18)) {
                is Api.Err -> { error = mMessage(r.error); state = MState.SignedOut }
                is Api.Ok -> when (val m = api.me()) {
                    is Api.Ok -> state = landing(m.value)
                    is Api.Err -> { error = mMessage(m.error); state = MState.SignedOut }
                }
            }
        }
    }

    fun googleFailed() { error = "تعذّر تسجيل الدخول بحساب Google."; state = MState.SignedOut }

    fun saveProfile(fields: JSONObject, prefs: JSONObject? = null) {
        error = null
        io.execute {
            when (val r = api.saveMe(fields)) {
                is Api.Err -> error = mMessage(r.error)
                is Api.Ok -> { if (prefs != null) api.savePrefs(prefs); state = landing(r.value) }
            }
        }
    }

    fun signOut() { io.execute { api.signOut(); state = MState.SignedOut } }
    fun deleteAccount() { io.execute { when (val r = api.deleteMe()) { is Api.Ok -> state = MState.SignedOut; is Api.Err -> error = mMessage(r.error) } } }
}
