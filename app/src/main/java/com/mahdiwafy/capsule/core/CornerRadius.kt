package com.mahdiwafy.capsule.core

/**
 * Corner standard (1.4.50, Wafy 2026-12-28): 1.4.49 read
 * square everywhere ("dynamic island jadi kotak sudut
 * membulat", "yang lain juga terkesan salah semua"). Cause:
 * normalising Apple's coefficients to extent = r shrank the
 * effective radius - diagonal inset 0.1907r vs circular
 * 0.2929r, corner cut area 0.096r^2 vs 0.215r^2.
 *
 * Audit of every surface against the old circular corner
 * (qc-1410-audit-all-surfaces.png) with candidates circular /
 * 1.4.48 ~1.6r / 1.4.49 extent=r / raw Apple 1.528665r /
 * blend 1.15r / 1.2r / 1.3r. Raw Apple keeps the diagonal
 * inset (0.2915r) but its 1.529r extent eats the straight
 * edges (the 1.4.48 blob complaint); pure 1.15r/1.3r Apple
 * still under-rounds (inset 0.219r/0.248r). Chosen for
 * non-capsule surfaces: Apple's three cubics blended 52.2%
 * toward the circular arc at extent 1.2r, which restores the
 * diagonal inset to exactly circular (0.2929r), cuts slightly
 * more corner area than circular (0.225r^2), keeps curvature
 * rising gently from the straight edge, and keeps nested
 * diagonal gaps exactly the padding. No surface is less
 * rounded than circular lama; straight edges lose only the
 * extra 0.2r of transition.
 *
 * Capsule surfaces are EXACT circular, never continuous:
 * island/sidepill/notch pill ends are full semicircles like
 * Apple's Dynamic Island, and so is every surface whose
 * radius reaches half its short side (tab bar + indicator,
 * pill buttons, chips, input row, badge, volume track,
 * progress/equalizer bars, strip buttons r25 on 28dp).
 * [ContinuousCorner.capsuleFade] fades the curve and extent
 * to exact circular as radius approaches half the short
 * side (smoothstep from 70%), so morphs never pop.
 *
 * Concentric nesting (1.4.46) holds on nominal radii: inner
 * radius = outer radius - padding; sampled nested gap stays
 * within 1.5% of the padding, diagonal gap = padding exactly.
 * Strip buttons: uniform r25, now exact circular (extent
 * 25dp horizontal capped 14dp vertical), sampled gap to the
 * continuous volume-card corner 5.0dp = the top inset.
 * Queue circles, privacy dots and avatars stay exact
 * circles; notch top / sheet bottom square.
 *
 * Rendering: ui/ContinuousCorner.kt draws the three cubics
 * directly (no approximation). Pure logic here, unit-tested.
 */
object CornerRadius {
    /** Concentric inner radius: outer - padding, floored at 0. */
    fun nested(outer: Float, padding: Float): Float =
        (outer - padding).coerceAtLeast(0f)

    /** Capsule nominal radius: exactly half the height, never 999. */
    fun pill(height: Float): Float = (height / 2f).coerceAtLeast(0f)

    /** Expanded island/panel card radius at a roundness setting. */
    fun expandedCard(roundness: Float): Float = 8f + 26f * roundness

    /** Panel info card: expanded card minus the 12dp panel padding. */
    fun panelInfoCard(roundness: Float = 1f): Float =
        nested(expandedCard(roundness), 12f)

    /**
     * Strip button radius: one uniform radius on all four
     * corners = card radius - top inset (30 - 5 = 25dp).
     * Radius exceeds half the 28dp button height, so the
     * capsule rule renders it exact circular: extent 25dp
     * horizontal, capped 14dp vertical; sampled minimum gap
     * to the card corner is 5.0dp = the top inset, no corner
     * special. Landscape inherits it by rotation, identical.
     */
    fun stripButtonRadius(cardRadius: Float, topInset: Float): Float =
        nested(cardRadius, topInset)

    /** Artwork semantic radius (~22% of size). */
    fun artwork(size: Float): Float = size * 0.22f
}

/** Continuous corner curve constants (see [CornerRadius]). */
object ContinuousCorner {
    /** Apple's published-by-reverse-engineering extent factor. */
    const val APPLE_EXTENT_FACTOR = 1.528665f

    /** Non-capsule corner extent along an edge = 1.2x radius. */
    const val EXTENT_FACTOR = 1.2f

    /** Diagonal inset = circular exactly (1 - sqrt(2)/2). */
    const val DIAGONAL_INSET = 0.29289322f

    /**
     * Three cubic segments per corner in the unit frame: curve
     * from (0,1) to (1,0), corner at the origin. Per segment:
     * control1 x,y, control2 x,y, end x,y. Apple's normalised
     * coefficients blended 52.2% toward the circular arc so
     * that at [EXTENT_FACTOR] the diagonal inset equals the
     * circular corner's (see [CornerRadius]).
     */
    val SEGMENTS = floatArrayOf(
        0f, 0.77073197f, 0.02411967f, 0.61189718f, 0.09335887f, 0.45846251f,
        0.16861323f, 0.29822468f, 0.29822468f, 0.16861323f, 0.45846251f, 0.09335887f,
        0.61189718f, 0.02411967f, 0.77073197f, 0f, 1f, 0f,
    )

    /** Exact circular arc as three cubics, same unit frame. */
    val CIRCULAR_SEGMENTS = floatArrayOf(
        0f, 0.82446334f, 0.04620626f, 0.65201921f, 0.1339746f, 0.5f,
        0.22174293f, 0.34798079f, 0.34798079f, 0.22174293f, 0.5f, 0.1339746f,
        0.65201921f, 0.04620626f, 0.82446334f, 0f, 1f, 0f,
    )

    /**
     * Capsule fade 0..1: 0 = continuous blend, 1 = exact
     * circular. Full circular once [radius] reaches half the
     * short side (pill ends are semicircles), smoothstepped
     * in from 70% of that so morphs never pop.
     */
    fun capsuleFade(radius: Float, minSide: Float): Float {
        if (radius <= 0f || minSide <= 0f) return 0f
        val ratio = radius / (minSide / 2f)
        val t = ((ratio - 0.7f) / 0.3f).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** Extent factor at a capsule [fade]: 1.2 -> 1.0 circular. */
    fun extentFactor(fade: Float): Float =
        EXTENT_FACTOR + (1f - EXTENT_FACTOR) * fade.coerceIn(0f, 1f)

    /** Segment coefficient [i] at a capsule [fade]. */
    fun segment(i: Int, fade: Float): Float =
        SEGMENTS[i] + (CIRCULAR_SEGMENTS[i] - SEGMENTS[i]) * fade.coerceIn(0f, 1f)

    /** Corner extent for [radius], capped at [maxExtent] (half side). */
    fun extent(radius: Float, maxExtent: Float, fade: Float = 0f): Float =
        minOf(extentFactor(fade) * radius.coerceAtLeast(0f), maxExtent.coerceAtLeast(0f))

    /** Diagonal inset of an uncapped corner. */
    fun diagonalInset(radius: Float): Float = DIAGONAL_INSET * radius
}
