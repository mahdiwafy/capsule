package com.mahdiwafy.capsule.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PopupLogicTest {
    @Test fun swipeDownDominantFires() {
        // 1.4.60: 28dp threshold, diagonal pulls allowed (dy > |dx|*0.75)
        assertTrue(PopupLogic.isPopupSwipe(10f, 60f, 28f))
        assertTrue(PopupLogic.isPopupSwipe(40f, 45f, 28f))
        assertFalse(PopupLogic.isPopupSwipe(80f, 40f, 28f))
        assertFalse(PopupLogic.isPopupSwipe(0f, 20f, 28f))
        assertFalse(PopupLogic.isPopupSwipe(0f, -80f, 28f))
    }
    @Test fun onlyMessageKindTriggersPopup() {
        assertTrue(PopupLogic.isPopupKind(Kind.MESSAGE))
        for (k in Kind.entries) if (k != Kind.MESSAGE)
            assertFalse(k.name, PopupLogic.isPopupKind(k))
    }
    @Test fun shortFastFlingFires() {
        assertTrue(PopupLogic.isPopupFling(5f, 20f, 1400f, 14f))
        assertFalse(PopupLogic.isPopupFling(5f, 20f, 400f, 14f))
        assertFalse(PopupLogic.isPopupFling(60f, 20f, 1400f, 14f))
        assertFalse(PopupLogic.isPopupFling(0f, 8f, 1400f, 14f))
    }
    @Test fun boundsCentred94x72() {
        val b = PopupLogic.bounds(1080, 2400)
        assertEquals(1015, b[2] - b[0]); assertEquals(1728, b[3] - b[1])
        assertEquals(32, b[0]); assertEquals(336, b[1])
        // landscape stays inside the display too
        val l = PopupLogic.bounds(2400, 1080)
        assertTrue(l[0] >= 0 && l[1] >= 0 && l[2] <= 2400 && l[3] <= 1080)
    }
}
