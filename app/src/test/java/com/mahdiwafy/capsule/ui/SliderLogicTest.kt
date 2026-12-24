package com.mahdiwafy.capsule.ui

import com.mahdiwafy.capsule.ui.hig.SliderLogic
import org.junit.Assert.assertEquals
import org.junit.Test

/** Regression: Landscape page crash on Wafy's S22+ (logcat
 *  2026-12-24): migrated notch width 208dp on a 150..320 step-5
 *  Material Slider threw IllegalStateException at layout. */
class SliderLogicTest {
    @Test fun migratedOffGridValueSnaps() {
        assertEquals(210f, SliderLogic.snap(208f, 150f, 320f, 5f), 0.001f)
        assertEquals(205f, SliderLogic.snap(207f, 150f, 320f, 5f), 0.001f)
    }
    @Test fun onGridAndEdgesStay() {
        assertEquals(150f, SliderLogic.snap(150f, 150f, 320f, 5f), 0.001f)
        assertEquals(320f, SliderLogic.snap(320f, 150f, 320f, 5f), 0.001f)
        assertEquals(150f, SliderLogic.snap(0f, 150f, 320f, 5f), 0.001f)
        assertEquals(320f, SliderLogic.snap(9999f, 150f, 320f, 5f), 0.001f)
    }
    @Test fun pillWidthGrids() {
        assertEquals(120f, SliderLogic.snap(121f, 100f, 160f, 5f), 0.001f)
        assertEquals(130f, SliderLogic.snap(131f, 130f, 200f, 5f), 0.001f)
    }
    @Test fun stepOneAndZero() {
        assertEquals(36f, SliderLogic.snap(36f, 24f, 56f, 1f), 0.001f)
        assertEquals(36.5f, SliderLogic.snap(36.5f, 24f, 56f, 0f), 0.001f)
    }
}
