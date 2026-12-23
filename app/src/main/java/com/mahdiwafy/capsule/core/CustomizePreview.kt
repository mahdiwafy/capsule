package com.mahdiwafy.capsule.core

import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.max

/**
 * 1.4.5: the customization preview lives in the real island overlay at
 * the phone's actual punch hole, not as a drawing inside the settings
 * page (Wafy: the in-page preview differed from the real phone).
 *
 * [PageActivity] starts/stops it with the page lifecycle; the overlay
 * listens and renders a sample activity with the real geometry, live
 * following the control being adjusted ([focusKey] is the prefs key of
 * that control, exactly the decoy semantics of 1.4.4).
 */
object CustomizePreview {
    enum class Mode { PORTRAIT, LANDSCAPE, POPUP, FIT, IDLE, BEHAVIOUR }

    @Volatile var mode: Mode? = null
        private set
    @Volatile var focusKey: String? = null
        private set

    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    fun addListener(l: () -> Unit) { listeners += l }
    fun removeListener(l: () -> Unit) { listeners -= l }
    private fun notifyListeners() = listeners.forEach { it() }

    fun start(m: Mode) {
        if (mode != m) focusKey = null
        mode = m
        notifyListeners()
    }

    /** The control that just changed; the preview follows it live. */
    fun update(focus: String?) {
        focusKey = focus
        if (mode != null) notifyListeners()
    }

    fun stop() {
        if (mode == null && focusKey == null) return
        mode = null
        focusKey = null
        notifyListeners()
    }
}

/** Pure preview decisions, unit-tested without Android views. */
object CustomizePreviewLogic {
    enum class Form { COMPACT, EXPANDED, IDLE, PLAIN_IDLE, VOLUME, PANEL }

    /**
     * Which real island form a customization page previews.
     * [volumeStyle] is VolumeLogic.Style ordinal (0 system, 1 island,
     * 2 panel) and only matters on the Behaviour page.
     */
    fun form(mode: CustomizePreview.Mode, focusKey: String?, volumeStyle: Int): Form = when (mode) {
        CustomizePreview.Mode.PORTRAIT, CustomizePreview.Mode.LANDSCAPE -> Form.COMPACT
        CustomizePreview.Mode.POPUP -> Form.EXPANDED
        CustomizePreview.Mode.IDLE -> Form.IDLE
        CustomizePreview.Mode.FIT ->
            // Hole size / calibrate are about the resting island itself:
            // show that exact shape at the hole, not a compact pill.
            if (focusKey == Prefs.HOLE_ADJUST || focusKey == Prefs.CALIBRATE) Form.PLAIN_IDLE
            else Form.COMPACT
        CustomizePreview.Mode.BEHAVIOUR -> when (volumeStyle) {
            1 -> Form.VOLUME
            2 -> Form.PANEL
            else -> Form.COMPACT // system panel is transient; pill rests
        }
    }

    /**
     * Exact preview width while a width dimension is being dragged
     * (decoy semantics): Minimum width -> exactly that minimum (Auto ->
     * the automatic floor), Maximum width -> exactly that maximum,
     * Width % -> the base pill width it scales. Null = content-sized.
     * A tiny minimum still shows a visible sliver (28dp floor, as the
     * 1.4.4 decoy did) instead of vanishing into the camera hole.
     */
    fun exactWidthPx(
        focusKey: String?, userMinPx: Int, autoMinPx: Int, userMaxPx: Int,
        baseWidthPx: Int, minVisiblePx: Int,
    ): Int? = when (focusKey) {
        Prefs.PILL_MIN_WIDTH -> max(if (userMinPx > 0) userMinPx else autoMinPx, minVisiblePx)
        Prefs.PILL_MAX_WIDTH -> userMaxPx
        Prefs.WIDTH_SCALE -> baseWidthPx
        else -> null
    }

    /** Landscape poni exact width: same focus rules, inside the poni
     *  design floor/cap (the bounds the real poni obeys). */
    fun exactPoniWidthPx(
        focusKey: String?, poniFloorPx: Int, poniCapPx: Int,
    ): Int? = when (focusKey) {
        Prefs.PILL_MIN_WIDTH -> poniFloorPx
        Prefs.PILL_MAX_WIDTH -> poniCapPx
        else -> null
    }

    /** A ringing call always wins over the preview; a real peek that
     *  already took the island keeps it until it collapses. */
    fun previewYields(ringingCall: Boolean, suspendedForRealPeek: Boolean): Boolean =
        ringingCall || suspendedForRealPeek
}
