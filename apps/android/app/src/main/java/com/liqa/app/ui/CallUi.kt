package com.liqa.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liqa.app.CallMsg
import com.liqa.app.CallPhase
import com.liqa.app.CallWire
import com.liqa.app.ChatLine
import com.liqa.app.GiftBurst
import com.liqa.app.HeartFx
import com.liqa.app.PeerInfo
import com.liqa.app.flagEmoji
import com.liqa.app.genderMark

/** Seconds of "connecting" after which the call screen offers to skip to someone else. */
const val SLOW_CALL_SECONDS = 15

val ReportReasons = listOf("محتوى مخالف", "تحرش أو إساءة", "قاصر", "احتيال", "سبب آخر")

fun callOverlayTitle(phase: CallPhase, peerName: String): String? = when (phase) {
    CallPhase.Connected -> null
    CallPhase.PeerLeft -> "غادر الطرف الآخر"
    CallPhase.Connecting -> "جارِ الاتصال بـ ${peerName.ifBlank { "الطرف الآخر" }}..."
    CallPhase.Idle -> "ندور على شخص جديد..."
}

fun callOverlayHint(phase: CallPhase, slow: Boolean): String? = when {
    phase == CallPhase.PeerLeft -> "ننتقل تلقائياً لشخص آخر."
    phase == CallPhase.Connecting && slow -> "الاتصال بطيء. انتظر قليلاً أو انتقل لشخص آخر."
    phase == CallPhase.Connecting -> "ننتظر ظهور الفيديو."
    else -> null
}

/** "Sara، 24 ♀ 🇹🇷": the one-line identity shown on top of the call. Age and flag appear only when the server sent them. */
fun peerHeadline(peer: PeerInfo, fallbackName: String): String {
    val name = peer.name.ifBlank { fallbackName.ifBlank { "ضيف" } }
    val parts = mutableListOf<String>()
    if (peer.age > 0) parts += peer.age.toString()
    genderMark(peer.gender).takeIf { it.isNotEmpty() }?.let { parts += it }
    flagEmoji(peer.country).takeIf { it.isNotEmpty() }?.let { parts += it }
    return if (parts.isEmpty()) name else name + "، " + parts.joinToString(" ")
}

private val Dark = Color(0xE6152019)

