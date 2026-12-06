package com.liqa.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liqa.app.MFriends
import com.liqa.app.MPeer

/** Friends, incoming requests (accept/decline) and my sent requests (cancel). */
@Composable
fun MerhabaFriendsScreen(data: MFriends?, onAccept: (MPeer) -> Unit, onRemove: (MPeer) -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("الأصدقاء", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        when {
            data == null -> CircularProgressIndicator()
            else -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (data.incoming.isNotEmpty()) {
                    item { Text("طلبات صداقة واردة", fontWeight = FontWeight.Bold) }
                    items(data.incoming, key = { "in:" + it.id }) { p ->
                        FriendCard(p) {
                            TextButton(onClick = { onAccept(p) }) { Text("قبول") }
                            TextButton(onClick = { onRemove(p) }) { Text("حذف") }
                        }
                    }
                }
                item { Text("الأصدقاء", fontWeight = FontWeight.Bold) }
                if (data.friends.isEmpty() && data.incoming.isEmpty() && data.outgoing.isEmpty()) {
                    item { Text("لا يوجد أصدقاء بعد. أرسل طلب صداقة من شاشة المكالمة.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                items(data.friends, key = { "fr:" + it.id }) { p ->
                    FriendCard(p) { TextButton(onClick = { onRemove(p) }) { Text("حذف") } }
                }
                if (data.outgoing.isNotEmpty()) {
                    item { Text("طلبات مرسلة", fontWeight = FontWeight.Bold) }
                    items(data.outgoing, key = { "out:" + it.id }) { p ->
                        FriendCard(p) { TextButton(onClick = { onRemove(p) }) { Text("إلغاء") } }
                    }
                }
            }
        }
        TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("رجوع") }
    }
}

@Composable
private fun FriendCard(p: MPeer, actions: @Composable RowScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text(p.displayName, fontWeight = FontWeight.Bold)
                if (!p.bio.isNullOrBlank()) Text(p.bio, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(content = actions)
        }
    }
}
