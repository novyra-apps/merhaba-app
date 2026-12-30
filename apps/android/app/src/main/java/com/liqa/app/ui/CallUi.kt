package com.liqa.app.ui

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.material3.OutlinedButton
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

/** "Sara · 24 سنة · أنثى · 🇹🇷": the one-line identity shown on top of the call. Age and flag appear only when the server sent them. */
fun peerHeadline(peer: PeerInfo, fallbackName: String): String {
    val name = peer.name.ifBlank { fallbackName.ifBlank { "ضيف" } }
    val parts = mutableListOf<String>()
    if (peer.age > 0) parts += "${peer.age} سنة"
    genderMark(peer.gender).takeIf { it.isNotEmpty() }?.let { parts += it }
    flagEmoji(peer.country).takeIf { it.isNotEmpty() }?.let { parts += it }
    return if (parts.isEmpty()) name else name + " · " + parts.joinToString(" · ")
}



/** Elegant full-screen wait while looking for someone: radar rings, your avatar or video, rotating tips, timer. */
@Composable
fun WaitingScreen(title: String, hint: String, myName: String, avatar: ImageBitmap?, selfView: (@Composable () -> Unit)? = null, onCancel: () -> Unit, showTips: Boolean = true, stateLine: String? = null) {
    var elapsed by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1000); elapsed++ } }
    val tips = remember { listOf("ابتسم، أول ثانيتين تحدد الانطباع.", "تقدر تضيف صديق إذا ارتحت للشخص.", "اسحب يميناً أو اضغط «التالي» للانتقال.", "أي إساءة: اضغط «إبلاغ» وننتقل لغيره.") }
    val tip = tips[(elapsed / 4) % tips.size]
    val t = rememberInfiniteTransition(label = "rings")
    val sweep = t.animateFloat(0f, 360f, infiniteRepeatable(tween(3200, easing = LinearEasing), RepeatMode.Restart), label = "sweep")

    MerhabaCanvas {
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.headlineMedium, color = MerhabaOnBg, modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(MerhabaCard).border(2.dp, MerhabaInk, CircleShape).clickable { onCancel() },
                    contentAlignment = Alignment.Center,
                ) { Icon(androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "رجوع", tint = MerhabaInk, modifier = Modifier.size(20.dp)) }
            }
            Spacer(Modifier.height(12.dp))
            MerhabaCard {
                Box(Modifier.fillMaxWidth().height(270.dp), contentAlignment = Alignment.Center) {
                    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                        val c = Offset(size.width / 2, size.height / 2)
                        val r = size.minDimension * 0.44f
                        // Three rings, the outer one dashed, all in the soft lavender of the reference.
                        drawCircle(MerhabaInk.copy(alpha = 0.10f), radius = r, center = c, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()))
                        drawCircle(MerhabaInk.copy(alpha = 0.10f), radius = r * 0.74f, center = c, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()))
                        drawCircle(MerhabaInk.copy(alpha = 0.16f), radius = r * 0.52f, center = c, style = androidx.compose.ui.graphics.drawscope.Stroke(
                            width = 2.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 12f))))
                        // A teal arc travelling round the outer ring.
                        drawArc(
                            color = MerhabaAccent, startAngle = sweep.value, sweepAngle = 70f, useCenter = false,
                            topLeft = Offset(c.x - r, c.y - r), size = androidx.compose.ui.geometry.Size(r * 2, r * 2),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round),
                        )
                    }
                    // My own face/video in the middle, ringed in ink and teal like the rest of the design.
                    Box(
                        Modifier
                            .size(124.dp)
                            .clip(CircleShape)
                            .background(MerhabaPrimary)
                            .border(3.5.dp, MerhabaInk, CircleShape)
                            .padding(4.dp)
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(MerhabaCard)
                        ) {
                            if (selfView != null) {
                                selfView()
                            } else {
                                Avatar(myName, avatar, size = 116.dp)
                            }
                        }
                    }
                    // Decorative neighbours on the rings (no names, they are not real people).
                    DecoyFace(Modifier.align(Alignment.TopStart).padding(start = 14.dp, top = 24.dp), MerhabaAccent)
                    DecoyFace(Modifier.align(Alignment.TopEnd).padding(end = 8.dp, top = 76.dp), MerhabaPrimary)
                    DecoyFace(Modifier.align(Alignment.BottomStart).padding(start = 30.dp, bottom = 26.dp), MerhabaDanger)
                    DecoyFace(Modifier.align(Alignment.BottomEnd).padding(end = 22.dp, bottom = 44.dp), Color(0xFFB9A0E8))
                }
                Text("نبحث لك عن شريك مناسب", style = MaterialTheme.typography.titleLarge, color = MerhabaInk,
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                Spacer(Modifier.height(6.dp))
                Text(hint, fontSize = 13.sp, color = MerhabaInk.copy(alpha = 0.7f), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    Pill(label = String.format(java.util.Locale.ROOT, "%d:%02d", elapsed / 60, elapsed % 60), dot = MerhabaHill)
                }
            }
            if (stateLine != null) {
                Spacer(Modifier.height(12.dp))
                MerhabaCard {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("فلاتر البحث", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = MerhabaInk)
                        Spacer(Modifier.width(8.dp))
                        Text(stateLine, fontSize = 12.sp, color = MerhabaInk.copy(alpha = 0.7f), modifier = Modifier.weight(1f), maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            // Pink cancel pill with the same hard shadow.
            Box(Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp)) {
                Box(Modifier.matchParentSize().offset(x = 4.dp, y = 4.dp).background(MerhabaInk, RoundedCornerShape(50)))
                Box(
                    Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(50)).background(MerhabaDanger)
                        .border(2.5.dp, MerhabaInk, RoundedCornerShape(50)).clickable { onCancel() },
                    contentAlignment = Alignment.Center,
                ) { Text("إلغاء البحث", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Color.White) }
            }
            if (showTips) {
                Spacer(Modifier.height(10.dp))
                Text("✦ " + tip, fontSize = 12.sp, color = MerhabaOnBg.copy(alpha = 0.9f), textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 6.dp))
            }
        }
    }
}

