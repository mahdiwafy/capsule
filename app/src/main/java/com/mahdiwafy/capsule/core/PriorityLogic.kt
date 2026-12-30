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
}
