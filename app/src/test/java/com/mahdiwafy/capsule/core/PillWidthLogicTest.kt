package com.mahdiwafy.capsule.core

import org.junit.Assert.assertEquals
import org.junit.Test

class PillWidthLogicTest {
    @Test fun defaultsInsideRanges() {
        assertEquals(120 to 180, PillWidthLogic.resolve(
            Prefs.PILL_MIN_WIDTH_DEFAULT_DP, Prefs.PILL_MAX_WIDTH_DEFAULT_DP))
    }

    @Test fun storedValuesClampIntoGenerousRanges() {
        // 1.4.15 widened ranges: minimum 80-180, maximum 110-260.
        // Old Auto minimum (0) and old default maximum (340).
        assertEquals(80 to 260, PillWidthLogic.resolve(0, 340))
        assertEquals(180 to 260, PillWidthLogic.resolve(260, 420))
        assertEquals(80 to 110, PillWidthLogic.resolve(50, 90))
        // Values inside the widened range pass through (were clamped before).
        assertEquals(90 to 240, PillWidthLogic.resolve(90, 240))
    }

    @Test fun minimumNeverExceedsMaximum() {
        // Conflicting pair: effective maximum rises to the minimum.
        assertEquals(180 to 180, PillWidthLogic.resolve(180, 110))
        assertEquals(150 to 150, PillWidthLogic.resolve(150, 140))
        // Consistent pairs pass through untouched.
        assertEquals(80 to 110, PillWidthLogic.resolve(80, 110))
        assertEquals(180 to 260, PillWidthLogic.resolve(180, 260))
    }
}
