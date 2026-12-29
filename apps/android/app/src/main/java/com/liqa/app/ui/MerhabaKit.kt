package com.liqa.app.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Shared Merhaba components: one look on every screen. Colors come from MerhabaTheme. */

/** Photo glyph (Material "image"), drawn in code because it is not in the core icon set. */
val MerhabaIconPhoto: ImageVector by lazy {
    materialIcon(name = "Photo") {
        materialPath {
            moveTo(21f, 19f); verticalLineTo(5f); curveTo(21f, 3.9f, 20.1f, 3f, 19f, 3f); horizontalLineTo(5f)
            curveTo(3.9f, 3f, 3f, 3.9f, 3f, 5f); verticalLineTo(19f); curveTo(3f, 20.1f, 3.9f, 21f, 5f, 21f); horizontalLineTo(19f)
            curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f); close()
            moveTo(8.5f, 13.5f); lineToRelative(2.5f, 3.01f); lineTo(14.5f, 12f); lineToRelative(4.5f, 6f); horizontalLineTo(5f); lineToRelative(3.5f, -4.5f); close()
        }
    }
}

/** Soft aurora: two dim emerald/gold glows floating over the background. Sits behind content. */
@Composable
fun MerhabaAurora(modifier: Modifier = Modifier) {
    androidx.compose.foundation.Canvas(modifier.fillMaxSize()) {
        drawCircle(
            brush = Brush.radialGradient(
                listOf(MerhabaPrimary.copy(alpha = 0.16f), Color.Transparent),
                center = Offset(size.width * 0.85f, size.height * 0.12f), radius = size.width * 0.75f,
            )
        )
        drawCircle(
            brush = Brush.radialGradient(
                listOf(MerhabaGold.copy(alpha = 0.08f), Color.Transparent),
                center = Offset(size.width * 0.1f, size.height * 0.55f), radius = size.width * 0.65f,
            )
        )
        drawCircle(
            brush = Brush.radialGradient(
                listOf(MerhabaPrimaryDeep.copy(alpha = 0.14f), Color.Transparent),
                center = Offset(size.width * 0.5f, size.height * 1.05f), radius = size.width * 0.9f,
            )
        )
    }
}

/** Scattered confetti squares, the album background. Fixed positions so it never flickers. */
@Composable
fun MerhabaConfetti(modifier: Modifier = Modifier) {
    val dots = listOf(
        Triple(0.07f, 0.06f, MerhabaAccent), Triple(0.62f, 0.03f, Color(0xFF43C08A)),
        Triple(0.16f, 0.14f, Color(0xFF8E6BC8)), Triple(0.86f, 0.11f, Color(0xFFF4567F)),
        Triple(0.04f, 0.30f, Color(0xFFF4567F)), Triple(0.93f, 0.27f, MerhabaAccent),
        Triple(0.10f, 0.52f, Color(0xFF8E6BC8)), Triple(0.88f, 0.46f, Color(0xFF8E6BC8)),
        Triple(0.03f, 0.74f, MerhabaPrimary), Triple(0.95f, 0.68f, MerhabaPrimary),
        Triple(0.20f, 0.86f, Color(0xFFF4567F)), Triple(0.72f, 0.93f, Color(0xFF8E6BC8)),
    )
    androidx.compose.foundation.Canvas(modifier.fillMaxSize()) {
        dots.forEach { (fx, fy, c) ->
            drawRoundRect(
                color = c.copy(alpha = 0.85f),
                topLeft = Offset(size.width * fx, size.height * fy),
                size = androidx.compose.ui.geometry.Size(9.dp.toPx(), 9.dp.toPx()),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()),
            )
        }
    }
}

/** Lime stripe and green hill that close the bottom of the main screens. */
@Composable
fun MerhabaHill(modifier: Modifier = Modifier) {
    androidx.compose.foundation.Canvas(modifier.fillMaxWidth().height(72.dp)) {
        val h = size.height
        drawRect(color = MerhabaHillStripe, topLeft = Offset(0f, 0f), size = androidx.compose.ui.geometry.Size(size.width, 7.dp.toPx()))
        drawRoundRect(
            color = MerhabaHill,
            topLeft = Offset(-size.width * 0.15f, 18.dp.toPx()),
            size = androidx.compose.ui.geometry.Size(size.width * 1.3f, h * 2.2f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.width * 0.55f),
        )
    }
}

/** Full-screen scaffold: purple canvas, confetti, the closing hill, then content. */
@Composable
fun MerhabaCanvas(content: @Composable BoxScope.() -> Unit) {
    // The canvas colour comes from the Merhaba palette, not from whatever Material theme wraps the screen.
    Box(Modifier.fillMaxSize().background(MerhabaBg)) {
        MerhabaConfetti()
        MerhabaHill(Modifier.align(Alignment.BottomCenter))
        content()
    }
}

