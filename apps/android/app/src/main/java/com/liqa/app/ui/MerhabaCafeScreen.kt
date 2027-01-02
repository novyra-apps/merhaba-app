package com.liqa.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liqa.app.MCafe
import com.liqa.app.MCafePerson
import com.liqa.app.R
import com.liqa.app.Str
import com.liqa.app.ui.theme.Blat
import com.liqa.app.ui.theme.BlatTokens

/** How long one shelf lasts. The server owns this; the ring is drawn from the same number. */
private const val WINDOW_SECONDS = 30 * 60

/**
 * The cafe: a shelf of people the user does not know yet, and a ring that counts down to the moment
 * it changes. The countdown is the point of the screen: the shelf is worth a look because it is not
 * the same shelf in half an hour, and the ring says exactly how long that is.
 */
@Composable
fun MerhabaCafeScreen(
    shelf: MCafe?,
    avatar: (String) -> ImageBitmap?,
    secondsLeft: Int,
    busy: Boolean,
    onBack: () -> Unit,
    onAdd: (MCafePerson) -> Unit,
    onOpen: (MCafePerson) -> Unit,
    onRefresh: () -> Unit,
    added: Set<String> = emptySet(),
) {
    MerhabaScreen(Str.s(R.string.cafe_title), onBack = onBack, subtitle = Str.s(R.string.cafe_subtitle)) {
        CafeCountdown(secondsLeft, busy, onRefresh)
        Spacer(Modifier.height(14.dp))
        when {
            shelf == null -> Box(Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.Center) {
                Text(Str.s(R.string.cafe_loading), fontSize = 14.sp, color = Blat.t.ink.copy(alpha = 0.6f))
            }
            shelf.people.isEmpty() -> Box(Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.Center) {
                Text(Str.s(R.string.cafe_empty), fontSize = 14.sp, color = Blat.t.ink.copy(alpha = 0.7f))
            }
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(shelf.people, key = { it.id }) { p -> CafeTile(p, avatar(p.id), added.contains(p.id), onAdd, onOpen) }
            }
        }
    }
}

/**
 * The ring: one circle, the time in the middle, and how much of the window is left drawn as the arc.
 * It is the loudest thing on the screen on purpose.
 */
@Composable
private fun CafeCountdown(secondsLeft: Int, busy: Boolean, onRefresh: () -> Unit) {
    val t = Blat.t
    val left = secondsLeft.coerceIn(0, WINDOW_SECONDS)
    val fraction = if (WINDOW_SECONDS <= 0) 0f else left.toFloat() / WINDOW_SECONDS
    val mm = left / 60
    val ss = left % 60
    val clock = String.format(java.util.Locale.ROOT, "%02d:%02d", mm, ss)

    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(BlatTokens.radius))
            .background(Brush.linearGradient(listOf(t.card, t.card2)))
            .border(BlatTokens.border, t.primary, RoundedCornerShape(BlatTokens.radius))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 11.dp.toPx()
                val inset = stroke / 2
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(color = t.primary.copy(alpha = 0.16f), startAngle = 0f, sweepAngle = 360f, useCenter = false,
                    topLeft = Offset(inset, inset), size = arcSize, style = Stroke(width = stroke))
                if (fraction > 0f) {
                    drawArc(color = t.primary, startAngle = -90f, sweepAngle = 360f * fraction, useCenter = false,
                        topLeft = Offset(inset, inset), size = arcSize, style = Stroke(width = stroke, cap = StrokeCap.Round))
                }
            }
            Text(clock, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = t.ink)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(Str.s(R.string.cafe_countdown_label), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = t.ink)
            Spacer(Modifier.height(4.dp))
            Text(Str.s(R.string.cafe_countdown_hint), fontSize = 12.sp, color = t.ink.copy(alpha = 0.62f))
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier.clip(RoundedCornerShape(BlatTokens.radius)).background(t.primary)
                    .clickable(enabled = !busy) { onRefresh() }.padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Refresh, Str.s(R.string.cafe_refresh), tint = t.onPrimary, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(Str.s(R.string.cafe_refresh), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = t.onPrimary)
                }
            }
        }
    }
}

@Composable
private fun CafeTile(p: MCafePerson, img: ImageBitmap?, added: Boolean, onAdd: (MCafePerson) -> Unit, onOpen: (MCafePerson) -> Unit) {
    val t = Blat.t
    MerhabaCard {
        Column(Modifier.fillMaxWidth().clickable { onOpen(p) }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(72.dp).clip(CircleShape).background(t.primary.copy(alpha = 0.12f))
                    .border(BlatTokens.border, t.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (img != null) Image(img, p.displayName, Modifier.size(72.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                else Text(p.displayName.take(1), fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = t.ink)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                p.displayName, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = t.ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            )
            val line = listOfNotNull(p.age?.let { Str.f(R.string.cafe_age, it) }, p.country).joinToString(" · ")
            if (line.isNotBlank()) Text(line, fontSize = 11.sp, color = t.ink.copy(alpha = 0.62f), maxLines = 1)
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier.fillMaxWidth().height(34.dp).clip(RoundedCornerShape(BlatTokens.radius))
                    .background(if (added) t.card2 else t.primary)
                    .border(BlatTokens.border, t.primary, RoundedCornerShape(BlatTokens.radius))
                    .clickable(enabled = !added) { onAdd(p) },
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (added) Icons.Filled.Check else Icons.Filled.Add,
                        if (added) Str.s(R.string.cafe_added) else Str.s(R.string.cafe_add),
                        tint = if (added) t.ink else t.onPrimary, modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        if (added) Str.s(R.string.cafe_added) else Str.s(R.string.cafe_add),
                        fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (added) t.ink else t.onPrimary,
                    )
                }
            }
        }
    }
}
