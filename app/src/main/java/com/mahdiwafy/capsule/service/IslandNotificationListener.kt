package com.mahdiwafy.capsule.service

import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.mahdiwafy.capsule.core.IslandRepository
import com.mahdiwafy.capsule.core.Kind
import com.mahdiwafy.capsule.core.MediaTracker
import com.mahdiwafy.capsule.core.NotificationParser
import com.mahdiwafy.capsule.core.Prefs
import com.mahdiwafy.capsule.core.inbox.InboxStore

/** Feeds notifications (messages, calls, timers, navigation, progress) and media sessions to the island. */
class IslandNotificationListener : NotificationListenerService() {

    private lateinit var prefs: Prefs
    private var media: MediaTracker? = null

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
    }

    private val handler = android.os.Handler(android.os.Looper.getMainLooper())

    /**
     * Safety net (issue #2): every 15 seconds, drop island items whose notification is gone. A missed
     * "removed" callback (some skins skip it for ongoing notifications, or after the listener rebinds)
     * left a recording timer running in the island after the recording had stopped.
     */
    // Keys seen at the last restore pass + how many reconcile ticks since connect.
    // After a reboot the listener often connects BEFORE the system has repopulated
    // the shade (hotspot/GoFood notifications appear seconds later), and the old
    // one-shot restore in onListenerConnected saw an empty list and never retried:
    // the ongoing/persistent/live state simply never came back. Reconcile now
    // also re-adds, not only removes.
    private var lastRestoreKeys: Set<String>? = null
    private var ticksSinceConnect = 0
    private var emptyTicks = 0
    private var connectedAt = 0L

    /**
     * Rebuild ongoing/persistent/live state (hotspot, GoFood, timer, navigation,
     * progress, call) from notifications already in the shade. Quiet: peek=false
     * for everything except a ringing call, and old messages/generic/payment
     * notifications are never restored, so nothing re-announces after a reboot.
     * Dismissed identities stay hidden (overlay filters isDismissed) and peek
     * dedupe is untouched because restored items do not peek.
     */
    private fun restoreActive(active: Array<StatusBarNotification>) {
        active.forEach { sbn ->
            val a = try { NotificationParser.parse(this, sbn, prefs) } catch (_: Exception) { null }
                ?: return@forEach
            if (a.kind == Kind.MESSAGE || a.kind == Kind.GENERIC || a.kind == Kind.SYSTEM) return@forEach
            if (a.kind == Kind.CALL)
                IslandRepository.removeWhere { it.kind == Kind.CALL && it.packageName == a.packageName && it.id != a.id }
            IslandRepository.upsert(if (a.kind == Kind.CALL && a.incoming) a else a.copy(peek = false))
        }
    }

    private val reconcile = object : Runnable {
        override fun run() {
            try {
                val active = activeNotifications
                if (active != null) {
                    val live = active.mapTo(HashSet()) { "n:" + it.key }
                    ticksSinceConnect++
                    // Restore when the set of active keys changes (boot shade
                    // repopulation, a state notification appearing late).
                    // 1.4.13 perf: this used to re-parse EVERY active
                    // notification (icons, avatars, actions) every 5 s for
                    // the first 5 minutes after each connect even when the
                    // key set was identical; unchanged keys now restore at
                    // most once a minute in that window as a safety net.
                    val bootWindow = System.currentTimeMillis() - connectedAt < 5 * 60_000L
                    if (live != lastRestoreKeys || (bootWindow && ticksSinceConnect % 12 == 0)) {
                        restoreActive(active)
                        lastRestoreKeys = live
                        try { media?.refresh() } catch (_: Exception) {}
                    }
                    // An empty list right after boot is usually "system not
                    // ready yet", not "everything ended": only trust it after
                    // several consecutive empty ticks, so a transient empty
                    // shade cannot wipe restored ongoing state.
                    if (live.isEmpty()) emptyTicks++ else emptyTicks = 0
                    if (live.isNotEmpty() || emptyTicks >= 3) IslandRepository.removeWhere { a ->
                        a.id.startsWith("n:") && a.id !in live && a.id.removePrefix("n:") !in movedKeys && a.expiresAt == 0L
                    }
                }
            } catch (_: Exception) {}
            handler.postDelayed(this, nextReconcileMs())
        }
    }

    /**
     * poni34 battery: reconcile is a safety net (removal callbacks + posted
     * events do the real work), so it does not need a fixed 5 s cadence.
     * 5 s only while the shade repopulates after connect/boot (poni23);
     * then 15 s while an ongoing notification lives in the island (a missed
     * removal would linger), else 60 s. Uptime-based: never wakes the CPU.
     */
    private fun nextReconcileMs(): Long {
        if (System.currentTimeMillis() - connectedAt < 5 * 60_000L) return 5_000
        val ongoing = IslandRepository.activities.value.values.any { it.id.startsWith("n:") && it.expiresAt == 0L }
        return if (ongoing) 15_000 else 60_000
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        connected = true
        instance = this
        connectedAt = System.currentTimeMillis()
        ticksSinceConnect = 0
        emptyTicks = 0
        lastRestoreKeys = null
        handler.removeCallbacks(reconcile)
        media = MediaTracker(this, ComponentName(this, IslandNotificationListener::class.java), prefs).also { it.start() }
        // Pick up things already running (hotspot, GoFood, a timer, navigation)
        // but don't re-announce old messages. Right after boot this list is
        // often still empty, so reconcile keeps retrying (see above).
        try { activeNotifications?.let { restoreActive(it); lastRestoreKeys = it.mapTo(HashSet()) { sbn -> "n:" + sbn.key } } } catch (_: Exception) {}
        handler.postDelayed(reconcile, 2_000)
    }

    override fun onListenerDisconnected() {
        connected = false
        if (instance === this) instance = null
        // Never strand the phone in the silence DND if the listener
        // that requested it goes away mid-ring.
        com.mahdiwafy.capsule.core.CallSilencer.restore()
        handler.removeCallbacks(reconcile)
        media?.stop(); media = null
        IslandRepository.removeWhere { it.id.startsWith("n:") }
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        if (sbn.packageName != packageName) prefs.markSeen(sbn.packageName)
        var a = try { NotificationParser.parse(this, sbn, prefs) } catch (e: Exception) { null }
        // 1.4.66: a message group summary whose real child is already
        // in the shade never enters the island (no double pop). The
        // repository guard covers the reverse order / races. A
        // summary with no child still shows (1.4.60).
        if (a != null && a.kind == Kind.MESSAGE && a.isGroupSummary) {
            val childActive = try {
                activeNotifications?.any { other ->
                    other.key != sbn.key && other.packageName == sbn.packageName &&
                        other.notification.category == android.app.Notification.CATEGORY_MESSAGE &&
                        (other.notification.flags and
                            android.app.Notification.FLAG_GROUP_SUMMARY) == 0 &&
                        (a.groupKey == null || other.groupKey == null ||
                            other.groupKey == a.groupKey)
                } == true
            } catch (_: Exception) { false }
            if (childActive) a = null
        }
        // Silent / low-importance notifications still show in the island, but don't pop it open.
        if (a != null && a.peek && a.kind == com.mahdiwafy.capsule.core.Kind.GENERIC) {
            val r = Ranking()
            if (currentRanking?.getRanking(sbn.key, r) == true && r.importance <= android.app.NotificationManager.IMPORTANCE_LOW) {
                a = a.copy(peek = false, expiresAt = System.currentTimeMillis() + 4000)
            }
        }
        com.mahdiwafy.capsule.core.IslandDebug.lastNotification =
            "${sbn.packageName} cat=${sbn.notification?.category} → ${a?.kind ?: "ignored"}" 
        if (a != null) {
            // One call per app: if the app re-posts the call under a new key (ringing -> ongoing),
            // drop the orphaned copy so a finished call cannot linger in the island.
            if (a.kind == com.mahdiwafy.capsule.core.Kind.CALL)
                IslandRepository.removeWhere { it.kind == com.mahdiwafy.capsule.core.Kind.CALL && it.packageName == a.packageName && it.id != a.id }
            IslandRepository.upsert(a)
        } else if (sbn.key !in movedKeys) {
            IslandRepository.remove("n:" + sbn.key)
            // A call notification that no longer parses as a call means the call is over.
            val n0 = sbn.notification
            if (n0?.category == android.app.Notification.CATEGORY_CALL || n0?.fullScreenIntent != null)
                IslandRepository.removeWhere { it.kind == com.mahdiwafy.capsule.core.Kind.CALL && it.packageName == sbn.packageName }
        }

        // Keep it in the Inbox until the user clears it.
        try { InboxStore.capture(this, sbn, prefs) } catch (_: Exception) {}

        // "Move to island": for apps the user picked, take the notification out of the shade so it
        // isn't shown twice. It stays in the island and the Inbox; its tap/reply actions keep working.
        val n = sbn.notification
        if (a != null && sbn.packageName in prefs.moveApps() && n != null && sbn.isClearable &&
            (n.flags and android.app.Notification.FLAG_ONGOING_EVENT) == 0 && a.kind != com.mahdiwafy.capsule.core.Kind.CALL && a.kind != com.mahdiwafy.capsule.core.Kind.LIVE
        ) {
            movedKeys += sbn.key
            try { cancelNotification(sbn.key) } catch (_: Exception) { movedKeys -= sbn.key }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn ?: return
        // We removed it ourselves ("move to island"): keep showing it until it expires.
        if (movedKeys.remove(sbn.key)) return
        IslandRepository.remove("n:" + sbn.key)
        // Key mismatch guard: removing a call notification clears that app's call activity
        // even if it was stored under a different key than the one being removed.
        val n0 = sbn.notification
        if (n0?.category == android.app.Notification.CATEGORY_CALL || n0?.fullScreenIntent != null)
            IslandRepository.removeWhere { it.kind == com.mahdiwafy.capsule.core.Kind.CALL && it.packageName == sbn.packageName }
        InboxStore.liveIntents.remove(sbn.key)
    }

    private val movedKeys: MutableSet<String> = java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap())

    companion object {
        @Volatile var connected = false
            private set
        /** Live listener for CallSilencer's interruption-filter layer. */
        @Volatile var instance: IslandNotificationListener? = null
            private set
    }
}
