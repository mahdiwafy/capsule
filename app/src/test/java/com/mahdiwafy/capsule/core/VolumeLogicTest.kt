package com.mahdiwafy.capsule.core

import android.media.AudioManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeLogicTest {
    @Test fun streamChoiceFollowsCallState() {
        assertEquals(AudioManager.STREAM_MUSIC, VolumeLogic.chooseStream(AudioManager.MODE_NORMAL))
        assertEquals(AudioManager.STREAM_MUSIC, VolumeLogic.chooseStream(AudioManager.MODE_RINGTONE))
        assertEquals(AudioManager.STREAM_VOICE_CALL, VolumeLogic.chooseStream(AudioManager.MODE_IN_CALL))
        assertEquals(AudioManager.STREAM_VOICE_CALL,
            VolumeLogic.chooseStream(AudioManager.MODE_IN_COMMUNICATION))
    }

    @Test fun mediaAlwaysCallSliderOnlyDuringCall() {
        assertEquals(listOf(AudioManager.STREAM_MUSIC), VolumeLogic.streamsFor(false))
        assertEquals(
            listOf(AudioManager.STREAM_MUSIC, AudioManager.STREAM_VOICE_CALL),
            VolumeLogic.streamsFor(true))
    }

    @Test fun levelFractionRoundTrip() {
        for (max in listOf(1, 5, 15, 25, 100)) {
            for (level in 0..max) {
                assertEquals(level, VolumeLogic.fractionToLevel(
                    VolumeLogic.levelToFraction(level, max), max))
            }
        }
    }

    @Test fun styleDefaultsToPanelAndMigratesLegacy() {
        // Fresh install / no stored choice: the panel.
        assertEquals(VolumeLogic.Style.PANEL, VolumeLogic.style(null, 0))
        // 1.2.0 backup: island slider -> panel, system stays system.
        assertEquals(VolumeLogic.Style.PANEL, VolumeLogic.style(null, 0))
        assertEquals(VolumeLogic.Style.SYSTEM, VolumeLogic.style(null, 1))
        // Stored choice wins over the legacy key, all three styles.
        // Ordinal 0 was the standalone vertical pill in 1.3.0; it is the
        // panel since 1.3.1, so that choice carries over to the panel.
        assertEquals(VolumeLogic.Style.PANEL, VolumeLogic.style(0, 1))
        assertEquals(VolumeLogic.Style.DYNAMIC_ISLAND, VolumeLogic.style(1, 0))
        assertEquals(VolumeLogic.Style.SYSTEM, VolumeLogic.style(2, 0))
        // Corrupt values fall back to the default, never crash.
        assertEquals(VolumeLogic.Style.PANEL, VolumeLogic.style(99, 0))
        assertEquals(VolumeLogic.Style.PANEL, VolumeLogic.style(-1, 1))
    }

    @Test fun touchFractionVerticalAndHorizontal() {
        // Vertical: top full, bottom silent, middle half; margin clamps.
        assertEquals(1f, VolumeLogic.touchFraction(true, 0f, 0f, 68f, 316f), 0.001f)
        assertEquals(0f, VolumeLogic.touchFraction(true, 0f, 316f, 68f, 316f), 0.001f)
        assertEquals(0.5f, VolumeLogic.touchFraction(true, 0f, 158f, 68f, 316f), 0.001f)
        assertEquals(1f, VolumeLogic.touchFraction(true, 0f, -40f, 68f, 316f), 0.001f)
        assertEquals(0f, VolumeLogic.touchFraction(true, 0f, 400f, 68f, 316f), 0.001f)
        // The whole right-edge column works, not just the pill's x range.
        assertEquals(0.5f, VolumeLogic.touchFraction(true, 999f, 158f, 68f, 316f), 0.001f)
        // Horizontal: left silent, right full.
        assertEquals(0f, VolumeLogic.touchFraction(false, 0f, 0f, 316f, 68f), 0.001f)
        assertEquals(1f, VolumeLogic.touchFraction(false, 316f, 0f, 316f, 68f), 0.001f)
        assertEquals(0.25f, VolumeLogic.touchFraction(false, 79f, 0f, 316f, 68f), 0.001f)
        assertEquals(0f, VolumeLogic.touchFraction(false, -10f, 0f, 316f, 68f), 0.001f)
        assertEquals(1f, VolumeLogic.touchFraction(false, 999f, 0f, 316f, 68f), 0.001f)
        // Degenerate sizes never divide by zero.
        assertTrue(VolumeLogic.touchFraction(true, 0f, 0f, 0f, 0f) == 0f)
        assertTrue(VolumeLogic.touchFraction(false, 0f, 0f, 0f, 0f) == 0f)
        // A mid-pill tap lands on the matching stream step.
        assertEquals(8, VolumeLogic.fractionToLevel(
            VolumeLogic.touchFraction(true, 0f, 150f, 68f, 316f), 15))
    }

    @Test fun relativeSlidingFollowsDeltaNotFingerPosition() {
        // Wafy's example: volume 70%, finger starts at the 100 spot and
        // slides to the 60 spot (delta -40) -> 30%, never a jump to 60/100.
        assertEquals(30, VolumeLogic.relativePercent(70, 60f - 100f))
        assertEquals(30, VolumeLogic.relativeLevel(
            startLevel = 70, max = 100, vertical = false,
            dx = 120f - 200f, dy = 0f, width = 200f, height = 48f))
        assertEquals(30, VolumeLogic.relativeLevel(
            startLevel = 70, max = 100, vertical = true,
            dx = 0f, dy = 68f, width = 48f, height = 170f))
        assertEquals(90, VolumeLogic.relativeLevel(
            startLevel = 70, max = 100, vertical = true,
            dx = 0f, dy = -34f, width = 48f, height = 170f))
        // 1.4.31 camera-right: leading at top, drag toward the
        // trailing bottom raises, drag up lowers (rotated
        // portrait drag-right).
        assertEquals(90, VolumeLogic.relativeLevel(
            startLevel = 70, max = 100, vertical = true,
            dx = 0f, dy = 34f, width = 48f, height = 170f,
            verticalLeadingAtBottom = false))
        assertEquals(30, VolumeLogic.relativeLevel(
            startLevel = 70, max = 100, vertical = true,
            dx = 0f, dy = -68f, width = 48f, height = 170f,
            verticalLeadingAtBottom = false))
        // A tap (zero delta) never changes the level, wherever it lands.
        assertEquals(70, VolumeLogic.relativeLevel(70, 100, false, 0f, 0f, 200f, 48f))
        assertEquals(70, VolumeLogic.relativeLevel(70, 100, true, 0f, 0f, 48f, 170f))
        // Real stream steps: media max 15, start 10, slide -1/3 travel -> 5.
        assertEquals(5, VolumeLogic.relativeLevel(10, 15, false, -80f, 0f, 240f, 48f))
    }

    @Test fun relativeSlidingClampsToRange() {
        assertEquals(100, VolumeLogic.relativePercent(70, 80f))
        assertEquals(0, VolumeLogic.relativePercent(70, -120f))
        assertEquals(15, VolumeLogic.relativeLevel(10, 15, false, 999f, 0f, 240f, 48f))
        assertEquals(0, VolumeLogic.relativeLevel(10, 15, true, 0f, 999f, 48f, 170f))
        assertEquals(0, VolumeLogic.relativeLevel(10, 0, false, 50f, 0f, 240f, 48f))
        assertEquals(10, VolumeLogic.relativeLevel(10, 15, false, 50f, 0f, 0f, 0f))
    }

    @Test fun mappingClampsAndPercents() {
        assertEquals(0, VolumeLogic.fractionToLevel(-0.5f, 15))
        assertEquals(15, VolumeLogic.fractionToLevel(1.5f, 15))
        assertEquals(0, VolumeLogic.percent(0, 15))
        assertEquals(100, VolumeLogic.percent(15, 15))
        assertEquals(47, VolumeLogic.percent(7, 15))
        assertEquals(0, VolumeLogic.percent(3, 0))
        assertEquals(0, VolumeLogic.fractionToLevel(0.5f, 0))
    }

    @Test fun islandVolumeGeometryOneSetBothOrientations() {
        // 1.4.32 (Wafy: portrait volume good, extend downward a
        // little, bar fatter; landscape identical rotated).
        // Track 6 -> 10dp, row 32 -> 36dp: with a 28dp camera
        // strip the card is 264x70dp single (was 264x66), call
        // 264x106 (was 264x98); landscape swaps the pair.
        assertEquals(10, VolumeLogic.TRACK_DP)
        assertEquals(36, VolumeLogic.ROW_DP)
        assertEquals(264, VolumeLogic.LENGTH_DP)
        assertEquals(30, VolumeLogic.RADIUS_DP)
        assertEquals(70, VolumeLogic.thicknessDp(28, callActive = false))
        assertEquals(106, VolumeLogic.thicknessDp(28, callActive = true))
        // Inside the slider, portrait insets both ways: icon
        // centre 22, track 40 -> 264-54, percent edge 14 from
        // trailing. Track length 170dp portrait AND landscape
        // (vertical had its own 30/30 insets = 204dp track).
        assertEquals(22, VolumeLogic.ICON_CENTER_DP)
        assertEquals(40, VolumeLogic.TRACK_START_DP)
        assertEquals(54, VolumeLogic.TRACK_END_INSET_DP)
        assertEquals(14, VolumeLogic.PERCENT_EDGE_INSET_DP)
        assertEquals(170, VolumeLogic.trackLengthDp())
    }

    @Test fun flickWhileVolumeOpenExtendsNeverToggles() {
        // 1.4.8 landscape jiggle: shake tail retriggered the flick
        // while the pill was open and toggled it closed/open.
        assertEquals(VolumeLogic.FlickAction.EXTEND, VolumeLogic.flickAction(
            VolumeLogic.Style.DYNAMIC_ISLAND, volumeOpen = true, panelOpen = false))
        assertEquals(VolumeLogic.FlickAction.OPEN, VolumeLogic.flickAction(
            VolumeLogic.Style.DYNAMIC_ISLAND, volumeOpen = false, panelOpen = false))
        assertEquals(VolumeLogic.FlickAction.EXTEND, VolumeLogic.flickAction(
            VolumeLogic.Style.PANEL, volumeOpen = false, panelOpen = true))
        assertEquals(VolumeLogic.FlickAction.SYSTEM, VolumeLogic.flickAction(
            VolumeLogic.Style.SYSTEM, volumeOpen = true, panelOpen = true))
    }
}
