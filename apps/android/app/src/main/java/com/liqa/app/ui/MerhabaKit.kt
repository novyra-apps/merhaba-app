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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import com.liqa.app.Str
import com.liqa.app.R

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
    // One canvas for the whole app: the «بلاط شامي» ground. The old hill and confetti are gone with
    // the album design; a screen never paints its own background colour.
    val t = com.liqa.app.ui.theme.Blat.t
    Box(Modifier.fillMaxSize().background(t.bg)) { content() }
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
        Text(Str.s(R.string.push_001), fontSize = if (large) 54.sp else 40.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaOnBg)
        if (tagline != null) {
            Spacer(Modifier.height(6.dp))
            Text(tagline, style = MaterialTheme.typography.bodyMedium, color = MerhabaOnBg.copy(alpha = 0.85f), textAlign = TextAlign.Center)
        }
    }
}

/** Primary action: full-width gradient pill. */
@Composable
fun MerhabaPrimaryButton(text: String, onClick: () -> Unit, enabled: Boolean = true, busy: Boolean = false, modifier: Modifier = Modifier, gold: Boolean = false, icon: ImageVector? = null) {
    com.liqa.app.ui.theme.BlatPrimaryButton(text = text, onClick = onClick, modifier = modifier, enabled = enabled, busy = busy)
}

/** Quiet secondary action, same pill shape. */
@Composable
fun MerhabaGhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, danger: Boolean = false, icon: ImageVector? = null) {
    com.liqa.app.ui.theme.BlatGhostButton(text = text, onClick = onClick, modifier = modifier, danger = danger)
}

/** Screen header: optional back chevron (right side in RTL) plus the title. */
@Composable
fun MerhabaScreenHeader(title: String, onBack: (() -> Unit)? = null, subtitle: String? = null) {
    val t = com.liqa.app.ui.theme.Blat.t
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(com.liqa.app.ui.theme.BlatTokens.radius)).background(t.card)
                    .border(com.liqa.app.ui.theme.BlatTokens.border, t.primary, RoundedCornerShape(com.liqa.app.ui.theme.BlatTokens.radius))
                    .clickable { onBack() },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = Str.s(R.string.callui_012), tint = t.ink, modifier = Modifier.size(20.dp)) }
            Spacer(Modifier.width(10.dp))
        }
        Column {
            Text(title, style = com.liqa.app.ui.theme.BlatType.title, color = t.ink)
            if (subtitle != null) Text(subtitle, style = com.liqa.app.ui.theme.BlatType.small, color = t.muted)
        }
    }
}

/** Standard screen body: aurora canvas, padding, header, then content. */
@Composable
fun MerhabaScreen(title: String, onBack: (() -> Unit)? = null, subtitle: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val t = com.liqa.app.ui.theme.Blat.t
    com.liqa.app.ui.theme.BlatCanvas(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = com.liqa.app.ui.theme.BlatTokens.pad, vertical = 16.dp)) {
            MerhabaScreenHeader(title, onBack, subtitle)
            Spacer(Modifier.height(com.liqa.app.ui.theme.BlatTokens.gap))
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
    com.liqa.app.ui.theme.BlatCard(modifier = modifier, container = container, content = content)
}

/** Arabic relative time for server ISO timestamps: الآن، قبل ٥ د، قبل ساعتين، أمس، then the date. */
fun relTime(iso: String): String {
    val t = runCatching { java.time.Instant.parse(iso).toEpochMilli() }.getOrNull() ?: return iso.take(16).replace('T', ' ')
    val m = (System.currentTimeMillis() - t) / 60000
    return when {
        m < 1 -> Str.s(R.string.merhabakit_001)
        m < 60 -> Str.f(R.string.fmt_before_min, m)
        m < 60 * 24 -> Str.f(R.string.fmt_before_hour, m / 60)
        m < 60 * 48 -> Str.s(R.string.merhabakit_002)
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
    com.liqa.app.ui.theme.BlatSegTabs(labels, selected, onSelect)
}

/** Small status pill, e.g. Str.s(R.string.push_023). */
@Composable
fun MerhabaBadge(text: String, color: Color = MerhabaGold) {
    com.liqa.app.ui.theme.BlatBadge(text, accent = color != MerhabaCard)
}

/** Section label with a small gold tick, used to organize lists and forms. */
@Composable
fun MerhabaSectionTitle(text: String, modifier: Modifier = Modifier, color: Color = MerhabaOnBg) {
    val t = com.liqa.app.ui.theme.Blat.t
    Row(modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 4.dp, height = 16.dp).clip(RoundedCornerShape(2.dp)).background(t.accent))
        Spacer(Modifier.width(8.dp))
        Text(text, style = com.liqa.app.ui.theme.BlatType.section, color = t.ink)
    }
}

