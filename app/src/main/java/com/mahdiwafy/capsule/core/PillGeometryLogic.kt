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
 * margin, ONE end margin and ONE ongoing queue-circle diameter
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

    /** Shared end margin dp (1.4.25, Wafy: ONE slider, both ends
     *  symmetric, island and sidepill alike): visual ink distance
     *  from the rounded end to leading and trailing content.
     *  Replaces the fixed 0.18x thickness end margin; unset =
     *  default 6dp (0.18 x the typical ~34dp thickness), restored
     *  values clamp into the generous 0-40dp slider range (step
     *  1dp, so clamping is also the snap). */
    fun endMarginDp(storedDp: Int): Int =
        (if (storedDp == UNSET) Prefs.END_MARGIN_DEFAULT_DP else storedDp)
            .coerceIn(Prefs.END_MARGIN_MIN_DP, Prefs.END_MARGIN_MAX_DP)

    /**
     * Layout inset that puts the content INK at [effectiveMarginPx]
     * from the pill end (1.4.25 visual audit): content boxes carry
     * their own ink inset — a tinted leading icon's glyph sits
     * ~0.2x its box inside the box (view padding size/10 plus the
     * vector glyph's viewport inset, ~5dp at the usual 25dp box),
     * trailing text ink sits its right side bearing inside the
     * advance width — so equal layout insets gave a leading visual
     * margin ~5dp larger than trailing (Wafy: trailing mepet
     * ujung). Subtracting each side's measured ink inset makes
     * the ink margins identical; the result may go negative when
     * the margin is smaller than the ink inset (content box then
     * extends past the pill end, ink still inside, clipped only
     * by the pill shape like any content).
     */
    fun inkCompensatedInsetPx(effectiveMarginPx: Int, inkInsetPx: Int): Int =
        effectiveMarginPx - inkInsetPx

    /** Visual ink margin a layout inset actually produces. */
    fun visualInkMarginPx(layoutInsetPx: Int, inkInsetPx: Int): Int =
        layoutInsetPx + inkInsetPx

    /** Ongoing queue-circle diameter = pill thickness, both ways.
     *  (Notch circles stay notch length - 2dp; notch is separate.) */
    fun circleDiameterPx(thicknessPx: Int): Int = thicknessPx

    /** ONE gap between pill end and ongoing queue circle, island
     *  and sidepill alike (portrait was 6dp, sidepill 8dp). */
    const val QUEUE_CIRCLE_GAP_DP = 6

    /** Cross-axis start of the queue circle: centred on the PILL's
     *  axis, never on the camera axis (1.4.26, Wafy: "bukan side
     *  pill-nya tapi circle-nya"). The sidepill window X is clamped
     *  6dp off the screen edge, so near the side camera its axis
     *  sits inward of the hole centre; the old circle derived its X
     *  from the hole centre with only a 0 clamp, leaving its axis
     *  up to the full 6dp edge margin off the sidepill axis (both
     *  landscape directions). Portrait island/circle share this
     *  formula on the vertical axis. Diameter = thickness, so the
     *  circle start equals the pill cross-axis start exactly.
     *  1.4.56: with the sidepill edge clamp removed, pill axis
     *  = hole axis = circle axis, all three coincident. */
    fun queueCircleCrossAxisPx(pillCrossStartPx: Int, thicknessPx: Int,
                               circleDiameterPx: Int): Int =
        pillCrossStartPx + (thicknessPx - circleDiameterPx) / 2

    /** Sidepill queue-circle window X, derived from the SAME
     *  pill X setSideWindow uses (margin 0 since 1.4.56, pill
     *  centred on the hole) — circle axis = pill axis = hole. */
    fun sideQueueCircleXPx(camCenterXPx: Int, thicknessPx: Int,
                           screenWPx: Int, edgeMarginPx: Int): Int =
        queueCircleCrossAxisPx(
            PillOrientationLogic.sidePillXPx(
                camCenterXPx, thicknessPx, screenWPx, edgeMarginPx),
            thicknessPx, circleDiameterPx(thicknessPx))

    /** Volume size (1.4.31, Wafy: landscape volume must be the
     *  portrait volume rotated, exactly — no landscape design of
     *  its own). Portrait volume card is length x thickness
     *  (264dp x camera-strip + slider row(s)); landscape swaps
     *  the pair. Before, landscape had its own 54x196dp (102dp
     *  in a call): much thicker than the compact sidepill and
     *  far shorter than portrait, so it appeared as a separate
     *  big pill instead of growing out of the sidepill. */
    fun volumeSizePx(portraitLengthPx: Int, portraitThicknessPx: Int,
                     landscape: Boolean): Pair<Int, Int> =
        rotatedSizePx(portraitLengthPx, portraitThicknessPx, landscape)

    /** Rotated geometry: island (length x thickness), sidepill is
     *  the same pair swapped. Returns (widthPx, heightPx). */
    fun rotatedSizePx(lengthPx: Int, thicknessPx: Int, landscape: Boolean): Pair<Int, Int> =
        if (landscape) thicknessPx to lengthPx else lengthPx to thicknessPx

    /** Natural length before min/max clamp: hole + both sides'
     *  camera margin + content + end marginding, so an end-aligned
     *  content slot still keeps the margin minimum from the hole.
     *  Same formula drives island width and sidepill length; the
     *  pill lengthens inside min/max to honour the margin. */
    fun naturalLengthPx(camDPx: Int, marginPx: Int, contentEachPx: Int, endMarginPx: Int): Int =
        camDPx + 2 * (marginPx + contentEachPx + endMarginPx)

    /**
     * End-aligned content inset (1.4.22, Wafy Word analogy: rata
     * ujung, not rata tengah): leading content aligns to the
     * leading end, trailing to the trailing end, like left- and
     * right-aligned text on one line — the 1.4.20/1.4.21 layout
     * clustered both around the camera centre. The visual inset
     * from the rounded end is the end margin, UNLESS the slot (half
     * the pill length beyond the hole) is so short that end
     * alignment would break the camera-margin minimum: then the
     * end margin shrinks first (content shifts outward, never over
     * the hole), and only a slot shorter than margin + content
     * itself (max-length/screen cap winning) lets the distance
     * fall below the margin, inset 0, still no end overflow.
     * One formula for island slot and sidepill host alike.
     */
    fun endAlignedVisualInsetPx(endMarginPx: Int, slotPx: Int,
                                marginPx: Int, contentExtentPx: Int): Int =
        minOf(endMarginPx, maxOf(0, slotPx - marginPx - contentExtentPx))

    /**
     * Effective end margin (1.4.27, Wafy: WhatsApp message end
     * margin vanished at slider 6dp, Discord ongoing call fine).
     * Only FIXED content may shrink it. A message/generic label
     * is ellipsizable: its capped 120dp extent exceeds the slot
     * of a max-clamped pill, so feeding it to the shrink formula
     * drove the margin to 0 while the short Discord chrono kept
     * 6dp. Ellipsizable text instead truncates inside the slot;
     * the fixed avatar/icon (and fixed trailing chrono/media/
     * progress) is what the slot must truly hold.
     */
    fun effectiveEndMarginPx(endMarginPx: Int, slotPx: Int,
                             marginPx: Int, fixedExtentPx: Int): Int =
        endAlignedVisualInsetPx(endMarginPx, slotPx, marginPx, fixedExtentPx)

    /** Text area inside a trailing slot: slot beyond the hole,
     *  minus the camera margin at its inner edge and the
     *  effective end margin at its outer edge. Ellipsized text
     *  must fill exactly this area (1.4.28). */
    fun trailingTextAreaPx(slotPx: Int, marginPx: Int,
                           effectiveEndMarginPx: Int): Int =
        maxOf(0, slotPx - marginPx - effectiveEndMarginPx)

    /**
     * First-letter distance from the hole edge for ellipsized
     * trailing text (1.4.28, Wafy: Telegram long notification
     * first word shifted, camera margin felt wider, while
     * WhatsApp long and hotspot short were right). Android's
     * ellipsize can leave slack between the ellipsized line and
     * the slot width (word-boundary break / capped 120dp extent
     * narrower than the slot); end-aligned (rata ujung) text
     * puts ALL that slack on the camera side, so the first
     * letter sits margin + slack from the hole, varying per
     * notification. Anchoring truncated text at the slot start
     * (camera side) and ellipsizing it character-wise to fill
     * the slot puts the first letter exactly at the camera
     * margin and the ellipsis at the end margin, however long
     * the original text was. Short text keeps end alignment.
     */
    fun ellipsizedFirstLetterDistancePx(marginPx: Int, slackPx: Int,
                                        anchoredStart: Boolean): Int =
        marginPx + if (anchoredStart) 0 else maxOf(0, slackPx)

    /** Visual distance from the hole edge to end-aligned content
     *  in a slot; >= margin whenever the slot can hold it. */
    fun holeDistancePx(slotPx: Int, visualInsetPx: Int, contentExtentPx: Int): Int =
        slotPx - visualInsetPx - contentExtentPx

    /** The one physical hole diameter for the current orientation
     *  (1.4.24): landscape must size thickness/gap from the SIDE
     *  cutout, not the portrait-filtered rect (which is absent in
     *  landscape, so camD fell back to half the status bar and
     *  compactH/end margin/content scale drifted from portrait). */
    fun effectiveCamDPx(portraitCamDPx: Int, sideCamDPx: Int, landscape: Boolean): Int =
        if (landscape) sideCamDPx else portraitCamDPx

    /** The ONE pill length (1.4.24): natural length quantized
     *  (4dp, anti-jiggle) then clamped between the shared user
     *  min/max, screen/queue cap winning. Island width and
     *  sidepill length both come from here with the SAME natural
     *  length (actual widest content extent), so at the same
     *  slider values both orientations get the same length and
     *  therefore the same hole distances. Before, portrait sized
     *  from measured content + camGap while the sidepill sized
     *  from a per-kind estimate, so lengths — and with end
     *  alignment, hole distances — differed. */
    fun pillLengthPx(minPx: Int, maxPx: Int, capPx: Int,
                     naturalPx: Int, quantizeStepPx: Int): Int {
        val hi = minOf(maxPx, capPx).coerceAtLeast(1)
        val lo = minOf(minPx, hi)
        val quantized = if (quantizeStepPx <= 1) naturalPx
            else ((naturalPx + quantizeStepPx / 2) / quantizeStepPx) * quantizeStepPx
        return quantized.coerceIn(lo, hi)
    }

    /** Visual hole-edge distances (leading, trailing) of
     *  end-aligned content in a pill of [lengthPx]: slot beyond
     *  the hole is (length - camD)/2 in BOTH orientations (the
     *  portrait camGap already contains the margin, so it must
     *  not be subtracted again). Identical inputs give identical
     *  distances island and sidepill, either landscape direction. */
    fun holeDistancesPx(lengthPx: Int, camDPx: Int, endMarginPx: Int,
                        marginPx: Int, leadingExtentPx: Int,
                        trailingExtentPx: Int): Pair<Int, Int> {
        val slot = ((lengthPx - camDPx) / 2).coerceAtLeast(0)
        val leadInset = endAlignedVisualInsetPx(
            endMarginPx, slot, marginPx, leadingExtentPx)
        val trailInset = endAlignedVisualInsetPx(
            endMarginPx, slot, marginPx, trailingExtentPx)
        return holeDistancePx(slot, leadInset, leadingExtentPx) to
            holeDistancePx(slot, trailInset, trailingExtentPx)
    }

    /** Content slot need scales with the one thickness (the old
     *  sidepill scaled by its own width / 42dp default). */
    fun contentEachPx(basePx: Int, thicknessPx: Int, referenceThicknessPx: Int): Int =
        (basePx * thicknessPx / max(1, referenceThicknessPx).toFloat()).roundToInt()
}
