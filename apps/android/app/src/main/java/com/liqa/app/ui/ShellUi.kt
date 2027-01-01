package com.liqa.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liqa.app.Tab
import com.liqa.app.Str
import com.liqa.app.R

/**
 * Home shell: top bar (profile button, coins, notifications, photo filters), the section content,
 * the matching-filters button above the bottom bar (matching section only), and the bottom bar
 * with Posts, Matching (centre, main) and Messages.
 */
@Composable
fun ShellScaffold(
    displayName: String,
    avatar: ImageBitmap?,
    coins: Int,
    unread: Int,
    filterCount: Int,
    tab: Tab,
    onTab: (Tab) -> Unit,
    onProfile: () -> Unit,
    onCoins: () -> Unit,
    onNotifications: () -> Unit,
    onPhotoFilters: () -> Unit,
    onFilters: () -> Unit,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clickable(onClick = onProfile), verticalAlignment = Alignment.CenterVertically) {
                Avatar(displayName, avatar, 40.dp)
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(displayName.ifBlank { Str.s(R.string.shellui_001) }, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(Str.s(R.string.merhabahomescr_002), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            AssistChip(onClick = onCoins, label = { Text("$coins", fontSize = 13.sp) }, leadingIcon = { Icon(Icons.Filled.Star, Str.s(R.string.merhabahomescr_003), tint = LiqaGold, modifier = Modifier.size(16.dp)) })
            IconButton(onClick = onPhotoFilters) { Icon(Icons.Filled.Edit, contentDescription = Str.s(R.string.shellui_002)) }
            BadgedBox(badge = { if (unread > 0) Badge { Text("$unread") } }) {
                IconButton(onClick = onNotifications) { Icon(Icons.Filled.Notifications, contentDescription = Str.s(R.string.merhabahomescr_005)) }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
        if (tab == Tab.Matching) {
            Button(
                onClick = onFilters,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).height(46.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface),
            ) { Text(if (filterCount > 0) "فلاتر المطابقة ($filterCount)" else Str.s(R.string.matchingui_008), fontSize = 15.sp) }
        }
        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
            NavigationBarItem(selected = tab == Tab.Posts, onClick = { onTab(Tab.Posts) }, icon = { Icon(Icons.Filled.List, null) }, label = { Text(Str.s(R.string.merhabasocials_007)) })
            NavigationBarItem(selected = tab == Tab.Matching, onClick = { onTab(Tab.Matching) }, icon = { Icon(Icons.Filled.PlayArrow, null) }, label = { Text(Str.s(R.string.shellui_003), fontWeight = FontWeight.Bold) })
            NavigationBarItem(selected = tab == Tab.Messages, onClick = { onTab(Tab.Messages) }, icon = { Icon(Icons.Filled.Email, null) }, label = { Text(Str.s(R.string.merhabasocials_034)) })
        }
    }
}
