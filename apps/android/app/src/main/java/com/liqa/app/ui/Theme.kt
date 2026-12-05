package com.liqa.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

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
