package com.liqa.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liqa.app.genderWord
import com.liqa.app.MPost
import com.liqa.app.MPendingPost
import com.liqa.app.MProfile
import com.liqa.app.flagEmoji
import com.liqa.app.genderMark
import com.liqa.app.Str
import com.liqa.app.R

/**
 * The signed-in user's own profile: gorgeous hero block, stats, actions, and posts grid.
 */
@Composable
fun MerhabaMyProfileScreen(
    profile: MProfile,
    posts: List<MPost>,
    photos: Map<String, ImageBitmap>,
    avatar: ImageBitmap?,
    friendsCount: Int,
    onEdit: () -> Unit,
    onSettings: () -> Unit,
    onPost: (MPost) -> Unit,
    onRefresh: () -> Unit,
    /** Opens the place where a new photo is published. */
    onAddPhoto: () -> Unit = {},
    /** Posts waiting for a moderator, with the time each one goes out by itself. */
    pending: List<MPendingPost> = emptyList(),
) {
    MerhabaScreen(Str.s(R.string.merhabamyprofi_001)) {
        // Hero profile card
        MerhabaCard(container = MerhabaCard) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    MerhabaRingAvatar(profile.displayName.ifBlank { "?" }, avatar, 110)
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    profile.displayName.ifBlank { Str.s(R.string.merhabaauthui_014) },
                    fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaInk,
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    profile.country?.let { MerhabaBadge(flagEmoji(it) + " " + countryName(it), MerhabaCard) }
                    profile.gender?.let { if (genderWord(it).isNotBlank()) MerhabaBadge(genderWord(it), MerhabaPrimary) }
                    profile.birthYear?.let { MerhabaBadge(Str.f(R.string.fmt_years, java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) - it), MerhabaCard) }
                }
                profile.bio?.takeIf { it.isNotBlank() }?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(it, fontSize = 14.sp, color = MerhabaInk.copy(alpha = 0.85f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(arabicCount(posts.size, Str.s(R.string.merhabamyprofi_002), Str.s(R.string.merhabamyprofi_003), Str.s(R.string.merhabamyprofi_004)), posts.size.toString(), Modifier.weight(1f))
            StatCard(arabicCount(friendsCount, Str.s(R.string.push_023), Str.s(R.string.merhabamyprofi_005), Str.s(R.string.merhabamyprofi_006)), friendsCount.toString(), Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MerhabaActionButton(Str.s(R.string.profile_add_photo), Icons.Filled.Add, Modifier.weight(1f), primary = true, onClick = onAddPhoto)
            MerhabaActionButton(Str.s(R.string.profile_change), Icons.Filled.Edit, Modifier.weight(1f), primary = false, onClick = onEdit)
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MerhabaActionButton(Str.s(R.string.merhabaauthui_028), Icons.Filled.Settings, Modifier.weight(1f), primary = false, onClick = onSettings)
        }
        if (pending.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            MerhabaCard(container = MerhabaCard) {
                Text(Str.s(R.string.pending_title), style = com.liqa.app.ui.theme.BlatType.section, color = MerhabaInk)
                Spacer(Modifier.height(6.dp))
                pending.forEach { p ->
                    Text(
                        (p.caption.ifBlank { Str.s(R.string.pending_no_caption) }) + " · " + pendingWhen(p.publishesAt),
                        fontSize = 13.sp, color = MerhabaInk.copy(alpha = 0.8f),
                    )
                    Spacer(Modifier.height(4.dp))
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(Str.s(R.string.merhabamyprofi_008), style = com.liqa.app.ui.theme.BlatType.section, color = MerhabaInk, modifier = Modifier.weight(1f))
            Row(
                Modifier.height(38.dp).clip(RoundedCornerShape(50)).background(MerhabaCard).clickable { onRefresh() }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, tint = MerhabaInk, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(Str.s(R.string.merhabamyprofi_009), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MerhabaInk)
            }
        }
        Spacer(Modifier.height(8.dp))
        if (posts.isEmpty()) {
            MerhabaEmptyState(MerhabaIconPhoto, Str.s(R.string.merhabamyprofi_010), Str.s(R.string.merhabamyprofi_011))
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxWidth().heightIn(max = 1200.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(posts, key = { it.id }) { p ->
                    val img = photos["p:${p.id}"]
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MerhabaCard,
                        border = androidx.compose.foundation.BorderStroke(1.5.dp, MerhabaInk),
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f).clickable { onPost(p) }
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            if (img != null) {
                                Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                Box(
                                    Modifier.fillMaxSize().background(
                                        Brush.verticalGradient(
                                            0f to Color.Transparent, 0.7f to Color.Transparent, 1f to Color(0x99000000)
                                        )
                                    ),
                                    contentAlignment = Alignment.BottomStart
                                ) {
                                    Row(
                                        Modifier.padding(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Filled.Favorite, null, tint = MerhabaDanger, modifier = Modifier.size(12.dp))
                                        Text(p.likes.toString(), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            } else {
                                Icon(MerhabaIconPhoto, null, tint = MerhabaInk.copy(alpha = 0.3f), modifier = Modifier.size(28.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    MerhabaCard(modifier) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaInk)
            Spacer(Modifier.height(2.dp))
            Text(label, fontSize = 12.sp, color = MerhabaInk.copy(alpha = 0.7f), fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun MerhabaActionButton(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier, primary: Boolean = false, onClick: () -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(if (primary) MerhabaPrimary else MerhabaCard)
            .border(2.dp, MerhabaInk, RoundedCornerShape(50))
            .clickable { onClick() }
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (primary) MerhabaOnPrimary else MerhabaInk, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = if (primary) MerhabaOnPrimary else MerhabaInk)
    }
}

/** Arabic counts: 3–10 take the plural, 11 and up go back to the singular, 1 and 2 have their own form. */
internal fun arabicCount(n: Int, one: String, two: String, many: String): String =
    if (n == 1) one else if (n == 2) two else if (n in 3..10) many else one

/** "بينشر بعد ٣ ساعات" reads better than a timestamp, and falls back to the clock when it is close. */
private fun pendingWhen(publishesAt: String?): String {
    val at = publishesAt?.let { runCatching { java.time.Instant.parse(it) }.getOrNull() } ?: return Str.s(R.string.pending_soon)
    val mins = java.time.Duration.between(java.time.Instant.now(), at).toMinutes()
    return when {
        mins <= 0 -> Str.s(R.string.pending_soon)
        mins < 60 -> Str.f(R.string.pending_minutes, mins)
        else -> Str.f(R.string.pending_hours, mins / 60)
    }
}
