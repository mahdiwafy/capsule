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

    /** How far the horizontal volume pill drops below the compact pill's
     *  top so its top edge clears the punch-hole camera (1.3.4): the
     *  camera is centred in the compact pill, so its bottom edge sits at
     *  (compactH + camD) / 2; add a gap below that. The morph eases the
     *  drop in with height (topOffsetPx), so the pill slides down out of
     *  the island instead of expanding around the hole and letting the
     *  camera slice through the light fill. */
    fun volumeDropPx(compactH: Int, camD: Int, gapPx: Int): Int =
        (compactH + camD) / 2 + gapPx

    /** Landscape side pill length (1.3.4): just the camera gap plus one
     *  content slot each side of the hole — icon above, timer/text below
     *  — no fixed 140-180dp stretch with empty ends. */
    fun sidePillHeightPx(camD: Int, gapExtraPx: Int, contentEachPx: Int): Int =
        camD + gapExtraPx + contentEachPx * 2

    fun topOffsetPx(h: Int, compactH: Int, fullOffsetPx: Int, rangePx: Int): Int {
        if (fullOffsetPx == 0 || rangePx <= 0) return 0
        val t = ((h - compactH).toFloat() / rangePx).coerceIn(0f, 1f)
        return (fullOffsetPx * t).toInt()
    }
}
