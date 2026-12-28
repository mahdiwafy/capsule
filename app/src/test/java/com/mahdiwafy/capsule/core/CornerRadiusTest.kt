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

    // ---- Corner standard (1.4.50) ----

    @Test fun extentIsBlendFactor() {
        assertEquals(1.2f, ContinuousCorner.EXTENT_FACTOR, 0f)
        assertEquals(1.528665f, ContinuousCorner.APPLE_EXTENT_FACTOR, 0f)
        // Uncapped non-capsule extent = 1.2r (not r, 1.4.49;
        // not 1.529r raw Apple / 1.6r Figma, 1.4.48).
        assertEquals(36f, ContinuousCorner.extent(30f, 500f), 0.001f)
        assertEquals(40.8f, ContinuousCorner.extent(34f, 500f), 0.001f)
        // Capsule fade pulls extent back to exactly r.
        assertEquals(30f, ContinuousCorner.extent(30f, 500f, fade = 1f), 0.001f)
        // Capped at half the side (strip button short axis).
        assertEquals(14f, ContinuousCorner.extent(25f, 14f, fade = 1f), 0f)
        assertEquals(0f, ContinuousCorner.extent(0f, 14f), 0f)
    }

    @Test fun diagonalInsetEqualsCircular() {
        // The 1.4.49 failure: inset 0.1907r read square. Blend
        // at extent 1.2r restores circular's 0.2929r exactly.
        for (r in listOf(8f, 16f, 22f, 30f, 34f)) {
            assertEquals(0.29289322f * r, ContinuousCorner.diagonalInset(r), 0.01f)
        }
        val pts = cornerPoints(
            ContinuousCorner.extent(30f, 500f),
            ContinuousCorner.extent(30f, 500f))
        val diag = pts.minByOrNull { kotlin.math.abs(it.first - it.second) }!!
        assertEquals(ContinuousCorner.diagonalInset(30f), diag.first, 0.05f)
        assertEquals(ContinuousCorner.diagonalInset(30f), diag.second, 0.05f)
    }

    @Test fun capsuleSurfacesAreExactCircular() {
        // Pill ends: radius = half the short side -> fade 1,
        // segments = circular arc, extent factor 1.
        assertEquals(1f, ContinuousCorner.capsuleFade(18.5f, 37f), 0f) // island pill
        assertEquals(1f, ContinuousCorner.capsuleFade(27f, 54f), 0f) // tab indicator
        assertEquals(1f, ContinuousCorner.capsuleFade(25f, 28f), 0f) // strip button
        assertEquals(1f, ContinuousCorner.capsuleFade(19f, 38f), 0f) // pill button
        for (i in 0 until 18) {
            assertEquals(
                ContinuousCorner.CIRCULAR_SEGMENTS[i],
                ContinuousCorner.segment(i, 1f), 0f)
        }
        // Card surfaces stay continuous (fade 0).
        assertEquals(0f, ContinuousCorner.capsuleFade(34f, 120f), 0f) // expanded
        assertEquals(0f, ContinuousCorner.capsuleFade(16f, 90f), 0f) // section
        assertEquals(0f, ContinuousCorner.capsuleFade(10f, 36f), 0f) // segmented
        // Fade is monotonic through the morph range.
        var prev = -1f
        for (r in 20..37) {
            val f = ContinuousCorner.capsuleFade(r / 2f, 37f)
            assertTrue(f >= prev); prev = f
        }
    }

    /** Blend three-cubic corner points, corner at origin, extents ex/ey. */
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
        // sampled minimum gap within 1.5% of the padding (never
        // visibly pinched; 1.4.49 diagonal gap was +14.5%).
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
            assertTrue("r$outerR pad$pad gap $gap", gap >= pad * 0.985f)
            assertTrue("r$outerR pad$pad gap $gap", gap <= pad * 1.01f)
        }
    }

    @Test fun stripButtonSemicircleKeepsInsetGap() {
        // 1.4.51: 264dp card r30 continuous blend, button 80x30
        // at end margin 15, inset 4. Radius = half the height
        // (r15), ends true semicircles (extent 15x15). The
        // 1.4.50 concentric r25 capped vertical extent at 14
        // while horizontal stayed 25 — quarter-ellipse corners,
        // read as a stretched ellipse on Wafy's phone.
        // Sampled minimum gap to the blend card corner is
        // 3.74dp vs the 4dp inset (the blend corner is fuller
        // than circular, so a true semicircle sits 0.26dp
        // closer diagonally — sub-pixel, never a visible
        // pinch). Landscape identical.
        assertEquals(15f, CornerRadius.pill(30f), 0f)
        assertEquals(1f, ContinuousCorner.capsuleFade(15f, 30f), 0f)
        assertEquals(15f, ContinuousCorner.extent(15f, 500f, 1f), 0f)
        val card = cornerPoints(
            ContinuousCorner.extent(30f, 500f),
            ContinuousCorner.extent(30f, 500f),
        ) + (0..60).map { 36f + it to 0f } + (0..60).map { 0f to 36f + it }
        val seg = ContinuousCorner.CIRCULAR_SEGMENTS
        val btn = mutableListOf<Pair<Float, Float>>()
        var p0 = 0f to 1f
        var i = 0
        while (i < seg.size) {
            val c1 = seg[i] to seg[i + 1]
            val c2 = seg[i + 2] to seg[i + 3]
            val end = seg[i + 4] to seg[i + 5]
            for (k in 0..100) {
                if (k == 0 && btn.isNotEmpty()) continue
                val t = k / 100f; val u = 1f - t
                val x = u * u * u * p0.first + 3 * u * u * t * c1.first +
                    3 * u * t * t * c2.first + t * t * t * end.first
                val y = u * u * u * p0.second + 3 * u * u * t * c1.second +
                    3 * u * t * t * c2.second + t * t * t * end.second
                btn.add(x * 15f + 15f to y * 15f + 4f)
            }
            p0 = end; i += 6
        }
        val gap = minGap(card, btn)
        assertTrue("strip gap $gap", gap >= 3.7f)
        assertTrue("strip gap $gap", gap <= 3.85f)
    }
}
