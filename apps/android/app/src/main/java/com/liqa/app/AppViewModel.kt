package com.liqa.app

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import org.webrtc.IceCandidate
import org.webrtc.SessionDescription
import org.webrtc.SurfaceViewRenderer

enum class Screen { Onboarding, ProfileSetup, Home, Searching, Ringing, Call, Settings, Profile, Coins, Notifications, PhotoFilters, Thread }

enum class Tab { Posts, Matching, Messages }

enum class CallPhase { Idle, Connecting, Connected, PeerLeft }

data class ChatLine(val mine: Boolean, val text: String, val id: Long = 0L)
data class HeartFx(val id: Long, val x: Float, val y: Float, val mine: Boolean)
data class GiftBurst(val emoji: String, val mine: Boolean, val n: Int)

class AppViewModel(private val app: Application) : AndroidViewModel(app) {

    val store = LocalStore(app)

    init {
        VideoFilterState.current = runCatching { MFilter.valueOf(store.beautyFilter) }.getOrDefault(MFilter.NONE)
    }

    /** Server-authoritative coin balance; the local value is only a cache. */
    fun refreshCoins() {
        val m = merhaba ?: return
        if (!m.signedIn) return
        Thread {
            val r = m.coins()
            if (r is Api.Ok) mainHandler.post { coins = r.value.coins; store.coins = r.value.coins }
        }.start()
    }

    /** Share text for the invite, handed to the share sheet once and then cleared. */
    var inviteText by mutableStateOf<String?>(null); private set
    var inviteBusy by mutableStateOf(false); private set

    fun requestInvite() {
        val m = merhaba ?: run { statusMessage = Str.s(R.string.appviewmodel_001); return }
        if (inviteBusy) return
        inviteBusy = true
        Thread {
            val r = m.createInvite()
            mainHandler.post {
                inviteBusy = false
                when (r) {
                    is Api.Ok -> inviteText = r.value.text
                    is Api.Err -> statusMessage = Str.s(R.string.appviewmodel_002)
                }
            }
        }.start()
    }

    fun clearInvite() { inviteText = null }

    /** Claim a friend's code. [onClaimed] refreshes the friends list on success. */
    fun claimInvite(code: String, onClaimed: () -> Unit) {
        val m = merhaba ?: return
        val c = code.trim()
        if (c.length < 4) { statusMessage = Str.s(R.string.appviewmodel_003); return }
        Thread {
            val r = m.claimInvite(c)
            mainHandler.post {
                when (r) {
                    is Api.Ok -> { statusMessage = if (r.value) Str.s(R.string.appviewmodel_004) else Str.s(R.string.appviewmodel_004); onClaimed() }
                    is Api.Err -> statusMessage = when (r.status) {
                        404 -> Str.s(R.string.appviewmodel_005)
                        400 -> Str.s(R.string.appviewmodel_006)
                        403 -> Str.s(R.string.appviewmodel_007)
                        else -> Str.s(R.string.appviewmodel_008)
                    }
                }
            }
        }.start()
    }

    var coinsClaiming by mutableStateOf(false); private set
    /** Daily +25. Server refuses when the interval has not passed. */
    fun claimDailyCoins() {
        val m = merhaba ?: return
        if (coinsClaiming) return
        coinsClaiming = true
        Thread {
            val r = m.claimDaily()
            mainHandler.post {
                when (r) {
                    is Api.Ok -> { coins = r.value.coins; store.coins = r.value.coins; statusMessage = Str.f(R.string.fmt_coins_added, r.value.dailyAmount) }
                    is Api.Err -> statusMessage = if (r.status == 429 || r.error == "claim_too_early") Str.s(R.string.appviewmodel_009) else Str.s(R.string.appviewmodel_010)
                }
                coinsClaiming = false
            }
        }.start()
    }

    /** Choose the camera beauty filter; persists across restarts. */
    fun setBeautyFilter(f: MFilter) {
        webRtc.beautyFilter = f
        store.beautyFilter = f.name
    }
    val auth = GoogleAuthManager(app)

    var screen by mutableStateOf(
        if (store.idToken.isNotEmpty()) (if (store.displayName.isNotBlank() && store.gender != "other" && store.birthDate.isNotBlank()) Screen.Home else Screen.ProfileSetup)
        else if (store.ageConfirmed) Screen.Onboarding
        else Screen.Onboarding
    )
        private set

    var tab by mutableStateOf(Tab.Matching)
    var matchFilters by mutableStateOf(MatchFilters.fromJson(runCatching { JSONObject(store.matchFiltersJson) }.getOrNull()))
        private set
    var profileError by mutableStateOf<String?>(null)
    var profileSaving by mutableStateOf(false)
        private set

    fun updateFilters(f: MatchFilters) {
        matchFilters = f.normalized()
        store.matchFiltersJson = matchFilters.toJson().toString()
    }

    /** Merhaba mode: the new server (JWT sign-in, /ws). Empty MERHABA_API_URL keeps the old Liqa server. */
    private val merhaba: MerhabaApi? = MerhabaSession.api(app)
    private fun signalingUrl(): String =
        if (merhaba != null) merhabaSignalingUrl(BuildConfig.MERHABA_API_URL) else store.serverUrl.ifBlank { BuildConfig.DEFAULT_SIGNALING_URL }

