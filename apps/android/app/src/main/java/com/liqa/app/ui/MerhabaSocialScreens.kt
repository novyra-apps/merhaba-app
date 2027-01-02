package com.liqa.app.ui

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import com.liqa.app.ui.theme.Blat
import com.liqa.app.ui.theme.BlatCanvas
import com.liqa.app.ui.theme.BlatShamiTheme
import com.liqa.app.ui.theme.BlatTokens
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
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
import com.liqa.app.Str
import com.liqa.app.R

/** Downscale to a sane feed size and compress as JPEG so a 48 MP photo fits the server's 3 MB cap. */
private fun jpegBytes(b: Bitmap, maxSide: Int = 1600, quality: Int = 85): ByteArray {
    val scale = if (maxOf(b.width, b.height) > maxSide) maxSide.toFloat() / maxOf(b.width, b.height) else 1f
    val scaled = if (scale < 1f) Bitmap.createScaledBitmap(b, (b.width * scale).toInt(), (b.height * scale).toInt(), true) else b
    val out = ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
    return out.toByteArray()
}

/** Server caps for chat media (apps/server/src/routes/chats.ts: MAX_IMAGE and MAX_VIDEO). */
private const val MAX_CHAT_IMAGE = 3_000_000
private const val MAX_CHAT_VIDEO = 8_000_000

/** A photo or a video the user picked but has not sent yet. */
private class PendingMedia(val bytes: ByteArray, val isVideo: Boolean)

/** Declared size of a picked file, when the provider reports one. */
private fun uriSize(c: android.content.Context, uri: android.net.Uri): Long? = try {
    c.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)?.use { cur ->
        val i = cur.getColumnIndex(android.provider.OpenableColumns.SIZE)
        if (cur.moveToFirst() && i >= 0 && !cur.isNull(i)) cur.getLong(i) else null
    }
} catch (t: Throwable) { null }

/** Reads a picked file, giving up as soon as it passes [cap] so a long video cannot fill the heap. */
private fun uriBytes(c: android.content.Context, uri: android.net.Uri, cap: Int): ByteArray? {
    return try {
        c.contentResolver.openInputStream(uri)?.use { ins ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(64 * 1024)
            var total = 0
            while (true) {
                val n = ins.read(buf)
                if (n <= 0) break
                total += n
                if (total > cap) return null
                out.write(buf, 0, n)
            }
            out.toByteArray()
        }
    } catch (t: Throwable) { null }
}

/**
 * Plays a chat video inside the app. The signed link is the permission, so the player needs no token.
 * VideoView is the phone's own decoder: nothing extra to download, and every format the device can
 * play, the app can play.
 */
@Composable
private fun InAppVideoDialog(url: String, onClose: () -> Unit) {
    var failed by remember { mutableStateOf(false) }
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(androidx.compose.ui.graphics.Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            if (!failed) {
                androidx.compose.ui.viewinterop.AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        android.widget.VideoView(ctx).apply {
                            setVideoURI(android.net.Uri.parse(url))
                            setOnPreparedListener { mp -> mp.isLooping = true; start() }
                            setOnErrorListener { _, _, _ -> failed = true; true }
                        }
                    },
                )
            } else {
                Text(Str.s(R.string.merhabasocials_001), color = androidx.compose.ui.graphics.Color.White, fontSize = 14.sp)
            }
            Text(
                Str.s(R.string.mainactivity_003),
                color = androidx.compose.ui.graphics.Color.White,
                fontSize = 13.sp,
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                    .background(androidx.compose.ui.graphics.Color(0x66000000)).padding(horizontal = 10.dp, vertical = 6.dp)
                    .clickable { onClose() },
            )
        }
    }
}

/** Video bubbles open in the app's own player; the signed link is the permission, so no token is needed. */
private fun openMedia(c: android.content.Context, url: String?) {
    if (url == null) return
    try {
        c.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
    } catch (t: Throwable) {
        android.widget.Toast.makeText(c, Str.s(R.string.merhabasocials_002), android.widget.Toast.LENGTH_SHORT).show()
    }
}

private fun sizeLabel(bytes: Int): String = if (bytes >= 1_000_000) {
    String.format(java.util.Locale.ROOT, Str.s(R.string.merhabasocials_003), bytes / 1_000_000.0)
} else Str.f(R.string.fmt_media_kb, bytes / 1024)

