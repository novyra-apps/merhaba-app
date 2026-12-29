package com.liqa.app

/**
 * Holds signaling messages that arrive before the peer connection exists
 * (slow camera init or composition) and delivers them, in order, once
 * [open] is called. Messages offered while open are delivered immediately.
 * [close] stops delivery but keeps queued items for the next [open];
 * [reset] drops everything (used when leaving the current peer).
 */
class SignalGate<T>(private val deliver: (T) -> Unit) {
    private val queue = ArrayList<T>()
    private var open = false
    private val lock = Any()

    fun offer(item: T) {
        synchronized(lock) {
            if (open) deliver(item) else queue.add(item)
        }
    }

    fun open() {
        synchronized(lock) {
            open = true
            val items = ArrayList(queue)
            queue.clear()
            items.forEach(deliver)
        }
    }

    fun close() {
        synchronized(lock) { open = false }
    }

    fun reset() {
        synchronized(lock) { open = false; queue.clear() }
    }
}
