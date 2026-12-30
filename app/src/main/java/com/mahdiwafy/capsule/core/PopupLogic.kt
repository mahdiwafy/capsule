package com.mahdiwafy.capsule.core

/** Pure decisions for swipe-down-on-expanded -> Samsung pop-up view (1.4.59). */
object PopupLogic {
    const val WINDOWING_MODE_FREEFORM = 5
    // ActivityOptions bundle keys (AOSP); writing them directly avoids the
    // hidden setLaunchWindowingMode API, the system parses the bundle itself.
    const val KEY_WINDOWING_MODE = "android.activity.windowingMode"
    const val KEY_LAUNCH_BOUNDS = "android.activity.launchBounds"

    /** Swipe down on an expanded activity card opens its app pop-up. */
    fun isPopupSwipe(dx: Float, dy: Float, thresholdPx: Float): Boolean =
        dy > thresholdPx && dy > kotlin.math.abs(dx) * 1.2f

    /** Pop-up bounds: 85% x 70% of the display, centred, slightly below top. */
    fun bounds(screenW: Int, screenH: Int): IntArray {
        val w = (screenW * 0.85f).toInt().coerceAtLeast(1)
        val h = (screenH * 0.70f).toInt().coerceAtLeast(1)
        val left = (screenW - w) / 2
        val top = ((screenH - h) * 0.35f).toInt()
        return intArrayOf(left, top, left + w, top + h)
    }
}
