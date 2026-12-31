package com.mahdiwafy.capsule.core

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
        // 1.4.66: WhatsApp group summary + child must not both show.
        // Summary with a live child is dropped; a child evicts the
        // summary. Summary alone still shows (1.4.60).
        if (a.kind == Kind.MESSAGE) {
            fun entry(x: IslandActivity) = MessageLogic.GroupEntry(
                x.id, x.packageName, x.groupKey, x.isGroupSummary, x.kind == Kind.MESSAGE)
            val decision = MessageLogic.groupDecision(
                _activities.value.values.map(::entry), entry(a))
            if (!decision.accept) return
            if (decision.removeIds.isNotEmpty())
                _activities.update { cur -> cur - decision.removeIds }
        }
        var changed = false
        var wasIncoming = false
        _activities.update { cur ->
            val old = cur[a.id]
            wasIncoming = old?.incoming == true
            changed = old == null || old.contentHash != a.contentHash
            // Keep its place in the order: only something new that pops the island (a new message, an incoming
            // call) moves to the front. Apps that re-post every second (recorders, downloads) used to become
            // "newest" each time and swap places with the activity beside them: a flicker (issue #2).
            // 1.4.63: a silenced ringing call stays silenced across
            // the calling app's re-posts (parser always posts
            // silenced=false); only CallSilencer clears it.
            val keepSilenced = old?.silenced == true && a.kind == Kind.CALL && a.incoming
            val merged = if (keepSilenced && !a.silenced) a.copy(silenced = true) else a
            cur + (a.id to if (old != null && !(a.peek && changed)) merged.copy(updatedAt = old.updatedAt) else merged)
        }
        // An incoming call always pops, even if an identical-looking call activity was already
        // sitting there (same caller, same hash) or one peeked moments ago: with heads-up off
        // this is the only ringing UI, so de-duplication must not swallow it.
        val forceCallPeek = a.kind == Kind.CALL && a.incoming && !wasIncoming
        // A dismissed identity never peeks again; a new identity (new message in
        // the same chat -> new hash) clears the dismissal and peeks normally.
        if (a.peek && !isDismissed(a) && (forceCallPeek || (changed && !recentlyPeeked(a)))) _peeks.tryEmit(a.id)
        CallSilencer.onActivitiesChanged()
        if (a.expiresAt > 0) {
            val delay = (a.expiresAt - System.currentTimeMillis()).coerceAtLeast(0) + 30
            handler.postDelayed({ expire(a.id) }, delay)
        }
    }

    private val peekedAt = HashMap<String, Long>()

    /**
     * Dismissals live here, not in the overlay, and outlive the activity itself:
     * a notification the user swiped away must not resurrect when the app
     * re-posts it after the island copy expired. Keyed by id, valued by the
     * dismissed content hash + time; a different hash is a new message.
     */
    private val dismissedAt = HashMap<String, Pair<Int, Long>>()

    @Synchronized fun dismiss(id: String, contentHash: Int) {
        pruneDismissed(); dismissedAt[id] = contentHash to System.currentTimeMillis()
    }
    @Synchronized fun clearDismissals() = dismissedAt.clear()
    @Synchronized fun hasDismissals(): Boolean { pruneDismissed(); return dismissedAt.isNotEmpty() }
    @Synchronized fun isDismissed(a: IslandActivity): Boolean {
        pruneDismissed()
        val d = dismissedAt[a.id] ?: return false
        if (d.first == a.contentHash) return true
        dismissedAt.remove(a.id); return false
    }
    private fun pruneDismissed() {
        val now = System.currentTimeMillis()
        dismissedAt.entries.removeAll { now - it.value.second > PeekDedupe.WINDOW_MS }
    }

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
        // Do not refresh the timestamp on a duplicate: an app re-posting the
        // same old notification must not keep extending its own suppression
        // window, and must never re-peek within the window either.
        if (!dup) peekedAt[sig] = now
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
        CallSilencer.onActivitiesChanged()
    }

    fun removeWhere(predicate: (IslandActivity) -> Boolean) {
        heldIds.removeAll { id -> _activities.value[id]?.let(predicate) == true }
        _activities.update { cur -> cur.filterValues { !predicate(it) } }
        CallSilencer.onActivitiesChanged()
    }

    fun get(id: String): IslandActivity? = _activities.value[id]
}

/** Pure helper (unit-tested). */
object PeekDedupe {
    // Long enough that an old notification re-posted by its app (update,
    // read-receipt refresh, shade reshuffle) does not peek a second time.
    // A genuinely new message has a new content hash, so it is unaffected.
    const val WINDOW_MS = 6 * 60 * 60 * 1000L
    fun signature(pkg: String, title: CharSequence?, text: CharSequence?, contentHash: Int = 0): String =
        pkg + "|" + title?.toString()?.trim()?.lowercase() + "|" + text?.toString()?.trim()?.lowercase() + "|" + contentHash
}