    private fun serverBase(): String? {
        // The Merhaba server has no posts/friends/chat endpoints yet, so those screens stay unavailable in Merhaba mode.
        if (merhaba != null) return null
        val url = store.serverUrl.ifBlank { BuildConfig.DEFAULT_SIGNALING_URL }
        return if (url.isBlank() || url.contains("YOUR-SERVER-HOST")) null else ApiClient.baseFromSignaling(url)
    }

    /** True when the old Liqa server is in use; false in Merhaba mode, where its screens do not exist. */
    val legacySocialEnabled: Boolean get() = serverBase() != null

    val social = SocialController(
        api = { serverBase()?.let { ApiClient(it, { store.idToken }) } },
        runOnMain = { r -> Handler(Looper.getMainLooper()).post(r) },
        quietWithoutClient = merhaba != null,
    )

    /**
     * True while the home screen is the visible page and the app is in front. The home camera tile
     * keys off this so the lens is never open behind another screen.
     */
    val homeVisible: Boolean get() = screen == Screen.Home

    /** People in the app right now, from /v1/online. Refreshed while the home screen is visible. */
    var onlineCount by mutableStateOf(0); private set
    private var onlineJob: Thread? = null
    fun refreshOnline() {
        val api = merhaba ?: return
        Thread {
            val r = api.onlineCount()
            if (r is Api.Ok) mainHandler.post { onlineCount = r.value }
        }.start()
    }

    var ageChecked by mutableStateOf(false)
    var signInError by mutableStateOf<String?>(null)

    // Match / call state
    var callPhase by mutableStateOf(CallPhase.Idle)
        private set
    var peerName by mutableStateOf("")
        private set
    var peerSub by mutableStateOf("")
        private set
    /** Saved-profile facts about the current match (id, age, country...). */
    var peerInfo by mutableStateOf(PeerInfo())
        private set
    /** In-call text chat: lives only in memory for the current match. */
    var chat by mutableStateOf<List<ChatLine>>(emptyList())
        private set
    var chatUnread by mutableStateOf(0)
        private set

    /** Translated call chat, per line id, in memory only: a call leaves nothing behind. */
    val chatTranslations = androidx.compose.runtime.mutableStateMapOf<Long, String>()
    private var chatSeq = 0L
    private val chatTranslating = java.util.HashSet<Long>()

    /**
     * Translates one incoming line of call chat, on the phone. A call is short and a bubble is gone in
     * seconds, so this runs by itself instead of waiting for a tap; the original stays in the bubble.
     */
    private fun translateChatLine(line: ChatLine) {
        val to = store.language.ifBlank { java.util.Locale.getDefault().language }
        if (line.id == 0L || line.id in chatTranslating || chatTranslations.containsKey(line.id)) return
        if (!Translate.needsTranslation(line.text, to)) return
        chatTranslating.add(line.id)
        Translate.translate(app, line.text, null, to) { out, _ ->
            // A failure just leaves the original in place: there is no room for a toast over a video call.
            chatTranslating.remove(line.id)
            if (out != null) chatTranslations[line.id] = out
        }
    }
    var camOn by mutableStateOf(true)
        private set
    var remoteCamOn by mutableStateOf(true)
        private set
    var dataOpen by mutableStateOf(false)
        private set
    /** Latest gift to animate: emoji, who sent it, and a counter so repeats re-trigger. */
    var giftBurst by mutableStateOf<GiftBurst?>(null)

    // ---- friend calls. A ring is an invite row on the server; the room is the same room a random
    // match uses, so everything after "matched" is the code that already exists.
    /** Somebody is ringing me. */
    var incomingCall by mutableStateOf<MCall?>(null)
    /** I am ringing somebody. */
    var outgoingCall by mutableStateOf<MCall?>(null)
    /** Ring this friend as soon as the socket is ready. */
    private var inviteTo: String? = null
    /**
     * The friend call this phone is ringing, joining or in. Its room is the call's own room on the
     * server, never a match session: a private call and a random match share no state at all.
     */
    private var friendCallId: String? = null
    /** The room the server named for this call. Set from call_ready, never from a match. */
    private var friendRoom: String? = null
    /** True while this phone is in a private call: the call screen hides every matchmaking action. */
    val inFriendCall: Boolean get() = friendCallId != null
    var hearts by mutableStateOf<List<HeartFx>>(emptyList())
        private set
    private var heartSeq = 0L
    private var lastHeartSent = 0L
    var coins by mutableStateOf(store.coins)
        private set
    /** Friend state with the current peer: none, requested, friends. Drives the button/badge on the call screen. */
    var peerFriendStatus by mutableStateOf("none")
        private set
    var incomingFriendRequest by mutableStateOf(false)
        private set
    private val clearStatusRunnable = Runnable { _statusMessage.value = null }
    private val _statusMessage = mutableStateOf<String?>(null)
    var statusMessage: String?
        get() = _statusMessage.value
        set(value) { setStatus(value, 3000L) }

    /**
     * Show a line and take it away after [holdMs]. Ordinary notices go in three seconds; the
     * "nobody matched" line stays eight, because it explains why the search stopped and the
     * player has to be able to read it.
     */
    private fun setStatus(value: String?, holdMs: Long) {
        _statusMessage.value = value
        mainHandler.removeCallbacks(clearStatusRunnable)
        if (value != null && holdMs > 0L) {
            mainHandler.postDelayed(clearStatusRunnable, holdMs)
        }
    }

