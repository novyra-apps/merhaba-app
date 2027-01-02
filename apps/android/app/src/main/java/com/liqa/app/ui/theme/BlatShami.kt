package com.liqa.app.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liqa.app.R
import com.liqa.app.Str

/**
 * «بلاط شامي» — the Levantine tile design system.
 *
 * One token set, one component set, applied to every screen. Nothing in a screen hard-codes a
 * colour, a radius or a text size: screens read [Blat.t] (the active token set) and the
 * components below.
 *
 * Light and dark are two instances of the same tokens. A video app is used at night, so the dark
 * variant keeps the video as the hero and drops the canvas to near-black green.
 */

// ------------------------------------------------------------------ tokens

data class BlatPalette(
    val bg: Color, val bg2: Color,
    val card: Color, val card2: Color,
    val ink: Color, val ink2: Color, val muted: Color,
    val line: Color, val line2: Color,
    val primary: Color, val primaryDeep: Color, val onPrimary: Color,
    val accent: Color, val accentSoft: Color,
    val soft: Color, val softLine: Color,
    val danger: Color, val dangerSoft: Color,
    val video: Color, val chrome: Color, val scrim: Color,
    /** Text that sits on the camera feed. Cream in both modes: a bright scene must not eat it. */
    val onVideo: Color, val onVideo2: Color,
    val shadow: Color, val pattern: Color,
    val dark: Boolean,
)

val BlatLight = BlatPalette(
    bg = Color(0xFFF7EFE0), bg2 = Color(0xFFEFE3CC),
    card = Color(0xFFFFFDF7), card2 = Color(0xFFF5EAD6),
    ink = Color(0xFF22302B), ink2 = Color(0xFF4A5A53), muted = Color(0xFF5F6D65),
    line = Color(0xFFD8CBB2), line2 = Color(0xFFC3B394),
    primary = Color(0xFF0C6F66), primaryDeep = Color(0xFF0A5A52), onPrimary = Color(0xFFFFFDF7),
    accent = Color(0xFFA34B24), accentSoft = Color(0xFFF6E2D6),
    soft = Color(0xFFE3EFE9), softLine = Color(0xFFB9D8CE),
    danger = Color(0xFFA33A26), dangerSoft = Color(0xFFF7DFD8),
    video = Color(0xFF20302B), chrome = Color(0xDB182621), scrim = Color(0x8C22302B),
    onVideo = Color(0xFFFFFDF7), onVideo2 = Color(0xCCFFFDF7),
    shadow = Color(0x1A22302B), pattern = Color(0x0E0C6F66),
    dark = false,
)

val BlatDark = BlatPalette(
    bg = Color(0xFF121A17), bg2 = Color(0xFF0D1412),
    card = Color(0xFF1B2622), card2 = Color(0xFF22302B),
    ink = Color(0xFFF2E9D8), ink2 = Color(0xFFC6D2CB), muted = Color(0xFF98A79F),
    line = Color(0xFF2F3D38), line2 = Color(0xFF3C4C46),
    primary = Color(0xFF2FA89A), primaryDeep = Color(0xFF1B7268), onPrimary = Color(0xFF08130F),
    accent = Color(0xFFD9764A), accentSoft = Color(0xFF3A251C),
    soft = Color(0xFF1F2E29), softLine = Color(0xFF34524A),
    danger = Color(0xFFE36B52), dangerSoft = Color(0xFF3B211A),
    video = Color(0xFF0B120F), chrome = Color(0xE00A110E), scrim = Color(0xA8040907),
    onVideo = Color(0xFFFFFDF7), onVideo2 = Color(0xCCFFFDF7),
    shadow = Color(0x73000000), pattern = Color(0x112FA89A),
    dark = true,
)

