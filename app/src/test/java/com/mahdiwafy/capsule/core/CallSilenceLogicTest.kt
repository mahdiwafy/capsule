package com.mahdiwafy.capsule.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.4.63 silence layers + restore decisions. */
class CallSilenceLogicTest {
    @Test fun layersWithListenerUseDndAlarms() {
        assertEquals(
            listOf(CallSilenceLogic.Layer.TELECOM_SILENCE_RINGER,
                CallSilenceLogic.Layer.LISTENER_DND_ALARMS,
                CallSilenceLogic.Layer.RING_STREAM_MUTE),
            CallSilenceLogic.layers(listenerConnected = true, policyAccess = false))
    }

    @Test fun layersWithoutListenerNeedPolicyForRingerMode() {
        assertEquals(
            listOf(CallSilenceLogic.Layer.TELECOM_SILENCE_RINGER,
                CallSilenceLogic.Layer.RINGER_MODE_SILENT,
                CallSilenceLogic.Layer.RING_STREAM_MUTE),
            CallSilenceLogic.layers(listenerConnected = false, policyAccess = true))
        // No listener, no policy: telecom attempt + ring mute only,
        // never a silent failure pretending DND was set.
        assertEquals(
            listOf(CallSilenceLogic.Layer.TELECOM_SILENCE_RINGER,
                CallSilenceLogic.Layer.RING_STREAM_MUTE),
            CallSilenceLogic.layers(listenerConnected = false, policyAccess = false))
    }

    @Test fun restoreFilterKeepsUserDnd() {
        assertEquals(CallSilenceLogic.FILTER_ALL,
            CallSilenceLogic.restoreFilter(CallSilenceLogic.FILTER_UNKNOWN))
        assertEquals(CallSilenceLogic.FILTER_ALL,
            CallSilenceLogic.restoreFilter(CallSilenceLogic.FILTER_ALL))
        assertEquals(CallSilenceLogic.FILTER_PRIORITY,
            CallSilenceLogic.restoreFilter(CallSilenceLogic.FILTER_PRIORITY))
        assertEquals(CallSilenceLogic.FILTER_NONE,
            CallSilenceLogic.restoreFilter(CallSilenceLogic.FILTER_NONE))
    }

    private fun act(id: String, kind: Kind, incoming: Boolean) =
        IslandActivity(id = id, kind = kind, packageName = "x", title = "t", incoming = incoming)

    @Test fun shouldRestoreWhenRingingEnds() {
        val ringing = act("c1", Kind.CALL, incoming = true)
        assertFalse(CallSilenceLogic.shouldRestore("c1", listOf(ringing)))
        // Answered: same id, no longer incoming.
        assertTrue(CallSilenceLogic.shouldRestore("c1",
            listOf(act("c1", Kind.CALL, incoming = false))))
        // Ended/missed: gone. A different new call does not extend it.
        assertTrue(CallSilenceLogic.shouldRestore("c1", emptyList()))
        assertTrue(CallSilenceLogic.shouldRestore("c1",
            listOf(act("c2", Kind.CALL, incoming = true))))
        assertFalse(CallSilenceLogic.shouldRestore(null, emptyList()))
    }
}
