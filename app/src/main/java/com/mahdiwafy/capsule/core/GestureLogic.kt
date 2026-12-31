package com.mahdiwafy.capsule.core

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sign

/**
 * Pure gesture decisions (1.4.63, Wafy 2026-12-31): ONE clear gesture
 * everywhere — swipe UP (toward the anchored edge: up on island/notch,
 * outward to the camera edge on the rotated sidepill, exactly like the
 * landscape volume hide). Sideways (along the pill on the sidepill)
 * ONLY switches queue position; it never clears, collapses or declines.
 * Exceptions that are not "clear": a ringing call swipe-up SILENCES it
 * (never rejects), an active call / panel swipe-up only collapses
 * (a live call cannot be cleared by hand), volume keeps its own
 * hide/expand swipe, swipe-down on an expanded message keeps pop-up.
 */
object GestureLogic {
    enum class UpAction { CLEAR, SILENCE_CALL, COLLAPSE, NONE }

    /** What swipe-up does to the shown activity. */
    fun upAction(kind: Kind?, incoming: Boolean, silenced: Boolean, isPanel: Boolean): UpAction = when {
        isPanel || kind == null -> UpAction.COLLAPSE
        kind == Kind.CALL && incoming && !silenced -> UpAction.SILENCE_CALL
        kind == Kind.CALL -> UpAction.COLLAPSE // silenced ringing shrinks; active call never cleared
        else -> UpAction.CLEAR
    }

    /** Upward clear/silence travel: mostly vertical, clears tap jitter. */
    fun isUpSwipe(dx: Float, dy: Float, thresholdPx: Float): Boolean =
        dy < -thresholdPx && abs(dy) > abs(dx) * 0.8f

    /** Sideways queue switch travel: mostly horizontal. */
    fun isSideSwipe(dx: Float, dy: Float, thresholdPx: Float): Boolean =
        abs(dx) > thresholdPx && abs(dx) > abs(dy) * 1.2f

    /** Sidepill rotated axes: along-pill = queue, outward (to the
     *  camera edge) = the rotated "up" = clear/silence, inward = expand. */
    fun isSideQueueSwipe(dx: Float, dy: Float, thresholdPx: Float): Boolean =
        abs(dy) > thresholdPx && abs(dy) > abs(dx) * 1.2f

    fun isSideOutwardSwipe(dx: Float, dy: Float, camSideLeft: Boolean, thresholdPx: Float): Boolean {
        val outward = if (camSideLeft) -dx else dx
        return outward > thresholdPx && abs(dx) > abs(dy)
    }

    fun isSideInwardSwipe(dx: Float, dy: Float, camSideLeft: Boolean, thresholdPx: Float): Boolean {
        val inward = if (camSideLeft) dx else -dx
        return inward > thresholdPx && abs(dx) > abs(dy)
    }

    /**
     * Finger-follow offset with rubber-band resistance: near 1:1 for
     * the first pixels (the pill feels grabbed), easing into [maxPx]
     * so a long drag never tears the pill off its anchor. Monotonic,
     * odd-symmetric, derivative 1 at 0, bounded by maxPx.
     */
    fun dragOffset(deltaPx: Float, maxPx: Float): Float {
        if (maxPx <= 0f) return 0f
        val a = abs(deltaPx)
        return sign(deltaPx) * maxPx * (1f - exp(-a / maxPx))
    }

    /** Drag-settle spring: soft bounce, one small overshoot, no jiggle.
     *  Response/damping shared by island, notch and sidepill. */
    const val SETTLE_RESPONSE = 0.42f
    const val SETTLE_DAMPING = 0.72f
}
