package com.liqa.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.liqa.app.AppViewModel
import com.liqa.app.ConnState
import com.liqa.app.MProfile
import com.liqa.app.MatchFilters
import com.liqa.app.loadProfilePhoto
import com.liqa.app.ui.theme.Blat
import com.liqa.app.ui.theme.BlatCanvas
import com.liqa.app.ui.theme.BlatCard
import com.liqa.app.ui.theme.BlatShamiTheme
import com.liqa.app.ui.theme.BlatTokens
import com.liqa.app.ui.theme.BlatType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.liqa.app.Str
import com.liqa.app.R

/**
 * Merhaba home: the live front camera as the canvas, the start button in the middle, the corner
 * actions around it.
 *
 * Every colour, radius and text size comes from the «بلاط شامي» tokens (BlatShami.kt). The order of
 * the elements and every string are the ones the screen had before the restyle.
 */
@Composable
fun MerhabaHomeScreen(
    vm: AppViewModel, profile: MProfile, signOut: () -> Unit, deleteAccount: () -> Unit,
    onProfile: () -> Unit = {}, onSupport: () -> Unit = {}, unread: Int = 0,
    onNotices: () -> Unit = {}, onFriends: () -> Unit = {},
    onCoins: () -> Unit = {}, onHistory: () -> Unit = {}, onPhotoFilters: () -> Unit = {},
) {
    val context = LocalContext.current
    var showFilters by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { g ->
        if (g[Manifest.permission.CAMERA] == true && g[Manifest.permission.RECORD_AUDIO] == true) vm.startSearch()
    }
    fun has() = listOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO).all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    val cameraGranted = remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    // The preview follows the screen's real visibility, not just the page: a home screen behind the
    // lock screen or another app must not hold the camera.
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    var resumed by remember { mutableStateOf(false) }
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            resumed = e == androidx.lifecycle.Lifecycle.Event.ON_RESUME
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        resumed = lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }
    val photo by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, profile.profileImage) { value = withContext(Dispatchers.IO) { loadProfilePhoto(profile.profileImage) } }

    BlatShamiTheme {
        val t = Blat.t
        Box(Modifier.fillMaxSize().background(t.video)) {
            // The canvas under the chrome, always.
            BlatCanvas(Modifier.fillMaxSize()) { Spacer(Modifier.fillMaxSize()) }

            MerhabaHomeContent(profile, vm.matchFilters, vm.conn, vm.statusMessage,
                onStart = { if (has()) vm.startSearch() else launcher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)) },
                onRetry = { vm.dismissFailure(); vm.startSearch() },
                onDismissNotice = { vm.dismissFailure(); vm.statusMessage = null },
                onFilters = { showFilters = true }, avatar = photo, onProfile = onProfile, onSupport = onSupport,
                unread = unread, onNotices = onNotices, onFriends = onFriends, onCoins = onCoins, onHistory = onHistory, onPhotoFilters = onPhotoFilters,
                signOut = signOut, deleteAccount = deleteAccount, online = vm.onlineCount,
                selfPreview = {
                    // A small rounded tile, and only while this screen is really in front of the
                    // person: no lens light and no battery behind another screen.
                    if (cameraGranted.value && resumed) {
                        AndroidView(
                            factory = { ctx ->
                                org.webrtc.SurfaceViewRenderer(ctx).apply {
                                    init(vm.webRtc.eglBase.eglBaseContext, null)
                                    setMirror(true)
                                    vm.webRtc.init()
                                    vm.webRtc.startLocalMedia(this, 1280, 720)
                                    vm.webRtc.attachLocalSink(this)
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                            onRelease = { r -> vm.webRtc.detachLocalSink(r); r.release() },
                        )
                    }
                })
        }
    }
    androidx.compose.runtime.LaunchedEffect(resumed, vm.homeVisible) {
        if (resumed && vm.homeVisible) {
            while (true) { vm.refreshOnline(); kotlinx.coroutines.delay(15_000) }
        }
    }
    if (showFilters) MatchFiltersDialog(vm.matchFilters, profile.country, { vm.updateFilters(it) }, { showFilters = false })
}

