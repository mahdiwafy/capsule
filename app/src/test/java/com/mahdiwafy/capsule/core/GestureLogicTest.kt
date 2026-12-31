package com.mahdiwafy.capsule.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** 1.4.63: swipe-up clears/silences everywhere, sideways = queue only. */
class GestureLogicTest {
    @Test fun upActionMatrix() {
        // Ringing: silence, never clear/reject. Silenced ringing and
        // active call: collapse only. Everything else clears.
        assertEquals(GestureLogic.UpAction.SILENCE_CALL,
            GestureLogic.upAction(Kind.CALL, incoming = true, silenced = false, isPanel = false))
        assertEquals(GestureLogic.UpAction.COLLAPSE,
            GestureLogic.upAction(Kind.CALL, incoming = true, silenced = true, isPanel = false))
        assertEquals(GestureLogic.UpAction.COLLAPSE,
            GestureLogic.upAction(Kind.CALL, incoming = false, silenced = false, isPanel = false))
        for (k in Kind.entries - Kind.CALL) {
            assertEquals("$k", GestureLogic.UpAction.CLEAR,
                GestureLogic.upAction(k, incoming = false, silenced = false, isPanel = false))
        }
        assertEquals(GestureLogic.UpAction.COLLAPSE,
            GestureLogic.upAction(null, incoming = false, silenced = false, isPanel = true))
        assertEquals(GestureLogic.UpAction.COLLAPSE,
            GestureLogic.upAction(Kind.MESSAGE, incoming = false, silenced = false, isPanel = true))
    }

    @Test fun upSwipeNeedsVerticalTravel() {
        assertTrue(GestureLogic.isUpSwipe(0f, -40f, 36f))
        assertTrue(GestureLogic.isUpSwipe(20f, -40f, 36f))
        assertFalse(GestureLogic.isUpSwipe(0f, -20f, 36f)) // tap jitter
        assertFalse(GestureLogic.isUpSwipe(60f, -40f, 36f)) // sideways wins
        assertFalse(GestureLogic.isUpSwipe(0f, 40f, 36f)) // down = pop-up/expand
    }

    @Test fun sideSwipeIsQueueOnlyShape() {
        assertTrue(GestureLogic.isSideSwipe(50f, 10f, 44f))
        assertTrue(GestureLogic.isSideSwipe(-50f, -10f, 44f))
        assertFalse(GestureLogic.isSideSwipe(50f, 45f, 44f))
        assertFalse(GestureLogic.isSideSwipe(0f, -50f, 44f))
    }

    @Test fun sidepillRotatedAxes() {
        // Along-pill (vertical) = queue, both directions.
        assertTrue(GestureLogic.isSideQueueSwipe(5f, 50f, 40f))
        assertTrue(GestureLogic.isSideQueueSwipe(-5f, -50f, 40f))
        assertFalse(GestureLogic.isSideQueueSwipe(50f, 5f, 40f))
        // Outward to camera edge = rotated up (clear/silence).
        assertTrue(GestureLogic.isSideOutwardSwipe(-50f, 5f, camSideLeft = true, 36f))
        assertTrue(GestureLogic.isSideOutwardSwipe(50f, 5f, camSideLeft = false, 36f))
        assertFalse(GestureLogic.isSideOutwardSwipe(50f, 5f, camSideLeft = true, 36f))
        // Inward = expand, never clear.
        assertTrue(GestureLogic.isSideInwardSwipe(50f, 5f, camSideLeft = true, 36f))
        assertTrue(GestureLogic.isSideInwardSwipe(-50f, 5f, camSideLeft = false, 36f))
        assertFalse(GestureLogic.isSideInwardSwipe(-50f, 5f, camSideLeft = true, 36f))
    }

    @Test fun dragOffsetStrongProgressiveResistance() {
        // 1.4.65 (Wafy: hold-drag needs resistance): pill moves much
        // less than the finger from the first pixel, and the slope
        // keeps falling the farther the finger travels. maxPx here
        // is 90px for the pure curve; followDrag caps at dp(20)/dp(16).
        assertEquals(0f, GestureLogic.dragOffset(0f, 90f), 0.001f)
        // Initial slope ~0.26, nowhere near the old ~1:1.
        val first = GestureLogic.dragOffset(3f, 90f) // 1dp of finger
        assertTrue("first=$first", first in 0.6f..0.9f)
        // At real gesture thresholds the pill has barely moved:
        // 14dp notch / 28dp expanded / 44dp sideways (density 3).
        assertTrue(GestureLogic.dragOffset(42f, 90f) < 42f * 0.30f)
        assertTrue(GestureLogic.dragOffset(84f, 90f) < 84f * 0.28f)
        assertTrue(GestureLogic.dragOffset(132f, 90f) < 132f * 0.25f)
        // Still clearly visible feedback, not a dead pill.
        assertTrue(GestureLogic.dragOffset(84f, 90f) > 12f)
        // Progressive: equal extra finger travel moves the pill less
        // and less (derivative strictly falling).
        var prevStep = Float.MAX_VALUE
        var prev = 0f
        for (d in 30..300 step 30) {
            val o = GestureLogic.dragOffset(d.toFloat(), 90f)
            val step = o - prev
            assertTrue("step at $d: $step !< $prevStep", step < prevStep)
            prevStep = step; prev = o
        }
        // Bounded by max, odd-symmetric, monotonic.
        assertTrue(GestureLogic.dragOffset(10000f, 90f) <= 90f)
        assertEquals(-GestureLogic.dragOffset(50f, 90f),
            GestureLogic.dragOffset(-50f, 90f), 0.001f)
        var p = -1f
        for (d in 0..600 step 10) {
            val o = GestureLogic.dragOffset(d.toFloat(), 90f)
            assertTrue(o > p); p = o
        }
        assertEquals(0f, GestureLogic.dragOffset(50f, 0f), 0.001f)
    }