    /** Connection state of the current search (connecting, waking server, queued, failed). */
    var conn by mutableStateOf(ConnState())
        private set
    private var pendingUrl = ""
    private val mainHandler = Handler(Looper.getMainLooper())
    private val flow = ConnectionFlow(
        scheduler = object : FlowScheduler {
            override fun schedule(delayMs: Long, action: () -> Unit): () -> Unit {
                val r = Runnable { action() }
                mainHandler.postDelayed(r, delayMs)
                return { mainHandler.removeCallbacks(r) }
            }
        },
        connect = {
            if (merhaba == null) {
                signaling.connect(url = pendingUrl, token = store.idToken, name = store.displayName, gender = store.gender, region = store.region)
            } else {
                // Access tokens last 15 minutes: get a fresh one off the main thread, then dial.
                Thread {
                    val t = merhaba.freshAccessToken()
                    mainHandler.post {
                        if (t == null) { statusMessage = Str.s(R.string.appviewmodel_011); screen = Screen.Home }
                        else signaling.connect(url = pendingUrl, token = t, name = "", gender = "other", region = "world")
                    }
                }.start()
            }
        },
        disconnect = { signaling.disconnect() },
        onState = { st ->
            conn = st
            noticeForHealing(st)
            if (st.phase == ConnPhase.Failed && screen == Screen.Searching) screen = Screen.Home
            // A friend call that cannot reach the server must not leave a ringing screen up forever.
            if (st.phase == ConnPhase.Failed && screen == Screen.Ringing) {
                inviteTo = null; outgoingCall = null; screen = Screen.Home
                statusMessage = Str.s(R.string.appviewmodel_012)
            }
        },
    )

    /** True while the socket exists only for the open conversation, not for matching. */
    private var chatOnly = false

    /**
     * The conversation needs a live socket for two things a poll cannot do: the typing hint in both
     * directions. It is opened when a thread opens and closed when it closes, and it never queues.
     */
    /** A conversation opened: make sure a socket exists for the typing hint. */
    fun chatOpened(peerId: String) = openChatSocket(peerId)

    /** The conversation closed: drop the socket if it was only for the chat. */
    fun chatClosed() = closeChatSocket()

    /** I am typing to this friend. Nothing is stored. */
    fun typing(peerId: String) { if (signaling.isConnected) signaling.typing(peerId) }

    /** Set by the screen layer: the open conversation learns that the other person is typing. */
    var onPeerTyping: (() -> Unit)? = null

    private fun openChatSocket(peerId: String) {
        if (signaling.isConnected) return
        val url = signalingUrl()
        if (url.isBlank()) return
        pendingUrl = url
        chatOnly = true
        flow.start()
    }

    private fun closeChatSocket() {
        if (chatOnly) { chatOnly = false; flow.cancel(); signaling.disconnect() }
    }

    private var room: String? = null
    private var initiator = false

    // The call screen keeps one notice line: a healed socket during a call says so once, and the
    // line goes away when the socket is back. A call whose signaling never came back says that too.
    private var healingNotice = false
    private fun noticeForHealing(st: ConnState) {
        if (st.phase != ConnPhase.Matched) { healingNotice = false; return }
        when {
            st.signalingDown -> { healingNotice = false; setStatus(Str.s(R.string.appviewmodel_013), 8000L) }
            st.reconnecting && !healingNotice -> { healingNotice = true; setStatus(Str.s(R.string.appviewmodel_014), 0L) }
            !st.reconnecting && healingNotice -> { healingNotice = false; setStatus(null, 0L) }
        }
    }
    private var uiReady = false
    // Call views, kept so a second match ("next") can rebuild the peer connection.
    private var localView: SurfaceViewRenderer? = null
    private var remoteView: SurfaceViewRenderer? = null
    // Signals that arrive before our peer connection exists (camera init, slow
    // composition) are buffered, not dropped.
    private val gate = SignalGate<JSONObject> { webRtc.handleSignalJson(it) }

