package com.mahdiwafy.capsule.core

/**
 * Pure decisions for silencing a ringing call (1.4.63).
 *
 * Research (2026-12-31): TelecomManager.silenceRinger() is the exact
 * system "volume-key during ringing" behaviour, but it requires
 * MODIFY_PHONE_STATE (signature/privileged) or the default-dialer
 * role — Capsule has neither, so the call throws SecurityException
 * on stock One UI and is only attempted as a best-effort first layer.
 * The layer that works for a normal app is the notification
 * listener's interruption filter: requestInterruptionFilter(
 * INTERRUPTION_FILTER_ALARMS) is DND "alarms only" — cellular
 * ringtone + vibration stop, alarms still sound, the call itself
 * keeps ringing in Telecom (CALL_STATE_RINGING, caller hears
 * ringback until carrier/app timeout = missed call). The previous
 * filter is restored the moment the call stops ringing (answered,
 * ended, missed). Ring-stream mute is an extra layer for VoIP apps
 * that play their own ringtone on STREAM_RING; an app vibrating via
 * its own Vibrator call cannot be stopped by any public API.
 */
object CallSilenceLogic {
    // Mirrors NotificationManager.INTERRUPTION_FILTER_* (pure, no Android).
    const val FILTER_UNKNOWN = 0
    const val FILTER_ALL = 1
    const val FILTER_PRIORITY = 2
    const val FILTER_NONE = 3
    const val FILTER_ALARMS = 4

    enum class Layer { TELECOM_SILENCE_RINGER, LISTENER_DND_ALARMS, RINGER_MODE_SILENT, RING_STREAM_MUTE }

    /**
     * Layers to apply, in order. Telecom is always attempted (free if
     * Capsule ever holds the dialer role). Listener DND is the main
     * layer; ringer-mode silent only when there is no listener (it
     * needs notification-policy access and changes a global mode).
     * Ring-stream mute always rides along for VoIP ringtones.
     */
    fun layers(listenerConnected: Boolean, policyAccess: Boolean): List<Layer> = buildList {
        add(Layer.TELECOM_SILENCE_RINGER)
        if (listenerConnected) add(Layer.LISTENER_DND_ALARMS)
        else if (policyAccess) add(Layer.RINGER_MODE_SILENT)
        add(Layer.RING_STREAM_MUTE)
    }

    /** Filter to restore afterwards: whatever the user had, never
     *  force ALL over a DND the user set themselves. */
    fun restoreFilter(previousFilter: Int): Int =
        if (previousFilter == FILTER_UNKNOWN) FILTER_ALL else previousFilter

    /** Restore as soon as the silenced call is no longer ringing
     *  (answered -> incoming=false, ended/missed -> gone). A different
     *  new ringing call does not keep the old silence alive. */
    fun shouldRestore(silencedId: String?, activities: Collection<IslandActivity>): Boolean {
        if (silencedId == null) return false
        val a = activities.firstOrNull { it.id == silencedId } ?: return true
        return !(a.kind == Kind.CALL && a.incoming)
    }
}
