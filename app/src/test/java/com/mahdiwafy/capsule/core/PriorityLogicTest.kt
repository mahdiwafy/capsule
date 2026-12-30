package com.mahdiwafy.capsule.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Wafy 2026-12-30 15:01 ladder + 15:04 auto-expand audit (1.4.61). */
class PriorityLogicTest {
    @Test fun fullLadderOrder() {
        val ladder = listOf(
            PriorityLogic.RINGING, PriorityLogic.MESSAGE,
            PriorityLogic.SYSTEM_IMPORTANT, PriorityLogic.NAVIGATION,
            PriorityLogic.CHARGING, PriorityLogic.TIMER,
            PriorityLogic.MEDIA, PriorityLogic.LIVE,
            PriorityLogic.PROGRESS, PriorityLogic.VOLUME,
            PriorityLogic.ACTIVE_CALL, PriorityLogic.TOOL,
            PriorityLogic.NOTE, PriorityLogic.GENERIC,
            PriorityLogic.PERSISTENT,
        )
        assertEquals(ladder.sortedDescending(), ladder)
        assertEquals(ladder.size, ladder.toSet().size)
        // Exact values Wafy approved.
        assertEquals(100, PriorityLogic.RINGING)
        assertEquals(95, PriorityLogic.MESSAGE)
        assertEquals(90, PriorityLogic.SYSTEM_IMPORTANT)
        assertEquals(80, PriorityLogic.NAVIGATION)
        assertEquals(75, PriorityLogic.CHARGING)
        assertEquals(70, PriorityLogic.TIMER)
        assertEquals(60, PriorityLogic.MEDIA)
        assertEquals(55, PriorityLogic.LIVE)
        assertEquals(50, PriorityLogic.PROGRESS)
        assertEquals(48, PriorityLogic.VOLUME)
        assertEquals(45, PriorityLogic.ACTIVE_CALL)
        assertEquals(25, PriorityLogic.TOOL)
        assertEquals(20, PriorityLogic.NOTE)
        assertEquals(10, PriorityLogic.GENERIC)
        assertEquals(5, PriorityLogic.PERSISTENT)
    }

    @Test fun kindBasePrioritiesMatchLadder() {
        assertEquals(PriorityLogic.RINGING, Kind.CALL.basePriority)
        assertEquals(PriorityLogic.MESSAGE, Kind.MESSAGE.basePriority)
        assertEquals(PriorityLogic.SYSTEM_IMPORTANT, Kind.SYSTEM.basePriority)
        assertEquals(PriorityLogic.NAVIGATION, Kind.NAVIGATION.basePriority)
        assertEquals(PriorityLogic.TIMER, Kind.TIMER.basePriority)
        assertEquals(PriorityLogic.MEDIA, Kind.MEDIA.basePriority)
        assertEquals(PriorityLogic.LIVE, Kind.LIVE.basePriority)
        assertEquals(PriorityLogic.PROGRESS, Kind.PROGRESS.basePriority)
        assertEquals(PriorityLogic.TOOL, Kind.TOOL.basePriority)
        assertEquals(PriorityLogic.NOTE, Kind.NOTE.basePriority)
        assertEquals(PriorityLogic.GENERIC, Kind.GENERIC.basePriority)
        assertEquals(PriorityLogic.PERSISTENT, Kind.PERSISTENT.basePriority)
        // Active call effective rung, ringing rung.
        assertEquals(PriorityLogic.ACTIVE_CALL,
            CallPeekLogic.effectivePriority(Kind.CALL, false, Kind.CALL.basePriority))
        assertEquals(PriorityLogic.RINGING,
            CallPeekLogic.effectivePriority(Kind.CALL, true, Kind.CALL.basePriority))
    }

    @Test fun chargingBelowNavigationAboveTimerSystemImportantAboveNavigation() {
        // Charging split out of SYSTEM: below navigation, above timer.
        assertTrue(PriorityLogic.CHARGING < Kind.NAVIGATION.basePriority)
        assertTrue(PriorityLogic.CHARGING > Kind.TIMER.basePriority)
        // Payment / timer-done stay SYSTEM, above navigation+charging.
        assertTrue(Kind.SYSTEM.basePriority > Kind.NAVIGATION.basePriority)
        assertTrue(Kind.SYSTEM.basePriority > PriorityLogic.CHARGING)
        assertTrue(PriorityLogic.CHARGING < Kind.MESSAGE.basePriority)
    }

