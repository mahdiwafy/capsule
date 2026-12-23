package com.mahdiwafy.capsule.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomizePreviewTest {
    @Test fun formPerPage() {
        assertEquals(CustomizePreviewLogic.Form.COMPACT,
            CustomizePreviewLogic.form(CustomizePreview.Mode.PORTRAIT, null, 0))
        assertEquals(CustomizePreviewLogic.Form.COMPACT,
            CustomizePreviewLogic.form(CustomizePreview.Mode.LANDSCAPE, Prefs.PONI_WIDTH_SCALE, 0))
        assertEquals(CustomizePreviewLogic.Form.EXPANDED,
            CustomizePreviewLogic.form(CustomizePreview.Mode.POPUP, Prefs.POPUP_WIDTH, 0))
        assertEquals(CustomizePreviewLogic.Form.IDLE,
            CustomizePreviewLogic.form(CustomizePreview.Mode.IDLE, Prefs.IDLE_STYLE, 0))
        assertEquals(CustomizePreviewLogic.Form.COMPACT,
            CustomizePreviewLogic.form(CustomizePreview.Mode.FIT, Prefs.PRIVACY_DOT_SIZE, 0))
        assertEquals(CustomizePreviewLogic.Form.PLAIN_IDLE,
            CustomizePreviewLogic.form(CustomizePreview.Mode.FIT, Prefs.HOLE_ADJUST, 0))
        assertEquals(CustomizePreviewLogic.Form.PLAIN_IDLE,
            CustomizePreviewLogic.form(CustomizePreview.Mode.FIT, Prefs.CALIBRATE, 0))
    }

    @Test fun behaviourFormFollowsVolumeStyle() {
        assertEquals(CustomizePreviewLogic.Form.COMPACT,
            CustomizePreviewLogic.form(CustomizePreview.Mode.BEHAVIOUR, null, 0))
        assertEquals(CustomizePreviewLogic.Form.VOLUME,
            CustomizePreviewLogic.form(CustomizePreview.Mode.BEHAVIOUR, null, 1))
        assertEquals(CustomizePreviewLogic.Form.PANEL,
            CustomizePreviewLogic.form(CustomizePreview.Mode.BEHAVIOUR, null, 2))
    }

    @Test fun exactWidthFollowsDraggedSlider() {
        // Minimum slider: exactly the minimum; Auto (0): automatic floor.
        assertEquals(600, CustomizePreviewLogic.exactWidthPx(
            Prefs.PILL_MIN_WIDTH, userMinPx = 600, autoMinPx = 240,
            userMaxPx = 1020, baseWidthPx = 240, minVisiblePx = 84))
        assertEquals(240, CustomizePreviewLogic.exactWidthPx(
            Prefs.PILL_MIN_WIDTH, userMinPx = 0, autoMinPx = 240,
            userMaxPx = 1020, baseWidthPx = 240, minVisiblePx = 84))
        // Tiny minimum stays visible instead of vanishing into the hole.
        assertEquals(84, CustomizePreviewLogic.exactWidthPx(
            Prefs.PILL_MIN_WIDTH, userMinPx = 30, autoMinPx = 240,
            userMaxPx = 1020, baseWidthPx = 240, minVisiblePx = 84))
        // Maximum slider: exactly the maximum, even past the screen.
        assertEquals(1260, CustomizePreviewLogic.exactWidthPx(
            Prefs.PILL_MAX_WIDTH, userMinPx = 0, autoMinPx = 240,
            userMaxPx = 1260, baseWidthPx = 240, minVisiblePx = 84))
        // Width %: the base width it scales.
        assertEquals(360, CustomizePreviewLogic.exactWidthPx(
            Prefs.WIDTH_SCALE, userMinPx = 0, autoMinPx = 240,
            userMaxPx = 1020, baseWidthPx = 360, minVisiblePx = 84))
        // Anything else: content-sized.
        assertNull(CustomizePreviewLogic.exactWidthPx(
            Prefs.HEIGHT_SCALE, userMinPx = 0, autoMinPx = 240,
            userMaxPx = 1020, baseWidthPx = 240, minVisiblePx = 84))
        assertNull(CustomizePreviewLogic.exactWidthPx(
            null, userMinPx = 0, autoMinPx = 240,
            userMaxPx = 1020, baseWidthPx = 240, minVisiblePx = 84))
    }

    @Test fun exactPoniWidthInsideDesignBounds() {
        assertEquals(450, CustomizePreviewLogic.exactPoniWidthPx(
            Prefs.PILL_MIN_WIDTH, poniFloorPx = 450, poniCapPx = 900))
        assertEquals(900, CustomizePreviewLogic.exactPoniWidthPx(
            Prefs.PILL_MAX_WIDTH, poniFloorPx = 450, poniCapPx = 900))
        assertNull(CustomizePreviewLogic.exactPoniWidthPx(
            Prefs.PONI_WIDTH_SCALE, poniFloorPx = 450, poniCapPx = 900))
    }

    @Test fun ringingAndRealPeekWinOverPreview() {
        assertTrue(CustomizePreviewLogic.previewYields(ringingCall = true, suspendedForRealPeek = false))
        assertTrue(CustomizePreviewLogic.previewYields(ringingCall = false, suspendedForRealPeek = true))
        assertFalse(CustomizePreviewLogic.previewYields(ringingCall = false, suspendedForRealPeek = false))
    }

    @Test fun startUpdateStopLifecycle() {
        var notices = 0
        val listener: () -> Unit = { notices++ }
        CustomizePreview.addListener(listener)
        try {
            CustomizePreview.start(CustomizePreview.Mode.LANDSCAPE)
            assertEquals(CustomizePreview.Mode.LANDSCAPE, CustomizePreview.mode)
            CustomizePreview.update(Prefs.PONI_LENGTH_SCALE)
            assertEquals(Prefs.PONI_LENGTH_SCALE, CustomizePreview.focusKey)
            // Switching page resets the focus.
            CustomizePreview.start(CustomizePreview.Mode.FIT)
            assertNull(CustomizePreview.focusKey)
            CustomizePreview.stop()
            assertNull(CustomizePreview.mode)
            assertTrue(notices >= 4)
        } finally {
            CustomizePreview.removeListener(listener)
            CustomizePreview.stop()
        }
    }
}
