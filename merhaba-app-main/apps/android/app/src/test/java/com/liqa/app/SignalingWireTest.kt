package com.liqa.app

import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Drives the real SignalingClient (OkHttp) against the real dev-mode Node server
 * on localhost. Needs env LIQA_NODE (path to node) and LIQA_SERVER_DIR; skipped otherwise.
 * JVM test only, not a device test.
 */
class SignalingWireTest {
    private fun startServer(port: Int, db: String): Process {
        val node = System.getenv("LIQA_NODE")!!
        val dir = File(System.getenv("LIQA_SERVER_DIR")!!)
        val pb = ProcessBuilder(node, "--experimental-sqlite", "index.js")
        pb.directory(dir)
        pb.environment()["REQUIRE_VERIFIED_TOKEN"] = "0"
        pb.environment()["PORT"] = port.toString()
        pb.environment()["DB_PATH"] = db
        pb.redirectErrorStream(true)
        pb.redirectOutput(File("/tmp/liqa-wire-server.log"))
        val p = pb.start()
        Thread.sleep(2000)
        return p
    }

    private class L(val onReadyDo: () -> Unit, val matched: CountDownLatch, val ready: CountDownLatch) :
        SignalingClient.Listener {
        @Volatile var initiator: Boolean? = null
        override fun onReady() { ready.countDown(); onReadyDo() }
        override fun onQueued() {}
        override fun onMatched(room: String, initiator: Boolean, peerName: String, peerSub: String) {
            this.initiator = initiator; matched.countDown()
        }
        override fun onSignal(data: JSONObject) {}
        override fun onPeerLeft() {}
        override fun onError(message: String) {}
        override fun onClosed() {}
    }

    /** Defect 1: two clients that send find only on "ready" must get matched with each other. */
    @Test fun twoClientsSendFindOnReadyGetMatched() {
        assumeTrue(System.getenv("LIQA_NODE") != null && System.getenv("LIQA_SERVER_DIR") != null)
        val port = 8131
        val p = startServer(port, "/tmp/liqa-wire-" + System.nanoTime() + ".db")
        try {
            val url = "ws://127.0.0.1:$port/ws"
            val ma = CountDownLatch(1); val mb = CountDownLatch(1)
            val ra = CountDownLatch(1); val rb = CountDownLatch(1)
            lateinit var a: SignalingClient; lateinit var b: SignalingClient
            val la = L({ a.findMatch("any", "world") }, ma, ra)
            val lb = L({ b.findMatch("any", "world") }, mb, rb)
            a = SignalingClient(la); b = SignalingClient(lb)
            a.connect(url, "", "A", "male", "world")
            b.connect(url, "", "B", "female", "world")
            assertTrue("ready A", ra.await(5, TimeUnit.SECONDS))
            assertTrue("ready B", rb.await(5, TimeUnit.SECONDS))
            assertTrue("matched A", ma.await(5, TimeUnit.SECONDS))
            assertTrue("matched B", mb.await(5, TimeUnit.SECONDS))
            assertTrue("exactly one initiator", la.initiator != lb.initiator)
            a.disconnect(); b.disconnect()
        } finally { p.destroy() }
    }

    /**
     * Documents the old bug: find sent right after connect() (before hello is
     * processed) is NOT matched. If this ever starts passing, the server changed.
     */
    @Test fun findSentImmediatelyAfterConnectDoesNotMatch() {
        assumeTrue(System.getenv("LIQA_NODE") != null && System.getenv("LIQA_SERVER_DIR") != null)
        val port = 8132
        val p = startServer(port, "/tmp/liqa-wire-" + System.nanoTime() + ".db")
        try {
            val url = "ws://127.0.0.1:$port/ws"
            val ma = CountDownLatch(1); val mb = CountDownLatch(1)
            val a = SignalingClient(L({}, ma, CountDownLatch(1)))
            val b = SignalingClient(L({}, mb, CountDownLatch(1)))
            a.connect(url, "", "A", "male", "world"); a.findMatch("any", "world")
            b.connect(url, "", "B", "male", "world"); b.findMatch("any", "world")
            val matched = ma.await(4, TimeUnit.SECONDS) && mb.await(1, TimeUnit.SECONDS)
            a.disconnect(); b.disconnect()
            assertTrue("old-style immediate find unexpectedly matched; no repro of defect 1", !matched)
        } finally { p.destroy() }
    }
}
