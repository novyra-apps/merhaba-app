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
        fun onMatched(room: String, initiator: Boolean, peerName: String, peerSub: String)
        /** Called just before onMatched with the peer's saved-profile facts. */
        fun onPeerInfo(info: PeerInfo) {}
        fun onSignal(data: JSONObject)
        fun onPeerLeft()
        fun onError(message: String)
        fun onClosed()
        /** Server answer to a block/report: [saved] true after it is stored durably (block_ack/report_ack), false on storage_error. */
        fun onSafetySaved(kind: String, saved: Boolean) {}
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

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
                        "matched" -> {
                            val peer = msg.optJSONObject("peer") ?: JSONObject()
                            listener.onPeerInfo(PeerInfo.fromJson(peer))
                            listener.onMatched(
                                room = msg.getString("room"),
                                initiator = msg.optBoolean("initiator", false),
                                peerName = peer.optString("name", "ضيف"),
                                peerSub = peer.optString("sub", "")
                            )
                        }
                        "signal" -> listener.onSignal(msg.getJSONObject("data"))
                        "peer_left" -> listener.onPeerLeft()
                        "block_ack" -> listener.onSafetySaved("block", true)
                        "report_ack" -> listener.onSafetySaved("report", true)
                        "storage_error" -> listener.onSafetySaved(if (msg.optString("of").startsWith("report")) "report" else "block", false)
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
        send(JSONObject().put("type", "signal").put("room", room).put("data", data))
    }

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