    private val signaling: SignalingClient by lazy { SignalingClient(object : SignalingClient.Listener {
        override fun onIceServers(servers: List<IceEntry>) {
            webRtc.setExtraIceServers(servers)
        }

        override fun onReady() {
            flow.onReady()
            // The pilot server database can be wiped on restart, so re-send the
            // blocks kept on this device on every connection (idempotent).
            store.blockedSubs().forEach { signaling.block(it) }
            // A friend call owns this socket: it rejoins its own room, and it never enters the queue.
            // This is the line that used to send the ringing caller into the matchmaker's hands.
            val call = friendCallId
            if (call != null) { signaling.callJoin(call); return }
            // A healed socket during a match must not put us back in the queue.
            if (flow.resumingCall) return
            // A socket opened only to carry typing hints never joins the queue.
            if (chatOnly) { chatOnly = false; return }
            val invite = inviteTo
            if (invite != null) { inviteTo = null; ringFriend(invite) } else sendFind()
        }

        override fun onQueued() {
            flow.onQueued()
        }

        override fun onNoMatch() {
            // A friend call is not a search: its own timeout must never close the call screen.
            if (friendCallId != null) return
            // The server waited the whole match timeout and found nobody: say so and stop, instead of
            // leaving the radar spinning forever. Searching again is one tap.
            flow.cancel()
            signaling.leave()
            signaling.disconnect()
            callPhase = CallPhase.Idle
            peerName = ""
            incomingFriendRequest = false
            setStatus(Str.s(R.string.appviewmodel_015), 8000L)
            if (screen == Screen.Searching) screen = Screen.Home
        }

        override fun onPeerInfo(info: PeerInfo) {
            peerInfo = info
            if (info.id.isNotBlank()) {
                social.loadAvatar(info.id)
            }
            // One lookup per match: mark the call screen when this peer is already a friend.
            if (merhaba != null && info.hasProfile) Thread {
                val f = merhaba.friends()
                val isFriend = f is Api.Ok && f.value.friends.any { it.id == info.id }
                mainHandler.post { if (isFriend && peerInfo.id == info.id) peerFriendStatus = "friends" }
            }.start()
        }

        override fun onMatched(roomId: String, isInitiator: Boolean, peer: String, sub: String) {
            flow.onMatched()
            resetCallExtras()
            statusMessage = null
            gate.close()
            this@AppViewModel.room = roomId
            this@AppViewModel.initiator = isInitiator
            this@AppViewModel.peerName = peer.ifBlank { Str.s(R.string.appviewmodel_016) }
            this@AppViewModel.peerSub = sub
            callPhase = CallPhase.Connecting
            screen = Screen.Call
            // Already in the call screen (after "next"): rebuild for the new peer.
            if (localView != null && remoteView != null) startPeer()
        }

        override fun onSignal(data: JSONObject) {
            val action = data.optString("action")
            if (action == "friend_request") {
                mainHandler.post { incomingFriendRequest = true }
            } else if (action == "friend_accept") {
                mainHandler.post {
                    peerFriendStatus = "friends"
                    social.toast = Str.s(R.string.appviewmodel_017)
                }
            } else {
                gate.offer(data)
            }
        }

        override fun onSafetySaved(kind: String, saved: Boolean) {
            if (!saved) social.toast = if (kind == "report") Str.s(R.string.appviewmodel_018) else Str.s(R.string.appviewmodel_019)
        }

        override fun onPeerLeft() {
            callPhase = CallPhase.PeerLeft
            peerName = ""
        }

        override fun onCallInvite(callId: String, peerJson: JSONObject) {
            if (callId.isBlank()) return
            // The ring reached a running app. Recorded the same way a push records it, so the server's
            // trace means the same thing whichever path delivered it.
            merhaba?.let { api -> Thread { api.callSeen(callId) }.start() }
            val p = PeerInfo.fromJson(peerJson)
            mainHandler.post {
                if (screen == Screen.Call) return@post    // already on a call: the server refuses ours
                incomingCall = MCall(callId, "ringing", false, MPeer(p.id, p.name, null, p.country, null, p.gender, p.profileImage), "")
            }
        }

        override fun onCallAccepted(callId: String) {
            mainHandler.post {
                if (friendCallId == null && outgoingCall?.id == callId) { friendCallId = callId; signaling.callJoin(callId) }
            }
        }

        override fun onCallReady(callId: String, roomId: String, initiator: Boolean, peerJson: JSONObject) {
            mainHandler.post {
                if (friendCallId != null && friendCallId != callId) return@post
                friendCallId = callId
                friendRoom = roomId
                val p = PeerInfo.fromJson(peerJson)
                if (p.name.isNotBlank()) peerName = p.name
                this@AppViewModel.room = roomId
                this@AppViewModel.initiator = initiator
                callPhase = CallPhase.Connecting
                screen = Screen.Call
                if (localView != null && remoteView != null) startPeer()
            }
        }

        override fun onCallRejoined(callId: String, roomId: String) {
            mainHandler.post {
                friendCallId = callId
                if (roomId.isNotBlank()) { friendRoom = roomId; room = roomId }
                statusMessage = null
            }
        }

        override fun onCallPeerBack(callId: String) {
            mainHandler.post { if (friendCallId == callId) statusMessage = null }
        }

        override fun onCallPeerLeft(callId: String) {
            // The media is peer to peer and may still be flowing: say it, do not close the call.
            mainHandler.post { if (friendCallId == callId) statusMessage = Str.s(R.string.appviewmodel_047) }
        }

        override fun onCallSignal(data: JSONObject) {
            gate.offer(data)
        }

        override fun onCallEnded(callId: String, reason: String) {
            mainHandler.post {
                if (friendCallId != callId) return@post
                teardownFriendCall(Str.s(R.string.appviewmodel_021))
            }
        }

        override fun onCallDeclined(callId: String) {
            mainHandler.post { Push.clearRing(getApplication(), callId) }
            mainHandler.post {
                if (outgoingCall?.id == callId) { outgoingCall = null; screen = Screen.Home; statusMessage = Str.s(R.string.appviewmodel_020) }
            }
        }

        override fun onCallNoAnswer(callId: String) {
            mainHandler.post {
                Push.clearRing(getApplication(), callId)
                if (outgoingCall?.id == callId) { outgoingCall = null; screen = Screen.Home; statusMessage = Str.s(R.string.appviewmodel_021) }
            }
        }

        override fun onCallCancelled(callId: String) {
            // The caller gave up, or the ring ran out on the server: the ring in the shade goes either way.
            mainHandler.post {
                Push.clearRing(getApplication(), callId)
                if (incomingCall?.id == callId) incomingCall = null
            }
        }

        override fun onCallWaiting() {
            mainHandler.post { callPhase = CallPhase.Connecting }
        }

        override fun onPeerTyping(withId: String) {
            mainHandler.post { onPeerTyping?.invoke() }
        }

        override fun onError(message: String) {
            // The server refuses a search while a call is ringing or running. That is the call doing
            // its job, not a failure: retrying would only fight it.
            if (message == "in_call") { flow.cancel(); return }
            // Never surface raw exceptions or server codes to the user.
            // During a call a transport error is the socket healing, so the flow owns it too.
            if (flow.state.phase != ConnPhase.Idle && flow.state.phase != ConnPhase.Failed) {
                flow.onError(message)
                return
            }
            statusMessage = ServerErrors.failureFor(message).message
            if (screen == Screen.Searching) screen = Screen.Home
        }

        override fun onClosed() {
            flow.onClosed()
            if (screen == Screen.Searching && flow.state.phase == ConnPhase.Idle) screen = Screen.Home
        }
    }) }

