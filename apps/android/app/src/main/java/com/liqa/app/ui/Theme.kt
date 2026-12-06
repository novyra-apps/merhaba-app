package com.liqa.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/* ---- Liqa identity (parked app, kept untouched) ---- */
val LiqaBackground = Color(0xFF0E0B1E)
val LiqaSurface = Color(0xFF1A1533)
val LiqaPrimary = Color(0xFF7C5CFF)
val LiqaSecondary = Color(0xFF00D4C8)
val LiqaAccent = Color(0xFFFF5C8A)
val LiqaGold = Color(0xFFFFC94D)
val LiqaOnSurface = Color(0xFFF2F0FF)
val LiqaMuted = Color(0xFF9B94C4)

private val LiqaColors = darkColorScheme(
    primary = LiqaPrimary,
    secondary = LiqaSecondary,
    tertiary = LiqaAccent,
    background = LiqaBackground,
    surface = LiqaSurface,
    surfaceVariant = Color(0xFF241D45),
    onBackground = LiqaOnSurface,
    onSurface = LiqaOnSurface,
    onSurfaceVariant = LiqaMuted,
    onPrimary = Color.White,
    onSecondary = Color(0xFF04202A)
)

@Composable
fun LiqaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = LiqaColors) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            content()
        }
    }
}

/* ---- Merhaba identity: switchable design palettes (Ahmad picks the direction). ---- */
enum class MerhabaDesign { EMERALD, NEON, LIGHT, GOLD }

data class MerhabaPalette(
    val bg: Color, val surface: Color, val surface2: Color, val surface3: Color,
    val primary: Color, val primaryDeep: Color, val gold: Color, val goldDeep: Color,
    val onSurface: Color, val muted: Color, val danger: Color, val outline: Color, val videoBg: Color,
    /** Second gradient stop for primary CTAs (the "neon" look). */
    val accent: Color,
)

private val PaletteEmerald = MerhabaPalette(
    bg = Color(0xFF0B1310), surface = Color(0xFF14211B), surface2 = Color(0xFF1D2E25), surface3 = Color(0xFF24382E),
    primary = Color(0xFF35C89F), primaryDeep = Color(0xFF0E7A60), gold = Color(0xFFE9BE62), goldDeep = Color(0xFFB98A2E),
    onSurface = Color(0xFFF0F5F1), muted = Color(0xFF96AFA3), danger = Color(0xFFE5606C), outline = Color(0xFF385048), videoBg = Color(0xFF0A100D), accent = Color(0xFF35C89F),
)

private val PaletteNeon = MerhabaPalette(
    bg = Color(0xFF0C0913), surface = Color(0xFF181124), surface2 = Color(0xFF241C33), surface3 = Color(0xFF2F2544),
    primary = Color(0xFF8B5CF6), primaryDeep = Color(0xFF6D28D9), gold = Color(0xFFF5C044), goldDeep = Color(0xFFB98A2E),
    onSurface = Color(0xFFF4F2FA), muted = Color(0xFF8E86A3), danger = Color(0xFFE5484D), outline = Color(0xFF2A2138), videoBg = Color(0xFF0C0913), accent = Color(0xFFEC4899),
)

private val PaletteLight = MerhabaPalette(
    bg = Color(0xFFFFFFFF), surface = Color(0xFFF6F7F9), surface2 = Color(0xFFF3F4F6), surface3 = Color(0xFFE9EBEF),
    primary = Color(0xFF2563EB), primaryDeep = Color(0xFF1D4ED8), gold = Color(0xFFD97706), goldDeep = Color(0xFFB45309),
    onSurface = Color(0xFF111827), muted = Color(0xFF6B7280), danger = Color(0xFFE5484D), outline = Color(0xFFE5E7EB), videoBg = Color(0xFF0B1220), accent = Color(0xFF2563EB),
)

private val PaletteGold = MerhabaPalette(
    bg = Color(0xFF14110B), surface = Color(0xFF1B1710), surface2 = Color(0xFF241E12), surface3 = Color(0xFF2E2617),
    primary = Color(0xFFE3B341), primaryDeep = Color(0xFFB98A2E), gold = Color(0xFFE3B341), goldDeep = Color(0xFFB98A2E),
    onSurface = Color(0xFFF5EFE3), muted = Color(0xFF9C8F78), danger = Color(0xFFE5484D), outline = Color(0xFF33291A), videoBg = Color(0xFF14110B), accent = Color(0xFFF5D67B),
)

