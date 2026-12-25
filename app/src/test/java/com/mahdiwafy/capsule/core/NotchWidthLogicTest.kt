package com.mahdiwafy.capsule.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotchWidthLogicTest {
    private val unset = Int.MIN_VALUE

    @Test fun freshInstallDefaults() {
        assertEquals(180 to 260, NotchWidthLogic.resolve(unset, unset, null))
    }

    @Test fun legacyFixedWidthMigratesToExactPair() {
        // Wafy's 200dp fixed notch stays exactly 200 wide after upgrade.
        assertEquals(200 to 200, NotchWidthLogic.resolve(unset, unset, 200))
        assertEquals(210 to 210, NotchWidthLogic.resolve(unset, unset, 210))
    }

    @Test fun legacyOffGridSnapsToSliderGrid() {
        // The 208dp crash lesson: migrated values land on the 5dp grid.
        assertEquals(210 to 210, NotchWidthLogic.resolve(unset, unset, 208))
        assertEquals(205 to 205, NotchWidthLogic.resolve(unset, unset, 203))
    }

    @Test fun legacyExtremesClampIntoSliderRanges() {
        assertEquals(120 to 140, NotchWidthLogic.resolve(unset, unset, 100))
        assertEquals(280 to 320, NotchWidthLogic.resolve(unset, unset, 320))
    }

    @Test fun storedPairSnapsClampsAndOrders() {
        assertEquals(180 to 260, NotchWidthLogic.resolve(180, 260, null))
        assertEquals(210 to 210, NotchWidthLogic.resolve(208, 208, null))
        // Conflicting pair: maximum raised to the minimum.
        assertEquals(280 to 280, NotchWidthLogic.resolve(280, 140, null))
        // Out-of-range restore values clamp into the generous ranges.
        assertEquals(120 to 480, NotchWidthLogic.resolve(10, 9999, null))
    }

    @Test fun partialRestoreFallsBackPerBound() {
        assertEquals(200 to 260, NotchWidthLogic.resolve(200, unset, null))
        assertEquals(180 to 300, NotchWidthLogic.resolve(unset, 300, null))
    }

    @Test fun minimumNeverExceedsMaximum() {
        for (min in listOf(0, 120, 200, 280, 999)) for (max in listOf(0, 140, 260, 480, 999)) {
            val (lo, hi) = NotchWidthLogic.resolve(min, max, null)
            assertTrue("$lo <= $hi", lo <= hi)
            assertEquals(0, lo % 5); assertEquals(0, hi % 5)
        }
    }
}
