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
        kind == Kind.CALL && incoming -> PriorityLogic.RINGING
        kind == Kind.CALL -> PriorityLogic.ACTIVE_CALL
        else -> base
    }

    /** Important enough to peek over an active call: every notification (1.3.7). */
    fun isImportant(kind: Kind): Boolean = isNotification(kind)

    /**
     * 1.3.7: while a notification is displayed (compact or expanded,
     * portrait island or landscape notch) an ACTIVE call never takes the
     * main spot and never queues on the right — it is the far-left
     * circle over the system green chip. Ringing is unaffected.
     */
    fun callSlidesLeft(displayedKind: Kind?, activeCall: Boolean,
                       landscape: Boolean = false): Boolean =
        // 1.4.6 landscape: the active call stays on the side island
        // while a notification shows in the notch — the two surfaces
        // coexist, so no call circle beside the notch there.
        !landscape && activeCall && displayedKind != null && isNotification(displayedKind)

    fun canPeek(kind: Kind, ringingCall: Boolean, activeCall: Boolean): Boolean = when {
        kind == Kind.CALL -> true
        ringingCall -> false
        activeCall -> isImportant(kind)
        else -> true
    }

    fun isNotification(kind: Kind): Boolean =
        kind == Kind.MESSAGE || kind == Kind.GENERIC || kind == Kind.SYSTEM

    /**
     * Whether an activity belongs in the main island (portrait) / notch
     * (landscape). This is the filter that made notifications vanish
     * during calls before 1.3.4: any call excluded every notification.
     * Ringing still excludes them; an active call keeps every
     * notification (notch in landscape, peek in portrait, call circle at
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

    /** Which landscape surface an activity belongs on (1.4.6, Wafy's
     *  final classification): the NOTCH (top-centre, flush with the
     *  top edge) shows ONLY app notifications compact, plus anything
     *  the user expands for interaction and a ringing call (expanded
     *  first, Answer reachable). Everything else — now playing,
     *  timer, active call, flashlight, live/progress, navigation,
     *  persistent status — rests on the ISLAND (side pill at the
     *  camera); tapping it opens its expanded form in the notch,
     *  and collapsing returns it to the island. The volume slider
     *  is the exception: it stays in the island (handled by the
     *  overlay, never routed here). */
    enum class LandscapeSurface { NOTCH, ISLAND }

    fun landscapeSurface(kind: Kind, incoming: Boolean, expanded: Boolean): LandscapeSurface = when {
        expanded -> LandscapeSurface.NOTCH
        kind == Kind.CALL && incoming -> LandscapeSurface.NOTCH
        isNotification(kind) -> LandscapeSurface.NOTCH
        else -> LandscapeSurface.ISLAND
    }

    /** Compact form rests in the notch: app notifications only
     *  (ringing call compact is the one exception, after its
     *  expanded peek shrinks). */
    fun showsInNotchCompact(kind: Kind, incoming: Boolean): Boolean =
        isNotification(kind) || (kind == Kind.CALL && incoming)

    /** Compact form rests on the side island: every ongoing kind,
     *  never a notification, never a ringing call. */
    fun showsInIslandCompact(kind: Kind, incoming: Boolean): Boolean =
        !isNotification(kind) && !(kind == Kind.CALL && incoming)

    /** 1.4.8: landscape has TWO separate queues that never cross.
     *  NOTIFICATION group: notch + circles left/right of the notch,
     *  app notifications only. ISLAND group: side island + circles
     *  above/below it, every ongoing kind (active call, music,
     *  timer, flashlight, live...). An item appearing in one group
     *  must never push an item of the other group into its circles
     *  (Wafy: an active call turned into a circle beside the notch
     *  when a notification arrived). Ringing is its own priority
     *  surface (expanded/compact in the notch, no queue circles). */
    enum class LandscapeQueueGroup { NOTIFICATION, ISLAND, RINGING }

    fun landscapeQueueGroup(kind: Kind, incoming: Boolean): LandscapeQueueGroup = when {
        kind == Kind.CALL && incoming -> LandscapeQueueGroup.RINGING
        isNotification(kind) -> LandscapeQueueGroup.NOTIFICATION
        else -> LandscapeQueueGroup.ISLAND
    }

    /** May [candidate] sit in a left/right notch circle while
     *  [displayed] is in the notch? Notifications only. */
    fun inNotchQueue(candidateKind: Kind, incoming: Boolean): Boolean =
        landscapeQueueGroup(candidateKind, incoming) ==
            LandscapeQueueGroup.NOTIFICATION

    /** May [candidate] sit in an above/below island circle?
     *  Ongoing only, never a notification or a ringing call. */
    fun inIslandQueue(candidateKind: Kind, incoming: Boolean): Boolean =
        landscapeQueueGroup(candidateKind, incoming) ==
            LandscapeQueueGroup.ISLAND

    /** 1.4.29: while an ongoing item is expanded in the notch,
     *  the sidepill must not promote the next ongoing item into
     *  its place. That promotion rebound the sidepill to a
     *  different activity (video: music expanded in the notch
     *  while the sidepill stretched into a long hotspot pill
     *  with vertical text), then swapped back with a ghost on
     *  collapse — it looked like the sidepill itself was trying
     *  to morph-expand. The sidepill simply fades out for the
     *  duration and returns compact on collapse. Notifications
     *  expanded in the notch do NOT suppress it: ongoing and
     *  notification surfaces coexist (1.4.6). */
    fun sidepillSuppressedWhileExpanded(expandedKind: Kind?, incoming: Boolean): Boolean =
        expandedKind != null && inIslandQueue(expandedKind, incoming)

    /**
     * Auto-expand audit (1.4.61). What may open expanded by itself on
     * a peek, without a tap: ringing (always), and in portrait a
     * fresh message / important system (payment, timer done) /
     * plugin alert peek. GENERIC (priority 10) must NOT: the Pop-ups
     * setting promises "Pop open: new messages and calls", yet every
     * generic notification (and every changed re-post of one) used to
     * expand over navigation/media/timer. Generic now rests compact
     * or in the queue circle; tap still expands it. Landscape
     * notifications rest compact in the notch (ringing excepted).
     */
    fun autoExpandsOnPeek(kind: Kind, incoming: Boolean, landscape: Boolean): Boolean = when {
        kind == Kind.CALL && incoming -> true
        landscape -> false
        kind == Kind.GENERIC -> false
        else -> true
    }

    /**
     * Dismissing an expanded card used to auto-expand whatever was
     * next in the queue — including ongoing media/timer/navigation/
     * progress, which then sat expanded without any tap. Only a
     * queued notification may rise expanded; ongoing rises compact.
     */
    fun queueAdvanceAutoExpands(kind: Kind, incoming: Boolean): Boolean =
        isNotification(kind) && !(kind == Kind.CALL && incoming)
}
