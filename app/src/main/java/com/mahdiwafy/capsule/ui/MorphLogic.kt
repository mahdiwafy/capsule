package com.mahdiwafy.capsule.ui

import kotlin.math.max
import kotlin.math.min

/** Pure morph geometry helpers (poni28), unit-tested without Android views. */
object MorphLogic {
    /** Outline radius must never exceed half the pill's smaller side: a larger
     *  radius makes the round-rect outline slice into the top edge while the
     *  pill is still growing (opening looked clipped at the top). */
    fun clampRadius(r: Float, w: Int, h: Int): Float =
        min(r, min(w, h) / 2f).coerceAtLeast(0f)

    /** Outgoing layer drift during a morph. While expanding it must never move
     *  up: its top sits at the pill's top edge, so any upward translation is
     *  cut flat by the pill outline. Collapsing keeps the gentle downward drift. */
    fun outgoingDy(expanding: Boolean, t: Float, collapseDriftPx: Float): Float =
        if (expanding) 0f else t * collapseDriftPx

    /** FLIP dy for a shared element, clamped so the element's top never goes
     *  above the pill's top edge (where the outline would clip it). */
    fun flipDy(fromY: Float, toY: Float, pillTopY: Float): Float =
        max(fromY - toY, pillTopY - toY)

    /** Outer top margin of the expanded card, grown in with morph progress:
     *  compact/idle stay wrapped around the camera (offset 0); once the pill
     *  is taller than compact it eases down so the card's top margin to the
     *  screen edge matches its side margins. Collapsing reverses it on the
     *  same curve, so the morph stays continuous both ways. */
    /** Expanded-card margin formula (poni28): margin = distance from the
     *  screen's top edge to the expanded card's top edge (compact pill top +
     *  the user's offset Y), clamped so extreme offsets stay sane. The
     *  pop-up width setting scales the margin (narrow = larger margin,
     *  wide = smaller), never the width directly, so left = right = top
     *  margin holds for every setting. Width = screenW - 2 * margin. */
    fun expandedMarginPx(compactTopPx: Int, offsetYPx: Int, popupWidth: Int,
                         minPx: Int, maxPx: Int): Int {
        val base = (compactTopPx + offsetYPx).coerceIn(minPx, maxPx)
        return when (popupWidth) {
            0 -> (base * 1.8f).toInt().coerceAtMost(maxPx * 2)
            2 -> (base * 0.6f).toInt().coerceAtLeast(minPx * 3 / 4)
            else -> base
        }
    }

    /** Landscape side pill length (1.3.4): just the camera gap plus one
     *  content slot each side of the hole — icon above, timer/text below
     *  — no fixed 140-180dp stretch with empty ends. */
    fun sidePillHeightPx(camD: Int, gapExtraPx: Int, contentEachPx: Int): Int =
        camD + gapExtraPx + contentEachPx * 2

    /** Landscape side-pill length (1.4.16, same as the portrait
     *  pill width / notch width): the natural content length
     *  ([sidePillHeightPx]) clamped between the user's minimum
     *  and maximum length bounds, with the screen/queue-circle
     *  [capPx] the caller resolved always winning — even over
     *  the user minimum, so an extreme minimum on a short
     *  landscape screen stays sane instead of pushing the queue
     *  circle off-screen. */
    fun sidePillLengthPx(minPx: Int, maxPx: Int, contentNeedPx: Int, capPx: Int): Int {
        val cap = capPx.coerceAtLeast(1)
        val hi = min(maxPx, cap)
        val lo = min(minPx, hi)
        return contentNeedPx.coerceIn(lo, hi).coerceIn(1, cap)
    }

    fun topOffsetPx(h: Int, compactH: Int, fullOffsetPx: Int, rangePx: Int): Int {
        if (fullOffsetPx == 0 || rangePx <= 0) return 0
        val t = ((h - compactH).toFloat() / rangePx).coerceIn(0f, 1f)
        return (fullOffsetPx * t).toInt()
    }

