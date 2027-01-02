package com.liqa.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liqa.app.MCafe
import com.liqa.app.MCafePerson
import com.liqa.app.R
import com.liqa.app.Str
import com.liqa.app.ui.theme.Blat
import com.liqa.app.ui.theme.BlatTokens

/**
 * The cafe: thirty people the user does not already know, on a shelf that turns over every half
 * hour. The server owns the list and the turnover; this screen shows it, counts down to the next
 * shelf, and adds whoever the user picks.
 */
@Composable
fun MerhabaCafeScreen(
    shelf: MCafe?,
    avatar: (String) -> ImageBitmap?,
    minutesLeft: Int,
    busy: Boolean,
    onBack: () -> Unit,
    onAdd: (MCafePerson) -> Unit,
    onOpen: (MCafePerson) -> Unit,
    onRefresh: () -> Unit,
    added: Set<String> = emptySet(),
) {
    val t = Blat.t
    MerhabaScreen(Str.s(R.string.cafe_title), onBack = onBack, subtitle = Str.s(R.string.cafe_subtitle)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                Str.f(R.string.cafe_rotates_in, minutesLeft.coerceAtLeast(0)),
                fontSize = 13.sp, color = t.ink.copy(alpha = 0.72f), modifier = Modifier.weight(1f),
            )
            Box(
                Modifier.clip(RoundedCornerShape(BlatTokens.radius)).background(t.card)
                    .border(BlatTokens.border, t.primary, RoundedCornerShape(BlatTokens.radius))
                    .clickable(enabled = !busy) { onRefresh() }.padding(horizontal = 12.dp, vertical = 7.dp),
            ) { Text(Str.s(R.string.cafe_refresh), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = t.ink) }
        }
        Spacer(Modifier.height(10.dp))
        when {
            shelf == null -> Box(Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.Center) {
                Text(Str.s(R.string.cafe_loading), fontSize = 14.sp, color = t.ink.copy(alpha = 0.6f))
            }
            shelf.people.isEmpty() -> Box(Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.Center) {
                Text(Str.s(R.string.cafe_empty), fontSize = 14.sp, color = t.ink.copy(alpha = 0.7f))
            }
            else -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(shelf.people, key = { it.id }) { p ->
                    CafeRow(p, avatar(p.id), added.contains(p.id), onAdd, onOpen)
                }
            }
        }
    }
}

@Composable
private fun CafeRow(p: MCafePerson, img: ImageBitmap?, added: Boolean, onAdd: (MCafePerson) -> Unit, onOpen: (MCafePerson) -> Unit) {
    val t = Blat.t
    MerhabaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(t.primary.copy(alpha = 0.12f))
                    .border(BlatTokens.border, t.primary, CircleShape).clickable { onOpen(p) },
                contentAlignment = Alignment.Center,
            ) {
                if (img != null) Image(img, p.displayName, Modifier.size(48.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                else Text(p.displayName.take(1), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = t.ink)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).clickable { onOpen(p) }) {
                Text(p.displayName, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = t.ink)
                val line = listOfNotNull(
                    p.age?.let { Str.f(R.string.cafe_age, it) },
                    p.country,
                ).joinToString(" · ")
                if (line.isNotBlank()) Text(line, fontSize = 12.sp, color = t.ink.copy(alpha = 0.65f))
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.clip(RoundedCornerShape(BlatTokens.radius))
                    .background(if (added) t.card else t.primary)
                    .border(BlatTokens.border, t.primary, RoundedCornerShape(BlatTokens.radius))
                    .clickable(enabled = !added) { onAdd(p) }.padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!added) Icon(Icons.Filled.Add, Str.s(R.string.cafe_add), tint = t.onPrimary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        if (added) Str.s(R.string.cafe_added) else Str.s(R.string.cafe_add),
                        fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (added) t.ink else t.onPrimary,
                    )
                }
            }
        }
    }
}
