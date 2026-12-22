package com.ajit.dynamicisland.core

import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Single in-process source of truth. Producers (notification listener, media tracker,
 * system monitor, island tools, demos) push activities here; the overlay renders them.
 */
object IslandRepository {
    private val handler = Handler(Looper.getMainLooper())

    private val _activities = MutableStateFlow<Map<String, IslandActivity>>(emptyMap())
    val activities: StateFlow<Map<String, IslandActivity>> = _activities.asStateFlow()

    private val _peeks = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val peeks: SharedFlow<String> = _peeks.asSharedFlow()

    /** Privacy indicators (like the green / orange dots on iOS). */
    val cameraInUse = MutableStateFlow(false)
    val micInUse = MutableStateFlow(false)
    val torchOn = MutableStateFlow(false)

    fun upsert(a: IslandActivity) {
        var changed = false
        var wasIncoming = false
        _activities.update { cur ->
            val old = cur[a.id]
            wasIncoming = old?.incoming == true
            changed = old == null || old.contentHash != a.contentHash
            // Keep its place in the order: only something new that pops the island (a new message, an incoming
            // call) moves to the front. Apps that re-post every second (recorders, downloads) used to become
            // "newest" each time and swap places with the activity beside them: a flicker (issue #2).
            cur + (a.id to if (old != null && !(a.peek && changed)) a.copy(updatedAt = old.updatedAt) else a)
        }
        // An incoming call always pops, even if an identical-looking call activity was already
        // sitting there (same caller, same hash) or one peeked moments ago: with heads-up off
        // this is the only ringing UI, so de-duplication must not swallow it.
        val forceCallPeek = a.kind == Kind.CALL && a.incoming && !wasIncoming
        if (a.peek && (forceCallPeek || (changed && !recentlyPeeked(a)))) _peeks.tryEmit(a.id)
        if (a.expiresAt > 0) {
            val delay = (a.expiresAt - System.currentTimeMillis()).coerceAtLeast(0) + 30
            handler.postDelayed({ expire(a.id) }, delay)
        }
    }

    private val peekedAt = HashMap<String, Long>()

    /**
     * Activities the user is currently touching or has opened in the island.
     * Their preview expiry must not delete them from under the user's finger;
     * releasing the hold re-arms expiry from the (possibly extended) deadline.
     */
    private val heldIds = mutableSetOf<String>()

    fun hold(id: String) { heldIds += id }

    fun release(id: String) {
        if (!heldIds.remove(id)) return
        val cur = _activities.value[id] ?: return
        if (cur.expiresAt > 0) {
            val delay = (cur.expiresAt - System.currentTimeMillis()).coerceAtLeast(0) + 30
            handler.postDelayed({ expire(id) }, delay)
        }
    }

    /**
     * Same app + same title + same text + same content identity popped within the last
     * few seconds (e.g. a group summary and its child, or an app re-posting the same
     * message): don't pop the island twice. The content hash carries the newest
     * message's timestamp/count for chats, so a follow-up message in the same chat
     * (even with identical-looking text) is NOT swallowed as a duplicate.
     */
    @Synchronized
    private fun recentlyPeeked(a: IslandActivity): Boolean {
        val sig = PeekDedupe.signature(a.packageName, a.title, a.text, a.contentHash)
        val now = System.currentTimeMillis()
        peekedAt.entries.removeAll { now - it.value > PeekDedupe.WINDOW_MS }
        val dup = peekedAt.containsKey(sig)
        peekedAt[sig] = now
        return dup
    }

    private fun expire(id: String) {
        if (id in heldIds) return // user is interacting; release() re-arms expiry
        val cur = _activities.value[id] ?: return
        if (cur.expiresAt in 1..System.currentTimeMillis()) remove(id)
    }

    fun remove(id: String) {
        heldIds.remove(id)
        _activities.update { it - id }
    }

    fun removeWhere(predicate: (IslandActivity) -> Boolean) {
        heldIds.removeAll { id -> _activities.value[id]?.let(predicate) == true }
        _activities.update { cur -> cur.filterValues { !predicate(it) } }
    }

    fun get(id: String): IslandActivity? = _activities.value[id]
}

/** Pure helper (unit-tested). */
object PeekDedupe {
    const val WINDOW_MS = 10_000L
    fun signature(pkg: String, title: CharSequence?, text: CharSequence?, contentHash: Int = 0): String =
        pkg + "|" + title?.toString()?.trim()?.lowercase() + "|" + text?.toString()?.trim()?.lowercase() + "|" + contentHash
}
