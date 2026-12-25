package com.mahdiwafy.capsule.core

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Island = sidepill, one rotated pill (1.4.21, Wafy "oke, eksekusi").
 *
 * The island is the pill at the portrait punch hole; the sidepill is
 * that same pill rotated at the landscape side camera; the notch is
 * the separate landscape top-edge surface for app notifications only.
 * Island and sidepill therefore share ONE minimum/maximum length
 * (island width = sidepill length), ONE thickness (island compact
 * height from cutout + Height setting = sidepill width), ONE camera
 * margin, ONE end-padding rule and ONE ongoing queue-circle diameter
 * (= thickness). Only orientation and camera position differ; the
 * physical punch hole never changes. Pure Kotlin, unit-tested.
 */
object PillGeometryLogic {
    const val UNSET = Int.MIN_VALUE

    /** Snap to the 5dp slider step grid (the 208dp crash lesson). */
    fun snap5(dp: Int): Int = ((dp + 2) / 5) * 5

    /**
     * Resolve the shared island/sidepill bounds: snap to the 5dp
     * grid, clamp into the generous union ranges (minimum 70-240,
     * maximum 90-420; defaults 120/180), minimum <= maximum always
     * (a conflicting pair raises the maximum to the minimum).
     */
    fun resolveBounds(minDp: Int, maxDp: Int): Pair<Int, Int> {
        val min = snap5(minDp).coerceIn(
            Prefs.PILL_MIN_WIDTH_MIN_DP, Prefs.PILL_MIN_WIDTH_MAX_DP)
        val max = snap5(maxDp).coerceIn(
            Prefs.PILL_MAX_WIDTH_MIN_DP, Prefs.PILL_MAX_WIDTH_MAX_DP)
        return min to maxOf(max, min)
    }

    /**
     * Migration to the one shared pair (1.4.21): the island pair is
     * the reference when it was ever written; only when the island
     * keys are absent does a legacy sidepill pair (1.4.16-1.4.20)
     * carry over, so a sidepill-only customization is not lost.
     * Neither written = defaults 120/180. One bound absent falls
     * back to that bound's default. Legacy sidepill width/thickness
     * (side_pill_dp) is never read again: thickness is the island
     * compact height now.
     */
    fun migrateBounds(islandMinDp: Int, islandMaxDp: Int,
                      sideMinDp: Int, sideMaxDp: Int): Pair<Int, Int> {
        val islandSet = islandMinDp != UNSET || islandMaxDp != UNSET
        val sideSet = sideMinDp != UNSET || sideMaxDp != UNSET
        val min = when {
            islandMinDp != UNSET -> islandMinDp
            !islandSet && sideMinDp != UNSET -> sideMinDp
            else -> Prefs.PILL_MIN_WIDTH_DEFAULT_DP
        }
        val max = when {
            islandMaxDp != UNSET -> islandMaxDp
            !islandSet && sideMaxDp != UNSET -> sideMaxDp
            else -> Prefs.PILL_MAX_WIDTH_DEFAULT_DP
        }
        if (!islandSet && !sideSet)
            return Prefs.PILL_MIN_WIDTH_DEFAULT_DP to Prefs.PILL_MAX_WIDTH_DEFAULT_DP
        return resolveBounds(min, max)
    }

    /** Shared camera margin dp: content stays AT LEAST this far
     *  from the hole edge on island and sidepill alike (1.4.22:
     *  content is end-aligned, margin is the minimum, not the
     *  start offset). Stored under the
     *  legacy side_pill_camera_margin key (1.4.20) so the value the
     *  user already chose carries over; unset = default 8. */
    fun cameraMarginDp(storedDp: Int): Int =
        (if (storedDp == UNSET) Prefs.CAMERA_MARGIN_DEFAULT_DP else storedDp)
            .coerceIn(Prefs.CAMERA_MARGIN_MIN_DP, Prefs.CAMERA_MARGIN_MAX_DP)

    /** One end-padding rule: leftover length pads the rounded ends
     *  by this much on island and sidepill (was island 0.18x
     *  compactH vs sidepill fixed 5dp before 1.4.21). */
    fun endPadPx(thicknessPx: Int): Int = (thicknessPx * 0.18f).roundToInt()

    /** Ongoing queue-circle diameter = pill thickness, both ways.
     *  (Notch circles stay notch length - 2dp; notch is separate.) */
    fun circleDiameterPx(thicknessPx: Int): Int = thicknessPx

    /** Rotated geometry: island (length x thickness), sidepill is
     *  the same pair swapped. Returns (widthPx, heightPx). */
    fun rotatedSizePx(lengthPx: Int, thicknessPx: Int, landscape: Boolean): Pair<Int, Int> =
        if (landscape) thicknessPx to lengthPx else lengthPx to thicknessPx

    /** Natural length before min/max clamp: hole + both sides'
     *  camera margin + content + end padding, so an end-aligned
     *  content slot still keeps the margin minimum from the hole.
     *  Same formula drives island width and sidepill length; the
     *  pill lengthens inside min/max to honour the margin. */
    fun naturalLengthPx(camDPx: Int, marginPx: Int, contentEachPx: Int, endPadPx: Int): Int =
        camDPx + 2 * (marginPx + contentEachPx + endPadPx)

    /**
     * End-aligned content inset (1.4.22, Wafy Word analogy: rata
     * ujung, not rata tengah): leading content aligns to the
     * leading end, trailing to the trailing end, like left- and
     * right-aligned text on one line — the 1.4.20/1.4.21 layout
     * clustered both around the camera centre. The visual inset
     * from the rounded end is the end pad, UNLESS the slot (half
     * the pill length beyond the hole) is so short that end
     * alignment would break the camera-margin minimum: then the
     * end pad shrinks first (content shifts outward, never over
     * the hole), and only a slot shorter than margin + content
     * itself (max-length/screen cap winning) lets the distance
     * fall below the margin, inset 0, still no end overflow.
     * One formula for island slot and sidepill host alike.
     */
    fun endAlignedVisualInsetPx(endPadPx: Int, slotPx: Int,
                                marginPx: Int, contentExtentPx: Int): Int =
        minOf(endPadPx, maxOf(0, slotPx - marginPx - contentExtentPx))

    /** Visual distance from the hole edge to end-aligned content
     *  in a slot; >= margin whenever the slot can hold it. */
    fun holeDistancePx(slotPx: Int, visualInsetPx: Int, contentExtentPx: Int): Int =
        slotPx - visualInsetPx - contentExtentPx

    /** Content slot need scales with the one thickness (the old
     *  sidepill scaled by its own width / 42dp default). */
    fun contentEachPx(basePx: Int, thicknessPx: Int, referenceThicknessPx: Int): Int =
        (basePx * thicknessPx / max(1, referenceThicknessPx).toFloat()).roundToInt()
}
