package com.liqa.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liqa.app.*

/** Messages: chats list and a Friends tab (with incoming requests). */
@Composable
fun MessagesContent(
    chats: List<ChatSummary>,
    friends: FriendLists,
    state: Load,
    images: Map<String, ImageBitmap>,
    initialTab: Int = 0,
    onRefresh: () -> Unit,
    onOpen: (PublicUser) -> Unit,
    onAccept: (PublicUser) -> Unit,
    onRemove: (PublicUser) -> Unit,
    onNeedAvatar: (String) -> Unit,
) {
    var tab by remember { mutableStateOf(initialTab) }
    Column(Modifier.fillMaxSize()) {
        Text("الرسائل", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        SubTabs(listOf("الدردشات", "الأصدقاء" + if (friends.incoming.isNotEmpty()) " (${friends.incoming.size})" else ""), tab) { tab = it }
        if (tab == 0) {
            StateBox(state, chats.isEmpty(), "لا توجد دردشات. أضف أصدقاء من المنشورات لتبدأ المراسلة.", onRefresh) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(chats, key = { it.with?.id ?: it.at }) { c ->
                        val u = c.with
                        if (u != null) {
                            LaunchedEffect(u.id) { onNeedAvatar(u.id) }
                            SectionCard(Modifier.clickable { onOpen(u) }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Avatar(u.displayName, images["u:${u.id}"], 42.dp); Spacer(Modifier.width(10.dp))
                                    Column { Text(u.displayName, fontWeight = FontWeight.SemiBold); Text(c.last, fontSize = 13.sp, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val empty = friends.friends.isEmpty() && friends.incoming.isEmpty() && friends.outgoing.isEmpty()
            StateBox(state, empty, "لا أصدقاء بعد.", onRefresh) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (friends.incoming.isNotEmpty()) item { Text("طلبات صداقة", fontWeight = FontWeight.SemiBold) }
                    items(friends.incoming, key = { "i" + it.id }) { u -> FriendRow(u, images, onNeedAvatar) { TextButton(onClick = { onAccept(u) }) { Text("قبول") }; TextButton(onClick = { onRemove(u) }) { Text("رفض") } } }
                    if (friends.friends.isNotEmpty()) item { Text("الأصدقاء", fontWeight = FontWeight.SemiBold) }
                    items(friends.friends, key = { "f" + it.id }) { u -> FriendRow(u, images, onNeedAvatar) { TextButton(onClick = { onOpen(u) }) { Text("مراسلة") }; TextButton(onClick = { onRemove(u) }) { Text("إزالة") } } }
                    if (friends.outgoing.isNotEmpty()) item { Text("طلبات مرسلة", fontWeight = FontWeight.SemiBold) }
                    items(friends.outgoing, key = { "o" + it.id }) { u -> FriendRow(u, images, onNeedAvatar) { TextButton(onClick = { onRemove(u) }) { Text("إلغاء الطلب") } } }
                }
            }
        }
    }
}

@Composable
private fun FriendRow(u: PublicUser, images: Map<String, ImageBitmap>, onNeedAvatar: (String) -> Unit, actions: @Composable RowScope.() -> Unit) {
    LaunchedEffect(u.id) { onNeedAvatar(u.id) }
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(u.displayName, images["u:${u.id}"], 40.dp); Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) { Text(u.displayName, fontWeight = FontWeight.SemiBold); Text(userLine(u), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            actions()
        }
    }
}

@Composable
fun ThreadContent(with: PublicUser, messages: List<ChatMessage>, onBack: () -> Unit, onSend: (String) -> Unit, onRefresh: () -> Unit) {
    var text by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().imePadding()) {
        ScreenTitle(with.displayName, onBack)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (messages.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("ابدأ المحادثة.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(messages, key = { it.id }) { m ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.mine) Arrangement.Start else Arrangement.End) {
                        Box(Modifier.widthIn(max = 280.dp).background(if (m.mine) LiqaPrimary else MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(m.text, fontSize = 15.sp, color = if (m.mine) androidx.compose.ui.graphics.Color.White else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = text, onValueChange = { text = it.take(500) }, placeholder = { Text("اكتب رسالة") }, modifier = Modifier.weight(1f), maxLines = 3)
            Spacer(Modifier.width(8.dp))
            Button(onClick = { onSend(text); text = "" }, enabled = text.isNotBlank()) { Text("إرسال") }
        }
        TextButton(onClick = onRefresh, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("تحديث", fontSize = 12.sp) }
    }
}
