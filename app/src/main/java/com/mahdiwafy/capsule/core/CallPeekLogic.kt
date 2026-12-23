package com.mahdiwafy.capsule.core

/**
 * Whether a notification may peek while a call is on the island (1.3.4).
 *
 * Before, ANY call locked the main spot: onPeek returned early and the
 * refresh filtered notifications out of the island entirely, so during a
 * long call Discord/WhatsApp messages never surfaced at all — no peek,
 * no queue circle, nothing until the call ended.
 *
 * Now: a RINGING call still owns the island completely (answer/decline
 * must never be pushed aside). During an ACTIVE call every notification
 * (message, system, generic) takes the main spot and the call slides to
 * a small circle at the far LEFT of the status bar, covering Samsung's
 * green ongoing-call chip, for as long as the notification is shown
 * (1.3.7 — before, generic notifications never peeked, the call circle
 * sat on the RIGHT, it vanished while a notification was expanded, and
 * a timer handed the island back to the call 460ms after the peek
 * shrank, displacing a notification that was still alive). Pure Kotlin
 * so it is unit-tested.
 */
object CallPeekLogic {
    /**
     * Wafy (1.3.6): a RINGING call is still priority one, but once
     * answered it drops BELOW a message peek (85) — the message takes
     * the main spot and the active call becomes the queue circle/dot,
     * returning when the message finishes. 45 = ordinary ongoing: below message/system/timer/media/live/progress, swipeable in queue, never disappears while answered (1.4.1).
     */
    fun effectivePriority(kind: Kind, incoming: Boolean, base: Int): Int = when {
        kind == Kind.CALL && incoming -> 100
        kind == Kind.CALL -> 45
        else -> base
    }

    /** Important enough to peek over an active call: every notification (1.3.7). */
    fun isImportant(kind: Kind): Boolean = isNotification(kind)

    /**
     * 1.3.7: while a notification is displayed (compact or expanded,
     * portrait island or landscape poni) an ACTIVE call never takes the
     * main spot and never queues on the right — it is the far-left
     * circle over the system green chip. Ringing is unaffected.
     */
    fun callSlidesLeft(displayedKind: Kind?, activeCall: Boolean): Boolean =
        activeCall && displayedKind != null && isNotification(displayedKind)

    fun canPeek(kind: Kind, ringingCall: Boolean, activeCall: Boolean): Boolean = when {
        kind == Kind.CALL -> true
        ringingCall -> false
        activeCall -> isImportant(kind)
        else -> true
    }

    fun isNotification(kind: Kind): Boolean =
        kind == Kind.MESSAGE || kind == Kind.GENERIC || kind == Kind.SYSTEM

    /**
     * Whether an activity belongs in the main island (portrait) / poni
     * (landscape). This is the filter that made notifications vanish
     * during calls before 1.3.4: any call excluded every notification.
     * Ringing still excludes them; an active call keeps every
     * notification (poni in landscape, peek in portrait, call circle at
     * the far left); no call is unchanged.
     */
    fun showsInMain(kind: Kind, landscape: Boolean,
                    ringingCall: Boolean, activeCall: Boolean): Boolean = when {
        ringingCall && landscape -> kind == Kind.CALL
        ringingCall -> !isNotification(kind)
        activeCall && landscape -> isNotification(kind)
        landscape -> isNotification(kind)
        else -> true
    }
}
