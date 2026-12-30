package com.mahdiwafy.capsule.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.4.21: island = sidepill, one rotated pill. */
class PillGeometryLogicTest {
    private val unset = PillGeometryLogic.UNSET

    @Test fun rotatedGeometryIsIdenticalSwapped() {
        // Same length/thickness: island (length x thickness),
        // sidepill is exactly that pair swapped.
        assertEquals(540 to 150, PillGeometryLogic.rotatedSizePx(540, 150, landscape = false))
        assertEquals(150 to 540, PillGeometryLogic.rotatedSizePx(540, 150, landscape = true))
        // Ongoing circle diameter = thickness in both orientations.
        assertEquals(150, PillGeometryLogic.circleDiameterPx(150))
        // One end margin (1.4.25 slider, default 6dp) both ways.
    }

    @Test fun volumeLandscapeIsPortraitRotatedExactly() {
        // 1.4.31: portrait volume 264dp long x camera-strip
        // (~30dp) + 38dp thick = 792x204px at 3x; landscape is
        // exactly that pair swapped, call 792x300 portrait ->
        // 300x792 landscape. Old landscape-only 54x196dp
        // (162x588px) was a different design entirely.
        assertEquals(792 to 204,
            PillGeometryLogic.volumeSizePx(792, 204, landscape = false))
        assertEquals(204 to 792,
            PillGeometryLogic.volumeSizePx(792, 204, landscape = true))
        assertEquals(300 to 792,
            PillGeometryLogic.volumeSizePx(792, 300, landscape = true))
    }

    @Test fun naturalLengthSameFormulaBothWays() {
        // hole + 2*(margin + content + endMargin), island width and
        // sidepill length alike; length grows with the slider.
        assertEquals(78 + 2 * (24 + 90 + 18),
            PillGeometryLogic.naturalLengthPx(78, 24, 90, 18))
    }

    @Test fun boundsSnapClampUnionRanges() {
        assertEquals(120 to 180, PillGeometryLogic.resolveBounds(120, 180))
        // Union ranges: minimum 70-240, maximum 90-420.
        assertEquals(70 to 420, PillGeometryLogic.resolveBounds(10, 9999))
        assertEquals(240 to 420, PillGeometryLogic.resolveBounds(999, 9999))
        // Off-grid restore values snap to the 5dp slider grid.
        assertEquals(110 to 210, PillGeometryLogic.resolveBounds(108, 208))
        // Minimum never exceeds maximum.
        assertEquals(240 to 240, PillGeometryLogic.resolveBounds(240, 90))
        for (min in listOf(0, 70, 150, 240, 999)) for (max in listOf(0, 90, 200, 420, 999)) {
            val (lo, hi) = PillGeometryLogic.resolveBounds(min, max)
            assertTrue(lo <= hi); assertEquals(0, lo % 5); assertEquals(0, hi % 5)
        }
    }

    @Test fun migrationIslandIsReference() {
        // Both pairs written and differing: island wins.
        assertEquals(120 to 180, PillGeometryLogic.migrateBounds(120, 180, 80, 200))
        assertEquals(90 to 240, PillGeometryLogic.migrateBounds(90, 240, 70, 420))
        // Island never written: legacy sidepill pair carries over.
        assertEquals(80 to 200, PillGeometryLogic.migrateBounds(unset, unset, 80, 200))
        // Neither: defaults 120/180.
        assertEquals(120 to 180, PillGeometryLogic.migrateBounds(unset, unset, unset, unset))
        // Partial island pair: missing bound defaults, sidepill ignored.
        assertEquals(120 to 300, PillGeometryLogic.migrateBounds(unset, 300, 80, 200))
        assertEquals(100 to 180, PillGeometryLogic.migrateBounds(100, unset, 80, 200))
    }