private fun peerLine(p: MPeer): String =
    listOfNotNull(genderWord(p.gender ?: "").takeIf { it.isNotEmpty() }, p.country?.let { flagEmoji(it) }).joinToString(" ").ifBlank { Str.s(R.string.merhabasocials_004) }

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
    onOpenProfile: (MPeer) -> Unit = {},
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
        // Every country, each with its own flag: a country filter that shows a bare code is a filter
        // nobody can read. The ones already in the feed come first.
        val present = social.posts.mapNotNull { it.owner?.country }.filter { it.isNotBlank() }.distinct()
        val all = com.liqa.app.LocaleInference.countries()
        val ordered = all.sortedByDescending { it.first in present }.sortedBy { it.first !in present }
        AlertDialog(
            onDismissRequest = { showCountry = false },
            title = { Text(Str.s(R.string.merhabasocials_005)) },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    item {
                        TextButton(onClick = { showCountry = false; social.setPostsFilter(country = "", local = false) }) {
                            Text(Str.s(R.string.merhabasocials_006), fontSize = 15.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
                        }
                    }
                    items(ordered) { (code, name) ->
                        TextButton(onClick = { showCountry = false; social.setPostsFilter(country = code, local = false) }) {
                            Text(
                                com.liqa.app.flagEmoji(code) + "  " + name,
                                fontSize = 15.sp,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Start,
                                fontWeight = if (code == social.postsCountry) FontWeight.ExtraBold else FontWeight.Normal,
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCountry = false }) { Text(Str.s(R.string.mainactivity_003)) } },
        )
    }

    MerhabaScreen(Str.s(R.string.merhabasocials_007)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).background(MerhabaCard)
                    .border(2.dp, MerhabaInk, androidx.compose.foundation.shape.CircleShape).clickable { social.refreshPosts() },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Refresh, contentDescription = Str.s(R.string.merhabamyprofi_009), tint = MerhabaInk, modifier = Modifier.size(20.dp)) }
            Spacer(Modifier.weight(1f))
            Button(onClick = { pick.launch("image/*") }, shape = RoundedCornerShape(50), enabled = !publishing,
                border = androidx.compose.foundation.BorderStroke(2.dp, MerhabaInk),
                colors = ButtonDefaults.buttonColors(containerColor = MerhabaPrimary, contentColor = MerhabaInk)) {
                Icon(Icons.Filled.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp))
                Text(if (publishing) Str.s(R.string.merhabasocials_008) else Str.s(R.string.merhabasocials_009), fontWeight = FontWeight.ExtraBold)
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
            chip(Str.s(R.string.homeui_009), !social.postsLocal && social.postsCountry.isBlank() && social.postsGender == "any") {
                social.setPostsFilter(country = "", gender = "any", local = false)
            }
            chip(Str.s(R.string.merhabahomescr_012), social.postsLocal) { social.setPostsFilter(local = !social.postsLocal) }
            chip(Str.s(R.string.homeui_007), social.postsGender == "male") { social.setPostsFilter(gender = if (social.postsGender == "male") "any" else "male") }
            chip(Str.s(R.string.homeui_008), social.postsGender == "female") { social.setPostsFilter(gender = if (social.postsGender == "female") "any" else "female") }
            chip(
                if (social.postsCountry.isBlank()) Str.s(R.string.merhabasocials_010) else com.liqa.app.flagEmoji(social.postsCountry) + " " + com.liqa.app.ui.countryName(social.postsCountry),
                social.postsCountry.isNotBlank(),
            ) { showCountry = true }
        }
        Spacer(Modifier.height(8.dp))
        when {
            social.postsState == Load.Busy && social.posts.isEmpty() ->
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { MerhabaSkeletonCard(); MerhabaSkeletonCard() }
            social.postsState is Load.Failed && social.posts.isEmpty() ->
                MerhabaEmptyState(Icons.Filled.Warning, Str.s(R.string.merhabasocials_011), (social.postsState as? Load.Failed)?.message ?: Str.s(R.string.merhabasocials_012), actionLabel = Str.s(R.string.commonui_003), onAction = { social.refreshPosts() })
            social.posts.isEmpty() ->
                MerhabaEmptyState(MerhabaIconPhoto, Str.s(R.string.merhabasocials_013), Str.s(R.string.merhabasocials_014))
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
                            onVisibility = { v -> social.setPostVisibility(p, v) },
                            onCommentsEnabled = { on -> social.setPostComments(p, on) },
                            onOpenProfile = { p.owner?.let(onOpenProfile) },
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
            title = { Text(Str.s(R.string.merhabasocials_015)) },
            text = {
                OutlinedTextField(value = caption, onValueChange = { caption = it.take(500) },
                    placeholder = { Text(Str.s(R.string.merhabasocials_016)) }, modifier = Modifier.fillMaxWidth(), maxLines = 3)
            },
            confirmButton = {
                // Disabled while a publish is in flight: the second tap is what used to create a second post.
                TextButton(enabled = !publishing, onClick = {
                    publishing = true
                    social.publish(bytes, caption) { ok -> publishing = false; if (ok) pendingImage = null }
                }) { Text(if (publishing) Str.s(R.string.merhabasocials_008) else Str.s(R.string.merhabasocials_017)) }
            },
            dismissButton = { TextButton(onClick = { if (!publishing) pendingImage = null }) { Text(Str.s(R.string.callui_050)) } })
    }

    reportTarget?.let { p ->
        AlertDialog(onDismissRequest = { reportTarget = null }, title = { Text(Str.s(R.string.merhabasocials_018)) },
            text = { Text(Str.s(R.string.merhabasocials_019)) },
            confirmButton = { TextButton(onClick = { social.reportPost(p); reportTarget = null }) { Text(Str.s(R.string.callui_018)) } },
            dismissButton = { TextButton(onClick = { reportTarget = null }) { Text(Str.s(R.string.callui_050)) } })
    }
    blockTarget?.let { p ->
        AlertDialog(onDismissRequest = { blockTarget = null }, title = { Text(Str.f(R.string.fmt_block_ask, p.owner?.displayName ?: Str.s(R.string.fmt_user_word))) },
            text = { Text(Str.s(R.string.merhabasocials_020)) },
            confirmButton = { TextButton(onClick = { p.owner?.let { social.block(it.id) }; blockTarget = null }) { Text(Str.s(R.string.callui_046)) } },
            dismissButton = { TextButton(onClick = { blockTarget = null }) { Text(Str.s(R.string.callui_050)) } })
    }
    social.commentsFor?.let { p ->
        CommentsSheet(
            social.comments, onSend = { social.addComment(it) }, onDismiss = { social.closeComments() },
            onLike = { social.likeComment(it) }, onReply = { social.replyToComment(it) },
            replyTo = social.commentReplyTo, onCancelReply = { social.cancelCommentReply() },
        )
    }
}

