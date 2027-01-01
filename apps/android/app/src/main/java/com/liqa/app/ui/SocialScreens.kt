package com.liqa.app.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.ContextCompat
import com.liqa.app.*
import java.util.Locale
import com.liqa.app.Str
import com.liqa.app.R

/** Decode a picked image, sampled down so a 48 MP photo cannot exhaust memory. */
fun decodeUri(context: Context, uri: Uri, maxSide: Int = 2048): Bitmap? = try {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
} catch (e: Exception) { null }

@Composable
fun ProfileSetupScreen(vm: AppViewModel) {
    // Country and language start as an estimate from the phone's regional settings (not location).
    val inf = remember { LocaleInference.infer(Locale.getDefault()) }
    val s = vm.store
    ProfileForm(
        title = Str.s(R.string.socialscreens_001),
        subtitle = Str.s(R.string.socialscreens_002),
        initialName = s.displayName, initialBirth = s.birthDate, birthLocked = false, initialGender = s.gender, initialInterests = s.interests,
        initialCountry = s.country.ifBlank { inf.country }, initialCountrySource = if (s.country.isBlank()) "auto" else s.countrySource,
        initialLanguage = s.language.ifBlank { inf.language }, initialLanguageSource = if (s.language.isBlank()) "auto" else s.languageSource,
        error = vm.profileError, saving = vm.profileSaving, submitLabel = Str.s(R.string.merhabaonboard_052),
        onSubmit = { n, b, g, i, c, cs, l, ls -> vm.completeProfile(n, b, g, i, c, cs, l, ls) },
    )
}

@Composable
fun HomeScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val social = vm.social
    var showFilters by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants[Manifest.permission.CAMERA] == true && grants[Manifest.permission.RECORD_AUDIO] == true) vm.startSearch()
    }
    fun hasPermissions() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    LaunchedEffect(Unit) { social.refreshNotices(); if (social.me == null) social.loadMe { p -> social.loadAvatar(null) } else social.loadAvatar(null) }
    social.toast?.let { t -> LaunchedEffect(t) { android.widget.Toast.makeText(context, t, android.widget.Toast.LENGTH_LONG).show(); social.toast = null } }

    ShellScaffold(
        displayName = social.me?.displayName ?: vm.store.displayName,
        avatar = social.images["me"], coins = vm.coins, unread = social.unread, filterCount = vm.matchFilters.activeCount,
        tab = vm.tab, onTab = { vm.openTab(it) },
        onProfile = { vm.navigate(Screen.Profile) }, onCoins = { vm.navigate(Screen.Coins) },
        onNotifications = { social.refreshNotices(); vm.navigate(Screen.Notifications) },
        onPhotoFilters = { vm.navigate(Screen.PhotoFilters) },
        onFilters = { showFilters = true },
    ) {
        when (vm.tab) {
            Tab.Matching -> MatchingContent(
                filters = vm.matchFilters, conn = vm.conn, statusMessage = vm.statusMessage,
                onStart = { if (hasPermissions()) vm.startSearch() else permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)) },
                onRetry = { vm.dismissFailure(); vm.startSearch() },
                onDismissNotice = { vm.dismissFailure(); vm.statusMessage = null },
            )
            Tab.Posts -> {
                val pickPhoto = { vm.navigate(Screen.PhotoFilters) }
                var reportTarget by remember { mutableStateOf<Post?>(null) }
                var blockTarget by remember { mutableStateOf<Post?>(null) }
                PostsContent(
                    posts = social.posts, state = social.postsState, images = social.images,
                    friendIds = social.friends.friends.map { it.id }.toSet(),
                    onRefresh = { social.refreshPosts(); social.refreshMessages() }, onNewPost = pickPhoto, onLike = { social.toggleLike(it) },
                    onAddFriend = { it.owner?.let { o -> social.addFriend(o.id) } },
                    onMessage = { p -> p.owner?.let { o -> social.openThread(o); vm.navigate(Screen.Thread) } },
                    onReport = { reportTarget = it }, onBlock = { blockTarget = it }, onDelete = { social.deletePost(it) },
                    onNeedImages = { p -> social.loadPhoto(p.id); p.owner?.let { social.loadAvatar(it.id) } },
                    onComments = { social.openComments(it) },
                )
                reportTarget?.let { p -> AlertDialog(onDismissRequest = { reportTarget = null }, title = { Text(Str.s(R.string.merhabasocials_018)) },
                    text = { Text(Str.s(R.string.merhabasocials_019)) },
                    confirmButton = { TextButton(onClick = { social.reportPost(p, "user_report"); reportTarget = null }) { Text(Str.s(R.string.callui_018)) } },
                    dismissButton = { TextButton(onClick = { reportTarget = null }) { Text(Str.s(R.string.callui_050)) } }) }
                blockTarget?.let { p -> AlertDialog(onDismissRequest = { blockTarget = null }, title = { Text(Str.f(R.string.fmt_block_ask, p.owner?.displayName ?: Str.s(R.string.fmt_user_word))) },
                    text = { Text(Str.s(R.string.merhabasocials_020)) },
                    confirmButton = { TextButton(onClick = { p.owner?.let { social.block(it.id) }; blockTarget = null }) { Text(Str.s(R.string.callui_046)) } },
                    dismissButton = { TextButton(onClick = { blockTarget = null }) { Text(Str.s(R.string.callui_050)) } }) }
                if (social.commentsFor != null) CommentsDialog(social.comments, { social.addComment(it) }, { social.closeComments() })
            }
            Tab.Messages -> MessagesContent(
                chats = social.chats, friends = social.friends, state = social.messagesState, images = social.images,
                onRefresh = { social.refreshMessages() },
                onOpen = { social.openThread(it); vm.navigate(Screen.Thread) },
                onAccept = { social.acceptFriend(it.id) }, onRemove = { social.removeFriend(it.id) },
                onNeedAvatar = { social.loadAvatar(it) },
            )
        }
    }
    if (showFilters) MatchFiltersDialog(vm.matchFilters, social.me?.country ?: vm.store.country.ifBlank { null }, { vm.updateFilters(it) }, { showFilters = false })
}

