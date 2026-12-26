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
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import kotlin.math.sqrt

/**
 * Flick detection, pure Kotlin (unit-tested). Recalibrated in 1.1.0, and
 * again in 1.2.0 after real use: the gesture is MacroDroid's "shake
 * sideways" — phone upright, one fast tilt/hentakan to ONE side (usually
 * left, held in the right hand), not a wiggle back and forth.
 *
 * Two ways to fire, both starting from a quiet hold:
 *  1. Roll flick (1.2.0): a fast one-sided sideways tilt. Gravity is
 *     estimated with a low-pass filter and frozen once a candidate starts;
 *     the tilt shows up as lateral (x) linear acceleration with high jerk,
 *     and — the part a bump cannot fake — the phone's gravity direction
 *     ends up rotated by [Preset.rollAngle] or more and stays there for a
 *     couple of samples at ~1 g (tilted and held, or still tilted at the
 *     top of the hentakan). No reversal to the other side is required.
 *  2. Reversal flick (1.1.0): a sideways linear peak with high jerk
 *     followed within [WINDOW_MS] by acceleration back along the peak
 *     direction (flick out and snap back).
 *
 * Guards against false triggers:
 *  - walking bobs along gravity, sways only a few degrees and is
 *    continuous: the sideways rule, the roll-angle threshold and the
 *    quiet-baseline gate (no candidate while already moving) reject it;
 *  - a single bump never reverses and never leaves the phone tilted at
 *    ~1 g, so neither path fires;
 *  - a slow deliberate tilt reaches the angle but not the jerk;
 *  - pocket use is already impossible: the monitor only listens while the
 *    screen is on and unlocked;
 *  - [COOLDOWN_MS] after a trigger, so one flick shows the panel once.
 *
 * Sensitivity presets (reversal peak/reverse/jerk · roll peak/jerk/angle):
 *  1 Hard    9.5/5.5 m/s²,  90 m/s³ · 5.2 m/s², 52 m/s³, 32° — deliberate
 *  2 Normal  5.8/3.0 m/s²,  55 m/s³ · 3.4 m/s², 32 m/s³, 22° — easy flick
 *  3 Light   4.2/2.2 m/s²,  42 m/s³ · 2.9 m/s², 24 m/s³, 18° — truly light
 *
 * 1.4.36 reliability (Wafy: >75% of shakes did nothing): the roll path
 * required gravity along +y, so it was dead in landscape; it also needed
 * a stable 40 ms hold at the tilted angle, but a real flick snaps back
 * instead of holding, and the quiet-baseline gate decayed so slowly that
 * gaming motion blocked candidates long after. Roll is now orientation-
 * agnostic (lateral = screen-plane axis perpendicular to gravity), two
 * qualifying samples at the angle fire (no stability demand), thresholds
 * above are lower, baseline decays faster, cooldown is shorter. Walking /
 * bump / slow-tilt guards are unchanged in kind and unit-tested.
 */
class ShakeDetector(sensitivity: Int = 2) {
    var sensitivity: Int = sensitivity.coerceIn(1, 3)
        set(v) { val nv = v.coerceIn(1, 3); if (nv != field) { field = nv; reset() } }

    private data class Preset(
        val peak: Float, val reverse: Float, val jerk: Float,
        val rollPeak: Float, val rollJerk: Float, val rollAngle: Float, val rollRate: Float,
    )
    // Cached: feed() runs at 50 Hz, so no Preset allocation per sample.
    private val preset: Preset get() = PRESETS[sensitivity]

    // Gravity estimate (low-pass); null until the first sample.
    private var gx = 0f; private var gy = 0f; private var gz = 0f
    private var haveGravity = false
    private var lastAt = -1L
    private var prevLx = 0f; private var prevLy = 0f; private var prevLz = 0f
    private var havePrev = false
    /** EMA of linear magnitude while idle: high while walking/moving. */
    private var baseline = 0f
    private var lastStrongMotionAt = Long.MIN_VALUE / 2

