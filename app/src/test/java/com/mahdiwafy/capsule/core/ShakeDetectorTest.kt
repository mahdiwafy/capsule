package com.mahdiwafy.capsule.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 1.1.0 flick detector: one fast sideways flick (linear peak + jerk +
 * reversal), far gentler than the old 2.3 g two-peak shake. Walking,
 * bumps and vertical bobbing must never trigger.
 *
 * Samples are raw accelerometer vectors, gravity included, phone upright:
 * gravity = +y. A sideways flick is linear acceleration along x.
 */
class ShakeDetectorTest {
    @org.junit.Test fun shakeZeroGapRegistration() {
        // 1.4.44 (Wafy: zero downtime): registered for the WHOLE
        // screen-on period, lockscreen included — unlock has no
        // registration gap. Only firing is gated on unlocked.
        org.junit.Assert.assertTrue(ShakeLifecycle.shouldRegister(true, true))
        org.junit.Assert.assertFalse(ShakeLifecycle.shouldRegister(true, false))
        org.junit.Assert.assertFalse(ShakeLifecycle.shouldRegister(false, true))
        // 1.4.65: live channel thread reused, dead/handlerless not.
        org.junit.Assert.assertTrue(ShakeLifecycle.reuseChannelThread(true, true))
        org.junit.Assert.assertFalse(ShakeLifecycle.reuseChannelThread(false, true))
        org.junit.Assert.assertFalse(ShakeLifecycle.reuseChannelThread(true, false))
        org.junit.Assert.assertTrue(ShakeLifecycle.shouldFire(true, true, false))
        org.junit.Assert.assertFalse(ShakeLifecycle.shouldFire(true, true, true))
        org.junit.Assert.assertFalse(ShakeLifecycle.shouldFire(true, false, false))
        // Safety-net staleness verdicts unchanged.
        org.junit.Assert.assertTrue(ShakeLifecycle.needsReregister(true, 1_000, 500, 2_300))
        org.junit.Assert.assertFalse(ShakeLifecycle.needsReregister(true, 1_000, 500, 2_000))
        org.junit.Assert.assertTrue(ShakeLifecycle.needsReregister(true, 0, 1_000, 2_300))
    }

    @org.junit.Test fun shakeSiblingRecoveryIsSynchronous() {
        // The delivering channel heals its sibling on THIS sample:
        // dropped listener, dead thread, and silent channel all
        // recover immediately, never waiting for the watchdog tick.
        val a = ShakeLifecycle.Action::class.java
        org.junit.Assert.assertEquals(ShakeLifecycle.Action.REGISTER,
            ShakeLifecycle.siblingAction(false, false, 0, 0, 10_000))
        org.junit.Assert.assertEquals(ShakeLifecycle.Action.REREGISTER,
            ShakeLifecycle.siblingAction(true, false, 9_990, 9_000, 10_000))
        org.junit.Assert.assertEquals(ShakeLifecycle.Action.REREGISTER,
            ShakeLifecycle.siblingAction(true, true, 9_500, 9_000, 10_000))
        org.junit.Assert.assertEquals(ShakeLifecycle.Action.REREGISTER,
            ShakeLifecycle.siblingAction(true, true, 0, 9_500, 10_000))
        // Healthy sibling delivering at 50 Hz: no churn.
        org.junit.Assert.assertEquals(ShakeLifecycle.Action.NONE,
            ShakeLifecycle.siblingAction(true, true, 9_990, 9_000, 10_000))
        // Register retries happen inside the same call.
        org.junit.Assert.assertTrue(ShakeLifecycle.REGISTER_ATTEMPTS >= 2)
    }

    @org.junit.Test fun shakeDualChannelDedupe() {
        // Both redundant channels receive the same event; the
        // detector must see each timestamp exactly once, in order,
        // whichever channel delivers first.
        val gate = ShakeSampleGate()
        org.junit.Assert.assertTrue(gate.accept(1_000))
        org.junit.Assert.assertFalse(gate.accept(1_000))
        org.junit.Assert.assertTrue(gate.accept(1_020))
        org.junit.Assert.assertFalse(gate.accept(1_010))
        gate.reset()
        org.junit.Assert.assertTrue(gate.accept(500))
    }

