package com.mahdiwafy.capsule.core

/**
 * Blank-black island watchdog decision (Wafy 2026-12-30 15:11,
 * 1.4.61): sometimes the island is an empty black pill; expanding
 * it or leaving it until a content update suddenly fixes it. That
 * signature points at a settled host left invisible / alpha 0 /
 * childless by an interrupted fade, with the render sig unchanged
 * so every later refresh early-returns and never rebinds. Expand
 * changes the sig; a periodic content update changes the sig.
 *
 * Repair only when an activity should be showing, no morph/fade
 * spring is actually running (never fight a live animation), and
 * the settled host is not visibly populated. Attempts are capped
 * per shown item so a genuinely empty bind cannot loop forever.
 */
object BlankRenderLogic {
    const val MAX_ATTEMPTS = 2
    const val CHECK_DELAY_MS = 700L

    fun needsRepair(
        activityPresent: Boolean,
        showing: Boolean,
        hostVisible: Boolean,
        hostAlpha: Float,
        childCount: Int,
        artworkRecycled: Boolean,
        animationRunning: Boolean,
    ): Boolean {
        if (!activityPresent || !showing || animationRunning) return false
        return !hostVisible || hostAlpha < 0.99f || childCount <= 0 || artworkRecycled
    }

    fun mayRepair(attemptsForItem: Int): Boolean = attemptsForItem < MAX_ATTEMPTS
}