@Composable
private fun PostCard(
    p: MPost, photo: ImageBitmap?, avatar: ImageBitmap?, isFriend: Boolean,
    onLike: () -> Unit, onComments: () -> Unit, onMessage: () -> Unit, onAddFriend: () -> Unit,
    onReport: () -> Unit, onBlock: () -> Unit, onDelete: () -> Unit,
    onVisibility: (String) -> Unit = {}, onCommentsEnabled: (Boolean) -> Unit = {},
    photoError: Boolean = false, onRetryPhoto: () -> Unit = {},
    requested: Boolean = false,
    onOpenProfile: () -> Unit = {},
) {
    var menu by remember { mutableStateOf(false) }
    MerhabaCard {
        val o = p.owner
        Row(verticalAlignment = Alignment.CenterVertically) {
            MerhabaRingAvatar(o?.displayName ?: "?", avatar, size = 42, onClick = onOpenProfile.takeIf { o != null })
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f).clickable(enabled = o != null) { onOpenProfile() }) {
                Text(o?.displayName ?: Str.s(R.string.merhabasocials_004), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaInk, maxLines = 1)
                Text(listOfNotNull(o?.let { peerLine(it) }.takeIf { it != Str.s(R.string.merhabasocials_004) }, relTime(p.createdAt)).joinToString(" · "),
                    fontSize = 12.sp, color = MerhabaInk.copy(alpha = 0.65f))
            }
            if (!p.mine && o != null) {
                if (isFriend) TextButton(onClick = onMessage) { Text(Str.s(R.string.callui_044), color = MerhabaInk, fontWeight = FontWeight.Bold) }
                // A request already sent stays visible as sent, so nobody sends it twice.
                else if (requested) Text(Str.s(R.string.callui_042), fontSize = 13.sp, color = MerhabaInk.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 10.dp))
                else TextButton(onClick = onAddFriend) { Text(Str.s(R.string.merhabafriends_015), color = MerhabaInk, fontWeight = FontWeight.Bold) }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, Str.s(R.string.merhabasocials_021), tint = MerhabaInk.copy(alpha = 0.7f)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (p.mine) {
                        DropdownMenuItem(
                            text = { Text(if (p.visibility == "friends") Str.s(R.string.merhabasocials_022) else Str.s(R.string.merhabasocials_023)) },
                            onClick = { menu = false; onVisibility(if (p.visibility == "friends") "public" else "friends") },
                        )
                        DropdownMenuItem(
                            text = { Text(if (p.commentsEnabled) Str.s(R.string.merhabasocials_024) else Str.s(R.string.merhabasocials_025)) },
                            onClick = { menu = false; onCommentsEnabled(!p.commentsEnabled) },
                        )
                        DropdownMenuItem(text = { Text(Str.s(R.string.merhabasocials_026)) }, onClick = { menu = false; onDelete() })
                    }
                    else {
                        DropdownMenuItem(text = { Text(Str.s(R.string.merhabasocials_027)) }, onClick = { menu = false; onReport() })
                        DropdownMenuItem(text = { Text(Str.f(R.string.fmt_block, o?.displayName ?: Str.s(R.string.fmt_user_word))) }, onClick = { menu = false; onBlock() })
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
                    Text(Str.s(R.string.msocial_019), fontSize = 14.sp, color = MerhabaInk.copy(alpha = 0.6f))
                    Spacer(Modifier.height(6.dp))
                    TextButton(onClick = onRetryPhoto) { Text(Str.s(R.string.commonui_003), color = MerhabaPrimary) }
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
                Icon(if (p.likedByMe) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, Str.s(R.string.merhabasocials_028),
                    tint = if (p.likedByMe) MerhabaDanger else MerhabaInk, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(4.dp)); Text("${p.likes}", color = MerhabaInk, fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = onComments) {
                Icon(Icons.Filled.MailOutline, Str.s(R.string.merhabasocials_029), tint = MerhabaInk, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(4.dp)); Text("${p.comments}", color = MerhabaInk, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onComments) { Text(Str.s(R.string.merhabasocials_030), color = MerhabaInk.copy(alpha = 0.7f), fontSize = 12.sp) }
        }
        if (p.caption.isNotBlank()) { Spacer(Modifier.height(2.dp)); Text(p.caption, fontSize = 15.sp, color = MerhabaInk, lineHeight = 21.sp) }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun CommentsSheet(
    comments: List<MComment>, onSend: (String) -> Unit, onDismiss: () -> Unit,
    onLike: (MComment) -> Unit = {}, onReply: (MComment) -> Unit = {}, replyTo: MComment? = null,
    onCancelReply: () -> Unit = {},
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        CommentsSheetBody(comments, onSend, onLike, onReply, replyTo, onCancelReply)
    }
}

/** The sheet content alone, without the bottom-sheet chrome, so a render test can look at it. */
@Composable
internal fun CommentsSheetBody(
    comments: List<MComment>, onSend: (String) -> Unit,
    onLike: (MComment) -> Unit = {}, onReply: (MComment) -> Unit = {}, replyTo: MComment? = null,
    onCancelReply: () -> Unit = {},
) {
    var text by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Text(Str.s(R.string.merhabasocials_031), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(10.dp))
            LazyColumn(Modifier.heightIn(max = 320.dp).weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (comments.isEmpty()) item { Text(Str.s(R.string.merhabasocials_032), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp) }
                items(comments) { c ->
                    Row {
                        MerhabaRingAvatar(c.author?.displayName ?: "?", null, size = 28)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(c.author?.displayName ?: Str.s(R.string.merhabasocials_004), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Spacer(Modifier.width(6.dp))
                                Text(relTime(c.at), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            // A reply names the comment it answers, one line, before its own words.
                            c.parentId?.let { pid ->
                                comments.firstOrNull { it.id == pid }?.let { parent ->
                                    Text(
                                        (parent.author?.displayName ?: "") + ": " + parent.text,
                                        fontSize = 12.sp, maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Text(c.text, fontSize = 14.sp, lineHeight = 19.sp)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                // The heart is the like, with the count beside it.
                                Row(
                                    Modifier.clip(RoundedCornerShape(50)).clickable { onLike(c) }.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        if (c.likedByMe) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                        contentDescription = Str.s(R.string.comments_like), tint = if (c.likedByMe) MerhabaDanger else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    if (c.likes > 0) { Spacer(Modifier.width(3.dp)); Text(c.likes.toString(), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    Str.s(R.string.comments_reply), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                    color = MerhabaPrimary,
                                    modifier = Modifier.clickable { onReply(c) }.padding(horizontal = 4.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
            replyTo?.let { parent ->
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        Str.s(R.string.comments_reply) + ": " + (parent.author?.displayName ?: "") + " · " + parent.text,
                        fontSize = 12.sp, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
                    )
                    Icon(Icons.Filled.Close, contentDescription = Str.s(R.string.chatreply_cancel), tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp).clickable { onCancelReply() })
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = text, onValueChange = { text = it.take(500) }, placeholder = { Text(Str.s(R.string.merhabasocials_033), fontSize = 14.sp) },
                    modifier = Modifier.weight(1f), shape = RoundedCornerShape(24.dp), maxLines = 2)
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(44.dp).clip(androidx.compose.foundation.shape.CircleShape)
                        .background(if (text.isNotBlank()) MerhabaPrimary else MaterialTheme.colorScheme.surfaceVariant)
                        .clickable(enabled = text.isNotBlank()) { onSend(text); text = "" },
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = Str.s(R.string.callui_034), tint = if (text.isNotBlank()) MerhabaOnPrimary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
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
    onCall: (MPeer) -> Unit = {},
) {
    var tab by remember { mutableStateOf(0) }
    // The list refreshes itself while it is open: a message that arrives must move the counter without
    // the user leaving the page and coming back.
    LaunchedEffect(Unit) { while (true) { social.refreshChats(); delay(20_000) } }
    MerhabaScreen(Str.s(R.string.merhabasocials_034)) {
        MerhabaSubTabs(listOf(Str.s(R.string.merhabasocials_035), Str.s(R.string.merhabafriends_001) + if (friends != null && friends.incoming.isNotEmpty()) " (${friends.incoming.size})" else ""), tab) { tab = it }
        // One line with the total, so the number is readable without counting the rows.
        if (tab == 0 && social.chatsUnread > 0) {
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MerhabaPrimary.copy(alpha = 0.18f)).border(1.dp, MerhabaPrimary, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(
                    if (social.chatsUnread == 1) Str.s(R.string.merhabasocials_036) else "لديك ${social.chatsUnread} رسائل غير مقروءة.",
                    fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MerhabaInk,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        if (tab == 0) {
            when {
                social.chatsState == Load.Busy && social.chats.isEmpty() ->
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { MerhabaSkeletonCard(); MerhabaSkeletonCard() }
                social.chatsState is Load.Failed && social.chats.isEmpty() ->
                    MerhabaEmptyState(Icons.Filled.Warning, Str.s(R.string.merhabasocials_037), (social.chatsState as? Load.Failed)?.message ?: Str.s(R.string.merhabasocials_012), actionLabel = Str.s(R.string.commonui_003), onAction = { social.refreshChats() })
                social.chats.isEmpty() -> MerhabaEmptyState(
                    Icons.Filled.MailOutline, Str.s(R.string.merhabasocials_038),
                    Str.s(R.string.merhabasocials_039),
                    actionLabel = Str.s(R.string.merhabasocials_040), onAction = onFriends,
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
                                    Text(chatPreview(c.last, c.lastKind), fontSize = 13.sp, maxLines = 1,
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
                Icons.Filled.Face, Str.s(R.string.merhabafriends_003),
                Str.s(R.string.merhabasocials_041),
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
                                Text(Str.s(R.string.merhabasocials_042), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { onAccept(p) }) { Text(Str.s(R.string.push_025)) }
                            TextButton(onClick = { onRemove(p) }) { Text(Str.s(R.string.declinecallrec_001), color = MaterialTheme.colorScheme.error) }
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
                            IconButton(onClick = { onCall(p) }) { Icon(MIcons.Cam, contentDescription = Str.s(R.string.merhabasocials_043), tint = MerhabaInk) }
                            TextButton(onClick = { onOpenChat(p) }) { Text(Str.s(R.string.callui_044)) }
                        }
                    }
                }
            }
        }
    }
}

/** Str.s(R.string.merhabasocials_044) — whether somebody is online at all is decided by the server. */
fun lastSeenLabel(iso: String?, now: Long = System.currentTimeMillis()): String {
    val t = iso?.takeIf { it.isNotBlank() }?.let { runCatching { java.time.Instant.parse(it).toEpochMilli() }.getOrNull() }
        ?: return Str.s(R.string.merhabasocials_045)
    val mins = ((now - t) / 60_000L).coerceAtLeast(0)
    return when {
        mins < 1 -> Str.s(R.string.merhabasocials_046)
        mins < 60 -> Str.f(R.string.fmt_lastseen_min, mins)
        mins < 1440 -> Str.f(R.string.fmt_lastseen_hour, mins / 60)
        else -> Str.f(R.string.fmt_lastseen_day, mins / 1440)
    }
}

/** A small green dot and the presence line under a friend's name. */
@Composable
fun PresenceLine(online: Boolean, lastSeenAt: String?, fontSize: androidx.compose.ui.unit.TextUnit = 11.sp) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(6.dp).clip(androidx.compose.foundation.shape.CircleShape)
                .background(if (online) MerhabaPrimary else MerhabaInk.copy(alpha = 0.35f)),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            if (online) Str.s(R.string.merhabaauthui_007) else lastSeenLabel(lastSeenAt),
            fontSize = fontSize,
            color = if (online) MerhabaPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** One conversation. Polls for new messages every 5 seconds while open (incremental after-cursor). */
/** The friend's face in the tile language: a cream tile with the one border. */
@Composable
private fun ThreadAvatar(name: String, image: androidx.compose.ui.graphics.ImageBitmap?, onClick: () -> Unit) {
    val bt = Blat.t
    val shape = RoundedCornerShape(BlatTokens.radius)
    Box(
        Modifier.size(40.dp).clip(shape).background(bt.card2).border(BlatTokens.border, bt.primary, shape).clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) androidx.compose.foundation.Image(image, contentDescription = name, modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        else Icon(androidx.compose.material.icons.Icons.Filled.Person, contentDescription = name, tint = bt.primary, modifier = Modifier.size(20.dp))
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun MerhabaThreadScreen(
    social: MerhabaSocial, with: MPeer, onBack: () -> Unit, onCall: () -> Unit = {}, onOpenProfile: (MPeer) -> Unit = {},
    /** Tests render a conversation without a server; the app always reads [MerhabaSocial.thread]. */
    initialMessages: List<com.liqa.app.MMessage>? = null,
) {
    var text by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val view2 = LocalView.current
    val context = LocalContext.current
    var attachOpen by remember { mutableStateOf(false) }
    var giftOpen by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<PendingMedia?>(null) }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val bmp = decodeUri(context, uri)
            // Same downscale as a post photo, so a 48 MP shot still fits the server's 3 MB cap.
            val jpg = if (bmp != null) jpegBytes(bmp, maxSide = 1280, quality = 82) else null
            if (jpg == null) social.toast = Str.s(R.string.merhabasocials_047)
            else if (jpg.size > MAX_CHAT_IMAGE) social.toast = Str.s(R.string.merhabasocials_048)
            else pending = PendingMedia(jpg, false)
        }
    }
    var playingVideo by remember { mutableStateOf<String?>(null) }
    // The shared media sheet: every photo and video exchanged in this conversation.
    var mediaOpen by remember { mutableStateOf(false) }
    // The call history sheet: every call between the two of us.
    var callsOpen by remember { mutableStateOf(false) }
    // The message a long press picked, waiting for "for everyone" or "for me".
    var deleteTarget by remember { mutableStateOf<com.liqa.app.MMessage?>(null) }
    val pickVideo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val declared = uriSize(context, uri)
            if (declared != null && declared > MAX_CHAT_VIDEO) social.toast = Str.s(R.string.merhabasocials_049)
            else {
                val bytes = uriBytes(context, uri, MAX_CHAT_VIDEO)
                if (bytes == null || bytes.isEmpty()) social.toast = Str.s(R.string.merhabasocials_050)
                else pending = PendingMedia(bytes, true)
            }
        }
    }
    playingVideo?.let { url -> InAppVideoDialog(url) { playingVideo = null } }
    LaunchedEffect(with.id) { social.loadAvatar(with.id, with.profileImage) }
    // The conversation holds a live socket while it is open, for the typing hint both ways.
    DisposableEffect(with.id) {
        social.onThreadOpen?.invoke(with.id)
        onDispose { social.onThreadClose?.invoke() }
    }
    // Re-reads the typing state once a second so the line disappears on its own.
    var typingTick by remember { mutableStateOf(0) }
    LaunchedEffect(with.id) { while (true) { delay(1_000); typingTick++ } }
    LaunchedEffect(with.id) { social.loadCallLog() }
    LaunchedEffect(with.id) { while (true) { social.refreshThread(); delay(5000) } }
    LaunchedEffect(social.thread.size) { if (social.thread.isNotEmpty()) listState.animateScrollToItem(social.thread.size - 1) }
    BlatShamiTheme {
    val bt = Blat.t
    BlatCanvas(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp)) {
            // Header: avatar + name, then the back affordance from MerhabaScreenHeader's slot.
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = Str.s(R.string.callui_012), tint = bt.ink)
                }
                Column(Modifier.weight(1f).clickable { onOpenProfile(with) }) {
                    Text(with.displayName, style = MaterialTheme.typography.titleMedium, color = bt.ink)
                    Text(listOfNotNull(with.country?.let { flagEmoji(it) }, genderWord(with.gender ?: "").takeIf { it.isNotEmpty() }).joinToString(" ").ifBlank { Str.s(R.string.push_023) },
                        fontSize = 12.sp, color = bt.muted)
                    if (social.peerIsTyping()) {
                        Text(Str.s(R.string.typing_now), fontSize = 12.sp, color = bt.primary, fontWeight = FontWeight.SemiBold)
                    } else {
                        PresenceLine(social.peerOnline, social.peerLastSeenAt)
                    }
                }
                Spacer(Modifier.width(8.dp))
                ThreadAvatar(with.displayName, social.images["u:${with.id}"], onClick = { mediaOpen = true; social.loadSharedMedia() })
                Spacer(Modifier.width(4.dp))
                IconButton(onClick = { callsOpen = true; social.loadCallLog() }) {
                    Icon(MIcons.History, contentDescription = Str.s(R.string.callhistory_title), tint = bt.ink)
                }
                IconButton(onClick = onCall) { Icon(Icons.Filled.Call, contentDescription = Str.s(R.string.merhabasocials_043), tint = bt.ink) }
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val shown = initialMessages ?: social.thread
                if (shown.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(Str.s(R.string.merhabasocials_051), color = bt.muted, fontSize = 15.sp)
                } else LazyColumn(Modifier.fillMaxSize(), state = listState, verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(vertical = 6.dp)) {
                    items(shown.size) { i ->
                        val m = shown[i]
                        // A photo is fetched as soon as its bubble is composed; the link is signed for 24 h.
                        if (m.kind == "image" && m.mediaUrl != null) LaunchedEffect(m.id, m.mediaUrl) { social.loadChatMedia(m.id, m.mediaUrl) }
                        val prevDay = shown.getOrNull(i - 1)?.at?.take(10)
                        if (m.at.take(10) != prevDay) {
                            Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                Box(Modifier.clip(RoundedCornerShape(10.dp)).background(bt.card2).padding(horizontal = 10.dp, vertical = 3.dp)) {
                                    Text(when (m.at.take(10)) {
                                        java.time.LocalDate.now().toString() -> Str.s(R.string.merhabaonboard_035)
                                        java.time.LocalDate.now().minusDays(1).toString() -> Str.s(R.string.merhabakit_002)
                                        else -> m.at.take(10)
                                    }, fontSize = 11.sp, color = bt.muted)
                                }
                            }
                        }
                        // RTL convention (WhatsApp): my messages on the left, theirs on the right.
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.mine) Arrangement.End else Arrangement.Start) {
                            Column(
                                horizontalAlignment = if (m.mine) Alignment.End else Alignment.Start,
                                // Long press picks the message; a tombstone has nothing left to delete.
                                modifier = Modifier.combinedClickable(
                                    onClick = {},
                                    onLongClick = { if (m.kind != "deleted") deleteTarget = m },
                                ),
                            ) {
                                val shape = RoundedCornerShape(
                                    topStart = if (m.mine) 16.dp else 4.dp, topEnd = if (m.mine) 4.dp else 16.dp,
                                    bottomStart = 16.dp, bottomEnd = 16.dp)
                                val ink = if (m.mine) bt.onPrimary else bt.ink
                                // The line this message answers, quoted above it and trimmed to one line.
                                if (m.replyToId != null) {
                                    val quoted = if (m.replyKind == "deleted") Str.s(R.string.chatreply_deleted)
                                                 else (m.replyText ?: "").replace("\n", " ")
                                    Box(
                                        Modifier.widthIn(max = 250.dp).padding(bottom = 4.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (m.mine) bt.onPrimary.copy(alpha = 0.16f) else bt.card)
                                            .padding(horizontal = 8.dp, vertical = 5.dp),
                                    ) {
                                        Text(
                                            (if (m.replyMine) Str.s(R.string.chatreply_you) + ": " else "") + quoted,
                                            fontSize = 12.sp, maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                            color = if (m.mine) bt.onPrimary else bt.muted,
                                        )
                                    }
                                }
                                when {
                                    // A gift is its own bubble: the emoji is the message.
                                    m.kind == "gift" -> GiftBubble(m.gift ?: "🎁", m.mine)
                                    m.kind == "image" || m.kind == "video" -> Column(horizontalAlignment = if (m.mine) Alignment.End else Alignment.Start) {
                                        if (m.kind == "video") VideoBubble(m) { social.absoluteMediaUrl(m.mediaUrl)?.let { playingVideo = it } }
                                        else PhotoBubble(social.images["m:${m.id}"], social.imageErrors.containsKey("m:${m.id}"))
                                        if (m.text.isNotBlank()) Text(
                                            m.text, fontSize = 14.sp, lineHeight = 20.sp, color = ink,
                                            modifier = Modifier.widthIn(max = 220.dp).padding(top = 4.dp, start = 4.dp, end = 4.dp),
                                        )
                                    }
                                    // A message its sender took back keeps its place and says so.
                                    m.kind == "deleted" -> Box(Modifier.widthIn(max = 280.dp).clip(shape).background(bt.card2).padding(horizontal = 12.dp, vertical = 9.dp)) {
                                        Text(Str.s(R.string.merhabasocials_052), fontSize = 14.sp, lineHeight = 20.sp, color = bt.muted,
                                            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
                                    }
                                    else -> Box(Modifier.widthIn(max = 280.dp).clip(shape).background(if (m.mine) bt.primary else bt.card2).padding(horizontal = 12.dp, vertical = 9.dp)) {
                                        Text(m.text, fontSize = 15.sp, lineHeight = 21.sp, color = ink)
                                    }
                                }
                                // The translation sits under the original, never instead of it: a machine
                                // translation can be wrong, and the sender's words are the record.
                                if (social.canTranslate(m)) {
                                    val translated = social.translations[m.id]
                                    when {
                                        translated != null -> Text(
                                            translated, fontSize = 13.sp, lineHeight = 19.sp,
                                            color = bt.muted,
                                            modifier = Modifier.widthIn(max = 280.dp).padding(top = 3.dp, start = 4.dp, end = 4.dp),
                                        )
                                        social.translating.containsKey(m.id) -> Text(
                                            Str.s(R.string.merhabasocials_053), fontSize = 11.sp,
                                            color = bt.muted,
                                            modifier = Modifier.padding(top = 2.dp, start = 4.dp),
                                        )
                                        // No button: translation arrives on its own under the original.
                                        else -> Unit
                                    }
                                }
                                // ✓ sent, ✓✓ the other side has read up to this message.
                                Text(
                                    if (m.mine) fmtClock(m.at) + (if (m.id <= social.peerLastReadId) "  ✓✓" else "  ✓") else fmtClock(m.at),
                                    fontSize = 10.sp,
                                    color = if (m.mine && m.id <= social.peerLastReadId) bt.primary else bt.muted,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
            deleteTarget?.let { target ->
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { deleteTarget = null },
                    title = { Text(Str.s(R.string.merhabasocials_055), fontSize = 16.sp) },
                    text = {
                        Column {
                            TextButton(onClick = { deleteTarget = null; social.startReply(target) }) {
                                Text(Str.s(R.string.chatreply_reply), color = bt.ink)
                            }
                            // Only the sender can take it back from the other side, and only inside the window.
                            if (target.mine) TextButton(onClick = { deleteTarget = null; social.deleteMessage(target, forEveryone = true) }) {
                                Text(Str.s(R.string.merhabasocials_056), color = bt.ink)
                            }
                            TextButton(onClick = { deleteTarget = null; social.deleteMessage(target, forEveryone = false) }) {
                                Text(Str.s(R.string.merhabasocials_057), color = bt.ink)
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { deleteTarget = null }) { Text(Str.s(R.string.callui_050)) } },
                )
            }
            // What the next message answers, shown above the composer until it is sent or dropped.
            social.replyTarget?.let { quoted ->
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 4.dp).clip(RoundedCornerShape(10.dp))
                        .background(bt.card2).padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(Str.s(R.string.chatreply_reply), fontSize = 11.sp, color = bt.primary, fontWeight = FontWeight.Bold)
                        Text(
                            (quoted.text.ifBlank { if (quoted.kind == "deleted") Str.s(R.string.chatreply_deleted) else "" }).replace("\n", " "),
                            fontSize = 12.sp, maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = bt.muted,
                        )
                    }
                    IconButton(onClick = { social.cancelReply() }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = Str.s(R.string.chatreply_cancel), tint = bt.muted, modifier = Modifier.size(16.dp))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                // One attach button for everything a message can carry besides text.
                Box {
                    Box(
                        Modifier.size(46.dp).clip(androidx.compose.foundation.shape.CircleShape).background(bt.card)
                            .border(2.dp, bt.ink, androidx.compose.foundation.shape.CircleShape)
                            .clickable { attachOpen = true },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Filled.Add, contentDescription = Str.s(R.string.merhabasocials_058), tint = bt.ink, modifier = Modifier.size(22.dp)) }
                    DropdownMenu(expanded = attachOpen, onDismissRequest = { attachOpen = false }) {
                        DropdownMenuItem(text = { Text(Str.s(R.string.msocial_001)) }, onClick = { attachOpen = false; pickImage.launch("image/*") })
                        DropdownMenuItem(text = { Text(Str.s(R.string.merhabasocials_059)) }, onClick = { attachOpen = false; pickVideo.launch("video/*") })
                        DropdownMenuItem(text = { Text(Str.s(R.string.msocial_003)) }, onClick = { attachOpen = false; giftOpen = true })
                        HorizontalDivider()
                        // Auto-translation is on by default and remembered; the switch lives here so the
                        // header stays clean. The original always stays under the translation.
                        DropdownMenuItem(
                            text = { Text(Str.s(R.string.merhabasocials_060)) },
                            trailingIcon = { if (social.autoTranslate) Icon(Icons.Filled.Check, contentDescription = null, tint = bt.primary) },
                            onClick = { attachOpen = false; social.toggleAutoTranslate() },
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
                OutlinedTextField(
                    value = text, onValueChange = { text = it.take(500); if (it.isNotBlank()) social.notifyTyping(with.id) },
                    placeholder = { Text(Str.s(R.string.merhabasocials_061), fontSize = 14.sp, color = bt.ink.copy(alpha = 0.5f)) },
                    modifier = Modifier.weight(1f), maxLines = 3,
                    shape = RoundedCornerShape(24.dp),
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = bt.card, unfocusedContainerColor = bt.card,
                        focusedTextColor = bt.ink, unfocusedTextColor = bt.ink,
                        focusedBorderColor = bt.ink, unfocusedBorderColor = bt.ink.copy(alpha = 0.6f),
                        cursorColor = bt.ink,
                    ),
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier.size(50.dp).clip(androidx.compose.foundation.shape.CircleShape)
                        .background(if (text.isNotBlank()) bt.primary else bt.card)
                        .border(2.dp, bt.ink, androidx.compose.foundation.shape.CircleShape)
                        .clickable(enabled = text.isNotBlank()) { view2.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP); social.send(text); text = "" },
                    contentAlignment = Alignment.Center,
                ) { Icon(MIcons.Send, contentDescription = Str.s(R.string.callui_034), tint = if (text.isNotBlank()) bt.onPrimary else bt.ink.copy(alpha = 0.45f), modifier = Modifier.size(20.dp)) }
            }
        }
    }

    if (giftOpen) GiftDialog(onPick = { e -> giftOpen = false; social.sendGiftInChat(e) }, onDismiss = { giftOpen = false })
    if (mediaOpen) SharedMediaScreen(social, with, onClose = { mediaOpen = false })
    if (callsOpen) CallHistorySheet(social, with, onClose = { callsOpen = false })

    // A picked photo or video goes out at once: a caption is optional, so nothing asks for one.
    LaunchedEffect(pending) {
        val pm = pending ?: return@LaunchedEffect
        pending = null
        social.sendMedia(pm.bytes, "")
    }
    }
}

/** A photo in the conversation. */
@Composable
private fun PhotoBubble(photo: ImageBitmap?, failed: Boolean) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier.clip(shape).background(MerhabaInk.copy(alpha = 0.10f)).border(2.dp, MerhabaInk.copy(alpha = 0.35f), shape),
        contentAlignment = Alignment.Center,
    ) {
        when {
            photo != null -> {
                // The bitmap's own shape drives the bubble, so nothing is stretched.
                val ratio = if (photo.height > 0) photo.width.toFloat() / photo.height.toFloat() else 1f
                Image(photo, null, Modifier.width(220.dp).aspectRatio(ratio.coerceIn(0.6f, 1.9f)), contentScale = ContentScale.Crop)
            }
            failed -> Text(Str.s(R.string.msocial_019), fontSize = 13.sp, color = MerhabaInk.copy(alpha = 0.65f), modifier = Modifier.padding(16.dp))
            else -> CircularProgressIndicator(Modifier.padding(24.dp).size(26.dp), color = MerhabaPrimary)
        }
    }
}

/** A short video: tapping it opens the phone's player on the signed link. */
@Composable
private fun VideoBubble(m: MMessage, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier.width(220.dp).height(150.dp).clip(shape).background(MerhabaInk.copy(alpha = 0.14f))
            .border(2.dp, MerhabaInk.copy(alpha = 0.35f), shape).clickable { onOpen() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.PlayArrow, Str.s(R.string.merhabasocials_067), tint = MerhabaInk, modifier = Modifier.size(48.dp))
        Text(
            m.mediaSize?.let { sizeLabel(it) } ?: Str.s(R.string.msocial_002),
            fontSize = 11.sp, color = MerhabaInk.copy(alpha = 0.7f),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
        )
    }
}

/** A gift is a message of its own: the emoji carries it, and the price was taken off the sender's balance. */
@Composable
private fun GiftBubble(emoji: String, mine: Boolean) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clip(shape).background(if (mine) MerhabaPrimary else MerhabaCard)
            .border(2.dp, MerhabaInk, shape).padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
        Text(emoji, fontSize = 44.sp)
        Text(if (mine) Str.s(R.string.callui_035) else Str.s(R.string.callui_036), fontSize = 11.sp, color = MerhabaInk.copy(alpha = 0.75f))
    }
}

/**
 * Every photo and video exchanged with one person, newest first. Opened by tapping their picture in
 * the conversation header. The list is the server's, so a photo deleted for me is not in it.
 */
@Composable
fun SharedMediaScreen(social: MerhabaSocial, with: MPeer, onClose: () -> Unit) {
    val bt = Blat.t
    var openVideo by remember { mutableStateOf<String?>(null) }
    var openImage by remember { mutableStateOf<String?>(null) }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BlatShamiTheme {
            BlatCanvas(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().padding(16.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = Str.s(R.string.callui_012), tint = bt.ink) }
                        Column(Modifier.weight(1f)) {
                            Text(Str.s(R.string.merhabasocials_068), style = MaterialTheme.typography.titleMedium, color = bt.ink)
                            Text(with.displayName, fontSize = 12.sp, color = bt.muted)
                        }
                        Text("${social.sharedMedia.size}", fontSize = 13.sp, color = bt.muted)
                    }
                    Spacer(Modifier.height(10.dp))
                    when (val st = social.sharedMediaState) {
                        Load.Busy, Load.Idle -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = bt.primary)
                        }
                        is Load.Failed -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(st.message, color = bt.muted, fontSize = 14.sp)
                        }
                        Load.Ready -> if (social.sharedMedia.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(Str.s(R.string.merhabasocials_069), color = bt.muted, fontSize = 15.sp)
                            }
                        } else LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            gridItems(social.sharedMedia, key = { it.id }) { m ->
                                if (m.kind == "image") LaunchedEffect(m.id, m.url) { social.loadChatMedia(m.id, m.url) }
                                val img = social.images["m:${m.id}"]
                                Box(
                                    Modifier.aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(bt.card2)
                                        .clickable {
                                            if (m.kind == "video") openVideo = m.url else if (img != null) openImage = "m:${m.id}"
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (img != null) Image(img, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                    else if (m.kind == "video") Icon(Icons.Filled.PlayArrow, contentDescription = Str.s(R.string.msocial_002), tint = bt.ink, modifier = Modifier.size(28.dp))
                                    else CircularProgressIndicator(color = bt.primary, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    openVideo?.let { url -> InAppVideoDialog(url) { openVideo = null } }
    openImage?.let { key ->
        val img = social.images[key]
        if (img != null) androidx.compose.ui.window.Dialog(onDismissRequest = { openImage = null }) {
            Image(img, contentDescription = null, modifier = Modifier.fillMaxWidth(), contentScale = ContentScale.Fit)
        }
    }
}


/**
 * The calls between the two of us, newest first: direction, what happened, how long it lasted and
 * when. Opened from the conversation header, so the history sits where the conversation is.
 */
@Composable
fun CallHistorySheet(social: MerhabaSocial, with: MPeer, onClose: () -> Unit) {
    val bt = Blat.t
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BlatShamiTheme {
            BlatCanvas(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().padding(16.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = Str.s(R.string.word_back), tint = bt.ink) }
                        Column(Modifier.weight(1f)) {
                            Text(Str.s(R.string.callhistory_title), style = MaterialTheme.typography.titleMedium, color = bt.ink)
                            Text(with.displayName, fontSize = 12.sp, color = bt.muted)
                        }
                        Text("${social.callLog.size}", fontSize = 13.sp, color = bt.muted)
                    }
                    Spacer(Modifier.height(10.dp))
                    if (social.callLog.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(Str.s(R.string.callhistory_empty), color = bt.muted, fontSize = 15.sp)
                        }
                    } else LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(social.callLog, key = { it.id }) { c ->
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(bt.card2)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Filled.Call,
                                    contentDescription = null,
                                    tint = if (c.status == "completed") bt.primary else bt.muted,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(callDirectionText(c.mine), fontSize = 14.sp, color = bt.ink)
                                    Text(
                                        callStatusText(c.status) +
                                            if (c.durationSeconds > 0) " · " + callDurationText(c.durationSeconds) else "",
                                        fontSize = 12.sp, color = bt.muted,
                                    )
                                }
                                Text(fmtClock(c.at), fontSize = 11.sp, color = bt.muted)
                            }
                        }
                    }
                }
            }
        }
    }
}
