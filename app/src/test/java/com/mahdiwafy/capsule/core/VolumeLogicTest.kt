package com.mahdiwafy.capsule.core

import android.media.AudioManager
import org.junit.Assert.assertEquals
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
