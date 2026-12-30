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

    /**
     * 1.4.62: an expanded card whose content child settled far
     * narrower than its locked host is the "ppppp" blank card
     * (wrap_content root collapsed the weight-1 text column to one
     * character). Settled + child < 80% of host width = repair by
     * rebind. Volume card is exempt (its box is intentionally
     * narrower than the expanded width); caller passes only the
     * activity-card host.
     */
    fun contentTooNarrow(hostWidth: Int, childWidth: Int, animationRunning: Boolean): Boolean =
        !animationRunning && hostWidth > 0 && childWidth in 1 until (hostWidth * 4 / 5)

    /**
     * 1.4.62: settled content still carrying a morph transform is
     * the other half of the blank card — the FLIP shared elements
     * (leading icon, title) stuck at their compact rect (green icon
     * sliver at the camera, title off-card) while the untagged body
     * and Open button render normally, so the card reads blank.
     * Any non-identity translation/scale with no animation running
     * repairs by finishing the fade (which resets every transform).
     */
    fun transformStuck(
        translationX: Float, translationY: Float,
        scaleX: Float, scaleY: Float, animationRunning: Boolean,
    ): Boolean = !animationRunning &&
        (kotlin.math.abs(translationX) > 1f || kotlin.math.abs(translationY) > 1f ||
            kotlin.math.abs(scaleX - 1f) > 0.01f || kotlin.math.abs(scaleY - 1f) > 0.01f)
}
