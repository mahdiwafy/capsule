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

    @Test fun activeCallLetsImportantNotificationsPeek() {
        // Discord/WhatsApp during a call: peek briefly, then back to call.
        assertTrue(CallPeekLogic.canPeek(Kind.MESSAGE, ringingCall = false, activeCall = true))
        assertTrue(CallPeekLogic.canPeek(Kind.SYSTEM, ringingCall = false, activeCall = true))
        // Generic notifications only join the queue circle.
        assertFalse(CallPeekLogic.canPeek(Kind.GENERIC, ringingCall = false, activeCall = true))
    }

    @Test fun notificationsShowInMainIsland() {
        // The urgent regression: notifications must reach the island.
        // Portrait, no call: everything shows.
        assertTrue(CallPeekLogic.showsInMain(Kind.MESSAGE, false, false, false))
        assertTrue(CallPeekLogic.showsInMain(Kind.GENERIC, false, false, false))
        // Landscape poni, no call: notifications show, ongoing stays side.
        assertTrue(CallPeekLogic.showsInMain(Kind.MESSAGE, true, false, false))
        assertFalse(CallPeekLogic.showsInMain(Kind.MEDIA, true, false, false))
        // Active call: Discord message shows (peek/poni), generic queues
        // in portrait and stays out of the poni.
        assertTrue(CallPeekLogic.showsInMain(Kind.MESSAGE, false, false, true))
        assertTrue(CallPeekLogic.showsInMain(Kind.MESSAGE, true, false, true))
        assertTrue(CallPeekLogic.showsInMain(Kind.GENERIC, false, false, true))
        assertFalse(CallPeekLogic.showsInMain(Kind.GENERIC, true, false, true))
        assertTrue(CallPeekLogic.showsInMain(Kind.CALL, false, false, true))
        // Ringing: call alone, notifications held.
        assertFalse(CallPeekLogic.showsInMain(Kind.MESSAGE, false, true, false))
        assertFalse(CallPeekLogic.showsInMain(Kind.MESSAGE, true, true, false))
        assertTrue(CallPeekLogic.showsInMain(Kind.CALL, true, true, false))
    }

    @Test fun activeCallBelowMessageRingingHighest() {
        // Wafy 1.3.6: answered call = queue dot under a message peek.
        assertEquals(100, CallPeekLogic.effectivePriority(Kind.CALL, true, 100))
        assertEquals(65, CallPeekLogic.effectivePriority(Kind.CALL, false, 100))
        assertTrue(CallPeekLogic.effectivePriority(Kind.CALL, false, 100) <
            CallPeekLogic.effectivePriority(Kind.MESSAGE, false, Kind.MESSAGE.basePriority))
    }

    @Test fun noCallPeeksAsBefore() {
        assertTrue(CallPeekLogic.canPeek(Kind.MESSAGE, ringingCall = false, activeCall = false))
        assertTrue(CallPeekLogic.canPeek(Kind.GENERIC, ringingCall = false, activeCall = false))
    }
}
