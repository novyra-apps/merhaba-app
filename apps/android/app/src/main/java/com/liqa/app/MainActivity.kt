package com.liqa.app

import android.os.Bundle
import android.content.Context
import android.content.res.Configuration
import java.util.Locale
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Share
import com.liqa.app.ui.MerhabaPrimary
import com.liqa.app.ui.MerhabaGold
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.liqa.app.ui.CallScreen
import com.liqa.app.ui.HomeScreen
import com.liqa.app.ui.LiqaTheme
import com.liqa.app.ui.OnboardingScreen
import com.liqa.app.ui.ProfileSetupScreen
import com.liqa.app.ui.CoinsScreen
import com.liqa.app.ui.NotificationsScreen
import com.liqa.app.ui.PhotoFilterScreen
import com.liqa.app.ui.ProfileScreen
import com.liqa.app.ui.ThreadScreen
import com.liqa.app.ui.SearchingScreen
import com.liqa.app.ui.SettingsScreen

class MainActivity : ComponentActivity() {

    /**
     * Arabic is the app's own language and the default resources are Arabic. A phone set to any
     * other language gets English rather than Arabic, which is what the resource fallback would give.
     */
    override fun attachBaseContext(newBase: Context) {
        val lang = newBase.resources.configuration.locales[0].language
        if (lang == "ar" || lang == "en") { super.attachBaseContext(newBase); return }
        val cfg = Configuration(newBase.resources.configuration)
        cfg.setLocale(Locale.ENGLISH)
        super.attachBaseContext(newBase.createConfigurationContext(cfg))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashGuard.install(this)
        CrashGuard.crumb(this, "app_start")
        Diag.init(this)
        CrashGuard.crumb(this, "boot_diag")
        CrashGuard.peek(this)?.let { Diag.uploadCrash(it) }
        // Record why the previous run died, off the main thread: the exit history and its
        // trace stream are slow (an ANR trace is megabytes), and doing that inline here is
        // what made the run after a bad exit hang at boot too.
        CrashGuard.lastAbnormalExitAsync(this) { line ->
            line?.lineSequence()?.firstOrNull()?.let { CrashGuard.crumb(applicationContext, "prev_exit:" + it.take(80)) }
        }
        Diag.event("app_start")
        NoticePoll.schedule(this)
        CrashGuard.crumb(this, "boot_ui")
        // Watchdog: if the UI thread stalls, the stall lands on disk before the system kills us,
        // which is the difference between "it died somewhere" and a stack to read.
        Thread {
            val h = android.os.Handler(android.os.Looper.getMainLooper())
            while (true) {
                try { Thread.sleep(1000) } catch (_: InterruptedException) { return@Thread }
                val posted = android.os.SystemClock.uptimeMillis()
                h.post {
                    val lag = android.os.SystemClock.uptimeMillis() - posted
                    if (lag > 1500) CrashGuard.mark("main_lag_" + lag)
                }
            }
        }.apply { isDaemon = true; name = "main-watchdog" }.start()
        setContent {
            val appCtx = LocalContext.current
            CrashGuard.crumb(appCtx, "boot_compose")
            // peek, not take: a dismissed dialog must not throw the only trace away. It stays until the
            // user actually sends it, and a compact button on the shell keeps it reachable.
            val crash = remember { mutableStateOf<String?>(null) }
            // Built off the main thread, after the first frame, so the dialog never delays boot.
            LaunchedEffect(Unit) {
                val built = withContext(Dispatchers.IO) {
                    try {
                        // The crumbs are always read (and cleared) so the next report starts clean, but
                        // they only ever accompany a real crash: on their own they are just steps of a
                        // run the system ended in the background.
                        CrashGuard.crashReport(
                            CrashGuard.peek(appCtx),
                            CrashGuard.lastAbnormalExit(appCtx),
                            CrashGuard.takeCrumbs(appCtx),
                        )
                    } catch (t: Throwable) { null }
                }
                if (built != null) {
                    // One dialog per crash: the same trace must not greet him on every launch.
                    // And a trace older than a day is history, not news.
                    val fp = Integer.toHexString(built.hashCode())
                    val prefs = appCtx.getSharedPreferences("crash_guard", android.content.Context.MODE_PRIVATE)
                    val newest = Regex("1\\d{12}").findAll(built).mapNotNull { it.value.toLongOrNull() }.maxOrNull() ?: 0L
                    val fresh = newest == 0L || System.currentTimeMillis() - newest < 24L * 3600 * 1000
                    if (fresh && prefs.getString("dialog_fp", null) != fp) {
                        prefs.edit().putString("dialog_fp", fp).apply()
                        crash.value = built
                    }
                }
                CrashGuard.crumb(appCtx, "first_frame")
            }
            crash.value?.let { trace ->
                AlertDialog(
                    onDismissRequest = { /* stays until he picks a button: this build exists to get the reason */ },
                    confirmButton = {
                        TextButton(onClick = {
                            val info = "app ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · Android ${android.os.Build.VERSION.RELEASE} (SDK ${android.os.Build.VERSION.SDK_INT}) · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}"
                            val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                                .putExtra(android.content.Intent.EXTRA_TEXT, info + "\n\n" + trace)
                            appCtx.startActivity(android.content.Intent.createChooser(send, Str.s(R.string.mainactivity_001)))
                            CrashGuard.clear(appCtx); crash.value = null
                        }) { Text(Str.s(R.string.mainactivity_002)) }
                    },
                    dismissButton = { TextButton(onClick = { crash.value = null }) { Text(Str.s(R.string.mainactivity_003)) } },
                    title = { Text(Str.s(R.string.mainactivity_004)) },
                    text = {
                        SelectionContainer {
                            Text(
                                "app ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · Android ${android.os.Build.VERSION.RELEASE} (SDK ${android.os.Build.VERSION.SDK_INT}) · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}\n\n" + trace,
                                fontSize = 10.sp,
                                modifier = Modifier.verticalScroll(rememberScrollState()),
                            )
                        }
                    }
                )
            }
            if (BuildConfig.MERHABA_API_URL.isNotEmpty()) com.liqa.app.ui.MerhabaTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    MerhabaRoot { profile, model -> MerhabaApp(profile, model) }
                }
            } else LiqaTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppRoot()
                }
            }
        }
    }
}

