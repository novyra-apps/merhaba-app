package com.liqa.app.ui

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liqa.app.*
import kotlinx.coroutines.delay
import java.io.ByteArrayOutputStream

/** Downscale to a sane feed size and compress as JPEG so a 48 MP photo fits the server's 3 MB cap. */
private fun jpegBytes(b: Bitmap, maxSide: Int = 1600, quality: Int = 85): ByteArray {
    val scale = if (maxOf(b.width, b.height) > maxSide) maxSide.toFloat() / maxOf(b.width, b.height) else 1f
    val scaled = if (scale < 1f) Bitmap.createScaledBitmap(b, (b.width * scale).toInt(), (b.height * scale).toInt(), true) else b
    val out = ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
    return out.toByteArray()
}

private fun peerLine(p: MPeer): String =
    listOfNotNull(genderMark(p.gender ?: "").takeIf { it.isNotEmpty() }, p.country?.let { flagEmoji(it) }).joinToString(" ").ifBlank { "مستخدم" }

private fun fmtTime(iso: String) = iso.take(16).replace('T', ' ')

/** Posts tab: a real photo feed backed by /v1/posts. */
@Composable
fun MerhabaPostsScreen(
    social: MerhabaSocial,
    friendIds: Set<String>,
    onMessage: (MPeer) -> Unit,
    onAddFriend: (MPeer) -> Unit,
) {
    val context = LocalContext.current
    var pendingImage by remember { mutableStateOf<ByteArray?>(null) }
    var publishing by remember { mutableStateOf(false) }
    var reportTarget by remember { mutableStateOf<MPost?>(null) }
    var blockTarget by remember { mutableStateOf<MPost?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) decodeUri(context, uri)?.let { pendingImage = jpegBytes(it) }
    }
    LaunchedEffect(Unit) { social.refreshPosts() }

    MerhabaScreen("المنشورات") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { social.refreshPosts() }) { Text("تحديث") }
            Spacer(Modifier.weight(1f))
            Button(onClick = { pick.launch("image/*") }, shape = RoundedCornerShape(12.dp), enabled = !publishing,
                colors = ButtonDefaults.buttonColors(containerColor = MerhabaPrimary, contentColor = androidx.compose.ui.graphics.Color(0xFF06251D))) {
                Icon(Icons.Filled.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text(if (publishing) "جارٍ النشر…" else "صورة جديدة")
            }
        }
        Spacer(Modifier.height(8.dp))
        when {
            social.postsState == Load.Busy && social.posts.isEmpty() ->
                Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = MerhabaPrimary) }
            social.postsState is Load.Failed && social.posts.isEmpty() ->
                MerhabaEmptyState(Icons.Filled.Warning, "تعذر تحميل المنشورات", (social.postsState as Load.Failed).message, actionLabel = "إعادة المحاولة", onAction = { social.refreshPosts() })
            social.posts.isEmpty() ->
                MerhabaEmptyState(Icons.Filled.Share, "لا توجد منشورات بعد", "انشر أول صورة وشارك لحظاتك مع الآخرين.")
            else -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(social.posts, key = { it.id }) { p ->
                    LaunchedEffect(p.id) { social.loadPostPhoto(p.id); p.owner?.let { social.loadAvatar(it.id, it.profileImage) } }
                    PostCard(p, social.images["p:${p.id}"], p.owner?.let { social.images["u:${it.id}"] },
                        isFriend = p.owner != null && p.owner.id in friendIds,
                        onLike = { social.toggleLike(p) }, onComments = { social.openComments(p) },
                        onMessage = { p.owner?.let(onMessage) }, onAddFriend = { p.owner?.let(onAddFriend) },
                        onReport = { reportTarget = p }, onBlock = { blockTarget = p }, onDelete = { social.deletePost(p) })
                }
            }
        }
    }

    // Caption dialog after picking a photo.
    pendingImage?.let { bytes ->
        var caption by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { if (!publishing) pendingImage = null },
            title = { Text("نشر الصورة") },
            text = {
                OutlinedTextField(value = caption, onValueChange = { caption = it.take(500) },
                    placeholder = { Text("اكتب وصفاً (اختياري)") }, modifier = Modifier.fillMaxWidth(), maxLines = 3)
            },
            confirmButton = {
                TextButton(onClick = {
                    publishing = true
                    social.publish(bytes, caption) { ok -> publishing = false; if (ok) pendingImage = null }
                }) { Text("نشر") }
            },
            dismissButton = { TextButton(onClick = { if (!publishing) pendingImage = null }) { Text("إلغاء") } })
    }

    reportTarget?.let { p ->
        AlertDialog(onDismissRequest = { reportTarget = null }, title = { Text("إبلاغ عن الصورة؟") },
            text = { Text("يُسجَّل البلاغ على الخادم. عند وصول ثلاثة بلاغات من أشخاص مختلفين تُخفى الصورة تلقائياً. لا نعدك بمراجعة بشرية.") },
            confirmButton = { TextButton(onClick = { social.reportPost(p); reportTarget = null }) { Text("إبلاغ") } },
            dismissButton = { TextButton(onClick = { reportTarget = null }) { Text("إلغاء") } })
    }
    blockTarget?.let { p ->
        AlertDialog(onDismissRequest = { blockTarget = null }, title = { Text("حظر ${p.owner?.displayName ?: "المستخدم"}؟") },
            text = { Text("لن ترى منشوراته ولن يستطيع مراسلتك أو إضافتك، وتُزال الصداقة إن وُجدت.") },
            confirmButton = { TextButton(onClick = { p.owner?.let { social.block(it.id) }; blockTarget = null }) { Text("حظر") } },
            dismissButton = { TextButton(onClick = { blockTarget = null }) { Text("إلغاء") } })
    }
    social.commentsFor?.let { p ->
        CommentsSheet(social.comments, onSend = { social.addComment(it) }, onDismiss = { social.closeComments() })
    }
}

