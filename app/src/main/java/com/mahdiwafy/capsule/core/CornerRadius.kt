package com.mahdiwafy.capsule.core

/**
 * Corner standard (1.4.48, Wafy 2026-12-28): Apple-style
 * continuous curvature everywhere a surface rounds - island,
 * sidepill, notch, volume card, strip buttons, expanded card,
 * panel, settings sections/cards, sheets and the tab bar.
 * Queue circles (and privacy dots / avatars) stay exact circles.
 *
 * The curve is a superellipse corner, |u|^n + |v|^n = 1 with
 * n = 3.428, scaled so that:
 *  - smoothing 60% (Figma-style): the corner extent along each
 *    edge is (1 + 0.6) x the nominal radius, capped by half the
 *    element's side on that axis;
 *  - the diagonal inset equals a circular corner of the same
 *    nominal radius: extent x (1 - 2^(-1/n)) = r(1 - 1/sqrt2).
 * So a continuous corner keeps the visual roundness of the
 * radius it replaces, but curvature rises gradually from zero
 * at the straight edge instead of jumping (G2), which is the
 * Apple look. A capsule end is no longer a semicircle - that
 * was the 1.4.46 objection, and Wafy has now chosen the
 * continuous character deliberately, uniformly, so no surface
 * mixes the two characters.
 *
 * Concentric nesting (1.4.46) still holds on nominal radii:
 * inner radius = outer radius - padding, continuous on both
 * layers. Sampled minimum gap is >= 97.5% of the padding
 * (unit-tested); the diagonal gap is exact. Nominal radius is
 * NOT capped at half the height any more: the extent caps
 * instead, so a nested element can carry its true concentric
 * radius (strip button r25 in the r30 card, action button r20
 * in the r34 card) and the curve - not a flat chop - absorbs
 * the short axis. That is what dissolves the 1.4.47 asymmetric
 * elliptical strip corner: all four strip corners are the same
 * continuous r25, and the minimum gap to the card corner is
 * exactly the 5dp top inset (unit-tested by sampling).
 *
 * Rendering: ui/ContinuousCorner.kt approximates each corner
 * with two cubic Beziers (max deviation 0.05% of the extent,
 * curvature exactly zero where it meets the straight edge).
 * Pure logic here, unit-tested.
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
     * Strip button radius (1.4.48): one uniform continuous
     * radius on all four corners = card radius - top inset
     * (30 - 5 = 25dp on the 264dp card). The horizontal extent
     * is 1.6 x 25 = 40dp, the vertical extent caps at half the
     * 28dp button height; sampled minimum gap to the continuous
     * card corner is exactly the 5dp top inset, never pinched,
     * and no corner is special any more (the 1.4.47 elliptical
     * outer-top corner is retired). Landscape inherits it by
     * rotation, identical.
     */
    fun stripButtonRadius(cardRadius: Float, topInset: Float): Float =
        nested(cardRadius, topInset)

    /** Artwork semantic radius (~22% of size). */
    fun artwork(size: Float): Float = size * 0.22f
}

/** Continuous-corner curve constants (see [CornerRadius]). */
object ContinuousCorner {
    /** Figma-style corner smoothing, 60%. */
    const val SMOOTHING = 0.6f

    /** Corner extent along an edge, as a multiple of nominal radius. */
    const val EXTENT_FACTOR = 1f + SMOOTHING

    /** Superellipse exponent: diagonal inset matches a circle. */
    const val EXPONENT = 3.4282396f

    /** Diagonal inset as a fraction of the corner extent. */
    const val DIAGONAL_INSET = 0.18305826f

    /**
     * First Bezier control offset as a fraction of the extent.
     * With the second control at (2 x DIAGONAL_INSET, 0) the
     * two-cubic approximation deviates from the true
     * superellipse by at most 0.05% of the extent and its
     * curvature at the straight edge is exactly zero.
     */
    const val CONTROL = 0.35f

    /** Corner extent for [radius], capped at [maxExtent] (half side). */
    fun extent(radius: Float, maxExtent: Float): Float =
        minOf(EXTENT_FACTOR * radius.coerceAtLeast(0f), maxExtent.coerceAtLeast(0f))

    /** Diagonal inset of an uncapped corner: r(1 - 1/sqrt2). */
    fun diagonalInset(radius: Float): Float =
        EXTENT_FACTOR * radius * DIAGONAL_INSET
}
