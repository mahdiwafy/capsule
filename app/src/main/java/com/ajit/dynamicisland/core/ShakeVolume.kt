package com.ajit.dynamicisland.core

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
import android.os.PowerManager
import kotlin.math.sqrt

/**
 * Shake detection, pure Kotlin (unit-tested).
 *
 * A shake is two strong acceleration peaks within [WINDOW_MS], separated by a
 * valley (the phone reversing direction). One peak alone — a bump, a step, the
 * phone being put down — never triggers, and walking peaks (~1.2-1.5 g) stay
 * well under every threshold. After a trigger, [COOLDOWN_MS] of silence so one
 * shake shows the volume panel once instead of machine-gunning it.
 *
 * Sensitivity: 1 = hard shake only, 2 = normal, 3 = light shake.
 */
class ShakeDetector(sensitivity: Int = 2) {
    var sensitivity: Int = sensitivity.coerceIn(1, 3)
        set(v) { field = v.coerceIn(1, 3); reset() }

    private val thresholdG: Float get() = when (sensitivity) {
        1 -> 3.4f
        3 -> 2.3f
        else -> 2.8f
    }

    private var firstPeakAt = -1L
    private var sawValley = false
    private var lastTriggerAt = Long.MIN_VALUE / 2

    fun reset() {
        firstPeakAt = -1L
        sawValley = false
    }

    /** Feed one accelerometer sample (m/s², gravity included). True = shake. */
    fun feed(x: Float, y: Float, z: Float, atMs: Long): Boolean {
        if (atMs - lastTriggerAt < COOLDOWN_MS) return false
        val g = sqrt(x * x + y * y + z * z) / GRAVITY
        if (firstPeakAt < 0L) {
            if (g >= thresholdG) { firstPeakAt = atMs; sawValley = false }
            return false
        }
        if (atMs - firstPeakAt > WINDOW_MS) {
            // Too slow to be one shake: this sample may start a new one.
            firstPeakAt = if (g >= thresholdG) atMs else -1L
            sawValley = false
            return false
        }
        if (g < VALLEY_G) sawValley = true
        if (sawValley && g >= thresholdG * SECOND_PEAK_RATIO) {
            lastTriggerAt = atMs
            reset()
            return true
        }
        return false
    }

    companion object {
        const val GRAVITY = 9.81f
        const val WINDOW_MS = 700L
        const val COOLDOWN_MS = 1_500L
        private const val VALLEY_G = 1.4f
        private const val SECOND_PEAK_RATIO = 0.75f
    }
}

/**
 * poni34, ported from Wafy's MacroDroid macro: shake the phone and Android's
 * own volume panel appears (FLAG_SHOW_UI), so the physical volume buttons can
 * rest. No custom slider.
 *
 * Battery: the accelerometer is registered only while the screen is on AND
 * the phone is unlocked (a shake in a pocket, screen off or locked, does
 * nothing and costs nothing), at 25 Hz — the lowest rate that still catches
 * both peaks of a shake responsively. No wakelock anywhere.
 */
class ShakeVolumeMonitor(private val ctx: Context, private val prefs: Prefs) : SensorEventListener {
    private val sensors = ctx.getSystemService(SensorManager::class.java)
    private val detector = ShakeDetector(prefs.shakeSensitivity)
    private var registered = false
    private var started = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_SCREEN_OFF -> unregister()
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> refresh()
            }
        }
    }

    fun start() {
        if (started) return
        started = true
        ctx.registerReceiver(screenReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        })
        refresh()
    }

    fun stop() {
        if (!started) return
        started = false
        unregister()
        try { ctx.unregisterReceiver(screenReceiver) } catch (_: Exception) {}
    }

    /** Settings changed (on/off, sensitivity) or screen state changed. */
    fun refresh() {
        if (!started) return
        detector.sensitivity = prefs.shakeSensitivity
        val interactive = ctx.getSystemService(PowerManager::class.java)?.isInteractive == true
        val locked = ctx.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        if (prefs.shakeVolume && interactive && !locked) register() else unregister()
    }

    private fun register() {
        if (registered) return
        val accel = sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        detector.reset()
        registered = sensors.registerListener(this, accel, SAMPLE_PERIOD_US)
    }

    private fun unregister() {
        if (!registered) return
        registered = false
        detector.reset()
        try { sensors?.unregisterListener(this) } catch (_: Exception) {}
    }

    override fun onSensorChanged(event: SensorEvent) {
        val v = event.values
        if (v.size < 3) return
        // event.timestamp is ns since boot; detector works in ms.
        if (detector.feed(v[0], v[1], v[2], event.timestamp / 1_000_000L)) showVolumePanel()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun showVolumePanel() {
        val am = ctx.getSystemService(AudioManager::class.java) ?: return
        try {
            // ADJUST_SAME: show the system panel without changing the volume.
            am.adjustSuggestedStreamVolume(
                AudioManager.ADJUST_SAME,
                AudioManager.USE_DEFAULT_STREAM_TYPE,
                AudioManager.FLAG_SHOW_UI,
            )
            Haptics.play(ctx, Haptics.Moment.TAP, prefs.hapticIntensity)
        } catch (_: Exception) {
        }
    }

    companion object {
        /** 25 Hz: below SENSOR_DELAY_GAME (50 Hz), above SENSOR_DELAY_UI (~15 Hz, misses peaks). */
        const val SAMPLE_PERIOD_US = 40_000
    }
}
