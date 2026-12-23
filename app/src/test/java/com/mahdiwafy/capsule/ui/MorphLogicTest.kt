package com.mahdiwafy.capsule.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class MorphLogicTest {
    @Test fun radiusNeverExceedsHalfSmallerSide() {
        assertEquals(23f, MorphLogic.clampRadius(34f, 300, 46), 0.001f)
        assertEquals(20f, MorphLogic.clampRadius(34f, 40, 200), 0.001f)
        assertEquals(18f, MorphLogic.clampRadius(18f, 300, 200), 0.001f)
        assertEquals(0f, MorphLogic.clampRadius(-5f, 300, 200), 0.001f)
    }

    @Test fun outgoingNeverDriftsUpWhileExpanding() {
        assertEquals(0f, MorphLogic.outgoingDy(true, 0.5f, 15f), 0.001f)
        assertEquals(0f, MorphLogic.outgoingDy(true, 1f, 15f), 0.001f)
        assertEquals(7.5f, MorphLogic.outgoingDy(false, 0.5f, 15f), 0.001f)
    }

    @Test fun expandedTopOffsetGrowsWithMorph() {
        assertEquals(0, MorphLogic.topOffsetPx(46, 46, 30, 48))   // compact: on camera
        assertEquals(0, MorphLogic.topOffsetPx(30, 46, 30, 48))   // idle/shrink
        assertEquals(15, MorphLogic.topOffsetPx(70, 46, 30, 48))  // mid-morph
        assertEquals(30, MorphLogic.topOffsetPx(200, 46, 30, 48)) // expanded: full margin
        assertEquals(0, MorphLogic.topOffsetPx(200, 46, 0, 48))
    }

    @Test fun expandedMarginFormula() {
        // compact top 30px + offsetY 10px = 40px margin, standard width setting
        assertEquals(40, MorphLogic.expandedMarginPx(30, 10, 1, 24, 84))
        // offset Y moves margin (and thus width = screenW - 2*margin)
        assertEquals(60, MorphLogic.expandedMarginPx(30, 30, 1, 24, 84))
        // clamped at both extremes
        assertEquals(24, MorphLogic.expandedMarginPx(10, -50, 1, 24, 84))
        assertEquals(84, MorphLogic.expandedMarginPx(30, 500, 1, 24, 84))
        // pop-up width setting scales margin, symmetry preserved
        assertEquals(72, MorphLogic.expandedMarginPx(30, 10, 0, 24, 84)) // narrow
        assertEquals(24, MorphLogic.expandedMarginPx(30, 10, 2, 24, 84)) // wide
        // negative top offset (card rises to clamped margin) interpolates too
        assertEquals(-15, MorphLogic.topOffsetPx(70, 46, -30, 48))
    }

    @Test fun volumePillDropsBelowCamera() {
        // Compact 108px, camera 78px centred in it: camera bottom at
        // (108+78)/2 = 93px; with a 30px gap the pill top lands at 123px,
        // clear of the hole. Drop completes within the slim pill's growth.
        assertEquals(123, MorphLogic.volumeDropPx(108, 78, 30))
        assertEquals(123, MorphLogic.topOffsetPx(144, 108, 123, 24))
        assertEquals(0, MorphLogic.topOffsetPx(108, 108, 123, 24))
    }

    @Test fun sidePillLengthIsCameraPlusContent() {
        // Camera 78px + 18px gap padding + 108px content each side.
        assertEquals(312, MorphLogic.sidePillHeightPx(78, 18, 108))
        assertEquals(78 + 18 + 156 * 2, MorphLogic.sidePillHeightPx(78, 18, 156))
    }

    @Test fun flipTopNeverAbovePillTop() {
        // Compact avatar at y=110, expanded at y=160, pill top at y=100: full dy.
        assertEquals(-50f, MorphLogic.flipDy(110f, 160f, 100f), 0.001f)
        // Would land above the pill top: clamped to the pill top.
        assertEquals(-60f, MorphLogic.flipDy(90f, 160f, 100f), 0.001f)
        assertEquals(30f, MorphLogic.flipDy(190f, 160f, 100f), 0.001f)
    }
}
