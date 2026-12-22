package com.ajit.dynamicisland.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HapticsTest {
    @Test fun intensityScalesAndClamps() {
        assertEquals(0f, Haptics.multiplier(0), 0.001f)
        assertEquals(0.22f, Haptics.scaledScale(Haptics.Moment.TAP, 1), 0.001f)
        assertEquals(0.8f, Haptics.scaledScale(Haptics.Moment.ANSWER, 2), 0.001f)
        assertEquals(1f, Haptics.scaledScale(Haptics.Moment.ANSWER, 3), 0.001f)
    }

    @Test fun thresholdFiresOnceUntilRearmed() {
        val t = ThresholdHapticTracker()
        assertFalse(t.update("swipe", 20f, 32f))
        assertTrue(t.update("swipe", 32f, 32f))
        assertFalse(t.update("swipe", 40f, 32f))
        assertFalse(t.update("swipe", 20f, 32f)) // still above rearm point
        assertFalse(t.update("swipe", 33f, 32f))
        assertFalse(t.update("swipe", 10f, 32f)) // rearms
        assertTrue(t.update("swipe", 32f, 32f))
    }
}
