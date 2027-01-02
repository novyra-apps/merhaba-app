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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.platform.testTag
import com.liqa.app.genderWord
import com.liqa.app.ui.theme.Blat
import com.liqa.app.ui.theme.BlatShamiTheme
import com.liqa.app.ui.theme.BlatTokens
import com.liqa.app.ui.theme.BlatType
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.Image
import androidx.compose.material.icons.filled.Person
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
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
import com.liqa.app.Str
import com.liqa.app.R

/** Seconds of "connecting" after which the call screen offers to skip to someone else. */
const val SLOW_CALL_SECONDS = 15

val ReportReasons = listOf(Str.s(R.string.merhabaapi_001), Str.s(R.string.merhabaapi_002), Str.s(R.string.merhabaapi_003), Str.s(R.string.merhabaapi_004), Str.s(R.string.merhabaapi_005), Str.s(R.string.callui_001))

fun callOverlayTitle(phase: CallPhase, peerName: String): String? = when (phase) {
    CallPhase.Connected -> null
    CallPhase.PeerLeft -> Str.s(R.string.callui_002)
    CallPhase.Connecting -> Str.f(R.string.fmt_calling, peerName.ifBlank { Str.s(R.string.fmt_other_side) })
    CallPhase.Idle -> Str.s(R.string.callui_003)
}

fun callOverlayHint(phase: CallPhase, slow: Boolean): String? = when {
    phase == CallPhase.PeerLeft -> Str.s(R.string.callui_004)
    phase == CallPhase.Connecting && slow -> Str.s(R.string.callui_005)
    phase == CallPhase.Connecting -> Str.s(R.string.callui_006)
    else -> null
}

/**
 * Str.s(R.string.callui_007): the one-line identity shown on top of the call. Age and flag appear only
 * when the server sent them, and a person who did not say their gender gets no mark at all.
 *
 * The mark is the symbol, not the word. The bundled Arabic fonts have no ♀/♂ glyph, so the symbol is
 * drawn with the system font through [peerHeadlineText]; a screen reader still hears the word.
 */
fun peerHeadline(peer: PeerInfo, fallbackName: String, spoken: Boolean = false): String {
    val name = peer.name.ifBlank { fallbackName.ifBlank { Str.s(R.string.appviewmodel_016) } }
    val parts = mutableListOf<String>()
    if (peer.age > 0) parts += Str.f(R.string.fmt_years, peer.age)
    when (peer.gender) {
        "female" -> parts += if (spoken) Str.s(R.string.peerinfo_002) else "\u2640"
        "male" -> parts += if (spoken) Str.s(R.string.peerinfo_001) else "\u2642"
    }
    flagEmoji(peer.country).takeIf { it.isNotEmpty() }?.let { parts += it }
    return if (parts.isEmpty()) name else name + " · " + parts.joinToString(" · ")
}

/** The headline with each gender mark set in the system font, which is the one that has the glyph. */
fun peerHeadlineText(peer: PeerInfo, fallbackName: String): AnnotatedString {
    val plain = peerHeadline(peer, fallbackName)
    val mark = when (peer.gender) { "female" -> "\u2640"; "male" -> "\u2642"; else -> null } ?: return AnnotatedString(plain)
    val at = plain.indexOf(mark)
    if (at < 0) return AnnotatedString(plain)
    return buildAnnotatedString {
        append(plain)
        addStyle(SpanStyle(fontFamily = FontFamily.Default), at, at + mark.length)
    }
}



/** Elegant full-screen wait while looking for someone: radar rings, your avatar or video, rotating tips, timer. */
@Composable
fun WaitingScreen(title: String, hint: String, myName: String, avatar: ImageBitmap?, selfView: (@Composable () -> Unit)? = null, onCancel: () -> Unit, showTips: Boolean = true, stateLine: String? = null) {
    var elapsed by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1000); elapsed++ } }
    val tips = remember { listOf(Str.s(R.string.callui_008), Str.s(R.string.callui_009), Str.s(R.string.callui_010), Str.s(R.string.callui_011)) }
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
                ) { Icon(androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowForward, contentDescription = Str.s(R.string.callui_012), tint = MerhabaInk, modifier = Modifier.size(20.dp)) }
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
                Text(Str.s(R.string.callui_013), style = MaterialTheme.typography.titleLarge, color = MerhabaInk,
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
                        Text(Str.s(R.string.callui_014), fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = MerhabaInk)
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
                ) { Text(Str.s(R.string.callui_015), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = com.liqa.app.ui.theme.Blat.t.onVideo) }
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