    /**
     * Compact pill width (1.4.0): the pill grows SYMMETRICALLY around
     * the camera. Left and right content slots are always equal
     * ((w - camGap) / 2 each), so the reserved camera gap stays centred
     * on the punch-hole and trailing text can never run behind it: the
     * width is driven by whichever side needs more room, at least
     * [minWPx], and capped at [maxWPx] (screen minus queue circles) —
     * past the cap the text ellipsizes inside its slot, stopping at the
     * gap edge instead of crossing the camera.
     */
    fun compactWidthPx(leftNeedPx: Int, rightNeedPx: Int, camGapPx: Int,
                       minWPx: Int, maxWPx: Int): Int {
        val slot = max(max(leftNeedPx, rightNeedPx), (minWPx - camGapPx) / 2)
        return (slot * 2 + camGapPx).coerceIn(camGapPx + 2, max(maxWPx, camGapPx + 2))
    }

    /**
     * User pill width bounds (1.4.15: minimum 80-180dp, maximum
     * 110-260dp, resolved by PillWidthLogic so min <= max), resolved
     * against the screen: the screen cap (screen minus queue circles)
     * still wins over the user maximum. Returns (minPx, maxPx) with
     * minPx <= maxPx.
     */
    fun pillBoundsPx(userMinPx: Int, userMaxPx: Int, screenCapPx: Int): Pair<Int, Int> {
        val maxPx = min(userMaxPx, screenCapPx)
        return min(userMinPx, maxPx) to maxPx
    }

    /** Landscape notch width (1.4.15, same as the portrait pill):
     *  content-sized between the user's minimum and maximum bounds,
     *  capped by the screen/circle room the caller resolved. The old
     *  fixed user width left avatar and label stranded at the two
     *  edges with empty black between (Wafy screenshot 2026-12-24);
     *  content-sizing inside the bounds keeps it snug like portrait.
     *  The caller quantizes [contentNeedPx] so periodic updates
     *  cannot jiggle the width. A ringing call may exceed the
     *  maximum up to [capPx] so the Answer pill always fits. */
    /** Compact notch content need (1.4.58): the free-title row
     *  pad + logo + gap + title (+ gap + trailing) + pad. No
     *  camera gap is reserved — nothing blocks the top-centre —
     *  so every px of width reaches the title, which ellipsizes
     *  only when [notchWidthPx] clamps at the user maximum.
     *  [trailingPx] 0 means title only (no extra gap). */
    fun notchCompactNeedPx(sidePadPx: Int, logoPx: Int, gapPx: Int,
                           titlePx: Int, trailingPx: Int): Int =
        sidePadPx * 2 + logoPx + gapPx + titlePx +
            if (trailingPx > 0) gapPx + trailingPx else 0

    fun notchWidthPx(minPx: Int, maxPx: Int, contentNeedPx: Int, capPx: Int, ringing: Boolean): Int {
        val cap = capPx.coerceAtLeast(1)
        val hi = if (ringing) cap else min(maxPx, cap)
        val lo = min(minPx, hi)
        return contentNeedPx.coerceIn(lo, hi).coerceIn(1, cap)
    }

    /** Quantize a measured width to [stepPx] so 1px text-measure
     *  wobble (chrono digits, progress text) cannot retarget the
     *  morph spring on every periodic update (1.4.7 jiggle fix). */
    fun quantizePx(wPx: Int, stepPx: Int): Int =
        if (stepPx <= 1) wPx else ((wPx + stepPx / 2) / stepPx) * stepPx

    /** True when a morph retarget asks for the size the spring is
     *  already heading to (within [tolPx]): the caller must then do
     *  nothing — no window/box resize, no spring restart — or
     *  periodic activity updates visibly jiggle the island (1.4.7). */
    fun isSameMorphTarget(running: Boolean, targetW: Int, targetH: Int,
                          newW: Int, newH: Int, tolPx: Int = 2): Boolean =
        running && kotlin.math.abs(targetW - newW) <= tolPx &&
            kotlin.math.abs(targetH - newH) <= tolPx

