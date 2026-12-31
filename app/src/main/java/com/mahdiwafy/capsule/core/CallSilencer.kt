package com.mahdiwafy.capsule.core

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.telecom.TelecomManager
import com.mahdiwafy.capsule.service.IslandNotificationListener

/**
 * Silences a ringing call without rejecting it (1.4.63, Wafy:
 * swipe up while ringing = silent, call keeps ringing quietly).
 * Layered, see CallSilenceLogic for the API research. State lives
 * here (not the overlay) so rotation/overlay restart cannot strand
 * the phone in DND: IslandRepository notifies every mutation and
 * the previous filter/ringer/stream state is restored as soon as
 * the call stops ringing. A slow watchdog re-checks in case a
 * removal callback is ever missed — it only re-arms while the call
 * is genuinely still ringing, so it can never un-silence early.
 *
 * Performance while left silent: no wakelock, no polling loop, no
 * extra rendering — one binder call to set the filter, then the
 * system simply does not play ringtone/vibration (saves the
 * speaker/vibrator power ringing would have used). The call stays
 * CALL_STATE_RINGING in Telecom until answered or the carrier/app
 * timeout turns it into a missed call, exactly like pressing the
 * volume key during ringing on stock One UI. Side effect of the
 * DND layer: other notifications are also quiet (alarms excepted)
 * for that ringing window only.
 */
object CallSilencer {
    private val handler = Handler(Looper.getMainLooper())
    private var appCtx: Context? = null
    private var silencedId: String? = null
    private var previousFilter = CallSilenceLogic.FILTER_UNKNOWN
    private var previousRingerMode: Int? = null
    private var ringMutedByUs = false
    private var dndByUs = false

    val isSilencing: Boolean get() = silencedId != null
    /** When the last silence restore ran (suppress the DND glimpse
     *  our own filter changes would otherwise pop, 1.4.63). */
    @Volatile var lastRestoreAt = 0L
        private set
    fun suppressDndGlimpse(): Boolean =
        isSilencing || System.currentTimeMillis() - lastRestoreAt < 3_000L
    fun isSilenced(id: String): Boolean = silencedId == id

    private val watchdog = object : Runnable {
        override fun run() {
            if (silencedId == null) return
            onActivitiesChanged()
            if (silencedId != null) handler.postDelayed(this, 30_000L)
        }
    }

    /** Silence [a] (must be ringing). Returns true if at least the
     *  DND/ringer layer was applied; the visual state is set either
     *  way so the island never pretends the call was rejected. */
    @Synchronized
    fun silence(ctx: Context, a: IslandActivity): Boolean {
        if (a.kind != Kind.CALL || !a.incoming) return false
        appCtx = ctx.applicationContext
        if (silencedId == a.id) return true
        // A previous silence for another call: restore first so the
        // saved previous-state below is the user's real state.
        if (silencedId != null) restoreLocked()
        silencedId = a.id
        val listener = IslandNotificationListener.instance
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val policyAccess = nm?.isNotificationPolicyAccessGranted == true
        var applied = false
        for (layer in CallSilenceLogic.layers(listener != null, policyAccess)) {
            when (layer) {
                CallSilenceLogic.Layer.TELECOM_SILENCE_RINGER -> try {
                    // Exact system behaviour IF Capsule ever holds the
                    // dialer role; SecurityException otherwise (stock
                    // One UI) — expected, the DND layer does the work.
                    ctx.getSystemService(TelecomManager::class.java)?.silenceRinger()
                    applied = true
                } catch (_: Exception) { }
                CallSilenceLogic.Layer.LISTENER_DND_ALARMS -> try {
                    previousFilter = listener!!.currentInterruptionFilter
                    listener.requestInterruptionFilter(
                        NotificationManager.INTERRUPTION_FILTER_ALARMS)
                    listener.requestListenerHints(
                        NotificationListenerService.HINT_HOST_DISABLE_CALL_EFFECTS)
                    dndByUs = true
                    applied = true
                } catch (_: Exception) { }
                CallSilenceLogic.Layer.RINGER_MODE_SILENT -> try {
                    val am = ctx.getSystemService(AudioManager::class.java)
                    if (am != null && am.ringerMode != AudioManager.RINGER_MODE_SILENT) {
                        previousRingerMode = am.ringerMode
                        am.ringerMode = AudioManager.RINGER_MODE_SILENT
                        applied = true
                    }
                } catch (_: Exception) { }
                CallSilenceLogic.Layer.RING_STREAM_MUTE -> try {
                    val am = ctx.getSystemService(AudioManager::class.java)
                    if (am != null && !am.isStreamMute(AudioManager.STREAM_RING)) {
                        am.adjustStreamVolume(
                            AudioManager.STREAM_RING, AudioManager.ADJUST_MUTE, 0)
                        ringMutedByUs = am.isStreamMute(AudioManager.STREAM_RING)
                    }
                } catch (_: Exception) { }
            }
        }
        // Visual state on the activity itself; IslandRepository
        // preserves it across the calling app's re-posts.
        IslandRepository.get(a.id)?.let {
            if (!it.silenced) IslandRepository.upsert(it.copy(silenced = true))
        }
        handler.removeCallbacks(watchdog)
        handler.postDelayed(watchdog, 30_000L)
        return applied
    }

    /** Called by IslandRepository after every mutation. */
    @Synchronized
    fun onActivitiesChanged() {
        if (silencedId == null) return
        if (CallSilenceLogic.shouldRestore(
                silencedId, IslandRepository.activities.value.values)) {
            restoreLocked()
        }
    }

    @Synchronized
    fun restore() = restoreLocked()

    private fun restoreLocked() {
        val id = silencedId ?: return
        silencedId = null
        lastRestoreAt = System.currentTimeMillis()
        handler.removeCallbacks(watchdog)
        val ctx = appCtx
        if (dndByUs) {
            dndByUs = false
            try {
                IslandNotificationListener.instance?.let { listener ->
                    listener.requestInterruptionFilter(
                        CallSilenceLogic.restoreFilter(previousFilter))
                    listener.requestListenerHints(0)
                }
            } catch (_: Exception) { }
            previousFilter = CallSilenceLogic.FILTER_UNKNOWN
        }
        if (ctx != null) {
            val am = ctx.getSystemService(AudioManager::class.java)
            previousRingerMode?.let { prev ->
                previousRingerMode = null
                try {
                    if (am != null && am.ringerMode == AudioManager.RINGER_MODE_SILENT)
                        am.ringerMode = prev
                } catch (_: Exception) { }
            }
            if (ringMutedByUs) {
                ringMutedByUs = false
                try {
                    if (am != null && am.isStreamMute(AudioManager.STREAM_RING))
                        am.adjustStreamVolume(
                            AudioManager.STREAM_RING, AudioManager.ADJUST_UNMUTE, 0)
                } catch (_: Exception) { }
            }
        }
        IslandRepository.get(id)?.let {
            if (it.silenced) IslandRepository.upsert(it.copy(silenced = false))
        }
    }
}
