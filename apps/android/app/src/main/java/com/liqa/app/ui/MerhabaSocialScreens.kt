package com.liqa.app.ui

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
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

private fun fmtTime(iso: String): String {
    // Server sends ISO-8601 UTC. Today -> HH:MM, older -> date + time. All locale-stable.
    val clean = iso.take(16).replace('T', ' ')
    val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date())
    return if (clean.length >= 16 && clean.startsWith(today)) clean.substring(11) else clean
}

private fun fmtClock(iso: String) = if (iso.length >= 16) iso.drop(11).take(5) else ""

/** Posts tab: a real photo feed backed by /v1/posts. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun MerhabaPostsScreen(
    social: MerhabaSocial,
    friendIds: Set<String>,
    onMessage: (MPeer) -> Unit,
    onAddFriend: (MPeer) -> Unit,
    myCountry: String? = null,
    requestedIds: Set<String> = emptySet(),
) {
    val context = LocalContext.current
    var pendingImage by remember { mutableStateOf<ByteArray?>(null) }
    var publishing by remember { mutableStateOf(false) }
    var reportTarget by remember { mutableStateOf<MPost?>(null) }
    var blockTarget by remember { mutableStateOf<MPost?>(null) }
    var showCountry by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) decodeUri(context, uri)?.let { pendingImage = jpegBytes(it) }
    }
    LaunchedEffect(Unit) { social.refreshPosts() }
    if (showCountry) {
        // Countries seen in the feed plus his own, so the list stays short and useful.
        val countries = (social.posts.mapNotNull { it.owner?.country } + listOfNotNull(myCountry))
            .filter { it.isNotBlank() }.distinct().sorted()
        AlertDialog(
            onDismissRequest = { showCountry = false },
            title = { Text("منشورات من دولة") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    TextButton(onClick = { showCountry = false; social.setPostsFilter(country = "", local = false) }) { Text("كل الدول") }
                    countries.forEach { c ->
                        TextButton(onClick = { showCountry = false; social.setPostsFilter(country = c, local = false) }) { Text(c) }
                    }
                    if (countries.isEmpty()) Text("ما في دول بالمنشورات الحالية.", fontSize = 13.sp)
                }
            },
            confirmButton = { TextButton(onClick = { showCountry = false }) { Text("إغلاق") } },
        )
    }

    MerhabaScreen("المنشورات") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).background(MerhabaCard)
                    .border(2.dp, MerhabaInk, androidx.compose.foundation.shape.CircleShape).clickable { social.refreshPosts() },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Refresh, contentDescription = "تحديث", tint = MerhabaInk, modifier = Modifier.size(20.dp)) }
            Spacer(Modifier.weight(1f))
            Button(onClick = { pick.launch("image/*") }, shape = RoundedCornerShape(50), enabled = !publishing,
                border = androidx.compose.foundation.BorderStroke(2.dp, MerhabaInk),
                colors = ButtonDefaults.buttonColors(containerColor = MerhabaPrimary, contentColor = MerhabaInk)) {
                Icon(Icons.Filled.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp))
                Text(if (publishing) "جارٍ النشر…" else "صورة جديدة", fontWeight = FontWeight.ExtraBold)
            }
        }
        Spacer(Modifier.height(8.dp))
        // Filters: everything, my country, or one gender. The choice is remembered.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val chip = @Composable { label: String, on: Boolean, tap: () -> Unit ->
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(if (on) MerhabaPrimary else MerhabaCard)
                        .border(2.dp, MerhabaInk, RoundedCornerShape(50)).clickable { tap() }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) { Text(label, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaInk) }
            }
            chip("الكل", !social.postsLocal && social.postsCountry.isBlank() && social.postsGender == "any") {
                social.setPostsFilter(country = "", gender = "any", local = false)
            }
            chip("بلدي", social.postsLocal) { social.setPostsFilter(local = !social.postsLocal) }
            chip("ذكور", social.postsGender == "male") { social.setPostsFilter(gender = if (social.postsGender == "male") "any" else "male") }
            chip("إناث", social.postsGender == "female") { social.setPostsFilter(gender = if (social.postsGender == "female") "any" else "female") }
            chip(social.postsCountry.ifBlank { "دولة" }, social.postsCountry.isNotBlank()) { showCountry = true }
        }
        Spacer(Modifier.height(8.dp))
        when {
            social.postsState == Load.Busy && social.posts.isEmpty() ->
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { MerhabaSkeletonCard(); MerhabaSkeletonCard() }
            social.postsState is Load.Failed && social.posts.isEmpty() ->
                MerhabaEmptyState(Icons.Filled.Warning, "تعذر تحميل المنشورات", (social.postsState as? Load.Failed)?.message ?: "حدث خطأ غير متوقع.", actionLabel = "إعادة المحاولة", onAction = { social.refreshPosts() })
            social.posts.isEmpty() ->
                MerhabaEmptyState(MerhabaIconPhoto, "لا توجد منشورات بعد", "انشر أول صورة وشارك لحظاتك مع الآخرين.")
            else -> {
                // Belt and braces on top of the repository de-duplication: every key is unique and
                // never blank, because a repeated or empty key is a hard crash inside LazyColumn.
                val feed = remember(social.posts) {
                    val seen = HashSet<String>()
                    social.posts.mapIndexed { i, p ->
                        val id = p.id.ifBlank { "local-$i" }
                        if (seen.add(id)) p.copy(id = id) else p.copy(id = "$id#$i")
                    }
                }
                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(feed) { p ->
                        LaunchedEffect(p.id, p.photoUrl) { social.loadPostPhoto(p.id, p.photoUrl); p.owner?.let { social.loadAvatar(it.id, it.profileImage) } }
                        PostCard(p, social.images["p:${p.id}"], p.owner?.let { social.images["u:${it.id}"] },
                            isFriend = p.owner != null && p.owner.id in friendIds,
                            onLike = { social.toggleLike(p) }, onComments = { social.openComments(p) },
                            onMessage = { p.owner?.let(onMessage) }, onAddFriend = { p.owner?.let(onAddFriend) },
                            requested = p.owner?.id?.let { it in requestedIds } == true,
                            onReport = { reportTarget = p }, onBlock = { blockTarget = p }, onDelete = { social.deletePost(p) },
                            photoError = social.imageErrors.containsKey("p:${p.id}"),
                            onRetryPhoto = { social.retryImage("p:${p.id}") })
                    }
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
                // Disabled while a publish is in flight: the second tap is what used to create a second post.
                TextButton(enabled = !publishing, onClick = {
                    publishing = true
                    social.publish(bytes, caption) { ok -> publishing = false; if (ok) pendingImage = null }
                }) { Text(if (publishing) "جارٍ النشر…" else "نشر") }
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
    photoError: Boolean = false, onRetryPhoto: () -> Unit = {},
    requested: Boolean = false,
) {
    var menu by remember { mutableStateOf(false) }
    MerhabaCard {
        val o = p.owner
        Row(verticalAlignment = Alignment.CenterVertically) {
            MerhabaRingAvatar(o?.displayName ?: "?", avatar, size = 42)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(o?.displayName ?: "مستخدم", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaInk, maxLines = 1)
                Text(listOfNotNull(o?.let { peerLine(it) }.takeIf { it != "مستخدم" }, relTime(p.createdAt)).joinToString(" · "),
                    fontSize = 12.sp, color = MerhabaInk.copy(alpha = 0.65f))
            }
            if (!p.mine && o != null) {
                if (isFriend) TextButton(onClick = onMessage) { Text("مراسلة", color = MerhabaInk, fontWeight = FontWeight.Bold) }
                // A request already sent stays visible as sent, so nobody sends it twice.
                else if (requested) Text("تم إرسال الطلب ✓", fontSize = 13.sp, color = MerhabaInk.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 10.dp))
                else TextButton(onClick = onAddFriend) { Text("إضافة", color = MerhabaInk, fontWeight = FontWeight.Bold) }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "المزيد", tint = MerhabaInk.copy(alpha = 0.7f)) }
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
        var heartBurst by remember { mutableStateOf(false) }
        val view = LocalView.current
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(MerhabaInk.copy(alpha = 0.08f)).border(2.dp, MerhabaInk, RoundedCornerShape(16.dp))
                .pointerInput(p.id) { detectTapGestures(onDoubleTap = {
                    val haptic = if (android.os.Build.VERSION.SDK_INT >= 30) android.view.HapticFeedbackConstants.CONFIRM
                                 else android.view.HapticFeedbackConstants.VIRTUAL_KEY
                    view.performHapticFeedback(haptic); if (!p.likedByMe) onLike(); heartBurst = true
                }) },
            contentAlignment = Alignment.Center) {
            when {
                photo != null -> Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                photoError -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("تعذّر تحميل الصورة", fontSize = 14.sp, color = MerhabaInk.copy(alpha = 0.6f))
                    Spacer(Modifier.height(6.dp))
                    TextButton(onClick = onRetryPhoto) { Text("إعادة المحاولة", color = MerhabaPrimary) }
                }
                else -> CircularProgressIndicator(Modifier.size(28.dp), color = MerhabaPrimary)
            }
            androidx.compose.animation.AnimatedVisibility(heartBurst, enter = androidx.compose.animation.scaleIn(androidx.compose.animation.core.spring(androidx.compose.animation.core.Spring.DampingRatioMediumBouncy)), exit = androidx.compose.animation.fadeOut()) {
                Icon(Icons.Filled.Favorite, null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(84.dp))
            }
            if (heartBurst) LaunchedEffect(true) { kotlinx.coroutines.delay(700); heartBurst = false }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onLike) {
                Icon(if (p.likedByMe) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "إعجاب",
                    tint = if (p.likedByMe) MerhabaDanger else MerhabaInk, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(4.dp)); Text("${p.likes}", color = MerhabaInk, fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = onComments) {
                Icon(Icons.Filled.MailOutline, "تعليق", tint = MerhabaInk, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(4.dp)); Text("${p.comments}", color = MerhabaInk, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onComments) { Text("عرض التعليقات", color = MerhabaInk.copy(alpha = 0.7f), fontSize = 12.sp) }
        }
        if (p.caption.isNotBlank()) { Spacer(Modifier.height(2.dp)); Text(p.caption, fontSize = 15.sp, color = MerhabaInk, lineHeight = 21.sp) }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun CommentsSheet(comments: List<MComment>, onSend: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Text("التعليقات", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(10.dp))
            LazyColumn(Modifier.heightIn(max = 320.dp).weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (comments.isEmpty()) item { Text("لا تعليقات بعد. كن أول من يعلّق.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp) }
                items(comments) { c ->
                    Row {
                        MerhabaRingAvatar(c.author?.displayName ?: "?", null, size = 28)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(c.author?.displayName ?: "مستخدم", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Spacer(Modifier.width(6.dp))
                                Text(relTime(c.at), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(c.text, fontSize = 14.sp, lineHeight = 19.sp)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = text, onValueChange = { text = it.take(500) }, placeholder = { Text("اكتب تعليقاً", fontSize = 14.sp) },
                    modifier = Modifier.weight(1f), shape = RoundedCornerShape(24.dp), maxLines = 2)
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(44.dp).clip(androidx.compose.foundation.shape.CircleShape)
                        .background(if (text.isNotBlank()) MerhabaPrimary else MaterialTheme.colorScheme.surfaceVariant)
                        .clickable(enabled = text.isNotBlank()) { onSend(text); text = "" },
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "إرسال", tint = if (text.isNotBlank()) androidx.compose.ui.graphics.Color(0xFF05231C) else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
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
        MerhabaSubTabs(listOf("الدردشات", "الأصدقاء" + if (friends != null && friends.incoming.isNotEmpty()) " (${friends.incoming.size})" else ""), tab) { tab = it }
        Spacer(Modifier.height(10.dp))
        if (tab == 0) {
            when {
                social.chatsState == Load.Busy && social.chats.isEmpty() ->
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { MerhabaSkeletonCard(); MerhabaSkeletonCard() }
                social.chatsState is Load.Failed && social.chats.isEmpty() ->
                    MerhabaEmptyState(Icons.Filled.Warning, "تعذر تحميل الدردشات", (social.chatsState as? Load.Failed)?.message ?: "حدث خطأ غير متوقع.", actionLabel = "إعادة المحاولة", onAction = { social.refreshChats() })
                social.chats.isEmpty() -> MerhabaEmptyState(
                    Icons.Filled.MailOutline, "لا توجد دردشات بعد",
                    "المراسلة النصية بين الأصدقاء. أضف أصدقاء وابدأ المحادثة من تبويب الأصدقاء.",
                    actionLabel = "أصدقائي", onAction = onFriends,
                )
                else -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(social.chats) { c ->
                        val u = c.with ?: return@items
                        LaunchedEffect(u.id) { social.loadAvatar(u.id, u.profileImage) }
                        MerhabaCard(Modifier.clickable { onOpenChat(u) }) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                MerhabaRingAvatar(u.displayName, social.images["u:${u.id}"], size = 40)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(u.displayName, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = MerhabaInk)
                                    PresenceLine(c.online, c.lastSeenAt)
                                    Text(c.last, fontSize = 13.sp, maxLines = 1,
                                        fontWeight = if (c.unread > 0) FontWeight.Bold else FontWeight.Normal,
                                        color = if (c.unread > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(relTime(c.at), fontSize = 11.sp, color = MerhabaInk.copy(alpha = 0.6f))
                                    if (c.unread > 0) {
                                        Spacer(Modifier.height(4.dp))
                                        Box(
                                            Modifier.size(22.dp).clip(androidx.compose.foundation.shape.CircleShape)
                                                .background(MerhabaDanger).border(1.5.dp, MerhabaInk, androidx.compose.foundation.shape.CircleShape),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(if (c.unread > 99) "99" else c.unread.toString(), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = androidx.compose.ui.graphics.Color.White)
                                        }
                                    }
                                }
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
                items(friends.incoming) { p ->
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
                items(friends.friends) { p ->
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

/** "آخر ظهور قبل ٥ د" — whether somebody is online at all is decided by the server. */
fun lastSeenLabel(iso: String?, now: Long = System.currentTimeMillis()): String {
    val t = iso?.takeIf { it.isNotBlank() }?.let { runCatching { java.time.Instant.parse(it).toEpochMilli() }.getOrNull() }
        ?: return "آخر ظهور غير معروف"
    val mins = ((now - t) / 60_000L).coerceAtLeast(0)
    return when {
        mins < 1 -> "آخر ظهور قبل لحظات"
        mins < 60 -> "آخر ظهور قبل $mins د"
        mins < 1440 -> "آخر ظهور قبل ${mins / 60} س"
        else -> "آخر ظهور قبل ${mins / 1440} ي"
    }
}

