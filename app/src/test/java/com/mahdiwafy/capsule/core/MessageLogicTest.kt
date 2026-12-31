package com.mahdiwafy.capsule.core

import org.junit.Assert.assertEquals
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
    // 1.4.66 WhatsApp double-show: summary gabungan + child asli.
    private fun entry(id: String, summary: Boolean, group: String? = "wa-group",
                      pkg: String = "com.whatsapp", msg: Boolean = true) =
        MessageLogic.GroupEntry(id, pkg, group, summary, msg)

    @Test fun waSummaryPlusChildChildWins() {
        // Child first, summary after: summary dropped.
        assertFalse(MessageLogic.groupDecision(
            listOf(entry("child", false)), entry("summary", true)).accept)
        // Summary first (showing), child after: child accepted,
        // summary evicted.
        val d = MessageLogic.groupDecision(
            listOf(entry("summary", true)), entry("child", false))
        assertTrue(d.accept); assertEquals(setOf("summary"), d.removeIds)
        // Several children: summary still dropped, children kept.
        assertFalse(MessageLogic.groupDecision(
            listOf(entry("c1", false), entry("c2", false)),
            entry("summary", true)).accept)
        val d2 = MessageLogic.groupDecision(
            listOf(entry("summary", true), entry("c1", false)), entry("c2", false))
        assertTrue(d2.accept); assertEquals(setOf("summary"), d2.removeIds)
    }
    @Test fun waSummaryAloneStillShows() {
        // 1.4.60 regression guard: summary-only delivery shows.
        assertTrue(MessageLogic.groupDecision(
            emptyList(), entry("summary", true)).accept)
        // Child of another app/group does not suppress it.
        assertTrue(MessageLogic.groupDecision(
            listOf(entry("x", false, group = "other", pkg = "org.telegram")),
            entry("summary", true)).accept)
        assertTrue(MessageLogic.groupDecision(
            listOf(entry("x", false, group = "lain")),
            entry("summary", true)).accept)
    }
    @Test fun waChildAloneShows() {
        val d = MessageLogic.groupDecision(emptyList(), entry("child", false))
        assertTrue(d.accept); assertTrue(d.removeIds.isEmpty())
    }
    @Test fun waSummaryUpdateAfterChildDropped() {
        // Same summary id re-posted (update) while child lives: dropped,
        // even though its own old copy is in the existing set.
        assertFalse(MessageLogic.groupDecision(
            listOf(entry("summary", true), entry("child", false)),
            entry("summary", true)).accept)
        // Child gone, summary re-posted: shows again.
        assertTrue(MessageLogic.groupDecision(
            listOf(entry("summary", true)), entry("summary", true)).accept)
        // Missing groupKey falls back to same package.
        assertFalse(MessageLogic.groupDecision(
            listOf(entry("child", false, group = null)),
            entry("summary", true, group = null)).accept)
        // Non-message entries never interfere.
        assertTrue(MessageLogic.groupDecision(
            listOf(entry("call", false, msg = false)),
            entry("summary", true)).accept)
    }
    @Test fun messagePriorityBelowRingingAboveEverythingElse() {
        assertTrue(Kind.MESSAGE.basePriority < Kind.CALL.basePriority)
        for (k in Kind.entries) if (k != Kind.CALL && k != Kind.MESSAGE)
            assertTrue(k.name, Kind.MESSAGE.basePriority > k.basePriority)
    }
}
