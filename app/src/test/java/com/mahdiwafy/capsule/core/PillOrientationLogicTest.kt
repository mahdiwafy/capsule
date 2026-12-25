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

    @Test fun sidePillXSymmetricBothDirections() {
        // Camera centre 60px from either edge, pill 126, screen 2340.
        assertEquals(18, PillOrientationLogic.sidePillXPx(60, 126, 2340, 18))
        assertEquals(2340 - 126 - 18, PillOrientationLogic.sidePillXPx(2340 - 60, 126, 2340, 18))
        // Centred when there is room.
        assertEquals(500 - 63, PillOrientationLogic.sidePillXPx(500, 126, 2340, 18))
    }
}