/** Stateless layout, so it can be rendered in tests without a ViewModel. */
@Composable
fun MerhabaHomeContent(
    profile: MProfile, filters: MatchFilters, conn: ConnState, statusMessage: String?,
    onStart: () -> Unit, onRetry: () -> Unit, onDismissNotice: () -> Unit, onFilters: () -> Unit,
    onProfile: () -> Unit, onSupport: () -> Unit, signOut: () -> Unit, deleteAccount: () -> Unit,
    avatar: androidx.compose.ui.graphics.ImageBitmap? = null, unread: Int = 0,
    onNotices: () -> Unit = {}, onFriends: () -> Unit = {},
    onCoins: () -> Unit = {}, onHistory: () -> Unit = {}, onPhotoFilters: () -> Unit = {},
    online: Int = 0,
    selfPreview: (@Composable () -> Unit)? = null,
) {
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val pulse = rememberInfiniteTransition(label = "home")
    val heroScale by pulse.animateFloat(1f, 1.06f, infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "hero")

    BlatShamiTheme {
        val t = Blat.t
        // The video canvas under everything: a test (or a phone with no camera permission) still
        // sees the real home, not whatever theme the host happened to paint behind it.
        Box(Modifier.fillMaxSize().background(t.video)) {
            // The camera is the home screen's background; the chrome sits on a gradient scrim above it.
            selfPreview?.invoke()
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(t.chrome, Color.Transparent, t.chrome))))
            // A camera frame can be almost white: the top strip gets its own darker scrim so the name
            // and the line under it are readable whatever the phone is pointed at.
            Box(
                Modifier.fillMaxWidth().height(150.dp).align(Alignment.TopCenter)
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.78f), Color.Black.copy(alpha = 0.35f), Color.Transparent))),
            )
            // Top-right (screen start in RTL): the person, their coins, and the menu.
            Row(Modifier.align(Alignment.TopStart).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box {
                    BlatAvatar(profile.displayName, avatar, size = 46, onClick = onProfile)
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(Str.s(R.string.merhabahomescr_001)) }, onClick = { menu = false; onSupport() })
                        DropdownMenuItem(text = { Text(Str.s(R.string.merhabaauthui_029)) }, onClick = { menu = false; signOut() })
                        DropdownMenuItem(text = { Text(Str.s(R.string.merhabaauthui_030), color = t.danger) }, onClick = { menu = false; confirmDelete = true })
                    }
                }
                Spacer(Modifier.width(14.dp))
                // The name sits on the feed, so it carries the on-video tokens and a shadow.
                // Wide enough for the label at any screen width, and the label itself is short: the
                // long one ran under the settings button and was cut mid-word.
                Column(Modifier.widthIn(max = 150.dp)) {
                    Text(
                        profile.displayName,
                        style = BlatType.label.copy(shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.95f), Offset(0f, 2f), 10f)),
                        color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        Str.s(R.string.merhabahomescr_002),
                        style = BlatType.caption.copy(shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.9f), Offset(0f, 1f), 8f)),
                        color = Color.White.copy(alpha = 0.95f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(BlatTokens.gapSm))
                BlatPill(onClick = onCoins) {
                    Icon(Icons.Filled.Star, contentDescription = Str.s(R.string.merhabahomescr_003), tint = t.ink, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("0", style = BlatType.label, color = t.ink)
                }
                Spacer(Modifier.width(BlatTokens.gapSm))
                BlatSquareButton(onClick = { menu = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = Str.s(R.string.merhabahomescr_004), tint = t.ink, modifier = Modifier.size(19.dp))
                }
            }

            // Top-left (screen end in RTL): notifications, camera filters, match history.
            Column(Modifier.align(Alignment.TopEnd).padding(horizontal = 16.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                BlatSquareButton(onClick = onNotices) {
                    BadgedBox(badge = { if (unread > 0) Badge(containerColor = t.danger, contentColor = t.onPrimary) { Text(if (unread > 9) "9+" else unread.toString()) } }) {
                        Icon(Icons.Filled.Notifications, contentDescription = Str.s(R.string.merhabahomescr_005), tint = t.primary, modifier = Modifier.size(19.dp))
                    }
                }
                Spacer(Modifier.height(BlatTokens.gapSm))
                BlatSquareButton(onClick = onPhotoFilters) { Icon(MIcons.Sparkle, contentDescription = Str.s(R.string.merhabahomescr_006), tint = t.primary, modifier = Modifier.size(19.dp)) }
                Spacer(Modifier.height(BlatTokens.gapSm))
                BlatSquareButton(onClick = onHistory) { Icon(MIcons.History, contentDescription = Str.s(R.string.merhabahomescr_007), tint = t.primary, modifier = Modifier.size(19.dp)) }
            }

            // Centre: the live count and the connection notice. The start action itself moved down to
            // the thumb, and the face stays uncovered.
            Column(Modifier.align(Alignment.Center).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (statusMessage != null) {
                    Spacer(Modifier.height(14.dp))
                    BlatCard(Modifier.padding(bottom = 14.dp)) {
                        Text(statusMessage, style = BlatType.small, color = t.ink, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            // Above the bottom bar: what the filters currently are, then one full-width start button.
            Column(
                Modifier.align(Alignment.BottomCenter).padding(horizontal = 20.dp).padding(bottom = BlatTokens.pad),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // One chip instead of three: it shows what the filters are and opens the sheet that
                // holds all of them.
                OnlineBadge(online, t)
                Spacer(Modifier.height(8.dp))
                BlatFilterChip(filterSummary(filters, profile), filtersActive(filters), onFilters)
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(BlatTokens.radius))
                        .background(t.primary).border(BlatTokens.borderStrong, t.onPrimary, RoundedCornerShape(BlatTokens.radius))
                        .clickable { onStart() },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(Str.s(R.string.merhabahomescr_008), style = BlatType.label, color = t.onPrimary)
                }
            }
        }

        if (confirmDelete) AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = t.card,
            title = { Text(Str.s(R.string.merhabahomescr_009), style = BlatType.section, color = t.ink) },
            text = { Text(Str.s(R.string.merhabahomescr_010), style = BlatType.body, color = t.ink2) },
            confirmButton = { TextButton(onClick = { confirmDelete = false; deleteAccount() }) { Text(Str.s(R.string.merhabafriends_006), color = t.danger) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(Str.s(R.string.callui_050), color = t.primary) } },
        )
    }
}


