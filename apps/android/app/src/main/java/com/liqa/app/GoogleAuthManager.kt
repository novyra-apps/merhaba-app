package com.liqa.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes

/**
 * Google-only sign-in. Produces a Google ID token the backend verifies.
 * Needs a real OAuth 2.0 web client ID in BuildConfig.GOOGLE_WEB_CLIENT_ID.
 */
class GoogleAuthManager(private val context: Context) {

    val isConfigured: Boolean
        get() = BuildConfig.GOOGLE_WEB_CLIENT_ID != "PLACEHOLDER_CLIENT_ID"

    fun signInIntent(): Intent {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(BuildConfig.GOOGLE_WEB_CLIENT_ID)
            .requestEmail()
            .requestProfile()
            .build()
        return GoogleSignIn.getClient(context, gso).signInIntent
    }

    data class GoogleProfile(val idToken: String, val name: String, val email: String)

    fun handleSignInResult(data: Intent?): Result<GoogleProfile> {
        return try {
            val task = GoogleSignIn.getSignedInAccountFromIntent(data)
            val account: GoogleSignInAccount = task.getResult(ApiException::class.java)
            val token = account.idToken
                ?: return Result.failure(IllegalStateException("no_id_token"))
            Result.success(
                GoogleProfile(
                    idToken = token,
                    name = account.displayName ?: "",
                    email = account.email ?: ""
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Short diagnostic for sign-in failures, e.g. "code 10 (DEVELOPER_ERROR)". */
    fun describeError(e: Throwable): String {
        return if (e is ApiException) {
            "code " + e.statusCode + " (" + CommonStatusCodes.getStatusCodeString(e.statusCode) + ")"
        } else {
            e.javaClass.simpleName + ": " + (e.message ?: "?")
        }
    }

    fun signOut(activity: Activity, onDone: () -> Unit) {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN).build()
        GoogleSignIn.getClient(activity, gso).signOut().addOnCompleteListener { onDone() }
    }
}
