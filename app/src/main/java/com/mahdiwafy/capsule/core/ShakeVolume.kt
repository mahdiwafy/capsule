package com.mahdiwafy.capsule.core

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
 * Flick detection, pure Kotlin (unit-tested). Recalibrated in 1.1.0: the old
 * detector needed two total-acceleration peaks (2.3 g even on Light), which
 * meant shaking hard enough to rattle the camera OIS. Now ONE fast sideways
 * flick is enough.
 *
 * How: gravity is estimated with a low-pass filter and subtracted, leaving
 * linear acceleration. A flick is a quick linear peak mostly perpendicular
 * to gravity (sideways, not vertical bobbing), reached with high jerk
 * (acceleration change per second), followed within [WINDOW_MS] by a
 * reversal — acceleration pointing back along the peak direction as the
 * hand stops/returns. Guards against false triggers:
 *  - walking bobs along gravity and is continuous: the perpendicular rule
 *    plus a quiet-baseline gate (no candidate while already moving) reject it;
 *  - a single bump never reverses, so it never triggers;
 *  - pocket use is already impossible: the monitor only listens while the
 *    screen is on and unlocked;
 *  - [COOLDOWN_MS] after a trigger, so one flick shows the panel once.
 *
 * Sensitivity presets (linear peak / reversal / jerk):
 *  1 Hard   10.5 / 6.0 m/s², 105 m/s³ — a deliberate strong shake
 *  2 Normal  7.0 / 4.0 m/s²,  70 m/s³ — an easy flick (default)
 *  3 Light   4.8 / 2.6 m/s²,  50 m/s³ — a gentle flick, far below the old
 *            2.3 g two-peak requirement
 */
class ShakeDetector(sensitivity: Int = 2) {
    var sensitivity: Int = sensitivity.coerceIn(1, 3)
        set(v) { field = v.coerceIn(1, 3); reset() }

    private data class Preset(val peak: Float, val reverse: Float, val jerk: Float)
    private val preset: Preset get() = when (sensitivity) {
        1 -> Preset(10.5f, 6f, 105f)
        3 -> Preset(4.8f, 2.6f, 50f)
        else -> Preset(7f, 4f, 70f)
    }

    // Gravity estimate (low-pass); null until the first sample.
    private var gx = 0f; private var gy = 0f; private var gz = 0f
    private var haveGravity = false
    private var lastAt = -1L
    private var prevLx = 0f; private var prevLy = 0f; private var prevLz = 0f
    private var havePrev = false
    /** EMA of linear magnitude while idle: high while walking/moving. */
    private var baseline = 0f

    // Candidate flick state.
    private var candStart = -1L
    private var peakX = 0f; private var peakY = 0f; private var peakZ = 0f
    private var peakMag = 0f
    private var maxJerk = 0f

    private var lastTriggerAt = Long.MIN_VALUE / 2

    fun reset() {
        candStart = -1L; peakMag = 0f; maxJerk = 0f
        haveGravity = false; havePrev = false; baseline = 0f; lastAt = -1L
    }

    /** Feed one accelerometer sample (m/s², gravity included). True = flick. */
    fun feed(x: Float, y: Float, z: Float, atMs: Long): Boolean {
        if (!haveGravity) {
            gx = x; gy = y; gz = z; haveGravity = true; lastAt = atMs
            return false
        }
        val dtMs = (atMs - lastAt).coerceIn(1L, 200L)
        lastAt = atMs
        // Freeze gravity during a candidate so the flick itself does not
        // drag the estimate (and shrink its own linear acceleration).
        if (candStart < 0L) {
            val a = dtMs / (dtMs + GRAVITY_TAU_MS)
            gx += a * (x - gx); gy += a * (y - gy); gz += a * (z - gz)
        }
        val lx = x - gx; val ly = y - gy; val lz = z - gz
        val mag = sqrt(lx * lx + ly * ly + lz * lz)
        val jerk = if (havePrev) {
            val dx = lx - prevLx; val dy = ly - prevLy; val dz = lz - prevLz
            sqrt(dx * dx + dy * dy + dz * dz) / (dtMs / 1000f)
        } else 0f
        prevLx = lx; prevLy = ly; prevLz = lz; havePrev = true

        if (atMs - lastTriggerAt < COOLDOWN_MS) { candStart = -1L; return false }
        val p = preset

        if (candStart < 0L) {
            // Start a candidate only from a fairly quiet hold (not walking)
            // and only for a mostly-sideways push (not vertical bobbing).
            if (mag >= p.peak * START_RATIO && baseline < QUIET_BASELINE && isSideways(lx, ly, lz, mag)) {
                candStart = atMs; peakX = lx; peakY = ly; peakZ = lz; peakMag = mag; maxJerk = jerk
            } else {
                baseline += BASELINE_ALPHA * (mag - baseline)
            }
            return false
        }

        if (atMs - candStart > WINDOW_MS) {
            candStart = -1L; peakMag = 0f; maxJerk = 0f
            baseline += BASELINE_ALPHA * (mag - baseline)
            return false
        }
        if (jerk > maxJerk) maxJerk = jerk
        if (mag > peakMag) { peakMag = mag; peakX = lx; peakY = ly; peakZ = lz }

        // Reversal: acceleration now points back along the peak direction.
        val projection = if (peakMag > 0f) (lx * peakX + ly * peakY + lz * peakZ) / peakMag else 0f
        if (peakMag >= p.peak && projection <= -p.reverse && maxJerk >= p.jerk) {
            lastTriggerAt = atMs
            candStart = -1L; peakMag = 0f; maxJerk = 0f
            return true
        }
        return false
    }

    /** Peak direction mostly perpendicular to gravity (a sideways flick). */
    private fun isSideways(lx: Float, ly: Float, lz: Float, mag: Float): Boolean {
        val gMag = sqrt(gx * gx + gy * gy + gz * gz)
        if (gMag < 1f || mag < 0.1f) return false
        val cos = kotlin.math.abs((lx * gx + ly * gy + lz * gz) / (mag * gMag))
        return cos < MAX_GRAVITY_COS
    }

    companion object {
        const val GRAVITY = 9.81f
        const val WINDOW_MS = 500L
        const val COOLDOWN_MS = 1_500L
        private const val GRAVITY_TAU_MS = 300f
        private const val START_RATIO = 0.45f
        private const val QUIET_BASELINE = 2.2f
        private const val BASELINE_ALPHA = 0.08f
        private const val MAX_GRAVITY_COS = 0.65f
    }
}

/**
 * poni34, ported from Wafy's MacroDroid macro: flick the phone and Android's
 * own volume panel appears (FLAG_SHOW_UI), so the physical volume buttons can
 * rest. No custom slider.
 *
 * Battery: the accelerometer is registered only while the screen is on AND
 * the phone is unlocked (a shake in a pocket, screen off or locked, does
 * nothing and costs nothing), at 25 Hz — the lowest rate that still catches
 * a flick responsively. No wakelock anywhere.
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