/** Elegant full-screen wait while looking for someone: radar rings, your avatar, rotating tips, timer. */
@Composable
fun WaitingScreen(title: String, hint: String, myName: String, avatar: ImageBitmap?, onCancel: () -> Unit, showTips: Boolean = true, stateLine: String? = null) {
    var elapsed by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1000); elapsed++ } }
    val tips = remember { listOf("ابتسم، أول ثانيتين تحدد الانطباع.", "تقدر تضيف صديق إذا ارتحت للشخص.", "اسحب يميناً أو اضغط «التالي» للانتقال.", "أي إساءة: اضغط «إبلاغ» وننتقل لغيره.") }
    val tip = tips[(elapsed / 4) % tips.size]
    val t = rememberInfiniteTransition(label = "radar")
    val p1 = t.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart), label = "p1")
    val p2 = t.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, delayMillis = 870, easing = LinearEasing), RepeatMode.Restart), label = "p2")
    val p3 = t.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, delayMillis = 1740, easing = LinearEasing), RepeatMode.Restart), label = "p3")
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0C1411), Color(0xFF123B30), Color(0xFF0C1411)))),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(28.dp)) {
            Box(Modifier.size(300.dp), contentAlignment = Alignment.Center) {
                listOf(p1, p2, p3).forEach { p ->
                    val v = p.value
                    Box(Modifier.size((110 + 190 * v).dp).alpha((1f - v) * 0.55f).border(2.dp, MerhabaPrimary, CircleShape))
                }
                Box(Modifier.size(118.dp).clip(CircleShape).background(Brush.linearGradient(listOf(MerhabaPrimary, MerhabaGold))).padding(4.dp)) {
                    Box(Modifier.size(110.dp).clip(CircleShape).background(Color(0xFF152019))) { Avatar(myName, avatar, size = 110.dp) }
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(title, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = Color.White, textAlign = TextAlign.Center)
            if (hint.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(hint, fontSize = 13.sp, color = Color(0xCCFFFFFF), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
            if (stateLine != null) {
                Spacer(Modifier.height(12.dp))
                Surface(color = Color(0x33FFFFFF), shape = RoundedCornerShape(14.dp)) {
                    Text(stateLine, fontSize = 12.sp, color = MerhabaPrimary, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(String.format(java.util.Locale.ROOT, "%d:%02d", elapsed / 60, elapsed % 60), fontSize = 15.sp, color = MerhabaMuted)
            if (showTips) {
                Spacer(Modifier.height(22.dp))
                Surface(color = Color(0x33FFFFFF), shape = RoundedCornerShape(16.dp)) {
                    Text(tip, fontSize = 13.sp, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
                }
            }
            Spacer(Modifier.height(30.dp))
            Button(onClick = onCancel, shape = RoundedCornerShape(16.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0x33FFFFFF), contentColor = Color.White)) {
                Text("إلغاء", fontSize = 15.sp, modifier = Modifier.padding(horizontal = 16.dp))
            }
        }
    }
}

@Composable
private fun RoundAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit, tint: Color = Dark, size: Int = 50, badge: Int = 0, testTag: String = "") {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onClick).padding(2.dp)) {
        Box(contentAlignment = Alignment.TopEnd) {
            Box(Modifier.size(size.dp).clip(CircleShape).background(tint), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size((size * 0.46f).dp))
            }
            if (badge > 0) Box(Modifier.size(18.dp).clip(CircleShape).background(MerhabaDanger), contentAlignment = Alignment.Center) {
                Text(if (badge > 9) "9+" else badge.toString(), fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
        Text(label, fontSize = 10.sp, color = Color.White, maxLines = 1, modifier = Modifier.padding(top = 3.dp))
    }
}

/**
 * The whole call screen drawn over the video. The other person is full screen (the [remote] slot);
 * your own camera is the small box at the top-right ([selfView]). Sides: add friend, gift, report,
 * flip camera. Bottom bar: next, camera, mic, text chat, exit.
 */
@Composable
fun CallChrome(
    phase: CallPhase,
    peer: PeerInfo,
    peerName: String,
    seconds: Int,
    micOn: Boolean,
    camOn: Boolean,
    remoteCamOn: Boolean,
    slow: Boolean,
    notice: String?,
    chat: List<ChatLine>,
    chatUnread: Int,
    chatOpen: Boolean,
    gift: GiftBurst?,
    hearts: List<HeartFx> = emptyList(),
    myName: String,
    myAvatar: ImageBitmap?,
    remote: @Composable () -> Unit,
    selfView: (@Composable () -> Unit)? = null,
    peerAvatar: ImageBitmap? = null,
    onMic: () -> Unit,
    onCam: () -> Unit,
    onFlip: () -> Unit,
    onNext: () -> Unit,
    onEnd: () -> Unit,
    onChat: () -> Unit,
    onSendChat: (String) -> Unit,
    onFriend: () -> Unit,
    friendStatus: String = "none",
    onGift: () -> Unit,
    onReport: () -> Unit,
    onProfile: () -> Unit,
    filter: com.liqa.app.MFilter = com.liqa.app.MFilter.NONE,
    showFilters: Boolean = false,
    onToggleFilters: (() -> Unit)? = null,
    onFilter: (com.liqa.app.MFilter) -> Unit = {},
) {
    Box(Modifier.fillMaxSize()) {
        // The other person fills the screen behind the chrome.
        if (phase == CallPhase.Connected && remoteCamOn) remote()
        else Box(Modifier.fillMaxSize().background(Color(0xFF0A100D)), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(28.dp)) {
                if (phase == CallPhase.Connected) {
                    Avatar(peer.name.ifBlank { peerName }, peerAvatar, size = 96.dp)
                    Spacer(Modifier.height(12.dp))
                    Text("الكاميرا مطفأة", color = MerhabaMuted, fontSize = 13.sp)
                } else {
                    if (phase != CallPhase.PeerLeft) CircularProgressIndicator(color = MerhabaPrimary, modifier = Modifier.size(34.dp), strokeWidth = 3.dp)
                    Spacer(Modifier.height(12.dp))
                    Text(callOverlayTitle(phase, peerName) ?: "", color = Color.White, fontSize = 15.sp, textAlign = TextAlign.Center)
                    callOverlayHint(phase, slow)?.let { Text(it, color = Color(0xB3FFFFFF), fontSize = 12.sp, textAlign = TextAlign.Center) }
                }
            }
        }

        // Your own camera: small box at the top-right of the screen.
        if (selfView != null) CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
            Box(Modifier.fillMaxSize().padding(top = 100.dp, end = 14.dp), contentAlignment = Alignment.TopEnd) {
                Box(Modifier.size(width = 104.dp, height = 148.dp).clip(RoundedCornerShape(14.dp)).border(2.dp, Color(0x99FFFFFF), RoundedCornerShape(14.dp)).background(Color(0xFF0A100D))) {
                    if (camOn) selfView() else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("كاميراك مطفأة", color = MerhabaMuted, fontSize = 11.sp, textAlign = TextAlign.Center)
                    }
                }
            }
        }

        Column(Modifier.fillMaxSize().padding(horizontal = 14.dp).padding(top = 36.dp, bottom = 16.dp)) {
            // Top: identity, profile button, timer
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(color = Color(0xAA000000), shape = RoundedCornerShape(18.dp), modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        peerHeadline(peer, peerName), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
                Surface(color = Color(0xAA000000), shape = RoundedCornerShape(22.dp), modifier = Modifier.clickable(onClick = onProfile)) {
                    Row(Modifier.padding(horizontal = 6.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(peer.name.ifBlank { peerName }, peerAvatar, size = 30.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("الملف", color = MerhabaPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(end = 6.dp))
                    }
                }
                Spacer(Modifier.weight(1f))
                if (phase == CallPhase.Connected) Surface(color = Color(0xAA000000), shape = RoundedCornerShape(18.dp)) {
                    Text(String.format(java.util.Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60), color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                }
            }
            // Clear of the self-view box (top-right, 100dp + 148dp tall) before the side buttons.
            Spacer(Modifier.height(178.dp))

            // Side buttons under the self-view box. Layout is RTL: start = right edge.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    when (friendStatus) {
                        "friends" -> RoundAction(MIcons.Heart, "صديق", {}, MerhabaGold)
                        "requested" -> RoundAction(MIcons.Check, "طلب مُرسل", {}, MerhabaMuted)
                        else -> RoundAction(MIcons.AddFriend, "إضافة صديق", onFriend, MerhabaPrimary)
                    }
                    RoundAction(MIcons.Gift, "هدية", onGift, Dark)
                }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    RoundAction(MIcons.Flag, "إبلاغ", onReport, Color(0xE6B3263E))
                    RoundAction(MIcons.Flip, "قلب الكاميرا", onFlip, Dark)
                    if (onToggleFilters != null) RoundAction(MIcons.Sparkle, "فلاتر", onToggleFilters, if (filter != com.liqa.app.MFilter.NONE) MerhabaPrimary else Dark)
                }
            }

            Spacer(Modifier.weight(1f))

            if (notice != null) Surface(color = Color(0xF2152019), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                Text(notice, color = Color.White, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
            }
            if (chatOpen) ChatPanel(chat, onSendChat, onChat)

            if (showFilters) Surface(color = Color(0xE60C1411), shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                Row(Modifier.padding(8.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    com.liqa.app.MFilter.values().forEach { f ->
                        val selected = f == filter
                        Surface(
                            color = if (selected) MerhabaPrimary else Color(0x33FFFFFF),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.clickable { onFilter(f) }
                        ) {
                            Text(f.label, color = Color.White, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                        }
                    }
                }
            }

            // Bottom bar
            Surface(color = Color(0xCC0C1411), shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(horizontal = 10.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    RoundAction(MIcons.Next, "التالي", onNext, MerhabaGold, size = 58)
                    RoundAction(if (camOn) MIcons.Cam else MIcons.CamOff, if (camOn) "إيقاف الكاميرا" else "تشغيل الكاميرا", onCam, if (camOn) Dark else Color(0xE6B3263E))
                    RoundAction(if (micOn) MIcons.Mic else MIcons.MicOff, if (micOn) "إيقاف المايك" else "تشغيل المايك", onMic, if (micOn) Dark else Color(0xE6B3263E))
                    RoundAction(MIcons.Chat, "محادثة", onChat, if (chatOpen) MerhabaPrimary.copy(alpha = 0.7f) else Dark, badge = chatUnread)
                    RoundAction(MIcons.Close, "خروج", onEnd, MerhabaDanger)
                }
            }
        }

        hearts.forEach { key(it.id) { HeartFloat(it) } }
        gift?.let { GiftAnimation(it) }
    }
}

@Composable
private fun HeartFloat(h: HeartFx) {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) { p.animateTo(1f, tween(1500, easing = LinearEasing)) }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val sway = (kotlin.math.sin(h.id * 1.7 + p.value * 6.0) * 14).toFloat()
        Text(
            "❤️", fontSize = if (h.mine) 30.sp else 40.sp,
            modifier = Modifier
                .offset(x = maxWidth * h.x - 20.dp + sway.dp, y = maxHeight * h.y - 20.dp - (160 * p.value).dp)
                .alpha(1f - p.value * p.value)
                .scale(0.7f + 0.6f * p.value)
        )
    }
}

@Composable
private fun ChatPanel(chat: List<ChatLine>, onSend: (String) -> Unit, onClose: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    LaunchedEffect(chat.size) { if (chat.isNotEmpty()) listState.animateScrollToItem(chat.size - 1) }
    Surface(color = Color(0xE60C1411), shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("محادثة نصية مع الطرف الآخر", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                TextButton(onClick = onClose) { Text("إغلاق", fontSize = 12.sp) }
            }
            Text("لا تُحفظ الرسائل: تختفي بنهاية المطابقة، ولا تُرفق مع البلاغات.", color = MerhabaMuted, fontSize = 11.sp)
            LazyColumn(Modifier.fillMaxWidth().height(150.dp).padding(vertical = 6.dp), state = listState, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(chat) { m ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.mine) Arrangement.Start else Arrangement.End) {
                        Surface(color = if (m.mine) MerhabaPrimary else Color(0xFF2B2452), shape = RoundedCornerShape(14.dp)) {
                            Text(m.text, color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = text, onValueChange = { text = it.take(CallWire.MAX_CHAT) }, singleLine = true,
                    placeholder = { Text("اكتب رسالة", fontSize = 13.sp) }, modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Button(onClick = { if (text.isNotBlank()) { onSend(text); text = "" } }, shape = RoundedCornerShape(14.dp)) { Text("إرسال") }
            }
        }
    }
}

@Composable
private fun GiftAnimation(g: GiftBurst) {
    val p = remember(g.n) { Animatable(0f) }
    LaunchedEffect(g.n) { p.animateTo(1f, tween(1800, easing = LinearEasing)) }
    if (p.value < 1f) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.offset(y = (-220 * p.value).dp).alpha(1f - p.value * p.value).scale(0.8f + 0.7f * p.value)) {
            Text(g.emoji, fontSize = 88.sp)
            Surface(color = Color(0xAA000000), shape = RoundedCornerShape(14.dp)) {
                Text(if (g.mine) "أرسلت هدية" else "وصلتك هدية", color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp))
            }
        }
    }
}

