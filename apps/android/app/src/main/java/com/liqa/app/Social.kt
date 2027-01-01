package com.liqa.app

import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import org.json.JSONObject
import java.util.concurrent.Executors

/** Arabic text for an API failure. Never shows raw exceptions. */
fun apiErrorText(e: Api.Err): String = when {
    e.status == -1 -> Str.s(R.string.social_001)
    e.status == 401 -> Str.s(R.string.social_002)
    e.error == "storage_unavailable" -> Str.s(R.string.social_003)
    e.error == "not_allowed" -> Str.s(R.string.social_004)
    e.error == "underage" -> Str.s(R.string.appviewmodel_031)
    e.error == "bad_birth_date" -> Str.s(R.string.appviewmodel_030)
    e.error == "birth_date_locked" -> Str.s(R.string.social_005)
    e.error == "bad_name" -> Str.s(R.string.social_006)
    e.error == "missing_required" -> Str.s(R.string.social_007)
    e.error == "unsupported_image" -> Str.s(R.string.social_008)
    e.error == "too_large" -> Str.s(R.string.social_009)
    e.error == "rate_limited" -> Str.s(R.string.social_010)
    e.error == "no_profile" -> Str.s(R.string.social_011)
    e.error == "not_friends" -> Str.s(R.string.social_012)
    // A blocked text says which rule caught it, in the person's own language.
    e.error == "content_blocked" -> when (e.reason) {
        "sexual" -> Str.s(R.string.blocked_sexual)
        "profanity" -> Str.s(R.string.blocked_profanity)
        "hate" -> Str.s(R.string.blocked_hate)
        "link" -> Str.s(R.string.blocked_link)
        "phone" -> Str.s(R.string.blocked_phone)
        "contact" -> Str.s(R.string.blocked_contact)
        else -> Str.s(R.string.blocked_generic)
    }
    else -> Str.s(R.string.social_013)
}

sealed class Load { object Idle : Load(); object Busy : Load(); data class Failed(val message: String) : Load(); object Ready : Load() }

