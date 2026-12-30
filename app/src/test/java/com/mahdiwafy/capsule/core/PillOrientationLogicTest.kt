package com.mahdiwafy.capsule.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.4.17: one rotated pill model — portrait, landscape camera-left
 *  (ROTATION_90, device CCW), landscape camera-right (ROTATION_270). */
class PillOrientationLogicTest {
    private val p = PillOrientationLogic.Orientation.PORTRAIT
    private val ll = PillOrientationLogic.Orientation.LANDSCAPE_CAMERA_LEFT
    private val lr = PillOrientationLogic.Orientation.LANDSCAPE_CAMERA_RIGHT

    @Test fun surfaceRotationMapping() {
        assertEquals(p, PillOrientationLogic.fromSurfaceRotation(0, landscape = false))
        assertEquals(ll, PillOrientationLogic.fromSurfaceRotation(1, landscape = true))
        assertEquals(lr, PillOrientationLogic.fromSurfaceRotation(3, landscape = true))
        assertTrue(PillOrientationLogic.camSideLeft(ll))
        assertFalse(PillOrientationLogic.camSideLeft(lr))
    }

    @Test fun leadingTrailingEndsRotateWithPhone() {
        // Logo = portrait-left; label = portrait-right.
        assertEquals(PillOrientationLogic.End.LEFT, PillOrientationLogic.leadingEnd(p))
        assertEquals(PillOrientationLogic.End.RIGHT, PillOrientationLogic.trailingEnd(p))
        assertEquals(PillOrientationLogic.End.BOTTOM, PillOrientationLogic.leadingEnd(ll))
        assertEquals(PillOrientationLogic.End.TOP, PillOrientationLogic.trailingEnd(ll))
        assertEquals(PillOrientationLogic.End.TOP, PillOrientationLogic.leadingEnd(lr))
        assertEquals(PillOrientationLogic.End.BOTTOM, PillOrientationLogic.trailingEnd(lr))
    }

    @Test fun dotAlwaysLeadingSide() {
        assertEquals(-1, PillOrientationLogic.dotAxisSign(p))
        assertEquals(1, PillOrientationLogic.dotAxisSign(ll))
        assertEquals(-1, PillOrientationLogic.dotAxisSign(lr))
    }

    @Test fun notchLeadingOnCameraSide() {
        assertFalse(PillOrientationLogic.notchLeadingOnRight(p))
        assertFalse(PillOrientationLogic.notchLeadingOnRight(ll))
        assertTrue(PillOrientationLogic.notchLeadingOnRight(lr))
    }

    @Test fun userOffsetRotates() {
        assertEquals(10 to 20, PillOrientationLogic.rotateOffset(p, 10, 20))
        assertEquals(20 to -10, PillOrientationLogic.rotateOffset(ll, 10, 20))
        assertEquals(-20 to 10, PillOrientationLogic.rotateOffset(lr, 10, 20))
    }

    @Test fun sideContentEndAlignedBothDirections() {
        // 1.4.22 rata ujung: top host content aligns TOP (outer
        // end), bottom host BOTTOM — never clustered at centre.
        assertEquals(PillOrientationLogic.End.TOP,
            PillOrientationLogic.sideContentOuterEnd(hostIsTop = true))
        assertEquals(PillOrientationLogic.End.BOTTOM,
            PillOrientationLogic.sideContentOuterEnd(hostIsTop = false))
        // Combined with leading/trailing ends: camera-left logo
        // bottom + label top; camera-right logo top + label bottom.
        assertEquals(PillOrientationLogic.End.BOTTOM, PillOrientationLogic.leadingEnd(ll))
        assertEquals(PillOrientationLogic.End.TOP, PillOrientationLogic.trailingEnd(ll))
        assertEquals(PillOrientationLogic.End.TOP, PillOrientationLogic.leadingEnd(lr))
        assertEquals(PillOrientationLogic.End.BOTTOM, PillOrientationLogic.trailingEnd(lr))
    }

    @Test fun sideLogoNeverRotates() {
        assertEquals(0f, PillOrientationLogic.sideLogoRotationDeg(), 0f)
        assertEquals(-90f, PillOrientationLogic.sideTrailingRotationDeg(true), 0f)
        assertEquals(90f, PillOrientationLogic.sideTrailingRotationDeg(false), 0f)
    }

    @Test fun sideEndAlignedInsetKeepsMarginMinimum() {
        // Roomy host 300, content 60, end pad 15, margin 24:
        // inset is exactly the end pad (rata ujung), hole
        // distance 300-15-60=225, far above the margin minimum.
        assertEquals(15, PillOrientationLogic.sideEndAlignedInsetPx(60, 60, 15, 300, 24))
        // Short host 90: end pad would leave 90-15-60=15 < margin
        // 24, so the pad shrinks to 6 and distance is exactly 24.
        assertEquals(6, PillOrientationLogic.sideEndAlignedInsetPx(60, 60, 15, 90, 24))
        // Host shorter than margin+content: inset 0, no end
        // overflow, never negative.
        assertEquals(0, PillOrientationLogic.sideEndAlignedInsetPx(60, 60, 15, 70, 24))
        // Rotated label layout 126x54 in a roomy host: visual
        // inset = end pad 15, layout inset grows by (126-54)/2.
        assertEquals(15 + 36, PillOrientationLogic.sideEndAlignedInsetPx(126, 54, 15, 300, 24))
    }

