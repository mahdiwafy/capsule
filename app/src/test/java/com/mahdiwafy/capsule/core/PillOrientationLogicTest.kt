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

    @Test fun sideContentPinsToPillEndsNotCentre() {
        // 1.4.19: top host content at the TOP end, bottom host at
        // the BOTTOM end — never gravitated toward the camera gap.
        assertEquals(PillOrientationLogic.End.TOP,
            PillOrientationLogic.sideContentPinEnd(hostIsTop = true))
        assertEquals(PillOrientationLogic.End.BOTTOM,
            PillOrientationLogic.sideContentPinEnd(hostIsTop = false))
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
    }
}