/** UI state + background work for profile, posts, friends, chats and notifications. */
class SocialController(
    private val api: () -> ApiClient?,
    private val runOnMain: (() -> Unit) -> Unit,
    /**
     * Merhaba mode has no legacy client at all. There a missing client is normal, so this controller
     * must stay silent: it may never put a message on screen for a server it does not talk to.
     */
    private val quietWithoutClient: Boolean = false,
) {
    private val exec = Executors.newFixedThreadPool(2)

    var me by mutableStateOf<MyProfile?>(null); private set
    var meState by mutableStateOf<Load>(Load.Idle); private set
    var posts by mutableStateOf<List<Post>>(emptyList()); private set
    var postsState by mutableStateOf<Load>(Load.Idle); private set
    var friends by mutableStateOf(FriendLists(emptyList(), emptyList(), emptyList())); private set
    var chats by mutableStateOf<List<ChatSummary>>(emptyList()); private set
    var messagesState by mutableStateOf<Load>(Load.Idle); private set
    var notices by mutableStateOf(Notices(emptyList(), emptyList())); private set
    var noticesState by mutableStateOf<Load>(Load.Idle); private set
    var thread by mutableStateOf<List<ChatMessage>>(emptyList()); private set
    var threadWith by mutableStateOf<PublicUser?>(null); private set
    var toast by mutableStateOf<String?>(null)
    val images = mutableStateMapOf<String, ImageBitmap>()

    var commentsFor by mutableStateOf<Post?>(null); private set
    var comments by mutableStateOf<List<Comment>>(emptyList()); private set
    fun openComments(p: Post) { commentsFor = p; comments = emptyList(); reloadComments() }
    fun closeComments() { commentsFor = null; comments = emptyList() }
    private fun reloadComments() {
        val p = commentsFor ?: return
        bg({ it.comments(p.id) }) { r -> handle(r, { if (commentsFor?.id == p.id) comments = it }) }
    }
    fun addComment(text: String) {
        val p = commentsFor ?: return
        if (text.isBlank()) return
        bg({ it.addComment(p.id, text.trim()) }) { r -> handle(r, { posts = posts.map { x -> if (x.id == p.id) x.copy(comments = x.comments + 1) else x }; reloadComments() }) }
    }

    val unread get() = notices.items.count { !it.read }

    private fun <T> bg(work: (ApiClient) -> T, done: (T) -> Unit) {
        val c = api()
        // No legacy client: in Merhaba mode there is nothing to talk to, so say nothing at all.
        if (c == null) { if (!quietWithoutClient) runOnMain { toast = null }; return }
        exec.execute { val r = work(c); runOnMain { done(r) } }
    }

    private fun <T> handle(r: Api<T>, onOk: (T) -> Unit, onErr: (String) -> Unit = { toast = it }) {
        when (r) { is Api.Ok -> onOk(r.value); is Api.Err -> onErr(apiErrorText(r)) }
    }

    fun loadMe(onDone: (Boolean) -> Unit = {}) {
        meState = Load.Busy
        bg({ it.getMe() }) { r ->
            when (r) {
                is Api.Ok -> { me = r.value; meState = Load.Ready; onDone(true) }
                is Api.Err -> { meState = if (r.status == 404) Load.Idle else Load.Failed(apiErrorText(r)); onDone(false) }
            }
        }
    }

    fun saveMe(fields: JSONObject, onResult: (String?) -> Unit) {
        bg({ it.saveMe(fields) }) { r ->
            when (r) {
                is Api.Ok -> { me = r.value; meState = Load.Ready; onResult(null) }
                is Api.Err -> onResult(apiErrorText(r))
            }
        }
    }

    fun deleteMyData(onDone: (Boolean) -> Unit) = bg({ it.deleteMe() }) { r ->
        handle(r, { me = null; posts = emptyList(); chats = emptyList(); friends = FriendLists(emptyList(), emptyList(), emptyList()); images.clear(); onDone(true) }, { toast = it; onDone(false) })
    }

    fun uploadAvatar(bytes: ByteArray) = bg({ it.putAvatar(bytes) }) { r ->
        handle(r, { v -> me = me?.copy(avatarVersion = v); images.remove("me"); loadAvatar(null) })
    }

    fun refreshPosts() {
        postsState = Load.Busy
        bg({ it.feed() }) { r -> handle(r, { posts = it; postsState = Load.Ready }, { postsState = Load.Failed(it) }) }
    }

    fun publish(bytes: ByteArray, caption: String, onDone: (Boolean) -> Unit) = bg({ it.createPost(bytes, caption) }) { r ->
        handle(r, { toast = Str.s(R.string.msocial_010); refreshPosts(); onDone(true) }, { toast = it; onDone(false) })
    }

    fun toggleLike(p: Post) = bg({ it.like(p.id, !p.likedByMe) }) { r ->
        handle(r, { n -> posts = posts.map { if (it.id == p.id) it.copy(likes = n, likedByMe = !p.likedByMe) else it } })
    }

    fun deletePost(p: Post) = bg({ it.deletePost(p.id) }) { r -> handle(r, { posts = posts.filter { x -> x.id != p.id } }) }

    fun reportPost(p: Post, reason: String) = bg({ it.reportPost(p.id, reason) }) { r ->
        handle(r, { toast = Str.s(R.string.msocial_011) })
    }

    fun block(userId: String) = bg({ it.block(userId) }) { r ->
        handle(r, { toast = Str.s(R.string.msocial_013); refreshPosts(); refreshMessages() })
    }

    fun addFriend(userId: String) = bg({ it.requestFriend(userId) }) { r ->
        handle(r, { s -> toast = if (s == "accepted") Str.s(R.string.appviewmodel_017) else Str.s(R.string.appviewmodel_041); refreshMessages() })
    }

    fun acceptFriend(userId: String) = bg({ it.acceptFriend(userId) }) { r -> handle(r, { toast = Str.s(R.string.appviewmodel_017); refreshMessages() }) }
    fun removeFriend(userId: String) = bg({ it.removeFriend(userId) }) { r -> handle(r, { refreshMessages() }) }

    fun refreshMessages() {
        messagesState = Load.Busy
        bg({ val f = it.friends(); val c = it.chats(); f to c }) { (f, c) ->
            if (f is Api.Ok && c is Api.Ok) { friends = f.value; chats = c.value; messagesState = Load.Ready }
            else messagesState = Load.Failed(apiErrorText((f as? Api.Err) ?: (c as Api.Err)))
        }
    }

    fun openThread(u: PublicUser) { threadWith = u; thread = emptyList(); refreshThread() }
    fun closeThread() { threadWith = null; thread = emptyList() }
    fun refreshThread() {
        val u = threadWith ?: return
        bg({ it.thread(u.id) }) { r -> handle(r, { if (threadWith?.id == u.id) thread = it }) }
    }
    fun send(text: String) {
        val u = threadWith ?: return
        if (text.isBlank()) return
        bg({ it.send(u.id, text.trim()) }) { r -> handle(r, { refreshThread(); refreshMessages() }) }
    }

    fun refreshNotices() {
        noticesState = Load.Busy
        bg({ it.notices() }) { r -> handle(r, { notices = it; noticesState = Load.Ready }, { noticesState = Load.Failed(it) }) }
    }
    fun markNoticesRead() = bg({ it.markNoticesRead() }) { r -> handle(r, { notices = notices.copy(items = notices.items.map { n -> n.copy(read = true) }) }) }

    /** Fetch an image once (key: "me", "u:<id>", "p:<postId>") and cache the decoded bitmap. */
    fun loadAvatar(userId: String?) = loadImage(if (userId == null) "me" else "u:$userId") { it.avatarBytes(userId) }
    fun loadPhoto(postId: String) = loadImage("p:$postId") { it.postPhoto(postId) }
    private fun loadImage(key: String, fetch: (ApiClient) -> ByteArray?) {
        if (images.containsKey(key)) return
        bg({ fetch(it)?.let { b -> BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap() } }) { img -> if (img != null) images[key] = img }
    }

    fun clearAll() { me = null; posts = emptyList(); chats = emptyList(); notices = Notices(emptyList(), emptyList()); images.clear(); meState = Load.Idle }
}