    // Notch shape (1.4.6, continuous 1.4.48): square top
    // corners merging into the screen edge, continuous bottom
    // corners - built by ContinuousPath in PillBackground.

    /** Clamp a content-sized width into resolved [pillBoundsPx]. */
    fun clampPillWidthPx(wPx: Int, minPx: Int, maxPx: Int): Int =
        wPx.coerceIn(min(minPx, maxPx), maxPx)

    /** Left edge of the right content slot, from the pill's left edge.
     *  Trailing text lives in [this, pillW] and stops before the camera. */
    fun rightSlotLeftPx(pillWPx: Int, camGapPx: Int): Int = (pillWPx + camGapPx) / 2

    /**
     * Queue-circle centre offset from the island centre (1.4.0). The
     * main pill/expanded card is ALWAYS centred on the camera; circles
     * are placed beside it by translation and never take part in the
     * pill's layout, so adding one or two circles cannot shift the
     * island (the 1.3.7-1.3.9 LinearLayout group + compensation
     * translation pushed the expanded card right by ~bubbleW/2
     * whenever only one side had a circle). When the card is nearly
     * screen-wide the offset clamps so the circle stays on screen,
     * overlapping the card's top corner instead of pushing it aside.
     * [maxOffsetPx] is the largest centre offset that keeps the circle
     * inside the screen edge.
     */
    fun circleCenterOffsetPx(pillWPx: Int, circleSizePx: Int, gapPx: Int, maxOffsetPx: Int): Int {
        val natural = pillWPx / 2 + gapPx + circleSizePx / 2
        return min(natural, max(maxOffsetPx, 0))
    }

    /** 1.4.2 expanded: circle centre offset so the circle lies fully
     *  behind the expanded pill (stacked, invisible), not shifted
     *  sideways out to the corner. */
    /** 1.4.8: notch queue circles FLOAT beside the notch — they must
     *  not stick to the top edge (Wafy: too small, glued to the top).
     *  Diameter is the notch length less a small inset so it reads
     *  proportional to the notch, and the top gap is explicit so a
     *  visible strip of screen shows above the circle. Returns
     *  (diameterPx, topGapPx) for a notch length in px. */
    fun notchCirclePx(notchLengthPx: Int, insetPx: Int, topGapPx: Int): Pair<Int, Int> =
        (notchLengthPx - insetPx).coerceAtLeast(1) to topGapPx.coerceAtLeast(0)

    fun expandedCircleOffsetPx(pillWPx: Int, circleSizePx: Int): Int =
        max(0, pillWPx / 2 - circleSizePx / 2)

    private fun smooth01(a: Float, b: Float, t: Float): Float {
        val x = ((t - a) / (b - a)).coerceIn(0f, 1f); return x * x * (3f - 2f * x)
    }

    /**
     * Sidepill content alpha during a morph (1.4.30). The old
     * same-size swap crossfaded a bitmap ghost of the outgoing
     * content over the incoming content at a different length —
     * two copies of the rotated text visible at once, the ghost
     * Wafy kept seeing (music/hotspot, volume). Now exactly ONE
     * content layer exists: a swap fades the incoming content in
     * from invisible, a grow reveals it late (end-aligned text
     * is clipped mid-letter by the still-short pill early on).
     * Alpha is monotonic and reaches exactly 1 at settle.
     */
    fun sideContentAlpha(t: Float, swapping: Boolean): Float =
        sideContentAlpha(t, swapping, sameActivity = false)