    @org.junit.Test fun shakeWatchdogIsOnlySafetyNet() {
        fun decide(
            enabled: Boolean = true, interactive: Boolean = true,
            registered: Boolean = true, threadAlive: Boolean = true,
            lastEvent: Long = 10_000, registeredAt: Long = 9_000, now: Long = 10_100,
            flushed: Boolean = false,
        ) = ShakeLifecycle.decide(enabled, interactive, registered, threadAlive,
            lastEvent, registeredAt, now, flushed)
        org.junit.Assert.assertEquals(ShakeLifecycle.Action.NONE, decide())
        org.junit.Assert.assertEquals(ShakeLifecycle.Action.REGISTER, decide(registered = false))
        // Screen off / disabled unregister; LOCKED no longer does
        // (1.4.44 persistent registration, firing gated instead).
        org.junit.Assert.assertEquals(ShakeLifecycle.Action.UNREGISTER, decide(interactive = false))
        org.junit.Assert.assertEquals(ShakeLifecycle.Action.UNREGISTER, decide(enabled = false))
        org.junit.Assert.assertEquals(ShakeLifecycle.Action.NONE,
            decide(interactive = false, registered = false))
        org.junit.Assert.assertEquals(ShakeLifecycle.Action.REREGISTER, decide(threadAlive = false))
        org.junit.Assert.assertEquals(ShakeLifecycle.Action.FLUSH, decide(now = 10_500))
        org.junit.Assert.assertEquals(ShakeLifecycle.Action.REREGISTER, decide(now = 11_300))
    }

    @org.junit.Test fun sampleGapReseedsDetector() {
        // 1.4.39: events stop >1 s mid-candidate (listener dropped /
        // process frozen), then resume in a new orientation. The gap
        // must reseed, not expire as sustained motion raising the
        // baseline and blocking the next flick.
        val d = ShakeDetector(2)
        var t = d.rest(0)
        // Start a candidate, then silence.
        assertFalse(d.feed(2f, g, 0f, t)); t += 40
        assertFalse(d.feed(3f, g, 0f, t))
        // Resume 5 s later, phone now landscape (gravity along +x).
        t += 5_000
        repeat(10) { assertFalse(d.feed(g, 0f, 0f, t)); t += 40 }
        // A normal flick right after must still fire (portrait rest +
        // flick on a fresh detector is covered elsewhere; here the
        // point is no poisoned baseline after the gap).
        val d2 = ShakeDetector(2)
        var t2 = d2.rest(0)
        assertFalse(d2.feed(2f, g, 0f, t2)); t2 += 40
        t2 += 5_000
        t2 = d2.rest(t2)
        assertTrue(d2.flick(t2, peak = 6f, reverse = 3.5f))
    }

    private val g = ShakeDetector.GRAVITY

    /** Rest samples so the gravity filter and baseline settle. */
    private fun ShakeDetector.rest(fromMs: Long, count: Int = 10): Long {
        var t = fromMs
        repeat(count) { assertFalse(feed(0f, g, 0f, t)); t += 40 }
        return t
    }

    /** One flick: fast sideways push to [peak] m/s² linear, then reversal to -[reverse]. */
    private fun ShakeDetector.flick(t0: Long, peak: Float, reverse: Float): Boolean {
        // 40 ms samples: rise in ~80 ms, brief top, reverse, settle.
        val xs = listOf(peak * 0.45f, peak, peak * 0.8f, -reverse * 0.5f, -reverse, -reverse * 0.4f, 0f)
        var t = t0; var fired = false
        for (x in xs) { if (feed(x, g, 0f, t)) fired = true; t += 40 }
        return fired
    }

    @Test fun gentleFlickTriggersOnLight() {
        val d = ShakeDetector(3)
        val t = d.rest(0)
        // Peak linear 6 m/s²: total acceleration peaks around 1.17 g —
        // nowhere near the old 2.3 g two-peak requirement.
        assertTrue(d.flick(t, peak = 6f, reverse = 3.5f))
    }

    @Test fun easyFlickTriggersOnNormal() {
        val d = ShakeDetector(2)
        val t = d.rest(0)
        assertTrue(d.flick(t, peak = 9f, reverse = 5f))
    }

    @Test fun gentleFlickDoesNotTriggerOnHard() {
        val d = ShakeDetector(1)
        val t = d.rest(0)
        assertFalse(d.flick(t, peak = 9f, reverse = 5f))
        val t2 = d.rest(t + 2_000)
        assertTrue(d.flick(t2, peak = 13f, reverse = 8f))
    }

