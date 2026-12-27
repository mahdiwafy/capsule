package com.mahdiwafy.capsule.core

/**
 * Corner-radius rules (1.4.46, Wafy 2026-12-27): nested rounded
 * elements are concentric - inner radius = outer radius minus the
 * padding between them, so the gap along the corner diagonal is
 * the same as the gap along the straight edges. Never negative,
 * and never larger than half the element's smaller side (a pill
 * is exactly half its height; a bigger number only pretends).
 *
 * Semantic scale by element size: capsule/pill = height/2,
 * expanded card = 34dp at default roundness (8 + 26 x roundness),
 * volume card = 30dp, settings section = 16dp, icon tile =
 * ~27% of its 30dp size (8dp), artwork = ~22% of its size.
 * Where padding is not uniform on both axes (settings rows:
 * 16dp horizontal / 11dp vertical) exact concentricity on both
 * axes is geometrically impossible; the semantic radius stands
 * and the nearest-edge gap is what is checked, never pinched.
 *
 * Squircle / continuous curvature was rendered and rejected for
 * 1.4.46: at the same nominal radius a superellipse corner reads
 * squarer, a capsule end stops being a semicircle, and the inner
 * GradientDrawable elements cannot match it - the pill would
 * change character and the nested gap would pinch. Correct
 * standard radii, concentric, keep one character everywhere.
 * Pure logic, unit-tested.
 */
object CornerRadius {
    /** Concentric inner radius: outer - padding, floored at 0. */
    fun nested(outer: Float, padding: Float): Float =
        (outer - padding).coerceAtLeast(0f)

    /** Nested radius capped by the element itself: at most a pill. */
    fun nestedCapped(outer: Float, padding: Float, height: Float): Float =
        minOf(nested(outer, padding), pill(height))

    /** Capsule radius: exactly half the height, never 999. */
    fun pill(height: Float): Float = (height / 2f).coerceAtLeast(0f)

    /** Expanded island/panel card radius at a roundness setting. */
    fun expandedCard(roundness: Float): Float = 8f + 26f * roundness

    /** Panel info card: expanded card minus the 12dp panel padding. */
    fun panelInfoCard(roundness: Float = 1f): Float =
        nested(expandedCard(roundness), 12f)

    /**
     * Strip button corner nearest the volume-card corner
     * (1.4.47, Wafy: the plain pill still read off-rule). The
     * button sits non-uniformly in the 30dp card corner: 13dp
     * end margin, 5dp top inset, 28dp tall on the 264dp card.
     * A uniform concentric radius collapses to the pill either
     * way - min(30-5, 14) = min(30-13, 14) = 14 - and its arc
     * centre (27,19) sits off the card centre (30,30), so the
     * corner gap pinches to 4.6dp against the 5dp top gap. A
     * true card-centred arc (r = 30-5 = 25) keeps a uniform
     * 5dp gap but chops the pill end flat where it meets the
     * button's end edge. Chosen: elliptical outer-top corner,
     * rx = outer - end margin (30-13 = 17, so the arc centre x
     * aligns with the card centre x), ry = min(outer - top
     * inset, height/2) = min(25, 14) = 14. The other three
     * corners stay exact pill (height/2): they face no card
     * corner. Minimum corner gap becomes exactly the 5dp top
     * inset (never pinched), the end stays a smooth pill
     * tangent, and portrait/landscape share it by rotation.
     * Returns (rx, ry) in dp.
     */
    fun stripButtonOuterCorner(
        cardRadius: Float, endMargin: Float,
        topInset: Float, height: Float,
    ): Pair<Float, Float> =
        nested(cardRadius, endMargin) to
            nestedCapped(cardRadius, topInset, height)

    /** Artwork semantic radius (~22% of size). */
    fun artwork(size: Float): Float = size * 0.22f
}