/** Frosted card for content that floats over the aurora or video. */
@Composable
fun GlassCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.055f)),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.09f)),
    ) { Column(Modifier.padding(16.dp), content = content) }
}

/** The album logo: two smiling faces joined by a dotted line, then the wordmark. */
@Composable
fun MerhabaBrandMark(tagline: String? = null, large: Boolean = false) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FaceBadge(MerhabaAccent, large)
            DottedLink(large)
            FaceBadge(MerhabaPrimary, large)
        }
        Spacer(Modifier.height(18.dp))
        Text("مرحبا", fontSize = if (large) 54.sp else 40.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaOnBg)
        if (tagline != null) {
            Spacer(Modifier.height(6.dp))
            Text(tagline, style = MaterialTheme.typography.bodyMedium, color = MerhabaOnBg.copy(alpha = 0.85f), textAlign = TextAlign.Center)
        }
    }
}

/** Primary action: full-width gradient pill. */
@Composable
fun MerhabaPrimaryButton(text: String, onClick: () -> Unit, enabled: Boolean = true, busy: Boolean = false, modifier: Modifier = Modifier, gold: Boolean = false, icon: ImageVector? = null) {
    val shape = RoundedCornerShape(50)
    Box(modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp)) {
        // Hard shadow: a solid ink pill offset behind the button, no blur.
        if (enabled) Box(Modifier.matchParentSize().offset(x = 4.dp, y = 4.dp).background(MerhabaInk, shape))
        Button(
            onClick = onClick, enabled = enabled && !busy,
            shape = shape,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (gold) MerhabaGold else MerhabaPrimary,
                contentColor = MerhabaInk,
                disabledContainerColor = MerhabaCard,
                disabledContentColor = MerhabaInk.copy(alpha = 0.45f),
            ),
            border = androidx.compose.foundation.BorderStroke(2.5.dp, MerhabaInk),
            contentPadding = PaddingValues(vertical = 14.dp),
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MerhabaInk)
            else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                if (icon != null) { Icon(icon, contentDescription = null, modifier = Modifier.size(19.dp)); Spacer(Modifier.width(8.dp)) }
                Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

/** Quiet secondary action, same pill shape. */
@Composable
fun MerhabaGhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, danger: Boolean = false, icon: ImageVector? = null) {
    // Ghost actions sit on the purple canvas: a cream outline and cream text, unless it is a danger action.
    OutlinedButton(
        onClick = onClick, shape = RoundedCornerShape(50),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = if (danger) MerhabaDanger else MerhabaOnBg),
        border = androidx.compose.foundation.BorderStroke(2.dp, if (danger) MerhabaDanger else MerhabaOnBg.copy(alpha = 0.85f)),
        contentPadding = PaddingValues(vertical = 13.dp),
        modifier = modifier.fillMaxWidth().height(50.dp),
    ) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        if (icon != null) { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge)
    } }
}

/** Screen header: optional back chevron (right side in RTL) plus the title. */
@Composable
fun MerhabaScreenHeader(title: String, onBack: (() -> Unit)? = null, subtitle: String? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(MerhabaCard).border(2.dp, MerhabaInk, CircleShape).clickable { onBack() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "رجوع", tint = MerhabaInk, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(10.dp))
        }
        Column {
            Text(title, style = MaterialTheme.typography.headlineMedium, color = MerhabaOnBg)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MerhabaOnBg.copy(alpha = 0.8f))
        }
    }
}

/** Standard screen body: aurora canvas, padding, header, then content. */
@Composable
fun MerhabaScreen(title: String, onBack: (() -> Unit)? = null, subtitle: String? = null, content: @Composable ColumnScope.() -> Unit) {
    MerhabaCanvas {
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp)) {
            MerhabaScreenHeader(title, onBack, subtitle)
            Spacer(Modifier.height(16.dp))
            content()
        }
    }
}

/** Cream card with an ink border and a hard (unblurred) shadow, as in the album design. */
@Composable
fun MerhabaCard(
    modifier: Modifier = Modifier,
    container: Color = MerhabaCard,
    shadow: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Box(modifier.fillMaxWidth().padding(end = if (shadow) 4.dp else 0.dp, bottom = if (shadow) 5.dp else 0.dp)) {
        if (shadow) {
            Box(Modifier.matchParentSize().offset(x = 4.dp, y = 5.dp).background(MerhabaInk, shape))
        }
        // Ink content colour: a card is a light surface, so default text must not inherit the canvas cream.
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides MerhabaInk,
        ) {
            Column(
                Modifier.fillMaxWidth().background(container, shape)
                    .border(if (shadow) 2.5.dp else 1.dp, MerhabaInk.copy(alpha = if (shadow) 1f else 0.25f), shape)
                    .padding(14.dp),
                content = content,
            )
        }
    }
}

