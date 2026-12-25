package com.mahdiwafy.capsule.core

import org.junit.Assert.assertEquals
import org.junit.Test

class PillWidthLogicTest {
    @Test fun defaultsInsideRanges() {
        assertEquals(120 to 180, PillWidthLogic.resolve(
            Prefs.PILL_MIN_WIDTH_DEFAULT_DP, Prefs.PILL_MAX_WIDTH_DEFAULT_DP))
    }

    @Test fun storedValuesClampIntoUnionRanges() {
        // 1.4.21 union ranges (island = sidepill): minimum 70-240,
        // maximum 90-420, snapped to the 5dp grid.
        assertEquals(70 to 420, PillWidthLogic.resolve(0, 9999))
        assertEquals(240 to 420, PillWidthLogic.resolve(260, 420))
        assertEquals(70 to 90, PillWidthLogic.resolve(50, 90))
        assertEquals(90 to 240, PillWidthLogic.resolve(90, 240))
        assertEquals(110 to 210, PillWidthLogic.resolve(108, 208))
    }

    @Test fun minimumNeverExceedsMaximum() {
        assertEquals(240 to 240, PillWidthLogic.resolve(240, 90))
        assertEquals(150 to 150, PillWidthLogic.resolve(150, 140))
        assertEquals(70 to 90, PillWidthLogic.resolve(70, 90))
        assertEquals(240 to 420, PillWidthLogic.resolve(240, 420))
    }
}