/** Quick-action tile: icon in a tonal roundel above a label. */
@Composable
fun MerhabaIconTile(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = MerhabaPrimary, badge: Int = 0) {
    val t = com.liqa.app.ui.theme.Blat.t
    val shape = RoundedCornerShape(com.liqa.app.ui.theme.BlatTokens.radius)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            Box(
                Modifier.size(60.dp).clip(shape).background(t.card).border(com.liqa.app.ui.theme.BlatTokens.border, t.line, shape).clickable { onClick() },
                contentAlignment = Alignment.Center,
            ) { Icon(icon, contentDescription = label, tint = t.primary, modifier = Modifier.size(24.dp)) }
            if (badge > 0) Box(Modifier.align(Alignment.TopStart).clip(RoundedCornerShape(6.dp)).background(t.danger).padding(horizontal = 5.dp, vertical = 1.dp)) {
                Text(if (badge > 9) "9+" else badge.toString(), style = com.liqa.app.ui.theme.BlatType.caption, color = t.onPrimary)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = com.liqa.app.ui.theme.BlatType.caption, color = t.muted)
    }
}

/** The one letter an avatar shows when there is no photo: the first letter of the name, or Str.s(R.string.word_qmark). */
fun avatarInitial(name: String): String {
    val first = name.trim().firstOrNull { it.isLetterOrDigit() }
    return if (first == null) Str.s(R.string.word_qmark) else first.uppercase()
}

/** Avatar with a thin emerald-gold gradient ring. */
@Composable
fun MerhabaRingAvatar(name: String, image: ImageBitmap?, size: Int = 56, onClick: (() -> Unit)? = null) {
    val t = com.liqa.app.ui.theme.Blat.t
    val shape = RoundedCornerShape(com.liqa.app.ui.theme.BlatTokens.radius)
    Box(
        Modifier.clickable(enabled = onClick != null, onClick = { onClick?.invoke() }).size(size.dp).clip(shape)
            .background(t.card2).border(com.liqa.app.ui.theme.BlatTokens.border, t.primary, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) androidx.compose.foundation.Image(image, contentDescription = name, modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        else Text(avatarInitial(name), color = t.primary, fontSize = (size * 0.42f).sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, modifier = Modifier.semantics { contentDescription = name })
    }
}

/** Polished empty state: icon in a glow, headline, hint, optional action. */
@Composable
fun MerhabaEmptyState(icon: ImageVector, title: String, body: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    val t = com.liqa.app.ui.theme.Blat.t
    Column(Modifier.fillMaxWidth().padding(vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(88.dp).clip(RoundedCornerShape(com.liqa.app.ui.theme.BlatTokens.radiusLg)).background(t.card)
                .border(com.liqa.app.ui.theme.BlatTokens.border, t.line, RoundedCornerShape(com.liqa.app.ui.theme.BlatTokens.radiusLg)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null, tint = t.primary, modifier = Modifier.size(34.dp)) }
        Spacer(Modifier.height(14.dp))
        Text(title, style = com.liqa.app.ui.theme.BlatType.section, color = t.ink, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(body, style = com.liqa.app.ui.theme.BlatType.small, color = t.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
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
    com.liqa.app.ui.theme.BlatNavBar(selected, messagesUnread, onSelect)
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
