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
import android.os.Process
import android.util.Log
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
 *  - [COOLDOWN_MS] after a trigger, so one flick shows the panel once
 *    (400 ms since 1.4.64: 800 ms felt like a dead spell on retry;
 *    the flick tail itself is over well inside 400 ms).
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
        // Clock epoch jump backwards (1.4.64): sensor timestamp base
        // reset / buffered old events after a freeze. Same reseed as
        // a forward gap; without it dt/age math goes negative and
        // detection stays dead until timestamps catch up.
        if (atMs - lastAt > GAP_RESET_MS || lastAt - atMs > GAP_RESET_MS) {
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

        // A candidate that never qualified must not eat the age
        // budget of the retry flick right after it (1.4.37 premotion
        // fix; 1.4.64: STRONG non-qualifying candidates too — the
        // old peakMag < rollPeak*1.3 condition meant a hard first
        // flick that missed (angle/bobbing/baseline) held the
        // 700 ms window while roll/reversal age caps (500/400 ms)
        // already expired, so every retry inside the window was
        // dead, then expiry raised the baseline: a ~1 s dead spell
        // exactly when Wafy flicks again harder). Restart on a
        // fresh rising sideways onset once the candidate is old
        // enough that it cannot still qualify. Walking guards stay:
        // sustained motion keeps the baseline high (restart gate
        // below), vertical bobbing is not sideways, and the roll
        // path still demands its baseline/angle/rate gates.
        if (atMs - candStart > RESTART_MIN_AGE_MS && rollHoldSamples == 0 &&
            baseline < QUIET_BASELINE * 1.15f &&
            jerk >= p.rollJerk && isSideways(lx, ly, lz, mag) &&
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
        const val COOLDOWN_MS = 400L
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
        private const val RESTART_MIN_AGE_MS = 350L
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
/** Pure lifecycle decisions (unit-tested).
 *
 *  1.4.44 zero-gap redesign (Wafy 2026-12-27: a watchdog means the
 *  feature does not persist; even ~2 s recovery is crucial, he needs
 *  zero downtime). Android gives SensorEventListener NO disconnect
 *  callback, so a single listener can only be healed by polling —
 *  that polling gap is what the 1.4.39 watchdog bounded to ~2.2 s.
 *  The gap is removed structurally instead:
 *  - TWO independent listener channels (own thread each) feed one
 *    detector, deduplicated by sensor timestamp. If the system drops
 *    one channel or its thread dies, the other keeps delivering every
 *    sample — detection never stops.
 *  - The surviving channel re-registers its sibling SYNCHRONOUSLY on
 *    its next sample (<=20 ms at 50 Hz), and a failed registerListener
 *    retries immediately on a fresh thread in the same call. Nothing
 *    waits for a timer in the normal path.
 *  - Registration persists for the whole screen-on period, lockscreen
 *    included; only FIRING is gated on unlocked. Unlock therefore has
 *    no registration gap at all, and a missed USER_PRESENT broadcast
 *    heals on the next sample (live keyguard re-query), not a tick.
 *  - Screen-off still unregisters both channels (battery: no sensor
 *    in a pocket); SCREEN_ON re-registers synchronously in the
 *    receiver before any flick can physically happen.
 *  The 1 s watchdog remains only as a last-resort safety net for the
 *  case BOTH channels die together (sensor service restart); it is no
 *  longer the recovery path. Honest Android limit: process death
 *  (crash / One UI killing the accessibility service) still stops
 *  shake until the system rebinds the service — no app-side code,
 *  foreground service included, can run while its process is dead.
 *  1.4.45 supersedes the 1.4.44 no-FGS call: Wafy reports the gap
 *  never happens in MacroDroid, whose shake trigger lives in a
 *  persistent foreground service, not an accessibility service.
 *  This monitor now runs inside ShakeForegroundService
 *  (START_STICKY, IMPORTANCE_MIN notification), so process death
 *  is both far less likely and healed by a system restart of the
 *  shake service itself; the dual channels below are unchanged. */
object ShakeLifecycle {
    enum class Action { NONE, REGISTER, FLUSH, REREGISTER, UNREGISTER }

    /** Safety-net tick only (1.4.44): normal recovery is synchronous
     *  via the sibling channel; this covers both-channels-dead. */
    const val WATCHDOG_MS = 1_000L
    /** 50 Hz samples: silence this long while registered = dropped. */
    const val STALE_MS = 1_200L
    /** A channel silent this long while its sibling delivers is
     *  re-registered synchronously by the sibling (1.4.44). */
    const val SIBLING_STALE_MS = 400L
    /** Silence this long: flush once before the staleness verdict. */
    const val FLUSH_AFTER_MS = 400L
    /** Immediate registerListener attempts per call before giving up
     *  to the safety net (1.4.44: no waiting for a tick to retry). */
    const val REGISTER_ATTEMPTS = 3

    /** The dedicated shake foreground service runs exactly while
     *  shake-to-volume is enabled (1.4.45, MacroDroid pattern). */
    fun shouldRunForegroundService(enabled: Boolean): Boolean = enabled

    /** Recents-swipe kill (1.4.64): One UI can stop the FGS when
     *  the task is swiped away even though shake stays enabled;
     *  onTaskRemoved then self-restarts via AlarmManager. Only
     *  while enabled — a disabled shake must stay dead. */
    fun shouldRestartOnTaskRemoved(enabled: Boolean): Boolean = enabled

    /** Channel thread reuse (1.4.65 perf audit, phone 2026-12-31:
     *  capsule-shake-a/b each existed TWICE): registerSync created a
     *  fresh HandlerThread on every register and overwrote the ref,
     *  so each screen off/on cycle leaked two urgent-priority
     *  threads forever. A still-alive channel thread is reused;
     *  only a dead/absent one (or an explicit reregister, which
     *  quits first) gets a fresh thread. */
    fun reuseChannelThread(threadAlive: Boolean, hasHandler: Boolean): Boolean =
        threadAlive && hasHandler

    /** Registered for the whole screen-on period (1.4.44): locked
     *  included, so unlock has zero registration gap. */
    fun shouldRegister(enabled: Boolean, interactive: Boolean): Boolean =
        enabled && interactive

    /** Firing stays gated: no volume panel from the lockscreen. */
    fun shouldFire(enabled: Boolean, interactive: Boolean, locked: Boolean): Boolean =
        enabled && interactive && !locked

    fun needsReregister(
        registered: Boolean, lastEventAtMs: Long, registeredAtMs: Long, nowMs: Long,
    ): Boolean {
        if (!registered) return false
        val since = maxOf(lastEventAtMs, registeredAtMs)
        return since > 0 && nowMs - since > STALE_MS
    }

    /** What a delivering channel must do about its sibling RIGHT NOW,
     *  synchronously on this sample (1.4.44 zero-gap path). */
    fun siblingAction(
        siblingRegistered: Boolean, siblingThreadAlive: Boolean,
        siblingLastEventAtMs: Long, siblingRegisteredAtMs: Long, nowMs: Long,
    ): Action {
        if (!siblingRegistered) return Action.REGISTER
        if (!siblingThreadAlive) return Action.REREGISTER
        val since = maxOf(siblingLastEventAtMs, siblingRegisteredAtMs)
        if (since > 0 && nowMs - since > SIBLING_STALE_MS) return Action.REREGISTER
        return Action.NONE
    }

    /** One safety-net watchdog decision for one channel. */
    fun decide(
        enabled: Boolean, interactive: Boolean,
        registered: Boolean, threadAlive: Boolean,
        lastEventAtMs: Long, registeredAtMs: Long, nowMs: Long,
        flushedSinceEvent: Boolean,
    ): Action {
        if (!shouldRegister(enabled, interactive))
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

/** Pure firing decision (unit-tested, 1.4.45): the island handler
 *  is only consulted for island styles, and a dead/absent island
 *  (accessibility service down) falls back to the system panel. */
object ShakeFiring {
    fun useIslandVolume(systemStyle: Boolean, island: () -> Boolean): Boolean =
        !systemStyle && island()
}

/** Pure sample-gap diagnostics decision (unit-tested, 1.4.64):
 *  logcat one line when accepted samples gap >400 ms while
 *  registered, throttled so a freeze/unfreeze burst cannot spam.
 *  Diagnostics only — no wakelock, no behaviour change. */
object ShakeGapDiagnostics {
    const val GAP_LOG_MS = 400L
    const val GAP_LOG_THROTTLE_MS = 5_000L
    fun shouldLog(prevAcceptedAtMs: Long, nowMs: Long, lastLogAtMs: Long): Boolean =
        prevAcceptedAtMs > 0 && nowMs - prevAcceptedAtMs > GAP_LOG_MS &&
            nowMs - lastLogAtMs >= GAP_LOG_THROTTLE_MS
}

/** Deduplicates the two redundant channels: both receive the same
 *  sensor event (identical timestamp); the detector sees it once. */
class ShakeSampleGate {
    private var lastTimestampNs = Long.MIN_VALUE
    @Synchronized fun accept(timestampNs: Long): Boolean {
        if (timestampNs <= lastTimestampNs) {
            // Backward jump >1 s = new sensor clock epoch (clock
            // reset / buffered old events, 1.4.64): accept as the
            // new base instead of rejecting every sample until the
            // new clock catches up to the old one. Small backward
            // steps are still duplicate/out-of-order channel noise.
            if (lastTimestampNs - timestampNs <= EPOCH_JUMP_NS) return false
        }
        lastTimestampNs = timestampNs
        return true
    }
    companion object { const val EPOCH_JUMP_NS = 1_000_000_000L }
    @Synchronized fun reset() { lastTimestampNs = Long.MIN_VALUE }
}

class ShakeVolumeMonitor(
    private val ctx: Context,
    private val prefs: Prefs,
    /** Island-slider style (1.2.0): true if the island took the flick. */
    private val onIslandVolume: (() -> Boolean)? = null,
) : SensorEventListener {
    private val sensors = ctx.getSystemService(SensorManager::class.java)
    private val power = ctx.getSystemService(PowerManager::class.java)
    private val keyguard = ctx.getSystemService(KeyguardManager::class.java)
    private val detector = ShakeDetector(prefs.shakeSensitivity)
    private val detectorLock = Any()
    private val sampleGate = ShakeSampleGate()
    private val handler = Handler(Looper.getMainLooper())
    // Watchdog on its OWN thread (1.4.64): on the main looper it
    // stalled exactly when main was busy/frozen — the moment the
    // safety net was needed. Main handler now only posts the panel.
    private var watchdogThread: HandlerThread? = null
    private var watchdogHandler: Handler? = null
    @Volatile private var lastAcceptedAtMs = 0L
    @Volatile private var lastGapLogAtMs = 0L
    @Volatile private var started = false
    // Cached gate state, healed live on the next sample if a broadcast
    // was missed (1.4.44: no tick in the unlock path).
    @Volatile private var interactive = false
    @Volatile private var locked = true
    @Volatile private var gateOpen = false

    /** One redundant listener channel: own thread, own registration.
     *  Either channel alone keeps detection continuous. */
    private inner class Channel(val name: String) : SensorEventListener {
        @Volatile var registered = false
        @Volatile var lastEventAtMs = 0L
        @Volatile var registeredAtMs = 0L
        @Volatile var flushedSinceEvent = false
        @Volatile var lastRecoveryAtMs = 0L
        var thread: HandlerThread? = null
        var threadHandler: Handler? = null
        val lock = Any()

        fun threadAlive() = thread?.isAlive == true

        /** Synchronous registration with immediate retries on fresh
         *  threads (1.4.44): a silent false/exception never waits for
         *  the watchdog. Returns true when registered. */
        fun registerSync(): Boolean {
            synchronized(lock) {
                if (registered) return true
                val accel = sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
                    ?: return false
                repeat(ShakeLifecycle.REGISTER_ATTEMPTS) { attempt ->
                    // 1.4.65: reuse the live channel thread (screen
                    // off/on must not leak a thread pair per cycle);
                    // retries after a failed register get fresh ones.
                    val reuse = attempt == 0 && ShakeLifecycle.reuseChannelThread(
                        threadAlive(), threadHandler != null)
                    val t = if (reuse) thread!!
                        else HandlerThread(name, Process.THREAD_PRIORITY_URGENT_DISPLAY).apply { start() }
                    val h = if (reuse) threadHandler!! else Handler(t.looper)
                    lastEventAtMs = 0L; flushedSinceEvent = false
                    registeredAtMs = SystemClock.uptimeMillis()
                    val ok = try {
                        sensors.registerListener(
                            this, accel, SAMPLE_PERIOD_US, BATCH_LATENCY_US, h)
                    } catch (_: Exception) { false }
                    if (ok) {
                        thread = t; threadHandler = h; registered = true
                        return true
                    }
                    t.quitSafely()
                    if (t === thread) { thread = null; threadHandler = null }
                }
                return false
            }
        }

        fun unregisterSync() {
            synchronized(lock) {
                if (!registered) return
                registered = false
                try { sensors?.unregisterListener(this) } catch (_: Exception) {}
            }
        }

        /** Drop and re-register on a fresh thread, synchronously. */
        fun reregisterSync() {
            unregisterSync()
            synchronized(lock) {
                thread?.quitSafely(); thread = null; threadHandler = null
            }
            registerSync()
        }

        override fun onSensorChanged(event: SensorEvent) =
            onSample(this, event)

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    }

    private val channels = listOf(
        Channel("capsule-shake-a"), Channel("capsule-shake-b"))

    // Safety net only (1.4.44): both channels dead together. Normal
    // recovery is synchronous via the sibling channel / registerSync.
    private val watchdog = object : Runnable {
        override fun run() {
            if (!started) return
            refreshGateCache()
            for (ch in channels) {
                when (ShakeLifecycle.decide(
                    enabled = prefs.shakeVolume,
                    interactive = interactive,
                    registered = ch.registered,
                    threadAlive = ch.threadAlive(),
                    lastEventAtMs = ch.lastEventAtMs,
                    registeredAtMs = ch.registeredAtMs,
                    nowMs = SystemClock.uptimeMillis(),
                    flushedSinceEvent = ch.flushedSinceEvent,
                )) {
                    ShakeLifecycle.Action.NONE -> {}
                    ShakeLifecycle.Action.REGISTER -> ch.registerSync()
                    ShakeLifecycle.Action.REREGISTER -> ch.reregisterSync()
                    ShakeLifecycle.Action.UNREGISTER -> ch.unregisterSync()
                    ShakeLifecycle.Action.FLUSH -> {
                        ch.flushedSinceEvent = true
                        try { sensors?.flush(ch) } catch (_: Exception) {}
                    }
                }
            }
            watchdogHandler?.postDelayed(this, ShakeLifecycle.WATCHDOG_MS)
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    interactive = false
                    // Battery: no sensor in a pocket. SCREEN_ON
                    // re-registers synchronously below.
                    for (ch in channels) ch.unregisterSync()
                    synchronized(detectorLock) { detector.reset() }
                    sampleGate.reset(); gateOpen = false
                }
                Intent.ACTION_SCREEN_ON -> {
                    interactive = true
                    refreshGateCache()
                    // Synchronous: registered before any flick can
                    // physically happen, lockscreen included.
                    if (prefs.shakeVolume)
                        for (ch in channels) ch.registerSync()
                }
                Intent.ACTION_USER_PRESENT, Intent.ACTION_USER_UNLOCKED -> {
                    locked = false
                    refreshGateCache()
                }
            }
        }
    }

    private fun refreshGateCache() {
        interactive = power?.isInteractive == true
        locked = keyguard?.isKeyguardLocked == true
    }

    fun start() {
        if (started) return
        started = true
        try {
            ctx.registerReceiver(screenReceiver, IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_USER_UNLOCKED)
            })
        } catch (_: Exception) {}
        refresh()
        val wt = HandlerThread(
            "capsule-shake-watchdog", Process.THREAD_PRIORITY_URGENT_DISPLAY,
        ).apply { start() }
        watchdogThread = wt
        watchdogHandler = Handler(wt.looper).also {
            it.postDelayed(watchdog, ShakeLifecycle.WATCHDOG_MS)
        }
    }

    fun stop() {
        if (!started) return
        started = false
        watchdogHandler?.removeCallbacks(watchdog)
        watchdogThread?.quitSafely(); watchdogThread = null; watchdogHandler = null
        for (ch in channels) {
            ch.unregisterSync()
            synchronized(ch.lock) {
                ch.thread?.quitSafely(); ch.thread = null; ch.threadHandler = null
            }
        }
        try { ctx.unregisterReceiver(screenReceiver) } catch (_: Exception) {}
    }

    /** Settings changed or external refresh: synchronous, no tick. */
    fun refresh() {
        if (!started) return
        detector.sensitivity = prefs.shakeSensitivity
        refreshGateCache()
        if (ShakeLifecycle.shouldRegister(prefs.shakeVolume, interactive)) {
            for (ch in channels) if (!ch.registered) ch.registerSync()
        } else {
            for (ch in channels) ch.unregisterSync()
        }
    }

    private fun onSample(from: Channel, event: SensorEvent) {
        val now = SystemClock.uptimeMillis()
        from.lastEventAtMs = now
        from.flushedSinceEvent = false
        if (!started) return
        // Zero-gap sibling recovery: this delivering channel heals
        // the other one synchronously, throttled only against a
        // pathological register-failure loop.
        val sibling = if (from === channels[0]) channels[1] else channels[0]
        if (ShakeLifecycle.shouldRegister(prefs.shakeVolume, interactive) &&
            now - sibling.lastRecoveryAtMs > RECOVERY_THROTTLE_MS) {
            when (ShakeLifecycle.siblingAction(
                sibling.registered, sibling.threadAlive(),
                sibling.lastEventAtMs, sibling.registeredAtMs, now)) {
                ShakeLifecycle.Action.REGISTER -> {
                    sibling.lastRecoveryAtMs = now; sibling.registerSync()
                }
                ShakeLifecycle.Action.REREGISTER -> {
                    sibling.lastRecoveryAtMs = now; sibling.reregisterSync()
                }
                else -> {}
            }
        }
        // Firing gate, healed live: a missed unlock broadcast is
        // corrected by this very sample, not a later tick.
        if (!ShakeLifecycle.shouldFire(prefs.shakeVolume, interactive, locked)) {
            refreshGateCache()
            if (!ShakeLifecycle.shouldFire(prefs.shakeVolume, interactive, locked)) {
                gateOpen = false
                return
            }
        }
        if (!gateOpen) {
            gateOpen = true
            synchronized(detectorLock) { detector.reset() }
            sampleGate.reset(); lastAcceptedAtMs = 0L
        }
        val v = event.values
        if (v.size < 3) return
        if (!sampleGate.accept(event.timestamp)) return
        if (from.registered && ShakeGapDiagnostics.shouldLog(
                lastAcceptedAtMs, now, lastGapLogAtMs)) {
            lastGapLogAtMs = now
            Log.w("CapsuleShake",
                "sample gap ${now - lastAcceptedAtMs}ms at uptime=$now " +
                    "wall=${System.currentTimeMillis()} channel=${from.name}")
        }
        lastAcceptedAtMs = now
        val fired = try {
            synchronized(detectorLock) {
                detector.feed(v[0], v[1], v[2], event.timestamp / 1_000_000L)
            }
        } catch (_: Exception) {
            synchronized(detectorLock) { detector.reset() }
            false
        }
        if (fired) handler.post { showVolumePanel() }
    }

    // Kept for the class-level SensorEventListener contract; samples
    // arrive on the two channels, never here.
    override fun onSensorChanged(event: SensorEvent) {}
    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun showVolumePanel() {
        // Island if the accessibility service is alive to show it;
        // otherwise (or System style) the system panel — shake
        // must never die with the accessibility service (1.4.45).
        if (ShakeFiring.useIslandVolume(
                prefs.volumeSliderStyle == VolumeLogic.Style.SYSTEM,
            ) { onIslandVolume?.invoke() == true }) return
        val am = ctx.getSystemService(AudioManager::class.java) ?: return
        try {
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
        /** No FIFO batching (1.4.39): unbatched delivery, both channels. */
        const val BATCH_LATENCY_US = 0
        /** Min interval between sibling recovery attempts (1.4.44). */
        const val RECOVERY_THROTTLE_MS = 250L
    }
}