    /** 1.4.56: alpha is only for appearance / swap / volume.
     *  A same-activity retarget (progress/text/isPlaying re-post
     *  that changed the needed length past hysteresis) keeps
     *  alpha exactly 1 — before, every such update restarted
     *  the morph at t=0 and alpha dipped to 0.25, which read
     *  as jiggle/flicker even though the spring barely moved. */
    fun sideContentAlpha(t: Float, swapping: Boolean,
                         sameActivity: Boolean): Float =
        if (sameActivity) 1f
        // 1.4.57: swap floor 0.45, never vanish. The old
        // smooth01(0.10,0.80) put incoming content at alpha
        // 0 for the first tenth of every swap (same-size
        // queue switch = 0.42s blink to an empty pill) —
        // intermittent jiggle Wafy still saw after 1.4.56.
        // Content is already swapped (no ghost duplicate to
        // mask, 1.4.30) and end-tracking keeps its ends on
        // the morphing pill ends, so a shallow dip is all
        // the masking a swap needs.
        else if (swapping) 0.45f + 0.55f * smooth01(0f, 0.80f, t)
        else 0.25f + 0.75f * smooth01(0.20f, 0.85f, t)

    /** 1.4.57 fixed session box, sized ONCE at the largest
     *  morph this geometry can produce (expanded-volume
     *  thickness / longest pill length, + slack), even.
     *  1.4.56's grow-only box still grew mid-session the
     *  first time a morph exceeded every previous one
     *  (first expanded volume, first longest activity,
     *  rotation flip): window moved synchronously while
     *  the relayout landed next frame = one frame of pill
     *  drawn offset — jiggle that happened sometimes, not
     *  always (Wafy 2026-12-30 13:20). A box that never
     *  changes size while showing cannot do that; only
     *  the touch window follows the target. */
    fun sideSessionBoxPx(maxThicknessPx: Int, maxLengthPx: Int,
                         slackWPx: Int, slackHPx: Int): Pair<Int, Int> {
        fun even(v: Int) = (v.coerceAtLeast(1)).let { if (it % 2 == 0) it else it + 1 }
        return even(maxThicknessPx + slackWPx) to even(maxLengthPx + slackHPx)
    }

    /** 1.4.57 end-tracking: while a showing pill swaps /
     *  retargets to a different length, end-aligned content
     *  is laid out at the FINAL length immediately, so its
     *  ends snapped to the final pill ends on frame one
     *  (clipped slice when growing, floating inside when
     *  shrinking) while the clip was still morphing.
     *  Translating each end's content by half the length
     *  delta keeps ink on the morphing pill end every
     *  frame; delta -> 0 at settle, no snap. Top end
     *  moves down when the pill is still shorter than
     *  target, bottom end up, mirrored when longer. */
    fun sideEndTrackDyPx(targetLengthPx: Int, curLengthPx: Float,
                         outerTop: Boolean): Float {
        val half = (targetLengthPx - curLengthPx) / 2f
        return if (outerTop) half else -half
    }

    /** 1.4.56 length hysteresis: a same-activity update whose
     *  needed length is within [hysteresisPx] of the current
     *  target keeps the current length (content updates
     *  in place); only a bigger change retargets the morph.
     *  Chrono digit-width / 4dp quantization wobble therefore
     *  never re-runs animateSide. */
    fun sideLengthHysteresisPx(currentPx: Int, neededPx: Int,
                               hysteresisPx: Int): Int =
        if (currentPx > 0 &&
            kotlin.math.abs(neededPx - currentPx) <= hysteresisPx)
            currentPx else neededPx

    /** 1.4.56 fixed session box: the sidepill draw window/box
     *  only ever GROWS while the pill is showing (morph slack
     *  included) and never shrinks at settle. Before, settle
     *  resized window+box from target+slack to the exact
     *  target, relayouting content to the new box centre with
     *  Int truncation — a 0.5-1px snap at the end of every
     *  morph. Only the touch window resizes to the target.
     *  Box is even so window Y = camY - boxH/2 is exact. */
    fun sideBoxPx(currentBoxPx: Int, neededPx: Int): Int {
        val grown = max(currentBoxPx, neededPx).coerceAtLeast(1)
        return if (grown % 2 == 0) grown else grown + 1
    }