    // Candidate flick state.
    private var candStart = -1L
    private var peakX = 0f; private var peakY = 0f; private var peakZ = 0f
    private var peakMag = 0f
    private var maxJerk = 0f
    /** When the first qualifying tilted sample landed (ms); -1 = none. */
    private var rollHoldSince = -1L
    private var rollHoldSamples = 0
    private var prevRollAngle = -1f
    private var maxRollRate = 0f
    private var maxGravityLinear = 0f

    private var lastTriggerAt = Long.MIN_VALUE / 2

    fun reset() {
        candStart = -1L; peakMag = 0f; maxJerk = 0f; rollHoldSince = -1L; rollHoldSamples = 0
        haveGravity = false; havePrev = false; baseline = 0f; lastAt = -1L; lastStrongMotionAt = Long.MIN_VALUE / 2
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
            // Only learn gravity from near-1 g, low-linear samples: a
            // starting tilt otherwise drags the estimate with it and
            // shrinks its own measured angle below threshold (a main
            // 1.4.36 miss), and walking bob pollutes it too.
            val raw0 = sqrt(x * x + y * y + z * z)
            val lin0 = sqrt((x - gx) * (x - gx) + (y - gy) * (y - gy) + (z - gz) * (z - gz))
            if (raw0 in (GRAVITY * 0.9f)..(GRAVITY * 1.1f) && lin0 < 2f) {
                val a = dtMs / (dtMs + GRAVITY_TAU_MS)
                gx += a * (x - gx); gy += a * (y - gy); gz += a * (z - gz)
            }
        }
        val lx = x - gx; val ly = y - gy; val lz = z - gz
        val mag = sqrt(lx * lx + ly * ly + lz * lz)
        val jerk = if (havePrev) {
            val dx = lx - prevLx; val dy = ly - prevLy; val dz = lz - prevLz
            sqrt(dx * dx + dy * dy + dz * dz) / (dtMs / 1000f)
        } else 0f
        prevLx = lx; prevLy = ly; prevLz = lz; havePrev = true
        if (mag >= STRONG_MOTION_MAG && candStart >= 0L) lastStrongMotionAt = atMs

        if (atMs - lastTriggerAt < COOLDOWN_MS) { candStart = -1L; return false }
        val p = preset

        if (candStart < 0L) {
            // Start a candidate only from a fairly quiet hold (not walking)
            // and only for a mostly-sideways push (not vertical bobbing).
            // Walking sway dips quiet between steps but had strong
            // motion <500 ms ago; a real flick starts from a quiet hold.
            if (mag >= minOf(p.peak, p.rollPeak) * START_RATIO && baseline < QUIET_BASELINE &&
                atMs - lastStrongMotionAt > STRONG_MOTION_QUIET_MS &&
                isSideways(lx, ly, lz, mag)) {
                candStart = atMs; peakX = lx; peakY = ly; peakZ = lz; peakMag = mag; maxJerk = jerk
                rollHoldSince = -1L; rollHoldSamples = 0; prevRollAngle = -1f; maxRollRate = 0f; maxGravityLinear = 0f
            } else {
                baseline += baselineAlpha(dtMs, mag) * (mag - baseline)
            }
            if (mag >= STRONG_MOTION_MAG) lastStrongMotionAt = atMs
            return false
        }

        if (atMs - candStart > WINDOW_MS) {
            candStart = -1L; peakMag = 0f; maxJerk = 0f; rollHoldSince = -1L; rollHoldSamples = 0
            baseline += baselineAlpha(dtMs, mag) * (mag - baseline)
            return false
        }
        if (jerk > maxJerk) maxJerk = jerk
        // Walking sway bobs along gravity (several m/s²); a pure tilt
        // only has the small chord component g(1-cos angle) there.
        val gMag0 = sqrt(gx * gx + gy * gy + gz * gz)
        if (gMag0 > 0.1f) {
            val alongG = kotlin.math.abs((lx * gx + ly * gy + lz * gz) / gMag0)
            if (alongG > maxGravityLinear) maxGravityLinear = alongG
        }
        if (mag > peakMag) { peakMag = mag; peakX = lx; peakY = ly; peakZ = lz }

