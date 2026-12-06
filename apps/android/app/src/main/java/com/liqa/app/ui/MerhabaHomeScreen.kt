package com.liqa.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.liqa.app.AppViewModel
import com.liqa.app.ConnState
import com.liqa.app.MProfile
import com.liqa.app.MatchFilters
import com.liqa.app.loadGooglePhoto
import com.liqa.app.loadGooglePhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Merhaba discovery screen: greeting header, hero start button with a pulse, filter chips, quick actions. */
@Composable
fun MerhabaHomeScreen(vm: AppViewModel, profile: MProfile, signOut: () -> Unit, deleteAccount: () -> Unit, onProfile: () -> Unit = {}, onSupport: () -> Unit = {}, unread: Int = 0, onNotices: () -> Unit = {}, onFriends: () -> Unit = {}) {
    val context = LocalContext.current
    var showFilters by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { g ->
        if (g[Manifest.permission.CAMERA] == true && g[Manifest.permission.RECORD_AUDIO] == true) vm.startSearch()
    }
    fun has() = listOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO).all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    val photo by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, profile.profileImage) { value = withContext(Dispatchers.IO) { loadGooglePhoto(profile.profileImage) } }
    MerhabaHomeContent(profile, vm.matchFilters, vm.conn, vm.statusMessage,
        onStart = { if (has()) vm.startSearch() else launcher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)) },
        onRetry = { vm.dismissFailure(); vm.startSearch() },
        onDismissNotice = { vm.dismissFailure(); vm.statusMessage = null },
        onFilters = { showFilters = true }, avatar = photo, onProfile = onProfile, onSupport = onSupport, unread = unread, onNotices = onNotices, onFriends = onFriends, signOut = signOut, deleteAccount = deleteAccount)
    if (showFilters) MatchFiltersDialog(vm.matchFilters, profile.country, { vm.updateFilters(it) }, { showFilters = false })
}

/** Stateless layout, so it can be rendered in tests without a ViewModel. */
@Composable
fun MerhabaHomeContent(
    profile: MProfile, filters: MatchFilters, conn: ConnState, statusMessage: String?,
    onStart: () -> Unit, onRetry: () -> Unit, onDismissNotice: () -> Unit, onFilters: () -> Unit,
    onProfile: () -> Unit, onSupport: () -> Unit, signOut: () -> Unit, deleteAccount: () -> Unit,
    avatar: androidx.compose.ui.graphics.ImageBitmap? = null, unread: Int = 0, onNotices: () -> Unit = {}, onFriends: () -> Unit = {},
) {
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    MerhabaCanvas {
        Column(Modifier.fillMaxSize()) {
            // Header: who I am, bell with unread, menu
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).clickable(onClick = onProfile), verticalAlignment = Alignment.CenterVertically) {
                    MerhabaRingAvatar(profile.displayName, avatar, 44)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("أهلاً، ${profile.displayName}", style = MaterialTheme.typography.titleLarge, maxLines = 1)
                        Text(listOfNotNull(profile.country?.let { countryName(it) }, profile.language?.let { "لغتك: $it" }).joinToString(" · ").ifBlank { "أكمل ملفك الشخصي" },
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
                Box {
                    IconButton(onClick = onNotices) { Icon(Icons.Filled.Notifications, contentDescription = "الإشعارات", tint = MaterialTheme.colorScheme.onSurface) }
                    if (unread > 0) Box(Modifier.align(Alignment.TopStart).offset(x = 6.dp, y = 6.dp).clip(CircleShape).background(MerhabaGold).padding(horizontal = 5.dp, vertical = 1.dp)) {
                        Text(if (unread > 9) "9+" else unread.toString(), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF3A2A05))
                    }
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "القائمة", tint = MaterialTheme.colorScheme.onSurface) }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text("ملفي") }, onClick = { menu = false; onProfile() })
                        DropdownMenuItem(text = { Text("الأصدقاء") }, onClick = { menu = false; onFriends() })
                        DropdownMenuItem(text = { Text("الدعم") }, onClick = { menu = false; onSupport() })
                        DropdownMenuItem(text = { Text("تسجيل الخروج") }, onClick = { menu = false; signOut() })
                        DropdownMenuItem(text = { Text("حذف الحساب") }, onClick = { menu = false; confirmDelete = true })
                    }
                }
            }

            if (conn.failure != null || statusMessage != null) {
                Box(Modifier.padding(horizontal = 20.dp)) { ConnectionNotice(conn, statusMessage, onRetry, onDismissNotice) }
                Spacer(Modifier.height(8.dp))
            }

            // Hero: pulsing start
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(contentAlignment = Alignment.Center) {
                        MerhabaPulseRing(168)
                        Box(Modifier.size(208.dp).background(MerhabaPrimary.copy(alpha = 0.10f), CircleShape))
                        Box(Modifier.size(186.dp).background(MerhabaPrimary.copy(alpha = 0.14f), CircleShape))
                        Box(
                            Modifier.size(160.dp).background(MerhabaGradient, CircleShape).clickable(onClick = onStart),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color(0xFF06251D), modifier = Modifier.size(30.dp))
                                Spacer(Modifier.height(4.dp))
                                Text("ابدأ الدردشة", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color(0xFF06251D))
                            }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Surface(onClick = onFilters, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)) {
                            Icon(Icons.Filled.Settings, contentDescription = null, tint = MerhabaPrimary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(filterSummary(filters) + if (filters.activeCount > 0) " (${filters.activeCount})" else "", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("سيُطلب إذن الكاميرا والميكروفون عند أول استخدام", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                }
            }

            // Quick actions
            Row(Modifier.fillMaxWidth().padding(horizontal = 32.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                MerhabaIconTile(Icons.Filled.Face, "الأصدقاء", onFriends)
                MerhabaIconTile(Icons.Filled.Notifications, "الإشعارات", onNotices, tint = MerhabaGold, badge = unread)
                MerhabaIconTile(Icons.Filled.Settings, "الفلاتر", onFilters)
                MerhabaIconTile(Icons.Filled.MailOutline, "الدعم", onSupport)
            }
            Spacer(Modifier.height(14.dp))
            Box(Modifier.padding(horizontal = 20.dp)) { SafetyCard() }
            Spacer(Modifier.height(14.dp))
        }
    }
    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false }, title = { Text("حذف الحساب؟") },
        text = { Text("سيتوقف حسابك فوراً. عندك 14 يوماً: إذا سجّلت الدخول بجوجل خلالها يرجع حسابك، وبعدها تُحذف بياناتك نهائياً.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; deleteAccount() }) { Text("حذف") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("إلغاء") } })
}
