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
        assertEquals(VolumeLogic.Style.HORIZONTAL_PILL, VolumeLogic.style(1, 0))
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

    @Test fun mappingClampsAndPercents() {
        assertEquals(0, VolumeLogic.fractionToLevel(-0.5f, 15))
        assertEquals(15, VolumeLogic.fractionToLevel(1.5f, 15))
        assertEquals(0, VolumeLogic.percent(0, 15))
        assertEquals(100, VolumeLogic.percent(15, 15))
        assertEquals(47, VolumeLogic.percent(7, 15))
        assertEquals(0, VolumeLogic.percent(3, 0))
        assertEquals(0, VolumeLogic.fractionToLevel(0.5f, 0))
    }
}