    @Test fun trailingVisualEndMarginEqualsLeading() {
        // 1.4.23 (Wafy: trailing end margin wrong, landscape and
        // portrait): with MEASURED extents the rotated trailing
        // content's visual end margin is exactly the end pad —
        // the same as the upright leading logo — for short and
        // long labels/timers alike, roomy host.
        val endMargin = 15; val host = 300; val margin = 24
        // Leading logo 60x60 upright.
        val leadingInset = PillOrientationLogic.sideEndAlignedInsetPx(
            60, 60, endMargin, host, margin)
        assertEquals(endMargin, PillOrientationLogic.visualEndMarginPx(
            leadingInset, 60, 60))
        // Trailing label/timer measured sizes (width x height):
        // short timer, long label, equaliser, progress ring.
        for ((w, h) in listOf(90 to 45, 126 to 54, 200 to 48, 51 to 42, 48 to 48)) {
            val inset = PillOrientationLogic.sideEndAlignedInsetPx(
                w, h, endMargin, host, margin)
            assertEquals("trailing ${w}x$h", endMargin,
                PillOrientationLogic.visualEndMarginPx(inset, w, h))
        }
        // The old guessed layout height (dp(20) fallback, here 60px
        // for a 45px-tall label) broke the symmetry by
        // (actual - guessed)/2 — the bug being fixed.
        val guessedInset = PillOrientationLogic.sideEndAlignedInsetPx(
            90, 60, endMargin, host, margin)
        assertEquals(endMargin - 7, PillOrientationLogic.visualEndMarginPx(
            guessedInset, 90, 45))
        // Short host: pad shrinks for camera margin, both ends
        // shrink by the same rule (leading extent = trailing).
        val shortLeading = PillOrientationLogic.sideEndAlignedInsetPx(
            60, 60, endMargin, 90, margin)
        val shortTrailing = PillOrientationLogic.sideEndAlignedInsetPx(
            60, 45, endMargin, 90, margin)
        assertEquals(
            PillOrientationLogic.visualEndMarginPx(shortLeading, 60, 60),
            PillOrientationLogic.visualEndMarginPx(shortTrailing, 60, 45))
    }

    @Test fun sideEndInsetPinsVisualEnd() {
        // Upright logo: visual extent = layout height, just the pad.
        assertEquals(15, PillOrientationLogic.sideEndInsetPx(60, 60, 15))
        // Rotated label: layout 126 wide x 54 tall spans 126 along
        // the pill, so inset grows by (126-54)/2.
        assertEquals(15 + 36, PillOrientationLogic.sideEndInsetPx(126, 54, 15))
        // Never negative when content is taller than wide.
        assertEquals(15, PillOrientationLogic.sideEndInsetPx(40, 80, 15))
    }

    @Test fun sidePillXSymmetricBothDirections() {
        // Camera centre 60px from either edge, pill 126, screen 2340.
        assertEquals(18, PillOrientationLogic.sidePillXPx(60, 126, 2340, 18))
        assertEquals(2340 - 126 - 18, PillOrientationLogic.sidePillXPx(2340 - 60, 126, 2340, 18))
        // Centred when there is room.
        assertEquals(500 - 63, PillOrientationLogic.sidePillXPx(500, 126, 2340, 18))
        // 1.4.57: margin 0 = portrait flush clamp. Portrait
        // top=max(0,camCy-thickness/2): hole 14dp (28px @2x),
        // thickness 34dp (68px) -> edge 0, axis 34, hole 6px
        // toward the edge from the axis. 1.4.56 gave X=-6
        // (axis on hole, edge cut off) — not portrait.
        assertEquals(0, PillOrientationLogic.sidePillXPx(34, 68, 1704, 0))
        assertEquals(0, PillOrientationLogic.sidePillXPx(28, 68, 1704, 0))
        assertEquals(1704 - 68,
            PillOrientationLogic.sidePillXPx(1704 - 28, 68, 1704, 0))
        // S22+ audit x3: hole centre 60, thickness 126 ->
        // portrait edge 0 axis 63; landscape identical both
        // directions (pre-1.4.56 clamp edge 18 axis 81;
        // 1.4.56 edge -3 axis 60).
        assertEquals(0, PillOrientationLogic.sidePillXPx(60, 126, 2340, 0))
        assertEquals(2340 - 126,
            PillOrientationLogic.sidePillXPx(2340 - 60, 126, 2340, 0))
        // Odd thickness rounds to at most 0.5px off-axis.
        assertEquals(500 - 44, PillOrientationLogic.sidePillXPx(500, 89, 2340, 0))
    }
}
