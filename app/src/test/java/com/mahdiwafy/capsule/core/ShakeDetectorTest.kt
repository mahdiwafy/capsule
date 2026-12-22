package com.mahdiwafy.capsule.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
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
