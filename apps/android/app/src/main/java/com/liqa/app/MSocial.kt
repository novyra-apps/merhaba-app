package com.liqa.app

import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.util.concurrent.Executors

/**
 * State and background work for the Merhaba posts feed and friend messaging.
 * All server calls run on a small executor; state is Compose-observable and
 * only mutated on the main thread via [runOnMain].
 */
class MerhabaSocial(
    private val api: () -> MerhabaApi?,
    private val runOnMain: (() -> Unit) -> Unit,
) {
    private val exec = Executors.newFixedThreadPool(2)

    var posts by mutableStateOf<List<MPost>>(emptyList()); private set
    var postsState by mutableStateOf<Load>(Load.Idle); private set
    var chats by mutableStateOf<List<MChat>>(emptyList()); private set
    var chatsState by mutableStateOf<Load>(Load.Idle); private set
    var thread by mutableStateOf<List<MMessage>>(emptyList()); private set
    var threadWith by mutableStateOf<MPeer?>(null); private set
    var commentsFor by mutableStateOf<MPost?>(null); private set
    var comments by mutableStateOf<List<MComment>>(emptyList()); private set
    var toast by mutableStateOf<String?>(null)
    /** Decoded images, keyed "p:<postId>" for post photos and "u:<userId>" for avatars. */
    val images = mutableStateMapOf<String, ImageBitmap>()

    private fun <T> bg(work: (MerhabaApi) -> T, done: (T) -> Unit) {
        val c = api()
        if (c == null) { runOnMain { toast = "الخادم غير مُعدّ." }; return }
        exec.execute { val r = work(c); runOnMain { done(r) } }
    }

    private fun <T> handle(r: Api<T>, onOk: (T) -> Unit, onErr: (String) -> Unit = { toast = it }) {
        when (r) { is Api.Ok -> onOk(r.value); is Api.Err -> onErr(apiErrorText(r)) }
    }

    // ---- posts
    fun refreshPosts() {
        postsState = Load.Busy
        bg({ it.feed() }) { r -> handle(r, { posts = it; postsState = Load.Ready }, { postsState = Load.Failed(it) }) }
    }

    fun publish(image: ByteArray, caption: String, onDone: (Boolean) -> Unit) = bg({ it.createPost(image, caption.trim()) }) { r ->
        handle(r, { toast = "تم النشر."; refreshPosts(); onDone(true) }, { toast = it; onDone(false) })
    }

    fun toggleLike(p: MPost) = bg({ it.likePost(p.id, !p.likedByMe) }) { r ->
        handle(r, { n -> posts = posts.map { if (it.id == p.id) it.copy(likes = n, likedByMe = !p.likedByMe) else it } })
    }

    fun deletePost(p: MPost) = bg({ it.deletePost(p.id) }) { r -> handle(r, { posts = posts.filter { x -> x.id != p.id } }) }

    fun reportPost(p: MPost) = bg({ it.reportPost(p.id, "user_report") }) { r ->
        handle(r, { toast = "سُجّل البلاغ. بعد ثلاثة بلاغات من أشخاص مختلفين تُخفى الصورة تلقائياً." })
    }

    fun block(userId: String) = bg({ it.block(userId) }) { r ->
        handle(r, { toast = "تم الحظر."; refreshPosts(); refreshChats() })
    }

    fun openComments(p: MPost) { commentsFor = p; comments = emptyList(); reloadComments() }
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

    // ---- messaging
    fun refreshChats() {
        chatsState = Load.Busy
        bg({ it.chats() }) { r -> handle(r, { chats = it; chatsState = Load.Ready }, { chatsState = Load.Failed(it) }) }
    }

    fun openThread(u: MPeer) { threadWith = u; thread = emptyList(); refreshThread() }
    fun closeThread() { threadWith = null; thread = emptyList() }
    fun refreshThread() {
        val u = threadWith ?: return
        val after = thread.lastOrNull()?.id ?: 0
        bg({ it.thread(u.id, after) }) { r -> handle(r, { if (threadWith?.id == u.id && it.isNotEmpty()) thread = thread + it }) }
    }
    fun send(text: String) {
        val u = threadWith ?: return
        if (text.isBlank()) return
        bg({ it.sendMessage(u.id, text.trim()) }) { r -> handle(r, { refreshThread(); refreshChats() }) }
    }

    // ---- images
    fun loadPostPhoto(postId: String) = loadImage("p:$postId") { it.postPhoto(postId) }
    /** Avatars are Google photo URLs: only the Google CDN is fetched (see loadGooglePhoto). */
    fun loadAvatar(userId: String, url: String?) {
        val key = "u:$userId"
        if (url == null || images.containsKey(key)) return
        exec.execute { val img = loadGooglePhoto(url); runOnMain { if (img != null) images[key] = img } }
    }

    private fun loadImage(key: String, fetch: (MerhabaApi) -> ByteArray?) {
        if (images.containsKey(key)) return
        bg({ fetch(it)?.let { b -> BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap() } }) { img -> if (img != null) images[key] = img }
    }

    fun clearAll() {
        posts = emptyList(); chats = emptyList(); thread = emptyList(); threadWith = null
        commentsFor = null; comments = emptyList(); images.clear(); postsState = Load.Idle; chatsState = Load.Idle
    }
}