fun merhabaPalette(design: MerhabaDesign): MerhabaPalette = when (design) {
    MerhabaDesign.EMERALD -> PaletteEmerald
    MerhabaDesign.NEON -> PaletteNeon
    MerhabaDesign.LIGHT -> PaletteLight
    MerhabaDesign.GOLD -> PaletteGold
}

/** The active design. Set once at app start; screens read the colors below. */
var MerhabaActiveDesign = MerhabaDesign.NEON
private val P: MerhabaPalette get() = merhabaPalette(MerhabaActiveDesign)

val MerhabaBg get() = P.bg
val MerhabaSurface get() = P.surface
val MerhabaSurface2 get() = P.surface2
val MerhabaSurface3 get() = P.surface3
val MerhabaPrimary get() = P.primary
val MerhabaPrimaryDeep get() = P.primaryDeep
val MerhabaGold get() = P.gold
val MerhabaGoldDeep get() = P.goldDeep
val MerhabaOnSurface get() = P.onSurface
val MerhabaMuted get() = P.muted
val MerhabaDanger get() = P.danger
val MerhabaOutline get() = P.outline
/** Video-call chrome behind cameras: same family as the app background, darker. */
val MerhabaVideoBg get() = P.videoBg

val MerhabaAccent get() = P.accent
val MerhabaGradient: Brush get() = Brush.linearGradient(listOf(MerhabaPrimary, MerhabaAccent))
val MerhabaGoldGradient: Brush get() = Brush.linearGradient(listOf(MerhabaGoldDeep, MerhabaGold))

private val MerhabaColors get() = (
    if (MerhabaActiveDesign == MerhabaDesign.LIGHT) lightColorScheme(
        primary = MerhabaPrimary,
        onPrimary = Color.White,
        primaryContainer = MerhabaSurface2,
        onPrimaryContainer = MerhabaOnSurface,
        inversePrimary = MerhabaPrimaryDeep,
        secondary = MerhabaGold,
        onSecondary = Color.White,
        secondaryContainer = MerhabaSurface3,
        onSecondaryContainer = MerhabaOnSurface,
        tertiary = MerhabaGold,
        tertiaryContainer = MerhabaSurface3,
        onTertiaryContainer = MerhabaOnSurface,
        surfaceTint = MerhabaPrimary,
        background = MerhabaBg,
        onBackground = MerhabaOnSurface,
        surface = MerhabaSurface,
        onSurface = MerhabaOnSurface,
        surfaceVariant = MerhabaSurface2,
        onSurfaceVariant = MerhabaMuted,
        surfaceContainerLowest = MerhabaBg,
        surfaceContainerLow = MerhabaSurface,
        surfaceContainer = MerhabaSurface2,
        surfaceContainerHigh = MerhabaSurface3,
        outline = MerhabaOutline,
        outlineVariant = MerhabaSurface3,
        error = MerhabaDanger,
        onError = Color.White,
    ) else darkColorScheme(
    primary = MerhabaPrimary,
    onPrimary = if (MerhabaActiveDesign == MerhabaDesign.GOLD) Color(0xFF241A05) else Color(0xFF05231C),
    primaryContainer = MerhabaSurface2,
    onPrimaryContainer = MerhabaOnSurface,
    inversePrimary = MerhabaPrimaryDeep,
    secondary = MerhabaGold,
    onSecondary = Color(0xFF3A2A05),
    secondaryContainer = MerhabaSurface3,
    onSecondaryContainer = MerhabaOnSurface,
    tertiary = MerhabaGold,
    tertiaryContainer = MerhabaSurface3,
    onTertiaryContainer = MerhabaOnSurface,
    surfaceTint = MerhabaPrimary,
    background = MerhabaBg,
    onBackground = MerhabaOnSurface,
    surface = MerhabaSurface,
    onSurface = MerhabaOnSurface,
    surfaceVariant = MerhabaSurface2,
    onSurfaceVariant = MerhabaMuted,
    surfaceContainerLowest = MerhabaBg,
    surfaceContainerLow = MerhabaSurface,
    surfaceContainer = MerhabaSurface2,
    surfaceContainerHigh = MerhabaSurface3,
    outline = MerhabaOutline,
    outlineVariant = MerhabaSurface3,
    error = MerhabaDanger,
    onError = Color.White,
))

private val MerhabaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
)

private val MerhabaType = Typography(
    headlineLarge = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold, lineHeight = 38.sp),
    headlineMedium = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 32.sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 27.sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
)

@Composable
fun MerhabaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = MerhabaColors, shapes = MerhabaShapes, typography = MerhabaType) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            content()
        }
    }
}
