package com.liqa.app.ui

import androidx.compose.foundation.Image
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liqa.app.Api
import com.liqa.app.MPeer
import com.liqa.app.MUserView
import com.liqa.app.MerhabaSocial
import com.liqa.app.apiErrorText
import com.liqa.app.flagEmoji
import com.liqa.app.genderMark
import com.liqa.app.reportCategory

/**
 * Another person's page, opened from a name or a face anywhere in the app: a post, a chat, a call,
 * the friends list, the match history, or the blocked list.
 *
 * Everything a stranger may see is here, and nothing else: the name, the photo, the age, the gender
 * when its owner chose to show it, the country, the bio, the interests and their posts. The actions
 * that matter for safety (report, block) sit on the same page as the friendly ones (add, message,
 * call), so nobody has to leave the page to get rid of someone.
 */
@Composable
fun MerhabaUserProfileScreen(
    social: MerhabaSocial,
    userId: String,
    onBack: () -> Unit,
    onMessage: (MPeer) -> Unit,
    onCall: (MPeer) -> Unit = {},
    onFriendChanged: () -> Unit = {},
    onBlocked: () -> Unit = {},
    /** Tests render a known page without a server; the app always loads it. */
    initialView: MUserView? = null,
    /** Tests render a known grid too. The app always loads it. */
    initialPosts: List<com.liqa.app.MPost>? = null,
) {
    var view by remember(userId) { mutableStateOf(initialView) }
    var failed by remember(userId) { mutableStateOf<String?>(null) }
    var busy by remember(userId) { mutableStateOf(false) }
    var reportOpen by remember(userId) { mutableStateOf(false) }
    var confirmBlock by remember(userId) { mutableStateOf(false) }

    fun load() {
        failed = null
        social.loadUser(userId) { r ->
            when (r) {
                is Api.Ok -> view = r.value
                is Api.Err -> failed = apiErrorText(r)
            }
        }
    }
    LaunchedEffect(userId) { load(); social.loadProfilePosts(userId) }
    LaunchedEffect(view?.profileImage) { social.loadAvatar(userId, view?.profileImage) }

    val v = view
    val peer = v?.let { MPeer(it.id, it.displayName, it.bio, it.country, it.language, it.gender, it.profileImage) }

    MerhabaScreen(v?.displayName?.ifBlank { "الملف الشخصي" } ?: "الملف الشخصي", onBack = onBack) {
        when {
            failed != null -> MerhabaEmptyState(
                Icons.Filled.Warning, "تعذّر فتح الملف",
                failed ?: "", actionLabel = "إعادة المحاولة", onAction = { load() },
            )
            v == null -> Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MerhabaPrimary)
            }
            else -> {
                MerhabaCard {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        MerhabaRingAvatar(v.displayName.ifBlank { "?" }, social.images["u:$userId"], size = 96)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            v.displayName.ifBlank { "مستخدم" }, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold,
                            color = MerhabaInk, textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            v.gender?.let { g -> genderMark(g).takeIf { it.isNotEmpty() }?.let { MerhabaBadge(it, MerhabaPrimary) } }
                            v.age?.takeIf { it > 0 }?.let { MerhabaBadge("$it سنة", MerhabaCard) }
                            v.country?.takeIf { it.isNotBlank() }?.let { MerhabaBadge(flagEmoji(it) + " " + countryName(it), MerhabaCard) }
                        }
                        if (!v.bio.isNullOrBlank()) {
                            Spacer(Modifier.height(10.dp))
                            Text(v.bio, fontSize = 14.sp, color = MerhabaInk.copy(alpha = 0.85f), textAlign = TextAlign.Center)
                        }
                        if (v.interests.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Text("الاهتمامات: " + v.interests.joinToString("، "), fontSize = 13.sp, color = MerhabaInk.copy(alpha = 0.8f), textAlign = TextAlign.Center)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            listOfNotNull(
                                "${v.postsCount} منشور",
                                v.joinedAt?.take(10)?.let { "عضو منذ " + it },
                            ).joinToString(" · "),
                            fontSize = 12.sp, color = MerhabaInk.copy(alpha = 0.6f),
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Friendly actions. A request already sent stays visible as sent, so nobody sends it twice.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val label = when (v.friendStatus) {
                        "friends" -> "صديق ✓"; "requested" -> "تم إرسال الطلب ✓"
                        "incoming" -> "قبول طلب الصداقة"; "self" -> "ملفك"
                        else -> "إضافة صديق"
                    }
                    MerhabaPrimaryButton(
                        text = label,
                        enabled = v.friendStatus != "friends" && v.friendStatus != "requested" && v.friendStatus != "self" && !busy,
                        busy = busy,
                        modifier = Modifier.weight(1f),
                        onClick = {
                        busy = true
                        if (v.friendStatus == "incoming") {
                            social.acceptFriend(userId) { st ->
                                busy = false
                                if (st != null) { view = v.copy(friendStatus = "friends"); onFriendChanged() }
                            }
                        } else {
                            social.requestFriend(userId) { st ->
                                busy = false
                                if (st != null) {
                                    view = v.copy(friendStatus = if (st == "friends") "friends" else "requested")
                                    onFriendChanged()
                                }
                            }
                        }
                        },
                    )
                    if (v.friendStatus == "friends" && peer != null) {
                        MerhabaGhostButton("مراسلة", onClick = { onMessage(peer) }, modifier = Modifier.weight(1f))
                    }
                }
                if (v.friendStatus == "friends" && peer != null) {
                    Spacer(Modifier.height(8.dp))
                    MerhabaGhostButton("مكالمة", onClick = { onCall(peer) }, modifier = Modifier.fillMaxWidth())
                }

                Spacer(Modifier.height(12.dp))

                // Safety actions, same page, one tap away.
                MerhabaCard(shadow = false) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("الأمان", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaInk)
                            Text(
                                "البلاغ بيوصل للإدارة. الحظر بيمنع كل تواصل بينكم بالاتجاهين.",
                                fontSize = 12.sp, color = MerhabaInk.copy(alpha = 0.7f),
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!v.blockedByMe) {
                            MerhabaGhostButton("إبلاغ", onClick = { reportOpen = true }, modifier = Modifier.weight(1f), danger = true)
                            MerhabaGhostButton("حظر", onClick = { confirmBlock = true }, modifier = Modifier.weight(1f), danger = true)
                        } else {
                            MerhabaGhostButton("إلغاء الحظر", onClick = {
                                social.unblock(userId)
                                view = v.copy(blockedByMe = false)
                                onBlocked()
                            }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                    if (v.blockedByMe) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "هذا الشخص محظور منك: ما بيشوف منشوراتك وما بيقدر يراسلك.",
                            fontSize = 12.sp, color = MerhabaInk.copy(alpha = 0.7f),
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                MerhabaSectionTitle("منشوراته (${v.postsCount})")
                Spacer(Modifier.height(8.dp))

                val posts = initialPosts ?: social.profilePosts
                val loaded = initialPosts != null || social.profilePostsFor == userId
                if (!loaded) {
                    Box(Modifier.fillMaxWidth().padding(top = 16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(22.dp), color = MerhabaPrimary, strokeWidth = 2.dp)
                    }
                } else if (posts.isEmpty()) {
                    // The count above and the grid below must never contradict each other.
                    Text(
                        if (v.postsCount > 0) "المنشورات مش ظاهرة لك." else "ما في منشورات.",
                        fontSize = 13.sp, color = MerhabaInk.copy(alpha = 0.6f),
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(posts) { p ->
                            LaunchedEffect(p.id, p.photoUrl) { social.loadPostPhoto(p.id, p.photoUrl) }
                            val img: ImageBitmap? = social.images["p:${p.id}"]
                            Box(
                                Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp))
                                    .background(MerhabaInk.copy(alpha = 0.08f)).border(2.dp, MerhabaInk, RoundedCornerShape(14.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                else CircularProgressIndicator(Modifier.size(18.dp), color = MerhabaPrimary, strokeWidth = 2.dp)
                            }
                        }
                    }
                }
            }
        }
    }

    if (reportOpen && v != null) {
        ReportDialog(v.displayName.ifBlank { "هذا الشخص" }, onPick = { reason ->
            social.reportUser(userId, reportCategory(reason))
            reportOpen = false
        }, onDismiss = { reportOpen = false })
    }

    if (confirmBlock && v != null) {
        AlertDialog(
            onDismissRequest = { confirmBlock = false },
            title = { Text("حظر ${v.displayName.ifBlank { "هذا الشخص" }}؟") },
            text = { Text("لن ترى منشوراته أو ملفه، ولن يستطيع مراسلتك أو إضافتك، وتُزال الصداقة إن وُجدت. تقدر تلغي الحظر من الإعدادات.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmBlock = false
                    social.block(userId)
                    onBlocked()
                    onBack()
                }) { Text("حظر", color = MerhabaDanger) }
            },
            dismissButton = { TextButton(onClick = { confirmBlock = false }) { Text("إلغاء") } },
        )
    }
}