/** A small green dot and the presence line under a friend's name. */
@Composable
fun PresenceLine(online: Boolean, lastSeenAt: String?, fontSize: androidx.compose.ui.unit.TextUnit = 11.sp) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(6.dp).clip(androidx.compose.foundation.shape.CircleShape)
                .background(if (online) androidx.compose.ui.graphics.Color(0xFF35C759) else MerhabaInk.copy(alpha = 0.35f)),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            if (online) "متصل الآن" else lastSeenLabel(lastSeenAt),
            fontSize = fontSize,
            color = if (online) androidx.compose.ui.graphics.Color(0xFF1E9E4A) else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** One conversation. Polls for new messages every 5 seconds while open (incremental after-cursor). */
@Composable
fun MerhabaThreadScreen(social: MerhabaSocial, with: MPeer, onBack: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val view2 = LocalView.current
    LaunchedEffect(with.id) { social.loadAvatar(with.id, with.profileImage) }
    LaunchedEffect(with.id) { while (true) { social.refreshThread(); delay(5000) } }
    LaunchedEffect(social.thread.size) { if (social.thread.isNotEmpty()) listState.animateScrollToItem(social.thread.size - 1) }
    MerhabaCanvas {
        Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp)) {
            // Header: avatar + name, then the back affordance from MerhabaScreenHeader's slot.
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "رجوع", tint = MaterialTheme.colorScheme.onSurface)
                }
                MerhabaRingAvatar(with.displayName, social.images["u:${with.id}"], size = 36)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(with.displayName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                    Text(listOfNotNull(with.country?.let { flagEmoji(it) }, genderMark(with.gender ?: "").takeIf { it.isNotEmpty() }).joinToString(" ").ifBlank { "صديق" },
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    PresenceLine(social.peerOnline, social.peerLastSeenAt)
                }
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (social.thread.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("ابدأ المحادثة. 👋", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp)
                } else LazyColumn(Modifier.fillMaxSize(), state = listState, verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(vertical = 6.dp)) {
                    items(social.thread.size) { i ->
                        val m = social.thread[i]
                        val prevDay = social.thread.getOrNull(i - 1)?.at?.take(10)
                        if (m.at.take(10) != prevDay) {
                            Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                Box(Modifier.clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 10.dp, vertical = 3.dp)) {
                                    Text(when (m.at.take(10)) {
                                        java.time.LocalDate.now().toString() -> "اليوم"
                                        java.time.LocalDate.now().minusDays(1).toString() -> "أمس"
                                        else -> m.at.take(10)
                                    }, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        // RTL convention (WhatsApp): my messages on the left, theirs on the right.
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.mine) Arrangement.End else Arrangement.Start) {
                            Column(horizontalAlignment = if (m.mine) Alignment.End else Alignment.Start) {
                                Box(
                                    Modifier.widthIn(max = 280.dp)
                                        .clip(RoundedCornerShape(
                                            topStart = if (m.mine) 16.dp else 4.dp, topEnd = if (m.mine) 4.dp else 16.dp,
                                            bottomStart = 16.dp, bottomEnd = 16.dp))
                                        .background(if (m.mine) MerhabaPrimary else MaterialTheme.colorScheme.surfaceVariant)
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                ) { Text(m.text, fontSize = 15.sp, lineHeight = 21.sp, color = if (m.mine) androidx.compose.ui.graphics.Color(0xFF05231C) else MaterialTheme.colorScheme.onSurface) }
                                // ✓ sent, ✓✓ the other side has read up to this message.
                                Text(
                                    if (m.mine) fmtClock(m.at) + (if (m.id <= social.peerLastReadId) "  ✓✓" else "  ✓") else fmtClock(m.at),
                                    fontSize = 10.sp,
                                    color = if (m.mine && m.id <= social.peerLastReadId) androidx.compose.ui.graphics.Color(0xFF1E9E4A) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = text, onValueChange = { text = it.take(500) },
                    placeholder = { Text("اكتب رسالة", fontSize = 14.sp, color = MerhabaInk.copy(alpha = 0.5f)) },
                    modifier = Modifier.weight(1f), maxLines = 3,
                    shape = RoundedCornerShape(24.dp),
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MerhabaCard, unfocusedContainerColor = MerhabaCard,
                        focusedTextColor = MerhabaInk, unfocusedTextColor = MerhabaInk,
                        focusedBorderColor = MerhabaInk, unfocusedBorderColor = MerhabaInk.copy(alpha = 0.6f),
                        cursorColor = MerhabaInk,
                    ),
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.size(50.dp).clip(androidx.compose.foundation.shape.CircleShape)
                        .background(if (text.isNotBlank()) MerhabaPrimary else MerhabaCard)
                        .border(2.dp, MerhabaInk, androidx.compose.foundation.shape.CircleShape)
                        .clickable(enabled = text.isNotBlank()) { view2.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP); social.send(text); text = "" },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "إرسال", tint = MerhabaInk.copy(alpha = if (text.isNotBlank()) 1f else 0.4f), modifier = Modifier.size(20.dp)) }
            }
        }
    }
}
