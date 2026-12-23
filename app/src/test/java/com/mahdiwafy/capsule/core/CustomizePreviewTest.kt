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
        // Minimum slider: exactly the minimum (100-160dp range).
        assertEquals(360, CustomizePreviewLogic.exactWidthPx(
            Prefs.PILL_MIN_WIDTH, userMinPx = 360, userMaxPx = 540))
        // Maximum slider: exactly the maximum (130-200dp range).
        assertEquals(600, CustomizePreviewLogic.exactWidthPx(
            Prefs.PILL_MAX_WIDTH, userMinPx = 360, userMaxPx = 600))
        // Anything else (incl. the removed Width % key): content-sized.
        assertNull(CustomizePreviewLogic.exactWidthPx(
            "width_scale", userMinPx = 360, userMaxPx = 540))
        assertNull(CustomizePreviewLogic.exactWidthPx(
            Prefs.HEIGHT_SCALE, userMinPx = 360, userMaxPx = 540))
        assertNull(CustomizePreviewLogic.exactWidthPx(
            null, userMinPx = 360, userMaxPx = 540))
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
