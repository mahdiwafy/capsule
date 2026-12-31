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

    @Test fun dragOffsetFollowsThenRubberBands() {
        assertEquals(0f, GestureLogic.dragOffset(0f, 90f), 0.001f)
        // Near 1:1 at first (grabbed feel), bounded by max.
        assertTrue(GestureLogic.dragOffset(10f, 90f) > 9f)
        assertTrue(GestureLogic.dragOffset(1000f, 90f) <= 90f)
        assertTrue(GestureLogic.dragOffset(1000f, 90f) > 89f)
        // Odd-symmetric + monotonic.
        assertEquals(-GestureLogic.dragOffset(50f, 90f),
            GestureLogic.dragOffset(-50f, 90f), 0.001f)
        var prev = -1f
        for (d in 0..200 step 10) {
            val o = GestureLogic.dragOffset(d.toFloat(), 90f)
            assertTrue(o > prev); prev = o
        }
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