    @Test fun cameraMarginSharedClampAndDefault() {
        assertEquals(8, PillGeometryLogic.cameraMarginDp(unset))
        assertEquals(0, PillGeometryLogic.cameraMarginDp(-5))
        assertEquals(80, PillGeometryLogic.cameraMarginDp(999))
        assertEquals(24, PillGeometryLogic.cameraMarginDp(24))
    }

    @Test fun endAlignedInsetMarginMinimumWinsWhenShort() {
        // Rata ujung (1.4.22): roomy slot -> full end pad.
        assertEquals(27, PillGeometryLogic.endAlignedVisualInsetPx(27, 300, 24, 90))
        assertEquals(183, PillGeometryLogic.holeDistancePx(300, 27, 90))
        // Slot exactly margin+content+pad (natural length):
        // full pad, distance exactly the margin.
        assertEquals(27, PillGeometryLogic.endAlignedVisualInsetPx(27, 141, 24, 90))
        assertEquals(24, PillGeometryLogic.holeDistancePx(141, 27, 90))
        // Shorter slot: pad shrinks first, margin minimum kept.
        assertEquals(6, PillGeometryLogic.endAlignedVisualInsetPx(27, 120, 24, 90))
        assertEquals(24, PillGeometryLogic.holeDistancePx(120, 6, 90))
        // Cap wins (slot < margin+content): inset 0, no overflow.
        assertEquals(0, PillGeometryLogic.endAlignedVisualInsetPx(27, 100, 24, 90))
    }

    @Test fun endAlignmentIdenticalIslandSidepillRotated() {
        // Same length/thickness/margin/content: island slot and
        // sidepill host give the same inset and hole distance —
        // sidepill is the island rotated, alignment included.
        val length = 540; val camD = 78; val margin = 24; val content = 90
        val slot = (length - camD) / 2
        val islandInset = PillGeometryLogic.endAlignedVisualInsetPx(
            18, slot, margin, content)
        val sideInset = PillOrientationLogic.sideEndAlignedInsetPx(
            content, content, 18, slot, margin)
        assertEquals(islandInset, sideInset)
        assertTrue(PillGeometryLogic.holeDistancePx(slot, islandInset, content) >= margin)
        // Natural length honours the margin at full end pad.
        val natural = PillGeometryLogic.naturalLengthPx(
            camD, margin, content, 18)
        val naturalSlot = (natural - camD) / 2
        assertEquals(18,
            PillGeometryLogic.endAlignedVisualInsetPx(
                18, naturalSlot, margin, content))
        assertEquals(margin, PillGeometryLogic.holeDistancePx(
            naturalSlot, 18, content))
    }

    @Test fun cameraGapIdenticalIslandSidepillBothDirections() {
        // 1.4.24 audit (dp values x3 px): margin 8, hole 14,
        // thickness 34 -> endMargin ~6, logo 25, label 55,
        // min 120 / max 180. One length formula from the actual
        // widest extent gives ONE length; hole distances from
        // that length are the island's and the sidepill's alike
        // (either landscape direction — same slot math).
        val camD = 42; val margin = 24; val endMargin = 18
        val lead = 75; val trail = 165
        val natural = PillGeometryLogic.naturalLengthPx(
            camD, margin, maxOf(lead, trail), endMargin)
        val length = PillGeometryLogic.pillLengthPx(
            360, 540, 2000, natural, 12)
        assertEquals(456, length) // quantized natural, inside bounds
        val island = PillGeometryLogic.holeDistancesPx(
            length, camD, endMargin, margin, lead, trail)
        val sidepill = PillGeometryLogic.holeDistancesPx(
            length, camD, endMargin, margin, lead, trail)
        assertEquals(island, sidepill)
        // Widest (trailing) side sits exactly at the margin;
        // leading is farther by the extent difference — same
        // both orientations, no margin subtracted twice.
        assertEquals(margin, island.second)
        assertEquals(margin + (trail - lead), island.first)
        // Min-clamped length: still identical distances.
        val minLength = PillGeometryLogic.pillLengthPx(
            480, 540, 2000, natural, 12)
        assertEquals(480, minLength)
        assertEquals(
            PillGeometryLogic.holeDistancesPx(
                minLength, camD, endMargin, margin, lead, trail),
            PillGeometryLogic.holeDistancesPx(
                minLength, camD, endMargin, margin, lead, trail))
        assertTrue(PillGeometryLogic.holeDistancesPx(
            minLength, camD, endMargin, margin, lead, trail).second >= margin)
    }