/** Str.s(R.string.merhabahomescr_011) with a pulsing green dot: the room is real and it is moving. */
@Composable
private fun OnlineBadge(online: Int, t: com.liqa.app.ui.theme.BlatPalette) {
    val pulse = rememberInfiniteTransition(label = "online")
    val alpha by pulse.animateFloat(0.35f, 1f, infiniteRepeatable(tween(1200), RepeatMode.Reverse), label = "dot")
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(Color(0xFF39D353).copy(alpha = alpha)))
        Spacer(Modifier.width(7.dp))
        Text(Str.f(R.string.fmt_online_now, online), style = BlatType.small, color = Color.White)
    }
}

/** True when any filter is narrower than "everyone". */
private fun filtersActive(f: MatchFilters): Boolean =
    f.gender != "any" || f.localOnly || f.countriesInclude.isNotEmpty() || f.countriesExclude.isNotEmpty() || f.languages.isNotEmpty()

/** The one chip's words: the filter state in a line, so the sheet is not needed to know it. */
private fun filterSummary(f: MatchFilters, profile: MProfile): String {
    val parts = mutableListOf<String>()
    parts += when (f.gender) { "male" -> Str.s(R.string.homeui_007); "female" -> Str.s(R.string.homeui_008); else -> Str.s(R.string.homeui_009) }
    parts += when {
        f.localOnly -> Str.s(R.string.merhabahomescr_012)
        f.countriesInclude.firstOrNull() != null -> com.liqa.app.flagEmoji(f.countriesInclude.first())
        else -> Str.s(R.string.merhabahomescr_013)
    }
    if (f.languages.isNotEmpty()) parts += Str.s(R.string.merhabahomescr_014) + " " + f.languages.size
    return parts.joinToString(" · ")
}