    /** Queue-circle Y (float, 1.4.56): gap from the morphing
     *  pill end, driven per frame by the float spring length
     *  via translation in a fixed window. Before it was
     *  positioned only at morph start/settle from the Int
     *  length: the circle sat still while the pill grew
     *  toward it, then jumped to the 6dp gap at settle. */
    fun sideQueueCircleYPx(camCenterYPx: Int, pillLengthPx: Float,
                           circleSizePx: Int, gapPx: Int,
                           below: Boolean, screenHPx: Int): Float {
        val end = pillLengthPx / 2f
        val y = if (below) camCenterYPx + end + gapPx
            else camCenterYPx - end - gapPx - circleSizePx
        return y.coerceIn(0f, max(0, screenHPx - circleSizePx).toFloat())
    }

    /**
     * Sidepill content host size (1.4.30): always the FINAL pill
     * size, centred in the morph slack box and revealed by the
     * clip — never the slack box itself. The volume box used
     * MATCH_PARENT, so it stretched to target+slack (196+36dp)
     * during the morph and jumped back at settle: the shake-
     * volume ghost/stretch even with no pill showing before.
     */
    fun sideContentHostPx(targetPx: Int, slackPx: Int): Int =
        targetPx.coerceAtLeast(1)

    /** Sidepill visual axis for ANY thickness (1.4.35, Wafy:
     *  idle camera-only in landscape still was not anchored,
     *  worst on opening when shake volume first appears).
     *  Audit: landscape idle rendered NOTHING (main + side both
     *  hidden), and opening seeded the morph at compact
     *  thickness x hole+8dp length, so the first visible frame
     *  popped in a full compact-thickness pill (S22+ scale:
     *  89x60px, camera edge 22px) around the hole instead of
     *  growing out of the camera-only idle pill (39x39px on the
     *  hole axis, edge 47px); closing shrank to that same
     *  89x60 and vanished. Portrait idle -> volume morphs from
     *  the hole-sized pill centred on the hole. The rotated
     *  equivalent is piecewise: at or below compact thickness
     *  the AXIS is the compact axis (idle = compact, centred
     *  on the hole); above compact the camera EDGE is the
     *  compact edge (1.4.34, volume grows inward only). Both
     *  meet exactly at compact thickness, so idle -> compact
     *  -> volume (and back, incl. spring overshoot/undershoot)
     *  is one continuous anchored path with no pop, no axis
     *  walk and no edge jump. Linear axis interpolation
     *  idle -> volume would drift both (at compact thickness
     *  the axis sat ~10px inward of the hole). Float end to
     *  end (1.4.33): axis - w/2 never quantizes. */
    fun sideAnchoredAxisForWidthPx(compactXPx: Int, compactWPx: Int,
                                   widthPx: Float,
                                   camSideLeft: Boolean): Float {
        val eff = max(widthPx, compactWPx.toFloat())
        return if (camSideLeft) compactXPx + eff / 2f
        else compactXPx + compactWPx - eff / 2f
    }

    /** Clip left inside the morph slack box for the anchored
     *  axis above: frame one is exactly the idle/compact pill,
     *  settle exactly the target, camera edge still above
     *  compact thickness, axis still at/below it. */
    fun sideAnchoredLeftPx(windowXPx: Int, compactXPx: Int,
                           compactWPx: Int, widthPx: Float,
                           camSideLeft: Boolean): Float =
        sideAnchoredAxisForWidthPx(compactXPx, compactWPx, widthPx,
            camSideLeft) - widthPx / 2f - windowXPx

    /** Sidepill corner radius during a morph (1.4.32): volume
     *  uses the portrait card radius (30dp) in both
     *  orientations; before, landscape used pillRadius(width) =
     *  half the thickness x roundness — 33dp single, 49dp in a
     *  call against portrait's fixed 30dp. Interpolates with
     *  morph progress like the portrait radius spring. */
    fun sideRadiusPx(t: Float, fromRadiusPx: Float, toRadiusPx: Float): Float =
        fromRadiusPx + (toRadiusPx - fromRadiusPx) * t.coerceIn(0f, 1f)