@Composable
private fun PostCard(
    p: MPost, photo: ImageBitmap?, avatar: ImageBitmap?, isFriend: Boolean,
    onLike: () -> Unit, onComments: () -> Unit, onMessage: () -> Unit, onAddFriend: () -> Unit,
    onReport: () -> Unit, onBlock: () -> Unit, onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    MerhabaCard {
        val o = p.owner
        Row(verticalAlignment = Alignment.CenterVertically) {
            MerhabaRingAvatar(o?.displayName ?: "?", avatar, size = 40)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(o?.displayName ?: "مستخدم", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(listOfNotNull(o?.let { peerLine(it) }.takeIf { it != "مستخدم" }, fmtTime(p.createdAt)).joinToString(" · "),
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!p.mine && o != null) {
                if (isFriend) TextButton(onClick = onMessage) { Text("مراسلة") }
                else TextButton(onClick = onAddFriend) { Text("إضافة") }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "المزيد") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (p.mine) DropdownMenuItem(text = { Text("حذف المنشور") }, onClick = { menu = false; onDelete() })
                    else {
                        DropdownMenuItem(text = { Text("إبلاغ عن الصورة") }, onClick = { menu = false; onReport() })
                        DropdownMenuItem(text = { Text("حظر ${o?.displayName ?: "المستخدم"}") }, onClick = { menu = false; onBlock() })
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center) {
            if (photo != null) Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else CircularProgressIndicator(Modifier.size(28.dp), color = MerhabaPrimary)
        }
        if (p.caption.isNotBlank()) { Spacer(Modifier.height(8.dp)); Text(p.caption, fontSize = 15.sp) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onLike) {
                Icon(if (p.likedByMe) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "إعجاب",
                    tint = if (p.likedByMe) MerhabaGold else MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(4.dp)); Text("${p.likes}")
            }
            TextButton(onClick = onComments) { Text("${p.comments} تعليق") }
        }
    }
}

@Composable
private fun CommentsSheet(comments: List<MComment>, onSend: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("التعليقات") },
        text = {
            Column {
                LazyColumn(Modifier.heightIn(max = 260.dp)) {
                    if (comments.isEmpty()) item { Text("لا تعليقات بعد.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    items(comments) { c -> Text((c.author?.displayName ?: "مستخدم") + ": " + c.text, fontSize = 14.sp, modifier = Modifier.padding(vertical = 3.dp)) }
                }
                OutlinedTextField(value = text, onValueChange = { text = it.take(500) }, placeholder = { Text("اكتب تعليقاً") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(onClick = { onSend(text); text = "" }, enabled = text.isNotBlank()) { Text("إرسال") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } })
}

/** Messages tab: real chats with friends, plus the friends/requests tab. */
@Composable
fun MerhabaMessagesScreen(
    social: MerhabaSocial,
    friends: MFriends?,
    onAccept: (MPeer) -> Unit,
    onRemove: (MPeer) -> Unit,
    onFriends: () -> Unit,
    onOpenChat: (MPeer) -> Unit,
) {
    var tab by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { social.refreshChats() }
    MerhabaScreen("الرسائل") {
        SubTabs(listOf("الدردشات", "الأصدقاء" + if (friends != null && friends.incoming.isNotEmpty()) " (${friends.incoming.size})" else ""), tab) { tab = it }
        Spacer(Modifier.height(10.dp))
        if (tab == 0) {
            when {
                social.chatsState == Load.Busy && social.chats.isEmpty() ->
                    Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = MerhabaPrimary) }
                social.chatsState is Load.Failed && social.chats.isEmpty() ->
                    MerhabaEmptyState(Icons.Filled.Warning, "تعذر تحميل الدردشات", (social.chatsState as Load.Failed).message, actionLabel = "إعادة المحاولة", onAction = { social.refreshChats() })
                social.chats.isEmpty() -> MerhabaEmptyState(
                    Icons.Filled.MailOutline, "لا توجد دردشات بعد",
                    "المراسلة النصية بين الأصدقاء. أضف أصدقاء وابدأ المحادثة من تبويب الأصدقاء.",
                    actionLabel = "أصدقائي", onAction = onFriends,
                )
                else -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(social.chats, key = { it.with?.id ?: it.at }) { c ->
                        val u = c.with ?: return@items
                        LaunchedEffect(u.id) { social.loadAvatar(u.id, u.profileImage) }
                        MerhabaCard(Modifier.clickable { onOpenChat(u) }) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                MerhabaRingAvatar(u.displayName, social.images["u:${u.id}"], size = 40)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(u.displayName, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                    Text(c.last, fontSize = 13.sp, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(fmtTime(c.at), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        } else when {
            friends == null -> Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = MerhabaPrimary) }
            friends.friends.isEmpty() && friends.incoming.isEmpty() -> MerhabaEmptyState(
                Icons.Filled.Face, "لا يوجد أصدقاء بعد",
                "أضف أصدقاء من شاشة المكالمة بزر «إضافة صديق» أو من المنشورات.",
            )
            else -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(friends.incoming, key = { "in:" + it.id }) { p ->
                    LaunchedEffect(p.id) { social.loadAvatar(p.id, p.profileImage) }
                    MerhabaCard {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            MerhabaRingAvatar(p.displayName, social.images["u:${p.id}"], size = 40)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p.displayName, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                Text("أرسل لك طلب صداقة", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { onAccept(p) }) { Text("قبول") }
                            TextButton(onClick = { onRemove(p) }) { Text("رفض", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
                items(friends.friends, key = { it.id }) { p ->
                    LaunchedEffect(p.id) { social.loadAvatar(p.id, p.profileImage) }
                    MerhabaCard {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            MerhabaRingAvatar(p.displayName, social.images["u:${p.id}"], size = 40)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p.displayName, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                Text(peerLine(p), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { onOpenChat(p) }) { Text("مراسلة") }
                        }
                    }
                }
            }
        }
    }
}

/** One conversation. Polls for new messages every 5 seconds while open (incremental after-cursor). */
@Composable
fun MerhabaThreadScreen(social: MerhabaSocial, with: MPeer, onBack: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    LaunchedEffect(with.id) { while (true) { social.refreshThread(); delay(5000) } }
    LaunchedEffect(social.thread.size) { if (social.thread.isNotEmpty()) listState.animateScrollToItem(social.thread.size - 1) }
    MerhabaScreen(with.displayName, onBack = onBack) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (social.thread.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("ابدأ المحادثة.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else LazyColumn(Modifier.fillMaxSize(), state = listState, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(social.thread, key = { it.id }) { m ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.mine) Arrangement.Start else Arrangement.End) {
                        Box(Modifier.widthIn(max = 280.dp)
                            .background(if (m.mine) MerhabaPrimary else MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(m.text, fontSize = 15.sp, color = if (m.mine) androidx.compose.ui.graphics.Color(0xFF06251D) else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = text, onValueChange = { text = it.take(500) }, placeholder = { Text("اكتب رسالة") }, modifier = Modifier.weight(1f), maxLines = 3)
            Spacer(Modifier.width(8.dp))
            Button(onClick = { social.send(text); text = "" }, enabled = text.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = MerhabaPrimary, contentColor = androidx.compose.ui.graphics.Color(0xFF06251D))) { Text("إرسال") }
        }
    }
}
