package com.mahdiwafy.capsule.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regression: blank black island with an activity present (1.4.61). */
class BlankRenderLogicTest {
    private fun repair(
        present: Boolean = true, showing: Boolean = true,
        visible: Boolean = true, alpha: Float = 1f,
        children: Int = 2, recycled: Boolean = false,
        animating: Boolean = false,
    ) = BlankRenderLogic.needsRepair(present, showing, visible, alpha, children, recycled, animating)

    @Test fun healthySettledHostNeedsNoRepair() {
        assertFalse(repair())
    }
    @Test fun alphaZeroOrPartialSettledHostRepairs() {
        assertTrue(repair(alpha = 0f))
        assertTrue(repair(alpha = 0.35f))
    }
    @Test fun invisibleOrChildlessHostRepairs() {
        assertTrue(repair(visible = false))
        assertTrue(repair(children = 0))
    }
    @Test fun recycledArtworkRepairs() {
        assertTrue(repair(recycled = true))
    }
    @Test fun neverFightsLiveAnimation() {
        assertFalse(repair(alpha = 0f, animating = true))
        assertFalse(repair(visible = false, children = 0, animating = true))
    }
    @Test fun nothingShowingNeedsNoRepair() {
        assertFalse(repair(present = false, alpha = 0f, children = 0))
        assertFalse(repair(showing = false, alpha = 0f, children = 0))
    }
    @Test fun attemptsCappedPerItem() {
        assertTrue(BlankRenderLogic.mayRepair(0))
        assertTrue(BlankRenderLogic.mayRepair(1))
        assertFalse(BlankRenderLogic.mayRepair(2))
        assertFalse(BlankRenderLogic.mayRepair(5))
    }
}
