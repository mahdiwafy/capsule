package com.mahdiwafy.capsule.core

import android.media.AudioManager
import kotlin.math.roundToInt

/**
 * Pure volume mapping for the flick volume slider, unit-tested.
 * The slider works in stream steps (0..max) so every haptic tick is one
 * real volume step; percent is display only.
 */
object VolumeLogic {
    // Island volume geometry (1.4.32): ONE set of numbers for the
    // portrait island and the landscape sidepill — landscape is
    // this exact card rotated, never its own design. Wafy
    // 2026-12-26: portrait looks good, just extend it downward a
    // little, and make the bar fatter. So the track went 6 -> 10dp
    // and each slider row/column 32 -> 36dp; the card grows by
    // that 4dp per slider (8dp in a call) downward in portrait
    // and inward in landscape. Length and radius unchanged.
    const val LENGTH_DP = 264
    const val ROW_DP = 36
    const val TRACK_DP = 10
    const val RADIUS_DP = 30
    const val BOTTOM_PAD_DP = 6
    // Inside one slider, from the leading end: icon centre,
    // track start; from the trailing end: track end inset,
    // percent edge inset. Portrait left->right; landscape
    // leading end is the bottom (camera-left) or top
    // (camera-right). Before 1.4.32 the vertical slider had its
    // own compressed 14/30/30/14 insets, so its track was
    // 204dp long against portrait's 170dp and icon/percent were
    // crammed into the ends — the "not identical" look.
    const val ICON_CENTER_DP = 22
    const val TRACK_START_DP = 40
    const val TRACK_END_INSET_DP = 54
    const val PERCENT_EDGE_INSET_DP = 14
    /** Card thickness: camera strip + slider row(s) + pad. */
    fun thicknessDp(camStripDp: Int, callActive: Boolean): Int =
        camStripDp + ROW_DP * (if (callActive) 2 else 1) + BOTTOM_PAD_DP
    /** Drawn track length, identical both orientations. */
    fun trackLengthDp(): Int = LENGTH_DP - TRACK_START_DP - TRACK_END_INSET_DP

    /**
     * Volume slider style, stored as its ordinal under
     * [Prefs.VOLUME_SLIDER_STYLE]: the tools panel with the vertical
     * pill on its right side (default since 1.3.1; ordinal 0 was the
     * standalone vertical pill in 1.3.0, so that choice becomes the
     * panel), the Dynamic Island slider (follows the island's
     * orientation: horizontal portrait, vertical landscape), or
     * Android's own volume panel. Settings labels exactly:
     * System / Dynamic Island / Panel.
     */
    enum class Style { PANEL, DYNAMIC_ISLAND, SYSTEM }

    /**
     * Resolve the stored style. [stored] is the 1.3.0+ value (null when
     * absent — fresh install or a backup from before 1.3.0); [legacy] is
     * the 1.2.0 two-way value (0 = island slider, 1 = system panel), so an
     * old "System slider" choice survives the upgrade and an old island
     * choice becomes the new default, the panel.
     */
    fun style(stored: Int?, legacy: Int): Style = when {
        stored != null -> Style.entries.getOrElse(stored) { Style.PANEL }
        legacy == 1 -> Style.SYSTEM
        else -> Style.PANEL
    }

    /**
     * Finger position inside the drawn pill -> volume fraction. Vertical:
     * top is full, bottom is silent. Horizontal: left is silent, right is
     * full. Positions outside the pill (the generous touch margin) clamp,
     * so sliding past an end still lands on 0 / 100 percent.
     */
    fun touchFraction(vertical: Boolean, x: Float, y: Float, width: Float, height: Float): Float =
        if (vertical) {
            if (height <= 0f) 0f else (1f - y / height).coerceIn(0f, 1f)
        } else {
            if (width <= 0f) 0f else (x / width).coerceIn(0f, 1f)
        }