    @Test fun walkingNeverTriggers() {
        // Vertical bobbing along gravity + small sway, ~1.8 steps/s, 6 s,
        // even on Light. Linear peaks reach ~5 m/s² vertically.
        val d = ShakeDetector(3)
        var t = d.rest(0)
        repeat(150) { i ->
            val phase = 2 * PI * 1.8 * (i * 0.04)
            val ly = (5.0 * sin(phase)).toFloat()
            val lx = (1.5 * sin(phase / 2)).toFloat()
            assertFalse("walking sample $i", d.feed(lx, g + ly, 0f, t))
            t += 40
        }
    }

    @Test fun sidewaysSwayWhileWalkingDoesNotTrigger() {
        // Already moving (baseline high): a sideways swing at walking
        // cadence must not start a candidate.
        val d = ShakeDetector(3)
        var t = d.rest(0)
        repeat(150) { i ->
            val phase = 2 * PI * 1.4 * (i * 0.04)
            val lx = (6.0 * sin(phase)).toFloat()
            val ly = (4.0 * sin(phase * 1.3)).toFloat()
            assertFalse("sway sample $i", d.feed(lx, g + ly, 0f, t))
            t += 40
        }
    }

    @Test fun singleBumpNeverTriggers() {
        val d = ShakeDetector(3)
        var t = d.rest(0)
        // Hard sideways bump, no reversal: put down / knocked.
        for (x in listOf(4f, 9f, 6f, 1f, 0f, 0f)) {
            assertFalse(d.feed(x, g, 0f, t)); t += 40
        }
    }

    @Test fun slowPushNeverTriggers() {
        // Same peak as a Light flick but reached slowly (low jerk) and
        // released slowly: a deliberate move, not a flick.
        val d = ShakeDetector(3)
        var t = d.rest(0)
        val xs = listOf(1f, 2f, 3f, 4f, 5f, 6f, 5f, 4f, 3f, 2f, 1f, 0f, -1f, -2f, -3f, -3.5f, -2f, 0f)
        for (x in xs) { assertFalse(d.feed(x, g, 0f, t)); t += 40 }
    }

    @Test fun verticalFlickDoesNotTrigger() {
        // Up-down shake along gravity (like walking bob, but sharper):
        // sideways-only rule rejects it.
        val d = ShakeDetector(3)
        var t = d.rest(0)
        for (ly in listOf(3f, 7f, 5f, -2f, -4f, 0f)) {
            assertFalse(d.feed(0f, g + ly, 0f, t)); t += 40
        }
    }

    /**
     * One-sided sideways tilt (MacroDroid "shake sideways"): phone upright,
     * quickly rolled to [deg] on ONE side and held there — no wiggle back.
     * Raw vector is pure gravity rotated in the x-y plane.
     */
    private fun ShakeDetector.tilt(t0: Long, anglesDeg: List<Float>): Boolean {
        var t = t0; var fired = false
        for (deg in anglesDeg) {
            val rad = Math.toRadians(deg.toDouble())
            if (feed((g * sin(rad)).toFloat(), (g * cos(rad)).toFloat(), 0f, t)) fired = true
            t += 40
        }
        return fired
    }

    @Test fun oneSidedSidewaysTiltTriggersOnLight() {
        // Quick ~27° tilt to the left (negative x, right-hand grip), held.
        // No reversal, no second side — this is Wafy's actual gesture.
        val d = ShakeDetector(3)
        val t = d.rest(0)
        assertTrue(d.tilt(t, listOf(-8f, -18f, -25f, -27f, -27f, -27f)))
    }

    @Test fun oneSidedSidewaysTiltTriggersOnNormal() {
        val d = ShakeDetector(2)
        val t = d.rest(0)
        assertTrue(d.tilt(t, listOf(-10f, -24f, -36f, -38f, -38f, -38f)))
    }

    @Test fun gentleTiltDoesNotTriggerOnHard() {
        val d = ShakeDetector(1)
        val t = d.rest(0)
        assertFalse(d.tilt(t, listOf(-8f, -18f, -25f, -27f, -27f, -27f)))
        val t2 = d.rest(t + 2_000)
        assertTrue(d.tilt(t2, listOf(-14f, -32f, -46f, -48f, -48f, -48f)))
    }

