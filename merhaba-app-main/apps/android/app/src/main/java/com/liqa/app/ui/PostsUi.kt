package com.liqa.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liqa.app.Load
import com.liqa.app.Post

/** Posts: each photo with the person's picture, name, gender, age and country above it. */
@Composable
fun PostsContent(
    posts: List<Post>,
    state: Load,
    images: Map<String, ImageBitmap>,
    friendIds: Set<String>,
    onRefresh: () -> Unit,
    onNewPost: () -> Unit,
    onLike: (Post) -> Unit,
    onAddFriend: (Post) -> Unit,
    onMessage: (Post) -> Unit,
    onReport: (Post) -> Unit,
    onBlock: (Post) -> Unit,
    onDelete: (Post) -> Unit,
    onNeedImages: (Post) -> Unit,
    onComments: (Post) -> Unit = {},
) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("المنشورات", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = onRefresh) { Text("تحديث") }
            Button(onClick = onNewPost, shape = RoundedCornerShape(12.dp)) { Icon(Icons.Filled.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("صورة جديدة") }
        }
        StateBox(state, posts.isEmpty(), "لا توجد منشورات بعد. انشر أول صورة.", onRefresh) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                items(posts) { p ->
                    LaunchedEffect(p.id) { onNeedImages(p) }
                    PostCard(p, images["p:${p.id}"], images["u:${p.owner?.id}"], p.owner != null && p.owner.id in friendIds, onLike, onAddFriend, onMessage, onReport, onBlock, onDelete, onComments)
                }
            }
        }
    }
}

@Composable
fun PostCard(
    p: Post, photo: ImageBitmap?, avatar: ImageBitmap?, isFriend: Boolean,
    onLike: (Post) -> Unit, onAddFriend: (Post) -> Unit, onMessage: (Post) -> Unit, onReport: (Post) -> Unit, onBlock: (Post) -> Unit, onDelete: (Post) -> Unit, onComments: (Post) -> Unit = {},
    photoError: Boolean = false, onRetryPhoto: () -> Unit = {},
) {
    var menu by remember { mutableStateOf(false) }
    SectionCard {
        val o = p.owner
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(o?.displayName ?: "?", avatar, 42.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(o?.displayName ?: "مستخدم", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                if (o != null) Text(userLine(o), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!p.mine && o != null) {
                if (isFriend) TextButton(onClick = { onMessage(p) }) { Text("مراسلة") }
                else TextButton(onClick = { onAddFriend(p) }) { Text("إضافة صديق") }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "المزيد") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (p.mine) DropdownMenuItem(text = { Text("حذف المنشور") }, onClick = { menu = false; onDelete(p) })
                    else {
                        DropdownMenuItem(text = { Text("إبلاغ عن الصورة") }, onClick = { menu = false; onReport(p) })
                        DropdownMenuItem(text = { Text("حظر ${o?.displayName ?: "المستخدم"}") }, onClick = { menu = false; onBlock(p) })
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
            when {
                photo != null -> Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                // A photo that will never arrive must not spin forever: say so and offer a retry.
                photoError -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("تعذّر تحميل الصورة", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    TextButton(onClick = onRetryPhoto) { Text("إعادة المحاولة") }
                }
                else -> CircularProgressIndicator(Modifier.size(28.dp))
            }
        }
        if (p.caption.isNotBlank()) { Spacer(Modifier.height(8.dp)); Text(p.caption, fontSize = 15.sp) }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onLike(p) }) {
                Icon(if (p.likedByMe) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "إعجاب", tint = if (p.likedByMe) LiqaAccent else MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(4.dp)); Text("${p.likes}")
            }
            TextButton(onClick = { onComments(p) }) { Text("${p.comments} تعليق") }
        }
    }
}

@Composable
fun CommentsDialog(comments: List<com.liqa.app.Comment>, onSend: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("التعليقات") },
        text = {
            Column {
                Column(Modifier.heightIn(max = 260.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                    if (comments.isEmpty()) Text("لا تعليقات بعد.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    comments.forEach { c -> Text((c.author?.displayName ?: "مستخدم") + ": " + c.text, fontSize = 14.sp, modifier = Modifier.padding(vertical = 3.dp)) }
                }
                OutlinedTextField(value = text, onValueChange = { text = it.take(500) }, placeholder = { Text("اكتب تعليقاً") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(onClick = { onSend(text); text = "" }, enabled = text.isNotBlank()) { Text("إرسال") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } })
}