@Composable
fun AppRoot(vm: AppViewModel = viewModel()) {
    // A ring tapped from the shade: open the call it names, and answer it when the accept button did it.
    // Both the first intent and every later one are read here, so a tap on a running app works too.
    val host = androidx.compose.ui.platform.LocalContext.current as? android.app.Activity
    androidx.compose.runtime.LaunchedEffect(Unit) {
        fun handle(i: android.content.Intent?) {
            val id = i?.getStringExtra(Push.EXTRA_CALL_ID) ?: return
            val accept = i.getBooleanExtra(Push.EXTRA_ACCEPT, false)
            i.removeExtra(Push.EXTRA_CALL_ID); i.removeExtra(Push.EXTRA_ACCEPT)
            Diag.event("call_from_notification:" + if (accept) "accept" else "open")
            vm.openCallFromNotification(id, accept)
        }
        handle(host?.intent)
        if (host is androidx.activity.ComponentActivity) {
            host.addOnNewIntentListener { i -> handle(i); false }
        }
    }
    when (vm.screen) {
        Screen.Onboarding -> OnboardingScreen(vm)
        Screen.ProfileSetup -> ProfileSetupScreen(vm)
        Screen.Home -> HomeScreen(vm)
        Screen.Searching -> SearchingScreen(vm)
        Screen.Ringing -> com.liqa.app.ui.RingingScreen(vm)
        Screen.Call -> CallScreen(vm)
        Screen.Settings -> SettingsScreen(vm)
        Screen.Profile -> ProfileScreen(vm)
        Screen.Coins -> CoinsScreen(vm)
        Screen.Notifications -> NotificationsScreen(vm)
        Screen.PhotoFilters -> PhotoFilterScreen(vm)
        Screen.Thread -> ThreadScreen(vm)
    }
}

