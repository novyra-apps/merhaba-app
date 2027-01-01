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
import com.liqa.app.Str
import com.liqa.app.R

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
        Text(Str.s(R.string.merhabasocials_034), fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        SubTabs(listOf(Str.s(R.string.merhabasocials_035), Str.s(R.string.merhabafriends_001) + if (friends.incoming.isNotEmpty()) " (${friends.incoming.size})" else ""), tab) { tab = it }
        if (tab == 0) {
            StateBox(state, chats.isEmpty(), Str.s(R.string.messagesui_001), onRefresh) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(chats) { c ->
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
            StateBox(state, empty, Str.s(R.string.messagesui_002), onRefresh) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (friends.incoming.isNotEmpty()) item { Text(Str.s(R.string.messagesui_003), fontWeight = FontWeight.SemiBold) }
                    items(friends.incoming) { u -> FriendRow(u, images, onNeedAvatar) { TextButton(onClick = { onAccept(u) }) { Text(Str.s(R.string.push_025)) }; TextButton(onClick = { onRemove(u) }) { Text(Str.s(R.string.declinecallrec_001)) } } }
                    if (friends.friends.isNotEmpty()) item { Text(Str.s(R.string.merhabafriends_001), fontWeight = FontWeight.SemiBold) }
                    items(friends.friends) { u -> FriendRow(u, images, onNeedAvatar) { TextButton(onClick = { onOpen(u) }) { Text(Str.s(R.string.callui_044)) }; TextButton(onClick = { onRemove(u) }) { Text(Str.s(R.string.messagesui_004)) } } }
                    if (friends.outgoing.isNotEmpty()) item { Text(Str.s(R.string.messagesui_005), fontWeight = FontWeight.SemiBold) }
                    items(friends.outgoing) { u -> FriendRow(u, images, onNeedAvatar) { TextButton(onClick = { onRemove(u) }) { Text(Str.s(R.string.messagesui_006)) } } }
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
            if (messages.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(Str.s(R.string.messagesui_007), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(messages) { m ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.mine) Arrangement.Start else Arrangement.End) {
                        Box(Modifier.widthIn(max = 280.dp).background(if (m.mine) LiqaPrimary else MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(m.text, fontSize = 15.sp, color = if (m.mine) MerhabaOnPrimary else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = text, onValueChange = { text = it.take(500) }, placeholder = { Text(Str.s(R.string.merhabasocials_061)) }, modifier = Modifier.weight(1f), maxLines = 3)
            Spacer(Modifier.width(8.dp))
            Button(onClick = { onSend(text); text = "" }, enabled = text.isNotBlank()) { Text(Str.s(R.string.callui_034)) }
        }
        TextButton(onClick = onRefresh, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text(Str.s(R.string.merhabamyprofi_009), fontSize = 12.sp) }
    }
}