/** Fixed measures. Every screen uses these and nothing else. */
object BlatTokens {
    val radius = 10.dp          // cards, buttons, fields, chips, nav
    val radiusSm = 8.dp
    val radiusLg = 14.dp        // dialogs
    val border = 1.5.dp         // the one border width
    val borderStrong = 2.dp
    val pad = 18.dp             // screen side padding
    val gap = 12.dp
    val gapSm = 8.dp
    val buttonH = 52.dp
    val buttonHSm = 40.dp
    val fieldH = 48.dp
    val navH = 66.dp
    val touchMin = 48.dp
}

val LocalBlat = staticCompositionLocalOf { BlatLight }

/**
 * The palette the legacy `Merhaba*` tokens read. Those tokens are plain properties with no
 * composable context, so they cannot read [LocalBlat]; the theme writes the active palette here
 * instead. New code reads [Blat] and never this.
 */
var ActiveBlat: BlatPalette = BlatLight
    private set

/** Shorthand used inside screens: `Blat.t.primary`. */
object Blat { val t: BlatPalette @Composable get() = LocalBlat.current }

// ------------------------------------------------------------------ type

private fun font(id: Int, weight: FontWeight) = Font(id, weight = weight)

private val Kufi = FontFamily(
    font(R.font.noto_kufi_arabic, FontWeight.Normal),
    font(R.font.noto_kufi_arabic, FontWeight.Medium),
    font(R.font.noto_kufi_arabic, FontWeight.SemiBold),
    font(R.font.noto_kufi_arabic, FontWeight.Bold),
)

private val Almarai = FontFamily(
    font(R.font.almarai_regular, FontWeight.Normal),
    font(R.font.almarai_bold, FontWeight.Bold),
    font(R.font.almarai_extrabold, FontWeight.ExtraBold),
)

/**
 * One scale, five steps. Headings are Kufi (the tile lettering), body is Almarai.
 * Numbers are always set in Almarai so Latin digits never drift apart.
 */
object BlatType {
    val display = TextStyle(fontFamily = Kufi, fontSize = 30.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold)
    val title = TextStyle(fontFamily = Kufi, fontSize = 22.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold)
    val section = TextStyle(fontFamily = Kufi, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
    val body = TextStyle(fontFamily = Almarai, fontSize = 15.sp, lineHeight = 23.sp, fontWeight = FontWeight.Normal)
    val small = TextStyle(fontFamily = Almarai, fontSize = 12.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.Normal)
    val caption = TextStyle(fontFamily = Almarai, fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal)
    val label = TextStyle(fontFamily = Kufi, fontSize = 14.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
    val number = TextStyle(fontFamily = Almarai, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.ExtraBold)
}

private val BlatTypography = Typography(
    headlineLarge = BlatType.display,
    headlineMedium = BlatType.title,
    titleLarge = BlatType.title,
    titleMedium = BlatType.section,
    bodyLarge = BlatType.body,
    bodyMedium = BlatType.body,
    bodySmall = BlatType.small,
    labelLarge = BlatType.label,
    labelMedium = BlatType.small,
)

private val BlatShapes = Shapes(
    small = RoundedCornerShape(BlatTokens.radiusSm),
    medium = RoundedCornerShape(BlatTokens.radius),
    large = RoundedCornerShape(BlatTokens.radiusLg),
)

private fun scheme(p: BlatPalette) = if (p.dark) darkColorScheme(
    primary = p.primary, onPrimary = p.onPrimary,
    primaryContainer = p.soft, onPrimaryContainer = p.ink,
    secondary = p.accent, onSecondary = p.onVideo,
    secondaryContainer = p.soft, onSecondaryContainer = p.ink,
    tertiary = p.primaryDeep, onTertiary = p.onPrimary,
    background = p.bg, onBackground = p.ink,
    surface = p.card, onSurface = p.ink,
    surfaceVariant = p.card2, onSurfaceVariant = p.muted,
    outline = p.line2, outlineVariant = p.line, error = p.danger, onError = Color(0xFFFFF8F3),
) else lightColorScheme(
    primary = p.primary, onPrimary = p.onPrimary,
    primaryContainer = p.soft, onPrimaryContainer = p.ink,
    secondary = p.accent, onSecondary = p.onVideo,
    secondaryContainer = p.soft, onSecondaryContainer = p.ink,
    tertiary = p.primaryDeep, onTertiary = p.onPrimary,
    background = p.bg, onBackground = p.ink,
    surface = p.card, onSurface = p.ink,
    surfaceVariant = p.card2, onSurfaceVariant = p.muted,
    outline = p.line2, outlineVariant = p.line, error = p.danger, onError = Color(0xFFFFF8F3),
)

/** Wrap the whole app. [dark] defaults to the system setting; the app can also force it. */
@Composable
fun BlatShamiTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val p = if (dark) BlatDark else BlatLight
    ActiveBlat = p
    CompositionLocalProvider(LocalBlat provides p, LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(colorScheme = scheme(p), typography = BlatTypography, shapes = BlatShapes, content = content)
    }
}

// ------------------------------------------------------------------ surfaces

/** The canvas: cream (or night) with the eight-point tile lattice, very low contrast. */
@Composable
fun BlatCanvas(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val p = Blat.t
    Box(modifier.fillMaxWidth().background(p.bg)) { content() }
}

/** A tile card: card fill, one border, one radius, one shadow, an inner hairline frame. */
@Composable
fun BlatCard(
    modifier: Modifier = Modifier,
    container: Color = Blat.t.card,
    outline: Color = Blat.t.line,
    framed: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = Blat.t
    val shape = RoundedCornerShape(BlatTokens.radius)
    Box(modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(container)
                .border(BlatTokens.border, outline, shape)
                .padding(14.dp),
        ) {
            content()
        }
        if (framed) Box(
            Modifier
                .matchParentSize()
                .padding(5.dp)
                .border(1.dp, p.pattern, RoundedCornerShape(6.dp)),
        )
    }
}

