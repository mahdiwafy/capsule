package com.mahdiwafy.capsule.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.4.12: landscape geometry stuck in portrait after leaving the
 *  Landscape customization page (intermittent; Wafy's manual
 *  re-creation afterwards was fine). The delayed re-checks use this
 *  decision, so the lagging-bounds sequence must end in a recompute
 *  once the bounds settle in portrait. */
class OrientationResyncLogicTest {
    // S22+ bounds.
    private val pw = 1080; private val ph = 2340

    @Test fun settledPortraitNeedsNothing() {
        assertFalse(OrientationResyncLogic.needsRecompute(pw, ph, false, pw, ph, false))
    }

    @Test fun settledLandscapeNeedsNothing() {
        assertFalse(OrientationResyncLogic.needsRecompute(ph, pw, true, ph, pw, false))
    }

    @Test fun laggingLandscapeBoundsThenPortraitRecomputes() {
        // Exit preview while display still landscape: geo landscape,
        // bounds still landscape -> nothing yet.
        assertFalse(OrientationResyncLogic.needsRecompute(ph, pw, true, ph, pw, false))
        // Rotation lands: bounds portrait, geo still landscape -> fix.
        assertTrue(OrientationResyncLogic.needsRecompute(ph, pw, true, pw, ph, false))
    }

    @Test fun portraitToLandscapeRecomputes() {
        assertTrue(OrientationResyncLogic.needsRecompute(pw, ph, false, ph, pw, false))
    }

    @Test fun forcedLandscapePreviewOnPortraitScreen() {
        // Preview forces landscape geometry on portrait bounds; once
        // geo is landscape with portrait screen size it is settled.
        assertTrue(OrientationResyncLogic.needsRecompute(pw, ph, false, pw, ph, true))
        assertFalse(OrientationResyncLogic.needsRecompute(pw, ph, true, pw, ph, true))
        // Preview stops: geo landscape on portrait bounds must fix.
        assertTrue(OrientationResyncLogic.needsRecompute(pw, ph, true, pw, ph, false))
    }

    @Test fun invalidBoundsNeverRecompute() {
        assertFalse(OrientationResyncLogic.needsRecompute(pw, ph, false, 0, 0, false))
    }

    // 1.4.18: flip landscape-left <-> right is instant (DisplayListener),
    // never waiting for the resync timers. Surface rotations: 0,1=90,2=180,3=270.
    @Test fun landscapeFlipRecomputesImmediately() {
        assertTrue(OrientationResyncLogic.rotationFlipNeedsImmediateRecompute(1, true, 3, false))
        assertTrue(OrientationResyncLogic.rotationFlipNeedsImmediateRecompute(3, true, 1, false))
    }

    @Test fun portraitLandscapeAndReverseRecomputeImmediately() {
        assertTrue(OrientationResyncLogic.rotationFlipNeedsImmediateRecompute(0, false, 1, false))
        assertTrue(OrientationResyncLogic.rotationFlipNeedsImmediateRecompute(1, true, 0, false))
        assertTrue(OrientationResyncLogic.rotationFlipNeedsImmediateRecompute(0, false, 2, false))
    }

    @Test fun sameRotationAndPreviewDoNotRecompute() {
        assertFalse(OrientationResyncLogic.rotationFlipNeedsImmediateRecompute(1, true, 1, false))
        assertFalse(OrientationResyncLogic.rotationFlipNeedsImmediateRecompute(0, false, 0, false))
        // Forced-landscape customization preview owns geometry; a real
        // rotation during preview must not fight it.
        assertFalse(OrientationResyncLogic.rotationFlipNeedsImmediateRecompute(0, true, 1, true))
        assertFalse(OrientationResyncLogic.rotationFlipNeedsImmediateRecompute(1, true, 9, false))
    }

    @Test fun resyncScheduleCoversRotationLag() {
        val d = OrientationResyncLogic.RESYNC_DELAYS_MS
        assertTrue(d.isNotEmpty() && d.first() in 50..500 && d.last() in 1_000..5_000)
        assertTrue(d.toList() == d.sorted())
    }
}