    @Test fun slowSidewaysTiltNeverTriggers() {
        // Same final angle as a Light flick, reached slowly (low jerk):
        // deliberately turning the phone to show someone, not a hentakan.
        val d = ShakeDetector(3)
        val t = d.rest(0)
        assertFalse(d.tilt(t, (1..16).map { -it * 2.5f } + listOf(-40f, -40f, -40f)))
    }

    @Test fun forwardPitchTiltDoesNotTrigger() {
        // Fast tilt forward (gravity rotates into z, x stays ~0): not sideways.
        val d = ShakeDetector(3)
        var t = d.rest(0)
        for (deg in listOf(10f, 24f, 36f, 38f, 38f, 38f)) {
            val rad = Math.toRadians(deg.toDouble())
            assertFalse(d.feed(0f, (g * cos(rad)).toFloat(), (g * sin(rad)).toFloat(), t)); t += 40
        }
    }

    @Test fun walkingRollSwayNeverTriggers() {
        // Walking with the phone rolling ±12° at step cadence plus vertical
        // bob, on Light: angle and baseline gates must reject it.
        val d = ShakeDetector(3)
        var t = d.rest(0)
        repeat(150) { i ->
            val phase = 2 * PI * 1.8 * (i * 0.04)
            val rad = Math.toRadians(12.0 * sin(phase))
            val bob = (3.0 * sin(phase * 2)).toFloat()
            assertFalse("walking sway $i", d.feed(
                (g * sin(rad)).toFloat(), (g * cos(rad)).toFloat() + bob, 0f, t))
            t += 40
        }
    }

    @Test fun rollHoldFiresAfterAbout40msAt50Hz() {
        val d = ShakeDetector(3)
        var t = 0L
        repeat(20) { assertFalse(d.feed(0f, g, 0f, t)); t += 20 }
        var firedAt = -1L
        val t0 = t
        for (deg in listOf(-8f, -18f, -25f, -27f, -27f, -27f, -27f, -27f)) {
            val rad = Math.toRadians(deg.toDouble())
            if (d.feed((g * sin(rad)).toFloat(), (g * cos(rad)).toFloat(), 0f, t) && firedAt < 0) firedAt = t
            t += 20
        }
        assertTrue("fired", firedAt > 0)
        assertTrue("firedAt-t0=${'$'}{firedAt - t0}", firedAt - t0 <= 140)
    }

    @Test fun cooldownSuppressesRetrigger() {
        val d = ShakeDetector(2)
        var t = d.rest(0)
        assertTrue(d.flick(t, peak = 9f, reverse = 5f))
        // Immediate second flick: inside the 400 ms cooldown (1.4.64,
        // was 800 ms — perceived as a dead spell on retry).
        assertFalse(d.flick(t + 240, peak = 9f, reverse = 5f))
        // After cooldown (and a rest) it works again.
        t = d.rest(t + 2_400)
        assertTrue(d.flick(t, peak = 9f, reverse = 5f))
    }

    // --- 1.4.36 reliability: Wafy reported >75% of shakes did nothing ---

    @Test fun weakSnapBackTiltTriggersOnNormal() {
        // Real flick: quick ~24° tilt and straight back, no stable hold.
        // The old stable-40ms-hold + 28° Normal gate missed this.
        val d = ShakeDetector(2)
        val t = d.rest(0)
        assertTrue(d.tilt(t, listOf(-7f, -16f, -24f, -23f, -14f, -4f, 0f)))
    }

    @Test fun weakTiltTriggersOnLightStrongOnHard() {
        val light = ShakeDetector(3)
        assertTrue(light.tilt(light.rest(0), listOf(-6f, -14f, -20f, -19f, -8f, 0f)))
        val hard = ShakeDetector(1)
        assertTrue(hard.tilt(hard.rest(0), listOf(-12f, -26f, -38f, -36f, -16f, 0f)))
    }

    @Test fun mediumReversalFlickTriggersOnNormal() {
        val d = ShakeDetector(2)
        val t = d.rest(0)
        assertTrue(d.flick(t, peak = 6f, reverse = 3.2f))
    }