    val webRtc: WebRtcClient = WebRtcClient(app, object : WebRtcClient.SignalingHandler {
        override fun onLocalSdp(sdp: SessionDescription) {
            val call = friendCallId
            if (call != null) signaling.callSignal(call, sdpToJson(sdp))
            else room?.let { signaling.sendSignal(it, sdpToJson(sdp)) }
        }

        override fun onLocalIceCandidate(candidate: IceCandidate) {
            val call = friendCallId
            if (call != null) signaling.callSignal(call, candidateToJson(candidate))
            else room?.let { signaling.sendSignal(it, candidateToJson(candidate)) }
        }

        override fun onReconnecting() {
            mainHandler.post { if (callPhase == CallPhase.Connected) statusMessage = Str.s(R.string.appviewmodel_022) }
        }

        override fun onReconnected() {
            mainHandler.post { statusMessage = null }
        }

        override fun onRemoteTrack() {
            callPhase = CallPhase.Connected
            val call = friendCallId
            if (call != null) signaling.callConnected(call) else room?.let { signaling.connected(it) }
        }

        override fun onDataOpen(open: Boolean) {
            mainHandler.post { dataChannelChanged(open) }
        }

        override fun onDataMessage(text: String) {
            val m = CallWire.decode(text) ?: return
            mainHandler.post {
                when (m) {
                    is CallMsg.Chat -> {
                        val line = ChatLine(false, m.text, ++chatSeq)
                        chat = (chat + line).takeLast(200); chatUnread += 1
                        translateChatLine(line)
                    }
                    is CallMsg.Gift -> giftBurst = GiftBurst(m.emoji, false, (giftBurst?.n ?: 0) + 1)
                    is CallMsg.Cam -> remoteCamOn = m.on
                    is CallMsg.Heart -> addHeart(m.x, m.y, false)
                }
            }
        }

        override fun onConnectionFailed() {
            statusMessage = Str.s(R.string.appviewmodel_023)
            nextMatch()
        }
    })

    private fun sendFind() {
        signaling.findMatch(matchFilters)
    }

    /** Rings a friend: the socket first, then the invite, so the answer cannot arrive unheard. */
    fun callFriend(peerId: String, peerLabel: String) {
        if (peerId.isBlank()) return
        if (screen == Screen.Call || outgoingCall != null || incomingCall != null) return
        statusMessage = null
        inviteTo = peerId
        peerName = peerLabel
        screen = Screen.Ringing
        val url = signalingUrl()
        if (url.isBlank() || url.contains("YOUR-SERVER-HOST") || !cleartextAllowed(url)) {
            inviteTo = null
            statusMessage = Str.s(R.string.appviewmodel_024)
            screen = Screen.Home
            return
        }
        if (signaling.isConnected) { inviteTo = null; signaling.leave(); ringFriend(peerId) } else { pendingUrl = url; flow.start() }
    }

    private fun ringFriend(peerId: String) {
        val api = merhaba ?: return
        Thread {
            val r = api.inviteCall(peerId)
            mainHandler.post {
                when (r) {
                    is Api.Ok -> outgoingCall = r.value
                    is Api.Err -> {
                        outgoingCall = null
                        screen = Screen.Home
                        statusMessage = when (r.error) {
                            "busy" -> Str.s(R.string.appviewmodel_025)
                            "too_soon" -> Str.s(R.string.appviewmodel_026)
                            "not_friends" -> Str.s(R.string.appviewmodel_027)
                            else -> Str.s(R.string.appviewmodel_028)
                        }
                    }
                }
            }
        }.start()
    }

    /** I give up while it rings. */
    fun cancelFriendCall() {
        val call = outgoingCall
        outgoingCall = null
        friendCallId = null
        friendRoom = null
        if (screen == Screen.Ringing) screen = Screen.Home
        flow.cancel()
        signaling.disconnect()
        val api = merhaba ?: return
        if (call != null) Thread { api.cancelCall(call.id) }.start()
    }

    /** The callee said yes: join the room. */
    fun acceptIncomingCall() {
        val call = incomingCall ?: return
        incomingCall = null
        Push.cancelIncomingCall(getApplication())
        val api = merhaba ?: return
        Thread {
            val r = api.acceptCall(call.id)
            mainHandler.post {
                if (r is Api.Ok) {
                    friendCallId = call.id
                    peerName = call.peer.displayName
                    callPhase = CallPhase.Connecting
                    screen = Screen.Call
                    if (signaling.isConnected) { signaling.callJoin(call.id) }
                    else {
                        val url = signalingUrl()
                        if (url.isBlank()) { statusMessage = Str.s(R.string.appviewmodel_024); screen = Screen.Home }
                        else { pendingUrl = url; flow.start() }
                    }
                } else {
                    statusMessage = Str.s(R.string.appviewmodel_029)
                    screen = Screen.Home
                }
            }
        }.start()
    }

