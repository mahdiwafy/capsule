package com.mahdiwafy.capsule.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.4.21: island = sidepill, one rotated pill. */
class PillGeometryLogicTest {
    private val unset = PillGeometryLogic.UNSET

    @Test fun rotatedGeometryIsIdenticalSwapped() {
        // Same length/thickness: island (length x thickness),
        // sidepill is exactly that pair swapped.
        assertEquals(540 to 150, PillGeometryLogic.rotatedSizePx(540, 150, landscape = false))
        assertEquals(150 to 540, PillGeometryLogic.rotatedSizePx(540, 150, landscape = true))
        // Ongoing circle diameter = thickness in both orientations.
        assertEquals(150, PillGeometryLogic.circleDiameterPx(150))
        // One end-padding rule from the one thickness.
        assertEquals(27, PillGeometryLogic.endPadPx(150))
    }

    @Test fun naturalLengthSameFormulaBothWays() {
        // hole + 2*(margin + content + endPad), island width and
        // sidepill length alike.
        assertEquals(78 + 2 * (24 + 90 + 27),
            PillGeometryLogic.naturalLengthPx(78, 24, 90, PillGeometryLogic.endPadPx(150)))
    }

    @Test fun boundsSnapClampUnionRanges() {
        assertEquals(120 to 180, PillGeometryLogic.resolveBounds(120, 180))
        // Union ranges: minimum 70-240, maximum 90-420.
        assertEquals(70 to 420, PillGeometryLogic.resolveBounds(10, 9999))
        assertEquals(240 to 420, PillGeometryLogic.resolveBounds(999, 9999))
        // Off-grid restore values snap to the 5dp slider grid.
        assertEquals(110 to 210, PillGeometryLogic.resolveBounds(108, 208))
        // Minimum never exceeds maximum.
        assertEquals(240 to 240, PillGeometryLogic.resolveBounds(240, 90))
        for (min in listOf(0, 70, 150, 240, 999)) for (max in listOf(0, 90, 200, 420, 999)) {
            val (lo, hi) = PillGeometryLogic.resolveBounds(min, max)
            assertTrue(lo <= hi); assertEquals(0, lo % 5); assertEquals(0, hi % 5)
        }
    }

    @Test fun migrationIslandIsReference() {
        // Both pairs written and differing: island wins.
        assertEquals(120 to 180, PillGeometryLogic.migrateBounds(120, 180, 80, 200))
        assertEquals(90 to 240, PillGeometryLogic.migrateBounds(90, 240, 70, 420))
        // Island never written: legacy sidepill pair carries over.
        assertEquals(80 to 200, PillGeometryLogic.migrateBounds(unset, unset, 80, 200))
        // Neither: defaults 120/180.
        assertEquals(120 to 180, PillGeometryLogic.migrateBounds(unset, unset, unset, unset))
        // Partial island pair: missing bound defaults, sidepill ignored.
        assertEquals(120 to 300, PillGeometryLogic.migrateBounds(unset, 300, 80, 200))
        assertEquals(100 to 180, PillGeometryLogic.migrateBounds(100, unset, 80, 200))
    }

    @Test fun cameraMarginSharedClampAndDefault() {
        assertEquals(8, PillGeometryLogic.cameraMarginDp(unset))
        assertEquals(0, PillGeometryLogic.cameraMarginDp(-5))
        assertEquals(80, PillGeometryLogic.cameraMarginDp(999))
        assertEquals(24, PillGeometryLogic.cameraMarginDp(24))
    }

    @Test fun endAlignedInsetMarginMinimumWinsWhenShort() {
        // Rata ujung (1.4.22): roomy slot -> full end pad.
        assertEquals(27, PillGeometryLogic.endAlignedVisualInsetPx(27, 300, 24, 90))
        assertEquals(183, PillGeometryLogic.holeDistancePx(300, 27, 90))
        // Slot exactly margin+content+pad (natural length):
        // full pad, distance exactly the margin.
        assertEquals(27, PillGeometryLogic.endAlignedVisualInsetPx(27, 141, 24, 90))
        assertEquals(24, PillGeometryLogic.holeDistancePx(141, 27, 90))
        // Shorter slot: pad shrinks first, margin minimum kept.
        assertEquals(6, PillGeometryLogic.endAlignedVisualInsetPx(27, 120, 24, 90))
        assertEquals(24, PillGeometryLogic.holeDistancePx(120, 6, 90))
        // Cap wins (slot < margin+content): inset 0, no overflow.
        assertEquals(0, PillGeometryLogic.endAlignedVisualInsetPx(27, 100, 24, 90))
    }

    @Test fun endAlignmentIdenticalIslandSidepillRotated() {
        // Same length/thickness/margin/content: island slot and
        // sidepill host give the same inset and hole distance —
        // sidepill is the island rotated, alignment included.
        val length = 540; val camD = 78; val margin = 24; val content = 90
        val slot = (length - camD) / 2
        val islandInset = PillGeometryLogic.endAlignedVisualInsetPx(
            PillGeometryLogic.endPadPx(150), slot, margin, content)
        val sideInset = PillOrientationLogic.sideEndAlignedInsetPx(
            content, content, PillGeometryLogic.endPadPx(150), slot, margin)
        assertEquals(islandInset, sideInset)
        assertTrue(PillGeometryLogic.holeDistancePx(slot, islandInset, content) >= margin)
        // Natural length honours the margin at full end pad.
        val natural = PillGeometryLogic.naturalLengthPx(
            camD, margin, content, PillGeometryLogic.endPadPx(150))
        val naturalSlot = (natural - camD) / 2
        assertEquals(PillGeometryLogic.endPadPx(150),
            PillGeometryLogic.endAlignedVisualInsetPx(
                PillGeometryLogic.endPadPx(150), naturalSlot, margin, content))
        assertEquals(margin, PillGeometryLogic.holeDistancePx(
            naturalSlot, PillGeometryLogic.endPadPx(150), content))
    }

    @Test fun contentScalesWithOneThickness() {
        assertEquals(90, PillGeometryLogic.contentEachPx(90, 126, 126))
        assertEquals(180, PillGeometryLogic.contentEachPx(90, 252, 126))
    }
}
