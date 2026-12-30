package com.mahdiwafy.capsule.core

/**
 * The one priority ladder (Wafy 2026-12-30 15:01, 1.4.61):
 * ringing > message > important system (payment / timer done) >
 * navigation > charging > timer > media > live > progress > volume >
 * active call > tool > note > generic > persistent.
 *
 * Charging used to ride inside SYSTEM (90), so plugging in stole the
 * island from navigation; it is now its own rung below navigation
 * while payment/timer-done stay at SYSTEM above navigation. Volume
 * used to be a bare transient with no rung at all: it now sits
 * explicitly between progress and the active call, so it may cover
 * an active call but must never steal the island from a ringing
 * call or a fresh message peek. Pure Kotlin so it is unit-tested.
 */
object PriorityLogic {
    const val RINGING = 100
    const val MESSAGE = 95
    const val SYSTEM_IMPORTANT = 90 // payment, timer done (not charging)
    const val NAVIGATION = 80
    const val CHARGING = 75
    const val TIMER = 70
    const val MEDIA = 60
    const val LIVE = 55
    const val PROGRESS = 50
    const val VOLUME = 48
    const val ACTIVE_CALL = 45
    const val TOOL = 25
    const val NOTE = 20
    const val GENERIC = 10
    const val PERSISTENT = 5

    /** A message peek still inside its fresh preview window. */
    fun isFreshMessageShowing(
        kind: Kind, peek: Boolean, showing: Boolean,
        updatedAt: Long, peekMs: Long, now: Long,
    ): Boolean = kind == Kind.MESSAGE && peek && showing && peekMs > 0 &&
        now - updatedAt in 0 until peekMs

    /**
     * Volume (48) may open over an active call (45) and everything
     * below it, but never steals from ringing (100) or a fresh
     * message (95). The flick is consumed, not bounced to the
     * system volume panel, which would steal the screen anyway.
     */
    fun volumeMayShow(ringingCall: Boolean, freshMessageShowing: Boolean): Boolean =
        !ringingCall && !freshMessageShowing

    /**
     * Reverse direction: a fresh peek that outranks volume (message,
     * payment/timer-done) replaces an open volume/tools panel
     * instead of being dropped behind it.
     */
    fun peekReplacesVolumePanel(kind: Kind, incoming: Boolean, priority: Int): Boolean =
        CallPeekLogic.effectivePriority(kind, incoming, priority) > VOLUME

    /**
     * 1.4.62 (Wafy 15:24): a fresh peek takes the island from whatever
     * expanded card sits BELOW it in the ladder — above all an active
     * call (45), but also expanded media/navigation/timer, which used
     * to swallow a message peek whole (the old guard only replaced an
     * expanded call/panel/notification, so a message arriving while
     * anything else was expanded never got its peek). A card the user
     * is holding/opened themselves (notification hold / finger down)
     * and a ringing call are never replaced. Panels ride at VOLUME.
     */
    fun peekMayReplaceExpanded(
        kind: Kind, incoming: Boolean, priority: Int,
        expandedKind: Kind?, expandedIncoming: Boolean, expandedPriority: Int,
        expandedIsPanel: Boolean, userHeld: Boolean, touchHeld: Boolean,
    ): Boolean {
        if (userHeld || touchHeld) return false
        if (expandedKind == Kind.CALL && expandedIncoming) return false
        val expandedEff = if (expandedIsPanel) VOLUME
            else if (expandedKind == null) Int.MIN_VALUE
            else CallPeekLogic.effectivePriority(expandedKind, expandedIncoming, expandedPriority)
        return CallPeekLogic.effectivePriority(kind, incoming, priority) > expandedEff
    }

    /**
     * 1.4.62: is the island busy for volume? An expanded card
     * (notification / message / call / any ongoing / inbox / stack)
     * is busy — the flick is swallowed, never the system panel, and
     * the expanded card is never replaced by the volume bar. Compact
     * ongoing (incl. an active call, yesterday's decision) is not
     * busy. Landscape keeps its two surfaces: a notification expanded
     * in the notch does not block sidepill volume, but an ongoing
     * card expanded in the notch suppresses the sidepill, so volume
     * there would fight it — busy. The volume/tools panel itself is
     * never busy (flick extends it).
     */
    fun volumeBusy(
        expandedKind: Kind?, expandedIncoming: Boolean,
        expandedIsVolumeOrTools: Boolean, expandedIsOtherPanel: Boolean,
        landscape: Boolean,
    ): Boolean {
        if (expandedIsVolumeOrTools) return false
        if (expandedIsOtherPanel) return true
        val kind = expandedKind ?: return false
        if (kind == Kind.CALL && expandedIncoming) return true
        if (landscape && CallPeekLogic.isNotification(kind)) return false
        return true
    }
}