/** Merhaba mode: camera-first home plus messages and posts tabs, search and call screens, and the supporting pages. */
@Composable
fun MerhabaApp(profile: MProfile, model: MerhabaAuthModel, vm: AppViewModel = viewModel()) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var page by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("home") }
    // Another person's page: which id, and where "back" returns to (posts, friends, a chat, settings).
    var userId by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    var userBack by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("home") }
    val openUser: (String, String) -> Unit = { id, from -> if (id.isNotBlank()) { userId = id; userBack = from; page = "user" } }
    // A stored crash report stays reachable until it is actually sent (peek never deletes it).
    var crashStored by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(CrashGuard.peek(ctx)) }
    var notices by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<List<MNotice>?>(null) }
    var unread by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var friends by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<MFriends?>(null) }
    var friendsTick by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    // Who the user already sent a coffee to from the cafe shelf, so the button says «انبعتت».
    var coffeeSent by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Set<String>>(emptySet()) }
    var history by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<List<MHistory>?>(null) }
    val social = androidx.compose.runtime.remember { com.liqa.app.MerhabaSocial({ MerhabaSession.api(ctx) }, { f -> android.os.Handler(android.os.Looper.getMainLooper()).post { f() } }, ctx.applicationContext).also { ms ->
        ms.restorePostsFilter()
        // The conversation keeps one live socket for the typing hint, opened and closed with it.
        ms.onThreadOpen = { id -> vm.chatOpened(id) }
        ms.onThreadClose = { vm.chatClosed() }
        ms.onTypingSent = { id -> vm.typing(id) }
        vm.onPeerTyping = { ms.peerTyping() }
    } }
    val signOut: () -> Unit = { social.clearAll(); model.signOut() }
    val snackbar = androidx.compose.runtime.remember { androidx.compose.material3.SnackbarHostState() }
    social.toast?.let { t -> LaunchedEffect(t) { snackbar.showSnackbar(t); social.toast = null } }
    val myPhoto by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, profile.profileImage) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { loadProfilePhoto(profile.profileImage) }
    }
    // Coming back to the app refreshes friends, so an accepted request shows up on both sides
    // without the user hunting for a refresh button.
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) friendsTick += 1
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(page, friendsTick) { // refresh on launch and whenever the page changes; one request, not a poll
        val api = MerhabaSession.api(ctx) ?: return@LaunchedEffect
        // The unread count lives on the messages icon, so the list is refreshed whenever a page that
        // shows it is opened, not only when the messages screen itself is composed.
        if (page == "home" || page == "messages" || page == "friends" || page == "posts") social.refreshChats()
        if (page == "friends" || page == "messages" || page == "posts") {
            val f = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { api.friends() }
            if (f is Api.Ok) friends = f.value
        }
        if (page == "cafe") { social.loadCafe(); social.loadCoffees() }
        if (page == "coffee") social.loadCoffees()
        if (page == "history") {
            val h = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { api.historyList() }
            if (h is Api.Ok) history = h.value
        }
        val r = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { api.notices(null) }
        if (r is Api.Ok) { notices = r.value.second; unread = r.value.first
            if (page == "notices" && r.value.first > 0) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { api.markNoticesRead() } }
    }
    // Ask for the notification permission once (Android 13+), then register this device for push if Firebase is configured.
    val askPerm = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }
    // Notification permission only. Firebase registration happens after sign-in (see MerhabaRoot).
    // The permission is the phone's, not the build's: ask whenever it is missing, so a build without
    // Firebase can still post its own notices. The app's own switch is separate and never blocks this.
    LaunchedEffect(Unit) {
        if (android.os.Build.VERSION.SDK_INT >= 33 && !Push.hasPermission(ctx)) askPerm.launch(android.Manifest.permission.POST_NOTIFICATIONS)
    }
    LaunchedEffect(Unit) { if (vm.screen != Screen.Searching && vm.screen != Screen.Call) vm.navigate(Screen.Home) }
    if (vm.screen == Screen.Searching) {
        com.liqa.app.ui.SearchingContent(vm.conn, profile.displayName, myPhoto,
            filtersLine = if (vm.matchFilters.isDefault) Str.s(R.string.mainactivity_005) else Str.s(R.string.mainactivity_006) + com.liqa.app.ui.filterSummary(vm.matchFilters),
            onCancel = { vm.cancelSearch() })
        return
    }
    if (vm.incomingCall != null) { com.liqa.app.ui.IncomingCallScreen(vm); return }
    if (vm.outgoingCall != null || vm.screen == Screen.Ringing) { com.liqa.app.ui.RingingScreen(vm); return }
    if (vm.screen == Screen.Call) { CallScreen(vm); return }
    // Every page switch leaves a breadcrumb on disk, so a crash trace says which screen was open
    // even when the process died before it could write a stack.
    LaunchedEffect(page) { CrashGuard.crumb(ctx, "page_" + page) }
    val online = com.liqa.app.ui.rememberOnline()
    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
    androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxSize()) {
        // Offline is the one state the app used to hide: every screen just failed quietly.
        com.liqa.app.ui.MerhabaOfflineBar(online)
        if (crashStored != null) {
            androidx.compose.material3.Surface(
                color = com.liqa.app.ui.MerhabaPrimary,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                border = androidx.compose.foundation.BorderStroke(2.dp, com.liqa.app.ui.MerhabaInk),
                modifier = androidx.compose.ui.Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clickable {
                        val info = "app ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · Android ${android.os.Build.VERSION.RELEASE} (SDK ${android.os.Build.VERSION.SDK_INT}) · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}"
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(android.content.Intent.EXTRA_TEXT, info + "\n\n" + crashStored)
                        ctx.startActivity(android.content.Intent.createChooser(send, Str.s(R.string.mainactivity_007)))
                        CrashGuard.clear(ctx); crashStored = null
                    },
            ) {
                androidx.compose.material3.Text(
                    Str.s(R.string.mainactivity_008),
                    color = com.liqa.app.ui.MerhabaInk, fontSize = 13.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold,
                    modifier = androidx.compose.ui.Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.weight(1f)) {
            when (page) {
                "profile" -> { androidx.activity.compose.BackHandler { page = "home" }
                    LaunchedEffect(profile.id, profile.displayName) {
                        social.loadMyPosts(profile.id)
                        social.loadPendingPosts()
                        profile.profileImage?.let { social.loadAvatar(profile.id, it) }
                    }
                    com.liqa.app.ui.MerhabaMyProfileScreen(
                        profile = profile,
                        posts = social.myPosts,
                        photos = social.images,
                        avatar = social.images["u:${profile.id}"],
                        friendsCount = friends?.friends?.size ?: 0,
                        onEdit = { page = "editprofile" },
                        onSettings = { page = "settings" },
                        onPost = { page = "posts" },
                        onRefresh = { social.loadMyPosts(profile.id) },
                        onAddPhoto = { page = "posts" },
                        pending = social.pendingPosts,
                    ) }
                "editprofile" -> { androidx.activity.compose.BackHandler { page = "profile" }
                    com.liqa.app.ui.MerhabaProfileScreen(profile, model.error, false, { model.saveProfile(it) }, signOut, { model.deleteAccount() }, { page = "profile" }, { model.saveInterests(it) }, { page = "settings" }, { bytes -> model.uploadAvatar(bytes) }) }
                "settings" -> { androidx.activity.compose.BackHandler { page = "profile" }
                    com.liqa.app.ui.MerhabaSettingsScreen(social, { page = "profile" }, { page = "profile" }, onOpenProfile = { id -> openUser(id, "settings") },
                        onAppeal = if (notices?.any { it.type == "sanction" || it.type == "warning" } == true) ({ page = "appeal" }) else null,
                        onPrivacy = { page = "privacy" }) }
                "privacy" -> { androidx.activity.compose.BackHandler { page = "settings" }
                    com.liqa.app.ui.MerhabaPrivacyScreen(social, onBack = { page = "settings" }) }
                "appeal" -> { androidx.activity.compose.BackHandler { page = "notices" }
                    com.liqa.app.ui.MerhabaAppealPage({ MerhabaSession.api(ctx) }) { page = "notices" } }
                "user" -> { androidx.activity.compose.BackHandler { page = userBack }
                    com.liqa.app.ui.MerhabaUserProfileScreen(
                        social = social,
                        userId = userId,
                        onBack = { page = userBack },
                        onMessage = { p -> social.openThread(p); page = "thread" },
                        onCall = { p -> vm.callFriend(p.id, p.displayName) },
                        onFriendChanged = { friendsTick += 1 },
                        onBlocked = { friendsTick += 1; social.refreshPosts(); social.refreshChats() },
                    ) }
                "notices" -> { androidx.activity.compose.BackHandler { page = "home" }
                    com.liqa.app.ui.MerhabaNoticesScreen(notices, onMarkAllRead = {
                        Thread {
                            try {
                                val api = MerhabaSession.api(ctx)
                                api?.markNoticesRead()
                                val r = api?.notices(null)
                                if (r is Api.Ok) { notices = r.value.second; unread = r.value.first }
                            } catch (_: Throwable) {}
                        }.start()
                    }, onBack = { page = "home" },
                        onAppeal = if (notices?.any { it.type == "sanction" || it.type == "warning" } == true) ({ page = "appeal" }) else null,
                        // A notice opens what it is about: the conversation, or the feed the post is in.
                        onOpen = { n ->
                            val peer = n.peerId
                            when {
                                peer != null -> {
                                    social.openThread(MPeer(peer, "", null, null, null, null, null)); page = "thread"
                                }
                                n.postId != null -> page = "posts"
                                n.type == "friend_request" || n.type == "friend_accepted" || n.type == "invite_claimed" -> page = "friends"
                                else -> Unit
                            }
                        }) }
                "friends" -> { androidx.activity.compose.BackHandler { page = "messages" }
                    val api = MerhabaSession.api(ctx)
                    val act: (MPeer, Boolean) -> Unit = { p, accept ->
                        Thread {
                            try {
                                val r = if (accept) api?.acceptFriend(p.id) else api?.removeFriend(p.id)
                                if (r is Api.Ok) friendsTick += 1
                            } catch (t: Throwable) { Diag.send("event", "friend_act_throw:" + t.javaClass.simpleName) }
                        }.start()
                    }
                    val share = vm.inviteText
                    if (share != null) {
                        androidx.compose.runtime.LaunchedEffect(share) {
                            val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                                .putExtra(android.content.Intent.EXTRA_TEXT, share)
                            ctx.startActivity(android.content.Intent.createChooser(send, Str.s(R.string.mainactivity_009)))
                            vm.clearInvite()
                        }
                    }
                    com.liqa.app.ui.MerhabaFriendsScreen(friends, { act(it, true) }, { act(it, false) }, { page = "messages" }, { page = "home" },
                        onInvite = { vm.requestInvite() }, inviteBusy = vm.inviteBusy, onClaim = { c -> vm.claimInvite(c) { friendsTick += 1 } },
                        onMessage = { p -> social.openThread(p); page = "thread" },
                        onOpenProfile = { p -> openUser(p.id, "friends") }) }
                "messages" -> { androidx.activity.compose.BackHandler { page = "home" }
                    val api = MerhabaSession.api(ctx)
                    val act: (MPeer, Boolean) -> Unit = { p, accept ->
                        Thread {
                            try {
                                val r = if (accept) api?.acceptFriend(p.id) else api?.removeFriend(p.id)
                                if (r is Api.Ok) friendsTick += 1
                            } catch (t: Throwable) { Diag.send("event", "friend_act_throw:" + t.javaClass.simpleName) }
                        }.start()
                    }
                    com.liqa.app.ui.MerhabaMessagesScreen(social, friends, { act(it, true) }, { act(it, false) }, { page = "friends" }, { social.openThread(it); page = "thread" }, { vm.callFriend(it.id, it.displayName) }) }
                "cafe" -> { androidx.activity.compose.BackHandler { page = "home" }
                    val api = MerhabaSession.api(ctx)
                    val shelf = social.cafe
                    // The countdown is what tells the user the shelf is about to change; it is read
                    // from the server's own turnover time, not from a local guess.
                    var nowTick by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(System.currentTimeMillis()) }
                    androidx.compose.runtime.LaunchedEffect(shelf?.nextRotationAt) {
                        while (true) {
                            kotlinx.coroutines.delay(1_000)
                            nowTick = System.currentTimeMillis()
                        }
                    }
                    // Seconds, not minutes: the ring on the screen counts down in front of the user.
                    val secondsLeft = shelf?.nextRotationAt?.let { iso ->
                        val at = runCatching { java.time.Instant.parse(iso).toEpochMilli() }.getOrNull()
                        if (at == null) 0 else ((at - nowTick) / 1000L).toInt().coerceAtLeast(0)
                    } ?: 0
                    androidx.compose.runtime.LaunchedEffect(shelf?.nextRotationAt) {
                        val at = shelf?.nextRotationAt?.let { runCatching { java.time.Instant.parse(it).toEpochMilli() }.getOrNull() } ?: return@LaunchedEffect
                        val wait = at - System.currentTimeMillis()
                        if (wait in 1..1_800_000) { kotlinx.coroutines.delay(wait + 2_000); social.loadCafe() }
                    }
                    com.liqa.app.ui.MerhabaCafeScreen(
                        shelf = shelf,
                        avatar = { id -> social.images["u:$id"] },
                        secondsLeft = secondsLeft,
                        busy = social.cafeState == Load.Busy,
                        onBack = { page = "home" },
                        onCoffee = { p ->
                            coffeeSent = coffeeSent + p.id
                            social.sendCoffee(p.id) { st ->
                                if (st == null) coffeeSent = coffeeSent - p.id
                                Diag.send("event", "coffee_send:" + (st ?: "fail"))
                            }
                        },
                        onOpen = { p -> openUser(p.id, "cafe") },
                        onRefresh = { social.loadCafe() },
                        onOpenInbox = { page = "coffee" },
                        incoming = social.coffeeIncoming.size,
                        sent = coffeeSent,
                    )
                }
                "coffee" -> { androidx.activity.compose.BackHandler { page = "cafe" }
                    androidx.compose.runtime.LaunchedEffect(Unit) { social.loadCoffees() }
                    com.liqa.app.ui.MerhabaCoffeeInboxScreen(
                        coffees = social.coffees,
                        avatar = { id -> social.images["u:$id"] },
                        onBack = { page = "cafe" },
                        onAccept = { c ->
                            social.answerCoffee(c.id, true) { ok ->
                                if (ok) { social.openThread(c.peer); page = "thread" }
                                else Diag.send("event", "coffee_accept_fail")
                            }
                        },
                        onDecline = { c -> social.answerCoffee(c.id, false) { ok -> if (!ok) Diag.send("event", "coffee_decline_fail") } },
                        onOpen = { c -> social.openThread(c.peer); page = "thread" },
                    )
                }
                "posts" -> { androidx.activity.compose.BackHandler { page = "home" }
                    val api = MerhabaSession.api(ctx)
                    com.liqa.app.ui.MerhabaPostsScreen(social,
                        friendIds = friends?.friends?.map { it.id }?.toSet() ?: emptySet(),
                        onMessage = { social.openThread(it); page = "thread" },
                        onAddFriend = { p -> Thread { try { val r = api?.requestFriend(p.id); if (r is Api.Ok) friendsTick += 1 } catch (t: Throwable) { Diag.send("event", "addfriend_throw:" + t.javaClass.simpleName) } }.start() },
                        myCountry = profile.country,
                        requestedIds = friends?.outgoing?.map { it.id }?.toSet() ?: emptySet(),
                        onOpenProfile = { p -> openUser(p.id, "posts") })
                }
                "thread" -> { androidx.activity.compose.BackHandler { page = "messages" }
                    LaunchedEffect(Unit) { CrashGuard.crumb(ctx, "thread_page") }
                    social.threadWith?.let { p ->
                        com.liqa.app.ui.MerhabaThreadScreen(social, p, onBack = { page = "messages" }, onCall = { vm.callFriend(p.id, p.displayName) },
                            onOpenProfile = { peer -> openUser(peer.id, "thread") })
                    } }
                "coins" -> { androidx.activity.compose.BackHandler { page = "home" }
                    com.liqa.app.ui.MerhabaCoinsScreen(vm.coins, vm.coinsClaiming, { vm.claimDailyCoins() }, { page = "home" }) }
                "history" -> { androidx.activity.compose.BackHandler { page = "home" }
                    com.liqa.app.ui.MerhabaHistoryScreen(history, { page = "home" }, onOpenProfile = { id -> openUser(id, "home") }) }
                "photofilters" -> { androidx.activity.compose.BackHandler { page = "home" }
                    com.liqa.app.ui.MerhabaPhotoFiltersScreen(vm) { page = "home" } }
                "support" -> { androidx.activity.compose.BackHandler { page = "home" }
                    com.liqa.app.ui.MerhabaSupportScreen({ to -> ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:$to"))) }, { page = "home" }) }
                else -> {
                    androidx.compose.runtime.LaunchedEffect(profile.id) { vm.refreshCoins() }
                    com.liqa.app.ui.MerhabaHomeScreen(vm, profile, signOut, { model.deleteAccount() }, { page = "profile" }, { page = "support" }, unread, { page = "notices" }, { page = "friends" }, { page = "coins" }, { page = "history" }, { page = "photofilters" })
                }
            }
        }
        // Bottom bar from the album design: five destinations, the search action raised in the middle.
        if (page in listOf("home", "messages", "posts", "profile", "friends", "cafe", "coffee")) {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl) {
                com.liqa.app.ui.theme.BlatShamiTheme {
                    // The bar sits on the same video canvas as the screens above it, so no stripe of
                    // another theme shows under it.
                    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.background(com.liqa.app.ui.theme.Blat.t.video)) {
                        com.liqa.app.ui.theme.BlatNavBar(page, social.chatsUnread) { dest -> page = dest }
                    }
                }
            }
        }
    }
    androidx.compose.material3.SnackbarHost(snackbar, androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(bottom = 96.dp))
    }
}
