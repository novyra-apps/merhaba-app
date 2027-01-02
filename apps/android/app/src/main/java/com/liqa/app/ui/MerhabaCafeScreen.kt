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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import com.liqa.app.MCoffee
import com.liqa.app.MCoffees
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
    onCoffee: (MCafePerson) -> Unit,
    onOpen: (MCafePerson) -> Unit,
    onRefresh: () -> Unit,
    onOpenInbox: () -> Unit,
    incoming: Int = 0,
    sent: Set<String> = emptySet(),
) {
    MerhabaScreen(Str.s(R.string.cafe_title), onBack = onBack, subtitle = Str.s(R.string.cafe_subtitle)) {
        CafeCountdown(secondsLeft, busy, onRefresh)
        // The way into the coffee screen never disappears: an empty inbox is a state of that screen, not
        // a reason to hide the door. Only how loud the row is changes.
        Spacer(Modifier.height(10.dp))
        CoffeeEntry(incoming, onOpenInbox)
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
                items(shelf.people, key = { it.id }) { p -> CafeTile(p, avatar(p.id), sent.contains(p.id), onCoffee, onOpen) }
            }
        }
    }
}

/**
 * The coffee door. Filled and counting when someone waits for an answer, quiet and outlined when nobody
 * does — but always there, so «مين بعتلك قهوة» is findable without waiting for a coffee to arrive.
 */
@Composable
private fun CoffeeEntry(incoming: Int, onOpen: () -> Unit) {
    val t = Blat.t
    val loud = incoming > 0
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(BlatTokens.radius))
            .background(if (loud) t.primary else t.card2)
            .border(BlatTokens.border, if (loud) t.primary else t.ink.copy(alpha = 0.18f), RoundedCornerShape(BlatTokens.radius))
            .clickable { onOpen() }.padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("☕", fontSize = 17.sp)
        Spacer(Modifier.width(8.dp))
        Text(
            if (loud) Str.f(R.string.cafe_incoming_banner, incoming) else Str.s(R.string.coffee_entry_quiet),
            fontSize = 13.sp, fontWeight = FontWeight.Bold,
            color = if (loud) t.onPrimary else t.ink, modifier = Modifier.weight(1f),
        )
        Text(
            Str.s(R.string.cafe_open_inbox), fontSize = 12.sp, fontWeight = FontWeight.Bold,
            color = if (loud) t.onPrimary else t.ink.copy(alpha = 0.75f),
        )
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
private fun CafeTile(p: MCafePerson, img: ImageBitmap?, sent: Boolean, onCoffee: (MCafePerson) -> Unit, onOpen: (MCafePerson) -> Unit) {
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
                    .background(if (sent) t.card2 else t.primary)
                    .border(BlatTokens.border, t.primary, RoundedCornerShape(BlatTokens.radius))
                    .clickable(enabled = !sent) { onCoffee(p) },
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (sent) Icon(Icons.Filled.Check, Str.s(R.string.cafe_coffee_sent), tint = t.ink, modifier = Modifier.size(15.dp))
                    else Text("☕", fontSize = 14.sp)
                    Spacer(Modifier.width(5.dp))
                    Text(
                        if (sent) Str.s(R.string.cafe_coffee_sent) else Str.s(R.string.cafe_coffee),
                        fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (sent) t.ink else t.onPrimary,
                    )
                }
            }
        }
    }
}

/**
 * Who sent me a coffee, and which of mine is still waiting. Accepting is what opens the conversation:
 * a coffee is a message request, so the answer is the first thing the two of them do together.
 */
@Composable
fun MerhabaCoffeeInboxScreen(
    coffees: MCoffees?,
    avatar: (String) -> ImageBitmap?,
    onBack: () -> Unit,
    onAccept: (MCoffee) -> Unit,
    onDecline: (MCoffee) -> Unit,
    onOpen: (MCoffee) -> Unit,
) {
    val t = Blat.t
    MerhabaScreen(Str.s(R.string.coffee_title), onBack = onBack, subtitle = Str.s(R.string.coffee_subtitle)) {
        when {
            coffees == null -> Box(Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.Center) {
                Text(Str.s(R.string.cafe_loading), fontSize = 14.sp, color = t.ink.copy(alpha = 0.6f))
            }
            coffees.incoming.isEmpty() && coffees.outgoing.isEmpty() -> Box(Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.Center) {
                Text(Str.s(R.string.coffee_empty), fontSize = 14.sp, color = t.ink.copy(alpha = 0.7f))
            }
            else -> LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (coffees.incoming.isNotEmpty()) {
                    item { Text(Str.s(R.string.coffee_incoming), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = t.ink.copy(alpha = 0.7f)) }
                    items(coffees.incoming, key = { "in" + it.id }) { c -> CoffeeRow(c, avatar(c.peer.id), true, onAccept, onDecline, onOpen) }
                }
                if (coffees.outgoing.isNotEmpty()) {
                    item { Text(Str.s(R.string.coffee_outgoing), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = t.ink.copy(alpha = 0.7f), modifier = Modifier.padding(top = 6.dp)) }
                    items(coffees.outgoing, key = { "out" + it.id }) { c -> CoffeeRow(c, avatar(c.peer.id), false, onAccept, onDecline, onOpen) }
                }
            }
        }
    }
}

@Composable
private fun CoffeeRow(
    c: MCoffee,
    img: ImageBitmap?,
    incoming: Boolean,
    onAccept: (MCoffee) -> Unit,
    onDecline: (MCoffee) -> Unit,
    onOpen: (MCoffee) -> Unit,
) {
    val t = Blat.t
    MerhabaCard {
        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(46.dp).clip(CircleShape).background(t.primary.copy(alpha = 0.12f)).border(BlatTokens.border, t.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (img != null) Image(img, c.peer.displayName, Modifier.size(46.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                else Text(c.peer.displayName.take(1), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = t.ink)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f).clickable { onOpen(c) }) {
                Text(c.peer.displayName, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = t.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (incoming) Str.s(R.string.coffee_from) else if (c.status == "accepted") Str.s(R.string.coffee_accepted) else Str.s(R.string.coffee_waiting),
                    fontSize = 11.sp, color = t.ink.copy(alpha = 0.62f),
                )
            }
            if (incoming) {
                Spacer(Modifier.width(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.height(32.dp).clip(RoundedCornerShape(BlatTokens.radius)).background(t.primary).clickable { onAccept(c) }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(Str.s(R.string.coffee_accept), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = t.onPrimary) }
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier.height(32.dp).clip(RoundedCornerShape(BlatTokens.radius)).background(t.card2)
                            .border(BlatTokens.border, t.ink.copy(alpha = 0.25f), RoundedCornerShape(BlatTokens.radius))
                            .clickable { onDecline(c) }.padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(Str.s(R.string.coffee_decline), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = t.ink) }
                }
            }
        }
    }
}
