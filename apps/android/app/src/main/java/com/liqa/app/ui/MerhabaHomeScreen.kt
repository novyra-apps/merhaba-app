package com.liqa.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.liqa.app.AppViewModel
import com.liqa.app.ConnState
import com.liqa.app.MatchFilters
import com.liqa.app.MProfile
import com.liqa.app.loadGooglePhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Merhaba discovery screen: profile summary, preferences, START (a real backend match request), connection status. No coins, posts or fake counts. */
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
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(profile.displayName, avatar, 40.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("مرحبا", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(listOfNotNull(profile.displayName, profile.country).joinToString(" · "), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "القائمة") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(text = { Text("ملفي") }, onClick = { menu = false; onProfile() })
                    DropdownMenuItem(text = { Text(if (unread > 0) "الإشعارات ($unread)" else "الإشعارات") }, onClick = { menu = false; onNotices() })
                    DropdownMenuItem(text = { Text("الأصدقاء") }, onClick = { menu = false; onFriends() })
                    DropdownMenuItem(text = { Text("الدعم") }, onClick = { menu = false; onSupport() })
                    DropdownMenuItem(text = { Text("تسجيل الخروج") }, onClick = { menu = false; signOut() })
                    DropdownMenuItem(text = { Text("حذف الحساب") }, onClick = { menu = false; confirmDelete = true })
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { MatchingContent(filters, conn, statusMessage, onStart, onRetry, onDismissNotice) }
        Button(onClick = onFilters, modifier = Modifier.fillMaxWidth().padding(16.dp).height(46.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface)) {
            Text(if (filters.activeCount > 0) "تفضيلات المطابقة (${filters.activeCount})" else "تفضيلات المطابقة")
        }
    }
    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false }, title = { Text("حذف الحساب؟") },
        text = { Text("سيتوقف حسابك فوراً. عندك 14 يوماً: إذا سجّلت الدخول بجوجل خلالها يرجع حسابك، وبعدها تُحذف بياناتك نهائياً.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; deleteAccount() }) { Text("حذف") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("إلغاء") } })
}
