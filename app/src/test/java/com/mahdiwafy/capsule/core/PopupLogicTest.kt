package com.mahdiwafy.capsule.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PopupLogicTest {
    @Test fun swipeDownDominantFires() {
        assertTrue(PopupLogic.isPopupSwipe(10f, 60f, 48f))
        assertFalse(PopupLogic.isPopupSwipe(60f, 55f, 48f))
        assertFalse(PopupLogic.isPopupSwipe(0f, 40f, 48f))
        assertFalse(PopupLogic.isPopupSwipe(0f, -80f, 48f))
    }
    @Test fun boundsCentred85x70() {
        val b = PopupLogic.bounds(1080, 2400)
        assertEquals(918, b[2] - b[0]); assertEquals(1680, b[3] - b[1])
        assertEquals(81, b[0]); assertTrue(b[1] in 200..300)
    }
}