    fun declineIncomingCall() {
        val call = incomingCall ?: return
        incomingCall = null
        Push.cancelIncomingCall(getApplication())
        val api = merhaba ?: return
        Thread { api.declineCall(call.id) }.start()
    }

    /**
     * A notification opened the app for this call. [accept] is the accept button: the call is answered
     * as soon as it is loaded, so one tap both brings the app up and joins.
     */
    fun openCallFromNotification(callId: String, accept: Boolean = false) {
        val api = merhaba ?: return
        Thread {
            val r = api.callInfo(callId)
            mainHandler.post {
                val call = (r as? Api.Ok)?.value ?: return@post
                // The ring is on screen in the app now, or it is over: either way the notification goes.
                Push.clearRing(getApplication(), callId)
                when (call.status) {
                    "ringing" -> if (!call.mine) {
                        incomingCall = call
                        if (accept) acceptIncomingCall()
                    } else outgoingCall = call
                    "accepted" -> {
                        // The other side already said yes: join and let the server pair us.
                        peerName = call.peer.displayName
                        callPhase = CallPhase.Connecting
                        screen = Screen.Call
                        friendCallId = call.id
                        val url = signalingUrl()
                        if (url.isNotBlank()) { pendingUrl = url; flow.start() }
                    }
                    else -> statusMessage = Str.s(R.string.appviewmodel_029)
                }
            }
        }.start()
    }

    fun navigate(to: Screen) {
        screen = to
    }

    fun confirmAgeAndContinue() {
        store.ageConfirmed = true
    }

    fun onGoogleProfile(token: String, name: String, email: String) {
        store.idToken = token
        store.email = email
        if (name.isNotBlank()) store.displayName = name
        screen = if (profileComplete()) Screen.Home else Screen.ProfileSetup
        // The server is the source of truth for the profile: restore it after sign-in.
        social.loadMe { found ->
            val p = social.me
            if (found && p != null) { cacheProfile(p); if (screen == Screen.ProfileSetup) screen = Screen.Home }
        }
    }

    private fun cacheProfile(p: MyProfile) {
        store.displayName = p.displayName; store.gender = p.gender; store.birthDate = p.birthDate
        store.interests = p.interests; store.country = p.country ?: ""; store.countrySource = p.countrySource
        store.language = p.language ?: ""; store.languageSource = p.languageSource
    }

    /**
     * Validates the 18+ rule on the phone, then saves to the server. The profile is only treated
     * as complete once the server accepted it (the server re-checks the age).
     */
    fun completeProfile(name: String, birthDate: String, gender: String, interests: List<String>, country: String?, countrySource: String, language: String?, languageSource: String) {
        profileError = null
        if (!AgeRules.isAdult(birthDate, AgeRules.today())) {
            profileError = if (AgeRules.ageOn(birthDate, AgeRules.today()) < 0) Str.s(R.string.appviewmodel_030) else Str.s(R.string.appviewmodel_031)
            return
        }
        // Only fields the server accepts: its profile schema is strict, and the three extras this
        // form used to send (interests, countrySource, languageSource) made every save fail with
        // invalid_request. Interests are preferences, not profile fields.
        val f = JSONObject().put("displayName", name).put("birthDate", birthDate).put("gender", gender)
            .put("country", country ?: JSONObject.NULL)
            .put("language", language ?: JSONObject.NULL)
        profileSaving = true
        social.saveMe(f) { err ->
            profileSaving = false
            if (err != null) profileError = err
            else { social.me?.let { cacheProfile(it) }; screen = Screen.Home }
        }
    }

    fun openTab(t: Tab) {
        tab = t
        when (t) {
            Tab.Posts -> social.refreshPosts()
            Tab.Messages -> social.refreshMessages()
            Tab.Matching -> {}
        }
    }

    fun profileComplete(): Boolean =
        store.displayName.isNotBlank() && store.gender != "other" && store.birthDate.isNotBlank()

    fun startSearch() {
        val url = signalingUrl()
        // Backend not configured yet: say so plainly instead of dialing a
        // placeholder host and showing a raw resolution exception.
        if (url.isBlank() || url.contains("YOUR-SERVER-HOST")) {
            statusMessage = Str.s(R.string.appviewmodel_032)
            screen = Screen.Home
            return
        }
        // Manifest permits cleartext so a LAN test server (ws://) can be used,
        // but cleartext must never reach the open internet: refuse ws:// unless
        // the host is a private/loopback/link-local address. wss:// is unaffected.
        if (!cleartextAllowed(url)) {
            statusMessage = Str.s(R.string.appviewmodel_033)
            screen = Screen.Home
            return
        }
        statusMessage = null
        pendingUrl = url
        screen = Screen.Searching
        // The flow connects, retries while the free host wakes up, and reports
        // failures. find is sent from onReady(), after the server accepted hello.
        flow.start()
    }