        // Roll flick: one-sided sideways tilt, no reversal needed. The
        // phone must end up genuinely tilted — gravity direction rotated
        // past the preset angle, lateral (x) dominant, raw magnitude back
        // near 1 g — and stay there briefly. A bump's raw vector only
        // swings while its magnitude is far from 1 g, then returns upright.
        val rawMag = sqrt(x * x + y * y + z * z)
        val gMag = sqrt(gx * gx + gy * gy + gz * gz)
        val cosAngle = if (rawMag > 0.1f && gMag > 0.1f)
            ((x * gx + y * gy + z * gz) / (rawMag * gMag)).coerceIn(-1f, 1f) else 1f
        val angleDeg = Math.toDegrees(kotlin.math.acos(cosAngle.toDouble())).toFloat()
        if (prevRollAngle >= 0f) {
            val rate = kotlin.math.abs(angleDeg - prevRollAngle) / (dtMs / 1000f)
            if (rate > maxRollRate) maxRollRate = rate
        }
        prevRollAngle = angleDeg
        // Lateral axis follows orientation: portrait gravity is along y
        // and a sideways flick peaks in x; landscape gravity is along x
        // and the same screen-sideways flick peaks in y. The old code
        // hard-coded x + upright-y, so roll could never fire landscape.
        val lateralPeak = if (kotlin.math.abs(gy) >= kotlin.math.abs(gx)) peakX else peakY
        val lateral = peakMag > 0f && kotlin.math.abs(lateralPeak) >= LATERAL_RATIO * peakMag
        val inScreenPlane = gMag > 0.1f && kotlin.math.abs(gz) <= SCREEN_PLANE_RATIO * gMag
        if (peakMag >= p.rollPeak && maxJerk >= p.rollJerk && lateral && inScreenPlane &&
            angleDeg >= p.rollAngle && maxRollRate >= p.rollRate && maxGravityLinear <= GRAVITY * (1f - cosAngle) + MAX_GRAVITY_LINEAR_EXTRA && rawMag in (GRAVITY * 0.85f)..(GRAVITY * 1.15f)) {
            // Two qualifying samples at the angle fire — a real flick
            // snaps back, it does not hold still for 40 ms (the old
            // stable-hold demand was the main miss). A deep overshoot
            // (angle well past threshold) fires on one sample. Samples
            // must be consecutive-qualifying: a bump swinging through
            // with raw magnitude far from 1 g resets the count.
            if (rollHoldSince < 0L) { rollHoldSince = atMs; rollHoldSamples = 1 }
            else rollHoldSamples++
            val deep = angleDeg >= p.rollAngle + DEEP_ROLL_EXTRA_DEG
            if ((deep || rollHoldSamples >= 2) &&
                rollHoldSince - candStart <= ROLL_MAX_CAND_AGE_MS) {
                lastTriggerAt = atMs
                candStart = -1L; peakMag = 0f; maxJerk = 0f
                rollHoldSince = -1L; rollHoldSamples = 0
                return true
            }
        } else {
            rollHoldSince = -1L; rollHoldSamples = 0
        }

