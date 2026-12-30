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

    @Test fun collapsedExpandedContentNeedsRepair() {
        // "ppppp" card: child settled far narrower than locked host.
        assertTrue(BlankRenderLogic.contentTooNarrow(1000, 120, animationRunning = false))
        assertTrue(BlankRenderLogic.contentTooNarrow(1000, 799, animationRunning = false))
        assertFalse(BlankRenderLogic.contentTooNarrow(1000, 800, animationRunning = false))
        assertFalse(BlankRenderLogic.contentTooNarrow(1000, 1000, animationRunning = false))
        // Never fight a live morph; unlaid-out child is not narrow.
        assertFalse(BlankRenderLogic.contentTooNarrow(1000, 120, animationRunning = true))
        assertFalse(BlankRenderLogic.contentTooNarrow(1000, 0, animationRunning = false))
        assertFalse(BlankRenderLogic.contentTooNarrow(0, 120, animationRunning = false))
    }

    @Test fun stuckFlipTransformNeedsRepair() {
        assertTrue(BlankRenderLogic.transformStuck(120f, -40f, 0.6f, 0.6f, false))
        assertTrue(BlankRenderLogic.transformStuck(0f, 0f, 0.94f, 1f, false))
        assertFalse(BlankRenderLogic.transformStuck(0f, 0f, 1f, 1f, false))
        assertFalse(BlankRenderLogic.transformStuck(120f, -40f, 0.6f, 0.6f, true))
    }
}