    @Test fun effectiveCamDFromSideCutoutInLandscape() {
        // Landscape thickness/gap use the side cutout diameter,
        // portrait the top cutout — one physical hole (1.4.24).
        assertEquals(42, PillGeometryLogic.effectiveCamDPx(42, 42, false))
        assertEquals(42, PillGeometryLogic.effectiveCamDPx(30, 42, true))
        assertEquals(30, PillGeometryLogic.effectiveCamDPx(30, 42, false))
    }

    @Test fun endMarginSharedClampAndDefault() {
        // One slider (1.4.25): unset = 6dp (old 0.18x ~34dp),
        // restored values clamp into 0-40.
        assertEquals(6, PillGeometryLogic.endMarginDp(unset))
        assertEquals(0, PillGeometryLogic.endMarginDp(-5))
        assertEquals(40, PillGeometryLogic.endMarginDp(999))
        assertEquals(17, PillGeometryLogic.endMarginDp(17))
        // Natural length follows the slider on both orientations
        // (same formula): +10dp end margin = +20dp length.
        val base = PillGeometryLogic.naturalLengthPx(42, 24, 165, 18)
        assertEquals(base + 60,
            PillGeometryLogic.naturalLengthPx(42, 24, 165, 48))
    }

    @Test fun inkMarginsIdenticalBothEndsBothOrientations() {
        // 1.4.25 audit (px, x3): end margin slider 6dp = 18,
        // leading tinted-icon glyph ink inset ~5dp = 15, trailing
        // text right bearing ~0.7dp = 2. Before: visual margins
        // 18+15=33 leading vs 18+2=20 trailing (trailing mepet).
        val endMargin = 18; val leadInk = 15; val trailInk = 2
        assertEquals(33, PillGeometryLogic.visualInkMarginPx(endMargin, leadInk))
        assertEquals(20, PillGeometryLogic.visualInkMarginPx(endMargin, trailInk))
        // After ink compensation: both ink margins == slider,
        // portrait host padding and sidepill inset alike, either
        // landscape direction (same inset math, hosts swap).
        val leadPad = PillGeometryLogic.inkCompensatedInsetPx(endMargin, leadInk)
        val trailPad = PillGeometryLogic.inkCompensatedInsetPx(endMargin, trailInk)
        assertEquals(endMargin, PillGeometryLogic.visualInkMarginPx(leadPad, leadInk))
        assertEquals(endMargin, PillGeometryLogic.visualInkMarginPx(trailPad, trailInk))
        val host = 231; val margin = 24
        val sideLead = PillOrientationLogic.sideEndAlignedInsetPx(
            75, 75, endMargin, host, margin, leadInk)
        assertEquals(endMargin, PillGeometryLogic.visualInkMarginPx(
            PillOrientationLogic.visualEndMarginPx(sideLead, 75, 75), leadInk))
        val sideTrail = PillOrientationLogic.sideEndAlignedInsetPx(
            165, 54, endMargin, host, margin, trailInk)
        assertEquals(endMargin, PillGeometryLogic.visualInkMarginPx(
            PillOrientationLogic.visualEndMarginPx(sideTrail, 165, 54), trailInk))
        // Margin smaller than the ink inset: layout inset goes
        // negative, ink still exactly at the slider value.
        assertEquals(0, PillGeometryLogic.visualInkMarginPx(
            PillGeometryLogic.inkCompensatedInsetPx(0, leadInk), leadInk))
        assertEquals(120, PillGeometryLogic.visualInkMarginPx(
            PillGeometryLogic.inkCompensatedInsetPx(120, leadInk), leadInk))
    }