        // Reversal: acceleration now points back along the peak direction.
        val projection = if (peakMag > 0f) (lx * peakX + ly * peakY + lz * peakZ) / peakMag else 0f
        if (peakMag >= p.peak && projection <= -p.reverse && maxJerk >= p.jerk &&
            atMs - candStart <= REVERSAL_MAX_CAND_AGE_MS) {
            lastTriggerAt = atMs
            candStart = -1L; peakMag = 0f; maxJerk = 0f
            rollHoldSince = -1L; rollHoldSamples = 0
            return true
        }
        return false
    }

    /** Baseline EMA weight for this sample interval, so the walking gate
     *  adapts at the same wall-clock rate at any sample rate. Asymmetric
     *  (1.3.2): rises fast while moving, decays slowly — with the shorter
     *  40 ms roll hold, a symmetric baseline let walking sway dip under
     *  the quiet gate between steps and fake a held tilt. */
    private fun baselineAlpha(dtMs: Long, mag: Float): Float {
        val tau = if (mag > baseline) BASELINE_RISE_TAU_MS else BASELINE_FALL_TAU_MS
        return minOf(dtMs, 40L) / (minOf(dtMs, 40L) + tau)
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
        const val WINDOW_MS = 800L
        const val COOLDOWN_MS = 900L
        private const val GRAVITY_TAU_MS = 300f
        private const val START_RATIO = 0.25f
        private const val QUIET_BASELINE = 2.2f
        private const val BASELINE_RISE_TAU_MS = 200f
        private const val BASELINE_FALL_TAU_MS = 700f
        /** Roll hold must begin soon after the candidate starts: a flick
         *  reaches its angle in ~100 ms, walking sway takes ~300 ms. */
        private const val ROLL_MAX_CAND_AGE_MS = 450L
        /** Reversal must snap back fast; walking sway reverses ~400 ms in. */
        private const val REVERSAL_MAX_CAND_AGE_MS = 340L
        private const val MAX_GRAVITY_COS = 0.65f
        /** Peak must be mostly along the screen-lateral axis for a roll. */
        private const val LATERAL_RATIO = 0.55f
        /** Gravity mostly in the screen plane (not lying flat). */
        private const val SCREEN_PLANE_RATIO = 0.65f
        /** Overshoot past the roll angle that fires on one sample. */
        private const val DEEP_ROLL_EXTRA_DEG = 10f
        private const val MAX_GRAVITY_LINEAR_EXTRA = 1.2f
        private const val STRONG_MOTION_MAG = 3.5f
        private const val STRONG_MOTION_QUIET_MS = 500L
        private val PRESETS = arrayOf(
            Preset(5.8f, 3f, 55f, rollPeak = 3.4f, rollJerk = 32f, rollAngle = 22f, rollRate = 170f),
            Preset(9.5f, 5.5f, 90f, rollPeak = 5.2f, rollJerk = 52f, rollAngle = 32f, rollRate = 200f),
            Preset(5.8f, 3f, 55f, rollPeak = 3.4f, rollJerk = 32f, rollAngle = 22f, rollRate = 170f),
            Preset(4.2f, 2.2f, 42f, rollPeak = 2.9f, rollJerk = 24f, rollAngle = 18f, rollRate = 150f),
        )
    }
}

/**
 * poni34, ported from Wafy's MacroDroid macro: flick the phone and Android's
 * own volume panel appears (FLAG_SHOW_UI), so the physical volume buttons can
 * rest. No custom slider.
 *
 * Battery: the accelerometer is registered only while the screen is on AND
 * the phone is unlocked (a shake in a pocket, screen off or locked, does
 * nothing and costs nothing), at 50 Hz (1.3.2, was 25 Hz): with the 40 ms
 * roll hold, flick-to-panel latency drops from ~120-160 ms to ~40-60 ms.
 * The extra samples only run screen-on/unlocked. No wakelock anywhere.
 */
/** Pure lifecycle decisions (unit-tested, 1.3.6 shake-stays-alive). */
object ShakeLifecycle {
    fun shouldRegister(enabled: Boolean, interactive: Boolean, locked: Boolean): Boolean =
        enabled && interactive && !locked
    /** Registered on paper but no samples: the system dropped us. */
    fun needsReregister(registered: Boolean, lastEventAtMs: Long, nowMs: Long): Boolean =
        registered && lastEventAtMs > 0 && nowMs - lastEventAtMs > 5_000L
}

