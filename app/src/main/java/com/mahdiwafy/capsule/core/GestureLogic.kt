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
     * Initial drag slope (1.4.65: 0.26; 1.4.66, Wafy 2026-12-31
     * 11:30: still too offside, especially downward): the pill moves
     * only ~12% of the finger at first touch, never near 1:1.
     */
    const val DRAG_INITIAL_SLOPE = 0.12f

    // 1.4.66 follow caps (dp), asymmetric per surface/direction.
    // Flush edges get NO outward follow: the notch is glued to the
    // top edge (translationY must never go negative — Wafy saw it
    // bug upward) and the sidepill to the camera edge.
    const val ISLAND_CAP_SIDE_DP = 10
    const val ISLAND_CAP_DOWN_DP = 9
    const val ISLAND_CAP_UP_DP = 8
    const val NOTCH_CAP_SIDE_DP = 8
    const val NOTCH_CAP_DOWN_DP = 8
    const val SIDE_CAP_ALONG_DP = 10
    const val SIDE_CAP_INWARD_DP = 9

    /**
     * Finger-follow offset with STRONG progressive resistance:
     * derivative [DRAG_INITIAL_SLOPE] at 0 and falling exponentially
     * as the finger travels farther (heavier the farther it is
     * dragged), bounded by [maxPx] so a long drag never tears the
     * pill off its anchor. Monotonic, odd-symmetric. Gesture
     * thresholds still read raw finger travel, so clear / silence /
     * queue / pop-up / volume distances are unchanged — only the
     * visual follow shrinks. Same one exp() per axis as 1.4.63, so
     * per-MOVE cost is unchanged by the curve itself.
     */
    fun dragOffset(deltaPx: Float, maxPx: Float): Float {
        if (maxPx <= 0f) return 0f
        val a = abs(deltaPx)
        return sign(deltaPx) * maxPx * (1f - exp(-DRAG_INITIAL_SLOPE * a / maxPx))
    }

    /** Asymmetric follow: [capPosPx] bounds positive travel,
     *  [capNegPx] negative; a 0 cap pins that direction (flush edge). */
    fun dragOffsetAsym(deltaPx: Float, capPosPx: Float, capNegPx: Float): Float =
        dragOffset(deltaPx, if (deltaPx >= 0f) capPosPx else capNegPx)

    /** Notch clamp (1.4.66): never above the flush top edge, in
     *  follow AND settle overshoot alike. */
    fun clampNotchY(oy: Float): Float = maxOf(0f, oy)

    /** Sidepill clamp (1.4.66): never outward past the camera edge
     *  (left edge: ox >= 0; right edge: ox <= 0), settle included. */
    fun clampSideX(ox: Float, camSideLeft: Boolean): Float =
        if (camSideLeft) maxOf(0f, ox) else minOf(0f, ox)

    /** Drag-settle spring: soft bounce, one small overshoot, no jiggle.
     *  Response/damping shared by island, notch and sidepill. */
    const val SETTLE_RESPONSE = 0.42f
    const val SETTLE_DAMPING = 0.72f
}
