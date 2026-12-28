package com.mahdiwafy.capsule.core

/**
 * Corner standard (1.4.49, Wafy 2026-12-28): SwiftUI
 * RoundedCornerStyle.continuous, as directly as possible -
 * "Gabisa kyk swift UI langsung kahh". 1.4.48 used Figma-style
 * smoothing 60% (superellipse extent 1.6x nominal radius) and
 * Wafy judged it not ideal: the 1.6r extent ate the straight
 * edges, cards read boxy/blobby, the tab indicator looked odd,
 * pill ends flattened and strip buttons read square.
 *
 * 1.4.49: the corner extent along each edge is exactly the
 * nominal radius (capped at half the side), and inside that
 * radius the curve is Apple's continuous corner: three cubic
 * Beziers per corner with curvature rising from zero at the
 * straight edge. Coefficients are the publicly reverse-
 * engineered SwiftUI/Core Animation continuous-corner constants
 * (CGPath export reconstruction, cuberoot.me/dev/continuous-
 * corners; Liam Rosenfeld's extracted constants 1.528665,
 * 1.08849296, 0.86840694, 0.63149379, 0.07491139, 0.37282383,
 * 0.16905956), normalised by Apple's 1.528665 extent factor so
 * the extent is 1.0x the nominal radius here instead of
 * 1.528665x. Segment proportions are otherwise unchanged.
 * Diagonal inset is therefore 0.1907r (fuller than a circular
 * corner's 0.2929r at the same extent - the continuous
 * character), while straight edges, pill ends and nested gaps
 * keep the exact geometry the nominal radii describe.
 *
 * Concentric nesting (1.4.46) holds on nominal radii: inner
 * radius = outer radius - padding, continuous on both layers,
 * sampled minimum gap = the padding, never pinched (unit-
 * tested). Strip buttons: one uniform radius on all four
 * corners, r25 = card 30 - top inset 5, extent 25dp horizontal
 * capped at 14dp vertical, sampled gap to the card corner
 * 5.06dp >= the 5dp top inset. Queue circles, privacy dots and
 * avatars stay exact circles; notch top / sheet bottom square.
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
     * Strip button radius: one uniform continuous radius on all
     * four corners = card radius - top inset (30 - 5 = 25dp).
     * Extent 25dp horizontal, capped at half the 28dp button
     * height vertically; sampled minimum gap to the card corner
     * is 5.06dp, never below the 5dp top inset, no corner
     * special. Landscape inherits it by rotation, identical.
     */
    fun stripButtonRadius(cardRadius: Float, topInset: Float): Float =
        nested(cardRadius, topInset)

    /** Artwork semantic radius (~22% of size). */
    fun artwork(size: Float): Float = size * 0.22f
}

/** SwiftUI-continuous corner curve constants (see [CornerRadius]). */
object ContinuousCorner {
    /** Apple's published-by-reverse-engineering extent factor. */
    const val APPLE_EXTENT_FACTOR = 1.528665f

    /** Corner extent along an edge = nominal radius exactly. */
    const val EXTENT_FACTOR = 1f

    /** Diagonal inset as a fraction of the nominal radius. */
    const val DIAGONAL_INSET = 0.19069379f

    /**
     * Three cubic segments per corner in the unit frame: curve
     * from (0,1) to (1,0), corner at the origin. Per segment:
     * control1 x,y, control2 x,y, end x,y. Apple coefficients
     * divided by [APPLE_EXTENT_FACTOR].
     */
    val SEGMENTS = floatArrayOf(
        0f, 0.71205461f, 0f, 0.56808191f, 0.04900445f, 0.41310149f,
        0.11059294f, 0.24388851f, 0.24388851f, 0.11059294f, 0.41310149f, 0.04900445f,
        0.56808191f, 0f, 0.71205461f, 0f, 1f, 0f,
    )

    /** Corner extent for [radius], capped at [maxExtent] (half side). */
    fun extent(radius: Float, maxExtent: Float): Float =
        minOf(EXTENT_FACTOR * radius.coerceAtLeast(0f), maxExtent.coerceAtLeast(0f))

    /** Diagonal inset of an uncapped corner. */
    fun diagonalInset(radius: Float): Float = DIAGONAL_INSET * radius
}
