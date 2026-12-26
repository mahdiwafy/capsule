package com.mahdiwafy.capsule.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.res.Configuration
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import com.mahdiwafy.capsule.core.IslandRepository
import com.mahdiwafy.capsule.core.IslandTools
import com.mahdiwafy.capsule.core.Prefs
import com.mahdiwafy.capsule.core.SystemEventMonitor
import com.mahdiwafy.capsule.ui.IslandOverlay
import com.mahdiwafy.capsule.ui.onInboxChanged
import com.mahdiwafy.capsule.ui.refresh
import com.mahdiwafy.capsule.ui.onPeek
import com.mahdiwafy.capsule.ui.showVolume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Hosts the island window. An accessibility overlay is the only way for a normal app to draw
 * on top of the status bar / lock screen and to know which app is in the foreground.
 * We only listen to window-state changes; no screen content is read.
 */
class IslandAccessibilityService : AccessibilityService() {

    private lateinit var prefs: Prefs
    private var overlay: IslandOverlay? = null
    private var monitor: SystemEventMonitor? = null
    private val islandVolumeHandler: () -> Boolean = { overlay?.showVolume() == true }
    private var scope: CoroutineScope? = null
    private val ignoredPackages = mutableSetOf("com.android.systemui")

    /** Leaving to lock screen / turning screen off must not leave a stale
     *  foreground package suppressing that app's notifications. */
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_SCREEN_OFF, Intent.ACTION_USER_PRESENT -> overlay?.setForeground(null)
            }
        }
    }

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            Prefs.ISLAND_ON -> applyOnOff()
            Prefs.NOTE -> {}
            // Shake lives in its own foreground service (1.4.45);
            // a settings change just re-syncs that service.
            Prefs.SHAKE_VOLUME -> ShakeForegroundService.sync(this)
            else -> overlay?.onSettingsChanged()
        }
    }

    /** The master switch: remove the island window when off, put it back when on. The service keeps running so this is instant. */
    /** Building/attaching the overlay must never crash the service: a dead
     *  service is marked crashed by Android and the island silently never
     *  comes back (1.3.2 on the A51). Fail soft, stay bound, retry on the
     *  next toggle/settings change. */
    private fun createOverlay(): IslandOverlay? = try {
        IslandOverlay(this, prefs).also { it.attach() }
    } catch (e: Exception) {
        android.util.Log.e("Capsule", "overlay attach failed", e)
        null
    }

    private fun applyOnOff() {
        if (prefs.islandOn) {
            if (overlay == null) overlay = createOverlay()
        } else {
            overlay?.detach(); overlay = null
        }
        IslandToggleTile.refresh(this)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        // 1.3.6: a rebind without onDestroy used to leak the old shake
        // monitor/receivers and stack duplicates; clean up first so
        // exactly one sensor listener exists after any restart.
        if (monitor != null || overlay != null) cleanup()
        running = true
        prefs = Prefs(this)
        try {
            getSystemService(InputMethodManager::class.java)?.inputMethodList?.forEach { ignoredPackages += it.packageName }
        } catch (_: Exception) {}

        if (prefs.islandOn) overlay = createOverlay()
        IslandToggleTile.refresh(this)
        monitor = SystemEventMonitor(this, prefs).also { it.start() }
        // 1.4.45: shake is owned by ShakeForegroundService
        // (MacroDroid pattern), not this accessibility service.
        // Register the island panel as its preferred output and
        // make sure the service is running; if this accessibility
        // service dies, shake keeps firing via the system panel.
        ShakeVolumeBridge.register(islandVolumeHandler)
        ShakeForegroundService.sync(this)
        IslandTools.restore(this)
        com.mahdiwafy.capsule.core.modules.ModuleRegistry.start(this)

        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also { s ->
            s.launch { IslandRepository.activities.collect { overlay?.refresh() } }
            s.launch { IslandRepository.peeks.collect { overlay?.onPeek(it) } }
            s.launch { com.mahdiwafy.capsule.core.inbox.InboxStore.version.collect { overlay?.onInboxChanged() } }
            s.launch { com.mahdiwafy.capsule.core.modules.ModuleRegistry.tools.collect { overlay?.onSettingsChanged() } }
            s.launch {
                combine(IslandRepository.cameraInUse, IslandRepository.micInUse, IslandRepository.torchOn) { a, b, c -> Triple(a, b, c) }
                    .collect { overlay?.refresh() }
            }
        }
        prefs.sp.registerOnSharedPreferenceChangeListener(prefListener)
        registerReceiver(screenReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_USER_PRESENT)
        })
        // Ensure windows-changed delivery even if the installed config predates it.
        try {
            serviceInfo = serviceInfo.apply {
                eventTypes = eventTypes or AccessibilityEvent.TYPE_WINDOWS_CHANGED
                flags = flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            }
        } catch (_: Exception) {}
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString()
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                if (pkg == null) return
                if (pkg == "com.android.systemui") {
                    // Recents / shade / keyguard taking over means the previous
                    // app is no longer foreground; clear instead of going stale.
                    val cls = event.className?.toString()?.lowercase() ?: ""
                    if ("recent" in cls || "notificationshade" in cls || "keyguard" in cls ||
                        "lockscreen" in cls
                    ) overlay?.setForeground(null)
                    return
                }
                if (pkg in ignoredPackages) return
                overlay?.setForeground(pkg)
            }
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> {
                // 1.4.13 perf: bounds/title/layer changes fire constantly
                // (animations, scrolling, our own overlay morphs) and each
                // one cost a windows-list IPC. Foreground can only move on
                // ACTIVE/FOCUSED changes, so ignore the rest.
                if (event.windowChanges and (AccessibilityEvent.WINDOWS_CHANGE_ACTIVE or
                        AccessibilityEvent.WINDOWS_CHANGE_FOCUSED) == 0) return
                // Fresh active-window signal: trust the currently active
                // application window over the last window-state event.
                val active = try {
                    windows?.firstOrNull {
                        it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION &&
                            (it.isActive || it.isFocused)
                    }?.root?.packageName?.toString()
                } catch (_: Exception) { null }
                when {
                    active != null && active !in ignoredPackages -> overlay?.setForeground(active)
                    // Root unavailable (no content permission): an ACTIVE change
                    // for another package still tells us foreground moved.
                    pkg != null && pkg !in ignoredPackages &&
                        (event.windowChanges and AccessibilityEvent.WINDOWS_CHANGE_ACTIVE) != 0 ->
                        overlay?.setForeground(pkg)
                }
            }
        }
    }

    override fun onInterrupt() {}

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // 1.4.18: rotation must be instant — geometry/render only, not
        // the full settings path (cache clears + panel prewarm). The
        // DisplayListener in the overlay covers 90<->270 flips, which
        // may not produce a configuration change at all.
        overlay?.onConfigurationChanged()
    }

    override fun onDestroy() {
        cleanup()
        super.onDestroy()
    }

    private fun cleanup() {
        running = false
        try { prefs.sp.unregisterOnSharedPreferenceChangeListener(prefListener) } catch (_: Exception) {}
        try { unregisterReceiver(screenReceiver) } catch (_: Exception) {}
        scope?.cancel(); scope = null
        com.mahdiwafy.capsule.core.modules.ModuleRegistry.stop()
        monitor?.stop(); monitor = null
        // Deliberately NOT stopping ShakeForegroundService: shake
        // must survive this service (1.4.45).
        ShakeVolumeBridge.unregister(islandVolumeHandler)
        overlay?.detach(); overlay = null
    }

    companion object {
        @Volatile var running = false
            private set
    }
}