    @Test fun volumeBetweenProgressAndActiveCall() {
        assertTrue(PriorityLogic.VOLUME < Kind.PROGRESS.basePriority)
        assertTrue(PriorityLogic.VOLUME >
            CallPeekLogic.effectivePriority(Kind.CALL, false, Kind.CALL.basePriority))
        assertTrue(PriorityLogic.VOLUME > Kind.GENERIC.basePriority)
        assertTrue(PriorityLogic.VOLUME > Kind.PERSISTENT.basePriority)
    }

    @Test fun volumeNeverStealsRingingOrFreshMessageButCoversActiveCall() {
        assertFalse(PriorityLogic.volumeMayShow(ringingCall = true, freshMessageShowing = false))
        assertFalse(PriorityLogic.volumeMayShow(ringingCall = false, freshMessageShowing = true))
        assertFalse(PriorityLogic.volumeMayShow(ringingCall = true, freshMessageShowing = true))
        // Active call alone (neither ringing nor fresh message): allowed.
        assertTrue(PriorityLogic.volumeMayShow(ringingCall = false, freshMessageShowing = false))
    }

    @Test fun freshMessageWindow() {
        val now = 100_000L
        assertTrue(PriorityLogic.isFreshMessageShowing(
            Kind.MESSAGE, peek = true, showing = true,
            updatedAt = now - 1_000, peekMs = 5_000, now = now))
        // Peek window over: no longer fresh, volume may show.
        assertFalse(PriorityLogic.isFreshMessageShowing(
            Kind.MESSAGE, peek = true, showing = true,
            updatedAt = now - 5_000, peekMs = 5_000, now = now))
        // Not showing / not a peek / not a message: not fresh-blocking.
        assertFalse(PriorityLogic.isFreshMessageShowing(
            Kind.MESSAGE, peek = true, showing = false,
            updatedAt = now, peekMs = 5_000, now = now))
        assertFalse(PriorityLogic.isFreshMessageShowing(
            Kind.MESSAGE, peek = false, showing = true,
            updatedAt = now, peekMs = 5_000, now = now))
        assertFalse(PriorityLogic.isFreshMessageShowing(
            Kind.GENERIC, peek = true, showing = true,
            updatedAt = now, peekMs = 5_000, now = now))
    }

    @Test fun freshPeekAboveVolumeReplacesVolumePanel() {
        assertTrue(PriorityLogic.peekReplacesVolumePanel(Kind.MESSAGE, false, Kind.MESSAGE.basePriority))
        assertTrue(PriorityLogic.peekReplacesVolumePanel(Kind.SYSTEM, false, Kind.SYSTEM.basePriority))
        assertTrue(PriorityLogic.peekReplacesVolumePanel(Kind.CALL, true, Kind.CALL.basePriority))
        // Generic / active call do not replace an open volume panel.
        assertFalse(PriorityLogic.peekReplacesVolumePanel(Kind.GENERIC, false, Kind.GENERIC.basePriority))
        assertFalse(PriorityLogic.peekReplacesVolumePanel(Kind.CALL, false, Kind.CALL.basePriority))
    }

    @Test fun autoExpandAudit() {
        // Ringing always; fresh message + important system in portrait.
        assertTrue(CallPeekLogic.autoExpandsOnPeek(Kind.CALL, true, landscape = false))
        assertTrue(CallPeekLogic.autoExpandsOnPeek(Kind.CALL, true, landscape = true))
        assertTrue(CallPeekLogic.autoExpandsOnPeek(Kind.MESSAGE, false, landscape = false))
        assertTrue(CallPeekLogic.autoExpandsOnPeek(Kind.SYSTEM, false, landscape = false))
        // Generic never auto-expands (was: over navigation/media).
        assertFalse(CallPeekLogic.autoExpandsOnPeek(Kind.GENERIC, false, landscape = false))
        // Landscape notifications rest compact in the notch.
        assertFalse(CallPeekLogic.autoExpandsOnPeek(Kind.MESSAGE, false, landscape = true))
        assertFalse(CallPeekLogic.autoExpandsOnPeek(Kind.GENERIC, false, landscape = true))
        // Queue advance after dismiss: notifications only, never ongoing.
        for (k in listOf(Kind.MESSAGE, Kind.SYSTEM, Kind.GENERIC))
            assertTrue(k.name, CallPeekLogic.queueAdvanceAutoExpands(k, false))
        for (k in listOf(Kind.MEDIA, Kind.TIMER, Kind.NAVIGATION, Kind.LIVE,
                Kind.PROGRESS, Kind.TOOL, Kind.NOTE, Kind.PERSISTENT, Kind.CALL))
            assertFalse(k.name, CallPeekLogic.queueAdvanceAutoExpands(k, false))
        assertFalse(CallPeekLogic.queueAdvanceAutoExpands(Kind.CALL, true))
    }

