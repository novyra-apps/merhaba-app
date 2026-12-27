package com.liqa.app

import android.app.Activity
import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential

/**
 * Google-only sign-in through Credential Manager, which is the current Android API for it.
 * The legacy GoogleSignIn client is kept only for sign-out; the sign-in path that killed the
 * process on Android 17 no longer runs.
 */
class GoogleAuthManager(private val context: Context) {

    val isConfigured: Boolean
        get() = BuildConfig.GOOGLE_WEB_CLIENT_ID != "PLACEHOLDER_CLIENT_ID"

    data class GoogleProfile(val idToken: String, val name: String, val email: String)

    /** Must be called with an Activity context (it shows UI). Never throws: Errors included. */
    suspend fun signIn(activityContext: Context): Result<GoogleProfile> {
        CrashGuard.mark("cred_manager_create")
        return try {
            val cm = CredentialManager.create(activityContext)
            val option = GetGoogleIdOption.Builder()
                .setServerClientId(BuildConfig.GOOGLE_WEB_CLIENT_ID)
                .setFilterByAuthorizedAccounts(false)
                .setAutoSelectEnabled(false)
                .build()
            CrashGuard.mark("cred_request_build")
            val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
            CrashGuard.mark("cred_request_ready")
            CrashGuard.mark("cred_call_begin")
            val response = cm.getCredential(request = request, context = activityContext)
            CrashGuard.mark("cred_call_returned")
            val cred = response.credential
            if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val g = GoogleIdTokenCredential.createFrom(cred.data)
                Result.success(GoogleProfile(g.idToken, g.displayName ?: "", g.id ?: ""))
            } else {
                CrashGuard.mark("cred_unexpected_" + cred.type.take(40))
                Result.failure(IllegalStateException("credential_type"))
            }
        } catch (t: Throwable) {
            // Catch Throwable, not Exception: a missing class or method arrives as an Error.
            CrashGuard.mark("cred_fail_" + t.javaClass.simpleName + "_" + (t.message ?: "").take(60))
            Result.failure(t)
        }
    }

    /** Short, user-facing reason for a failed sign-in. */
    fun describeError(t: Throwable): String = when (t) {
        is GetCredentialCancellationException -> "أُلغيت عملية الدخول."
        is NoCredentialException -> "لا يوجد حساب Google على هذا الجهاز. أضف حساباً من إعدادات الجهاز وجرّب."
        else -> t.javaClass.simpleName + ": " + (t.message ?: "?")
    }

    // ---- legacy GoogleSignIn entry points, kept only so the old Liqa screens still compile.
    // The Merhaba flow no longer uses them: Credential Manager above replaced them.
    @Deprecated("Use signIn()")
    fun signInIntent(): android.content.Intent {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(BuildConfig.GOOGLE_WEB_CLIENT_ID)
            .requestEmail()
            .requestProfile()
            .build()
        return GoogleSignIn.getClient(context, gso).signInIntent
    }

    @Deprecated("Use signIn()")
    fun handleSignInResult(data: android.content.Intent?): Result<GoogleProfile> {
        return try {
            val task = GoogleSignIn.getSignedInAccountFromIntent(data)
            val account = task.getResult(com.google.android.gms.common.api.ApiException::class.java)
            val token = account.idToken ?: return Result.failure(IllegalStateException("no_id_token"))
            Result.success(GoogleProfile(token, account.displayName ?: "", account.email ?: ""))
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    fun signOut(activity: Activity, onDone: () -> Unit) {
        try {
            val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN).build()
            GoogleSignIn.getClient(activity, gso).signOut().addOnCompleteListener { onDone() }
        } catch (t: Throwable) {
            CrashGuard.mark("signout_fail_" + t.javaClass.simpleName)
            onDone()
        }
    }
}
