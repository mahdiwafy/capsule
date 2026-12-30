package com.mahdiwafy.capsule.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageLogicTest {
    @Test fun messageAndEmailAreMessages() {
        assertTrue(MessageLogic.isMessage("msg", false))
        assertTrue(MessageLogic.isMessage("email", false))
        assertTrue(MessageLogic.isMessage(null, true))
        assertTrue(MessageLogic.isMessage("social", true))
    }
    @Test fun socialWithoutStyleIsNotMessage() {
        // Wafy: non-message social must not trigger MESSAGE-only pop-up.
        assertFalse(MessageLogic.isMessage("social", false))
        assertFalse(MessageLogic.isMessage(null, false))
        assertFalse(MessageLogic.isMessage("progress", false))
    }
    @Test fun messageGroupSummaryNotDropped() {
        assertFalse(MessageLogic.dropGroupSummary("msg", false))
        assertFalse(MessageLogic.dropGroupSummary("email", false))
        assertFalse(MessageLogic.dropGroupSummary(null, true))
        assertTrue(MessageLogic.dropGroupSummary("social", false))
        assertTrue(MessageLogic.dropGroupSummary(null, false))
    }
    @Test fun messagePriorityBelowRingingAboveEverythingElse() {
        assertTrue(Kind.MESSAGE.basePriority < Kind.CALL.basePriority)
        for (k in Kind.entries) if (k != Kind.CALL && k != Kind.MESSAGE)
            assertTrue(k.name, Kind.MESSAGE.basePriority > k.basePriority)
    }
}