/** The three filter chips, each showing its current value rather than a question. */
private fun filterChips(f: MatchFilters, profile: MProfile): List<Pair<String, Boolean>> {
    val gender = when (f.gender) { "male" -> Str.s(R.string.homeui_007); "female" -> Str.s(R.string.homeui_008); else -> Str.s(R.string.homeui_009) }
    val one = f.countriesInclude.firstOrNull()
    val country = when {
        f.localOnly -> Str.s(R.string.merhabahomescr_012)
        one != null -> com.liqa.app.flagEmoji(one) + " " + com.liqa.app.ui.countryName(one)
        else -> Str.s(R.string.merhabahomescr_013)
    }
    val lang = f.languages.firstOrNull()?.let { com.liqa.app.LocaleInference.languageName(it) } ?: Str.s(R.string.merhabahomescr_014)
    return listOf(gender to (f.gender != "any"), country to (f.localOnly || one != null), lang to f.languages.isNotEmpty())
}

/** One filter chip: outlined when it is the default, filled when the person changed it. */
@Composable
private fun BlatFilterChip(label: String, on: Boolean, onClick: () -> Unit) {
    val t = Blat.t
    // The chip sits on the dark feed, so its resting state is a light card, not a dark pill on dark:
    // black-on-black read as an empty space until you looked twice.
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (on) t.primary else t.card.copy(alpha = 0.95f))
            .border(BlatTokens.border, if (on) t.onPrimary else t.card, RoundedCornerShape(50))
            .clickable { onClick() }.padding(horizontal = 12.dp, vertical = 7.dp),
    ) { Text(label, style = BlatType.small, color = if (on) t.onPrimary else t.ink) }
}

/** The person's photo in the tile language: a rounded square tile with the one border width. */
@Composable
private fun BlatAvatar(name: String, image: androidx.compose.ui.graphics.ImageBitmap?, size: Int, onClick: () -> Unit) {
    val t = Blat.t
    val shape = RoundedCornerShape(BlatTokens.radius)
    Box(
        Modifier.size(size.dp).clip(shape).background(t.card).border(BlatTokens.border, t.primary, shape).clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) androidx.compose.foundation.Image(image, contentDescription = name, modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        // No photo yet: the tile's own person glyph, never a stray letter that reads as a broken image.
        else Text(avatarInitial(name), color = t.primary, fontSize = (size * 0.42f).sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, modifier = Modifier.semantics { contentDescription = name })
    }
}

/** A cream pill with the teal border: the coins chip and the filter chip. */
@Composable
private fun BlatPill(onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    val t = Blat.t
    val shape = RoundedCornerShape(BlatTokens.radius)
    Row(
        Modifier.height(BlatTokens.buttonHSm).clip(shape).background(t.card)
            .border(BlatTokens.border, t.primary, shape).clickable { onClick() }
            .padding(horizontal = BlatTokens.gap),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** The 40 dp corner action: cream tile, teal border, teal glyph. */
@Composable
private fun BlatSquareButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    val t = Blat.t
    val shape = RoundedCornerShape(BlatTokens.radius)
    Box(
        Modifier.size(40.dp).clip(shape).background(t.card).border(BlatTokens.border, t.primary, shape).clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) { content() }
}
