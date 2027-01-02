package com.liqa.app.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.liqa.app.AppViewModel
import com.liqa.app.CallPhase
import com.liqa.app.Screen
import kotlinx.coroutines.delay
import org.webrtc.SurfaceViewRenderer
import com.liqa.app.Str
import com.liqa.app.R

private val Regions = listOf(
    "world" to Str.s(R.string.homeui_001),
    "mena" to Str.s(R.string.homeui_002),
    "turkey" to Str.s(R.string.homeui_003),
    "gulf" to Str.s(R.string.homeui_004),
    "europe" to Str.s(R.string.homeui_005),
    "americas" to Str.s(R.string.homeui_006)
)

/* ------------------------------ Onboarding ------------------------------ */

@Composable
fun OnboardingScreen(vm: AppViewModel) {
    val context = LocalContext.current
    var ageChecked by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val signInLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val profile = vm.auth.handleSignInResult(result.data)
        profile.onSuccess {
            vm.onGoogleProfile(it.idToken, it.name, it.email)
        }.onFailure {
            error = Str.s(R.string.screens_001)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(Str.s(R.string.push_001), fontSize = 56.sp, fontWeight = FontWeight.Bold, color = LiqaPrimary)
        Spacer(Modifier.height(8.dp))
        Text(
            Str.s(R.string.screens_002),
            fontSize = 16.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(40.dp))

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Warning, contentDescription = null, tint = LiqaGold)
                    Spacer(Modifier.width(10.dp))
                    Text(Str.s(R.string.screens_003), fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    Str.s(R.string.screens_004) +
                        Str.s(R.string.screens_005),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {}
                ) {
                    androidx.compose.material3.Checkbox(
                        checked = ageChecked,
                        onCheckedChange = { ageChecked = it }
                    )
                    Text(Str.s(R.string.screens_006), fontSize = 14.sp)
                }
            }
        }

        Spacer(Modifier.height(28.dp))

        Button(
            onClick = {
                if (!ageChecked) {
                    error = Str.s(R.string.screens_007)
                    return@Button
                }
                if (!vm.auth.isConfigured) {
                    error = Str.s(R.string.screens_008)
                    return@Button
                }
                vm.confirmAgeAndContinue()
                signInLauncher.launch(vm.auth.signInIntent())
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.White,
                contentColor = Color(0xFF1F1F1F)
            ),
            enabled = true
        ) {
            Text(Str.s(R.string.screens_009), fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }

        error?.let {
            Spacer(Modifier.height(14.dp))
            Text(it, color = LiqaAccent, fontSize = 13.sp, textAlign = TextAlign.Center)
        }

        Spacer(Modifier.height(18.dp))
        Text(
            Str.s(R.string.screens_010),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/* ---------------------------- Profile setup ---------------------------- */

/* ------------------------------- Searching ------------------------------ */

@Composable
fun SearchingScreen(vm: AppViewModel) {
    LaunchedEffect(Unit) {
        // The old social client only exists outside Merhaba mode; asking it for a profile here would
        // put a legacy-client message on screen and keep it there for the whole call.
        if (vm.legacySocialEnabled) {
            if (vm.social.me == null) vm.social.loadMe()
            vm.social.loadAvatar(null)
        }
    }

    SearchingContent(
        state = vm.conn,
        myName = vm.social.me?.displayName ?: "",
        avatar = vm.social.images["me"],
        selfView = {
            AndroidView(
                factory = { ctx ->
                    SurfaceViewRenderer(ctx).apply {
                        init(vm.webRtc.eglBase.eglBaseContext, null)
                        setMirror(true)
                        setZOrderMediaOverlay(true)
                        vm.webRtc.init()
                        vm.webRtc.startLocalMedia(this)
                        vm.webRtc.attachLocalSink(this)
                    }
                },
                modifier = Modifier.fillMaxSize(),
                onRelease = { renderer ->
                    vm.webRtc.detachLocalSink(renderer)
                    renderer.release()
                }
            )
        },
        onCancel = { vm.cancelSearch() }
    )
}

/* --------------------------------- Call --------------------------------- */

@Composable
fun CallScreen(vm: AppViewModel, onOpenPeerProfile: ((String) -> Unit)? = null) {
    val context = LocalContext.current
    val activity = context as? Activity

    val localRenderer = remember { SurfaceViewRenderer(context) }
    val remoteRenderer = remember { SurfaceViewRenderer(context) }

    val peerAvatar by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, vm.peerInfo.profileImage, vm.peerInfo.id) {
        value = if (!vm.peerInfo.profileImage.isNullOrBlank()) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.liqa.app.loadProfilePhoto(vm.peerInfo.profileImage) }
        } else {
            vm.social.images["u:" + vm.peerInfo.id]
        }
    }

    var seconds by remember { mutableStateOf(0) }
    var micOn by remember { mutableStateOf(true) }
    var dialog by remember { mutableStateOf("") } // "", "gift", "report", "block", "profile"
    var chatOpen by remember { mutableStateOf(false) }
    var showFilters by remember { mutableStateOf(false) }
    var boxSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    var slow by remember { mutableStateOf(false) }
    var dragOffset by remember { mutableStateOf(0f) }

    DisposableEffect(Unit) {
        localRenderer.init(vm.webRtc.eglBase.eglBaseContext, null)
        localRenderer.setMirror(true)
        localRenderer.setZOrderMediaOverlay(true)
        remoteRenderer.setZOrderMediaOverlay(false) // full-screen remote renders behind the Compose chrome
        remoteRenderer.setMirror(false)
        remoteRenderer.init(vm.webRtc.eglBase.eglBaseContext, null)
        activity?.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Blocks screenshots and screen recording by this device inside the call.
        // It does not stop the other person from recording you by other means.
        // The qa build allows them so a tester can show what went wrong.
        if (!com.liqa.app.BuildConfig.ALLOW_SCREENSHOTS) {
            activity?.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        }
        vm.onCallUiReady(localRenderer, remoteRenderer)
        onDispose {
            vm.onCallUiGone()
            activity?.window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity?.window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
            localRenderer.release()
            remoteRenderer.release()
        }
    }

    LaunchedEffect(vm.callPhase) {
        if (vm.callPhase == CallPhase.Connected) {
            slow = false
            while (true) {
                delay(1000)
                seconds++
            }
        } else if (vm.callPhase == CallPhase.Connecting) {
            slow = false
            delay(SLOW_CALL_SECONDS * 1000L)
            slow = true
        }
    }

    var historyRecorded by remember { mutableStateOf(false) }
    var connectedAtMs by remember { mutableStateOf(0L) }
    LaunchedEffect(vm.callPhase) {
        if (vm.callPhase == CallPhase.Connected) { connectedAtMs = System.currentTimeMillis(); historyRecorded = false }
        else if (connectedAtMs > 0 && !historyRecorded) {
            historyRecorded = true
            val dur = ((System.currentTimeMillis() - connectedAtMs) / 1000).toInt()
            val pi = vm.peerInfo
            if (pi.hasProfile) {
                val api = com.liqa.app.MerhabaSession.api(context)
                if (api != null) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    api.historyRecord(com.liqa.app.MPeer(pi.id, pi.name, null, pi.country, null, pi.gender, null),
                        if (pi.age > 0) java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) - pi.age else null, dur)
                }
            }
        }
    }

    if (vm.callPhase == CallPhase.PeerLeft) {
        LaunchedEffect(Unit) {
            delay(1500)
            seconds = 0
            vm.nextMatch()
        }
    }

    fun next() { seconds = 0; dialog = ""; vm.nextMatch() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { boxSize = it }
            .pointerInput(Unit) {
                detectTapGestures { o -> if (boxSize.width > 0) vm.tapHeart(o.x / boxSize.width, o.y / boxSize.height) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (dragOffset > 250f) next()
                        dragOffset = 0f
                    },
                    onHorizontalDrag = { _, dragAmount ->
                        // RTL layout: positive dragAmount = swipe right
                        dragOffset += -dragAmount
                    }
                )
            }
    ) {

        if (vm.callPhase == CallPhase.Idle) {
            WaitingScreen(
                title = Str.s(R.string.callui_003), hint = "", myName = vm.social.me?.displayName ?: "",
                avatar = vm.social.images["me"], onCancel = { vm.endCall() }, showTips = true
            )
        } else {
            CallChrome(
                phase = vm.callPhase,
                peer = vm.peerInfo,
                peerName = vm.peerName,
                seconds = seconds,
                micOn = micOn,
                camOn = vm.camOn,
                remoteCamOn = vm.remoteCamOn,
                slow = slow,
                notice = vm.statusMessage ?: if (vm.legacySocialEnabled) vm.social.toast else null,
                chat = vm.chat,
                chatTranslations = vm.chatTranslations,
                chatUnread = vm.chatUnread,
                chatOpen = chatOpen,
                gift = vm.giftBurst,
                hearts = vm.hearts,
                myName = vm.social.me?.displayName ?: "",
                myAvatar = vm.social.images["me"],
                remote = { AndroidView(factory = { remoteRenderer }, modifier = Modifier.fillMaxSize()) },
                selfView = { AndroidView(factory = { localRenderer }, modifier = Modifier.fillMaxSize()) },
                peerAvatar = peerAvatar,
                onMic = { micOn = !micOn; vm.webRtc.setMicEnabled(micOn) },
                onCam = { vm.toggleCam() },
                onFlip = { vm.webRtc.switchCamera() },
                onNext = { next() },
                showNext = !vm.inFriendCall,
                onEnd = { vm.endCall() },
                onChat = { chatOpen = !chatOpen; if (chatOpen) vm.markChatRead() },
                onSendChat = { vm.sendChat(it) },
                onFriend = { vm.addPeerFriend() },
                friendStatus = vm.peerFriendStatus,
                onGift = { dialog = "gift" },
                onReport = { dialog = "report" },
                onProfile = { dialog = "profile"; if (vm.peerInfo.hasProfile) vm.social.loadAvatar(vm.peerInfo.id) },
                filter = vm.webRtc.beautyFilter,
                filterState = if (vm.webRtc.beautyFilter == com.liqa.app.MFilter.NONE) "" else vm.webRtc.filterProcessorState,
                showFilters = showFilters,
                onToggleFilters = { showFilters = !showFilters },
                onFilter = { vm.setBeautyFilter(it) },
            )
        }
    }

    // qa only: one line that says exactly where the call is stuck, so a screenshot is enough to
    // diagnose it. The release build never draws it.
    if (com.liqa.app.BuildConfig.ALLOW_SCREENSHOTS) {
        var diag by remember { mutableStateOf("") }
        LaunchedEffect(Unit) { while (true) { diag = vm.webRtc.diagLine(); kotlinx.coroutines.delay(1000) } }
        Text(
            diag,
            fontSize = 10.sp,
            color = Color.White.copy(alpha = 0.65f),
            modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }

    if (chatOpen && vm.chatUnread > 0) vm.markChatRead()

    if (vm.incomingFriendRequest) {
        AlertDialog(
            onDismissRequest = { vm.rejectIncomingFriendRequest() },
            title = { Text(Str.s(R.string.screens_011)) },
            text = { Text(Str.f(R.string.fmt_friend_request, vm.peerName.ifBlank { Str.s(R.string.fmt_other_side) })) },
            confirmButton = { TextButton(onClick = { vm.acceptIncomingFriendRequest() }) { Text(Str.s(R.string.push_025)) } },
            dismissButton = { TextButton(onClick = { vm.rejectIncomingFriendRequest() }) { Text(Str.s(R.string.declinecallrec_001)) } }
        )
    }

    when (dialog) {
        "gift" -> GiftDialog(onPick = { vm.sendGift(it); dialog = "" }, onDismiss = { dialog = "" })
        "profile" -> PeerProfileDialog(vm.peerInfo, vm.peerName, peerAvatar, friendStatus = vm.peerFriendStatus, onFriend = { vm.addPeerFriend() }, onBlock = { dialog = "block" },
            onOpenProfile = onOpenPeerProfile?.let { open -> { open(vm.peerInfo.id); dialog = "" } },
            onDismiss = { dialog = "" })
        "report" -> ReportDialog(vm.peerName, onPick = { reason -> vm.reportCurrentPeer(reason); next() }, onDismiss = { dialog = "" })
        "block" -> BlockDialog(vm.peerName, onConfirm = { vm.blockCurrentPeer(); next() }, onDismiss = { dialog = "" })
    }
}

