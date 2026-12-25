package com.mahdiwafy.capsule.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomizePreviewTest {
    @Test fun formPerPage() {
        assertEquals(CustomizePreviewLogic.Form.COMPACT,
            CustomizePreviewLogic.form(CustomizePreview.Mode.PORTRAIT, null, VolumeLogic.Style.PANEL))
        assertEquals(CustomizePreviewLogic.Form.COMPACT,
            CustomizePreviewLogic.form(CustomizePreview.Mode.LANDSCAPE, Prefs.NOTCH_MIN_WIDTH, VolumeLogic.Style.PANEL))
        assertEquals(CustomizePreviewLogic.Form.EXPANDED,
            CustomizePreviewLogic.form(CustomizePreview.Mode.POPUP, Prefs.POPUP_WIDTH, VolumeLogic.Style.PANEL))
        assertEquals(CustomizePreviewLogic.Form.IDLE,
            CustomizePreviewLogic.form(CustomizePreview.Mode.IDLE, Prefs.IDLE_STYLE, VolumeLogic.Style.PANEL))
        assertEquals(CustomizePreviewLogic.Form.COMPACT,
            CustomizePreviewLogic.form(CustomizePreview.Mode.FIT, Prefs.PRIVACY_DOT_SIZE, VolumeLogic.Style.PANEL))
        assertEquals(CustomizePreviewLogic.Form.PLAIN_IDLE,
            CustomizePreviewLogic.form(CustomizePreview.Mode.FIT, Prefs.HOLE_ADJUST, VolumeLogic.Style.PANEL))
        assertEquals(CustomizePreviewLogic.Form.PLAIN_IDLE,
            CustomizePreviewLogic.form(CustomizePreview.Mode.FIT, Prefs.CALIBRATE, VolumeLogic.Style.PANEL))
    }

    @Test fun behaviourFormFollowsVolumeStyle() {
        // 1.4.8 regression: Panel and System were swapped in preview
        // because the ordinal was read as 0 system / 2 panel while
        // the enum is PANEL(0) / DYNAMIC_ISLAND(1) / SYSTEM(2).
        assertEquals(CustomizePreviewLogic.Form.PANEL,
            CustomizePreviewLogic.form(CustomizePreview.Mode.BEHAVIOUR, null,
                VolumeLogic.Style.PANEL))
        assertEquals(CustomizePreviewLogic.Form.VOLUME,
            CustomizePreviewLogic.form(CustomizePreview.Mode.BEHAVIOUR, null,
                VolumeLogic.Style.DYNAMIC_ISLAND))
        assertEquals(CustomizePreviewLogic.Form.COMPACT,
            CustomizePreviewLogic.form(CustomizePreview.Mode.BEHAVIOUR, null,
                VolumeLogic.Style.SYSTEM))
        // Stored ordinals keep their meaning (no migration needed):
        // 0 panel, 1 dynamic island, 2 system.
        assertEquals(VolumeLogic.Style.PANEL, VolumeLogic.style(0, 0))
        assertEquals(VolumeLogic.Style.DYNAMIC_ISLAND, VolumeLogic.style(1, 0))
        assertEquals(VolumeLogic.Style.SYSTEM, VolumeLogic.style(2, 0))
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
        // 1.4.15: notch min/max sliders preview exactly, like portrait.
        assertEquals(600, CustomizePreviewLogic.exactWidthPx(
            Prefs.NOTCH_MIN_WIDTH, userMinPx = 360, userMaxPx = 540,
            notchMinPx = 600, notchMaxPx = 900))
        assertEquals(900, CustomizePreviewLogic.exactWidthPx(
            Prefs.NOTCH_MAX_WIDTH, userMinPx = 360, userMaxPx = 540,
            notchMinPx = 600, notchMaxPx = 900))
    }

    @Test fun exactSideLengthFollowsDraggedSlider() {
        // 1.4.16: side-pill Minimum/Maximum length preview exactly.
        assertEquals(240, CustomizePreviewLogic.exactSideLengthPx(
            Prefs.SIDE_PILL_MIN_LENGTH, sideMinPx = 240, sideMaxPx = 600))
        assertEquals(600, CustomizePreviewLogic.exactSideLengthPx(
            Prefs.SIDE_PILL_MAX_LENGTH, sideMinPx = 240, sideMaxPx = 600))
        // Width slider / anything else: content-sized length.
        assertNull(CustomizePreviewLogic.exactSideLengthPx(
            Prefs.SIDE_PILL_DP, sideMinPx = 240, sideMaxPx = 600))
        assertNull(CustomizePreviewLogic.exactSideLengthPx(
            null, sideMinPx = 240, sideMaxPx = 600))
    }

    @Test fun landscapePageRotationDoesNotResetOrientation() {
        // 1.4.7 crash: onPause during the forced rotation reset the
        // orientation, causing an infinite recreation loop.
        assertFalse(CustomizePreviewLogic.resetOrientationOnPause(
            isChangingConfigurations = true))
        assertTrue(CustomizePreviewLogic.resetOrientationOnPause(
            isChangingConfigurations = false))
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
            CustomizePreview.update(Prefs.NOTCH_LENGTH_DP)
            assertEquals(Prefs.NOTCH_LENGTH_DP, CustomizePreview.focusKey)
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