/** Arabic relative time for server ISO timestamps: الآن، قبل ٥ د، قبل ساعتين، أمس، then the date. */
fun relTime(iso: String): String {
    val t = runCatching { java.time.Instant.parse(iso).toEpochMilli() }.getOrNull() ?: return iso.take(16).replace('T', ' ')
    val m = (System.currentTimeMillis() - t) / 60000
    return when {
        m < 1 -> "الآن"
        m < 60 -> "قبل $m د"
        m < 60 * 24 -> "قبل ${m / 60} س"
        m < 60 * 48 -> "أمس"
        else -> java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date(t))
    }
}

/** Pulsing placeholder card shown while a feed loads (Instagram-style skeleton). */
@Composable
fun MerhabaSkeletonCard() {
    val t = rememberInfiniteTransition(label = "sk")
    val a by t.animateFloat(0.4f, 0.9f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "ska")
    MerhabaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = a)))
            Spacer(Modifier.width(10.dp))
            Column {
                Box(Modifier.width(120.dp).height(12.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = a)))
                Spacer(Modifier.height(6.dp))
                Box(Modifier.width(70.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = a)))
            }
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = a)))
    }
}

/** Segmented control: one selected pill sliding inside a rounded track. */
@Composable
fun MerhabaSubTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    // Segmented control from the reference: a cream capsule, the active half filled in yellow.
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(MerhabaCard)
            .border(2.5.dp, MerhabaInk, RoundedCornerShape(50)).padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        labels.forEachIndexed { i, l ->
            val on = selected == i
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(50))
                    .background(if (on) MerhabaPrimary else Color.Transparent)
                    .clickable { onSelect(i) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    l, fontSize = 15.sp,
                    fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold,
                    color = if (on) MerhabaInk else MerhabaInk.copy(alpha = 0.6f),
                )
            }
        }
    }
}

/** Small status pill, e.g. "صديق". */
@Composable
fun MerhabaBadge(text: String, color: Color = MerhabaGold) {
    Box(Modifier.clip(RoundedCornerShape(50)).background(color).border(1.5.dp, MerhabaInk, RoundedCornerShape(50))) {
        Text(text, color = MerhabaInk, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp))
    }
}

/** Section label with a small gold tick, used to organize lists and forms. */
@Composable
fun MerhabaSectionTitle(text: String, modifier: Modifier = Modifier, color: Color = MerhabaOnBg) {
    Row(modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 4.dp, height = 16.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.titleMedium, color = color)
    }
}

/** Quick-action tile: icon in a tonal roundel above a label. */
@Composable
fun MerhabaIconTile(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = MerhabaPrimary, badge: Int = 0) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            Surface(
                onClick = onClick,
                shape = RoundedCornerShape(20.dp),
                color = tint.copy(alpha = 0.14f),
                modifier = Modifier.size(64.dp),
            ) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(26.dp)) } }
            if (badge > 0) Box(Modifier.align(Alignment.TopStart).clip(CircleShape).background(MerhabaGold).padding(horizontal = 5.dp, vertical = 1.dp)) {
                Text(if (badge > 9) "9+" else badge.toString(), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF3A2A05))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Avatar with a thin emerald-gold gradient ring. */
@Composable
fun MerhabaRingAvatar(name: String, image: ImageBitmap?, size: Int = 56, onClick: (() -> Unit)? = null) {
    // Album avatars: a cream disc with an ink outline, the photo (or the initial) inside.
    Box(
        Modifier.clickable(enabled = onClick != null, onClick = { onClick?.invoke() }).size((size + 6).dp).clip(CircleShape)
            .background(MerhabaCard).border(2.5.dp, MerhabaInk, CircleShape).padding(3.dp),
        contentAlignment = Alignment.Center,
    ) { Avatar(name, image, size.dp) }
}

/** Polished empty state: icon in a glow, headline, hint, optional action. */
@Composable
fun MerhabaEmptyState(icon: ImageVector, title: String, body: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center) {
            Box(Modifier.size(96.dp).clip(CircleShape).background(MerhabaCard).border(2.5.dp, MerhabaInk, CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = MerhabaInk, modifier = Modifier.size(38.dp))
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, color = MerhabaOnBg, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MerhabaOnBg.copy(alpha = 0.8f), textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            MerhabaPrimaryButton(actionLabel, onAction, modifier = Modifier.padding(horizontal = 40.dp))
        }
    }
}

