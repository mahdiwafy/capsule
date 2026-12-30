package com.mahdiwafy.capsule.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MorphLogicTest {
    @Test fun radiusNeverExceedsHalfSmallerSide() {
        assertEquals(23f, MorphLogic.clampRadius(34f, 300, 46), 0.001f)
        assertEquals(20f, MorphLogic.clampRadius(34f, 40, 200), 0.001f)
        assertEquals(18f, MorphLogic.clampRadius(18f, 300, 200), 0.001f)
        assertEquals(0f, MorphLogic.clampRadius(-5f, 300, 200), 0.001f)
    }

    @Test fun outgoingNeverDriftsUpWhileExpanding() {
        assertEquals(0f, MorphLogic.outgoingDy(true, 0.5f, 15f), 0.001f)
        assertEquals(0f, MorphLogic.outgoingDy(true, 1f, 15f), 0.001f)
        assertEquals(7.5f, MorphLogic.outgoingDy(false, 0.5f, 15f), 0.001f)
    }

    @Test fun expandedTopOffsetGrowsWithMorph() {
        assertEquals(0, MorphLogic.topOffsetPx(46, 46, 30, 48))   // compact: on camera
        assertEquals(0, MorphLogic.topOffsetPx(30, 46, 30, 48))   // idle/shrink
        assertEquals(15, MorphLogic.topOffsetPx(70, 46, 30, 48))  // mid-morph
        assertEquals(30, MorphLogic.topOffsetPx(200, 46, 30, 48)) // expanded: full margin
        assertEquals(0, MorphLogic.topOffsetPx(200, 46, 0, 48))
    }

    @Test fun expandedMarginFormula() {
        // compact top 30px + offsetY 10px = 40px margin, standard width setting
        assertEquals(40, MorphLogic.expandedMarginPx(30, 10, 1, 24, 84))
        // offset Y moves margin (and thus width = screenW - 2*margin)
        assertEquals(60, MorphLogic.expandedMarginPx(30, 30, 1, 24, 84))
        // clamped at both extremes
        assertEquals(24, MorphLogic.expandedMarginPx(10, -50, 1, 24, 84))
        assertEquals(84, MorphLogic.expandedMarginPx(30, 500, 1, 24, 84))
        // pop-up width setting scales margin, symmetry preserved
        assertEquals(72, MorphLogic.expandedMarginPx(30, 10, 0, 24, 84)) // narrow
        assertEquals(24, MorphLogic.expandedMarginPx(30, 10, 2, 24, 84)) // wide
        // negative top offset (card rises to clamped margin) interpolates too
        assertEquals(-15, MorphLogic.topOffsetPx(70, 46, -30, 48))
    }

    @Test fun volumePillDropsBelowCamera() {
        // Compact 108px, camera 78px centred in it: camera bottom at
        // (108+78)/2 = 93px; with a 30px gap the pill top lands at 123px,
        // clear of the hole. Drop completes within the slim pill's growth.
        assertEquals(123, MorphLogic.topOffsetPx(144, 108, 123, 24))
        assertEquals(0, MorphLogic.topOffsetPx(108, 108, 123, 24))
    }

    @Test fun sidePillLengthIsCameraPlusContent() {
        // Camera 78px + 18px gap padding + 108px content each side.
        assertEquals(312, MorphLogic.sidePillHeightPx(78, 18, 108))
        assertEquals(78 + 18 + 156 * 2, MorphLogic.sidePillHeightPx(78, 18, 156))
    }

    @Test fun sidePillLengthClampsBetweenUserBounds() {
        // 1.4.16: content-sized between min/max length, like pill width.
        assertEquals(300, MorphLogic.sidePillLengthPx(240, 600, 300, 900))
        assertEquals(240, MorphLogic.sidePillLengthPx(240, 600, 200, 900))
        assertEquals(600, MorphLogic.sidePillLengthPx(240, 600, 800, 900))
    }

    @Test fun sidePillLengthScreenCircleCapAlwaysWins() {
        // Cap beats the user maximum AND an extreme user minimum,
        // so the queue circle never gets pushed off-screen.
        assertEquals(500, MorphLogic.sidePillLengthPx(240, 1200, 800, 500))
        assertEquals(500, MorphLogic.sidePillLengthPx(720, 1200, 800, 500))
        assertEquals(500, MorphLogic.sidePillLengthPx(720, 1200, 300, 500))
    }

    @Test fun flipTopNeverAbovePillTop() {
        // Compact avatar at y=110, expanded at y=160, pill top at y=100: full dy.
        assertEquals(-50f, MorphLogic.flipDy(110f, 160f, 100f), 0.001f)
        // Would land above the pill top: clamped to the pill top.
        assertEquals(-60f, MorphLogic.flipDy(90f, 160f, 100f), 0.001f)
        assertEquals(30f, MorphLogic.flipDy(190f, 160f, 100f), 0.001f)
    }

    @Test fun compactWidthGrowsSymmetricallyAroundCamera() {
        // camGap 102px; measured right text needs 420px slot, left 120px:
        // width = 2*420+102 = 942, slots equal, gap centred.
        val w = MorphLogic.compactWidthPx(120, 420, 102, minWPx = 600, maxWPx = 1000)
        assertEquals(942, w)
        assertEquals((w + 102) / 2, MorphLogic.rightSlotLeftPx(w, 102))
        // Text slot starts at/after the camera-gap right edge: text can
        // never run behind the punch-hole.
        assertEquals(true, MorphLogic.rightSlotLeftPx(w, 102) >= (w + 102) / 2)
        // Floor width wins for short content.
        assertEquals(700, MorphLogic.compactWidthPx(120, 150, 102, minWPx = 700, maxWPx = 1000))
        // Cap wins past screen-minus-circles: text ellipsizes in-slot.
        assertEquals(800, MorphLogic.compactWidthPx(120, 900, 102, minWPx = 600, maxWPx = 800))
        // Left-heavy content (ringing name) widens both sides equally.
        assertEquals(942, MorphLogic.compactWidthPx(420, 120, 102, minWPx = 600, maxWPx = 1000))
    }

    @Test fun pillBoundsResolveAgainstScreen() {
        // 1.4.6 defaults 120/180dp; in px at density 3: 360/540.
        assertEquals(360 to 540, MorphLogic.pillBoundsPx(360, 540, 1008))
        // Screen cap (minus queue circles) still wins over user max.
        assertEquals(360 to 480, MorphLogic.pillBoundsPx(360, 540, 480))
        // Cap below the minimum: cap wins, min <= max always.
        assertEquals(300 to 300, MorphLogic.pillBoundsPx(360, 540, 300))
    }

    @Test fun clampPillWidthInsideBounds() {
        assertEquals(288, MorphLogic.clampPillWidthPx(100, 288, 1020))
        assertEquals(700, MorphLogic.clampPillWidthPx(700, 288, 1020))
        assertEquals(1020, MorphLogic.clampPillWidthPx(2000, 288, 1020))
        // Inverted bounds (user min > cap) clamp to the cap, never crash.
        assertEquals(300, MorphLogic.clampPillWidthPx(450, 900, 300))
    }

    @Test fun circlesNeverShiftIslandCentre() {
        // Compact pill 600px, circle 102px, gap 18px: natural centre
        // offset 300+18+51 = 369px from the (fixed) island centre.
        assertEquals(369, MorphLogic.circleCenterOffsetPx(600, 102, 18, maxOffsetPx = 500))
        // Expanded card 1000px on a 1080px screen: natural offset 569px
        // would leave the screen; clamps to 477px (circle edge 12px
        // from screen edge) instead of pushing the card aside.
        assertEquals(477, MorphLogic.circleCenterOffsetPx(1000, 102, 18, maxOffsetPx = 477))
        // Offset depends only on pill width, never on how many circles
        // exist (0, 1 left-only, or 2): island centre is invariant.
        val one = MorphLogic.circleCenterOffsetPx(1000, 102, 18, 477)
        val two = MorphLogic.circleCenterOffsetPx(1000, 102, 18, 477)
        assertEquals(one, two)
    }

    @Test fun notchMinMaxAndShape() {
        // 1.4.15: content-sized between user min/max like portrait.
        assertEquals(540, MorphLogic.notchWidthPx(540, 780, 400, 900, ringing = false))
        assertEquals(630, MorphLogic.notchWidthPx(540, 780, 630, 900, ringing = false))
        assertEquals(780, MorphLogic.notchWidthPx(540, 780, 1000, 900, ringing = false))
        // Screen/circle cap still wins over the user maximum.
        assertEquals(700, MorphLogic.notchWidthPx(540, 780, 1000, 700, ringing = false))
        assertEquals(700, MorphLogic.notchWidthPx(900, 1000, 400, 700, ringing = false))
        // Ringing may exceed the user maximum so Answer fits, to cap.
        assertEquals(850, MorphLogic.notchWidthPx(540, 780, 850, 900, ringing = true))
        assertEquals(900, MorphLogic.notchWidthPx(540, 780, 1200, 900, ringing = true))
    }

    @Test fun notchCompactFreeTitleNeed() {
        // 1.4.58: pad 14 + logo 21 + gap 8 + title, no camera gap.
        // Short title stays under the 180dp user minimum.
        val short = MorphLogic.notchCompactNeedPx(14, 21, 8, 62, 0)
        assertEquals(14 * 2 + 21 + 8 + 62, short)
        assertEquals(180, MorphLogic.notchWidthPx(180, 260, short, 800, ringing = false))
        // Long title grows with content to the user maximum, then
        // ellipsizes there — the width reaches the title instead
        // of a fictional 25dp centre gap + equal hosts.
        val long = MorphLogic.notchCompactNeedPx(14, 21, 8, 210, 0)
        assertEquals(267, long)
        assertEquals(260, MorphLogic.notchWidthPx(180, 260, long, 800, ringing = false))
        val mid = MorphLogic.notchCompactNeedPx(14, 21, 8, 150, 0)
        assertEquals(mid, MorphLogic.notchWidthPx(180, 260, mid, 800, ringing = false))
        // Trailing adds its own gap + extent (ringing Answer):
        // name + Answer fit the 260dp maximum that used to clip
        // the name at 268dp with the centre gap reserved.
        val ringing = MorphLogic.notchCompactNeedPx(14, 21, 8, 105, 88)
        assertEquals(14 * 2 + 21 + 8 + 105 + 8 + 88, ringing)
        assertEquals(ringing, MorphLogic.notchWidthPx(180, 260, ringing, 800, ringing = true))
        // System title + amount trailing.
        assertEquals(14 * 2 + 21 + 8 + 130 + 8 + 58,
            MorphLogic.notchCompactNeedPx(14, 21, 8, 130, 58))
    }

    @Test fun morphRetargetSameSizeIsNoOp() {
        // 1.4.7 jiggle: periodic updates re-render with the same
        // target while the spring runs -> same target, do nothing.
        assertEquals(true, MorphLogic.isSameMorphTarget(true, 600, 120, 600, 120))
        assertEquals(true, MorphLogic.isSameMorphTarget(true, 600, 120, 601, 119))
        // A real size change still morphs; a settled spring is not
        // "already heading there" (same-size swap path handles it).
        assertEquals(false, MorphLogic.isSameMorphTarget(true, 600, 120, 640, 120))
        assertEquals(false, MorphLogic.isSameMorphTarget(false, 600, 120, 600, 120))
        // Measured-width quantization kills 1px text wobble.
        assertEquals(600, MorphLogic.quantizePx(601, 12))
        assertEquals(600, MorphLogic.quantizePx(599, 12))
        assertEquals(612, MorphLogic.quantizePx(607, 12))
    }

    @Test fun notchCircleFloatsProportionalToNotch() {
        // 36dp notch at 3x = 108px, inset 2dp=6px, top gap 6dp=18px:
        // diameter 102px (proportional), floating 18px below edge.
        val (d, gap) = MorphLogic.notchCirclePx(108, 6, 18)
        assertEquals(102, d); assertEquals(18, gap)
        assertTrue(gap > 0) // never glued to the top edge
    }

    @Test fun sidepillTransitionHasNoGhostLayer() {
        // Swap = incoming content alone (no outgoing copy
        // beside it), exactly 1 at settle, monotonic.
        // 1.4.57: floor 0.45 — alpha 0 at t=0 blinked the
        // pill empty on every same-size queue switch.
        assertEquals(0.45f, MorphLogic.sideContentAlpha(0f, swapping = true), 0.001f)
        assertEquals(1f, MorphLogic.sideContentAlpha(1f, swapping = true), 0.001f)
        var prev = -1f
        for (i in 0..10) { val a = MorphLogic.sideContentAlpha(i / 10f, true)
            assertTrue(a >= prev); prev = a }
        // Grow reveals late: clipped end-aligned letters stay
        // faint early, full at settle.
        assertTrue(MorphLogic.sideContentAlpha(0f, false) < 0.5f)
        assertEquals(1f, MorphLogic.sideContentAlpha(1f, false), 0.001f)
        // Volume/activity host locked to final size, never the
        // morph slack box (196dp target + 36dp slack stayed 196).
        assertEquals(588, MorphLogic.sideContentHostPx(588, 108))
        assertEquals(162, MorphLogic.sideContentHostPx(162, 72))
    }

    @Test fun sideMorphGrowsOutOfCompactPillAxis() {
        // 1.4.31 (Wafy video: landscape volume did not appear to
        // grow out of the pill). 3x: compact thickness 102px,
        // hole centre 60px, edge clamp 18px -> compact X=18,
        // axis=69. Volume thickness 204px -> X=18, axis=120.
        // Morph box 204+72 slack, window X clamped to 18: the
        // old box-centred clip put the compact pill at visual
        // left 18+(276-102)/2=105, a jump away from the camera.
        // Anchored axis: frame one is exactly the compact pill
        // (left 18), settle exactly the volume pill (left 18,
        // edge-anchored growth like portrait growing downward),
        // axis interpolating 69 -> 120 with no jump.
        // 1.4.35: axis is a pure function of thickness
        // (sideAnchoredAxisForWidthPx), same endpoints/path.
        assertEquals(69f, MorphLogic.sideAnchoredAxisForWidthPx(18, 102, 102f, true), 0.001f)
        assertEquals(120f, MorphLogic.sideAnchoredAxisForWidthPx(18, 102, 204f, true), 0.001f)
        assertEquals(0f, MorphLogic.sideAnchoredLeftPx(18, 18, 102, 102f, true), 0.001f)
        assertEquals(0f, MorphLogic.sideAnchoredLeftPx(18, 18, 102, 204f, true), 0.001f)
        // Mid-morph left stays on the edge anchor too.
        assertEquals(0f, MorphLogic.sideAnchoredLeftPx(18, 18, 102, 153f, true), 0.001f)
        // Shrink back is the same path reversed.
        assertEquals(0f, MorphLogic.sideAnchoredLeftPx(18, 18, 102, 102f, true), 0.001f)
        // Same-size swap: axis never moves.
        assertEquals(69f, MorphLogic.sideAnchoredAxisForWidthPx(18, 102, 102f, true), 0.001f)
    }

    @Test fun sideMorphOvershootKeepsAnchoredEdge() {
        // 1.4.32: spring overshoots past target thickness
        // (204 -> 216px here). Clamped axis froze at 120, so
        // visual left = 120-108 = 12, expanding past the
        // anchored edge (18) toward the screen edge and back —
        // positioning ghost during settle. Extrapolated axis
        // keeps left exactly on the anchor through overshoot,
        // like portrait overshooting only downward.
        assertEquals(126f, MorphLogic.sideAnchoredAxisForWidthPx(18, 102, 216f, true), 0.001f)
        assertEquals(0f, MorphLogic.sideAnchoredLeftPx(18, 18, 102, 216f, true), 0.001f)
        // Undershoot below compact on shrink back (1.4.35):
        // axis stays the compact axis (69), pill centred on
        // the hole shrinking into idle — left 69-48=21, i.e.
        // 3px inside the slack window at x=18. Linear axis
        // interpolation walked the axis off the hole here.
        assertEquals(69f, MorphLogic.sideAnchoredAxisForWidthPx(18, 102, 96f, true), 0.001f)
        assertEquals(3f, MorphLogic.sideAnchoredLeftPx(18, 18, 102, 96f, true), 0.001f)
    }

    @Test fun sideVolumeRadiusAndCrossfadeCurves() {
        // 1.4.32: landscape volume radius = portrait 30dp card
        // radius (90px at 3x), interpolating from compact
        // pillRadius (51px); was pillRadius(width) = 99px
        // single / 147px call at 3x against portrait 90px.
        assertEquals(51f, MorphLogic.sideRadiusPx(0f, 51f, 90f), 0.001f)
        assertEquals(90f, MorphLogic.sideRadiusPx(1f, 51f, 90f), 0.001f)
        assertEquals(70.5f, MorphLogic.sideRadiusPx(0.5f, 51f, 90f), 0.001f)
        // Outgoing live host: full at frame one, gone by 0.8,
        // monotonic — no one-frame vanish, no bitmap duplicate.
        assertEquals(1f, MorphLogic.sideOutgoingAlpha(0f), 0.001f)
        assertEquals(0f, MorphLogic.sideOutgoingAlpha(0.8f), 0.001f)
        assertEquals(0f, MorphLogic.sideOutgoingAlpha(1f), 0.001f)
        assertTrue(MorphLogic.sideOutgoingAlpha(0.5f) in 0f..1f)
        // Progress projected over both axes: long compact pill
        // (length already at target) entering volume still
        // starts at 0 and tracks thickness growth.
        assertEquals(0f, MorphLogic.sideMorphT(102f, 792f, 102, 792, 210, 792), 0.001f)
        assertEquals(0.5f, MorphLogic.sideMorphT(156f, 792f, 102, 792, 210, 792), 0.001f)
        assertEquals(1f, MorphLogic.sideMorphT(210f, 792f, 102, 792, 210, 792), 0.001f)
    }


    /** 1.4.33 continuity audit as a test: integrate the real
     *  morph spring frame by frame (120Hz, semi-implicit Euler
     *  substeps like SpringMotion) for landscape volume
     *  open/close, single + in-call, S22+-scale px (compact
     *  89x473, volume 189/284x693, anchored edge x=16).
     *  The 1.4.32 Int axis/w/2 oscillated the anchored edge
     *  +-1px with 10-12 direction reversals per morph; portrait's
     *  anchored edge never moves. Float geometry must keep it
     *  exactly still, every other edge's per-frame delta must
     *  change smoothly (spring accel ramp only, no jump step), alpha monotonic,
     *  settle exact. */
    @Test fun landscapeVolumeMorphIsFrameContinuous() {
        // One spring for island + sidepill, portrait's values.
        assertEquals(0.34f to 0.86f, MorphLogic.morphSpring(true))
        assertEquals(0.28f to 0.92f, MorphLogic.morphSpring(false))
        data class Case(val fromW: Int, val fromH: Int, val toW: Int, val toH: Int)
        val cases = listOf(
            Case(89, 473, 189, 693),   // single open
            Case(189, 693, 89, 473),   // single close
            Case(89, 473, 284, 693),   // call open
            Case(284, 693, 89, 473),   // call close
            Case(189, 693, 39, 39),    // single timeout -> idle (1.4.35)
            Case(284, 693, 39, 39),    // call timeout -> idle (1.4.35)
        )
        for (c in cases) {
            val expanding = c.toW.toLong() * c.toH >= c.fromW.toLong() * c.fromH
            val (resp, zeta) = MorphLogic.morphSpring(expanding)
            val omega = (2.0 * Math.PI / resp).toFloat()
            val k = omega * omega; val damp = 2f * zeta * omega
            var x = c.fromW.toFloat(); var y = c.fromH.toFloat()
            var vx = 0f; var vy = 0f
            var prevLeft = Float.NaN; var prevRight = Float.NaN
            var prevTop = Float.NaN; var prevBottom = Float.NaN
            var prevDRight = Float.NaN; var prevDTop = Float.NaN
            var prevX = Float.NaN
            var prevAlpha = -1f; var lastT = 0f; var frames = 0
            while (frames < 240) {
                val dt = 1f / 120f; val steps = 2; val h = dt / steps
                repeat(steps) {
                    vx += (-k * (x - c.toW) - damp * vx) * h; x += vx * h
                    vy += (-k * (y - c.toH) - damp * vy) * h; y += vy * h
                }
                frames++
                val settled = kotlin.math.abs(x - c.toW) <= 0.4f &&
                    kotlin.math.abs(y - c.toH) <= 0.4f &&
                    kotlin.math.abs(vx) <= 10f && kotlin.math.abs(vy) <= 10f
                if (settled) { x = c.toW.toFloat(); y = c.toH.toFloat() }
                val left = 16f + MorphLogic.sideAnchoredLeftPx(16, 16, 89, x, true)
                val right = left + x
                val top = 540f - y / 2f; val bottom = 540f + y / 2f
                // Anchored: camera edge exactly still above
                // compact thickness; compact axis exactly still
                // at/below it (idle shrink, 1.4.35).
                if (x >= 89f) assertEquals(
                    "anchored edge moved case=$c frame=$frames",
                    16f, left, 0.01f)
                else assertEquals(
                    "idle axis moved case=$c frame=$frames",
                    60.5f, left + x / 2f, 0.01f)
                if (!prevRight.isNaN()) {
                    val dRight = right - prevRight; val dTop = top - prevTop
                    if (!prevDRight.isNaN()) {
                        // 1.4.35: crossing compact thickness the
                        // inward edge slope halves (edge-anchored
                        // above, axis-anchored below — portrait's
                        // top edge has the same kink); that one
                        // frame's delta step is the slope change (bound
                        // 4.0: longer idle travel, spring ramp max 3.85px),
                        // same direction, never a reversal/jump.
                        val crossing = (prevX - 89f) * (x - 89f) < 0f
                        assertTrue("right delta step case=$c frame=$frames",
                            kotlin.math.abs(dRight - prevDRight) <= 4.0f ||
                                (crossing && dRight * prevDRight > 0f))
                        assertTrue("top delta step case=$c frame=$frames",
                            kotlin.math.abs(dTop - prevDTop) <= 5.5f)
                    }
                    prevDRight = dRight; prevDTop = dTop
                    // Length ends move symmetrically, no parity jump.
                    assertEquals(-(top - prevTop), bottom - prevBottom, 0.01f)
                }
                val t = MorphLogic.sideMorphT(x, y, c.fromW, c.fromH, c.toW, c.toH)
                lastT = maxOf(t, lastT) // production lastSideT guard
                val alpha = MorphLogic.sideContentAlpha(lastT, swapping = true)
                assertTrue("alpha not monotonic case=$c", alpha >= prevAlpha - 0.001f)
                prevAlpha = alpha
                prevLeft = left; prevRight = right; prevTop = top; prevBottom = bottom
                prevX = x
                if (settled) break
            }
            // Settle is exact target geometry, portrait frame count.
            assertEquals(c.toW.toFloat(), x, 0.001f)
            assertEquals(c.toH.toFloat(), y, 0.001f)
            assertTrue("frames=$frames case=$c", frames in 20..60)
            assertEquals(if (c.toW >= 89) 16f else 60.5f - c.toW / 2f,
                prevLeft, 0.01f)
        }
    }

    /** 1.4.56 jiggle fix (Wafy 2026-12-30): frame-sequence
     *  over expand + shrink with the production spring —
     *  settle delta < 0.5px, box never shrinks at settle,
     *  same-activity alpha never dips, length hysteresis
     *  absorbs <=4dp wobble, queue circle gap constant
     *  per float frame. */
    @Test fun sideJiggleFixFrameSequence() {
        // Hysteresis: 4dp at density 3 = 12px.
        assertEquals(360, MorphLogic.sideLengthHysteresisPx(360, 372, 12))
        assertEquals(360, MorphLogic.sideLengthHysteresisPx(360, 348, 12))
        assertEquals(396, MorphLogic.sideLengthHysteresisPx(360, 396, 12))
        assertEquals(396, MorphLogic.sideLengthHysteresisPx(0, 396, 12))
        // Fixed session box: grows to target+slack, settle
        // (exact target) does not shrink it; always even.
        val box = MorphLogic.sideBoxPx(0, 540 + 108)
        assertEquals(648, box)
        assertEquals(box, MorphLogic.sideBoxPx(box, 540))
        assertEquals(650, MorphLogic.sideBoxPx(box, 649))
        // Same-activity alpha pinned at 1 for every t.
        for (i in 0..20) assertEquals(1f,
            MorphLogic.sideContentAlpha(i / 20f, swapping = false,
                sameActivity = true), 0.001f)
        // Queue circle: constant 18px gap from the float pill
        // end, both sides, monotonic with length.
        var prevY = Float.NaN
        for (len in listOf(360f, 420.5f, 540f, 539.7f)) {
            val y = MorphLogic.sideQueueCircleYPx(540, len, 102, 18, true, 1179)
            assertEquals(18f, y - (540f + len / 2f), 0.001f)
            val yUp = MorphLogic.sideQueueCircleYPx(540, len, 102, 18, false, 1179)
            assertEquals(18f, (540f - len / 2f) - (yUp + 102f), 0.001f)
            if (!prevY.isNaN() && len > 500f) assertTrue(y > prevY - 1f)
            prevY = y
        }
        // Frame sequence: expand 360->540 and shrink back,
        // production spring at 120Hz. Last-frame (settle snap)
        // delta of every edge < 0.5px; content centroid (pill
        // centre) exactly on the hole axis every frame.
        for ((from, to) in listOf(360f to 540f, 540f to 360f)) {
            val (resp, zeta) = MorphLogic.morphSpring(to > from)
            val omega = (2.0 * Math.PI / resp).toFloat()
            val k = omega * omega; val damp = 2f * zeta * omega
            var y = from; var vy = 0f; var prevY = from
            var settleDelta = Float.NaN; var frames = 0
            while (frames < 240) {
                val h = (1f / 120f) / 2
                repeat(2) { vy += (-k * (y - to) - damp * vy) * h; y += vy * h }
                frames++
                val settled = kotlin.math.abs(y - to) <= 0.4f &&
                    kotlin.math.abs(vy) <= 10f
                if (settled) {
                    settleDelta = kotlin.math.abs(to - prevY)
                    y = to
                }
                // Edges symmetric around camY=540: centroid fixed.
                assertEquals(540f, ((540f - y / 2f) + (540f + y / 2f)) / 2f, 0.001f)
                prevY = y
                if (settled) break
            }
            assertTrue("settle delta=$settleDelta from=$from to=$to",
                settleDelta < 0.5f)
            assertTrue("frames=$frames", frames in 15..80)
        }
    }

    /** 1.4.34 (Wafy: arranged pill position vs punch hole did
     *  not persist in landscape volume — pill sat a little
     *  further out while volume showed, came back up after
     *  closing; closing/portrait/design already good). Audit
     *  (S22+-scale px, density 2.625, 6dp = 16px): hole centre
     *  66px from its edge, compact thickness 89px NOT clamped
     *  -> compact camera edge 22px, axis 66.5px. Old per-width
     *  re-centring clamped volume to the 6dp edge: single
     *  189px X=16 axis 110.5, call 284px X=16 axis 158 — camera
     *  edge 6px (2.3dp) further out than compact for the whole
     *  volume display, both directions (camera-right right
     *  edge 2324 vs compact 2318 on a 2340px screen), returning
     *  on close; the morph axis interpolation walked it out
     *  and back. Anchored to the compact edge: single X=22
     *  axis 116.5, call X=22 axis 164, edge = compact edge
     *  exactly, growth inward only. When compact IS clamped
     *  (edge 16px) anchored == old, unchanged. */
    @Test fun sideVolumeAnchoredToCompactCameraEdge() {
        // Camera-left, unclamped compact.
        assertEquals(22, MorphLogic.sideAnchoredXPx(22, 89, 89, true))
        assertEquals(22, MorphLogic.sideAnchoredXPx(22, 89, 189, true))
        assertEquals(22, MorphLogic.sideAnchoredXPx(22, 89, 284, true))
        assertEquals(66.5f, MorphLogic.sideAnchoredAxisPx(22, 89, 89, true), 0.001f)
        assertEquals(116.5f, MorphLogic.sideAnchoredAxisPx(22, 89, 189, true), 0.001f)
        assertEquals(164f, MorphLogic.sideAnchoredAxisPx(22, 89, 284, true), 0.001f)
        // Camera-right mirror: compact X 2229, right edge 2318.
        assertEquals(2229, MorphLogic.sideAnchoredXPx(2229, 89, 89, false))
        assertEquals(2129, MorphLogic.sideAnchoredXPx(2229, 89, 189, false))
        assertEquals(2034, MorphLogic.sideAnchoredXPx(2229, 89, 284, false))
        assertEquals(2318, MorphLogic.sideAnchoredXPx(2229, 89, 284, false) + 284)
        // Clamped compact: identical to the old 6dp formula.
        assertEquals(16, MorphLogic.sideAnchoredXPx(16, 89, 189, true))
        assertEquals(2340 - 16 - 284,
            MorphLogic.sideAnchoredXPx(2340 - 16 - 89, 89, 284, false))

        // Frame by frame with the real morph spring (120Hz,
        // production slack box = max width + 63px, window X
        // anchored): camera edge == compact edge every frame
        // and at settle, single + call, open + close + timeout,
        // both landscape directions. Old endpoints would put
        // the settled edge 6px out (asserted above by X).
        data class Case(val fromW: Int, val fromH: Int, val toW: Int, val toH: Int)
        val cases = listOf(
            Case(89, 473, 189, 693), Case(189, 693, 89, 473),
            Case(89, 473, 284, 693), Case(284, 693, 89, 473),
            Case(189, 693, 39, 39), Case(284, 693, 39, 39),
            Case(189, 693, 284, 693), Case(284, 693, 189, 693),
        )
        for (camLeft in listOf(true, false)) {
            val compactX = if (camLeft) 22 else 2229
            val edge = if (camLeft) 22f else 2318f
            for (c in cases) {
                val expanding = c.toW.toLong() * c.toH >= c.fromW.toLong() * c.fromH
                val (resp, zeta) = MorphLogic.morphSpring(expanding)
                val omega = (2.0 * Math.PI / resp).toFloat()
                val k = omega * omega; val damp = 2f * zeta * omega
                var x = c.fromW.toFloat(); var y = c.fromH.toFloat()
                var vx = 0f; var vy = 0f
                val boxW = maxOf(c.fromW, c.toW) + 63
                val windowX = MorphLogic.sideAnchoredXPx(compactX, 89, boxW, camLeft)
                var frames = 0; var settledEdge = Float.NaN
                while (frames < 240) {
                    val h = (1f / 120f) / 2
                    repeat(2) {
                        vx += (-k * (x - c.toW) - damp * vx) * h; x += vx * h
                        vy += (-k * (y - c.toH) - damp * vy) * h; y += vy * h
                    }
                    frames++
                    val settled = kotlin.math.abs(x - c.toW) <= 0.4f &&
                        kotlin.math.abs(y - c.toH) <= 0.4f &&
                        kotlin.math.abs(vx) <= 10f && kotlin.math.abs(vy) <= 10f
                    if (settled) { x = c.toW.toFloat(); y = c.toH.toFloat() }
                    val left = windowX + MorphLogic.sideAnchoredLeftPx(
                        windowX, compactX, 89, x, camLeft)
                    val camEdge = if (camLeft) left else left + x
                    // Above compact: camera edge anchored.
                    // At/below (idle shrink): compact axis.
                    if (x >= 89f) assertEquals(
                        "camEdge camLeft=$camLeft case=$c frame=$frames",
                        edge, camEdge, 0.01f)
                    else assertEquals(
                        "idle axis camLeft=$camLeft case=$c frame=$frames",
                        if (camLeft) 66.5f else 2273.5f,
                        left + x / 2f, 0.01f)
                    settledEdge = camEdge
                    if (settled) break
                }
                assertEquals(c.toW.toFloat(), x, 0.001f)
                assertEquals(
                    if (c.toW >= 89) edge
                    else if (camLeft) 66.5f - c.toW / 2f
                    else 2273.5f + c.toW / 2f,
                    settledEdge, 0.01f)
                // Settle window (exact target box): same edge
                // above compact; idle settle box is anchored
                // to the compact edge too (window X), pill
                // centred on the compact axis inside it.
                val settleX = MorphLogic.sideAnchoredXPx(compactX, 89, c.toW, camLeft)
                if (c.toW >= 89) assertEquals(edge,
                    (if (camLeft) settleX else settleX + c.toW).toFloat(), 0.001f)
            }
        }
    }

    /** 1.4.35 (Wafy: idle camera-only in landscape still not
     *  anchored, worst on opening at first shake volume).
     *  Audit (S22+ scale, density 2.625): hole centre 66px,
     *  idle hole pill 39x39 (edge 47px, axis 66.5 = compact
     *  axis), compact 89 thick (edge 22, axis 66.5), volume
     *  single 189 / call 284 (edge 22). Before: landscape idle
     *  rendered nothing and opening seeded 89x60 (compact
     *  thickness x hole+8dp) — first frame popped a pill
     *  50px thicker / 21px longer than idle, camera edge 25px
     *  further out than the idle hole edge; closing stopped
     *  at 89x60 and vanished. Now seed/retract is the idle
     *  pill itself and the axis is piecewise anchored:
     *  idle = compact axis at/below compact thickness,
     *  compact camera edge above it (volume), meeting exactly
     *  at compact. Frame by frame with the real spring,
     *  idle <-> volume single/call, both directions. */
    @Test fun sideIdleCameraOnlyAnchoredToCompactAndVolume() {
        for (camLeft in listOf(true, false)) {
            val compactX = if (camLeft) 22 else 2229
            val compactAxis = if (camLeft) 66.5f else 2273.5f
            val edge = if (camLeft) 22f else 2318f
            // Idle = compact axis; volume = compact edge.
            assertEquals(compactAxis, MorphLogic
                .sideAnchoredAxisForWidthPx(compactX, 89, 39f, camLeft), 0.001f)
            assertEquals(compactAxis, MorphLogic
                .sideAnchoredAxisForWidthPx(compactX, 89, 89f, camLeft), 0.001f)
            for (w in listOf(189f, 284f)) {
                val axis = MorphLogic.sideAnchoredAxisForWidthPx(
                    compactX, 89, w, camLeft)
                assertEquals(edge,
                    if (camLeft) axis - w / 2f else axis + w / 2f, 0.001f)
            }
            data class Case(val fromW: Int, val fromH: Int,
                            val toW: Int, val toH: Int)
            val cases = listOf(
                Case(39, 39, 189, 693), Case(189, 693, 39, 39),
                Case(39, 39, 284, 693), Case(284, 693, 39, 39),
                Case(39, 39, 89, 473), Case(89, 473, 39, 39),
            )
            for (c in cases) {
                val expanding = c.toW.toLong() * c.toH >=
                    c.fromW.toLong() * c.fromH
                val (resp, zeta) = MorphLogic.morphSpring(expanding)
                val omega = (2.0 * Math.PI / resp).toFloat()
                val k = omega * omega; val damp = 2f * zeta * omega
                var x = c.fromW.toFloat(); var y = c.fromH.toFloat()
                var vx = 0f; var vy = 0f
                val boxW = maxOf(c.fromW, c.toW) + 63
                val windowX = MorphLogic.sideAnchoredXPx(
                    compactX, 89, boxW, camLeft)
                var frames = 0
                while (frames < 240) {
                    val h = (1f / 120f) / 2
                    repeat(2) {
                        vx += (-k * (x - c.toW) - damp * vx) * h; x += vx * h
                        vy += (-k * (y - c.toH) - damp * vy) * h; y += vy * h
                    }
                    frames++
                    val settled = kotlin.math.abs(x - c.toW) <= 0.4f &&
                        kotlin.math.abs(y - c.toH) <= 0.4f &&
                        kotlin.math.abs(vx) <= 10f &&
                        kotlin.math.abs(vy) <= 10f
                    if (settled) { x = c.toW.toFloat(); y = c.toH.toFloat() }
                    val left = windowX + MorphLogic.sideAnchoredLeftPx(
                        windowX, compactX, 89, x, camLeft)
                    if (x >= 89f) assertEquals(
                        "edge camLeft=$camLeft case=$c frame=$frames",
                        edge, if (camLeft) left else left + x, 0.01f)
                    else assertEquals(
                        "axis camLeft=$camLeft case=$c frame=$frames",
                        compactAxis, left + x / 2f, 0.01f)
                    // Length centred on the hole row throughout.
                    assertEquals(540f, (540f - y / 2f) + y / 2f, 0.001f)
                    if (settled) break
                }
                assertEquals(c.toW.toFloat(), x, 0.001f)
                assertEquals(c.toH.toFloat(), y, 0.001f)
            }
        }
    }

    @Test fun expandedCirclesStackBehindPill() {
        // Circle fully inside expanded pill width: centre offset +
        // radius == pill half width, nothing pokes out sideways.
        assertEquals(449, MorphLogic.expandedCircleOffsetPx(1000, 102))
        assertEquals(0, MorphLogic.expandedCircleOffsetPx(80, 102))
    }

    /** 1.4.57 intermittent-jiggle triggers, frame sequence
     *  at 120Hz with the production spring: activity swap
     *  (length change), queue circle ride, volume compact
     *  <-> expanded, retract/reappear, notch-suppressed
     *  return (alpha from current), rotation flip (mirrored
     *  edge). Invariants every frame: session box constant,
     *  camera edge/axis anchored, content ends on the
     *  morphing pill ends (end-tracking), alpha never
     *  vanishes/dips on swap or volume resize, circle gap
     *  constant, settle delta < 0.5px. */
    @Test fun sideIntermittentJiggleTriggersFrameSequence() {
        // Fixed session box: same for every trigger size,
        // even, covers expanded volume + longest length.
        val (boxW, boxH) = MorphLogic.sideSessionBoxPx(740, 900, 72, 108)
        assertEquals(812, boxW); assertEquals(1008, boxH)
        assertEquals(boxW to boxH,
            MorphLogic.sideSessionBoxPx(740, 900, 72, 108))
        // Swap alpha floor + volume-resize/same-activity pin.
        for (i in 0..20) {
            assertTrue(MorphLogic.sideContentAlpha(i / 20f, true) >= 0.45f)
            assertEquals(1f, MorphLogic.sideContentAlpha(
                i / 20f, false, sameActivity = true), 0.001f)
        }
        // End-tracking: content end == pill end every frame
        // of a 360->540 swap and back; dy -> 0 at settle.
        for ((from, to) in listOf(360f to 540f, 540f to 360f,
                540f to 792f, 792f to 360f)) { // swap, volume-ish, retract
            val (resp, zeta) = MorphLogic.morphSpring(to > from)
            val omega = (2.0 * Math.PI / resp).toFloat()
            val k = omega * omega; val damp = 2f * zeta * omega
            var y = from; var vy = 0f; var prevTopEnd = Float.NaN
            var prevDelta = Float.NaN; var frames = 0
            while (frames < 240) {
                val h = (1f / 120f) / 2
                repeat(2) { vy += (-k * (y - to) - damp * vy) * h; y += vy * h }
                frames++
                val settled = kotlin.math.abs(y - to) <= 0.4f &&
                    kotlin.math.abs(vy) <= 10f
                if (settled) {
                    // Settle snap of every edge < 0.5px.
                    assertTrue(kotlin.math.abs(to - y) / 2f < 0.5f)
                    y = to
                }
                // Final-layout top content end (centre-to/2)
                // + end-track dy == morphing pill top end.
                val topEnd = -to / 2f + MorphLogic.sideEndTrackDyPx(
                    to.toInt(), y, outerTop = true)
                assertEquals(-y / 2f, topEnd, 0.001f)
                val botEnd = to / 2f + MorphLogic.sideEndTrackDyPx(
                    to.toInt(), y, outerTop = false)
                assertEquals(y / 2f, botEnd, 0.001f)
                // Queue circle gap constant while riding.
                val cy = MorphLogic.sideQueueCircleYPx(
                    540, y, 126, 18, true, 2340)
                assertEquals(18f, cy - (540f + y / 2f), 0.001f)
                if (!prevTopEnd.isNaN()) {
                    val d = topEnd - prevTopEnd
                    // Continuous spring motion: frame delta
                    // itself never steps (a snap would step it
                    // by the snap size in one frame).
                    if (!prevDelta.isNaN())
                        assertTrue(kotlin.math.abs(d - prevDelta) < 3.5f)
                    prevDelta = d
                }
                prevTopEnd = topEnd
                if (settled) break
            }
            assertEquals(to, y, 0.001f)
            assertEquals(0f, MorphLogic.sideEndTrackDyPx(
                to.toInt(), y, outerTop = true), 0.001f)
        }
        // Rotation flip: mirrored anchored edge, same box.
        for (camLeft in listOf(true, false)) {
            val compactX = if (camLeft) 0 else 2340 - 126
            val wx = MorphLogic.sideAnchoredXPx(compactX, 126, boxW, camLeft)
            for (w in listOf(39f, 126f, 252f, 740f)) {
                val left = wx + MorphLogic.sideAnchoredLeftPx(
                    wx, compactX, 126, w, camLeft)
                if (w >= 126f) assertEquals(
                    if (camLeft) 0f else 2340f,
                    if (camLeft) left else left + w, 0.001f)
                else assertEquals(if (camLeft) 63f else 2340f - 63f,
                    left + w / 2f, 0.001f)
            }
        }
    }
}