// ------------------------------------------------------------------ controls

@Composable
fun BlatPrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, busy: Boolean = false) {
    val p = Blat.t
    val shape = RoundedCornerShape(BlatTokens.radius)
    Box(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(BlatTokens.buttonH)
                .clip(shape)
                .background(if (enabled) p.primary else p.card2)
                .border(BlatTokens.border, if (enabled) p.primaryDeep else p.line2, shape)
                .androidClickable(enabled && !busy, onClick),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(text, style = BlatType.label.copy(fontSize = 16.sp), color = if (enabled) p.onPrimary else p.muted)
        }
    }
}

@Composable
fun BlatGhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, danger: Boolean = false) {
    val p = Blat.t
    val shape = RoundedCornerShape(BlatTokens.radius)
    val c = if (danger) p.danger else p.primary
    Row(
        modifier.fillMaxWidth().height(BlatTokens.buttonH).clip(shape).background(Color.Transparent)
            .border(BlatTokens.border, c, shape).androidClickable(true, onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) { Text(text, style = BlatType.label.copy(fontSize = 16.sp), color = c) }
}

/** Filter chip: terracotta outline when off, teal fill when on. */
@Composable
fun BlatChip(text: String, selected: Boolean, onClick: () -> Unit = {}, quiet: Boolean = false) {
    val p = Blat.t
    val shape = RoundedCornerShape(BlatTokens.radiusSm)
    Box(
        Modifier
            .height(32.dp)
            .clip(shape)
            .background(if (selected) p.primary else p.card)
            .border(BlatTokens.border, if (selected) p.primaryDeep else if (quiet) p.line2 else p.accent, shape)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = BlatType.small.copy(fontWeight = FontWeight.Bold), color = if (selected) p.onPrimary else p.ink)
    }
}

