package com.liqa.app

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * WebSocket client for matchmaking + WebRTC signaling.
 * Protocol (JSON lines):
 *  -> hello   {type:"hello", token, name, gender, region}
 *  -> find    {type:"find", genderFilter, regionFilter}
 *  -> signal  {type:"signal", room, data:{...}}
 *  -> next    {type:"next"}
 *  -> leave   {type:"leave"}
 *  -> report  {type:"report", room, reason}
 *  <- ready   {type:"ready"}  (hello accepted; send find only after this)
 *  <- queued  {type:"queued"}
 *  <- no_match {type:"no_match"}  (the server's match timeout passed: nobody compatible is waiting)
 *  <- matched {type:"matched", room, initiator, peer:{name, gender, region}}
 *  <- signal  {type:"signal", data:{...}}
 *  <- peer_left {type:"peer_left"}
 *  <- error   {type:"error", message}
 */
class SignalingClient(private val listener: Listener) {

    interface Listener {
        fun onReady()
        /** Optional extra STUN/TURN servers the server hands out with ready. */
        fun onIceServers(servers: List<IceEntry>) {}
        fun onQueued()
        /** Nobody compatible showed up before the server's match timeout. The search is over. */
        fun onNoMatch() {}
        fun onMatched(room: String, initiator: Boolean, peerName: String, peerSub: String)
        /** Called just before onMatched with the peer's saved-profile facts. */
        fun onPeerInfo(info: PeerInfo) {}
        fun onSignal(data: JSONObject)
        fun onPeerLeft()
        fun onError(message: String)
        fun onClosed()
        /** Server answer to a block/report: [saved] true after it is stored durably (block_ack/report_ack), false on storage_error. */
        fun onSafetySaved(kind: String, saved: Boolean) {}
        /** A friend is ringing me. [peerJson] is their public profile. */
        fun onCallInvite(callId: String, peerJson: JSONObject) {}
        /** Both phones are in the call's own room: the media can start. */
        fun onCallReady(callId: String, room: String, initiator: Boolean, peerJson: JSONObject) {}
        /** My socket came back and the room is restored. The call never stopped. */
        fun onCallRejoined(callId: String, room: String) {}
        /** The other side's socket came back; the call is still up. */
        fun onCallPeerBack(callId: String) {}
        /** The other side's socket dropped. The call may still be alive for the grace window. */
        fun onCallPeerLeft(callId: String) {}
        /** A signal (SDP or ICE) from the other phone in the call. */
        fun onCallSignal(data: JSONObject) {}
        /** The call is over: the other side hung up, or the server ended it. */
        fun onCallEnded(callId: String, reason: String) {}
        fun onCallAccepted(callId: String) {}
        fun onCallDeclined(callId: String) {}
        fun onCallNoAnswer(callId: String) {}
        fun onCallCancelled(callId: String) {}
        /** My join arrived and the other side is not here yet. */
        fun onCallWaiting() {}
        /** The other person is typing to me right now. Nothing is stored; it is a live hint only. */
        fun onPeerTyping(withId: String) {}
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    /** A "matched" message from either server: Liqa's (room, peer.name, peer.sub) or Merhaba's (session, peer.displayName, peer.id). */
    data class Matched(val room: String, val initiator: Boolean, val peerName: String, val peerSub: String, val peerJson: JSONObject) {
        companion object {
            fun parse(msg: JSONObject): Matched {
                val peer = msg.optJSONObject("peer") ?: JSONObject()
                val room = msg.optString("session", "").ifEmpty { msg.getString("room") }
                val name = peer.optString("displayName", "").ifEmpty { peer.optString("name", "") }.ifEmpty { Str.s(R.string.appviewmodel_016) }
                val sub = peer.optString("id", "").ifEmpty { peer.optString("sub", "") }
                return Matched(room, msg.optBoolean("initiator", false), name, sub, peer)
            }
        }
    }

    private var ws: WebSocket? = null

    val isConnected: Boolean get() = ws != null

    fun connect(url: String, token: String, name: String, gender: String, region: String) {
        disconnect()
        val req = Request.Builder().url(url).build()
        ws = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                send(
                    JSONObject()
                        .put("type", "hello")
                        .put("token", token)
                        .put("name", name)
                        .put("gender", gender)
                        .put("region", region)
                )
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val msg = JSONObject(text)
                    when (msg.optString("type")) {
                        "ready" -> {
                            listener.onIceServers(IceConfig.parse(msg.optJSONArray("iceServers")))
                            listener.onReady()
                        }
                        "queued" -> listener.onQueued()
                        "no_match" -> listener.onNoMatch()
                        "matched" -> {
                            val m = Matched.parse(msg)
                            listener.onPeerInfo(PeerInfo.fromJson(m.peerJson))
                            listener.onMatched(room = m.room, initiator = m.initiator, peerName = m.peerName, peerSub = m.peerSub)
                        }
                        "signal" -> listener.onSignal(msg.getJSONObject("data"))
                        "peer_left" -> listener.onPeerLeft()
                        "block_ack" -> listener.onSafetySaved("block", true)
                        "report_ack" -> listener.onSafetySaved("report", true)
                        "storage_error" -> listener.onSafetySaved(if (msg.optString("of").startsWith("report")) "report" else "block", false)
                        "call_invite" -> {
                            val peer = msg.optJSONObject("peer") ?: JSONObject()
                            listener.onPeerInfo(PeerInfo.fromJson(peer))
                            listener.onCallInvite(msg.optString("callId", ""), peer)
                        }
                        "call_accepted" -> listener.onCallAccepted(msg.optString("callId", ""))
                        "call_declined" -> listener.onCallDeclined(msg.optString("callId", ""))
                        "call_no_answer" -> listener.onCallNoAnswer(msg.optString("callId", ""))
                        "call_cancelled" -> listener.onCallCancelled(msg.optString("callId", ""))
                        "call_waiting" -> listener.onCallWaiting()
                        "call_ready" -> {
                            val peer = msg.optJSONObject("peer") ?: JSONObject()
                            listener.onPeerInfo(PeerInfo.fromJson(peer))
                            listener.onCallReady(msg.optString("callId", ""), msg.optString("room", ""), msg.optBoolean("initiator", false), peer)
                        }
                        "call_rejoined" -> listener.onCallRejoined(msg.optString("callId", ""), msg.optString("room", ""))
                        "call_peer_back" -> listener.onCallPeerBack(msg.optString("callId", ""))
                        "call_peer_left" -> listener.onCallPeerLeft(msg.optString("callId", ""))
                        "call_signal" -> msg.optJSONObject("data")?.let { listener.onCallSignal(it) }
                        "call_ended" -> listener.onCallEnded(msg.optString("callId", ""), msg.optString("reason", ""))
                        "peer_typing" -> listener.onPeerTyping(msg.optString("withId", ""))
                        "error" -> listener.onError(msg.optString("message", "error"))
                    }
                } catch (e: Exception) {
                    listener.onError("bad_message")
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                ws = null
                listener.onClosed()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                ws = null
                android.util.Log.w("Liqa", "signaling failure: ${t.message}")
                listener.onError("connection_failed")
            }
        })
    }

    fun findMatch(genderFilter: String, regionFilter: String) {
        send(
            JSONObject()
                .put("type", "find")
                .put("genderFilter", genderFilter)
                .put("regionFilter", regionFilter)
        )
    }

    /** Full filter set (gender, region, local-only, favourite/excluded countries, languages). */
    fun findMatch(filters: MatchFilters) {
        send(filters.toJson().put("type", "find"))
    }

    fun sendSignal(room: String, data: JSONObject) {
        send(JSONObject().put("type", "signal").put("room", room).put("session", room).put("data", data))
    }

    /** Media is up: the Merhaba server marks the session active. Old servers ignore it. */
    fun connected(room: String) = send(JSONObject().put("type", "connected").put("room", room).put("session", room))
    /**
     * Friend calls: their own message family, so nothing here can be mistaken for matchmaking.
     * [callJoin] puts this phone in the call's own room; [callSignal] and [callConnected] only ever
     * reach the other person on that call.
     */
    fun callJoin(callId: String) = send(JSONObject().put("type", "call_join").put("callId", callId))
    fun callSignal(callId: String, data: JSONObject) = send(JSONObject().put("type", "call_signal").put("callId", callId).put("data", data))
    fun callConnected(callId: String) = send(JSONObject().put("type", "call_connected").put("callId", callId))
    fun callLeave(callId: String) = send(JSONObject().put("type", "call_leave").put("callId", callId))
    /** Tells the other phone I am typing. Sent at most a few times a minute; nothing is stored. */
    fun typing(toId: String) = send(JSONObject().put("type", "typing").put("toId", toId))
    fun next() = send(JSONObject().put("type", "next"))
    fun leave() = send(JSONObject().put("type", "leave"))

    fun block(sub: String) {
        if (sub.isNotBlank()) {
            send(JSONObject().put("type", "block").put("sub", sub))
        }
    }

    fun report(room: String, reason: String) {
        send(JSONObject().put("type", "report").put("room", room).put("reason", reason))
    }

    private fun send(obj: JSONObject) {
        try {
            ws?.send(obj.toString())
        } catch (_: Exception) {
        }
    }

    fun disconnect() {
        ws?.close(1000, "bye")
        ws = null
    }
}