    @Test fun landscapeSidewaysTiltTriggers() {
        // Landscape: gravity along +x, screen-sideways tilt rotates
        // gravity toward y. The old upright-y roll gate was dead here.
        for (sens in listOf(2, 3)) {
            val d = ShakeDetector(sens)
            var t = 0L
            repeat(10) { assertFalse(d.feed(g, 0f, 0f, t)); t += 40 }
            var fired = false
            for (deg in listOf(7f, 16f, 24f, 23f, 14f, 4f, 0f)) {
                val rad = Math.toRadians(deg.toDouble())
                if (d.feed((g * cos(rad)).toFloat(), (g * sin(rad)).toFloat(), 0f, t)) fired = true
                t += 40
            }
            assertTrue("sensitivity $sens", fired)
        }
    }

    @Test fun gamingMotionDoesNotTrigger() {
        // Ordinary game handling: continuous small rolls +-10° with bob,
        // even on Light, must not fire.
        val d = ShakeDetector(3)
        var t = d.rest(0)
        repeat(200) { i ->
            val phase = 2 * PI * 0.9 * (i * 0.04)
            val rad = Math.toRadians(10.0 * sin(phase))
            val bob = (2.0 * sin(phase * 2.3)).toFloat()
            assertFalse("gaming sample $i", d.feed(
                (g * sin(rad)).toFloat(), (g * cos(rad)).toFloat() + bob, 0f, t))
            t += 40
        }
    }

    @Test fun flickAfterGamingMotionStillTriggers() {
        // Baseline gate must recover quickly after movement stops.
        val d = ShakeDetector(2)
        var t = d.rest(0)
        repeat(75) { i ->
            val phase = 2 * PI * 1.4 * (i * 0.04)
            d.feed((3.0 * sin(phase)).toFloat(), g + (2.0 * sin(phase * 1.3)).toFloat(), 0f, t)
            t += 40
        }
        t = d.rest(t, count = 8) // ~320 ms quiet
        assertTrue(d.tilt(t, listOf(-7f, -16f, -24f, -23f, -14f, -4f, 0f)))
    }

    // --- 1.4.37: 1.4.36 could die completely; gentle Normal flick ---

    @Test fun gentleTiltTriggersOnNormal() {
        // Wafy: flick lembut saja, kasian OIS. ~21 deg snap-back, Normal.
        val d = ShakeDetector(2)
        val t = d.rest(0)
        assertTrue(d.tilt(t, listOf(-6f, -14f, -21f, -20f, -11f, -3f, 0f)))
    }

    @Test fun staleGravityRecoversAndFlickTriggers() {
        // Phone flat when the listener registered, then picked up and
        // held upright: 1.4.36 never relearned gravity (linear < 2 gate)
        // and detection stayed dead until a screen cycle.
        val d = ShakeDetector(2)
        var t = 0L
        repeat(25) { assertFalse(d.feed(0f, 0f, g, t)); t += 20 }
        repeat(100) { assertFalse(d.feed(0f, g, 0f, t)); t += 20 }
        var fired = false
        for (deg in listOf(-7f, -16f, -24f, -23f, -14f, -4f, 0f)) {
            val rad = Math.toRadians(deg.toDouble())
            if (d.feed((g * sin(rad)).toFloat(), (g * cos(rad)).toFloat(), 0f, t)) fired = true
            t += 20
        }
        assertTrue(fired)
    }

    @Test fun retryFlickAfterFailedAttemptTriggers() {
        // A too-weak attempt, then a proper flick 400 ms later: the
        // 1.4.36 strong-motion lockout refreshed itself and ate retries.
        val d = ShakeDetector(2)
        var t = d.rest(0)
        d.tilt(t, listOf(-5f, -11f, -15f, -9f, -2f, 0f))
        t += 6 * 40 + 400
        assertTrue(d.tilt(t, listOf(-7f, -16f, -24f, -23f, -14f, -4f, 0f)))
    }

    @org.junit.Test fun shakeForegroundServiceRunsOnlyWhenEnabled() {
        // 1.4.45 (MacroDroid pattern): the dedicated shake FGS runs
        // exactly while shake-to-volume is enabled — no permanent
        // notification when the feature is off.
        org.junit.Assert.assertTrue(ShakeLifecycle.shouldRunForegroundService(true))
        org.junit.Assert.assertFalse(ShakeLifecycle.shouldRunForegroundService(false))
    }

