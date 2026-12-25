package com.mahdiwafy.capsule.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivacyDotLogicTest {
    @Test fun oneSizeOneColourPairEverywhere() {
        assertEquals(7, PrivacyDotLogic.SIZE_DP)
        assertEquals(0xFF30D158.toInt(), PrivacyDotLogic.color(cameraInUse = true))
        assertEquals(0xFFFF9F0A.toInt(), PrivacyDotLogic.color(cameraInUse = false))
    }

    @Test fun visibleOnlyWithPrefAndSensor() {
        assertTrue(PrivacyDotLogic.visible(true, cameraInUse = true, micInUse = false))
        assertTrue(PrivacyDotLogic.visible(true, cameraInUse = false, micInUse = true))
        assertFalse(PrivacyDotLogic.visible(true, cameraInUse = false, micInUse = false))
        assertFalse(PrivacyDotLogic.visible(false, cameraInUse = true, micInUse = true))
    }

    @Test fun portraitDotDerivedFromCutoutBounds() {
        // 1.4.0 automatic geometry: cutout centre (540, 60)px, diameter
        // 72px, dot 21px, gap 6px. Dot right edge = hole left edge - gap
        // = 540-36-6 = 498; centre X = 498-10.5 = 487.5. Centre Y is
        // EXACTLY the cutout centre Y (no manual down nudge).
        assertEquals(487.5f, PrivacyDotLogic.portraitCenterXPx(540, 72, 21, 6), 0.001f)
        assertEquals(60f, PrivacyDotLogic.portraitCenterYPx(60), 0.001f)
        assertEquals(-52.5f, PrivacyDotLogic.portraitOffsetXPx(72, 21, 6), 0.001f)
        // A different phone (centre 393, d 48, dot 14, gap 4) derives
        // itself: 393-24-4-7 = 358.
        assertEquals(358f, PrivacyDotLogic.portraitCenterXPx(393, 48, 14, 4), 0.001f)
    }

    @Test fun landscapeDotOnLeadingSideBothDirections() {
        // 1.4.17 persistent with portrait (dot = leading side):
        // camera-right dot above the hole, camera-left dot BELOW it
        // (portrait-left rotates down). Centre X = cutout centre X.
        assertEquals(60f, PrivacyDotLogic.landscapeCenterXPx(60), 0.001f)
        assertEquals(487.5f, PrivacyDotLogic.landscapeCenterYPx(540, 72, 21, 6, camSideLeft = false), 0.001f)
        assertEquals(592.5f, PrivacyDotLogic.landscapeCenterYPx(540, 72, 21, 6, camSideLeft = true), 0.001f)
    }

    @Test fun userOffsetShiftsTheOneDotFromAutomaticCentre() {
        // 1.4.3: default offset 0 = 1.4.2 position exactly.
        assertEquals(487.5f, PrivacyDotLogic.userOffsetCenterPx(487.5f, 0), 0.001f)
        assertEquals(517.5f, PrivacyDotLogic.userOffsetCenterPx(487.5f, 30), 0.001f)
        assertEquals(457.5f, PrivacyDotLogic.userOffsetCenterPx(487.5f, -30), 0.001f)
        assertEquals(-40, PrivacyDotLogic.OFFSET_MIN_DP)
        assertEquals(40, PrivacyDotLogic.OFFSET_MAX_DP)
    }

    @Test fun landscapeDotTowardCameraSide() {
        assertEquals(-44f, PrivacyDotLogic.poniOffsetXPx(camSideLeft = true, dp44Px = 44), 0.001f)
        assertEquals(44f, PrivacyDotLogic.poniOffsetXPx(camSideLeft = false, dp44Px = 44), 0.001f)
        assertEquals(-19.5f, PrivacyDotLogic.sideOffsetYPx(24, 7, 4, camSideLeft = false), 0.001f)
        assertEquals(19.5f, PrivacyDotLogic.sideOffsetYPx(24, 7, 4, camSideLeft = true), 0.001f)
        assertEquals(11, PrivacyDotLogic.PONI_TOP_CENTER_DP)
    }
}