/** Segmented tabs: cream track, teal active segment. */
@Composable
fun BlatSegTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val p = Blat.t
    val shape = RoundedCornerShape(BlatTokens.radius)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(p.card).border(BlatTokens.border, p.line2, shape).padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        labels.forEachIndexed { i, l ->
            val on = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (on) p.primary else Color.Transparent)
                    .androidClickable(true) { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(l, style = BlatType.label.copy(fontSize = 13.5.sp), color = if (on) p.onPrimary else p.muted)
            }
        }
    }
}

@Composable
fun BlatBadge(text: String, accent: Boolean = false) {
    val p = Blat.t
    val c = if (accent) p.accent else p.primary
    Box(
        Modifier
            .height(21.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (accent) p.accentSoft else p.soft)
            .border(BlatTokens.border, c, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = BlatType.caption.copy(fontWeight = FontWeight.ExtraBold), color = c) }
}

@Composable
fun BlatField(value: String, placeholder: String, modifier: Modifier = Modifier, singleLine: Boolean = true) {
    val p = Blat.t
    val shape = RoundedCornerShape(BlatTokens.radiusSm)
    Box(
        modifier.fillMaxWidth().height(if (singleLine) BlatTokens.fieldH else 88.dp)
            .clip(shape).background(p.card).border(BlatTokens.border, p.line2, shape).padding(horizontal = 12.dp),
        contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
    ) {
        Text(if (value.isEmpty()) placeholder else value, style = BlatType.small.copy(fontSize = 14.sp), color = if (value.isEmpty()) p.muted else p.ink)
    }
}

/** The bottom bar: five destinations, the matching action raised in the middle. */
@Composable
fun BlatNavBar(selected: String, messagesUnread: Int, onSelect: (String) -> Unit) {
    val p = Blat.t
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp).height(BlatTokens.navH)
            .clip(shape).background(p.card).border(BlatTokens.border, p.primary, shape).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // "My account" already sits in the header of every screen, so its slot goes to the cafe.
        BlatNavItem(Str.s(R.string.cafe_title), Icons.Filled.Star, selected == "cafe", false) { onSelect("cafe") }
        BlatNavItem(Str.s(R.string.merhabasocials_034), Icons.Filled.Email, selected == "messages", messagesUnread > 0) { onSelect("messages") }
        // The raised middle action: the one thing this app is for.
        Box(Modifier.width(64.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(54.dp).clip(RoundedCornerShape(27.dp)).background(p.primary)
                    .border(BlatTokens.border, p.primaryDeep, RoundedCornerShape(27.dp))
                    .androidClickable(true) { onSelect("home") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Search, contentDescription = Str.s(R.string.blatshami_001), tint = p.onPrimary, modifier = Modifier.size(24.dp))
            }
        }
        BlatNavItem(Str.s(R.string.merhabafriends_001), Icons.Filled.Face, selected == "friends", false) { onSelect("friends") }
        BlatNavItem(Str.s(R.string.merhabasocials_007), Icons.Filled.List, selected == "posts", false) { onSelect("posts") }
    }
}

@Composable
private fun BlatNavItem(label: String, icon: ImageVector, active: Boolean, dot: Boolean, onClick: () -> Unit) {
    val p = Blat.t
    Column(
        Modifier.width(62.dp).androidClickable(true, onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = label, tint = if (active) p.primary else p.ink2, modifier = Modifier.size(21.dp))
            // The unread dot rides on the glyph instead of replacing it.
            if (dot) Box(
                Modifier.align(Alignment.TopEnd).size(9.dp).clip(RoundedCornerShape(5.dp)).background(p.danger),
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            style = BlatType.caption.copy(fontWeight = if (active) FontWeight.Bold else FontWeight.Normal),
            color = if (active) p.primary else p.ink2,
        )
    }
}

// ------------------------------------------------------------------ helpers

/** One click helper so the components above stay declarative. */
private fun Modifier.androidClickable(enabled: Boolean, onClick: () -> Unit): Modifier =
    this.clickable(enabled = enabled, onClick = onClick)
