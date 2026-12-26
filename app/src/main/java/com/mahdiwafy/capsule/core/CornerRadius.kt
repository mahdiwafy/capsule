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

    /** Artwork semantic radius (~22% of size). */
    fun artwork(size: Float): Float = size * 0.22f
}
