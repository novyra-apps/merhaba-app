package com.liqa.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Merhaba's flat vector icon set (professional look, no emoji glyphs).
 * All icons are white-on-transparent; Icon(tint = ...) recolors them.
 */
object MIcons {

    private fun builder() = ImageVector.Builder(
        defaultWidth = 24.dp, defaultHeight = 24.dp,
        viewportWidth = 24f, viewportHeight = 24f,
    )

    val Cam: ImageVector by lazy {
        builder().path(fill = SolidColor(Color.White)) {
            moveTo(4f, 7f); horizontalLineToRelative(8f); arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 2f, 2f)
            verticalLineToRelative(6f); arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, -2f, 2f)
            horizontalLineTo(4f); arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, -2f, -2f)
            verticalLineTo(9f); arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 2f, -2f); close()
            moveTo(14f, 10f); lineToRelative(6f, -3f); verticalLineToRelative(10f); lineToRelative(-6f, -3f); close()
        }.build()
    }

    val CamOff: ImageVector by lazy {
        builder().path(fill = SolidColor(Color.White)) {
            moveTo(4f, 7f); horizontalLineToRelative(8f); arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 2f, 2f)
            verticalLineToRelative(6f); arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, -2f, 2f)
            horizontalLineTo(4f); arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, -2f, -2f)
            verticalLineTo(9f); arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 2f, -2f); close()
            moveTo(14f, 10f); lineToRelative(6f, -3f); verticalLineToRelative(10f); lineToRelative(-6f, -3f); close()
        }.path(stroke = SolidColor(Color.White), strokeLineWidth = 2.4f, strokeLineCap = StrokeCap.Round) {
            moveTo(3f, 3f); lineTo(21f, 21f)
        }.build()
    }

    val Mic: ImageVector by lazy {
        builder().path(fill = SolidColor(Color.White)) {
            moveTo(9f, 3f); horizontalLineToRelative(6f); arcToRelative(3f, 3f, 0f, isMoreThanHalf = false, isPositiveArc = true, 3f, 3f)
            verticalLineToRelative(5f); arcToRelative(3f, 3f, 0f, isMoreThanHalf = false, isPositiveArc = true, -3f, 3f)
            horizontalLineTo(9f); arcToRelative(3f, 3f, 0f, isMoreThanHalf = false, isPositiveArc = true, -3f, -3f)
            verticalLineTo(6f); arcToRelative(3f, 3f, 0f, isMoreThanHalf = false, isPositiveArc = true, 3f, -3f); close()
            moveTo(5f, 11f); arcToRelative(7f, 7f, 0f, isMoreThanHalf = false, isPositiveArc = false, 14f, 0f); horizontalLineToRelative(-2f)
            arcToRelative(5f, 5f, 0f, isMoreThanHalf = false, isPositiveArc = true, -10f, 0f); close()
            moveTo(11f, 18f); horizontalLineToRelative(2f); verticalLineToRelative(3f); horizontalLineToRelative(-2f); close()
        }.build()
    }

    val MicOff: ImageVector by lazy {
        builder().path(fill = SolidColor(Color.White)) {
            moveTo(9f, 3f); horizontalLineToRelative(6f); arcToRelative(3f, 3f, 0f, isMoreThanHalf = false, isPositiveArc = true, 3f, 3f)
            verticalLineToRelative(5f); arcToRelative(3f, 3f, 0f, isMoreThanHalf = false, isPositiveArc = true, -3f, 3f)
            horizontalLineTo(9f); arcToRelative(3f, 3f, 0f, isMoreThanHalf = false, isPositiveArc = true, -3f, -3f)
            verticalLineTo(6f); arcToRelative(3f, 3f, 0f, isMoreThanHalf = false, isPositiveArc = true, 3f, -3f); close()
            moveTo(5f, 11f); arcToRelative(7f, 7f, 0f, isMoreThanHalf = false, isPositiveArc = false, 14f, 0f); horizontalLineToRelative(-2f)
            arcToRelative(5f, 5f, 0f, isMoreThanHalf = false, isPositiveArc = true, -10f, 0f); close()
            moveTo(11f, 18f); horizontalLineToRelative(2f); verticalLineToRelative(3f); horizontalLineToRelative(-2f); close()
        }.path(stroke = SolidColor(Color.White), strokeLineWidth = 2.4f, strokeLineCap = StrokeCap.Round) {
            moveTo(3f, 3f); lineTo(21f, 21f)
        }.build()
    }

    val Chat: ImageVector by lazy {
        builder().path(fill = SolidColor(Color.White)) {
            moveTo(4f, 5f); horizontalLineToRelative(16f); arcToRelative(1f, 1f, 0f, isMoreThanHalf = false, isPositiveArc = true, 1f, 1f)
            verticalLineToRelative(10f); arcToRelative(1f, 1f, 0f, isMoreThanHalf = false, isPositiveArc = true, -1f, 1f)
            horizontalLineTo(9f); lineToRelative(-5f, 4f); verticalLineTo(6f); arcToRelative(1f, 1f, 0f, isMoreThanHalf = false, isPositiveArc = true, 1f, -1f); close()
        }.build()
    }

    val Heart: ImageVector by lazy {
        builder().path(fill = SolidColor(Color.White)) {
            moveTo(12f, 20f)
            curveToRelative(-3f, -2f, -7f, -5.5f, -9f, -9f)
            arcToRelative(5f, 5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 9f, -3f)
            arcToRelative(5f, 5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 9f, 3f)
            curveToRelative(-2f, 3.5f, -6f, 7f, -9f, 9f); close()
        }.build()
    }

    val Gift: ImageVector by lazy {
        builder().path(fill = SolidColor(Color.White)) {
            moveTo(4f, 9f); horizontalLineToRelative(16f); verticalLineToRelative(9f); arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, -2f, 2f)
            horizontalLineTo(6f); arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, -2f, -2f); close()
            moveTo(3f, 6f); horizontalLineToRelative(18f); arcToRelative(1f, 1f, 0f, isMoreThanHalf = false, isPositiveArc = true, 1f, 1f)
            verticalLineToRelative(3f); horizontalLineTo(2f); verticalLineTo(7f); arcToRelative(1f, 1f, 0f, isMoreThanHalf = false, isPositiveArc = true, 1f, -1f); close()
        }.path(fill = SolidColor(Color(0x55000000))) {
            moveTo(11f, 6f); horizontalLineToRelative(2f); verticalLineToRelative(14f); horizontalLineToRelative(-2f); close()
        }.build()
    }

    val Flag: ImageVector by lazy {
        builder().path(fill = SolidColor(Color.White)) {
            moveTo(5f, 3f); horizontalLineToRelative(2f); verticalLineToRelative(18f); horizontalLineToRelative(-2f); close()
            moveTo(7f, 4f); horizontalLineToRelative(10f); lineToRelative(-2.5f, 3.5f); lineToRelative(2.5f, 3.5f); horizontalLineTo(7f); close()
        }.build()
    }

    val Flip: ImageVector by lazy {
        builder().path(fill = SolidColor(Color.White)) {
            moveTo(7f, 7f); arcToRelative(7f, 7f, 0f, isMoreThanHalf = false, isPositiveArc = true, 12f, 3f)
            lineToRelative(2f, -2f); verticalLineToRelative(6f); horizontalLineToRelative(-6f); lineToRelative(2.5f, -2.5f)
            arcToRelative(5f, 5f, 0f, isMoreThanHalf = false, isPositiveArc = false, -9.5f, -2.5f); close()
        }.build()
    }

    val Next: ImageVector by lazy {
        builder().path(stroke = SolidColor(Color.White), strokeLineWidth = 2.6f, strokeLineCap = StrokeCap.Round) {
            moveTo(14f, 5f); lineToRelative(-7f, 7f); lineToRelative(7f, 7f)
        }.path(stroke = SolidColor(Color.White), strokeLineWidth = 2.6f, strokeLineCap = StrokeCap.Round) {
            moveTo(20f, 5f); lineToRelative(-7f, 7f); lineToRelative(7f, 7f)
        }.build()
    }

    val Close: ImageVector by lazy {
        builder().path(stroke = SolidColor(Color.White), strokeLineWidth = 2.6f, strokeLineCap = StrokeCap.Round) {
            moveTo(6f, 6f); lineToRelative(12f, 12f)
            moveTo(18f, 6f); lineTo(6f, 18f)
        }.build()
    }

    val Sparkle: ImageVector by lazy {
        builder().path(fill = SolidColor(Color.White)) {
            moveTo(12f, 3f); lineToRelative(1.8f, 5.2f); lineToRelative(5.2f, 1.8f); lineToRelative(-5.2f, 1.8f)
            lineToRelative(-1.8f, 5.2f); lineToRelative(-1.8f, -5.2f); lineToRelative(-5.2f, -1.8f); lineToRelative(5.2f, -1.8f); close()
        }.build()
    }

    val AddFriend: ImageVector by lazy {
        builder().path(fill = SolidColor(Color.White)) {
            moveTo(10f, 4f); arcToRelative(4f, 4f, 0f, isMoreThanHalf = true, isPositiveArc = false, 0.001f, 0f); close()
            moveTo(2f, 19f); arcToRelative(8f, 8f, 0f, isMoreThanHalf = false, isPositiveArc = true, 16f, 0f); close()
        }.path(stroke = SolidColor(Color.White), strokeLineWidth = 2.4f, strokeLineCap = StrokeCap.Round) {
            moveTo(18f, 13f); verticalLineToRelative(6f)
            moveTo(15f, 16f); horizontalLineToRelative(6f)
        }.build()
    }

    val Check: ImageVector by lazy {
        builder().path(stroke = SolidColor(Color.White), strokeLineWidth = 2.6f, strokeLineCap = StrokeCap.Round) {
            moveTo(4f, 12.5f); lineToRelative(5.5f, 5.5f); lineTo(20f, 6f)
        }.build()
    }
}
