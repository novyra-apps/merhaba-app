package com.liqa.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Line icons drawn for the bottom bar: one 24dp grid, round caps, a single stroke weight.
 * Every icon is stroke-only on purpose - a filled shape tinted by Icon() turns into a solid
 * block when its detail is painted white instead of cut out, which is what made the posts
 * tab read as a filled square.
 */
object NavIcons {

    private fun line(name: String, weight: Float, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name, defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = weight,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
                pathBuilder = block,
            )
        }.build()

    /** Head and shoulders. */
    fun person(weight: Float): ImageVector = line("NavPerson", weight) {
        moveTo(12f, 4.2f)
        curveTo(14.1f, 4.2f, 15.8f, 5.9f, 15.8f, 8f)
        curveTo(15.8f, 10.1f, 14.1f, 11.8f, 12f, 11.8f)
        curveTo(9.9f, 11.8f, 8.2f, 10.1f, 8.2f, 8f)
        curveTo(8.2f, 5.9f, 9.9f, 4.2f, 12f, 4.2f)
        close()
        moveTo(4.6f, 20.2f)
        curveTo(4.6f, 16.1f, 7.9f, 14.2f, 12f, 14.2f)
        curveTo(16.1f, 14.2f, 19.4f, 16.1f, 19.4f, 20.2f)
    }

    /** Envelope with a closed flap. */
    fun mail(weight: Float): ImageVector = line("NavMail", weight) {
        moveTo(5f, 5.4f)
        horizontalLineTo(19f)
        curveTo(20.1f, 5.4f, 21f, 6.3f, 21f, 7.4f)
        verticalLineTo(16.6f)
        curveTo(21f, 17.7f, 20.1f, 18.6f, 19f, 18.6f)
        horizontalLineTo(5f)
        curveTo(3.9f, 18.6f, 3f, 17.7f, 3f, 16.6f)
        verticalLineTo(7.4f)
        curveTo(3f, 6.3f, 3.9f, 5.4f, 5f, 5.4f)
        close()
        moveTo(3.5f, 6.6f)
        lineTo(12f, 12.8f)
        lineTo(20.5f, 6.6f)
    }

    /** Photo: frame, horizon and sun. */
    fun photo(weight: Float): ImageVector = line("NavPhoto", weight) {
        moveTo(5f, 4.4f)
        horizontalLineTo(19f)
        curveTo(20.1f, 4.4f, 21f, 5.3f, 21f, 6.4f)
        verticalLineTo(17.6f)
        curveTo(21f, 18.7f, 20.1f, 19.6f, 19f, 19.6f)
        horizontalLineTo(5f)
        curveTo(3.9f, 19.6f, 3f, 18.7f, 3f, 17.6f)
        verticalLineTo(6.4f)
        curveTo(3f, 5.3f, 3.9f, 4.4f, 5f, 4.4f)
        close()
        moveTo(3.4f, 17.4f)
        lineTo(8.6f, 12.2f)
        lineTo(12.2f, 15.8f)
        lineTo(14.8f, 13.2f)
        lineTo(20.6f, 19f)
        moveTo(15.9f, 8.6f)
        curveTo(16.6f, 8.6f, 17.1f, 9.1f, 17.1f, 9.8f)
        curveTo(17.1f, 10.5f, 16.6f, 11f, 15.9f, 11f)
        curveTo(15.2f, 11f, 14.7f, 10.5f, 14.7f, 9.8f)
        curveTo(14.7f, 9.1f, 15.2f, 8.6f, 15.9f, 8.6f)
        close()
    }

    /** Friends: a smiling face. */
    fun face(weight: Float): ImageVector = line("NavFace", weight) {
        moveTo(12f, 3.4f)
        curveTo(16.8f, 3.4f, 20.6f, 7.2f, 20.6f, 12f)
        curveTo(20.6f, 16.8f, 16.8f, 20.6f, 12f, 20.6f)
        curveTo(7.2f, 20.6f, 3.4f, 16.8f, 3.4f, 12f)
        curveTo(3.4f, 7.2f, 7.2f, 3.4f, 12f, 3.4f)
        close()
        moveTo(9f, 10f)
        verticalLineTo(10.4f)
        moveTo(15f, 10f)
        verticalLineTo(10.4f)
        moveTo(8.4f, 14.2f)
        curveTo(9.3f, 15.5f, 10.5f, 16.1f, 12f, 16.1f)
        curveTo(13.5f, 16.1f, 14.7f, 15.5f, 15.6f, 14.2f)
    }

    /** Search: a magnifier, for the raised centre action. */
    fun search(weight: Float): ImageVector = line("NavSearch", weight) {
        moveTo(10.8f, 3.6f)
        curveTo(14.8f, 3.6f, 18f, 6.8f, 18f, 10.8f)
        curveTo(18f, 14.8f, 14.8f, 18f, 10.8f, 18f)
        curveTo(6.8f, 18f, 3.6f, 14.8f, 3.6f, 10.8f)
        curveTo(3.6f, 6.8f, 6.8f, 3.6f, 10.8f, 3.6f)
        close()
        moveTo(16.2f, 16.2f)
        lineTo(20.4f, 20.4f)
    }
}
