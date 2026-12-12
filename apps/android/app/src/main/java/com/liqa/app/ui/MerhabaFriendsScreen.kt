package com.liqa.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Add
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

/** Friends and requests in two organized tabs. Empty states point back to starting a call. */
@Composable
fun MerhabaFriendsScreen(
    data: MFriends?, onAccept: (MPeer) -> Unit, onRemove: (MPeer) -> Unit, onBack: () -> Unit, onStartCall: () -> Unit = {},
    onInvite: () -> Unit = {}, inviteBusy: Boolean = false, onClaim: (String) -> Unit = {},
) {
    var tab by remember { mutableStateOf(0) }
    MerhabaScreen("الأصدقاء", onBack = onBack, subtitle = "أضف أصدقاء من شاشة المكالمة") {
        when {
            data == null -> Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = MerhabaPrimary) }
            else -> {
                InviteCard(inviteBusy, onInvite, onClaim)
                Spacer(Modifier.height(12.dp))
                val requests = data.incoming.size + data.outgoing.size
                TabRow(
                    selectedTabIndex = tab,
                    containerColor = androidx.compose.ui.graphics.Color.Transparent,
                    contentColor = MerhabaPrimary,
                    
                    
                ) {
                    Tab(tab == 0, { tab = 0 }) { Text("الأصدقاء (${data.friends.size})", modifier = Modifier.padding(vertical = 12.dp), fontWeight = if (tab == 0) FontWeight.Bold else FontWeight.Normal, color = if (tab == 0) MerhabaPrimary else MaterialTheme.colorScheme.onSurfaceVariant) }
                    Tab(tab == 1, { tab = 1 }) { Text("الطلبات ($requests)", modifier = Modifier.padding(vertical = 12.dp), fontWeight = if (tab == 1) FontWeight.Bold else FontWeight.Normal, color = if (tab == 1) MerhabaPrimary else MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                Spacer(Modifier.height(12.dp))
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (tab == 0) {
                        if (data.friends.isEmpty()) item {
                            MerhabaEmptyState(Icons.Filled.Face, "لا يوجد أصدقاء بعد",
                                "أثناء المكالمة اضغط «إضافة صديق». إذا قبل الطرف الآخر يظهر هنا، وبيظهر شعار «صديق» الذهبي بجانبه بالمكالمات.",
                                "ابدأ مكالمة", onStartCall)
                        }
                        items(data.friends, key = { "fr:" + it.id }) { p ->
                            FriendCard(p, badge = { MerhabaBadge("صديق", MerhabaGold) }) {
                                IconButton(onClick = { onRemove(p) }) { Icon(Icons.Filled.Close, contentDescription = "حذف", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                        }
                    } else {
                        if (data.incoming.isEmpty() && data.outgoing.isEmpty()) item {
                            MerhabaEmptyState(Icons.Filled.Add, "لا طلبات صداقة",
                                "طلبات الصداقة الواردة والمرسلة بتظهر هنا.")
                        }
                        if (data.incoming.isNotEmpty()) {
                            item { MerhabaSectionTitle("واردة (${data.incoming.size})") }
                            items(data.incoming, key = { "in:" + it.id }) { p ->
                                FriendCard(p, badge = null) {
                                    IconButton(onClick = { onAccept(p) }) { Icon(Icons.Filled.Check, contentDescription = "قبول", tint = MerhabaPrimary) }
                                    IconButton(onClick = { onRemove(p) }) { Icon(Icons.Filled.Close, contentDescription = "حذف", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                                }
                            }
                        }
                        if (data.outgoing.isNotEmpty()) {
                            item { MerhabaSectionTitle("مرسلة (${data.outgoing.size})") }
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
    }
}

@Composable
private fun FriendCard(p: MPeer, badge: (@Composable () -> Unit)?, actions: @Composable RowScope.() -> Unit) {
    MerhabaCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            MerhabaRingAvatar(p.displayName, null, 46)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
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
                Text("دعوة صديق", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text("مرحبا بيصير أحلى مع صاحب. ابعتله رابط الدعوة.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onInvite, enabled = !busy, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f)) {
                Text(if (busy) "لحظة…" else "شارك رابط الدعوة", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
            OutlinedButton(onClick = { open = !open }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f)) {
                Text("عندي رمز", fontSize = 13.sp)
            }
        }
        if (open) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = code, onValueChange = { code = it.uppercase().take(8) }, singleLine = true,
                    label = { Text("الرمز") }, modifier = Modifier.weight(1f))
                Button(onClick = { onClaim(code) }, enabled = code.length >= 4, shape = RoundedCornerShape(14.dp)) { Text("إضافة") }
            }
        }
    }
}
