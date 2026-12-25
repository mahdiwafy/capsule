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
     * [volumeStyle] is the style itself, never its ordinal: 1.4.8
     * bug — this used to read the ordinal as 0 system / 1 island /
     * 2 panel while the enum is PANEL(0) / DYNAMIC_ISLAND(1) /
     * SYSTEM(2), so choosing Panel previewed System and choosing
     * System previewed the Panel. The stored value was always the
     * enum ordinal and shake behaviour was correct, so no stored
     * value migration is needed; only this interpretation was wrong.
     */
    fun form(mode: CustomizePreview.Mode, focusKey: String?,
             volumeStyle: VolumeLogic.Style): Form = when (mode) {
        CustomizePreview.Mode.PORTRAIT, CustomizePreview.Mode.LANDSCAPE -> Form.COMPACT
        CustomizePreview.Mode.POPUP -> Form.EXPANDED
        CustomizePreview.Mode.IDLE -> Form.IDLE
        CustomizePreview.Mode.FIT ->
            // Hole size / calibrate are about the resting island itself:
            // show that exact shape at the hole, not a compact pill.
            if (focusKey == Prefs.HOLE_ADJUST || focusKey == Prefs.CALIBRATE) Form.PLAIN_IDLE
            else Form.COMPACT
        CustomizePreview.Mode.BEHAVIOUR -> when (volumeStyle) {
            VolumeLogic.Style.DYNAMIC_ISLAND -> Form.VOLUME
            VolumeLogic.Style.PANEL -> Form.PANEL
            VolumeLogic.Style.SYSTEM -> Form.COMPACT // system panel is transient; pill rests
        }
    }

    /**
     * Exact preview width while a width dimension is being dragged
     * (decoy semantics): Minimum width -> exactly that minimum,
     * Maximum width -> exactly that maximum. Null = content-sized.
     * (1.4.6: no Width % slider anymore; minimum is at least 100dp,
     * so no tiny-sliver floor is needed either.)
     */
    fun exactWidthPx(focusKey: String?, userMinPx: Int, userMaxPx: Int,
                     notchMinPx: Int = userMinPx, notchMaxPx: Int = userMaxPx): Int? = when (focusKey) {
        Prefs.PILL_MIN_WIDTH -> userMinPx
        Prefs.PILL_MAX_WIDTH -> userMaxPx
        // 1.4.15: landscape notch min/max preview exactly, like portrait.
        Prefs.NOTCH_MIN_WIDTH -> notchMinPx
        Prefs.NOTCH_MAX_WIDTH -> notchMaxPx
        else -> null
    }

    /**
     * Exact side-pill preview length while a side-pill length
     * slider is being dragged (1.4.16, same decoy semantics as
     * [exactWidthPx]): Minimum length -> exactly that minimum,
     * Maximum length -> exactly that maximum. Null =
     * content-sized. The overlay still applies the
     * screen/queue-circle cap on top.
     */
    fun exactSideLengthPx(focusKey: String?, sideMinPx: Int, sideMaxPx: Int): Int? =
        // 1.4.21: sidepill length sliders write the shared island
        // min/max keys, so the same focus keys preview both.
        when (focusKey) {
            Prefs.PILL_MIN_WIDTH -> sideMinPx
            Prefs.PILL_MAX_WIDTH -> sideMaxPx
            else -> null
        }

    /** 1.4.8 crash fix: leaving the Landscape page resets the
     *  orientation, but a pause caused by the rotation itself
     *  (configuration change) must NOT reset it — that flipped the
     *  phone back to portrait, onResume forced landscape again, and
     *  the activity recreated in a loop until it crashed. */
    fun resetOrientationOnPause(isChangingConfigurations: Boolean): Boolean =
        !isChangingConfigurations

    /** A ringing call always wins over the preview; a real peek that
     *  already took the island keeps it until it collapses. */
    fun previewYields(ringingCall: Boolean, suspendedForRealPeek: Boolean): Boolean =
        ringingCall || suspendedForRealPeek
}
