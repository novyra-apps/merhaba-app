package com.liqa.app

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.Text
import com.liqa.app.ui.MerhabaOnboardingFlow
import com.liqa.app.ui.MerhabaAppealScreen
import com.liqa.app.ui.MerhabaConsentScreen
import com.liqa.app.ui.MerhabaSplashScreen
import com.liqa.app.ui.MerhabaSignInScreen
import java.util.concurrent.Executors
import kotlinx.coroutines.launch

/** Tokens in app-private SharedPreferences. Never logged, never sent anywhere except the Merhaba server. */
class PrefsTokenStore(context: Context) : MTokenStore {
    private val p = context.getSharedPreferences("merhaba_auth", Context.MODE_PRIVATE)
    override fun load(): MTokens? { val a = p.getString("a", null); val r = p.getString("r", null); return if (a != null && r != null) MTokens(a, r) else null }
    override fun save(t: MTokens?) { p.edit().apply { if (t == null) clear() else { putString("a", t.access); putString("r", t.refresh) } }.apply() }
}

/** One MerhabaApi for the whole process: refresh tokens rotate, so two clients on the same storage would trip reuse detection. */
object MerhabaSession {
    @Volatile private var api: MerhabaApi? = null

    /** How the client is built. A test swaps this to make the first attempt fail. */
    internal var build: (String, MTokenStore) -> MerhabaApi? = { url, store -> MerhabaApi(url, store) }

    fun api(context: Context): MerhabaApi? {
        if (BuildConfig.MERHABA_API_URL.isEmpty()) return null
        api?.let { return it }
        return synchronized(this) {
            api ?: run {
                // A failure here is never kept: the next call builds again. One bad moment at
                // launch must not leave the whole session without a server.
                val made = try {
                    build(BuildConfig.MERHABA_API_URL, PrefsTokenStore(context.applicationContext))
                } catch (t: Throwable) {
                    CrashGuard.mark("api_init_fail_" + t.javaClass.simpleName + ":" + (t.message ?: "").take(120))
                    null
                }
                if (made != null) api = made
                made
            }
        }
    }

    /** Tests only: forget the client so the next call builds it again. */
    internal fun resetForTest() { api = null }
}

/** Sign-in and profile flow against the Merhaba server. Used only when BuildConfig.MERHABA_API_URL is set. */
@Composable
fun MerhabaRoot(home: @Composable (MProfile, MerhabaAuthModel) -> Unit) {
    val ctx = LocalContext.current
    CrashGuard.crumb(ctx, "consent_check")
    val sessionApi = remember { MerhabaSession.api(ctx) }
    val model = remember {
        sessionApi?.let { a -> MerhabaAuthModel(a, Executors.newSingleThreadExecutor()).also { it.start() } }
    }
    if (model == null) {
        // No client at all: show the plain sign-in screen instead of crashing on a null.
        CrashGuard.crumb(ctx, "api_unavailable")
        MerhabaSignInScreen(false, "تعذّر تجهيز الاتصال بالخادم. أعد فتح التطبيق.") { }
        return
    }
    CrashGuard.crumb(ctx, "auth_start")
    CrashGuard.crumb(ctx, "gms_" + runCatching { ctx.packageManager.getPackageInfo("com.google.android.gms", 0).versionName }.getOrNull())
    CrashGuard.crumb(ctx, "google_client_build")
    val google = remember { GoogleAuthManager(ctx) }
    CrashGuard.crumb(ctx, "google_client_ready")
    CrashGuard.crumb(ctx, "post_client_ready")
    val prefs = remember { ctx.getSharedPreferences("merhaba_onboarding", Context.MODE_PRIVATE) }
    var consented by remember { mutableStateOf(prefs.getBoolean("consent_v1", false)) }
    var booted by remember { mutableStateOf(false) }
    var age by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // Push registration used to run at boot. It now waits for a signed-in session, so nothing
    // Firebase-related runs on the way to the first screen.
    LaunchedEffect(model.state) {
        val st0 = model.state
        if (st0 == MState.SignedOut || st0 == MState.Busy || st0 == MState.Offline) return@LaunchedEffect
        if (!Push.configured()) return@LaunchedEffect
        CrashGuard.crumb(ctx, "push_register_begin")
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try { MerhabaSession.api(ctx)?.let { Push.register(ctx, it) } } catch (t: Throwable) {
                CrashGuard.mark("push_register_fail_" + t.javaClass.simpleName)
            }
        }
        CrashGuard.crumb(ctx, "push_register_done")
    }
    // Onboarding is finished: the next new account starts at step zero.
    LaunchedEffect(model.state) { if (model.state is MState.Ready) prefs.edit().putInt("onboarding_step", 0).apply() }
    var splashMin by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(4500); splashMin = true }   // brand animation plays while the session check runs
    LaunchedEffect(model.state, splashMin) { if (model.state != MState.Busy && splashMin) booted = true }
    val st = model.state
    if (!booted || st == MState.Offline) { MerhabaSplashScreen(st == MState.Offline) { booted = false; model.start() }; return }
    when (val s = st) {
        MState.SignedOut, MState.Busy, MState.Offline -> if (!consented) MerhabaConsentScreen {
            // Consent only. The notification permission is asked once, after sign-in and onboarding,
            // by the signed-in screen: asking before the user knows what the app does is what made
            // people refuse it for good.
            prefs.edit().putBoolean("consent_v1", true).apply(); consented = true
        } else MerhabaSignInScreen(s == MState.Busy, model.error) { a ->
            if (!google.isConfigured) model.googleFailed() else {
                age = a
                if (!a) model.googleSignIn("", false) else scope.launch {
                    CrashGuard.mark("google_signin_tap")
                    val res = google.signIn(ctx)
                    CrashGuard.mark(if (res.isSuccess) "google_signin_ok" else "google_signin_err")
                    res.fold({ p -> model.googleSignIn(p.idToken, age) }, { t -> model.googleFailed(google.describeError(t)) })
                }
            }
        }
        is MState.NeedsProfile -> MerhabaOnboardingFlow(
            s.profile, model.error,
            startStep = prefs.getInt("onboarding_step", 0),
            onProgress = { fields, prefsJson, next ->
                // Each step is saved as soon as it is valid; the step number is kept on the phone so a
                // restart lands on the same step instead of starting over.
                model.savePartial(fields)
                if (prefsJson != null) model.savePartialPrefs(prefsJson)
                prefs.edit().putInt("onboarding_step", next).apply()
            },
            onDone = { fields, p -> model.saveProfile(fields, p) },
            onSignOut = { prefs.edit().putInt("onboarding_step", 0).apply(); model.signOut() },
        )
        is MState.Restricted -> MerhabaAppealScreen(s, model.error, { id, why -> model.appeal(id, why) }, { model.leaveRestricted() })
        is MState.Ready -> home(s.profile, model)
    }
}
