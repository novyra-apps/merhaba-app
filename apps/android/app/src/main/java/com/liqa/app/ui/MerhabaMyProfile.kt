package com.liqa.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liqa.app.MPost
import com.liqa.app.MProfile
import com.liqa.app.flagEmoji

/**
 * The signed-in user's own profile: one hero block, two numbers, two actions, then his photos
 * as a grid. The edit form lives behind «تعديل الملف» so this screen stays a profile, not a form.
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
) {
    MerhabaScreen("ملفي") {
        MerhabaCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                MerhabaRingAvatar(profile.displayName.ifBlank { "?" }, avatar, 104)
                Spacer(Modifier.height(10.dp))
                Text(
                    profile.displayName.ifBlank { "بدون اسم" },
                    fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaInk,
                )
                val where = listOfNotNull(
                    profile.country?.let { flagEmoji(it) + " " + countryName(it) },
                    profile.gender?.let { genderName(it) },
                ).joinToString(" · ")
                if (where.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(where, fontSize = 13.sp, color = MerhabaInk.copy(alpha = 0.7f))
                }
                profile.bio?.takeIf { it.isNotBlank() }?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, fontSize = 14.sp, color = MerhabaInk.copy(alpha = 0.85f))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(arabicCount(posts.size, "منشور", "منشوران", "منشورات"), posts.size.toString(), Modifier.weight(1f))
            StatCard(arabicCount(friendsCount, "صديق", "صديقان", "أصدقاء"), friendsCount.toString(), Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MerhabaActionButton("تعديل الملف", Icons.Filled.Edit, Modifier.weight(1f), onEdit)
            MerhabaActionButton("الإعدادات", Icons.Filled.Settings, Modifier.weight(1f), onSettings)
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // A plain Text with weight: MerhabaSectionTitle in a Row collapsed to one character per line.
            Text("صوري", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Color.White,
                modifier = Modifier.weight(1f))
            // A labelled pill, not an icon: at this size the refresh glyph read as a broken "C".
            Row(
                Modifier.height(40.dp).clip(RoundedCornerShape(50)).background(MerhabaCard).clickable { onRefresh() }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, tint = MerhabaInk, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("تحديث", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaInk)
            }
        }
        Spacer(Modifier.height(6.dp))
        if (posts.isEmpty()) {
            MerhabaEmptyState(MerhabaIconPhoto, "ما في صور بعد", "أول صورة بتنشرها بتطلع هون.")
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxWidth().heightIn(max = 1200.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(posts, key = { it.id }) { p ->
                    val img = photos["p:${p.id}"]
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp))
                            .background(MerhabaCard).clickable { onPost(p) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        else Icon(MerhabaIconPhoto, null, tint = MerhabaInk.copy(alpha = 0.25f), modifier = Modifier.size(26.dp))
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
            Text(value, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaInk)
            Text(label, fontSize = 12.sp, color = MerhabaInk.copy(alpha = 0.7f))
        }
    }
}

@Composable
private fun MerhabaActionButton(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(MerhabaCard).clickable { onClick() }.padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MerhabaInk, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaInk)
    }
}

/** Arabic counts: 3–10 take the plural, 11 and up go back to the singular, 1 and 2 have their own form. */
internal fun arabicCount(n: Int, one: String, two: String, many: String): String =
    if (n == 1) one else if (n == 2) two else if (n in 3..10) many else one