/** The person on the call, in the tile language: a translucent cream tile with the one border. */
@Composable
private fun CallAvatar(name: String, image: ImageBitmap?, size: Dp) {
    val p = Blat.t
    val shape = RoundedCornerShape(BlatTokens.radius)
    Box(
        Modifier.size(size).clip(shape).background(p.onVideo.copy(alpha = 0.16f))
            .border(BlatTokens.border, p.onVideo.copy(alpha = 0.75f), shape),
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) Image(image, contentDescription = name, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(avatarInitial(name), color = p.onVideo, fontSize = (size.value * 0.42f).sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { contentDescription = name })
    }
}

private val RailGap = 14.dp

/**
 * The two rails of side actions. Each button is a fixed block, the gap is one constant, and the
 * rails are capped at the height they are given and scroll inside it — so a short screen never
 * squeezes one button onto the next.
 */
@Composable
fun CallSideRails(
    friendStatus: String,
    filter: com.liqa.app.MFilter,
    onFriend: () -> Unit,
    onGift: () -> Unit,
    onReport: () -> Unit,
    onFlip: () -> Unit,
    onToggleFilters: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val p = Blat.t
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val railHeight = maxHeight
        Column(
            modifier = Modifier.align(Alignment.CenterStart).heightIn(max = railHeight)
                .verticalScroll(rememberScrollState()).padding(vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(RailGap),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (friendStatus) {
                "friends" -> RoundAction(MIcons.Heart, Str.s(R.string.push_023), {}, p.accent)
                "requested" -> RoundAction(MIcons.Check, Str.s(R.string.callui_016), {}, p.muted)
                else -> RoundAction(MIcons.AddFriend, Str.s(R.string.callui_017), onFriend, p.primary)
            }
            RoundAction(MIcons.Gift, Str.s(R.string.msocial_003), onGift, p.onVideo)
        }
        Column(
            modifier = Modifier.align(Alignment.CenterEnd).heightIn(max = railHeight)
                .verticalScroll(rememberScrollState()).padding(vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(RailGap),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            RoundAction(MIcons.Flag, Str.s(R.string.callui_018), onReport, p.danger)
            RoundAction(MIcons.Flip, Str.s(R.string.callui_019), onFlip, p.onVideo)
            if (onToggleFilters != null) RoundAction(MIcons.Sparkle, Str.s(R.string.callui_020), onToggleFilters, if (filter != com.liqa.app.MFilter.NONE) p.primary else p.accent)
        }
    }
}


@Composable
private fun RoundAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    tint: Color = Color.Unspecified,
    size: Int = 46,
    badge: Int = 0,
    testTag: String = "",
    labelColor: Color = Color.Unspecified,
    filled: Boolean = false,
) {
    val p = Blat.t
    // A side action is a chrome tile with a tinted glyph; a filled one paints the tint and puts the
    // glyph in on-video, which is how the design marks "next" and "leave".
    val glyph = if (filled) p.onVideo else if (tint == Color.Unspecified) p.onVideo else tint
    val panel = if (filled) (if (tint == Color.Unspecified) p.primary else tint) else p.chrome
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        // A fixed block: the label may never spill into the next button when the column is short.
        modifier = Modifier.width((size + 16).dp).height((size + 26).dp)
            .clickable(onClick = onClick).padding(2.dp).then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier),
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Box(
                Modifier.size(size.dp).clip(RoundedCornerShape(BlatTokens.radius)).background(panel)
                    .border(BlatTokens.border, p.onVideo.copy(alpha = 0.28f), RoundedCornerShape(BlatTokens.radius)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = label, tint = glyph, modifier = Modifier.size((size * 0.46f).dp))
            }
            if (badge > 0) Box(
                Modifier.size(18.dp).clip(CircleShape).background(p.danger).border(1.dp, p.onVideo, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Text(if (badge > 9) "9+" else badge.toString(), style = BlatType.caption, color = p.onVideo) }
        }
        Text(
            label,
            style = BlatType.caption.copy(fontWeight = FontWeight.Bold),
            color = if (labelColor == Color.Unspecified) p.onVideo2 else labelColor,
            maxLines = 1, softWrap = false,
            modifier = Modifier.height(16.dp).padding(top = 4.dp),
        )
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
    /** "attached" / "unsupported" / "unknown": whether the beauty filter is really on the outgoing video. */
    filterState: String = "",
    /** False inside a friend call: skipping to the next person is a matchmaking action. */
    showNext: Boolean = true,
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
    // The moment we found someone: 400ms of reveal (a touch of scale and brightness), and only then
    // does the name chip slide in. The screen arrives instead of snapping.
    val found = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        found.animateTo(1f, androidx.compose.animation.core.tween(400, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    val nameIn = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(400)
        nameIn.animateTo(1f, androidx.compose.animation.core.tween(260, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    Box(Modifier.fillMaxSize().graphicsLayer {
        val v = found.value
        scaleX = 0.96f + 0.04f * v
        scaleY = 0.96f + 0.04f * v
        alpha = 0.85f + 0.15f * v
    }) {
    // The call is drawn over video: the palette supplies the chrome, the scrim and the on-video text.
    BlatShamiTheme {
    val p = Blat.t
        // The other person fills the screen behind the chrome.
        if (phase == CallPhase.Connected && remoteCamOn) remote()
        else Box(Modifier.fillMaxSize().background(p.video), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(28.dp)) {
                if (phase == CallPhase.Connected) {
                    CallAvatar(peer.name.ifBlank { peerName }, peerAvatar, size = 96.dp)
                    Spacer(Modifier.height(12.dp))
                    Text(Str.s(R.string.callui_021), color = p.muted, fontSize = 13.sp)
                } else {
                    if (phase != CallPhase.PeerLeft) CircularProgressIndicator(color = p.primary, modifier = Modifier.size(34.dp), strokeWidth = 3.dp)
                    Spacer(Modifier.height(12.dp))
                    Text(callOverlayTitle(phase, peerName) ?: "", color = p.onVideo, fontSize = 15.sp, textAlign = TextAlign.Center)
                    callOverlayHint(phase, slow)?.let { Text(it, color = p.onVideo.copy(alpha = 0.85f), fontSize = 12.sp, textAlign = TextAlign.Center) }
                }
            }
        }

        // A soft scrim under the chrome: over a bright video the cream cards and the white
        // text on the top row were washing out. It is only a gradient, never a flat tint, so
        // the middle of the video stays untouched.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to p.chrome.copy(alpha = 0.45f), 0.30f to Color.Transparent,
                    0.70f to Color.Transparent, 1f to p.chrome,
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
                            .background(p.chrome)
                            .border(1.5.dp, p.onVideo.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                    ) {
                        if (camOn) {
                            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp))) { selfView() }
                        } else {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(Str.s(R.string.callui_022), color = p.onVideo2, fontSize = 11.sp, textAlign = TextAlign.Center)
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
                        modifier = Modifier
                            .graphicsLayer {
                                translationY = (1f - nameIn.value) * 16.dp.toPx()
                                alpha = nameIn.value
                            }
                            .clickable(onClick = onProfile)
                    ) {
                        CallAvatar(peer.name.ifBlank { peerName }, peerAvatar, size = 42.dp)
                        Column {
                            Text(
                                text = peerHeadlineText(peer, peerName),
                                // The symbol is silent to a screen reader; the word is what it should say.
                                modifier = Modifier.semantics { contentDescription = peerHeadline(peer, peerName, spoken = true) },
                                color = p.onVideo,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                style = androidx.compose.ui.text.TextStyle(
                                    shadow = androidx.compose.ui.graphics.Shadow(color = Color.Black, blurRadius = 4f)
                                )
                            )
                            Text(
                                text = Str.s(R.string.callui_023),
                                color = p.onVideo2,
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
                            color = p.chrome,
                            shape = RoundedCornerShape(50),
                            border = androidx.compose.foundation.BorderStroke(1.dp, p.onVideo.copy(alpha = 0.22f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(Modifier.size(7.dp).clip(CircleShape).background(p.danger))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = String.format(java.util.Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60),
                                    color = p.accent,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.weight(1f))

                // Side buttons. Each one is a fixed block (icon plus its own label row), and the two
                // rails get the whole middle band with a hard height cap: on a short screen they
                // scroll instead of being squeezed into each other. No weight here, so no button can
                // ever be compressed onto the next one.
                CallSideRails(friendStatus, filter, onFriend, onGift, onReport, onFlip, onToggleFilters)


                Spacer(Modifier.weight(1f))

                if (notice != null) Surface(color = p.chrome, shape = RoundedCornerShape(16.dp), border = androidx.compose.foundation.BorderStroke(1.5.dp, p.accent), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    Text(notice, color = p.onVideo, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
                }

                // Automatic floating chat bubbles over video
                if (!chatOpen) {
                    FloatingChatBubbles(chat, chatTranslations)
                } else {
                    QuickChatBar(onSendChat, onChat)
                    // A small honest line, not a block: these words are not stored anywhere.
                    Text(
                        Str.s(R.string.call_chat_no_storage),
                        color = p.onVideo.copy(alpha = 0.8f), fontSize = 11.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 4.dp),
                    )
                }

                if (showFilters) Surface(color = p.chrome, shape = RoundedCornerShape(20.dp), border = androidx.compose.foundation.BorderStroke(1.5.dp, p.onVideo.copy(alpha = 0.22f)), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    Row(Modifier.padding(8.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        com.liqa.app.MFilter.values().forEach { f ->
                            val selected = f == filter
                            Surface(
                                color = if (selected) p.primary else p.onVideo.copy(alpha = 0.22f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.clickable { onFilter(f) }
                            ) {
                                Text(f.label, color = p.onVideo, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                            }
                        }
                    }
                }

                if (filterState.isNotBlank()) {
                    // One small line, the same on both phones: is the filter actually in the outgoing path?
                    Text(
                        when (filterState) {
                            "attached" -> Str.s(R.string.filter_attached)
                            "unsupported" -> Str.s(R.string.filter_unsupported)
                            else -> Str.s(R.string.filter_unknown)
                        },
                        fontSize = 11.sp, color = if (filterState == "unsupported") p.danger else p.onVideo.copy(alpha = 0.75f),
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 6.dp),
                    )
                }

                // Bottom control bar
                Surface(color = p.chrome, shape = RoundedCornerShape(32.dp), border = androidx.compose.foundation.BorderStroke(1.5.dp, p.onVideo.copy(alpha = 0.22f)), shadowElevation = 8.dp, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(horizontal = 8.dp, vertical = 12.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        if (showNext) RoundAction(MIcons.Next, Str.s(R.string.callui_024), onNext, p.accent, size = 56, labelColor = p.onVideo, filled = true)
                        RoundAction(if (camOn) MIcons.Cam else MIcons.CamOff, if (camOn) Str.s(R.string.callui_025) else Str.s(R.string.callui_026), onCam, if (camOn) p.onVideo else p.danger, labelColor = p.onVideo, filled = !camOn)
                        RoundAction(if (micOn) MIcons.Mic else MIcons.MicOff, if (micOn) Str.s(R.string.callui_027) else Str.s(R.string.callui_028), onMic, if (micOn) p.onVideo else p.danger, labelColor = p.onVideo, filled = !micOn)
                        RoundAction(MIcons.Chat, Str.s(R.string.callui_029), onChat, if (chatOpen) p.primary else p.onVideo, badge = chatUnread, labelColor = p.onVideo, filled = chatOpen)
                        RoundAction(MIcons.Close, Str.s(R.string.callui_030), onEnd, p.danger, labelColor = p.onVideo, filled = true)
                    }
                }
            }

            hearts.forEach { key(it.id) { HeartFloat(it) } }
            gift?.let { GiftAnimation(it) }
        }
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
        val p = Blat.t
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
                        color = p.chrome,
                        shape = RoundedCornerShape(16.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, p.onVideo.copy(alpha = 0.22f))
                    ) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (m.mine) Str.s(R.string.callui_031) else Str.s(R.string.callui_032),
                                    color = if (m.mine) p.primary else p.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = m.text,
                                    color = p.onVideo,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            // The translation under the original, small: the call overlay has no room for more.
                            translations[m.id]?.let { tr ->
                                Text(tr, color = p.onVideo2, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun QuickChatBar(onSend: (String) -> Unit, onClose: () -> Unit) {
        val p = Blat.t
        var text by remember { mutableStateOf("") }
        Surface(
            color = p.chrome,
            shape = RoundedCornerShape(26.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, p.onVideo.copy(alpha = 0.22f)),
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
                    placeholder = { Text(Str.s(R.string.callui_033), fontSize = 13.sp, color = p.onVideo2) },
                    shape = RoundedCornerShape(20.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = p.onVideo,
                        unfocusedTextColor = p.onVideo,
                        focusedContainerColor = p.onVideo.copy(alpha = 0.22f),
                        unfocusedContainerColor = p.onVideo.copy(alpha = 0.12f),
                        focusedBorderColor = p.primary,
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
                    color = p.primary
                ) {
                    Text(
                        Str.s(R.string.callui_034),
                        color = p.onPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
                Spacer(Modifier.width(4.dp))
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, contentDescription = Str.s(R.string.mainactivity_003), tint = p.onVideo)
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
                Text(if (g.mine) Str.s(R.string.callui_035) else Str.s(R.string.callui_036), color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp))
            }
        }
    }
}

@Composable
fun GiftDialog(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Str.s(R.string.callui_037)) },
        text = {
            Column {
                Text(Str.s(R.string.callui_038), fontSize = 12.sp, color = MerhabaMuted)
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
        dismissButton = { TextButton(onClick = onDismiss) { Text(Str.s(R.string.mainactivity_003)) } }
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
        dismissButton = { TextButton(onClick = onDismiss) { Text(Str.s(R.string.mainactivity_003), color = MerhabaInk) } },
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
    val name = peer.name.ifBlank { fallbackName.ifBlank { Str.s(R.string.appviewmodel_016) } }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        MerhabaRingAvatar(name, avatar, 96)
        Spacer(Modifier.height(10.dp))
        Text(name, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaInk, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        if (!peer.hasProfile) {
            Text(Str.s(R.string.callui_039), fontSize = 14.sp, color = MerhabaInk.copy(alpha = 0.6f), textAlign = TextAlign.Center)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                peer.gender?.let { if (genderWord(it).isNotBlank()) MerhabaBadge(genderWord(it), MerhabaPrimary) }
                if (peer.age > 0) MerhabaBadge(Str.f(R.string.fmt_years, peer.age), MerhabaCard)
                peer.country?.let { MerhabaBadge(flagEmoji(it) + " " + countryName(it), MerhabaCard) }
            }
            if (peer.interests.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(Str.s(R.string.callui_040) + peer.interests.joinToString("، "), fontSize = 13.sp, color = MerhabaInk.copy(alpha = 0.8f), textAlign = TextAlign.Center)
            }
        }
        Spacer(Modifier.height(14.dp))
        val (label, enabled) = when (friendStatus) {
            "friends" -> (Str.s(R.string.callui_041) to false)
            "requested" -> (Str.s(R.string.callui_042) to false)
            "incoming" -> (Str.s(R.string.callui_043) to true)
            else -> (Str.s(R.string.callui_017) to true)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onFriend, enabled = enabled, shape = RoundedCornerShape(50),
                border = androidx.compose.foundation.BorderStroke(2.dp, MerhabaInk),
                colors = ButtonDefaults.buttonColors(containerColor = MerhabaPrimary, contentColor = MerhabaInk, disabledContainerColor = MerhabaBg.copy(alpha = 0.5f), disabledContentColor = MerhabaInk),
                modifier = Modifier.weight(1f),
            ) { Text(label, fontWeight = FontWeight.ExtraBold) }
            if (onMessage != null && friendStatus == "friends") {
                OutlinedButton(onClick = onMessage, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f)) { Text(Str.s(R.string.callui_044), color = MerhabaInk, fontWeight = FontWeight.ExtraBold) }
            }
        }
        // The full page has the posts, the report and the block in one place; this card is only the call summary.
        if (onOpenProfile != null) {
            TextButton(onClick = onOpenProfile, modifier = Modifier.fillMaxWidth()) { Text(Str.s(R.string.callui_045), color = MerhabaInk, fontWeight = FontWeight.ExtraBold) }
        }
        TextButton(onClick = onBlock, modifier = Modifier.fillMaxWidth()) { Text(Str.s(R.string.callui_046), color = MerhabaDanger) }
    }
}

@Composable
fun MoreDialog(peerName: String, onReport: () -> Unit, onBlock: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(peerName.ifBlank { Str.s(R.string.callui_047) }) },
        text = {
            Column {
                TextButton(onClick = onReport, modifier = Modifier.fillMaxWidth()) { Text(Str.s(R.string.callui_048), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start, fontSize = 16.sp) }
                TextButton(onClick = onBlock, modifier = Modifier.fillMaxWidth()) { Text(Str.s(R.string.callui_046), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start, fontSize = 16.sp, color = MerhabaDanger) }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(Str.s(R.string.mainactivity_003)) } }
    )
}

@Composable
fun ReportDialog(peerName: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Str.f(R.string.fmt_report_person, peerName.ifBlank { Str.s(R.string.fmt_this_person) })) },
        text = {
            Column {
                Text(
                    Str.s(R.string.callui_049),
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
        dismissButton = { TextButton(onClick = onDismiss) { Text(Str.s(R.string.callui_050)) } }
    )
}

@Composable
fun BlockDialog(peerName: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Str.f(R.string.fmt_block_ask, peerName.ifBlank { Str.s(R.string.fmt_this_person) })) },
        text = {
            Text(
                Str.s(R.string.callui_051),
                fontSize = 14.sp
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(Str.s(R.string.callui_046), color = MerhabaDanger, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(Str.s(R.string.callui_050)) } }
    )
}
