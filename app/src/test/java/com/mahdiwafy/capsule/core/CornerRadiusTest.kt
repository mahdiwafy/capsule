package com.mahdiwafy.capsule.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

class CornerRadiusTest {
    @Test fun nestedIsOuterMinusPadding() {
        assertEquals(22f, CornerRadius.nested(34f, 12f), 0f) // panel info card
        assertEquals(27f, CornerRadius.nested(32f, 5f), 0f) // tab bar indicator
        assertEquals(8f, CornerRadius.nested(10f, 2f), 0f) // segmented thumb
        // Action button: true concentric 34-14=20 nominal, no
        // pill cap any more - the continuous extent caps instead.
        assertEquals(20f, CornerRadius.nested(34f, 14f), 0f)
    }

    @Test fun nestedNeverNegative() {
        assertEquals(0f, CornerRadius.nested(16f, 20f), 0f)
        assertEquals(0f, CornerRadius.nested(0f, 12f), 0f)
    }

    @Test fun pillIsExactlyHalfHeight() {
        assertEquals(16f, CornerRadius.pill(32f), 0f) // reply chip
        assertEquals(22f, CornerRadius.pill(44f), 0f) // input row
        assertEquals(6.5f, CornerRadius.pill(13f), 0f) // volume track
    }

    @Test fun semanticScale() {
        assertEquals(34f, CornerRadius.expandedCard(1f), 0f)
        assertEquals(22f, CornerRadius.panelInfoCard(), 0f)
        assertEquals(9.68f, CornerRadius.artwork(44f), 0.01f)
    }

    // ---- continuous standard (1.4.48) ----

    @Test fun smoothingExtentIsSixtyPercent() {
        assertEquals(0.6f, ContinuousCorner.SMOOTHING, 0f)
        // Uncapped extent = 1.6 x radius.
        assertEquals(48f, ContinuousCorner.extent(30f, 500f), 0.001f)
        assertEquals(54.4f, ContinuousCorner.extent(34f, 500f), 0.001f)
        // Capped at half the side (pill end / short axis).
        assertEquals(14f, ContinuousCorner.extent(25f, 14f), 0f)
        assertEquals(0f, ContinuousCorner.extent(0f, 14f), 0f)
    }

    @Test fun diagonalInsetMatchesCircularCorner() {
        // Same visual roundness as the radius it replaces:
        // diagonal inset = r(1 - 1/sqrt2).
        for (r in listOf(8f, 16f, 22f, 30f, 34f)) {
            assertEquals(
                r * (1f - 1f / sqrt(2f)),
                ContinuousCorner.diagonalInset(r), 0.01f)
        }
    }

    /** Superellipse corner points, corner at origin, extents ex/ey. */
    private fun cornerPoints(ex: Float, ey: Float): List<Pair<Float, Float>> {
        val a = 2.0 / ContinuousCorner.EXPONENT
        return (0..200).map { i ->
            val t = i / 200.0 * Math.PI / 2
            (ex - ex * sin(t).pow(a)).toFloat() to
                (ey - ey * cos(t).pow(a)).toFloat()
        }
    }

    private fun minGap(
        outer: List<Pair<Float, Float>>,
        inner: List<Pair<Float, Float>>,
    ): Float = inner.minOf { q ->
        outer.minOf { o -> hypot(q.first - o.first, q.second - o.second) }
    }

    @Test fun nestedContinuousGapNeverPinches() {
        // Concentric nominal radii, continuous both layers:
        // sampled minimum gap >= 97.5% of the padding.
        for ((outerR, pad) in listOf(34f to 12f, 32f to 5f, 30f to 5f, 16f to 5f, 10f to 2f)) {
            val outer = cornerPoints(
                ContinuousCorner.extent(outerR, 500f),
                ContinuousCorner.extent(outerR, 500f))
            val innerR = CornerRadius.nested(outerR, pad)
            val inner = cornerPoints(
                ContinuousCorner.extent(innerR, 500f),
                ContinuousCorner.extent(innerR, 500f),
            ).map { (x, y) -> x + pad to y + pad }
            val gap = minGap(outer, inner)
            assertTrue("r$outerR pad$pad gap $gap", gap >= pad * 0.975f)
            assertTrue("r$outerR pad$pad gap $gap", gap <= pad * 1.01f)
        }
    }

    @Test fun stripButtonUniformRadiusKeepsTopInsetGap() {
        // 264dp card r30, button 84x28 at end margin 13, top
        // inset 5. Uniform continuous r25 on all four corners
        // (1.4.48) replaces the 1.4.47 elliptical outer-top
        // corner: sampled minimum gap to the card corner is
        // the 5dp top inset, never pinched.
        assertEquals(25f, CornerRadius.stripButtonRadius(30f, 5f), 0f)
        val card = cornerPoints(48f, 48f) +
            (0..60).map { 48f + it to 0f } + (0..60).map { 0f to 48f + it }
        val r = CornerRadius.stripButtonRadius(30f, 5f)
        val btn = cornerPoints(
            ContinuousCorner.extent(r, 42f), // half button width
            ContinuousCorner.extent(r, 14f), // half button height
        ).map { (x, y) -> x + 13f to y + 5f }
        val gap = minGap(card, btn)
        assertTrue("strip gap $gap", gap >= 4.95f)
        assertTrue("strip gap $gap", gap <= 5.05f)
    }
}