/** Slow pulsing ring behind a hero element, e.g. the start button. */
@Composable
fun MerhabaPulseRing(size: Int, color: Color = MerhabaPrimary) {
    val t = rememberInfiniteTransition(label = "pulse")
    val v by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2200), RepeatMode.Restart), label = "pv")
    Box(Modifier.size((size + 60 * v).dp).border(2.dp, color.copy(alpha = (1f - v) * 0.5f), CircleShape))
}

/**
 * Bottom bar from the album design: a cream pill with an ink border and a hard shadow,
 * with the search/matching action raised in the middle as a yellow circle.
 * Icons only - the labels are the screen titles.
 */
@Composable
fun MerhabaNavBar(selected: String, messagesUnread: Int = 0, onSelect: (String) -> Unit) {
    val pill = RoundedCornerShape(50)
    val off = 1.9f
    val on = 2.7f
    Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
        Box(Modifier.matchParentSize().offset(y = 5.dp).background(MerhabaInk, pill))
        Row(
            Modifier.fillMaxWidth().height(74.dp).background(MerhabaCard, pill)
                .border(2.5.dp, MerhabaInk, pill).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            NavIcon(if (selected == "profile") NavIcons.person(on) else NavIcons.person(off), "حسابي", selected == "profile") { onSelect("profile") }
            NavIcon(if (selected == "messages") NavIcons.mail(on) else NavIcons.mail(off), "الرسائل", selected == "messages", messagesUnread) { onSelect("messages") }
            Box(Modifier.width(62.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(58.dp).offset(y = (-12).dp).clip(CircleShape).background(MerhabaPrimary)
                        .border(2.5.dp, MerhabaInk, CircleShape).clickable { onSelect("home") },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(NavIcons.search(2.2f), contentDescription = "بحث", tint = MerhabaInk, modifier = Modifier.size(27.dp))
                }
            }
            NavIcon(if (selected == "friends") NavIcons.face(on) else NavIcons.face(off), "الأصدقاء", selected == "friends") { onSelect("friends") }
            NavIcon(if (selected == "posts") NavIcons.photo(on) else NavIcons.photo(off), "المنشورات", selected == "posts") { onSelect("posts") }
        }
    }
}

@Composable
private fun NavIcon(icon: ImageVector, label: String, active: Boolean, badge: Int = 0, onClick: () -> Unit) {
    Column(
        Modifier.width(62.dp).clickable { onClick() }.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Unread messages are counted on the icon itself, so the number is visible from any page.
        BadgedBox(badge = {
            if (badge > 0) Badge(containerColor = MerhabaDanger, contentColor = Color.White) {
                Text(if (badge > 99) "99" else badge.toString(), fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
            }
        }) {
            Box(
                Modifier.size(34.dp).clip(CircleShape)
                    .background(if (active) MerhabaPrimary else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = label, tint = if (active) MerhabaInk else MerhabaInk.copy(alpha = 0.6f), modifier = Modifier.size(23.dp))
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(label, fontSize = 10.sp, fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
            color = if (active) MerhabaInk else MerhabaInk.copy(alpha = 0.6f), maxLines = 1)
    }
}


/** One round smiling face of the logo: filled circle, ink outline, two eyes and a smile. */
@Composable
private fun FaceBadge(color: Color, large: Boolean) {
    val d = if (large) 56.dp else 40.dp
    androidx.compose.foundation.Canvas(Modifier.size(d)) {
        val r = size.minDimension / 2
        drawCircle(color, radius = r)
        drawCircle(MerhabaInk, radius = r, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx()))
        val eye = r * 0.16f
        drawCircle(MerhabaInk, radius = eye, center = Offset(size.width * 0.34f, size.height * 0.40f))
        drawCircle(MerhabaInk, radius = eye, center = Offset(size.width * 0.66f, size.height * 0.40f))
        drawArc(
            color = MerhabaInk, startAngle = 20f, sweepAngle = 140f, useCenter = false,
            topLeft = Offset(size.width * 0.28f, size.height * 0.42f),
            size = androidx.compose.ui.geometry.Size(size.width * 0.44f, size.height * 0.34f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.6.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round),
        )
    }
}

/** The dotted line between the two faces. */
@Composable
private fun DottedLink(large: Boolean) {
    androidx.compose.foundation.Canvas(Modifier.width(if (large) 44.dp else 32.dp).height(6.dp)) {
        val n = 4
        val step = size.width / n
        repeat(n) { i ->
            drawCircle(MerhabaOnBg.copy(alpha = 0.9f), radius = 1.8.dp.toPx(), center = Offset(step * (i + 0.5f), size.height / 2))
        }
    }
}