    // 1.4.62 (Wafy 15:24): fresh message takes over active call.
    @Test fun freshMessageReplacesExpandedActiveCallAndOngoing() {
        fun replaces(expKind: Kind, expIncoming: Boolean = false, panel: Boolean = false,
                     userHeld: Boolean = false, touchHeld: Boolean = false) =
            PriorityLogic.peekMayReplaceExpanded(
                Kind.MESSAGE, false, Kind.MESSAGE.basePriority,
                expKind, expIncoming, expKind.basePriority, panel, userHeld, touchHeld)
        // Active call (45) and every expanded ongoing below message.
        assertTrue(replaces(Kind.CALL))
        for (k in listOf(Kind.SYSTEM, Kind.NAVIGATION, Kind.TIMER, Kind.MEDIA,
                Kind.LIVE, Kind.PROGRESS, Kind.GENERIC))
            assertTrue(k.name, replaces(k))
        assertTrue(replaces(Kind.GENERIC, panel = true)) // volume/tools panel 48
        // Ringing never replaced; user-held/touched card never replaced.
        assertFalse(replaces(Kind.CALL, expIncoming = true))
        assertFalse(replaces(Kind.CALL, userHeld = true))
        assertFalse(replaces(Kind.MEDIA, touchHeld = true))
        // A lower peek does not replace a higher expanded card.
        assertFalse(PriorityLogic.peekMayReplaceExpanded(
            Kind.GENERIC, false, Kind.GENERIC.basePriority,
            Kind.MEDIA, false, Kind.MEDIA.basePriority, false, false, false))
        // Important system (90) replaces active call + navigation.
        assertTrue(PriorityLogic.peekMayReplaceExpanded(
            Kind.SYSTEM, false, Kind.SYSTEM.basePriority,
            Kind.CALL, false, Kind.CALL.basePriority, false, false, false))
        assertTrue(PriorityLogic.peekMayReplaceExpanded(
            Kind.SYSTEM, false, Kind.SYSTEM.basePriority,
            Kind.NAVIGATION, false, Kind.NAVIGATION.basePriority, false, false, false))
    }

    // 1.4.62: volume only when island not busy.
    @Test fun volumeBusyOnlyWhenExpanded() {
        fun busy(kind: Kind?, incoming: Boolean = false, volTools: Boolean = false,
                 otherPanel: Boolean = false, landscape: Boolean = false) =
            PriorityLogic.volumeBusy(kind, incoming, volTools, otherPanel, landscape)
        // Compact ongoing / nothing expanded: volume may show
        // (incl. over a compact active call).
        assertFalse(busy(null))
        // Expanded anything in portrait is busy.
        for (k in Kind.values()) assertTrue(k.name, busy(k))
        assertTrue(busy(Kind.CALL, incoming = true))
        assertTrue(busy(null, otherPanel = true)) // inbox/stack
        // Volume/tools itself: flick extends, never busy.
        assertFalse(busy(null, volTools = true))
        // Landscape: notification expanded in notch does not block
        // sidepill volume; ongoing expanded there does.
        assertFalse(busy(Kind.MESSAGE, landscape = true))
        assertFalse(busy(Kind.GENERIC, landscape = true))
        assertTrue(busy(Kind.CALL, landscape = true))
        assertTrue(busy(Kind.MEDIA, landscape = true))
        assertTrue(busy(Kind.CALL, incoming = true, landscape = true))
    }
}