class ShakeVolumeMonitor(
    private val ctx: Context,
    private val prefs: Prefs,
    /** Island-slider style (1.2.0): true if the island took the flick. */
    private val onIslandVolume: (() -> Boolean)? = null,
) : SensorEventListener {
    private val sensors = ctx.getSystemService(SensorManager::class.java)
    private val detector = ShakeDetector(prefs.shakeSensitivity)
    private var registered = false
    private var started = false
    @Volatile private var lastEventAtMs = 0L
    private val handler = Handler(Looper.getMainLooper())
    // 1.4.13 perf: 50 Hz samples used to land on the MAIN looper, waking
    // it 50x/s whenever the screen was on + unlocked (shake default on)
    // and competing with overlay morph frames. Samples now go to a
    // dedicated background thread, and the sensor FIFO batches them
    // (maxReportLatency 50 ms): ~16 wakeups/s instead of 50, detector
    // logic unchanged (it works on event timestamps), panel shows at
    // most 50 ms after the flick completes.
    private var sensorThread: HandlerThread? = null
    private var sensorHandler: Handler? = null
    // 1.3.6: SCREEN_ON fires while the keyguard is still locked, so a
    // single refresh() there unregisters and — with swipe/no lock,
    // where USER_PRESENT may never come — nothing ever re-registered
    // until the app was opened. Retry briefly after screen-on, and a
    // cheap watchdog re-registers if samples stop or a broadcast was
    // missed. Sensor itself still runs only screen-on + unlocked.
    private val retry = Runnable { refresh() }
    private val watchdog = object : Runnable {
        override fun run() {
            if (!started) return
            val interactive = ctx.getSystemService(PowerManager::class.java)?.isInteractive == true
            val locked = ctx.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
            if (ShakeLifecycle.shouldRegister(prefs.shakeVolume, interactive, locked)) {
                if (!registered) register()
                else if (ShakeLifecycle.needsReregister(registered, lastEventAtMs, SystemClock.uptimeMillis())) {
                    unregister(); register()
                }
            } else if (registered) unregister()
            handler.postDelayed(this, 30_000L)
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_SCREEN_OFF -> { handler.removeCallbacks(retry); unregister() }
                Intent.ACTION_SCREEN_ON -> {
                    refresh()
                    handler.removeCallbacks(retry)
                    handler.postDelayed(retry, 800L)
                    handler.postDelayed(retry, 2_500L)
                }
                Intent.ACTION_USER_PRESENT, Intent.ACTION_USER_UNLOCKED -> refresh()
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
            addAction(Intent.ACTION_USER_UNLOCKED)
        })
        refresh()
        handler.removeCallbacks(watchdog)
        handler.postDelayed(watchdog, 30_000L)
    }

    private fun ensureSensorThread(): Handler {
        sensorHandler?.let { return it }
        val t = HandlerThread("capsule-shake").apply { start() }
        sensorThread = t
        return Handler(t.looper).also { sensorHandler = it }
    }

    fun stop() {
        if (!started) return
        started = false
        handler.removeCallbacks(retry); handler.removeCallbacks(watchdog)
        unregister()
        sensorThread?.quitSafely(); sensorThread = null; sensorHandler = null
        try { ctx.unregisterReceiver(screenReceiver) } catch (_: Exception) {}
    }

    /** Settings changed (on/off, sensitivity) or screen state changed. */
    fun refresh() {
        if (!started) return
        detector.sensitivity = prefs.shakeSensitivity
        val interactive = ctx.getSystemService(PowerManager::class.java)?.isInteractive == true
        val locked = ctx.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        if (ShakeLifecycle.shouldRegister(prefs.shakeVolume, interactive, locked)) register() else unregister()
    }

    private fun register() {
        if (registered) return
        val accel = sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        detector.reset()
        registered = sensors.registerListener(
            this, accel, SAMPLE_PERIOD_US, BATCH_LATENCY_US, ensureSensorThread())
        if (registered) lastEventAtMs = SystemClock.uptimeMillis()
    }

    private fun unregister() {
        if (!registered) return
        registered = false
        detector.reset()
        try { sensors?.unregisterListener(this) } catch (_: Exception) {}
    }

    override fun onSensorChanged(event: SensorEvent) {
        lastEventAtMs = SystemClock.uptimeMillis()
        val v = event.values
        if (v.size < 3) return
        // event.timestamp is ns since boot; detector works in ms.
        if (detector.feed(v[0], v[1], v[2], event.timestamp / 1_000_000L))
            handler.post { showVolumePanel() } // sensor thread -> main
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun showVolumePanel() {
        // The panel is the default; fall back to the system panel when
        // the island is off or a ringing call owns it.
        if (prefs.volumeSliderStyle != VolumeLogic.Style.SYSTEM &&
            onIslandVolume?.invoke() == true) return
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
        /** 50 Hz = SENSOR_DELAY_GAME: a flick peak/hold is seen within ~20 ms. */
        const val SAMPLE_PERIOD_US = 20_000
        /** FIFO batching window (1.4.13): fewer CPU wakeups, same samples. */
        const val BATCH_LATENCY_US = 50_000
    }
}
