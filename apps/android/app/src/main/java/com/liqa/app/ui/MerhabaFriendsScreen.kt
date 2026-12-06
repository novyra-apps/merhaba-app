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
import com.liqa.app.MFriends
import com.liqa.app.MPeer

/** Friends, incoming requests (accept/decline) and my sent requests (cancel). */
@Composable
fun MerhabaFriendsScreen(data: MFriends?, onAccept: (MPeer) -> Unit, onRemove: (MPeer) -> Unit, onBack: () -> Unit) {
    MerhabaScreen("الأصدقاء", onBack = onBack, subtitle = "أضف أصدقاء من شاشة المكالمة") {
        when {
            data == null -> Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = MerhabaPrimary) }
            else -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (data.incoming.isNotEmpty()) {
                    item { SectionTitle("طلبات صداقة واردة (${data.incoming.size})") }
                    items(data.incoming, key = { "in:" + it.id }) { p ->
                        FriendCard(p, badge = null) {
                            TextButton(onClick = { onAccept(p) }) { Text("قبول", color = MerhabaPrimary, fontWeight = FontWeight.Bold) }
                            TextButton(onClick = { onRemove(p) }) { Text("حذف", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                }
                item { SectionTitle("الأصدقاء (${data.friends.size})") }
                if (data.friends.isEmpty() && data.incoming.isEmpty() && data.outgoing.isEmpty()) {
                    item {
                        MerhabaCard {
                            Text("لا يوجد أصدقاء بعد.", fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(4.dp))
                            Text("أثناء المكالمة اضغط «إضافة صديق»، وإذا قبل الطرف الآخر يظهر هنا وبيظهر شعار «صديق» بجانبه بالمكالمات الجاية.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                items(data.friends, key = { "fr:" + it.id }) { p ->
                    FriendCard(p, badge = { MerhabaBadge("صديق", MerhabaGold) }) {
                        TextButton(onClick = { onRemove(p) }) { Text("حذف", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
                if (data.outgoing.isNotEmpty()) {
                    item { SectionTitle("طلبات مرسلة (${data.outgoing.size})") }
                    items(data.outgoing, key = { "out:" + it.id }) { p ->
                        FriendCard(p, badge = { MerhabaBadge("بانتظار القبول", MerhabaMuted) }) {
                            TextButton(onClick = { onRemove(p) }) { Text("إلغاء", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
}

@Composable
private fun FriendCard(p: MPeer, badge: (@Composable () -> Unit)?, actions: @Composable RowScope.() -> Unit) {
    MerhabaCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Avatar(p.displayName, null, 44.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(p.displayName, fontWeight = FontWeight.Bold)
                    badge?.invoke()
                }
                if (!p.bio.isNullOrBlank()) Text(p.bio, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            Row(content = actions)
        }
    }
}
