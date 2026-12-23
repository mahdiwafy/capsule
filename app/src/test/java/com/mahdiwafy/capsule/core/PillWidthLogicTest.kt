package com.mahdiwafy.capsule.core

import org.junit.Assert.assertEquals
import org.junit.Test

class PillWidthLogicTest {
    @Test fun defaultsInsideNewRanges() {
        assertEquals(120 to 180, PillWidthLogic.resolve(
            Prefs.PILL_MIN_WIDTH_DEFAULT_DP, Prefs.PILL_MAX_WIDTH_DEFAULT_DP))
    }

    @Test fun oldStoredValuesClampIntoNewRanges() {
        // Old Auto minimum (0) and old default maximum (340).
        assertEquals(100 to 200, PillWidthLogic.resolve(0, 340))
        // Old extremes: min 260, max 420.
        assertEquals(160 to 200, PillWidthLogic.resolve(260, 420))
        // Below-range maximum clamps up to 130.
        assertEquals(100 to 130, PillWidthLogic.resolve(50, 90))
    }

    @Test fun minimumNeverExceedsMaximum() {
        // Conflicting pair: effective maximum rises to the minimum.
        assertEquals(160 to 160, PillWidthLogic.resolve(160, 130))
        assertEquals(150 to 150, PillWidthLogic.resolve(150, 140))
        // Consistent pairs pass through untouched.
        assertEquals(100 to 130, PillWidthLogic.resolve(100, 130))
        assertEquals(160 to 200, PillWidthLogic.resolve(160, 200))
    }
}