    @org.junit.Test fun shakeFiringFallsBackWhenIslandDead() {
        // Island alive + island style: island takes the flick.
        org.junit.Assert.assertTrue(ShakeFiring.useIslandVolume(false) { true })
        // Accessibility/island dead: fall back to system panel.
        org.junit.Assert.assertFalse(ShakeFiring.useIslandVolume(false) { false })
        // System style: island handler is never even consulted.
        var consulted = false
        org.junit.Assert.assertFalse(
            ShakeFiring.useIslandVolume(true) { consulted = true; true })
        org.junit.Assert.assertFalse(consulted)
    }

    // --- 1.4.64: shake drop fix (strong candidate ate the window) ---

    @Test fun retryAfterStrongNonQualifyingCandidateTriggers() {
        // Hard first flick that never qualifies (bump: peak 9, no
        // reversal, raw far from 1 g so no roll), then a proper
        // retry ~400 ms after candidate start — inside the old
        // 700 ms window but past the 400 ms reversal age cap.
        // Pre-1.4.64 only WEAK candidates restarted, so the retry
        // was eaten and expiry then raised the baseline.
        val d = ShakeDetector(2)
        var t = d.rest(0)
        val t0 = t
        for (x in listOf(4f, 9f, 6f, 1f, 0f, 0f, 0f, 0f, 0f, 0f)) {
            assertFalse(d.feed(x, g, 0f, t)); t += 40
        }
        assertTrue("retry at +${t - t0}ms", d.flick(t, peak = 6f, reverse = 3.5f))
    }

    @Test fun cooldownIs400msAndRetryAfterItTriggers() {
        org.junit.Assert.assertEquals(400L, ShakeDetector.COOLDOWN_MS)
        val d = ShakeDetector(2)
        var t = d.rest(0)
        assertTrue(d.flick(t, peak = 9f, reverse = 5f))
        // 600 ms after the first flick started (~440 ms after it
        // fired): past the new cooldown, must fire again — this
        // was dead under the old 800 ms cooldown.
        assertTrue(d.flick(t + 600, peak = 9f, reverse = 5f))
    }

    @org.junit.Test fun sampleGateAcceptsBackwardEpochJump() {
        val gate = ShakeSampleGate()
        org.junit.Assert.assertTrue(gate.accept(10_000_000_000L))
        org.junit.Assert.assertFalse(gate.accept(10_000_000_000L))
        // Small backward step: duplicate/out-of-order, still rejected.
        org.junit.Assert.assertFalse(gate.accept(9_999_000_000L))
        // >1 s backward: new sensor clock epoch, accepted as new base.
        org.junit.Assert.assertTrue(gate.accept(5_000_000_000L))
        org.junit.Assert.assertTrue(gate.accept(5_020_000_000L))
        org.junit.Assert.assertFalse(gate.accept(5_020_000_000L))
    }

    @Test fun backwardClockJumpReseedsDetector() {
        val d = ShakeDetector(2)
        var t = d.rest(100_000)
        assertFalse(d.feed(2f, g, 0f, t)); t += 40
        assertFalse(d.feed(3f, g, 0f, t))
        // Clock base resets to near zero; rest + flick must work.
        t = d.rest(1_000)
        assertTrue(d.flick(t, peak = 6f, reverse = 3.5f))
    }

    @org.junit.Test fun gapDiagnosticsThrottled() {
        // No previous sample: never log.
        org.junit.Assert.assertFalse(ShakeGapDiagnostics.shouldLog(0, 10_000, 0))
        // Normal 20 ms cadence: no log.
        org.junit.Assert.assertFalse(ShakeGapDiagnostics.shouldLog(9_980, 10_000, 0))
        // Gap >400 ms: log once...
        org.junit.Assert.assertTrue(ShakeGapDiagnostics.shouldLog(9_000, 10_000, 0))
        // ...then throttled for 5 s even if gaps continue.
        org.junit.Assert.assertFalse(ShakeGapDiagnostics.shouldLog(10_000, 11_000, 10_000))
        org.junit.Assert.assertTrue(ShakeGapDiagnostics.shouldLog(14_000, 15_100, 10_000))
    }

    @org.junit.Test fun taskRemovedRestartOnlyWhenEnabled() {
        org.junit.Assert.assertTrue(ShakeLifecycle.shouldRestartOnTaskRemoved(true))
        org.junit.Assert.assertFalse(ShakeLifecycle.shouldRestartOnTaskRemoved(false))
    }
}
