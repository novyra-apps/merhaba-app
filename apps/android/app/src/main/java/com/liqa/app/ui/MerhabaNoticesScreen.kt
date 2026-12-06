package com.liqa.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liqa.app.MNotice

/** Account notices (warnings, sanctions, friend activity). Shown only inside the app, so nothing sensitive reaches the lock screen. */
@Composable
fun MerhabaNoticesScreen(items: List<MNotice>?, onBack: () -> Unit) {
    MerhabaScreen("الإشعارات", onBack = onBack) {
        when {
            items == null -> Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = MerhabaPrimary) }
            items.isEmpty() -> MerhabaEmptyState(Icons.Filled.Notifications, "لا توجد إشعارات", "طلبات الصداقة وقرارات الإشراف على حسابك بتظهر هنا.")
            else -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(items, key = { it.id }) { n ->
                    val (icon, tint) = when (n.type) {
                        "friend_request" -> Icons.Filled.Add to MerhabaPrimary
                        "friend_accepted" -> Icons.Filled.Star to MerhabaGold
                        "sanction", "warning" -> Icons.Filled.Warning to MaterialTheme.colorScheme.error
                        "appeal" -> Icons.Filled.Warning to MerhabaGold
                        else -> Icons.Filled.Notifications to MerhabaPrimary
                    }
                    MerhabaCard {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(42.dp).clip(CircleShape).background(tint.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (!n.read) { Box(Modifier.size(8.dp).clip(CircleShape).background(MerhabaGold)); Spacer(Modifier.width(6.dp)) }
                                    Text(n.title, fontWeight = if (n.read) FontWeight.Normal else FontWeight.Bold, fontSize = 15.sp)
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(n.message, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(3.dp))
                                Text(n.createdAt.take(16).replace('T', ' '), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
