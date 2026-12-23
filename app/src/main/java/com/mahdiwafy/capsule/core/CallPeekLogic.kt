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
 * must never be pushed aside). During an ACTIVE call, important
 * notifications (messages and short system events) peek briefly and the
 * island then returns to the call; generic notifications only join the
 * queue circle beside the call. Pure Kotlin so it is unit-tested.
 */
object CallPeekLogic {
    /**
     * Wafy (1.3.6): a RINGING call is still priority one, but once
     * answered it drops BELOW a message peek (85) — the message takes
     * the main spot and the active call becomes the queue circle/dot,
     * returning when the message finishes. 65 keeps it above media.
     */
    fun effectivePriority(kind: Kind, incoming: Boolean, base: Int): Int = when {
        kind == Kind.CALL && incoming -> 100
        kind == Kind.CALL -> 65
        else -> base
    }

    /** Important enough to peek over an active call. */
    fun isImportant(kind: Kind): Boolean = kind == Kind.MESSAGE || kind == Kind.SYSTEM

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
     * Ringing still excludes them; an active call keeps important ones
     * (poni in landscape, peek/queue in portrait); no call is unchanged.
     */
    fun showsInMain(kind: Kind, landscape: Boolean,
                    ringingCall: Boolean, activeCall: Boolean): Boolean = when {
        ringingCall && landscape -> kind == Kind.CALL
        ringingCall -> !isNotification(kind)
        activeCall && landscape -> isNotification(kind) && isImportant(kind)
        landscape -> isNotification(kind)
        else -> true
    }
}