    /** True when [url] is not cleartext-ws, or its host is LAN-only. */
    private fun cleartextAllowed(url: String): Boolean {
        if (!url.startsWith("ws://")) return true
        val host = url.removePrefix("ws://").substringBefore('/').substringBeforeLast(':')
        return isLanOnlyHost(host)
    }

    private fun isLanOnlyHost(host: String): Boolean {
        if (host.equals("localhost", ignoreCase = true)) return true
        val parts = host.split('.')
        if (parts.size != 4) return false
        val o = parts.map { it.toIntOrNull() ?: return false }
        if (o.any { it !in 0..255 }) return false
        return when (o[0]) {
            10, 127 -> true                       // RFC1918 / loopback
            169 -> o[1] == 254                    // link-local
            172 -> o[1] in 16..31                 // RFC1918
            192 -> o[1] == 168                    // RFC1918
            else -> false
        }
    }

    fun dismissFailure() {
        if (conn.phase == ConnPhase.Failed) flow.cancel()
    }

    fun cancelSearch() {
        statusMessage = null
        flow.cancel()
        signaling.leave()
        signaling.disconnect()
        screen = Screen.Home
    }

    /** Called when the call screen's video views exist. */
    fun onCallUiReady(local: SurfaceViewRenderer, remote: SurfaceViewRenderer) {
        // A second call in the same session brings new renderers. Bailing out on the old latch left
        // localView/remoteView pointing at the previous call, so startPeer() never ran and the offer
        // was never sent: the other side rang, answered, and then waited for a call that never began.
        if (uiReady && localView === local && remoteView === remote) return
        uiReady = true
        localView = local
        remoteView = remote
        try {
            webRtc.init()
            webRtc.startLocalMedia(local)
            webRtc.attachLocalSink(local)
            startPeer()
        } catch (t: Throwable) {
            CrashGuard.record(getApplication(), t, "call_start")
            statusMessage = "call_start_error: " + t.javaClass.simpleName + ": " + (t.message ?: "?")
        }
    }

    /** Called when the call screen leaves composition. */
    fun onCallUiGone() {
        localView?.let { webRtc.detachLocalSink(it) }
        localView = null
        remoteView = null
        uiReady = false
        gate.close()
    }

    private fun startPeer() {
        val remote = remoteView ?: return
        // No room yet means the call has not been paired: building a peer connection now would send
        // an offer into a room that does not exist, and the second build would throw the first away.
        if (room == null) return
        gate.close()
        webRtc.createPeerConnection(remote, initiator)
        gate.open()
        if (initiator) {
            webRtc.createOffer()
        }
    }

    private fun resetCallExtras() {
        chat = emptyList(); chatUnread = 0; remoteCamOn = true; dataOpen = false; giftBurst = null; hearts = emptyList()
        chatTranslations.clear(); chatTranslating.clear()
    }

    private fun dataChannelChanged(open: Boolean) {
        dataOpen = open
        if (open) webRtc.sendData(CallWire.encode(CallMsg.Cam(webRtc.camEnabled)))
    }

    private fun addHeart(x: Float, y: Float, mine: Boolean) {
        val h = HeartFx(++heartSeq, x, y, mine)
        hearts = (hearts + h).takeLast(12)
        mainHandler.postDelayed({ hearts = hearts.filter { it.id != h.id } }, 1600)
    }

    /** Screen tap: hearts on the other phone (and a small echo here). Free, not stored, at most ~6 per second. */
    fun tapHeart(x: Float, y: Float) {
        val now = System.currentTimeMillis()
        if (now - lastHeartSent < 160) return
        if (callPhase != CallPhase.Connected) return
        lastHeartSent = now
        val fx = x.coerceIn(0f, 1f); val fy = y.coerceIn(0f, 1f)
        webRtc.sendData(CallWire.encode(CallMsg.Heart(fx, fy)))
        addHeart(fx, fy, true)
    }

    fun sendChat(text: String) {
        val t = text.trim().take(CallWire.MAX_CHAT)
        if (t.isEmpty()) return
        if (webRtc.sendData(CallWire.encode(CallMsg.Chat(t)))) chat = (chat + ChatLine(true, t, ++chatSeq)).takeLast(200)
        else statusMessage = Str.s(R.string.appviewmodel_034)
    }

    fun sendGift(emoji: String) {
        val m = merhaba
        if (m == null) { statusMessage = Str.s(R.string.appviewmodel_035); return }
        Thread {
            val r = m.spendGift(emoji)
            mainHandler.post {
                when (r) {
                    is Api.Ok -> {
                        coins = r.value; store.coins = r.value
                        if (webRtc.sendData(CallWire.encode(CallMsg.Gift(emoji)))) giftBurst = GiftBurst(emoji, true, (giftBurst?.n ?: 0) + 1)
                        else statusMessage = Str.s(R.string.appviewmodel_036)
                    }
                    is Api.Err -> statusMessage = if (r.status == 402 || r.error == "insufficient_coins") Str.s(R.string.appviewmodel_037)
                        else Str.s(R.string.appviewmodel_038)
                }
            }
        }.start()
    }

    fun toggleCam() {
        camOn = !camOn
        webRtc.setCameraEnabled(camOn)
        webRtc.sendData(CallWire.encode(CallMsg.Cam(camOn)))
    }

    fun markChatRead() { chatUnread = 0 }

