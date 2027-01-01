package com.liqa.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liqa.app.MFriends
import com.liqa.app.MPeer
import com.liqa.app.Str
import com.liqa.app.R

/** Friends and requests in two organized tabs. Empty states point back to starting a call. */
@Composable
fun MerhabaFriendsScreen(
    data: MFriends?, onAccept: (MPeer) -> Unit, onRemove: (MPeer) -> Unit, onBack: () -> Unit, onStartCall: () -> Unit = {},
    onInvite: () -> Unit = {}, inviteBusy: Boolean = false, onClaim: (String) -> Unit = {},
    onMessage: (MPeer) -> Unit = {},
    onOpenProfile: (MPeer) -> Unit = {},
) {
    var tab by remember { mutableStateOf(0) }
    MerhabaScreen(Str.s(R.string.merhabafriends_001), onBack = onBack, subtitle = Str.s(R.string.merhabafriends_002)) {
        when {
            data == null -> Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = MerhabaPrimary) }
            else -> {
                InviteCard(inviteBusy, onInvite, onClaim)
                Spacer(Modifier.height(12.dp))
                val requests = data.incoming.size + data.outgoing.size
                MerhabaSubTabs(
                    listOf(Str.f(R.string.fmt_friends_tab, data.friends.size), Str.f(R.string.fmt_requests_tab, requests)),
                    tab,
                ) { tab = it }
                Spacer(Modifier.height(12.dp))
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (tab == 0) {
                        if (data.friends.isEmpty()) item {
                            MerhabaEmptyState(Icons.Filled.Face, Str.s(R.string.merhabafriends_003),
                                Str.s(R.string.merhabafriends_004),
                                Str.s(R.string.merhabafriends_005), onStartCall)
                        }
                        items(data.friends) { p ->
                            FriendCard(p, badge = { MerhabaBadge(Str.s(R.string.push_023), MerhabaGold) }, onOpen = { onOpenProfile(p) }) {
                                IconButton(onClick = { onMessage(p) }) { Icon(Icons.Filled.MailOutline, contentDescription = Str.s(R.string.callui_044), tint = MerhabaPrimary) }
                                IconButton(onClick = { onRemove(p) }) { Icon(Icons.Filled.Close, contentDescription = Str.s(R.string.merhabafriends_006), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                        }
                    } else {
                        if (data.incoming.isEmpty() && data.outgoing.isEmpty()) item {
                            MerhabaEmptyState(Icons.Filled.Add, Str.s(R.string.merhabafriends_007),
                                Str.s(R.string.merhabafriends_008))
                        }
                        if (data.incoming.isNotEmpty()) {
                            item { MerhabaSectionTitle(Str.f(R.string.fmt_incoming, data.incoming.size)) }
                            items(data.incoming) { p ->
                                FriendCard(p, badge = null, onOpen = { onOpenProfile(p) }) {
                                    IconButton(onClick = { onAccept(p) }) { Icon(Icons.Filled.Check, contentDescription = Str.s(R.string.push_025), tint = MerhabaPrimary) }
                                    IconButton(onClick = { onRemove(p) }) { Icon(Icons.Filled.Close, contentDescription = Str.s(R.string.merhabafriends_006), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                                }
                            }
                        }
                        if (data.outgoing.isNotEmpty()) {
                            item { MerhabaSectionTitle(Str.f(R.string.fmt_outgoing, data.outgoing.size)) }
                            items(data.outgoing) { p ->
                                FriendCard(p, badge = { MerhabaBadge(Str.s(R.string.merhabafriends_009), MerhabaMuted) }, onOpen = { onOpenProfile(p) }) {
                                    TextButton(onClick = { onRemove(p) }) { Text(Str.s(R.string.callui_050), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FriendCard(p: MPeer, badge: (@Composable () -> Unit)?, onOpen: () -> Unit = {}, actions: @Composable RowScope.() -> Unit) {
    MerhabaCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            MerhabaRingAvatar(p.displayName, null, 46, onClick = onOpen)
            Spacer(Modifier.width(12.dp))
            // Tapping the name opens the person's page: their profile, their posts, report and block.
            Column(Modifier.weight(1f).clickable { onOpen() }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(p.displayName, fontWeight = FontWeight.Bold)
                    badge?.invoke()
                }
                val sub = listOfNotNull(p.country?.let { countryName(it) }, p.bio?.takeIf { it.isNotBlank() }).joinToString(" · ")
                if (sub.isNotBlank()) Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            Row(content = actions, verticalAlignment = Alignment.CenterVertically)
        }
    }
}

/** Bring a second person in: share a link, or paste a code someone sent you. */
@Composable
private fun InviteCard(busy: Boolean, onInvite: () -> Unit, onClaim: (String) -> Unit) {
    var code by remember { mutableStateOf("") }
    var open by remember { mutableStateOf(false) }
    MerhabaCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Add, contentDescription = null, tint = MerhabaPrimary)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(Str.s(R.string.merhabafriends_010), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text(Str.s(R.string.merhabafriends_011), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onInvite, enabled = !busy, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f)) {
                Text(if (busy) Str.s(R.string.merhabafriends_012) else Str.s(R.string.mainactivity_009), fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
            OutlinedButton(onClick = { open = !open }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f)) {
                Text(Str.s(R.string.merhabafriends_013), fontSize = 13.sp)
            }
        }
        if (open) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = code, onValueChange = { code = it.uppercase().take(8) }, singleLine = true,
                    label = { Text(Str.s(R.string.merhabafriends_014)) }, modifier = Modifier.weight(1f))
                Button(onClick = { onClaim(code) }, enabled = code.length >= 4, shape = RoundedCornerShape(14.dp)) { Text(Str.s(R.string.merhabafriends_015)) }
            }
        }
    }
}