    /** Outgoing sidepill content alpha (1.4.32): the live
     *  outgoing host (activity <-> volume) fades out on the
     *  same curve portrait uses for its outgoing host, instead
     *  of vanishing in one frame while the incoming fades in
     *  alone over a black pill. No bitmap snapshot — the live
     *  host at its own final size/axis, so nothing duplicates. */
    fun sideOutgoingAlpha(t: Float): Float = 1f - smooth01(0.30f, 0.80f, t)

    /** Morph progress as geometric projection of the spring
     *  position from->to over BOTH axes (1.4.32), like portrait
     *  applyContentProgress. Length-only progress jumped when
     *  the compact pill was already near volume length (long
     *  hotspot pill) even though thickness had barely moved. */
    fun sideMorphT(curW: Float, curH: Float, fromW: Int, fromH: Int,
                   toW: Int, toH: Int): Float {
        val dw = (toW - fromW).toFloat(); val dh = (toH - fromH).toFloat()
        val denom = dw * dw + dh * dh
        if (denom < 1f) return 1f
        // 1.4.33: float spring position, like portrait
        // applyContentProgress projects curW/curH — Int sizes
        // stepped alpha/scale/radius in 1px quanta, unevenly.
        return (((curW - fromW) * dw + (curH - fromH) * dh) / denom)
            .coerceIn(0f, 1f)
    }

    /** Sidepill window X for any thickness (1.4.34, Wafy: the
     *  pill position against the punch hole he arranged did not
     *  persist — volume sat a little further out while shown and
     *  came back up after closing). The compact pill's camera
     *  edge is the anchor: [compactXPx] is where the compact
     *  pill (thickness [compactWPx], centred exactly on the
     *  hole since 1.4.56 — no edge clamp, like portrait)
     *  actually sits, and every other thickness —
     *  volume single/call, morph slack box, settle — keeps that
     *  exact camera edge and grows inward only. Before, each
     *  width re-derived X from the hole centre with the 6dp
     *  clamp, so the wider volume pill clamped to 6dp and its
     *  camera edge sat that difference further out for the
     *  whole time volume showed, then returned on close.
     *  Camera-right anchors the right edge instead. */
    fun sideAnchoredXPx(compactXPx: Int, compactWPx: Int, widthPx: Int,
                        camSideLeft: Boolean): Int =
        if (camSideLeft) compactXPx
        else compactXPx + compactWPx - widthPx

    /** Visual axis for any thickness, from the same compact
     *  camera-edge anchor as [sideAnchoredXPx] (1.4.34): the
     *  morph axis endpoints must come from here, never from
     *  re-centring each width on the hole with its own clamp,
     *  or the interpolation itself walks the pill outward
     *  during opening and back during closing. */
    fun sideAnchoredAxisPx(compactXPx: Int, compactWPx: Int, widthPx: Int,
                           camSideLeft: Boolean): Float =
        sideAnchoredXPx(compactXPx, compactWPx, widthPx, camSideLeft) +
            widthPx / 2f

    /** Morph spring (response, dampingRatio), ONE pair for the
     *  island and the sidepill (1.4.33): landscape volume used
     *  its own slower, bouncier spring (0.40/0.82 expand,
     *  0.36/0.88 collapse, expanding judged by length alone)
     *  against portrait's 0.34/0.86 + 0.28/0.92 by area — 61 vs
     *  40 frames at 120Hz with a long sub-pixel tail that Int
     *  quantization turned into visible stepping. Island =
     *  sidepill rotated includes the spring. 1.4.63 (Wafy
     *  fluidity): damping eased 0.86->0.78 expand / 0.92->0.84
     *  collapse for a soft visible bounce; still one spring,
     *  settle thresholds unchanged so no jiggle tail. */
    fun morphSpring(expanding: Boolean): Pair<Float, Float> =
        if (expanding) 0.36f to 0.78f else 0.30f to 0.84f
}
