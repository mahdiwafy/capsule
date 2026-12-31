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
        // 1.4.66 (Wafy: 1.4.65 still too offside, esp. downward):
        // slope 0.12, caps island side/down/up 10/9/8dp, notch
        // side/down 8/8dp + up pinned 0, sidepill along/inward
        // 10/9dp + outward pinned 0. Density 3 below.
        assertEquals(0f, GestureLogic.dragOffset(0f, 90f), 0.001f)
        val first = GestureLogic.dragOffset(3f, 30f) // 1dp finger, 10dp cap
        assertTrue("first=$first", first in 0.25f..0.45f) // ~0.35px, slope ~0.12
        // Island down (cap 9dp=27px): 14/28/44/100dp finger ->
        // ~1.5/2.8/4.0/6.6dp pill (1.4.65: 3.3/5.9/8.2/12.9dp).
        fun dp(v: Float) = v / 3f
        assertTrue(dp(GestureLogic.dragOffset(42f, 27f)) in 1.3f..1.8f)
        assertTrue(dp(GestureLogic.dragOffset(84f, 27f)) in 2.5f..3.1f)
        assertTrue(dp(GestureLogic.dragOffset(132f, 27f)) in 3.7f..4.3f)
        assertTrue(dp(GestureLogic.dragOffset(300f, 27f)) in 6.2f..7.0f)
        // Still visible feedback, progressive, bounded, monotonic.
        var prevStep = Float.MAX_VALUE; var prev = 0f
        for (d in 30..300 step 30) {
            val o = GestureLogic.dragOffset(d.toFloat(), 27f)
            assertTrue("step at $d", o - prev < prevStep)
            prevStep = o - prev; prev = o
        }
        assertTrue(GestureLogic.dragOffset(10000f, 27f) <= 27f)
        assertEquals(0f, GestureLogic.dragOffset(50f, 0f), 0.001f)
    }

    @Test fun notchAndSidepillFlushClamps() {
        // Notch: up follow pinned, clamp never negative (follow +
        // settle overshoot), down capped 8dp, side 8dp.
        for (dy in listOf(-300f, -84f, -42f, 0f))
            assertEquals(0f, GestureLogic.clampNotchY(
                GestureLogic.dragOffsetAsym(dy, 24f, 0f)), 0.001f)
        assertTrue(GestureLogic.dragOffsetAsym(84f, 24f, 0f) / 3f in 2.4f..3.0f)
        assertEquals(0f, GestureLogic.clampNotchY(-12f), 0.001f)
        assertEquals(5f, GestureLogic.clampNotchY(5f), 0.001f)
        // Sidepill camera-left: outward = -x pinned/clamped >= 0,
        // inward cap 9dp; camera-right mirrored.
        assertEquals(0f, GestureLogic.clampSideX(
            GestureLogic.dragOffsetAsym(-84f, 27f, 0f), true), 0.001f)
        assertTrue(GestureLogic.dragOffsetAsym(84f, 27f, 0f) / 3f in 2.5f..3.1f)
        assertEquals(0f, GestureLogic.clampSideX(
            GestureLogic.dragOffsetAsym(84f, 0f, 27f), false), 0.001f)
        assertTrue(GestureLogic.dragOffsetAsym(-84f, 0f, 27f) / 3f in -3.1f..-2.5f)
        assertEquals(0f, GestureLogic.clampSideX(-9f, true), 0.001f)
        assertEquals(0f, GestureLogic.clampSideX(9f, false), 0.001f)
        // Island up still moves a little (cap 8dp), down 9dp.
        assertTrue(GestureLogic.dragOffsetAsym(-84f, 27f, 24f) / 3f in -3.0f..-2.4f)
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
        val density = 3f; val maxX = 10f * density // 1.4.66 cap; old cap was dp(30)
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
            newTravel < oldTravel * 0.45f)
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