@Composable
fun ProfileScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val social = vm.social
    var editing by remember { mutableStateOf(false) }
    BackHandler { if (editing) editing = false else vm.navigate(Screen.Home) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) decodeUri(context, uri)?.let { social.uploadAvatar(PhotoPipeline.process(it, PhotoFilter.None)) }
    }
    LaunchedEffect(Unit) { if (social.me == null) social.loadMe() }
    val me = social.me
    if (editing && me != null) {
        ProfileForm(
            title = Str.s(R.string.merhabamyprofi_007), subtitle = "", initialName = me.displayName, initialBirth = me.birthDate, birthLocked = true, initialGender = me.gender,
            initialInterests = me.interests, initialCountry = me.country, initialCountrySource = me.countrySource,
            initialLanguage = me.language, initialLanguageSource = me.languageSource,
            error = vm.profileError, saving = vm.profileSaving, submitLabel = Str.s(R.string.merhabaauthui_027),
            onSubmit = { n, b, g, i, c, cs, l, ls -> vm.completeProfile(n, b, g, i, c, cs, l, ls); editing = false },
        )
    } else ProfileView(me, social.images["me"], vm.store.displayName, { vm.navigate(Screen.Home) }, { pick.launch("image/*") }, { editing = true }, { vm.navigate(Screen.Settings) },
        { social.deleteMyData { ok -> if (ok) vm.signOut() } })
}

@Composable
fun CoinsScreen(vm: AppViewModel) { BackHandler { vm.navigate(Screen.Home) }; CoinsView(vm.coins) { vm.navigate(Screen.Home) } }

@Composable
fun NotificationsScreen(vm: AppViewModel) {
    BackHandler { vm.navigate(Screen.Home) }
    val s = vm.social
    LaunchedEffect(s.notices) { if (s.unread > 0) s.markNoticesRead() }
    NotificationsView(s.notices, s.noticesState, s.images, { vm.navigate(Screen.Home) }, { s.refreshNotices() }, { s.loadAvatar(it) })
}

@Composable
fun ThreadScreen(vm: AppViewModel) {
    val s = vm.social
    val u = s.threadWith
    BackHandler { s.closeThread(); vm.navigate(Screen.Home) }
    if (u == null) { vm.navigate(Screen.Home); return }
    ThreadContent(u, s.thread, { s.closeThread(); vm.navigate(Screen.Home) }, { s.send(it) }, { s.refreshThread() })
}

/** "Photo filters": pick a photo, choose a colour filter, publish to Posts. Filtering happens on the phone. */
@Composable
fun PhotoFilterScreen(vm: AppViewModel) {
    val context = LocalContext.current
    BackHandler { vm.navigate(Screen.Home) }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var filter by remember { mutableStateOf(PhotoFilter.None) }
    var caption by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) bitmap = decodeUri(context, uri) }
    PhotoFilterView(
        preview = bitmap, filter = filter, caption = caption, busy = busy,
        onBack = { vm.navigate(Screen.Home) }, onPick = { pick.launch("image/*") }, onFilter = { filter = it }, onCaption = { caption = it.take(200) },
        onPublish = {
            val b = bitmap ?: return@PhotoFilterView
            busy = true
            vm.social.publish(PhotoPipeline.process(b, filter), caption.trim()) { ok -> busy = false; if (ok) { vm.tab = Tab.Posts; vm.navigate(Screen.Home) } }
        },
    )
}

@Composable
fun PhotoFilterView(
    preview: Bitmap?, filter: PhotoFilter, caption: String, busy: Boolean,
    onBack: () -> Unit, onPick: () -> Unit, onFilter: (PhotoFilter) -> Unit, onCaption: (String) -> Unit, onPublish: () -> Unit,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        ScreenTitle(Str.s(R.string.merhabasocials_009), onBack)
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.fillMaxWidth().aspectRatio(1f).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp)), contentAlignment = androidx.compose.ui.Alignment.Center) {
                if (preview != null) Image(preview.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                    colorFilter = filter.matrix?.let { ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(it)) })
                else Text(Str.s(R.string.socialscreens_003), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedButton(onClick = onPick, modifier = Modifier.fillMaxWidth()) { Text(if (preview == null) Str.s(R.string.socialscreens_004) else Str.s(R.string.profileui_009)) }
            Text(Str.s(R.string.socialscreens_005), fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PhotoFilter.values().forEach { f -> FilterChip(selected = filter == f, onClick = { onFilter(f) }, label = { Text(f.label, fontSize = 12.sp) }) }
            }
            OutlinedTextField(value = caption, onValueChange = onCaption, label = { Text(Str.s(R.string.socialscreens_006)) }, modifier = Modifier.fillMaxWidth())
            Text(Str.s(R.string.socialscreens_007), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = onPublish, enabled = preview != null && !busy, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp)) { Text(if (busy) Str.s(R.string.socialscreens_008) else Str.s(R.string.socialscreens_009)) }
        }
    }
}
