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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.liqa.app.AppViewModel
import com.liqa.app.ConnState
import com.liqa.app.MProfile
import com.liqa.app.MatchFilters
import com.liqa.app.loadGooglePhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Merhaba home: live front-camera canvas, start matching, filters, profile/coins top-right, notices/filters/history top-left. */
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
    val photo by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, profile.profileImage) { value = withContext(Dispatchers.IO) { loadGooglePhoto(profile.profileImage) } }

    Box(Modifier.fillMaxSize()) {
        // Live front camera behind the UI once the permission is granted; the aurora canvas otherwise.
        if (cameraGranted.value) {
            AndroidView(
                factory = { ctx -> org.webrtc.SurfaceViewRenderer(ctx).apply { init(vm.webRtc.eglBase.eglBaseContext, null); setMirror(true); vm.webRtc.init(); vm.webRtc.startLocalMedia(this); vm.webRtc.attachLocalSink(this) } },
                modifier = Modifier.fillMaxSize(),
                onRelease = { vm.webRtc.detachLocalSink(it); it.release() },
            )
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent, Color.Black.copy(alpha = 0.72f)))))
        } else MerhabaCanvas { Spacer(Modifier.fillMaxSize()) }

        MerhabaHomeContent(profile, vm.matchFilters, vm.conn, vm.statusMessage,
            onStart = { if (has()) vm.startSearch() else launcher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)) },
            onRetry = { vm.dismissFailure(); vm.startSearch() },
            onDismissNotice = { vm.dismissFailure(); vm.statusMessage = null },
            onFilters = { showFilters = true }, avatar = photo, onProfile = onProfile, onSupport = onSupport,
            unread = unread, onNotices = onNotices, onFriends = onFriends, onCoins = onCoins, onHistory = onHistory, onPhotoFilters = onPhotoFilters,
            signOut = signOut, deleteAccount = deleteAccount)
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
) {
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val pulse = rememberInfiniteTransition(label = "home")
    val heroScale by pulse.animateFloat(1f, 1.06f, infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "hero")

    Box(Modifier.fillMaxSize()) {
        // Top-right (screen start in RTL): round profile photo, coins beside it.
        Row(Modifier.align(Alignment.TopStart).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                MerhabaRingAvatar(profile.displayName, avatar, size = 46, onClick = onProfile)
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("الدعم") }, onClick = { menu = false; onSupport() })
                    DropdownMenuItem(text = { Text("تسجيل الخروج") }, onClick = { menu = false; signOut() })
                    DropdownMenuItem(text = { Text("حذف حسابي", color = MaterialTheme.colorScheme.error) }, onClick = { menu = false; confirmDelete = true })
                }
            }
            Spacer(Modifier.width(8.dp))
            Surface(onClick = onCoins, shape = RoundedCornerShape(50), color = MerhabaCard, border = androidx.compose.foundation.BorderStroke(2.dp, MerhabaInk)) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Star, contentDescription = "العملات", tint = MerhabaInk, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("0", color = MerhabaInk, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                }
            }
            HomeRoundButton({ menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "القائمة", tint = MerhabaInk, modifier = Modifier.size(20.dp)) }
        }

        // Top-left (screen end in RTL): notifications, camera filters, match history.
        Column(Modifier.align(Alignment.TopEnd).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            HomeRoundButton(onNotices) {
                BadgedBox(badge = { if (unread > 0) Badge(containerColor = MerhabaDanger, contentColor = Color.White) { Text(if (unread > 9) "9+" else unread.toString()) } }) {
                    Icon(Icons.Filled.Notifications, contentDescription = "الإشعارات", tint = MerhabaInk, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            HomeRoundButton(onPhotoFilters) { Icon(Icons.Filled.Face, contentDescription = "فلاتر الكاميرا", tint = MerhabaInk, modifier = Modifier.size(20.dp)) }
            Spacer(Modifier.height(8.dp))
            HomeRoundButton(onHistory) { Icon(Icons.Filled.List, contentDescription = "سجل المطابقة", tint = MerhabaInk, modifier = Modifier.size(20.dp)) }
        }

        // Center: connection notice (if any) and the big start button.
        Column(Modifier.align(Alignment.Center).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (statusMessage != null) {
                Surface(color = MerhabaCard, shape = RoundedCornerShape(16.dp), border = androidx.compose.foundation.BorderStroke(2.dp, MerhabaInk), modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
                    Text(statusMessage, color = MerhabaInk, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
                }
            }
            Box(contentAlignment = Alignment.Center, modifier = Modifier.scale(heroScale)) {
                Box(Modifier.size(184.dp).clip(CircleShape).background(MerhabaCard.copy(alpha = 0.18f)))
                Surface(onClick = onStart, shape = CircleShape, modifier = Modifier.size(136.dp), color = Color.Transparent) {
                    Box(Modifier.fillMaxSize().background(MerhabaPrimary).border(3.dp, MerhabaInk, CircleShape), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = MerhabaInk, modifier = Modifier.size(32.dp))
                            Spacer(Modifier.height(2.dp))
                            Text("ابدأ المطابقة", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaInk, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }

        // Above the bottom bar: match filters button.
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(onClick = onFilters, shape = RoundedCornerShape(50), color = MerhabaCard, border = androidx.compose.foundation.BorderStroke(2.dp, MerhabaInk)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Icon(Icons.Filled.Settings, contentDescription = null, tint = MerhabaInk, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(filterSummary(filters) + if (filters.activeCount > 0) " (${filters.activeCount})" else "", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MerhabaInk)
                }
            }
        }
    }

    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("حذف الحساب") },
        text = { Text("بينحذف حسابك نهائياً بعد 14 يوم. متأكد؟") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; deleteAccount() }) { Text("حذف", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("إلغاء") } },
    )
}


/** Circular cream button used for the home screen's corner actions. */
@Composable
private fun HomeRoundButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.size(42.dp).clip(CircleShape).background(MerhabaCard).border(2.dp, MerhabaInk, CircleShape).clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) { content() }
}
