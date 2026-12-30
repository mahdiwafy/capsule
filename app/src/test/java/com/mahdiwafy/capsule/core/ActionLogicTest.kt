package com.mahdiwafy.capsule.core

import com.mahdiwafy.capsule.ui.ContentBinder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.4.58: original notification actions in expanded call,
 *  WhatsApp Reply-only, compact-notch free title. */
class ActionLogicTest {
    private fun act(title: String, style: ActionStyle = ActionStyle.NORMAL,
                    inputHint: String? = null) =
        IslandAction(title, style = style, inputHint = inputHint)

    private val open = act("Open")

    @Test fun callOriginalActionsWinOverGeneric() {
        // Discord voice: Hang Up / Unmute / Deafen, exactly the
        // notification — not the generic CallStyle "End".
        val original = listOf(act("Hang Up", ActionStyle.NEGATIVE), act("Unmute"), act("Deafen"))
        val generic = listOf(act("End", ActionStyle.NEGATIVE))
        assertEquals(original, CallActionLogic.select(original, generic))
        // Expanded shows all three, no Open appended/truncated.
        assertEquals(original, ExpandedActionLogic.select(
            Kind.CALL, "com.discord", original, canOpen = true, open = open))
    }

    @Test fun callGenericOnlyWhenNoOriginalActions() {
        val generic = listOf(act("Decline", ActionStyle.NEGATIVE), act("Answer", ActionStyle.POSITIVE))
        assertEquals(generic, CallActionLogic.select(emptyList(), generic))
        // No actions at all: expanded falls back to Open only.
        assertEquals(listOf(open), ExpandedActionLogic.select(
            Kind.CALL, "com.discord", emptyList(), canOpen = true, open = open))
        assertEquals(emptyList<IslandAction>(), ExpandedActionLogic.select(
            Kind.CALL, "com.discord", emptyList(), canOpen = false, open = open))
    }

    @Test fun callOriginalSupplementedOnlyForMissingEssential() {
        // Originals without an answer keep the generic Answer so
        // compact ringing never loses its pill.
        val original = listOf(act("Decline", ActionStyle.NEGATIVE))
        val generic = listOf(act("Decline", ActionStyle.NEGATIVE), act("Answer", ActionStyle.POSITIVE))
        assertEquals(listOf("Decline", "Answer"),
            CallActionLogic.select(original, generic).map { it.title })
        // Originals already covering both styles: nothing added.
        val both = listOf(act("Tolak", ActionStyle.NEGATIVE), act("Jawab", ActionStyle.POSITIVE))
        assertEquals(both, CallActionLogic.select(both, generic))
    }

    @Test fun whatsAppExpandedReplyOnly() {
        val reply = act("Reply", inputHint = "Reply…")
        val actions = listOf(reply, act("Mark as read"), act("Mute"))
        assertEquals(listOf(reply), ExpandedActionLogic.select(
            Kind.MESSAGE, "com.whatsapp", actions, canOpen = true, open = open))
        assertEquals(listOf(reply), ExpandedActionLogic.select(
            Kind.MESSAGE, "com.whatsapp.w4b", actions, canOpen = true, open = open))
        // Balas label without a remote-input hint still counts.
        val balas = act("Balas")
        assertEquals(listOf(balas), ExpandedActionLogic.select(
            Kind.MESSAGE, "com.whatsapp", listOf(act("Tandai dibaca"), balas),
            canOpen = true, open = open))
        // No Reply: never Mark as read/Mute — Open fallback only.
        assertEquals(listOf(open), ExpandedActionLogic.select(
            Kind.MESSAGE, "com.whatsapp", listOf(act("Mark as read"), act("Mute")),
            canOpen = true, open = open))
        // WhatsApp call is a call, not the Reply filter.
        val call = listOf(act("Hang up", ActionStyle.NEGATIVE))
        assertEquals(call, ExpandedActionLogic.select(
            Kind.CALL, "com.whatsapp", call, canOpen = true, open = open))
    }

    @Test fun otherExpandedKeepsOpenRow() {
        val actions = listOf(act("Reply", inputHint = "Reply…"), act("Mark as read"), act("Mute"))
        assertEquals(actions.take(2) + open, ExpandedActionLogic.select(
            Kind.MESSAGE, "org.telegram.messenger", actions, canOpen = true, open = open))
        assertEquals(actions, ExpandedActionLogic.select(
            Kind.MESSAGE, "org.telegram.messenger", actions, canOpen = false, open = open))
    }

    private fun activity(kind: Kind, title: String, compact: String? = null,
                         chrono: Long = 0, incoming: Boolean = false) = IslandActivity(
        id = "t", kind = kind, packageName = "com.example", title = title,
        compactText = compact, chronoBase = chrono, incoming = incoming,
        appLabel = "Example")

    @Test fun notchTitleAndTrailing() {
        // Message: compact label is the flowing title, no trailing.
        val msg = activity(Kind.MESSAGE, "Nazwa", compact = "Basis Data Kelompok 7")
        assertEquals("Basis Data Kelompok 7", ContentBinder.notchTitleText(msg, hidden = false))
        assertNull(ContentBinder.notchTrailingText(msg, hidden = false))
        assertFalse(ContentBinder.notchHasTrailing(msg, hidden = false))
        // System payment: title flows, amount trails right.
        val pay = activity(Kind.SYSTEM, "Pembayaran berhasil", compact = "Rp25.000")
        assertEquals("Pembayaran berhasil", ContentBinder.notchTitleText(pay, hidden = false))
        assertEquals("Rp25.000", ContentBinder.notchTrailingText(pay, hidden = false))
        assertTrue(ContentBinder.notchHasTrailing(pay, hidden = false))
        // Same text twice is never shown twice.
        val same = activity(Kind.SYSTEM, "Hotspot", compact = "Hotspot")
        assertEquals("Hotspot", ContentBinder.notchTitleText(same, hidden = false))
        assertNull(ContentBinder.notchTrailingText(same, hidden = false))
        // Chrono/media: title flows, glyph/time trails.
        val timer = activity(Kind.TIMER, "Screen recording", compact = "REC", chrono = 1)
        assertEquals("Screen recording", ContentBinder.notchTitleText(timer, hidden = false))
        assertTrue(ContentBinder.notchHasTrailing(timer, hidden = false))
        // Ringing: caller name is the title, Answer trails.
        val call = activity(Kind.CALL, "Alexander Wijaya", compact = "Call", incoming = true)
        assertEquals("Alexander Wijaya", ContentBinder.notchTitleText(call, hidden = false))
        assertTrue(ContentBinder.notchHasTrailing(call, hidden = false))
        // Hidden content: app label only, amount never leaks.
        assertEquals("Example", ContentBinder.notchTitleText(pay, hidden = true))
        assertNull(ContentBinder.notchTrailingText(pay, hidden = true))
    }
}
