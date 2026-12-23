package com.mahdiwafy.capsule.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test

class CallPeekLogicTest {
    @Test fun ringingCallBlocksEveryPeek() {
        assertFalse(CallPeekLogic.canPeek(Kind.MESSAGE, ringingCall = true, activeCall = false))
        assertFalse(CallPeekLogic.canPeek(Kind.SYSTEM, ringingCall = true, activeCall = false))
        assertFalse(CallPeekLogic.canPeek(Kind.GENERIC, ringingCall = true, activeCall = false))
        assertTrue(CallPeekLogic.canPeek(Kind.CALL, ringingCall = true, activeCall = false))
    }

    @Test fun activeCallLetsEveryNotificationPeek() {
        // 1.3.7: no notification is displaced by an active call — generic
        // ones peek too, the call slides to the far-left circle.
        assertTrue(CallPeekLogic.canPeek(Kind.MESSAGE, ringingCall = false, activeCall = true))
        assertTrue(CallPeekLogic.canPeek(Kind.SYSTEM, ringingCall = false, activeCall = true))
        assertTrue(CallPeekLogic.canPeek(Kind.GENERIC, ringingCall = false, activeCall = true))
    }

    @Test fun activeCallSlidesLeftWhileNotificationShown() {
        assertTrue(CallPeekLogic.callSlidesLeft(Kind.MESSAGE, activeCall = true))
        assertTrue(CallPeekLogic.callSlidesLeft(Kind.GENERIC, activeCall = true))
        assertTrue(CallPeekLogic.callSlidesLeft(Kind.SYSTEM, activeCall = true))
        // Not while the call itself (or a panel / nothing) is displayed.
        assertFalse(CallPeekLogic.callSlidesLeft(Kind.CALL, activeCall = true))
        assertFalse(CallPeekLogic.callSlidesLeft(null, activeCall = true))
        assertFalse(CallPeekLogic.callSlidesLeft(Kind.MESSAGE, activeCall = false))
    }

    @Test fun notificationsShowInMainIsland() {
        // The urgent regression: notifications must reach the island.
        // Portrait, no call: everything shows.
        assertTrue(CallPeekLogic.showsInMain(Kind.MESSAGE, false, false, false))
        assertTrue(CallPeekLogic.showsInMain(Kind.GENERIC, false, false, false))
        // Landscape poni, no call: notifications show, ongoing stays side.
        assertTrue(CallPeekLogic.showsInMain(Kind.MESSAGE, true, false, false))
        assertFalse(CallPeekLogic.showsInMain(Kind.MEDIA, true, false, false))
        // Active call: every notification shows (peek/poni), generic too.
        assertTrue(CallPeekLogic.showsInMain(Kind.MESSAGE, false, false, true))
        assertTrue(CallPeekLogic.showsInMain(Kind.MESSAGE, true, false, true))
        assertTrue(CallPeekLogic.showsInMain(Kind.GENERIC, false, false, true))
        assertTrue(CallPeekLogic.showsInMain(Kind.GENERIC, true, false, true))
        assertTrue(CallPeekLogic.showsInMain(Kind.CALL, false, false, true))
        // Ringing: call alone, notifications held.
        assertFalse(CallPeekLogic.showsInMain(Kind.MESSAGE, false, true, false))
        assertFalse(CallPeekLogic.showsInMain(Kind.MESSAGE, true, true, false))
        assertTrue(CallPeekLogic.showsInMain(Kind.CALL, true, true, false))
    }

    @Test fun activeCallBelowMessageRingingHighest() {
        // Wafy 1.3.6: answered call = queue dot under a message peek.
        assertEquals(100, CallPeekLogic.effectivePriority(Kind.CALL, true, 100))
        assertEquals(45, CallPeekLogic.effectivePriority(Kind.CALL, false, 100))
        val active = CallPeekLogic.effectivePriority(Kind.CALL, false, 100)
        // 1.4.1: answered call is ordinary ongoing — below message, system
        // (incl. flashlight priority 88), timer, media, live, progress.
        assertTrue(active < Kind.MESSAGE.basePriority)
        assertTrue(active < Kind.SYSTEM.basePriority)
        assertTrue(active < 88)
        assertTrue(active < Kind.TIMER.basePriority)
        assertTrue(active < Kind.MEDIA.basePriority)
        assertTrue(active < Kind.LIVE.basePriority)
        assertTrue(active < Kind.PROGRESS.basePriority)
    }

    @Test fun noCallPeeksAsBefore() {
        assertTrue(CallPeekLogic.canPeek(Kind.MESSAGE, ringingCall = false, activeCall = false))
        assertTrue(CallPeekLogic.canPeek(Kind.GENERIC, ringingCall = false, activeCall = false))
    }
}
