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

    @Test fun sideContentStartsNearCameraBothDirections() {
        // 1.4.20: content starts near the camera — top host
        // content on its BOTTOM (camera-facing) side, bottom
        // host on its TOP side, offset by the camera margin.
        assertEquals(PillOrientationLogic.End.BOTTOM,
            PillOrientationLogic.sideContentCameraEnd(hostIsTop = true))
        assertEquals(PillOrientationLogic.End.TOP,
            PillOrientationLogic.sideContentCameraEnd(hostIsTop = false))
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

    @Test fun sideCameraMarginInsetFromHoleEdge() {
        // Upright logo 60 tall, margin 24, roomy host: inset is
        // exactly the margin from the hole edge.
        assertEquals(24, PillOrientationLogic.sideCameraMarginInsetPx(60, 60, 24, 300, 15))
        // Rotated label layout 126x54: visual extent 126, inset
        // grows by (126-54)/2 so the VISUAL edge is margin away.
        assertEquals(24 + 36, PillOrientationLogic.sideCameraMarginInsetPx(126, 54, 24, 300, 15))
        // Zero margin touches the hole edge.
        assertEquals(0, PillOrientationLogic.sideCameraMarginInsetPx(60, 60, 0, 300, 15))
    }

    @Test fun sideCameraMarginClampsAtRoundedEnd() {
        // Margin 240 but host only 150 tall, content 60, end pad
        // 15: inset clamps to 150-60-15=75, far edge stays inside.
        assertEquals(75, PillOrientationLogic.sideCameraMarginInsetPx(60, 60, 240, 150, 15))
        // Host smaller than content + pad: never negative.
        assertEquals(0, PillOrientationLogic.sideCameraMarginInsetPx(60, 60, 240, 50, 15))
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