@Composable
fun GiftDialog(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("أرسل هدية") },
        text = {
            Column {
                Text("الهدية بتظهر على شاشة الطرف الآخر وبتنخصم من رصيدك بالعملات.", fontSize = 12.sp, color = MerhabaMuted)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    CallWire.Gifts.forEach { e ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onPick(e) }.padding(6.dp)) {
                            Text(e, fontSize = 40.sp)
                            Text("${CallWire.GiftPrices[e] ?: 0}", fontSize = 12.sp, color = MerhabaGold, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } }
    )
}

@Composable
fun PeerProfileDialog(peer: PeerInfo, fallbackName: String, avatar: ImageBitmap?, friendStatus: String, onFriend: () -> Unit, onBlock: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(peer.name.ifBlank { fallbackName.ifBlank { "ضيف" } }) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Avatar(peer.name.ifBlank { fallbackName }, avatar, size = 84.dp)
                Spacer(Modifier.height(10.dp))
                if (!peer.hasProfile) Text("هذا المستخدم ما حفظ ملفه الشخصي بعد.", fontSize = 14.sp, color = MerhabaMuted, textAlign = TextAlign.Center)
                else {
                    Text("${genderName(peer.gender)} · ${peer.age} سنة", fontSize = 16.sp)
                    if (peer.country != null) Text(countryName(peer.country), fontSize = 14.sp, color = MerhabaMuted)
                    if (peer.interests.isNotEmpty()) Text("الاهتمامات: " + peer.interests.joinToString("، "), fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
                }
                Spacer(Modifier.height(12.dp))
                if (peer.hasProfile) {
                    val (label, enabled) = when (friendStatus) {
                        "friends" -> ("صديق ♥" to false)
                        "requested" -> ("تم إرسال الطلب ✓" to false)
                        else -> ("إضافة صديق" to true)
                    }
                    Button(onClick = onFriend, enabled = enabled, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) { Text(label) }
                }
                TextButton(onClick = onBlock, modifier = Modifier.fillMaxWidth()) { Text("حظر", color = MerhabaDanger) }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } }
    )
}