    /** Frame simulation of a 1s hold-drag at 120Hz (finger sweeps
     *  0->150dp and holds), old 1.4.63 curve vs 1.4.65: per-MOVE
     *  work is the same single exp per axis, but total pill travel
     *  (redraw distance) drops by well over half, and the release
     *  settle from the resisted offset finishes sooner with a
     *  smaller overshoot. Deterministic simulation, not a device
     *  measurement. */
    @Test fun dragResistanceFrameSimulation() {
        fun oldOffset(d: Float, max: Float) =
            max * (1f - kotlin.math.exp(-abs(d) / max)) * if (d < 0) -1f else 1f
        val density = 3f; val maxX = 20f * density // 1.4.65 cap; old cap was dp(30)
        var oldTravel = 0f; var newTravel = 0f
        var oldPrev = 0f; var newPrev = 0f
        var moves = 0
        for (frame in 0..120) {
            val fingerDp = minOf(frame / 120f, 0.5f) * 300f // 0->150dp in 0.5s, hold
            val dx = fingerDp * density
            val o = oldOffset(dx, 30f * density)
            val n = GestureLogic.dragOffset(dx, maxX)
            oldTravel += abs(o - oldPrev); newTravel += abs(n - newPrev)
            oldPrev = o; newPrev = n; moves++
        }
        assertEquals(121, moves)
        assertTrue("oldTravel=$oldTravel newTravel=$newTravel",
            newTravel < oldTravel * 0.65f)
        // Settle from each release offset (same spring params):
        // resisted start settles in fewer frames, less overshoot.
        fun settleFrames(start: Float): Pair<Int, Float> {
            val omega = (2.0 * Math.PI / GestureLogic.SETTLE_RESPONSE).toFloat()
            val k = omega * omega; val damp = 2f * GestureLogic.SETTLE_DAMPING * omega
            var x = start; var v = 0f; var frames = 0; var over = 0f
            while (frames < 240) {
                val h = (1f / 120f) / 2
                repeat(2) { v += (-k * x - damp * v) * h; x += v * h }
                frames++
                if (x < 0f) over = maxOf(over, -x)
                if (abs(x) <= 0.4f && abs(v) <= 8f) break
            }
            return frames to over
        }
        val (oldFrames, oldOver) = settleFrames(oldPrev)
        val (newFrames, newOver) = settleFrames(newPrev)
        assertTrue("old=$oldFrames new=$newFrames", newFrames < oldFrames)
        assertTrue("oldOver=$oldOver newOver=$newOver", newOver < oldOver)
        assertTrue(newOver in 0.1f..12f)
    }

    /** Settle spring simulation (SpringMotion math): one soft
     *  overshoot, settles fast, no jiggle (<=1 sign change). */
    @Test fun settleSpringBouncesOnceNoJiggle() {
        val omega = (2.0 * Math.PI / GestureLogic.SETTLE_RESPONSE).toFloat()
        val k = omega * omega
        val damp = 2f * GestureLogic.SETTLE_DAMPING * omega
        var x = 80f; var v = 0f; var frames = 0
        var signChanges = 0; var prevSign = 1; var maxOvershoot = 0f
        while (frames < 240) {
            val dt = 1f / 120f; val h = dt / 2
            repeat(2) { v += (-k * x - damp * v) * h; x += v * h }
            frames++
            if (x < 0f) maxOvershoot = maxOf(maxOvershoot, -x)
            val s = if (x > 0.4f) 1 else if (x < -0.4f) -1 else 0
            if (s != 0 && s != prevSign) { signChanges++; prevSign = s }
            if (abs(x) <= 0.4f && abs(v) <= 8f) break
        }
        assertTrue("settled frames=$frames", frames < 120)
        assertTrue("overshoot=$maxOvershoot", maxOvershoot in 0.5f..12f)
        assertTrue("signChanges=$signChanges", signChanges <= 1)
    }
}
