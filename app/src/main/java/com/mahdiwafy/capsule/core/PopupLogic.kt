package com.mahdiwafy.capsule.core

/** Pure decisions for swipe-down-on-expanded -> Samsung pop-up view (1.4.59). */
object PopupLogic {
    const val WINDOWING_MODE_FREEFORM = 5
    // ActivityOptions bundle keys (AOSP); writing them directly avoids the
    // hidden setLaunchWindowingMode API, the system parses the bundle itself.
    const val KEY_WINDOWING_MODE = "android.activity.windowingMode"
    const val KEY_LAUNCH_BOUNDS = "android.activity.launchBounds"

    /**
     * 1.4.60 (Wafy 14:49: "pop-up view dibatasi, panggilan buat apa"):
     * swipe-down pop-up ONLY for message/chat notifications. Calls,
     * system, media, progress, live, navigation, timer, generic/social
     * non-message and ongoing never trigger it.
     */
    fun isPopupKind(kind: Kind): Boolean = kind == Kind.MESSAGE

    /**
     * Swipe down on an expanded activity card opens its app pop-up.
     * 1.4.60 (Wafy: only 1 of several tries worked): 48dp + strict 1.2x
     * dominance was too far — a natural pull-down on a short card exits
     * the touch window / ends before 48dp, and diagonal pulls failed the
     * ratio. Now 28dp with dy merely beating |dx|*0.75, plus a release
     * fling path (isPopupFling) for short fast pulls.
     */
    fun isPopupSwipe(dx: Float, dy: Float, thresholdPx: Float): Boolean =
        dy > thresholdPx && dy > kotlin.math.abs(dx) * 0.75f

    /** Short fast pull released before the distance threshold. */
    fun isPopupFling(dx: Float, dy: Float, velYPxPerSec: Float, minDyPx: Float): Boolean =
        dy > minDyPx && dy > kotlin.math.abs(dx) * 0.75f && velYPxPerSec > 900f

    /**
     * Pop-up bounds: 94% x 72% of the display, centred. 1.4.59's 85%x70%
     * rendered small on One UI (Wafy) — Samsung also shrinks/clamps
     * freeform bounds that exceed its pop-up limits, so stay just inside
     * the display edges instead of asking for near-fullscreen.
     */
    fun bounds(screenW: Int, screenH: Int): IntArray {
        val w = (screenW * 0.94f).toInt().coerceAtLeast(1)
        val h = (screenH * 0.72f).toInt().coerceAtLeast(1)
        val left = (screenW - w) / 2
        val top = (screenH - h) / 2
        return intArrayOf(left, top, left + w, top + h)
    }
}