    @Test fun effectiveEndMarginShrinksSymmetricallyCameraWins() {
        // Short slot: ONE effective margin from the widest
        // content, applied to both ends; camera margin kept.
        val slot = 240; val margin = 24; val widest = 165
        val effective = PillGeometryLogic.endAlignedVisualInsetPx(
            120, slot, margin, widest) // slider 40dp at x3
        assertEquals(slot - margin - widest, effective)
        assertTrue(effective < 120)
        // Both ends' ink margins equal the effective value and
        // the widest side still sits exactly at the camera margin.
        for (ink in listOf(15, 2, 0)) assertEquals(effective,
            PillGeometryLogic.visualInkMarginPx(
                PillGeometryLogic.inkCompensatedInsetPx(effective, ink), ink))
        assertEquals(margin, PillGeometryLogic.holeDistancePx(
            slot, effective, widest))
        // Cap wins entirely: effective 0, ink at the very end,
        // never negative, no overflow past the rounded tip.
        assertEquals(0, PillGeometryLogic.endAlignedVisualInsetPx(
            120, 100, margin, widest))
    }

    @Test fun messageTextNeverShrinksEndMargin() {
        // 1.4.27 (px, x3): Wafy — WhatsApp message end margin
        // vanished at slider 6dp, Discord ongoing call normal.
        // Pill max-clamped 180dp=540, hole 42, slot 249, camera
        // margin 24, end margin 18. WhatsApp label extent capped
        // 120dp=360 fed to the old shrink formula: effective 0.
        // Discord chrono ~40dp=120: effective stays 18.
        val slot = 249; val margin = 24; val end = 18
        assertEquals(0, PillGeometryLogic.endAlignedVisualInsetPx(
            end, slot, margin, 360)) // old: message margin gone
        assertEquals(end, PillGeometryLogic.endAlignedVisualInsetPx(
            end, slot, margin, 120)) // Discord chrono: normal
        // Fix: only fixed content (avatar 25dp=75) shrinks it;
        // ellipsizable message text truncates in the slot.
        assertEquals(end, PillGeometryLogic.effectiveEndMarginPx(
            end, slot, margin, 75))
        // Sidepill same numbers, either direction: trailing
        // rotated text inset keeps ink margin == slider.
        val trailInk = 2
        val inset = PillOrientationLogic.sideEndAlignedInsetPx(
            360, 54, end, slot, margin, trailInk, fixedExtentPx = 75)
        assertEquals(end, PillGeometryLogic.visualInkMarginPx(
            PillOrientationLogic.visualEndMarginPx(inset, 360, 54),
            trailInk))
        // Genuinely short slot + fixed content still shrinks.
        assertEquals(6, PillGeometryLogic.effectiveEndMarginPx(
            end, 105, margin, 75))
    }

    @Test fun ellipsizedFirstWordStaysAtCameraMargin() {
        // 1.4.28 (px, x3): Wafy — trailing stays rata ujung, but
        // a really long Telegram notification first word shifted
        // and the camera margin felt wider; WhatsApp long and
        // hotspot short were right. Pill max-clamped 180dp=540,
        // hole 42, slot 249, camera margin 18 (slider 6dp), end
        // margin 18. Text area = 249-18-18 = 213.
        val slot = 249; val margin = 18; val end = 18
        val area = PillGeometryLogic.trailingTextAreaPx(slot, margin, end)
        assertEquals(213, area)
        // Ellipsize slack (word-boundary break / capped extent):
        // WhatsApp-like line 207 wide (slack 6), Telegram-like
        // line 186 wide (slack 27). End-aligned, all slack sits
        // on the camera side: first letter margin+slack.
        assertEquals(24, PillGeometryLogic
            .ellipsizedFirstLetterDistancePx(margin, area - 207, false))
        assertEquals(45, PillGeometryLogic
            .ellipsizedFirstLetterDistancePx(margin, area - 186, false))
        // Anchored start + character-wise fill: first letter
        // exactly at the camera margin however long the text,
        // ellipsis at the end margin (area fills the slot).
        for (slack in listOf(0, 6, 27, 120)) assertEquals(margin,
            PillGeometryLogic.ellipsizedFirstLetterDistancePx(
                margin, slack, true))
        // Short hotspot-like text (135 < area) never truncates:
        // end alignment untouched, first letter rata ujung.
        assertEquals(margin + (area - 135), PillGeometryLogic
            .ellipsizedFirstLetterDistancePx(margin, area - 135, false))
        // Sidepill: same slot/margin/end numbers either
        // direction give the same area and first-letter distance.
        assertEquals(area, PillGeometryLogic
            .trailingTextAreaPx(slot, margin, end))
    }

