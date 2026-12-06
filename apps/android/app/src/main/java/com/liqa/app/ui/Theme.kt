package com.liqa.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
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

/* ---- Merhaba identity: warm welcome. Emerald and gold on deep green charcoal. ---- */
val MerhabaBg = Color(0xFF0C1411)
val MerhabaSurface = Color(0xFF152019)
val MerhabaSurface2 = Color(0xFF1E2C24)
val MerhabaPrimary = Color(0xFF2FBF9B)
val MerhabaPrimaryDeep = Color(0xFF0E7A60)
val MerhabaGold = Color(0xFFE7B95A)
val MerhabaOnSurface = Color(0xFFF0F5F1)
val MerhabaMuted = Color(0xFF93ACA1)
val MerhabaDanger = Color(0xFFE5606C)
/** Video-call chrome behind cameras: same family as the app background, darker. */
val MerhabaVideoBg = Color(0xFF0A100D)

val MerhabaGradient = Brush.linearGradient(listOf(MerhabaPrimaryDeep, MerhabaPrimary))
val MerhabaGoldGradient = Brush.linearGradient(listOf(Color(0xFFB98A2E), MerhabaGold))

private val MerhabaColors = darkColorScheme(
    primary = MerhabaPrimary,
    onPrimary = Color(0xFF06251D),
    primaryContainer = MerhabaSurface2,
    onPrimaryContainer = MerhabaOnSurface,
    secondary = MerhabaGold,
    onSecondary = Color(0xFF3A2A05),
    secondaryContainer = Color(0xFF1F4A3C),
    onSecondaryContainer = MerhabaOnSurface,
    tertiary = MerhabaGold,
    tertiaryContainer = Color(0xFF4A3A15),
    onTertiaryContainer = MerhabaOnSurface,
    surfaceTint = MerhabaPrimary,
    background = MerhabaBg,
    onBackground = MerhabaOnSurface,
    surface = MerhabaSurface,
    onSurface = MerhabaOnSurface,
    surfaceVariant = MerhabaSurface2,
    onSurfaceVariant = MerhabaMuted,
    outline = Color(0xFF3A4F45),
    error = MerhabaDanger,
    onError = Color.White,
)

private val MerhabaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
)

private val MerhabaType = Typography(
    headlineLarge = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold),
    headlineMedium = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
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
