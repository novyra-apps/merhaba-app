package com.liqa.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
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
        builder()
            // Lid and body are split by a gap: the gap is the ribbon, so it reads as a present and
            // not as a drawer even at 21 dp in one colour.
            .path(fill = SolidColor(Color.White)) {
                moveTo(3f, 7f); horizontalLineTo(10.6f); verticalLineTo(10f); horizontalLineTo(3f); close()
                moveTo(13.4f, 7f); horizontalLineTo(21f); verticalLineTo(10f); horizontalLineTo(13.4f); close()
                moveTo(4f, 11.5f); horizontalLineTo(10.6f); verticalLineTo(20.5f); horizontalLineTo(4f); close()
                moveTo(13.4f, 11.5f); horizontalLineTo(20f); verticalLineTo(20.5f); horizontalLineTo(13.4f); close()
                // The bow.
                moveTo(7.4f, 4.6f)
                arcToRelative(2.1f, 2.1f, 0f, isMoreThanHalf = true, isPositiveArc = true, 4.2f, 0f)
                arcToRelative(2.1f, 2.1f, 0f, isMoreThanHalf = true, isPositiveArc = true, -4.2f, 0f); close()
                moveTo(12.4f, 4.6f)
                arcToRelative(2.1f, 2.1f, 0f, isMoreThanHalf = true, isPositiveArc = true, 4.2f, 0f)
                arcToRelative(2.1f, 2.1f, 0f, isMoreThanHalf = true, isPositiveArc = true, -4.2f, 0f); close()
            }.build()
    }

    val Flag: ImageVector by lazy {
        builder().path(fill = SolidColor(Color.White)) {
            moveTo(5f, 3f); horizontalLineToRelative(2f); verticalLineToRelative(18f); horizontalLineToRelative(-2f); close()
            moveTo(7f, 4f); horizontalLineToRelative(10f); lineToRelative(-2.5f, 3.5f); lineToRelative(2.5f, 3.5f); horizontalLineTo(7f); close()
        }.build()
    }

    val Flip: ImageVector by lazy {
        // A camera with two opposing arrows: this button switches camera, so it must not look like
        // a reload arrow and must not look like a heart.
        builder().path(stroke = SolidColor(Color.White), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(3f, 10f); lineTo(7f, 10f); lineTo(8.4f, 7.6f); lineTo(15.6f, 7.6f); lineTo(17f, 10f)
            lineTo(21f, 10f); lineTo(21f, 19f); lineTo(3f, 19f); close()
            moveTo(8f, 13.2f); lineTo(16f, 13.2f)
            moveTo(14.2f, 11.4f); lineTo(16f, 13.2f); lineTo(14.2f, 15f)
            moveTo(16f, 16.6f); lineTo(8f, 16.6f)
            moveTo(9.8f, 14.8f); lineTo(8f, 16.6f); lineTo(9.8f, 18.4f)
        }.build()
    }

    val Next: ImageVector by lazy {
        builder().path(stroke = SolidColor(Color.White), strokeLineWidth = 2.6f, strokeLineCap = StrokeCap.Round) {
            moveTo(14f, 5f); lineToRelative(-7f, 7f); lineToRelative(7f, 7f)
        }.path(stroke = SolidColor(Color.White), strokeLineWidth = 2.6f, strokeLineCap = StrokeCap.Round) {
            moveTo(20f, 5f); lineToRelative(-7f, 7f); lineToRelative(7f, 7f)
        }.build()
    }

    /** A paper plane: the send action, pointing the way the layout runs. */
    val Send: ImageVector by lazy {
        builder().path(fill = SolidColor(Color.White)) {
            moveTo(3f, 20f); lineTo(21f, 12f); lineTo(3f, 4f); lineTo(3f, 10.4f)
            lineTo(14f, 12f); lineTo(3f, 13.6f); close()
        }.build()
    }

    /** A globe: the translation switch, so it is never mistaken for the messages icon. */
    val Translate: ImageVector by lazy {
        builder().path(stroke = SolidColor(Color.White), strokeLineWidth = 1.7f, strokeLineCap = StrokeCap.Round) {
            moveTo(3f, 12f)
            arcToRelative(9f, 9f, 0f, isMoreThanHalf = true, isPositiveArc = true, 18f, 0f)
            arcToRelative(9f, 9f, 0f, isMoreThanHalf = true, isPositiveArc = true, -18f, 0f)
            moveTo(3.4f, 9f); lineTo(20.6f, 9f)
            moveTo(3.4f, 15f); lineTo(20.6f, 15f)
            moveTo(12f, 3f); arcToRelative(5.5f, 9f, 0f, isMoreThanHalf = false, isPositiveArc = true, 0f, 18f)
            arcToRelative(5.5f, 9f, 0f, isMoreThanHalf = false, isPositiveArc = true, 0f, -18f)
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

    /** A clock: the call history inside a conversation. */
    val History: ImageVector by lazy {
        builder().path(stroke = SolidColor(Color.White), strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round) {
            moveTo(12f, 3.2f)
            curveTo(7.1f, 3.2f, 3.2f, 7.1f, 3.2f, 12f)
            curveTo(3.2f, 16.9f, 7.1f, 20.8f, 12f, 20.8f)
            curveTo(16.9f, 20.8f, 20.8f, 16.9f, 20.8f, 12f)
            curveTo(20.8f, 7.1f, 16.9f, 3.2f, 12f, 3.2f)
            close()
        }.path(stroke = SolidColor(Color.White), strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round) {
            moveTo(12f, 7f); lineTo(12f, 12.3f); lineTo(15.6f, 14.4f)
        }.build()
    }
}
