package com.mahdiwafy.capsule.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class CornerRadiusTest {
    @Test fun nestedIsOuterMinusPadding() {
        assertEquals(22f, CornerRadius.nested(34f, 12f), 0f) // panel info card
        assertEquals(27f, CornerRadius.nested(32f, 5f), 0f) // tab bar indicator
        assertEquals(8f, CornerRadius.nested(10f, 2f), 0f) // segmented thumb
        // Action button: true concentric 34-14=20 nominal; the
        // extent (= radius) caps at half the short side instead.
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

    // ---- SwiftUI-continuous standard (1.4.49) ----

    @Test fun extentIsNominalRadiusExactly() {
        assertEquals(1f, ContinuousCorner.EXTENT_FACTOR, 0f)
        assertEquals(1.528665f, ContinuousCorner.APPLE_EXTENT_FACTOR, 0f)
        // Uncapped extent = radius (not 1.6r Figma, 1.4.48).
        assertEquals(30f, ContinuousCorner.extent(30f, 500f), 0.001f)
        assertEquals(34f, ContinuousCorner.extent(34f, 500f), 0.001f)
        // Capped at half the side (pill end / short axis).
        assertEquals(14f, ContinuousCorner.extent(25f, 14f), 0f)
        assertEquals(0f, ContinuousCorner.extent(0f, 14f), 0f)
    }

    @Test fun diagonalInsetIsAppleCurveNormalised() {
        // Apple coefficients normalised to extent = radius:
        // diagonal point 0.1907r from each edge (fuller than a
        // circular corner's 0.2929r at the same extent).
        for (r in listOf(8f, 16f, 22f, 30f, 34f)) {
            assertEquals(0.19069379f * r, ContinuousCorner.diagonalInset(r), 0.01f)
        }
        // Sampled curve passes through the diagonal point.
        val pts = cornerPoints(30f, 30f)
        val diag = pts.minByOrNull { kotlin.math.abs(it.first - it.second) }!!
        assertEquals(ContinuousCorner.diagonalInset(30f), diag.first, 0.05f)
        assertEquals(ContinuousCorner.diagonalInset(30f), diag.second, 0.05f)
    }

    /** Apple three-cubic corner points, corner at origin, extents ex/ey. */
    private fun cornerPoints(ex: Float, ey: Float): List<Pair<Float, Float>> {
        val seg = ContinuousCorner.SEGMENTS
        val pts = mutableListOf<Pair<Float, Float>>()
        var p0 = 0f to 1f
        var i = 0
        while (i < seg.size) {
            val c1 = seg[i] to seg[i + 1]
            val c2 = seg[i + 2] to seg[i + 3]
            val end = seg[i + 4] to seg[i + 5]
            for (k in 0..100) {
                if (k == 0 && pts.isNotEmpty()) continue
                val t = k / 100f; val u = 1f - t
                val x = u * u * u * p0.first + 3 * u * u * t * c1.first +
                    3 * u * t * t * c2.first + t * t * t * end.first
                val y = u * u * u * p0.second + 3 * u * u * t * c1.second +
                    3 * u * t * t * c2.second + t * t * t * end.second
                pts.add(x * ex to y * ey)
            }
            p0 = end; i += 6
        }
        return pts
    }

    private fun minGap(
        outer: List<Pair<Float, Float>>,
        inner: List<Pair<Float, Float>>,
    ): Float = inner.minOf { q ->
        outer.minOf { o -> hypot(q.first - o.first, q.second - o.second) }
    }

    @Test fun nestedContinuousGapNeverPinches() {
        // Concentric nominal radii, continuous both layers:
        // sampled minimum gap = the padding, never pinched.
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
            assertTrue("r$outerR pad$pad gap $gap", gap >= pad * 0.995f)
            assertTrue("r$outerR pad$pad gap $gap", gap <= pad * 1.01f)
        }
    }

    @Test fun stripButtonUniformRadiusKeepsTopInsetGap() {
        // 264dp card r30, button 84x28 at end margin 13, top
        // inset 5. Uniform SwiftUI-continuous r25 on all four
        // corners (extent 25 horizontal, capped 14 vertical):
        // sampled minimum gap to the card corner >= 5dp top
        // inset, never pinched, button no longer reads square.
        assertEquals(25f, CornerRadius.stripButtonRadius(30f, 5f), 0f)
        val card = cornerPoints(30f, 30f) +
            (0..60).map { 30f + it to 0f } + (0..60).map { 0f to 30f + it }
        val r = CornerRadius.stripButtonRadius(30f, 5f)
        val btn = cornerPoints(
            ContinuousCorner.extent(r, 42f), // half button width
            ContinuousCorner.extent(r, 14f), // half button height
        ).map { (x, y) -> x + 13f to y + 5f }
        val gap = minGap(card, btn)
        assertTrue("strip gap $gap", gap >= 4.95f)
        assertTrue("strip gap $gap", gap <= 5.15f)
    }
}
