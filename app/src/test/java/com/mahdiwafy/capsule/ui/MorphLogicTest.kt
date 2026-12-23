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

    @Test fun compactWidthGrowsSymmetricallyAroundCamera() {
        // camGap 102px; measured right text needs 420px slot, left 120px:
        // width = 2*420+102 = 942, slots equal, gap centred.
        val w = MorphLogic.compactWidthPx(120, 420, 102, minWPx = 600, maxWPx = 1000)
        assertEquals(942, w)
        assertEquals((w + 102) / 2, MorphLogic.rightSlotLeftPx(w, 102))
        // Text slot starts at/after the camera-gap right edge: text can
        // never run behind the punch-hole.
        assertEquals(true, MorphLogic.rightSlotLeftPx(w, 102) >= (w + 102) / 2)
        // Floor width wins for short content.
        assertEquals(700, MorphLogic.compactWidthPx(120, 150, 102, minWPx = 700, maxWPx = 1000))
        // Cap wins past screen-minus-circles: text ellipsizes in-slot.
        assertEquals(800, MorphLogic.compactWidthPx(120, 900, 102, minWPx = 600, maxWPx = 800))
        // Left-heavy content (ringing name) widens both sides equally.
        assertEquals(942, MorphLogic.compactWidthPx(420, 120, 102, minWPx = 600, maxWPx = 1000))
    }

    @Test fun pillBoundsDefaultTo142Values() {
        // 1.4.3 defaults: min Auto (0) = geo.compactW floor, max 340dp.
        // In px at density 3: auto floor 288, user max 1020, screen cap 1008.
        assertEquals(288 to 1008, MorphLogic.pillBoundsPx(0, 288, 1020, 1008))
        // Screen cap larger than the user maximum: user maximum wins.
        assertEquals(288 to 1020, MorphLogic.pillBoundsPx(0, 288, 1020, 1400))
        // Explicit user minimum replaces the automatic floor.
        assertEquals(600 to 1020, MorphLogic.pillBoundsPx(600, 288, 1020, 1400))
        // Minimum above maximum: maximum wins, content ellipsizes inside.
        assertEquals(540 to 540, MorphLogic.pillBoundsPx(900, 288, 540, 1400))
        // Narrow screen/circles cap below the floor: cap still wins.
        assertEquals(240 to 240, MorphLogic.pillBoundsPx(0, 288, 1020, 240))
    }

    @Test fun clampPillWidthInsideBounds() {
        assertEquals(288, MorphLogic.clampPillWidthPx(100, 288, 1020))
        assertEquals(700, MorphLogic.clampPillWidthPx(700, 288, 1020))
        assertEquals(1020, MorphLogic.clampPillWidthPx(2000, 288, 1020))
        // Inverted bounds (user min > cap) clamp to the cap, never crash.
        assertEquals(300, MorphLogic.clampPillWidthPx(450, 900, 300))
    }

    @Test fun circlesNeverShiftIslandCentre() {
        // Compact pill 600px, circle 102px, gap 18px: natural centre
        // offset 300+18+51 = 369px from the (fixed) island centre.
        assertEquals(369, MorphLogic.circleCenterOffsetPx(600, 102, 18, maxOffsetPx = 500))
        // Expanded card 1000px on a 1080px screen: natural offset 569px
        // would leave the screen; clamps to 477px (circle edge 12px
        // from screen edge) instead of pushing the card aside.
        assertEquals(477, MorphLogic.circleCenterOffsetPx(1000, 102, 18, maxOffsetPx = 477))
        // Offset depends only on pill width, never on how many circles
        // exist (0, 1 left-only, or 2): island centre is invariant.
        val one = MorphLogic.circleCenterOffsetPx(1000, 102, 18, 477)
        val two = MorphLogic.circleCenterOffsetPx(1000, 102, 18, 477)
        assertEquals(one, two)
    }

    @Test fun poniAndCircleUserScalesDefaultTo143() {
        // Scale 1.0 = 1.4.3 geometry exactly.
        assertEquals(82, MorphLogic.poniHeightPx(100, 1f))
        assertEquals(123, MorphLogic.poniHeightPx(100, 1.5f))
        assertEquals(49, MorphLogic.poniHeightPx(100, 0.6f))
        assertEquals(600, MorphLogic.poniWidthPx(600, 1f, 450, 900))
        assertEquals(780, MorphLogic.poniWidthPx(600, 1.3f, 450, 900))
        // Hard bounds still win over the user scale.
        assertEquals(900, MorphLogic.poniWidthPx(600, 1.6f, 450, 900))
        assertEquals(450, MorphLogic.poniWidthPx(600, 0.6f, 450, 900))
        assertEquals(100, MorphLogic.circleSizePx(100, 1f))
        assertEquals(140, MorphLogic.circleSizePx(100, 1.4f))
        assertEquals(60, MorphLogic.circleSizePx(100, 0.6f))
    }

    @Test fun expandedCirclesStackBehindPill() {
        // Circle fully inside expanded pill width: centre offset +
        // radius == pill half width, nothing pokes out sideways.
        assertEquals(449, MorphLogic.expandedCircleOffsetPx(1000, 102))
        assertEquals(0, MorphLogic.expandedCircleOffsetPx(80, 102))
    }
}