@Composable
fun MoreDialog(peerName: String, onReport: () -> Unit, onBlock: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(peerName.ifBlank { "هذا الشخص" }) },
        text = {
            Column {
                TextButton(onClick = onReport, modifier = Modifier.fillMaxWidth()) { Text("إبلاغ عن مخالفة", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start, fontSize = 16.sp) }
                TextButton(onClick = onBlock, modifier = Modifier.fillMaxWidth()) { Text("حظر", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start, fontSize = 16.sp, color = MerhabaDanger) }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } }
    )
}

@Composable
fun ReportDialog(peerName: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إبلاغ عن ${peerName.ifBlank { "هذا الشخص" }}") },
        text = {
            Column {
                Text(
                    "يُسجَّل البلاغ على الخادم. وصول بلاغات من عدة أشخاص مختلفين يوقف الحساب مؤقتاً بشكل تلقائي. بعد الإبلاغ ننتقل لشخص آخر.",
                    fontSize = 13.sp, color = MerhabaMuted
                )
                Spacer(Modifier.height(8.dp))
                ReportReasons.forEach { reason ->
                    TextButton(onClick = { onPick(reason) }, modifier = Modifier.fillMaxWidth()) {
                        Text(reason, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start, fontSize = 15.sp)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
fun BlockDialog(peerName: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("حظر ${peerName.ifBlank { "هذا الشخص" }}؟") },
        text = {
            Text(
                "لن تتم مطابقتك معه مرة أخرى، وننتقل لشخص آخر. يُحفظ الحظر على جهازك ويُرسل للخادم عند كل اتصال.",
                fontSize = 14.sp
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("حظر", color = MerhabaDanger, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}
