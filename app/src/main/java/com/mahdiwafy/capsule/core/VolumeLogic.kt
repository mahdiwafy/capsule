package com.mahdiwafy.capsule.core

import android.media.AudioManager
import kotlin.math.roundToInt

/**
 * Pure volume mapping for the island slider (1.2.0), unit-tested.
 * The slider works in stream steps (0..max) so every haptic tick is one
 * real volume step; percent is display only.
 */
object VolumeLogic {
    /** Which stream the flick controls: the call stream during a call, else media. */
    fun chooseStream(audioMode: Int): Int = when (audioMode) {
        AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION ->
            AudioManager.STREAM_VOICE_CALL
        else -> AudioManager.STREAM_MUSIC
    }

    fun isCallStream(stream: Int) = stream == AudioManager.STREAM_VOICE_CALL

    fun clampLevel(level: Int, max: Int) = level.coerceIn(0, max.coerceAtLeast(0))

    fun levelToFraction(level: Int, max: Int): Float =
        if (max <= 0) 0f else clampLevel(level, max).toFloat() / max

    fun fractionToLevel(fraction: Float, max: Int): Int =
        if (max <= 0) 0 else (fraction.coerceIn(0f, 1f) * max).roundToInt()

    fun percent(level: Int, max: Int): Int =
        if (max <= 0) 0 else (levelToFraction(level, max) * 100).roundToInt()
}