    @Test fun queueCircleAxisEqualsPillAxisBothWays() {
        // 1.4.26 audit (px, density x3): thickness/diameter 126
        // (42dp), sidepill edge margin 18 (6dp), screen 2340 wide,
        // hole centre 60 from its edge. Sidepill X clamps to 18,
        // axis 81 — 21px inward of the hole. Old circle X derived
        // from the hole with a 0 clamp: max(0, 60-63)=0, axis 63,
        // i.e. 18px (6dp) off the sidepill axis, both directions.
        val thickness = 126; val margin = 18; val screenW = 2340
        assertEquals(6, PillGeometryLogic.QUEUE_CIRCLE_GAP_DP)
        assertEquals(thickness, PillGeometryLogic.circleDiameterPx(thickness))
        for (camX in listOf(60, screenW - 60)) {
            val pillX = PillOrientationLogic.sidePillXPx(
                camX, thickness, screenW, margin)
            val circleX = PillGeometryLogic.sideQueueCircleXPx(
                camX, thickness, screenW, margin)
            // Diameter = thickness, so starts and axes coincide.
            assertEquals(pillX, circleX)
            assertEquals(pillX + thickness / 2, circleX + thickness / 2)
            // The old hole-derived X was the full edge margin off.
            val oldX = (camX - thickness / 2).coerceIn(0, screenW - thickness)
            assertEquals(margin, kotlin.math.abs(circleX - oldX))
        }
        // Portrait: island top = camCy - thickness/2, circle cross
        // start from the same formula = island top, axis = camCy.
        val camCy = 150; val islandTop = camCy - thickness / 2
        val circleTop = PillGeometryLogic.queueCircleCrossAxisPx(
            islandTop, thickness, PillGeometryLogic.circleDiameterPx(thickness))
        assertEquals(islandTop, circleTop)
        assertEquals(camCy, circleTop + thickness / 2)
        // Unclamped camera (axis already on the hole): unchanged.
        assertEquals(500 - thickness / 2, PillGeometryLogic.sideQueueCircleXPx(
            500, thickness, screenW, margin))
        // 1.4.57 production margin is 0 = portrait flush
        // clamp: pill axis = circle axis = portrait axis
        // (edge 0, axis thickness/2 when the hole is nearer
        // than thickness/2), both directions.
        for (camX in listOf(60, screenW - 60, 28, screenW - 28)) {
            val pillX0 = PillOrientationLogic.sidePillXPx(
                camX, thickness, screenW, 0)
            val circleX0 = PillGeometryLogic.sideQueueCircleXPx(
                camX, thickness, screenW, 0)
            assertEquals(pillX0, circleX0)
            assertEquals(if (camX < screenW / 2) thickness / 2
                else screenW - thickness / 2, circleX0 + thickness / 2)
        }
    }

    @Test fun contentScalesWithOneThickness() {
        assertEquals(90, PillGeometryLogic.contentEachPx(90, 126, 126))
        assertEquals(180, PillGeometryLogic.contentEachPx(90, 252, 126))
    }
}
