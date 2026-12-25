package com.mahdiwafy.capsule.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SidePillLengthLogicTest {
    private val unset = Int.MIN_VALUE

    @Test fun freshInstallDefaultsBracketOldLengths() {
        // No legacy length key existed; defaults 80/200 bracket the
        // pre-1.4.16 content-derived lengths (~80-115dp), no jump.
        assertEquals(80 to 200, SidePillLengthLogic.resolve(unset, unset))
    }

    @Test fun storedPairSnapsClampsAndOrders() {
        assertEquals(90 to 180, SidePillLengthLogic.resolve(90, 180))
        // Off-grid restore values snap to the 5dp slider grid
        // (the 208dp crash lesson).
        assertEquals(110 to 210, SidePillLengthLogic.resolve(108, 208))
        assertEquals(105 to 205, SidePillLengthLogic.resolve(103, 203))
        // Conflicting pair: maximum raised to the minimum.
        assertEquals(240 to 240, SidePillLengthLogic.resolve(240, 90))
        // Out-of-range restore values clamp into the generous ranges.
        assertEquals(70 to 420, SidePillLengthLogic.resolve(10, 9999))
    }

    @Test fun partialRestoreFallsBackPerBound() {
        assertEquals(120 to 200, SidePillLengthLogic.resolve(120, unset))
        assertEquals(80 to 300, SidePillLengthLogic.resolve(unset, 300))
    }

    @Test fun minimumNeverExceedsMaximumAndStaysOnGrid() {
        for (min in listOf(0, 70, 150, 240, 999)) for (max in listOf(0, 90, 200, 420, 999)) {
            val (lo, hi) = SidePillLengthLogic.resolve(min, max)
            assertTrue(" <= ", lo <= hi)
            assertEquals(0, lo % 5); assertEquals(0, hi % 5)
        }
    }
}
