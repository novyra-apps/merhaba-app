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
 * Merge a poll result into the conversation. The same message id never appears twice, and the list
 * stays ordered by id: two polls in flight used to fetch the same window and append it twice, which
 * is the message that showed up two times right after sending it.
 */
internal fun mergeThread(existing: List<MMessage>, incoming: List<MMessage>): List<MMessage> {
    if (incoming.isEmpty()) return existing
    val seen = existing.mapTo(HashSet()) { it.id }
    val fresh = incoming.filter { seen.add(it.id) }
    if (fresh.isEmpty()) return existing
    return (existing + fresh).sortedBy { it.id }
}

/**
 * Whether a message should be translated: not my own, has text, and neither already translated nor in
 * flight. Pure, so it is unit-tested without a device.
 */
internal fun shouldTranslate(m: MMessage, translated: Set<Long>, inFlight: Set<Long>): Boolean =
    !m.mine && m.kind == "text" && m.text.isNotBlank() && m.id !in translated && m.id !in inFlight

/**
 * The words for one call in the history: direction, then what happened. Pure apart from the string
 * table, so the mapping is unit-tested.
 */
internal fun callDirectionText(mine: Boolean): String =
    Str.s(if (mine) R.string.callhistory_outgoing else R.string.callhistory_incoming)

internal fun callStatusText(status: String): String = when (status) {
    "completed" -> Str.s(R.string.callhistory_completed)
    "declined" -> Str.s(R.string.callhistory_declined)
    "cancelled" -> Str.s(R.string.callhistory_cancelled)
    else -> Str.s(R.string.callhistory_missed)
}

/** 65 -> "1:05", 8 -> "0:08". Pure. */
internal fun callDurationText(seconds: Int): String {
    val s = if (seconds < 0) 0 else seconds
    // Latin digits, like every other number in the app, whatever the phone language is.
    return String.format(java.util.Locale.US, "%d:%02d", s / 60, s % 60)
}

/** The chat list line: the text itself, or the kind of a message that carries no text. Pure, so it is unit-tested. */
internal fun chatPreview(last: String, kind: String): String = when {
    last.isNotBlank() -> last
    kind == "image" -> Str.s(R.string.msocial_001)
    kind == "video" -> Str.s(R.string.msocial_002)
    kind == "gift" -> Str.s(R.string.msocial_003)
    else -> Str.s(R.string.msocial_004)
}

/**
 * State and background work for the Merhaba posts feed and friend messaging.
 * All server calls run on a small executor; state is Compose-observable and
 * only mutated on the main thread via [runOnMain].
 */