    fun addPeerFriend() {
        if (!peerInfo.hasProfile) { statusMessage = Str.s(R.string.appviewmodel_039); return }
        if (merhaba != null) {
            val id = peerInfo.id
            Thread {
                val res = merhaba.requestFriend(id)
                mainHandler.post {
                    if (res is Api.Ok) {
                        peerFriendStatus = if (res.value == "requested") "requested" else "friends"
                        room?.let { r ->
                            signaling.sendSignal(r, JSONObject().put("action", "friend_request"))
                        }
                    }
                    statusMessage = when {
                        res is Api.Ok && res.value == "friends" -> Str.s(R.string.appviewmodel_040)
                        res is Api.Ok && res.value == "accepted" -> Str.s(R.string.appviewmodel_017)
                        res is Api.Ok -> Str.s(R.string.appviewmodel_041)
                        res is Api.Err && res.error == "blocked" -> Str.s(R.string.appviewmodel_042)
                        res is Api.Err && res.error == "signed_out" -> Str.s(R.string.appviewmodel_011)
                        else -> Str.s(R.string.appviewmodel_043)
                    }
                }
            }.start()
        } else social.addFriend(peerInfo.id)
    }

    fun acceptIncomingFriendRequest() {
        incomingFriendRequest = false
        if (!peerInfo.hasProfile) return
        if (merhaba != null) {
            val id = peerInfo.id
            Thread {
                val res = merhaba.acceptFriend(id)
                mainHandler.post {
                    if (res is Api.Ok) {
                        peerFriendStatus = "friends"
                        room?.let { r ->
                            signaling.sendSignal(r, JSONObject().put("action", "friend_accept"))
                        }
                        social.toast = Str.s(R.string.appviewmodel_017)
                    }
                }
            }.start()
        }
    }

    fun rejectIncomingFriendRequest() {
        incomingFriendRequest = false
    }

    fun nextMatch() {
        callPhase = CallPhase.Idle
        peerInfo = PeerInfo()
        peerFriendStatus = "none"
        incomingFriendRequest = false
        setStatus(null, 0L)
        resetCallExtras()
        peerName = ""
        uiReady = false
        gate.reset()
        signaling.next()
        // Server responds with a fresh "matched" when one is found.
    }

    /**
     * The call is over on the other side, or the server ended it. Everything the call owned is closed
     * here, and the user is told why in one line.
     */
    private fun teardownFriendCall(message: String?) {
        friendCallId = null
        friendRoom = null
        outgoingCall = null
        incomingCall = null
        Push.cancelIncomingCall(getApplication())
        flow.cancel()
        signaling.disconnect()
        webRtc.close()
        callPhase = CallPhase.Idle
        peerName = ""
        peerInfo = PeerInfo()
        peerFriendStatus = "none"
        incomingFriendRequest = false
        resetCallExtras()
        camOn = true
        webRtc.setCameraEnabled(true)
        uiReady = false
        screen = Screen.Home
        statusMessage = message
    }

    fun endCall() {
        statusMessage = null
        val call = friendCallId
        friendCallId = null
        friendRoom = null
        if (call != null) {
            // The socket carries the hangup; the HTTP call is the path when the socket is already gone.
            signaling.callLeave(call)
            val api = merhaba
            if (api != null) Thread { api.endCall(call) }.start()
        } else {
            signaling.leave()
        }
        flow.cancel()
        signaling.disconnect()
        webRtc.close()
        callPhase = CallPhase.Idle
        peerName = ""
        peerInfo = PeerInfo()
        peerFriendStatus = "none"
        incomingFriendRequest = false
        resetCallExtras()
        camOn = true
        webRtc.setCameraEnabled(true)
        uiReady = false
        screen = Screen.Home
    }

    fun reportCurrentPeer(reason: String) {
        val friend = friendCallId
        val api = merhaba
        if (friend != null && api != null && peerSub.isNotBlank()) {
            Thread {
                val ok = api.reportUser(peerSub, reportCategory(reason)) is Api.Ok
                mainHandler.post { social.toast = if (ok) Str.s(R.string.appviewmodel_044) else Str.s(R.string.appviewmodel_045) }
            }.start()
            return
        }
        val r = room ?: return
        // The Merhaba server takes reports over REST (room is the session id). The old Liqa server takes them over the socket.
        if (merhaba != null) Thread {
            val res = merhaba.reportWithId(r, reportCategory(reason))
            val ok = res is Api.Ok || (res is Api.Err && res.error == "duplicate_report")
            // The moderator should see what the reporter saw. Best effort: a report without a frame is
            // still a report, so a failure here never turns a saved report into a failed one.
            val id = (res as? Api.Ok)?.value
            if (id != null) {
                val jpeg = webRtc.peerFrame.jpeg()
                if (jpeg != null && jpeg.isNotEmpty()) merhaba.reportFrame(id, jpeg)
            }
            mainHandler.post { social.toast = if (ok) Str.s(R.string.appviewmodel_044) else Str.s(R.string.appviewmodel_045) }
        }.start()
        else signaling.report(r, reason)
    }

    fun blockCurrentPeer() {
        if (peerSub.isNotBlank()) {
            store.addBlockedSub(peerSub)
            signaling.block(peerSub)
        }
    }

    fun signOut() {
        endCall()
        store.signOut()
        social.clearAll()
        screen = Screen.Onboarding
    }

    override fun onCleared() {
        signaling.disconnect()
        webRtc.close()
    }
}
