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
    @org.junit.Test fun shakeLifecycleStaysAlive() {
        // Screen on + unlocked + enabled: listener must be registered
        // (the 1.3.5 bug: SCREEN_ON while locked unregistered and
        // nothing re-registered until the app was opened).
        org.junit.Assert.assertTrue(ShakeLifecycle.shouldRegister(true, true, false))
        org.junit.Assert.assertFalse(ShakeLifecycle.shouldRegister(true, true, true))
        org.junit.Assert.assertFalse(ShakeLifecycle.shouldRegister(true, false, false))
        org.junit.Assert.assertFalse(ShakeLifecycle.shouldRegister(false, true, false))
        // Watchdog: registered but silent >5s = dropped by system.
        org.junit.Assert.assertTrue(ShakeLifecycle.needsReregister(true, 1_000, 7_000))
        org.junit.Assert.assertFalse(ShakeLifecycle.needsReregister(true, 1_000, 3_000))
        org.junit.Assert.assertFalse(ShakeLifecycle.needsReregister(false, 1_000, 99_000))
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
        // Immediate second flick: inside cooldown.
        assertFalse(d.flick(t + 400, peak = 9f, reverse = 5f))
        // After cooldown (and a rest) it works again.
        t = d.rest(t + 2_400)
        assertTrue(d.flick(t, peak = 9f, reverse = 5f))
    }
}