class MerhabaSocial(
    private val api: () -> MerhabaApi?,
    private val runOnMain: (() -> Unit) -> Unit,
    private val appCtx: android.content.Context? = null,
) {
    private val exec = Executors.newFixedThreadPool(2)
    /** Images get their own pool: a slow chat poll must never leave a photo spinning forever. */
    private val imgExec = Executors.newFixedThreadPool(2)

    companion object {
        /** Roughly a phone screen wide; enough to look sharp in the feed. */
        internal const val TARGET_PX = 1080
        /** Decoded images kept in memory at once (photos + avatars). */
        internal const val MAX_IMAGES = 10
    }

    var posts by mutableStateOf<List<MPost>>(emptyList()); private set
    var postsState by mutableStateOf<Load>(Load.Idle); private set
    var chats by mutableStateOf<List<MChat>>(emptyList()); private set
    /** Everything unread across conversations: the number on the messages icon. */
    val chatsUnread: Int get() = chats.sumOf { it.unread }
    var chatsState by mutableStateOf<Load>(Load.Idle); private set
    var thread by mutableStateOf<List<MMessage>>(emptyList()); private set
    /** Translated text per message id, in memory only: nothing is written to disk. */
    val translations = mutableStateMapOf<Long, String>()
    /** Messages being translated right now, so the button can say so instead of looking dead. */
    val translating = mutableStateMapOf<Long, Boolean>()
    /** Translate incoming messages of the open conversation as they arrive. On by default, and remembered. */
    var autoTranslate by mutableStateOf(appCtx?.let { LocalStore(it).autoTranslate } ?: true); private set

    /** Turns auto-translation on or off, remembers the choice, and catches up on what is already there. */
    fun toggleAutoTranslate() {
        autoTranslate = !autoTranslate
        appCtx?.let { LocalStore(it).autoTranslate = autoTranslate }
        if (autoTranslate) thread.filter { !it.mine }.forEach { translateMessage(it) }
    }

    // ---- shared media (every photo and video exchanged with the open conversation)
    var sharedMedia by mutableStateOf<List<MChatMedia>>(emptyList()); private set
    var sharedMediaState by mutableStateOf<Load>(Load.Idle); private set

    // ---- the cafe: thirty people to add, a fresh shelf every half hour
    var cafe by mutableStateOf<MCafe?>(null); private set
    var cafeState by mutableStateOf<Load>(Load.Idle); private set

    /** Reads the shelf the server is showing right now. Safe to call again: a load in flight wins. */
    fun loadCafe() {
        if (cafeState == Load.Busy) return
        cafeState = Load.Busy
        bg({ it.cafe() }) { r ->
            when (r) {
                is Api.Ok -> {
                    cafe = r.value; cafeState = Load.Ready
                    r.value.people.forEach { p -> if (p.profileImage != null && images["u:" + p.id] == null) loadAvatar(p.id, p.profileImage) }
                }
                is Api.Err -> cafeState = Load.Failed(apiErrorText(r))
            }
        }
    }

    // ---- coffee: an offer to talk. Incoming ones wait for an answer, outgoing ones say «انبعتت».
    var coffees by mutableStateOf<MCoffees?>(null); private set
    val coffeeIncoming get() = coffees?.incoming.orEmpty()

    fun loadCoffees() {
        bg({ it.coffees() }) { r ->
            when (r) {
                is Api.Ok -> {
                    coffees = r.value
                    r.value.incoming.forEach { c -> val img = c.peer.profileImage; if (img != null && images["u:" + c.peer.id] == null) loadAvatar(c.peer.id, img) }
                }
                is Api.Err -> Diag.event("coffee_load_fail:" + apiErrorText(r).take(40))
            }
        }
    }

    /** Sends a coffee. [done] gets the status the server answered with, or null if it failed. */
    fun sendCoffee(id: String, done: (String?) -> Unit) {
        bg({ it.sendCoffee(id) }) { r ->
            when (r) {
                is Api.Ok -> { done(r.value); loadCoffees() }
                is Api.Err -> { Diag.event("coffee_send_fail:" + apiErrorText(r).take(40)); done(null) }
            }
        }
    }

    /** Accepting opens the conversation; declining closes the coffee and opens nothing. */
    fun answerCoffee(id: String, accept: Boolean, done: (Boolean) -> Unit) {
        bg({ if (accept) it.acceptCoffee(id) else it.declineCoffee(id) }) { r ->
            if (r is Api.Ok) {
                coffees = coffees?.let { c -> MCoffees(c.incoming.filter { x -> x.id != id }, c.outgoing) }
                done(true)
            } else { Diag.event("coffee_answer_fail"); done(false) }
        }
    }

    // ---- call history for the open conversation
    var callLog by mutableStateOf<List<MCallLog>>(emptyList()); private set

    /** Reads the calls exchanged with the open conversation, newest first. */
    fun loadCallLog() {
        val u = threadWith ?: return
        bg({ it.chatCalls(u.id) }) { r -> handle(r, { callLog = it }, { Diag.event("call_log_fail:" + it.take(40)) }) }
    }

    /** Reads the media list for the open conversation, newest first. */
    fun loadSharedMedia() {
        val u = threadWith ?: return
        sharedMediaState = Load.Busy
        Diag.event("shared_media_open")
        bg({ it.chatMedia(u.id) }) { r ->
            handle(r, { sharedMedia = it; sharedMediaState = Load.Ready }, { sharedMediaState = Load.Failed(it) })
        }
    }

    /** The language the app is set to: the target of every translation. */
    val myLanguage: String
        get() = appCtx?.let { LocalStore(it).language.ifBlank { java.util.Locale.getDefault().language } }
            ?: java.util.Locale.getDefault().language

    /** Whether this message can be translated at all, so the screen never shows a button that does nothing. */
    fun canTranslate(m: MMessage): Boolean =
        !m.mine && m.kind == "text" && Translate.needsTranslation(m.text, myLanguage)

    /** Translates one incoming message. The original always stays on screen. */
    fun translateMessage(m: MMessage) {
        val ctx = appCtx ?: return
        if (!canTranslate(m) || !shouldTranslate(m, translations.keys, translating.keys)) return
        val to = myLanguage
        translating[m.id] = true
        Translate.translate(ctx, m.text, threadWith?.language, to) { out, fail ->
            // Always clear the in-flight mark: a failed attempt must leave the button tappable again.
            translating.remove(m.id)
            when {
                out != null -> translations[m.id] = out
                fail == Translate.Fail.NO_WIFI ->
                    toast = Str.s(R.string.msocial_005)
                fail == Translate.Fail.DOWNLOAD_FAILED ->
                    toast = Str.s(R.string.msocial_006)
                fail == Translate.Fail.TRANSLATE_FAILED ->
                    toast = Str.s(R.string.msocial_007)
            }
        }
    }

    /** How far the other side has read this conversation (double tick), and whether they are in the app. */
    var peerLastReadId by mutableStateOf(0L); private set
    var peerOnline by mutableStateOf(false); private set
    var peerLastSeenAt by mutableStateOf<String?>(null); private set
    var threadWith by mutableStateOf<MPeer?>(null); private set
    var commentsFor by mutableStateOf<MPost?>(null); private set
    var comments by mutableStateOf<List<MComment>>(emptyList()); private set
    var toast by mutableStateOf<String?>(null)
    /** Decoded images, keyed "p:<postId>" for post photos and "u:<userId>" for avatars. */
    val images = mutableStateMapOf<String, ImageBitmap>()

    private fun <T> bg(work: (MerhabaApi) -> T, done: (T) -> Unit) {
        val c = api()
        if (c == null) { runOnMain { toast = Str.s(R.string.msocial_008) }; return }
        exec.execute {
            // An uncaught throw on this thread would kill the whole app; turn it into a toast + diagnostic.
            val r = try { work(c) } catch (t: Throwable) {
                Diag.send("event", "social_bg_throw:" + t.javaClass.simpleName + ":" + (t.message ?: "").take(120))
                runOnMain { toast = Str.s(R.string.msocial_009) }
                return@execute
            }
            runOnMain { done(r) }
        }
    }

    private fun <T> handle(r: Api<T>, onOk: (T) -> Unit, onErr: (String) -> Unit = { toast = it }) {
        when (r) { is Api.Ok -> onOk(r.value); is Api.Err -> onErr(apiErrorText(r)) }
    }

    // ---- posts
    /** Current posts filter: "" = every country, gender "any", local = my own country only. */
    var postsCountry by mutableStateOf("")
    var postsGender by mutableStateOf("any")
    var postsLocal by mutableStateOf(false)

    /** Applies a filter, remembers it and reloads the feed. */
    fun setPostsFilter(country: String = postsCountry, gender: String = postsGender, local: Boolean = postsLocal) {
        postsCountry = country; postsGender = gender; postsLocal = local
        appCtx?.let { c ->
            val st = LocalStore(c)
            st.postsCountry = country; st.postsGender = gender; st.postsLocal = local
        }
        refreshPosts()
    }

    /** Reads the remembered filter (once, at start) so the feed opens the way it was left. */
    fun restorePostsFilter() {
        val c = appCtx ?: return
        val st = LocalStore(c)
        postsCountry = st.postsCountry; postsGender = st.postsGender; postsLocal = st.postsLocal
    }

    fun refreshPosts() {
        postsState = Load.Busy
        bg({ it.feed(country = postsCountry, gender = postsGender, local = postsLocal) }) { r ->
            // A feed with two rows carrying the same id kills the list at measure time
            // ("Key ... was already used"), so the repository hands the UI a unique list.
            handle(r, { posts = it.distinctBy { p -> p.id }; postsState = Load.Ready }, { postsState = Load.Failed(it) })
        }
    }

    /** One key per publish attempt: a double tap or a retry after a timeout cannot create two posts. */
    fun publish(image: ByteArray, caption: String, onDone: (Boolean) -> Unit) {
        if (publishing) return
        publishing = true
        val key = java.util.UUID.randomUUID().toString()
        bg({ it.createPost(image, caption.trim(), key) }) { r ->
            publishing = false
            handle(r, { created ->
                // A held post is not in the feed yet, and saying "published" would be a lie.
                toast = if (created.pendingReview) Str.s(R.string.post_pending_review) else Str.s(R.string.msocial_010)
                // Drop any local copy of the same post before reloading, so the feed never shows it twice.
                posts = posts.filterNot { it.id == created.id }.ifEmpty { posts }
                refreshPosts(); onDone(true)
            }, { toast = it; onDone(false) })
        }
    }

    /** True while a publish is in flight, so the button can stay disabled. */
    var publishing by mutableStateOf(false); private set

    /** The signed-in user's own posts, shown as a grid on the profile. */
    var myPosts by mutableStateOf<List<MPost>>(emptyList()); private set

    fun loadMyPosts(userId: String) = bg({ it.userPosts(userId) }) { r ->
        handle(r, { list ->
            myPosts = list.distinctBy { p -> p.id }
            list.take(9).forEach { p -> if (p.photoUrl != null) loadPostPhoto(p.id, p.photoUrl) }
        }, { Diag.event("my_posts_fail:" + it.take(40)) })
    }

    /** My posts that are waiting for a moderator, so the profile can say what is happening to them. */
    var pendingPosts by mutableStateOf<List<MPendingPost>>(emptyList()); private set

    fun loadPendingPosts() = bg({ it.pendingPosts() }) { r ->
        handle(r, { pendingPosts = it }, { Diag.event("pending_fail:" + it.take(40)) })
    }

    fun toggleLike(p: MPost) = bg({ it.likePost(p.id, !p.likedByMe) }) { r ->
        handle(r, { n -> posts = posts.map { if (it.id == p.id) it.copy(likes = n, likedByMe = !p.likedByMe) else it } })
    }

    /** Owner switches a post between everyone and friends only. */
    fun setPostVisibility(p: MPost, visibility: String) {
        bg({ it.updatePost(p.id, visibility = visibility) }) { r ->
            handle(r, { posts = posts.map { x -> if (x.id == p.id) x.copy(visibility = visibility) else x } }, { toast = it })
        }
    }

    /** Owner opens or closes a post's comments. */
    fun setPostComments(p: MPost, enabled: Boolean) {
        bg({ it.updatePost(p.id, commentsEnabled = enabled) }) { r ->
            handle(r, { posts = posts.map { x -> if (x.id == p.id) x.copy(commentsEnabled = enabled) else x } }, { toast = it })
        }
    }

    fun deletePost(p: MPost) = bg({ it.deletePost(p.id) }) { r -> handle(r, { posts = posts.filter { x -> x.id != p.id } }) }

    fun reportPost(p: MPost) = bg({ it.reportPost(p.id, "user_report") }) { r ->
        handle(r, { toast = Str.s(R.string.msocial_011) })
    }

    /** The accounts this one has blocked, shown in Settings. */
    var blocked by mutableStateOf<List<MBlockedUser>>(emptyList())
        private set

    fun refreshBlocked() = bg({ it.blocked() }) { r -> handle(r, { blocked = it }, { }) }

    fun unblock(userId: String) = bg({ it.unblock(userId) }) { r ->
        handle(r, { blocked = blocked.filterNot { b -> b.id == userId }; toast = Str.s(R.string.msocial_012) }, { toast = it })
    }

    fun block(userId: String) = bg({ it.block(userId) }) { r ->
        handle(r, { toast = Str.s(R.string.msocial_013); refreshPosts(); refreshChats() })
    }

    // ---- another person's page
    /** One person's posts, kept apart from my own grid so the two pages never share a list. */
    var profilePosts by mutableStateOf<List<MPost>>(emptyList()); private set
    /** Whose grid [profilePosts] belongs to; null until the first answer, so the page can say "loading" not "empty". */
    var profilePostsFor by mutableStateOf<String?>(null); private set

    /** Loads a person's page: their public fields, the relationship, and their posts. */
    fun loadUser(id: String, done: (Api<MUserView>) -> Unit) = bg({ it.userView(id) }) { r -> done(r) }

    fun loadProfilePosts(userId: String) {
        profilePosts = emptyList(); profilePostsFor = null
        bg({ it.userPosts(userId) }) { r ->
            handle(r, { profilePosts = it.distinctBy { p -> p.id }; profilePostsFor = userId }, { profilePostsFor = userId })
        }
    }

    /** Friend request sent from a profile page; [done] gets the new status ("requested"/"accepted"/"friends"). */
    fun requestFriend(id: String, done: (String?) -> Unit) = bg({ it.requestFriend(id) }) { r ->
        when (r) { is Api.Ok -> done(r.value); is Api.Err -> { toast = apiErrorText(r); done(null) } }
    }

    /** Accepting a request that came from the other side, from their profile page. */
    fun acceptFriend(id: String, done: (String?) -> Unit) = bg({ it.acceptFriend(id) }) { r ->
        when (r) { is Api.Ok -> done(r.value); is Api.Err -> { toast = apiErrorText(r); done(null) } }
    }

    /** Reporting a person, from their page. */
    fun reportUser(id: String, category: String) = bg({ it.reportUser(id, category) }) { r ->
        handle(r, { toast = Str.s(R.string.msocial_014) })
    }

    // ---- privacy
    var privacy by mutableStateOf<MPrivacy?>(null); private set
    var privacyBusy by mutableStateOf(false); private set

    fun loadPrivacy() = bg({ it.privacy() }) { r -> handle(r, { privacy = it }, { toast = it }) }

    /** Saves one switch; the server answer is the truth, so a refused save reverts the control. */
    fun savePrivacy(fields: org.json.JSONObject) {
        privacyBusy = true
        bg({ it.savePrivacy(fields) }) { r ->
            privacyBusy = false
            when (r) {
                is Api.Ok -> privacy = r.value
                is Api.Err -> toast = apiErrorText(r)
            }
        }
    }

    /** The comment the composer is answering, if any. */
    var commentReplyTo by mutableStateOf<MComment?>(null); private set

    fun replyToComment(c: MComment) { commentReplyTo = c }

    fun cancelCommentReply() { commentReplyTo = null }

    /** Likes one comment and folds the answer into the open list, so the count moves at once. */
    fun likeComment(c: MComment) {
        val p = commentsFor ?: return
        comments = comments.map { if (it.id == c.id) it.copy(likedByMe = !it.likedByMe, likes = (it.likes + if (it.likedByMe) -1 else 1).coerceAtLeast(0)) else it }
        bg({ it.likeComment(p.id, c.id) }) { r ->
            handle(r, { (liked, n) -> comments = comments.map { if (it.id == c.id) it.copy(likedByMe = liked, likes = n) else it } },
                { toast = it; reloadComments() })
        }
    }

    fun openComments(p: MPost) { commentsFor = p; comments = emptyList(); commentReplyTo = null; reloadComments() }
    fun closeComments() { commentsFor = null; comments = emptyList() }
    private fun reloadComments() {
        val p = commentsFor ?: return
        bg({ it.comments(p.id) }) { r -> handle(r, { if (commentsFor?.id == p.id) comments = it }) }
    }
    fun addComment(text: String) {
        val p = commentsFor ?: return
        if (text.isBlank()) return
        val reply = commentReplyTo
        commentReplyTo = null
        bg({ it.addComment(p.id, text.trim(), reply?.id) }) { r -> handle(r, { posts = posts.map { x -> if (x.id == p.id) x.copy(comments = x.comments + 1) else x }; reloadComments() }) }
    }

    // ---- messaging
    fun refreshChats() {
        chatsState = Load.Busy
        Diag.event("chats_refresh")
        bg({ it.chats() }) { r -> handle(r, { chats = it; chatsState = Load.Ready; Diag.event("chats_ok:" + it.size) }, { chatsState = Load.Failed(it); Diag.event("chats_fail:" + it.take(60)) }) }
    }

    fun openThread(u: MPeer) {
        Diag.event("thread_open"); threadWith = u; thread = emptyList(); callLog = emptyList()
        translations.clear(); translating.clear()
        refreshThread()
    }
    /** Opening a conversation marks it read; the badge in the list clears on the next refresh. */
    private fun markRead(u: MPeer) {
        val last = thread.lastOrNull()?.id ?: return
        bg({ it.markChatRead(u.id, last) }) { r -> handle(r, { refreshChats() }, { Diag.event("read_fail:" + it.take(40)) }) }
    }
    /**
     * Deletes one message: for both sides it becomes a tombstone, for me it leaves my list. The server
     * is the record either way, so the thread is re-read after the answer lands.
     */
    fun deleteMessage(m: MMessage, forEveryone: Boolean) {
        val u = threadWith ?: return
        bg({ it.deleteMessage(u.id, m.id, forEveryone) }) { r ->
            handle(r, {
                thread = if (forEveryone)
                    thread.map { if (it.id == m.id) it.copy(text = "", kind = "deleted", gift = null, mediaUrl = null, mediaMime = null, mediaSize = null, deleted = true) else it }
                else thread.filterNot { it.id == m.id }
                translations.remove(m.id)
                refreshThread(force = true)
            }, { toast = Str.s(R.string.msocial_015) })
        }
    }

    fun closeThread() { threadWith = null; thread = emptyList(); callLog = emptyList(); peerLastReadId = 0; peerOnline = false; peerLastSeenAt = null }
    /** One poll at a time is enough: a burst of them all ask for the same window. */
    private var lastPollAt = 0L

    fun refreshThread(force: Boolean = false) {
        val u = threadWith ?: return
        val now = System.currentTimeMillis()
        if (!force && now - lastPollAt < 1_000) return
        lastPollAt = now
        val after = thread.lastOrNull()?.id ?: 0
        bg({ it.thread(u.id, after) }) { r ->
            handle(r, { got ->
                if (threadWith?.id != u.id) return@handle
                peerLastReadId = got.peerLastReadId
                peerOnline = got.peerOnline
                peerLastSeenAt = got.peerLastSeenAt
                thread = mergeThread(thread, got.messages)
                // Auto-translation covers what just arrived, not only what was on screen when it was turned on.
                if (autoTranslate) got.messages.filter { !it.mine }.forEach { translateMessage(it) }
                markRead(u)
            }, { Diag.event("thread_poll_fail:" + it.take(60)) })
        }
    }
    /**
     * Sends a message optimistically: it appears at once with a negative id, and is replaced by the
     * server's own copy when the answer lands. A send that fails takes the bubble away and says so,
     * so the thread never shows a message the other side did not get.
     */
    // ---- typing hint: a live signal, never stored
    /** When the other person last typed, as a clock reading. 0 means nobody is typing. */
    var peerTypingAt by mutableStateOf(0L); private set
    /** Wired by the view model: opens the live socket for a conversation, closes it, sends a hint. */
    var onThreadOpen: ((String) -> Unit)? = null
    var onThreadClose: (() -> Unit)? = null
    var onTypingSent: ((String) -> Unit)? = null

    fun peerTyping() { peerTypingAt = System.currentTimeMillis() }

    private var lastTypingSentAt = 0L

    /** Tells the other phone I am typing, at most once every three seconds. */
    fun notifyTyping(peerId: String) {
        val now = System.currentTimeMillis()
        if (now - lastTypingSentAt < 3_000) return
        lastTypingSentAt = now
        onTypingSent?.invoke(peerId)
    }

    /** True while the other person typed in the last four seconds. */
    fun peerIsTyping(now: Long = System.currentTimeMillis()): Boolean = peerTypingAt > 0 && now - peerTypingAt < 4_000

    /** The message the composer is answering, if any. Cleared on send or when the user cancels it. */
    var replyTarget by mutableStateOf<MMessage?>(null); private set

    fun startReply(m: MMessage) { replyTarget = m }

    fun cancelReply() { replyTarget = null }

    fun send(text: String) {
        val u = threadWith ?: return
        if (text.isBlank()) return
        val body = text.trim()
        val quoted = replyTarget
        val tempId = -System.nanoTime()
        thread = thread + MMessage(
            tempId, true, body, java.time.Instant.now().toString(),
            replyToId = quoted?.id, replyText = quoted?.text, replyMine = quoted?.mine ?: false, replyKind = quoted?.kind,
        )
        replyTarget = null
        bg({ it.sendMessage(u.id, body, quoted?.id) }) { r ->
            when (r) {
                is Api.Ok -> { Diag.event("send_ok"); refreshThread(force = true); refreshChats() }
                is Api.Err -> {
                    Diag.event("send_fail:" + (r.error ?: "").take(60))
                    thread = thread.filterNot { it.id == tempId }
                    toast = Str.s(R.string.msocial_016)
                }
            }
        }
    }

    /** True while a photo or video is uploading, so the picker cannot send two of them. */
    var sendingMedia by mutableStateOf(false); private set

    /** Uploads a photo or a short video into the open conversation, with an optional caption. */
    fun sendMedia(media: ByteArray, caption: String) {
        val u = threadWith ?: return
        if (sendingMedia || media.isEmpty()) return
        sendingMedia = true
        bg({ it.sendAttachment(u.id, media, caption.trim()) }) { r ->
            sendingMedia = false
            handle(r, { Diag.event("media_ok"); refreshThread(force = true); refreshChats() }, {
                toast = when (it) {
                    "too_large" -> Str.s(R.string.msocial_017)
                    "unsupported_media" -> Str.s(R.string.msocial_018)
                    else -> it
                }
            })
        }
    }

    /** Sends a gift inside the conversation: the server takes its price off the balance. */
    fun sendGiftInChat(emoji: String) {
        val u = threadWith ?: return
        bg({ it.sendChatGift(u.id, emoji) }) { r ->
            handle(r, { Diag.event("gift_ok"); refreshThread(force = true); refreshChats() }, {
                toast = if (it == "insufficient_coins") Str.s(R.string.appviewmodel_037) else it
            })
        }
    }

    /** Absolute URL for a signed chat-media path, or null when there is no client yet. */
    fun absoluteMediaUrl(path: String?): String? = path?.let { api()?.absoluteUrl(it) }

    // ---- images
    /** Images that failed to load, so the feed can show a retry instead of an endless spinner. */
    val imageErrors = mutableStateMapOf<String, String>()
    private val loading = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /**
     * Post photos arrive as short-lived signed URLs, so they load like any image: no bearer
     * token, cacheable, and on their own pool so chat polling can never starve them.
     */
    fun loadPostPhoto(postId: String, signedUrl: String? = null) {
        val key = "p:$postId"
        if (images.containsKey(key) || loading.contains(key)) return
        loading.add(key)
        val c = api()
        imgExec.execute {
            var code = 0
            val bytes = try {
                if (signedUrl != null && c != null) { val r = c.fetchSigned(signedUrl); code = r.first; r.second }
                else if (c != null) { val r = c.postPhotoWithCode(postId); code = r.first; r.second }
                else null
            } catch (t: Throwable) { Diag.event("img_throw:" + t.javaClass.simpleName); null }
            val img = bytes?.let { decodeSampled(it) }
            if (img == null) Diag.event("photo_" + code + ":" + postId.take(8))
            runOnMain {
                loading.remove(key)
                if (img != null) {
                    if (images.size >= MAX_IMAGES) images.keys.take(images.size - MAX_IMAGES + 1).forEach { images.remove(it) }
                    images[key] = img
                    imageErrors.remove(key)
                } else {
                    imageErrors[key] = Str.s(R.string.msocial_019)
                }
            }
        }
    }

    /**
     * Chat media (photos) arrive as short-lived signed URLs, exactly like post photos: no token,
     * cacheable, and on the image pool so a slow chat poll never leaves a bubble spinning.
     */
    fun loadChatMedia(id: Long, signedUrl: String?) {
        val key = "m:$id"
        if (signedUrl == null || images.containsKey(key) || loading.contains(key)) return
        loading.add(key)
        val c = api()
        imgExec.execute {
            var code = 0
            val bytes = try {
                if (c != null) { val r = c.fetchSigned(signedUrl); code = r.first; r.second } else null
            } catch (t: Throwable) { Diag.event("img_throw:" + t.javaClass.simpleName); null }
            val img = bytes?.let { decodeSampled(it) }
            if (img == null) Diag.event("chat_media_" + code + ":" + id)
            runOnMain {
                loading.remove(key)
                if (img != null) {
                    if (images.size >= MAX_IMAGES) images.keys.take(images.size - MAX_IMAGES + 1).forEach { images.remove(it) }
                    images[key] = img
                    imageErrors.remove(key)
                } else {
                    imageErrors[key] = Str.s(R.string.msocial_019)
                }
            }
        }
    }

    /** Decodes at roughly screen width: a phone photo otherwise decodes to tens of megabytes. */
    private fun decodeSampled(b: ByteArray): ImageBitmap? = try {
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(b, 0, b.size, bounds)
        val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sampleFor(bounds.outWidth, bounds.outHeight) }
        BitmapFactory.decodeByteArray(b, 0, b.size, opts)?.asImageBitmap()
    } catch (t: Throwable) { null }

    /** Drops a failed image and fetches it again. */
    fun retryImage(key: String) {
        imageErrors.remove(key)
        if (key.startsWith("p:")) loadPostPhoto(key.removePrefix("p:")) else images.remove(key)
    }
    /** An avatar is either a Google photo URL or a photo we stored; loadProfilePhoto accepts both. */
    fun loadAvatar(userId: String, url: String?) {
        val key = "u:$userId"
        if (url == null || images.containsKey(key)) return
        exec.execute {
            // The photo may be a Google URL or one we stored ourselves; loadProfilePhoto knows both.
            val img = try { loadProfilePhoto(url) } catch (t: Throwable) { null }   // OOM-safe
            runOnMain { if (img != null) images[key] = img }
        }
    }

    private fun loadImage(key: String, fetch: (MerhabaApi) -> ByteArray?) {
        if (images.containsKey(key) || loading.contains(key)) return
        loading.add(key)
        bg({
            try {
                fetch(it)?.let { b ->
                    // Decode at roughly screen width instead of full size: a phone photo otherwise
                    // decodes to tens of megabytes and the graphics stack dies with no Java trace.
                    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(b, 0, b.size, bounds)
                    val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sampleFor(bounds.outWidth, bounds.outHeight) }
                    BitmapFactory.decodeByteArray(b, 0, b.size, opts)?.asImageBitmap()
                }
            } catch (t: Throwable) { Diag.event("img_throw:" + t.javaClass.simpleName); null }   // a corrupt or huge photo must not kill the app
        }) { img ->
            loading.remove(key)
            if (img != null) {
                // Bounded cache: a feed must not grow the heap forever.
                if (images.size >= MAX_IMAGES) images.keys.take(images.size - MAX_IMAGES + 1).forEach { images.remove(it) }
                images[key] = img
                imageErrors.remove(key)
            } else {
                imageErrors[key] = Str.s(R.string.msocial_019)
            }
        }
    }

    /** Largest power-of-two sample size that keeps the long edge at or above [TARGET_PX]. */
    internal fun sampleFor(w: Int, h: Int): Int {
        var s = 1
        var long = maxOf(w, h)
        while (long / 2 >= TARGET_PX) { long /= 2; s *= 2 }
        return s
    }

    /** Test/preview seeding only. */
    internal fun seedThreadForPreview(u: MPeer, msgs: List<MMessage>) { threadWith = u; thread = msgs }
    /** Test/preview seeding only. */
    internal fun seedCommentsForPreview(p: MPost, list: List<MComment>, replyTo: MComment? = null) {
        commentsFor = p; comments = list; commentReplyTo = replyTo
    }
    /** Test/preview seeding only. */
    internal fun seedPostsForPreview(list: List<MPost>, imgs: Map<String, ImageBitmap> = emptyMap()) {
        posts = list; postsState = Load.Ready; images.putAll(imgs)
    }

    fun clearAll() {
        posts = emptyList(); chats = emptyList(); thread = emptyList(); threadWith = null
        commentsFor = null; comments = emptyList(); images.clear(); postsState = Load.Idle; chatsState = Load.Idle
    }
}