/** A small round face on the radar rings. Decoration only: it is not a real person. */
@Composable
private fun DecoyFace(modifier: Modifier, color: Color) {
    androidx.compose.foundation.Canvas(modifier.size(44.dp)) {
        val r = size.minDimension / 2
        drawCircle(MerhabaCard, radius = r)
        drawCircle(color.copy(alpha = 0.55f), radius = r * 0.78f)
        drawCircle(MerhabaInk, radius = r, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5.dp.toPx()))
        drawCircle(MerhabaInk, radius = r * 0.1f, center = Offset(size.width * 0.38f, size.height * 0.42f))
        drawCircle(MerhabaInk, radius = r * 0.1f, center = Offset(size.width * 0.62f, size.height * 0.42f))
        drawArc(
            MerhabaInk, 25f, 130f, false,
            topLeft = Offset(size.width * 0.32f, size.height * 0.46f),
            size = androidx.compose.ui.geometry.Size(size.width * 0.36f, size.height * 0.28f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round),
        )
    }
}

/** Small cream pill with an ink outline, used for the timer and counters. */
@Composable
private fun Pill(label: String, dot: Color? = null) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(MerhabaCard).border(2.dp, MerhabaInk, RoundedCornerShape(50))
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) { Box(Modifier.size(9.dp).clip(CircleShape).background(dot)); Spacer(Modifier.width(7.dp)) }
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaInk)
    }
}