    /** Which stream the flick controls: the call stream during a call, else media. */
    fun chooseStream(audioMode: Int): Int = when (audioMode) {
        AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION ->
            AudioManager.STREAM_VOICE_CALL
        else -> AudioManager.STREAM_MUSIC
    }

    fun isCallStream(stream: Int) = stream == AudioManager.STREAM_VOICE_CALL

    /** What a flick does (1.4.8 landscape volume jiggle): the shake
     *  detector cooldown is 1.5s but the volume pill stays 4s, and
     *  the tail of the same shake (or a second flick while adjusting)
     *  used to TOGGLE the pill closed, the next flick reopened it —
     *  the landscape side pill morphing in/out repeatedly, i.e. the
     *  jiggle Wafy still saw after 1.4.7 (that fix was the ongoing
     *  island path; this toggle path was untouched). A flick while
     *  the volume form is already open now only extends its timer;
     *  it closes by timeout, swipe, or tap outside. */
    enum class FlickAction { OPEN, EXTEND, SYSTEM }
    fun flickAction(style: Style, volumeOpen: Boolean, panelOpen: Boolean): FlickAction = when {
        style == Style.SYSTEM -> FlickAction.SYSTEM
        style == Style.DYNAMIC_ISLAND && volumeOpen -> FlickAction.EXTEND
        style == Style.PANEL && panelOpen -> FlickAction.EXTEND
        else -> FlickAction.OPEN
    }

    /** Sliders shown (1.3.4): media always, plus a second in-call
     *  slider only while a call is active — one slider silently
     *  switching stream meant the other volume was unreachable.
     *  Speaker icon = media, phone icon = in-call. */
    fun streamsFor(callActive: Boolean): List<Int> =
        if (callActive) listOf(AudioManager.STREAM_MUSIC, AudioManager.STREAM_VOICE_CALL)
        else listOf(AudioManager.STREAM_MUSIC)

    fun clampLevel(level: Int, max: Int) = level.coerceIn(0, max.coerceAtLeast(0))

    fun levelToFraction(level: Int, max: Int): Float =
        if (max <= 0) 0f else clampLevel(level, max).toFloat() / max

    fun fractionToLevel(fraction: Float, max: Int): Int =
        if (max <= 0) 0 else (fraction.coerceIn(0f, 1f) * max).roundToInt()

    /**
     * Relative sliding (1.3.2): the level follows the finger's DELTA from
     * where the drag started, never the finger's absolute position. Start
     * at 70%, touch at the 100% spot and slide to the 60% spot: the delta
     * is -40 points, so the level lands at 30%, not 60%. A plain tap
     * (zero delta) changes nothing. [dx]/[dy] are finger travel in px,
     * [width]/[height] the drawn pill's travel length in px, so sliding
     * the full pill length is a full 0..max sweep. Clamped to 0..max.
     */
    fun relativeLevel(startLevel: Int, max: Int, vertical: Boolean,
                      dx: Float, dy: Float, width: Float, height: Float,
                      verticalLeadingAtBottom: Boolean = true): Int {
        if (max <= 0) return 0
        // Drag toward the trailing end raises the level, like
        // portrait drag right: up when leading is at the bottom
        // (camera-left), down when leading is at the top
        // (camera-right) — the rotated portrait slider (1.4.31).
        val delta = if (vertical) {
            if (height <= 0f) 0f
            else (if (verticalLeadingAtBottom) -dy else dy) / height
        } else {
            if (width <= 0f) 0f else dx / width
        }
        return clampLevel((startLevel + delta * max).roundToInt(), max)
    }

    /** Same relative mapping in percent (display/test convenience). */
    fun relativePercent(startPercent: Int, deltaPercent: Float): Int =
        (startPercent + deltaPercent).roundToInt().coerceIn(0, 100)

    fun percent(level: Int, max: Int): Int =
        if (max <= 0) 0 else (levelToFraction(level, max) * 100).roundToInt()
}
