package com.ajit.dynamicisland.service

import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.ajit.dynamicisland.core.IslandRepository
import com.ajit.dynamicisland.core.Kind
import com.ajit.dynamicisland.core.MediaTracker
import com.ajit.dynamicisland.core.NotificationParser
import com.ajit.dynamicisland.core.Prefs
import com.ajit.dynamicisland.core.inbox.InboxStore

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
    private val reconcile = object : Runnable {
        override fun run() {
            try {
                val live = activeNotifications?.mapTo(HashSet()) { "n:" + it.key }
                if (live != null) IslandRepository.removeWhere { a ->
                    a.id.startsWith("n:") && a.id !in live && a.id.removePrefix("n:") !in movedKeys && a.expiresAt == 0L
                }
            } catch (_: Exception) {}
            handler.postDelayed(this, 5_000)
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        connected = true
        handler.removeCallbacks(reconcile)
        handler.postDelayed(reconcile, 5_000)
        media = MediaTracker(this, ComponentName(this, IslandNotificationListener::class.java), prefs).also { it.start() }
        // Pick up things already running (a timer, a download, navigation) but don't re-announce old messages.
        try {
            activeNotifications?.forEach { sbn ->
                NotificationParser.parse(this, sbn, prefs)?.let {
                    // A ringing call picked up on rebind must still pop; everything else stays quiet.
                    if (it.kind != Kind.MESSAGE && it.kind != Kind.GENERIC)
                        IslandRepository.upsert(if (it.kind == Kind.CALL && it.incoming) it else it.copy(peek = false))
                }
            }
        } catch (_: Exception) {}
    }

    override fun onListenerDisconnected() {
        connected = false
        handler.removeCallbacks(reconcile)
        media?.stop(); media = null
        IslandRepository.removeWhere { it.id.startsWith("n:") }
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        if (sbn.packageName != packageName) prefs.markSeen(sbn.packageName)
        var a = try { NotificationParser.parse(this, sbn, prefs) } catch (e: Exception) { null }
        // Silent / low-importance notifications still show in the island, but don't pop it open.
        if (a != null && a.peek && a.kind == com.ajit.dynamicisland.core.Kind.GENERIC) {
            val r = Ranking()
            if (currentRanking?.getRanking(sbn.key, r) == true && r.importance <= android.app.NotificationManager.IMPORTANCE_LOW) {
                a = a.copy(peek = false, expiresAt = System.currentTimeMillis() + 4000)
            }
        }
        com.ajit.dynamicisland.core.IslandDebug.lastNotification =
            "${sbn.packageName} cat=${sbn.notification?.category} → ${a?.kind ?: "ignored"}" 
        if (a != null) {
            // One call per app: if the app re-posts the call under a new key (ringing -> ongoing),
            // drop the orphaned copy so a finished call cannot linger in the island.
            if (a.kind == com.ajit.dynamicisland.core.Kind.CALL)
                IslandRepository.removeWhere { it.kind == com.ajit.dynamicisland.core.Kind.CALL && it.packageName == a.packageName && it.id != a.id }
            IslandRepository.upsert(a)
        } else if (sbn.key !in movedKeys) {
            IslandRepository.remove("n:" + sbn.key)
            // A call notification that no longer parses as a call means the call is over.
            val n0 = sbn.notification
            if (n0?.category == android.app.Notification.CATEGORY_CALL || n0?.fullScreenIntent != null)
                IslandRepository.removeWhere { it.kind == com.ajit.dynamicisland.core.Kind.CALL && it.packageName == sbn.packageName }
        }

        // Keep it in the Inbox until the user clears it.
        try { InboxStore.capture(this, sbn, prefs) } catch (_: Exception) {}

        // "Move to island": for apps the user picked, take the notification out of the shade so it
        // isn't shown twice. It stays in the island and the Inbox; its tap/reply actions keep working.
        val n = sbn.notification
        if (a != null && sbn.packageName in prefs.moveApps() && n != null && sbn.isClearable &&
            (n.flags and android.app.Notification.FLAG_ONGOING_EVENT) == 0 && a.kind != com.ajit.dynamicisland.core.Kind.CALL && a.kind != com.ajit.dynamicisland.core.Kind.LIVE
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
            IslandRepository.removeWhere { it.kind == com.ajit.dynamicisland.core.Kind.CALL && it.packageName == sbn.packageName }
        InboxStore.liveIntents.remove(sbn.key)
    }

    private val movedKeys: MutableSet<String> = java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap())

    companion object {
        @Volatile var connected = false
            private set
    }
}
