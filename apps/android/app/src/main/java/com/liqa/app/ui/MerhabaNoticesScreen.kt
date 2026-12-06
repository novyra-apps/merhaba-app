package com.liqa.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liqa.app.MNotice

/** Account notices (warnings, sanctions, appeal decisions). Shown only inside the app, so nothing sensitive reaches the lock screen. */
@Composable
fun MerhabaNoticesScreen(items: List<MNotice>?, onBack: () -> Unit) {
    MerhabaScreen("الإشعارات", onBack = onBack) {
        when {
            items == null -> Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = MerhabaPrimary) }
            items.isEmpty() -> MerhabaCard { Text("لا توجد إشعارات.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            else -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(items, key = { it.id }) { n ->
                    MerhabaCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (!n.read) { Badge(containerColor = MerhabaGold) {}; Spacer(Modifier.width(8.dp)) }
                            Text(n.title, fontWeight = if (n.read) FontWeight.Normal else FontWeight.Bold)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(n.message, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        Text(n.createdAt.take(16).replace('T', ' '), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