@Composable
private fun RoundAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit, tint: Color = Color(0x990F172A), size: Int = 50, badge: Int = 0, testTag: String = "", labelColor: Color = Color.White) {
    val iconTint = if (tint == MerhabaCard) MerhabaInk else Color.White
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onClick).padding(2.dp)) {
        Box(contentAlignment = Alignment.TopEnd) {
            Box(
                Modifier
                    .size(size.dp)
                    .clip(CircleShape)
                    .background(tint)
                    .border(1.5.dp, Color(0x33FFFFFF), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = label, tint = iconTint, modifier = Modifier.size((size * 0.46f).dp))
            }
            if (badge > 0) Box(Modifier.size(18.dp).clip(CircleShape).background(MerhabaDanger).border(1.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
                Text(if (badge > 9) "9+" else badge.toString(), fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
        Text(label, fontSize = 11.sp, color = labelColor, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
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
    chatTranslations: Map<Long, String> = emptyMap(),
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
        else Box(Modifier.fillMaxSize().background(MerhabaBg), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(28.dp)) {
                if (phase == CallPhase.Connected) {
                    Avatar(peer.name.ifBlank { peerName }, peerAvatar, size = 96.dp)
                    Spacer(Modifier.height(12.dp))
                    Text("الكاميرا مطفأة", color = MerhabaMuted, fontSize = 13.sp)
                } else {
                    if (phase != CallPhase.PeerLeft) CircularProgressIndicator(color = MerhabaPrimary, modifier = Modifier.size(34.dp), strokeWidth = 3.dp)
                    Spacer(Modifier.height(12.dp))
                    Text(callOverlayTitle(phase, peerName) ?: "", color = MerhabaOnBg, fontSize = 15.sp, textAlign = TextAlign.Center)
                    callOverlayHint(phase, slow)?.let { Text(it, color = MerhabaOnBg.copy(alpha = 0.85f), fontSize = 12.sp, textAlign = TextAlign.Center) }
                }
            }
        }

        // A soft scrim under the chrome: over a bright video the cream cards and the white
        // text on the top row were washing out. It is only a gradient, never a flat tint, so
        // the middle of the video stays untouched.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color(0x66000000), 0.30f to Color.Transparent,
                    0.70f to Color.Transparent, 1f to Color(0x73000000),
                ),
            ),
        )

            // Self camera preview box at top-right
            if (selfView != null) CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
                Box(Modifier.fillMaxSize().padding(top = 100.dp, end = 14.dp), contentAlignment = Alignment.TopEnd) {
                    Box(
                        Modifier
                            .size(width = 110.dp, height = 150.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xCC0F172A))
                            .border(1.5.dp, Color(0x44FFFFFF), RoundedCornerShape(20.dp))
                    ) {
                        if (camOn) {
                            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp))) { selfView() }
                        } else {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("كاميراك مطفأة", color = Color.LightGray, fontSize = 11.sp, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }

            Column(Modifier.fillMaxSize().padding(horizontal = 14.dp).padding(top = 36.dp, bottom = 16.dp)) {
                // Top bar: Partner avatar and headline directly over video without frame
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.clickable(onClick = onProfile)
                    ) {
                        Avatar(peer.name.ifBlank { peerName }, peerAvatar, size = 42.dp)
                        Column {
                            Text(
                                text = peerHeadline(peer, peerName),
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                style = androidx.compose.ui.text.TextStyle(
                                    shadow = androidx.compose.ui.graphics.Shadow(color = Color.Black, blurRadius = 4f)
                                )
                            )
                            Text(
                                text = "الملف الشخصي ‹",
                                color = MerhabaPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = androidx.compose.ui.text.TextStyle(
                                    shadow = androidx.compose.ui.graphics.Shadow(color = Color.Black, blurRadius = 3f)
                                )
                            )
                        }
                    }

                    if (phase == CallPhase.Connected) {
                        Surface(
                            color = Color(0x990F172A),
                            shape = RoundedCornerShape(50),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x33FFFFFF))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(Modifier.size(7.dp).clip(CircleShape).background(MerhabaDanger))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = String.format(java.util.Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60),
                                    color = MerhabaGold,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(178.dp))

                // Side buttons
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        when (friendStatus) {
                            "friends" -> RoundAction(MIcons.Heart, "صديق", {}, MerhabaGold)
                            "requested" -> RoundAction(MIcons.Check, "طلب مُرسل", {}, MerhabaMuted)
                            else -> RoundAction(MIcons.AddFriend, "إضافة صديق", onFriend, MerhabaPrimary)
                        }
                        RoundAction(MIcons.Gift, "هدية", onGift, Color(0x990F172A))
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        RoundAction(MIcons.Flag, "إبلاغ", onReport, Color(0xE6B3263E))
                        RoundAction(MIcons.Flip, "قلب", onFlip, Color(0x990F172A))
                        if (onToggleFilters != null) RoundAction(MIcons.Sparkle, "فلاتر", onToggleFilters, if (filter != com.liqa.app.MFilter.NONE) MerhabaPrimary else Color(0x990F172A))
                    }
                }

                Spacer(Modifier.weight(1f))

                if (notice != null) Surface(color = Color(0xEE0F172A), shape = RoundedCornerShape(16.dp), border = androidx.compose.foundation.BorderStroke(1.5.dp, MerhabaGold), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    Text(notice, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
                }

                // Automatic floating chat bubbles over video
                if (!chatOpen) {
                    FloatingChatBubbles(chat, chatTranslations)
                } else {
                    QuickChatBar(onSendChat, onChat)
                }

                if (showFilters) Surface(color = Color(0xEE0F172A), shape = RoundedCornerShape(20.dp), border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0x33FFFFFF)), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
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

                // Bottom control bar
                Surface(color = Color(0xEE0F172A), shape = RoundedCornerShape(32.dp), border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0x33FFFFFF)), shadowElevation = 8.dp, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(horizontal = 8.dp, vertical = 12.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        RoundAction(MIcons.Next, "التالي", onNext, MerhabaGold, size = 56, labelColor = Color.White)
                        RoundAction(if (camOn) MIcons.Cam else MIcons.CamOff, if (camOn) "كاميرا" else "إيقاف", onCam, if (camOn) Color(0x990F172A) else Color(0xE6B3263E), labelColor = Color.White)
                        RoundAction(if (micOn) MIcons.Mic else MIcons.MicOff, if (micOn) "مايك" else "كتم", onMic, if (micOn) Color(0x990F172A) else Color(0xE6B3263E), labelColor = Color.White)
                        RoundAction(MIcons.Chat, "محادثة", onChat, if (chatOpen) MerhabaPrimary else Color(0x990F172A), badge = chatUnread, labelColor = Color.White)
                        RoundAction(MIcons.Close, "خروج", onEnd, MerhabaDanger, labelColor = Color.White)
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
                    .offset(x = this.maxWidth * h.x - 20.dp + sway.dp, y = this.maxHeight * h.y - 20.dp - (160 * p.value).dp)
                    .alpha(1f - p.value * p.value)
                    .scale(0.7f + 0.6f * p.value)
            )
        }
    }

    @Composable
    private fun FloatingChatBubbles(chat: List<ChatLine>, translations: Map<Long, String>, modifier: Modifier = Modifier) {
        // Keyed on the list itself: past 200 lines the size stops changing and the bubbles went stale.
        val recent = remember(chat) { chat.takeLast(3) }
        if (recent.isEmpty()) return

        Column(
            modifier = modifier
                .fillMaxWidth(0.85f)
                .padding(bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            recent.forEach { m ->
                key(m.id) {
                    Surface(
                        color = Color(0xDD0F172A),
                        shape = RoundedCornerShape(16.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x33FFFFFF))
                    ) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (m.mine) "أنت: " else "الشريك: ",
                                    color = if (m.mine) MerhabaPrimary else MerhabaGold,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = m.text,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            // The translation under the original, small: the call overlay has no room for more.
                            translations[m.id]?.let { tr ->
                                Text(tr, color = Color(0xFFB9C3D6), fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun QuickChatBar(onSend: (String) -> Unit, onClose: () -> Unit) {
        var text by remember { mutableStateOf("") }
        Surface(
            color = Color(0xEE0F172A),
            shape = RoundedCornerShape(26.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x33FFFFFF)),
            shadowElevation = 8.dp,
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(CallWire.MAX_CHAT) },
                    singleLine = true,
                    placeholder = { Text("اكتب رسالة...", fontSize = 13.sp, color = Color(0x99FFFFFF)) },
                    shape = RoundedCornerShape(20.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedContainerColor = Color(0x33FFFFFF),
                        unfocusedContainerColor = Color(0x22FFFFFF),
                        focusedBorderColor = MerhabaPrimary,
                        unfocusedBorderColor = Color.Transparent
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        if (text.isNotBlank()) {
                            onSend(text)
                            text = ""
                        }
                    }),
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Surface(
                    onClick = {
                        if (text.isNotBlank()) {
                            onSend(text)
                            text = ""
                        }
                    },
                    shape = RoundedCornerShape(20.dp),
                    color = MerhabaPrimary
                ) {
                    Text(
                        "إرسال",
                        color = Color(0xFF06251D),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
                Spacer(Modifier.width(4.dp))
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, contentDescription = "إغلاق", tint = Color.White)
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
fun PeerProfileDialog(
    peer: PeerInfo,
    fallbackName: String,
    avatar: ImageBitmap?,
    friendStatus: String,
    onFriend: () -> Unit,
    onMessage: (() -> Unit)? = null,
    onBlock: () -> Unit,
    onDismiss: () -> Unit,
    onOpenProfile: (() -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MerhabaCard,
        title = null,
        text = { PeerProfileCard(peer, fallbackName, avatar, friendStatus, onFriend, onMessage, onBlock, onOpenProfile) },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("إغلاق", color = MerhabaInk) } },
    )
}

/** The body of the peer profile, on its own so it can be rendered and tested outside a dialog window. */
@Composable
fun PeerProfileCard(
    peer: PeerInfo,
    fallbackName: String,
    avatar: ImageBitmap?,
    friendStatus: String,
    onFriend: () -> Unit,
    onMessage: (() -> Unit)? = null,
    onBlock: () -> Unit,
    onOpenProfile: (() -> Unit)? = null,
) {
    val name = peer.name.ifBlank { fallbackName.ifBlank { "ضيف" } }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        MerhabaRingAvatar(name, avatar, 96)
        Spacer(Modifier.height(10.dp))
        Text(name, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaInk, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        if (!peer.hasProfile) {
            Text("هذا المستخدم ما حفظ ملفه الشخصي بعد.", fontSize = 14.sp, color = MerhabaInk.copy(alpha = 0.6f), textAlign = TextAlign.Center)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                peer.gender?.let { if (genderMark(it).isNotBlank()) MerhabaBadge(genderMark(it), MerhabaPrimary) }
                if (peer.age > 0) MerhabaBadge("${peer.age} سنة", MerhabaCard)
                peer.country?.let { MerhabaBadge(flagEmoji(it) + " " + countryName(it), MerhabaCard) }
            }
            if (peer.interests.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text("الاهتمامات: " + peer.interests.joinToString("، "), fontSize = 13.sp, color = MerhabaInk.copy(alpha = 0.8f), textAlign = TextAlign.Center)
            }
        }
        Spacer(Modifier.height(14.dp))
        val (label, enabled) = when (friendStatus) {
            "friends" -> ("صديق ✓" to false)
            "requested" -> ("تم إرسال الطلب ✓" to false)
            "incoming" -> ("قبول طلب الصداقة" to true)
            else -> ("إضافة صديق" to true)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onFriend, enabled = enabled, shape = RoundedCornerShape(50),
                border = androidx.compose.foundation.BorderStroke(2.dp, MerhabaInk),
                colors = ButtonDefaults.buttonColors(containerColor = MerhabaPrimary, contentColor = MerhabaInk, disabledContainerColor = MerhabaBg.copy(alpha = 0.5f), disabledContentColor = MerhabaInk),
                modifier = Modifier.weight(1f),
            ) { Text(label, fontWeight = FontWeight.ExtraBold) }
            if (onMessage != null && friendStatus == "friends") {
                OutlinedButton(onClick = onMessage, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f)) { Text("مراسلة", color = MerhabaInk, fontWeight = FontWeight.ExtraBold) }
            }
        }
        // The full page has the posts, the report and the block in one place; this card is only the call summary.
        if (onOpenProfile != null) {
            TextButton(onClick = onOpenProfile, modifier = Modifier.fillMaxWidth()) { Text("عرض الملف الكامل", color = MerhabaInk, fontWeight = FontWeight.ExtraBold) }
        }
        TextButton(onClick = onBlock, modifier = Modifier.fillMaxWidth()) { Text("حظر", color = MerhabaDanger) }
    }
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
