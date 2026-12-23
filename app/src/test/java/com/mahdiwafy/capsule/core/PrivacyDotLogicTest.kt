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

    @Test fun portraitDotSnugLeftOfCameraSameEveryState() {
        // camGap 34px (camD 24 + 10dp at 1x), dp9 = 9px.
        assertEquals(-26f, PrivacyDotLogic.portraitOffsetXPx(34, 9), 0.001f)
        // Centre Y is the camera row centre, compact or expanded alike.
        assertEquals(18, PrivacyDotLogic.portraitCenterYPx(36))
    }

    @Test fun landscapeDotTowardCameraSide() {
        assertEquals(-44f, PrivacyDotLogic.poniOffsetXPx(camSideLeft = true, dp44Px = 44), 0.001f)
        assertEquals(44f, PrivacyDotLogic.poniOffsetXPx(camSideLeft = false, dp44Px = 44), 0.001f)
        assertEquals(-21f, PrivacyDotLogic.sideOffsetYPx(camDPx = 24, dp9Px = 9), 0.001f)
        assertEquals(11, PrivacyDotLogic.PONI_TOP_CENTER_DP)
    }
}
