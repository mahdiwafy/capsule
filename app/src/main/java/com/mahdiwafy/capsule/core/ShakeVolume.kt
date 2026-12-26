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
 * Sensitivity presets (reversal peak/reverse/jerk · roll peak/jerk/angle/rate):
 *  1 Hard    9.5/5.5 m/s²,  90 m/s³ · 4.8 m/s², 44 m/s³, 28°, 165°/s
 *  2 Normal  5.6/2.9 m/s²,  54 m/s³ · 2.8 m/s², 24 m/s³, 19°, 130°/s
 *  3 Light   4.6/2.3 m/s²,  44 m/s³ · 2.4 m/s², 26 m/s³, 17°, 135°/s
 *
 * 1.4.37 (Wafy on 1.4.36: every motion failed, Normal; gentle flick must
 * be enough — spare the camera OIS): 1.4.36 could die completely. Its
 * gravity learning only accepted samples with linear < 2 m/s², so after
 * any reorientation while a candidate froze the estimate (or the phone
 * was flat when the listener registered) gravity stayed stale forever,
 * the baseline learned the stale-gravity offset as permanent motion,
 * and no candidate could ever start. Its strong-motion lockout also
 * refreshed itself on every retry flick, and the gravity-axis bobbing
 * cap blocked ordinary hentakan. All three are gone/reworked: gravity
 * always relearns from near-1 g samples (fast when clearly stale),
 * baseline ignores stale-gravity offsets, no strong-motion lockout,
 * bobbing allowance is looser, angle rate is seeded from the onset
 * sample before the candidate starts, one bad sample no longer resets
 * the qualifying count, and a stale weak candidate restarts on a fresh
 * onset instead of eating the age budget. Trace simulation (gentle /
 * weak / medium roll, shake reversal, retry, after-gaming, premotion,
 * stale gravity; portrait+landscape): Normal detection ~41% pre-1.4.36
 * -> ~65% 1.4.36 -> ~94% here; gentle flick ~13 -> ~65 -> ~94%.
 * Walking / calm gaming / slow tilt stay rejected in tests+simulation.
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
    /** Angle/rate tracked even without a candidate, to seed the onset. */
    private var prevAngleAll = -1f
    private var lastRate = 0f
    private var lastQualAt = Long.MIN_VALUE / 2
    private var prevMag = 0f
    private var peakAt = -1L
    private var staleSince = -1L

    private var lastTriggerAt = Long.MIN_VALUE / 2

    fun reset() {
        candStart = -1L; peakMag = 0f; maxJerk = 0f; rollHoldSince = -1L; rollHoldSamples = 0
        haveGravity = false; havePrev = false; baseline = 0f; lastAt = -1L; prevAngleAll = -1f; lastRate = 0f
    }

    /** Feed one accelerometer sample (m/s², gravity included). True = flick. */
    fun feed(x: Float, y: Float, z: Float, atMs: Long): Boolean {
        if (!haveGravity) {
            gx = x; gy = y; gz = z; haveGravity = true; lastAt = atMs
            return false
        }
        // Sample gap (1.4.39): events stopped for >1 s (listener dropped,
        // process frozen by One UI, FIFO burst after unfreeze). The old
        // state is meaningless — a candidate spanning the gap expired as
        // "sustained motion" and raised the baseline, and gravity may be
        // for another orientation. Reseed clean instead of a dead spell.
        if (atMs - lastAt > GAP_RESET_MS) {
            reset(); gx = x; gy = y; gz = z; haveGravity = true; lastAt = atMs
            return false
        }
        val dtMs = (atMs - lastAt).coerceIn(1L, 200L)
        lastAt = atMs
        // Freeze gravity during a candidate so the flick itself does not
        // drag the estimate (and shrink its own linear acceleration).
        if (candStart < 0L) {
            // Learn gravity from near-1 g samples. Low-linear samples
            // learn at the normal rate (a starting tilt must not drag
            // the estimate and shrink its own angle); clearly stale
            // estimates (near-1 g but linear > 4: the phone was
            // reoriented while frozen/flat) relearn fast. 1.4.36 only
            // learned when linear < 2, which made a stale estimate
            // permanent and killed detection completely (1.4.37).
            val raw0 = sqrt(x * x + y * y + z * z)
            val lin0 = sqrt((x - gx) * (x - gx) + (y - gy) * (y - gy) + (z - gz) * (z - gz))
            val tau = when {
                raw0 in (GRAVITY * 0.9f)..(GRAVITY * 1.1f) && lin0 < 1f -> GRAVITY_TAU_MS
                raw0 in (GRAVITY * 0.9f)..(GRAVITY * 1.1f) && lin0 < 2.5f -> GRAVITY_TILT_TAU_MS
                raw0 in (GRAVITY * 0.95f)..(GRAVITY * 1.05f) && lin0 > 4f -> GRAVITY_STALE_TAU_MS
                raw0 in (GRAVITY * 0.95f)..(GRAVITY * 1.05f) && lin0 > 2.5f -> GRAVITY_TAU_MS
                raw0 in (GRAVITY * 0.95f)..(GRAVITY * 1.05f) -> GRAVITY_SLOW_TAU_MS
                else -> -1f
            }
            if (tau > 0f) {
                val a = dtMs / (dtMs + tau)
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

        if (atMs - lastTriggerAt < COOLDOWN_MS) { candStart = -1L; return false }
        val p = preset

        if (candStart < 0L) {
            // Start a candidate only from a fairly quiet hold (not walking)
            // and only for a mostly-sideways push (not vertical bobbing).
            // No strong-motion lockout: 1.4.36's refreshed itself on
            // every retry flick and swallowed them all (1.4.37). A jump
            // straight to large linear at ~1 g is a reorientation with
            // stale gravity, not a flick onset — relearn instead.
            val rawMag0 = sqrt(x * x + y * y + z * z)
            val reorientation = mag > 6f && rawMag0 in (GRAVITY * 0.95f)..(GRAVITY * 1.05f)
            if (!reorientation && mag >= minOf(p.peak, p.rollPeak) * START_RATIO &&
                baseline < QUIET_BASELINE && isSideways(lx, ly, lz, mag)) {
                candStart = atMs; peakX = lx; peakY = ly; peakZ = lz; peakMag = mag; maxJerk = jerk; peakAt = atMs
                rollHoldSince = -1L; rollHoldSamples = 0; prevRollAngle = -1f
                maxRollRate = lastRate; maxGravityLinear = 0f
            } else {
                // Baseline must not learn a stale-gravity offset as
                // permanent motion (1.4.36 total-dead), and cap its
                // input so one jump cannot poison it for seconds.
                var bm = mag
                if (mag > 3f && rawMag0 in (GRAVITY * 0.95f)..(GRAVITY * 1.05f)) bm = 0f
                bm = minOf(bm, BASELINE_MAG_CAP)
                baseline += baselineAlpha(dtMs, bm) * (bm - baseline)
            }
            // Sustained near-1 g with large linear and no candidate is a
            // stale estimate, not motion: snap gravity to the raw
            // direction and clear the poisoned baseline (1.4.37; a
            // recovery candidate freezing a wrong estimate otherwise
            // leaves an ~8 degree offset and a blocked baseline).
            if (mag > 2.5f && rawMag0 in (GRAVITY * 0.95f)..(GRAVITY * 1.05f)) {
                if (staleSince < 0L) staleSince = atMs
                else if (atMs - staleSince > STALE_SNAP_MS) {
                    val gMag = sqrt(gx * gx + gy * gy + gz * gz)
                    gx = x / rawMag0 * gMag; gy = y / rawMag0 * gMag; gz = z / rawMag0 * gMag
                    baseline = minOf(baseline, 0.5f); staleSince = -1L
                }
            } else staleSince = -1L
            trackAngle(x, y, z, dtMs)
            prevMag = mag
            return false
        }

        // A weak candidate that never qualified (small hand adjustment)
        // must not eat the age budget of the real flick right after it:
        // restart on a fresh rising onset (1.4.37 premotion fix). A
        // strong sustained candidate (walking) never restarts.
        if (atMs - candStart > RESTART_MIN_AGE_MS && rollHoldSamples == 0 &&
            peakMag < p.rollPeak * 1.3f && jerk >= p.rollJerk &&
            mag >= minOf(p.peak, p.rollPeak) * 0.5f && mag > prevMag) {
            candStart = atMs; peakX = lx; peakY = ly; peakZ = lz; peakMag = mag; maxJerk = jerk; peakAt = atMs
            rollHoldSince = -1L; rollHoldSamples = 0; prevRollAngle = -1f
            maxRollRate = lastRate; maxGravityLinear = 0f
        }
        prevMag = mag
        if (atMs - candStart > WINDOW_MS) {
            // Sustained motion that never fired (walking/gaming): raise
            // the baseline so the next candidate cannot start instantly.
            baseline = maxOf(baseline, minOf(peakMag * 0.55f, 3.2f))
            candStart = -1L; peakMag = 0f; maxJerk = 0f; rollHoldSince = -1L; rollHoldSamples = 0
            baseline += baselineAlpha(dtMs, mag) * (mag - baseline)
            return false
        }
        if (jerk > maxJerk) maxJerk = jerk
        // Baseline keeps learning during a candidate (slower rise):
        // sustained walking/gaming motion raises it past the qualifying
        // gate, a brief flick does not (1.4.37 sway/gaming guard).
        run {
            val bm = minOf(mag, BASELINE_MAG_CAP)
            val tau = if (bm > baseline) BASELINE_CAND_RISE_TAU_MS else BASELINE_FALL_TAU_MS
            val d = minOf(dtMs, 40L)
            baseline += d / (d + tau) * (bm - baseline)
        }
        // Walking sway bobs along gravity (several m/s²); a pure tilt
        // only has the small chord component g(1-cos angle) there.
        val gMag0 = sqrt(gx * gx + gy * gy + gz * gz)
        if (gMag0 > 0.1f) {
            val alongG = kotlin.math.abs((lx * gx + ly * gy + lz * gz) / gMag0)
            if (alongG > maxGravityLinear) maxGravityLinear = alongG
        }
        if (mag > peakMag) { peakMag = mag; peakX = lx; peakY = ly; peakZ = lz; peakAt = atMs }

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
        prevRollAngle = angleDeg; prevAngleAll = angleDeg
        // Lateral axis follows orientation: portrait gravity is along y
        // and a sideways flick peaks in x; landscape gravity is along x
        // and the same screen-sideways flick peaks in y. The old code
        // hard-coded x + upright-y, so roll could never fire landscape.
        val lateralPeak = if (kotlin.math.abs(gy) >= kotlin.math.abs(gx)) peakX else peakY
        val lateral = peakMag > 0f && kotlin.math.abs(lateralPeak) >= LATERAL_RATIO * peakMag
        val inScreenPlane = gMag > 0.1f && kotlin.math.abs(gz) <= SCREEN_PLANE_RATIO * gMag
        if (peakMag >= p.rollPeak && maxJerk >= p.rollJerk && lateral && inScreenPlane &&
            angleDeg >= p.rollAngle && maxRollRate >= p.rollRate && maxGravityLinear <= GRAVITY * (1f - cosAngle) + MAX_GRAVITY_LINEAR_EXTRA && baseline < QUIET_BASELINE * 1.15f && rawMag in (GRAVITY * 0.85f)..(GRAVITY * 1.15f)) {
            // Two qualifying samples at the angle fire — a real flick
            // snaps back, it does not hold still for 40 ms (the old
            // stable-hold demand was the main miss). A deep overshoot
            // (angle well past threshold) fires on one sample. Samples
            // must be consecutive-qualifying: a bump swinging through
            // with raw magnitude far from 1 g resets the count.
            if (rollHoldSamples > 0 && atMs - lastQualAt > QUAL_GAP_MS) {
                rollHoldSamples = 0; rollHoldSince = -1L
            }
            if (rollHoldSince < 0L) { rollHoldSince = atMs; rollHoldSamples = 1 }
            else rollHoldSamples++
            lastQualAt = atMs
            // Deep overshoot fires on one sample only near 1 g: a bump's
            // deep-angle sample carries far more than 1 g (1.4.37).
            val deep = angleDeg >= p.rollAngle + DEEP_ROLL_EXTRA_DEG &&
                rawMag in (GRAVITY * 0.90f)..(GRAVITY * 1.10f)
            if ((deep || rollHoldSamples >= 2) &&
                rollHoldSince - candStart <= ROLL_MAX_CAND_AGE_MS) {
                lastTriggerAt = atMs
                candStart = -1L; peakMag = 0f; maxJerk = 0f
                rollHoldSince = -1L; rollHoldSamples = 0
                return true
            }
        } else if (angleDeg < p.rollAngle * 0.7f) {
            // Hysteresis: one sample with raw magnitude briefly outside
            // the band must not reset the count (1.4.36 did).
            rollHoldSince = -1L; rollHoldSamples = 0
        }

        // Reversal: acceleration now points back along the peak direction.
        val projection = if (peakMag > 0f) (lx * peakX + ly * peakY + lz * peakZ) / peakMag else 0f
        // Peak-to-reversal must also snap: walking sway peaks then
        // reverses ~240 ms later, a flick within ~200 ms (1.4.37).
        if (peakMag >= p.peak && projection <= -p.reverse && maxJerk >= p.jerk &&
            atMs - candStart <= REVERSAL_MAX_CAND_AGE_MS &&
            atMs - peakAt <= REVERSAL_MAX_PEAK_AGE_MS) {
            lastTriggerAt = atMs
            candStart = -1L; peakMag = 0f; maxJerk = 0f
            rollHoldSince = -1L; rollHoldSamples = 0
            return true
        }
        return false
    }

    /** Keep the last tilt angle/rate warm without a candidate, so a
     *  flick whose onset sample already crossed the start threshold
     *  still gets credit for its onset rate (1.4.37). */
    private fun trackAngle(x: Float, y: Float, z: Float, dtMs: Long) {
        val rawMag = sqrt(x * x + y * y + z * z)
        val gMag = sqrt(gx * gx + gy * gy + gz * gz)
        if (rawMag < 0.1f || gMag < 0.1f) return
        val cosAngle = ((x * gx + y * gy + z * gz) / (rawMag * gMag)).coerceIn(-1f, 1f)
        val angleDeg = Math.toDegrees(kotlin.math.acos(cosAngle.toDouble())).toFloat()
        if (prevAngleAll >= 0f) {
            lastRate = kotlin.math.abs(angleDeg - prevAngleAll) / (dtMs / 1000f)
        }
        prevAngleAll = angleDeg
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
        const val WINDOW_MS = 700L
        const val COOLDOWN_MS = 800L
        private const val GRAVITY_TAU_MS = 300f
        private const val START_RATIO = 0.35f
        private const val QUIET_BASELINE = 2.2f
        private const val BASELINE_RISE_TAU_MS = 200f
        private const val BASELINE_FALL_TAU_MS = 350f
        private const val BASELINE_CAND_RISE_TAU_MS = 300f
        /** Roll hold must begin soon after the candidate starts: a flick
         *  reaches its angle in ~100 ms, walking sway takes ~300 ms. */
        private const val ROLL_MAX_CAND_AGE_MS = 500L
        /** Reversal must snap back fast; walking sway reverses ~400 ms in. */
        private const val REVERSAL_MAX_CAND_AGE_MS = 400L
        private const val REVERSAL_MAX_PEAK_AGE_MS = 220L
        private const val MAX_GRAVITY_COS = 0.65f
        /** Peak must be mostly along the screen-lateral axis for a roll. */
        private const val LATERAL_RATIO = 0.55f
        /** Gravity mostly in the screen plane (not lying flat). */
        private const val SCREEN_PLANE_RATIO = 0.65f
        /** Overshoot past the roll angle that fires on one sample. */
        private const val DEEP_ROLL_EXTRA_DEG = 6f
        private const val MAX_GRAVITY_LINEAR_EXTRA = 2.2f
        private const val GRAVITY_TILT_TAU_MS = 1500f
        private const val GRAVITY_STALE_TAU_MS = 200f
        private const val GRAVITY_SLOW_TAU_MS = 900f
        private const val BASELINE_MAG_CAP = 4.5f
        private const val RESTART_MIN_AGE_MS = 300L
        private const val QUAL_GAP_MS = 160L
        private const val STALE_SNAP_MS = 250L
        /** No samples this long = listener/process was dead; reseed. */
        const val GAP_RESET_MS = 1_000L
        private val PRESETS = arrayOf(
            Preset(5.6f, 2.9f, 54f, rollPeak = 2.8f, rollJerk = 24f, rollAngle = 19f, rollRate = 130f),
            Preset(9.5f, 5.5f, 90f, rollPeak = 4.8f, rollJerk = 44f, rollAngle = 28f, rollRate = 165f),
            Preset(5.6f, 2.9f, 54f, rollPeak = 2.8f, rollJerk = 24f, rollAngle = 19f, rollRate = 130f),
            Preset(4.6f, 2.3f, 58f, rollPeak = 2.4f, rollJerk = 26f, rollAngle = 17f, rollRate = 135f),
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
/** Pure lifecycle decisions (unit-tested). 1.4.39 dead-spell audit:
 *  the old watchdog ticked every 30 s on the main handler, so ANY drop
 *  (registerListener returning false silently, the system unregistering
 *  us, SCREEN_ON-while-locked with USER_PRESENT never arriving after a
 *  late unlock, a dead sensor thread) meant up to 30 s with no shake —
 *  Wafy's "kadang benar-benar tidak merespon selama beberapa saat".
 *  Worse, a dead HandlerThread was cached forever: every re-register
 *  handed the sensor the same dead handler, so that path never healed.
 *  Now the watchdog ticks every [WATCHDOG_MS], staleness is judged from
 *  the last sample (or registration, if none ever arrived), a silent
 *  listener is flushed once then re-registered on a fresh thread, and
 *  recovery is bounded by ~[STALE_MS] + one tick. No wakelock: the
 *  tick only runs while the service lives and costs two cached system
 *  queries per second; the sensor itself still runs screen-on +
 *  unlocked only. */
object ShakeLifecycle {
    enum class Action { NONE, REGISTER, FLUSH, REREGISTER, UNREGISTER }

    /** Watchdog period: short enough that a missed broadcast (unlock
     *  after the screen-on retries, Smart Lock, swipe lock) heals in
     *  ~1 s instead of the old 30 s. */
    const val WATCHDOG_MS = 1_000L
    /** 50 Hz samples: silence this long while registered = dropped.
     *  (Was 5 s, but only checked every 30 s.) */
    const val STALE_MS = 1_200L
    /** Silence this long: ask the sensor hub to flush its FIFO first —
     *  batched events held by the hub/One UI arrive without a
     *  re-register (which would reset the detector mid-hold). */
    const val FLUSH_AFTER_MS = 400L

    fun shouldRegister(enabled: Boolean, interactive: Boolean, locked: Boolean): Boolean =
        enabled && interactive && !locked

    /** Registered on paper but no samples: the system dropped us.
     *  [lastEventAtMs] 0 = no sample since [registeredAtMs] — the old
     *  check required lastEventAtMs > 0, so a registration that never
     *  delivered was invisible to it. */
    fun needsReregister(
        registered: Boolean, lastEventAtMs: Long, registeredAtMs: Long, nowMs: Long,
    ): Boolean {
        if (!registered) return false
        val since = maxOf(lastEventAtMs, registeredAtMs)
        return since > 0 && nowMs - since > STALE_MS
    }

    /** One watchdog decision. [threadAlive] false while registered =
     *  the sensor handler's looper died (exception in a sample, quit);
     *  re-registering onto it would stay dead forever, so the caller
     *  must recreate the thread on REREGISTER. */
    fun decide(
        enabled: Boolean, interactive: Boolean, locked: Boolean,
        registered: Boolean, threadAlive: Boolean,
        lastEventAtMs: Long, registeredAtMs: Long, nowMs: Long,
        flushedSinceEvent: Boolean,
    ): Action {
        if (!shouldRegister(enabled, interactive, locked))
            return if (registered) Action.UNREGISTER else Action.NONE
        if (!registered) return Action.REGISTER
        if (!threadAlive) return Action.REREGISTER
        if (needsReregister(registered, lastEventAtMs, registeredAtMs, nowMs))
            return Action.REREGISTER
        val since = maxOf(lastEventAtMs, registeredAtMs)
        if (!flushedSinceEvent && since > 0 && nowMs - since > FLUSH_AFTER_MS)
            return Action.FLUSH
        return Action.NONE
    }
}

class ShakeVolumeMonitor(
    private val ctx: Context,
    private val prefs: Prefs,
    /** Island-slider style (1.2.0): true if the island took the flick. */
    private val onIslandVolume: (() -> Boolean)? = null,
) : SensorEventListener {
    private val sensors = ctx.getSystemService(SensorManager::class.java)
    // Cached once: the 1 s watchdog must not re-resolve services.
    private val power = ctx.getSystemService(PowerManager::class.java)
    private val keyguard = ctx.getSystemService(KeyguardManager::class.java)
    private val detector = ShakeDetector(prefs.shakeSensitivity)
    @Volatile private var registered = false
    private var started = false
    @Volatile private var lastEventAtMs = 0L
    @Volatile private var registeredAtMs = 0L
    @Volatile private var flushedSinceEvent = false
    private val handler = Handler(Looper.getMainLooper())
    // 1.4.13 perf: 50 Hz samples on a dedicated background thread, not
    // the main looper. 1.4.39: NO FIFO batching any more (was 50 ms
    // maxReportLatency). Batching only saved wakeups on this already-
    // background thread, and a hub/One UI FIFO that holds events is
    // one more way to get a dead spell; unbatched delivery at 50 Hz
    // screen-on/unlocked is the same sensor rate, ~50 small wakeups/s
    // on a thread that does nothing else. The watchdog flush below
    // stays as a belt-and-braces nudge if samples ever go quiet.
    private var sensorThread: HandlerThread? = null
    private var sensorHandler: Handler? = null
    // SCREEN_ON fires while the keyguard is still locked, so refresh()
    // there unregisters; retries cover a quick unlock, and the 1 s
    // watchdog covers every later/missed unlock (USER_PRESENT is not
    // guaranteed: swipe lock, Smart Lock, fingerprint from screen-off
    // on One UI). Sensor itself still runs only screen-on + unlocked.
    private val retry = Runnable { refresh() }
    private val watchdog = object : Runnable {
        override fun run() {
            if (!started) return
            act(ShakeLifecycle.decide(
                enabled = prefs.shakeVolume,
                interactive = power?.isInteractive == true,
                locked = keyguard?.isKeyguardLocked == true,
                registered = registered,
                threadAlive = sensorThread?.isAlive == true,
                lastEventAtMs = lastEventAtMs,
                registeredAtMs = registeredAtMs,
                nowMs = SystemClock.uptimeMillis(),
                flushedSinceEvent = flushedSinceEvent,
            ))
            handler.postDelayed(this, ShakeLifecycle.WATCHDOG_MS)
        }
    }

    private fun act(action: ShakeLifecycle.Action) {
        when (action) {
            ShakeLifecycle.Action.NONE -> {}
            ShakeLifecycle.Action.REGISTER -> register()
            ShakeLifecycle.Action.FLUSH -> {
                flushedSinceEvent = true
                try { sensors?.flush(this) } catch (_: Exception) {}
            }
            ShakeLifecycle.Action.REREGISTER -> {
                // Fresh thread every time: re-registering onto a dead
                // looper was the never-heals path (1.4.39 audit).
                unregister()
                sensorThread?.quitSafely(); sensorThread = null; sensorHandler = null
                register()
            }
            ShakeLifecycle.Action.UNREGISTER -> unregister()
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
        // A receiver failure must not kill shake entirely: the watchdog
        // alone keeps the listener correct (1.4.39).
        try {
            ctx.registerReceiver(screenReceiver, IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_USER_UNLOCKED)
            })
        } catch (_: Exception) {}
        refresh()
        handler.removeCallbacks(watchdog)
        handler.postDelayed(watchdog, ShakeLifecycle.WATCHDOG_MS)
    }

    private fun ensureSensorThread(): Handler {
        val t = sensorThread
        if (t != null && t.isAlive) sensorHandler?.let { return it }
        val nt = HandlerThread("capsule-shake").apply { start() }
        sensorThread = nt
        return Handler(nt.looper).also { sensorHandler = it }
    }

    fun stop() {
        if (!started) return
        started = false
        handler.removeCallbacks(retry); handler.removeCallbacks(watchdog)
        unregister()
        sensorThread?.quitSafely(); sensorThread = null; sensorHandler = null
        try { ctx.unregisterReceiver(screenReceiver) } catch (_: Exception) {}
    }

    /** Settings changed (on/off, sensitivity) or screen state changed.
     *  Goes through the same decision as the watchdog: a stale
     *  "registered" flag (system dropped us) re-registers here too,
     *  instead of register() early-returning on the flag (1.4.39). */
    fun refresh() {
        if (!started) return
        detector.sensitivity = prefs.shakeSensitivity
        act(ShakeLifecycle.decide(
            enabled = prefs.shakeVolume,
            interactive = power?.isInteractive == true,
            locked = keyguard?.isKeyguardLocked == true,
            registered = registered,
            threadAlive = sensorThread?.isAlive == true,
            lastEventAtMs = lastEventAtMs,
            registeredAtMs = registeredAtMs,
            nowMs = SystemClock.uptimeMillis(),
            flushedSinceEvent = flushedSinceEvent,
        ))
    }

    private fun register() {
        if (registered) return
        val accel = sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        detector.reset()
        // lastEventAtMs stays 0 until a sample really arrives, so a
        // registration that never delivers is caught by staleness
        // judged from registeredAtMs. A false return (silent failure)
        // leaves registered=false and the 1 s watchdog retries.
        lastEventAtMs = 0L; flushedSinceEvent = false
        registeredAtMs = SystemClock.uptimeMillis()
        registered = try {
            sensors.registerListener(
                this, accel, SAMPLE_PERIOD_US, BATCH_LATENCY_US, ensureSensorThread())
        } catch (_: Exception) { false }
    }

    private fun unregister() {
        if (!registered) return
        registered = false
        detector.reset()
        try { sensors?.unregisterListener(this) } catch (_: Exception) {}
    }

    override fun onSensorChanged(event: SensorEvent) {
        lastEventAtMs = SystemClock.uptimeMillis()
        flushedSinceEvent = false
        val v = event.values
        if (v.size < 3) return
        // An exception here would kill the sensor thread's looper and
        // shake with it; fail soft and reseed the detector instead.
        val fired = try {
            // event.timestamp is ns since boot; detector works in ms.
            detector.feed(v[0], v[1], v[2], event.timestamp / 1_000_000L)
        } catch (_: Exception) { detector.reset(); false }
        if (fired) handler.post { showVolumePanel() } // sensor thread -> main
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
        /** No FIFO batching (1.4.39, was 50 ms): see sensorThread note. */
        const val BATCH_LATENCY_US = 0
    }
}