/* ------------------------------- Settings ------------------------------- */

@Composable
fun SettingsScreen(vm: AppViewModel) {
    var serverUrl by remember { mutableStateOf(vm.store.serverUrl) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        Spacer(Modifier.height(20.dp))
        Text(Str.s(R.string.merhabaauthui_028), fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(24.dp))

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(Str.s(R.string.screens_012), fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text(vm.store.email, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = { vm.signOut() }, shape = RoundedCornerShape(12.dp)) {
                    Text(Str.s(R.string.merhabaauthui_029))
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(Str.s(R.string.screens_013), fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = {
                        serverUrl = it
                        vm.store.serverUrl = it.trim()
                    },
                    placeholder = { Text("wss://your-server/ws") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    Str.s(R.string.screens_014),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(Str.s(R.string.screens_015), fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text(
                    Str.s(R.string.screens_016) +
                        Str.s(R.string.screens_017) +
                        Str.s(R.string.screens_018) +
                        Str.s(R.string.screens_019) +
                        Str.s(R.string.screens_020),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 20.sp
                )
            }
        }

        Spacer(Modifier.height(24.dp))
        OutlinedButton(
            onClick = { vm.navigate(Screen.Profile) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(Str.s(R.string.callui_012))
        }
        Spacer(Modifier.height(12.dp))
        Text(
            Str.s(R.string.screens_021),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
