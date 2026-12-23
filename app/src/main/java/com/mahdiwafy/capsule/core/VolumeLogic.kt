package com.mahdiwafy.capsule.core

import android.media.AudioManager
import kotlin.math.roundToInt

/**
 * Pure volume mapping for the flick volume slider, unit-tested.
 * The slider works in stream steps (0..max) so every haptic tick is one
 * real volume step; percent is display only.
 */
object VolumeLogic {
    /**
     * Volume slider style, stored as its ordinal under
     * [Prefs.VOLUME_SLIDER_STYLE]: the tools panel with the vertical
     * pill on its right side (default since 1.3.1; ordinal 0 was the
     * standalone vertical pill in 1.3.0, so that choice becomes the
     * panel), the horizontal pill under the island, or Android's own
     * volume panel.
     */
    enum class Style { PANEL, HORIZONTAL_PILL, SYSTEM }

    /**
     * Resolve the stored style. [stored] is the 1.3.0+ value (null when
     * absent — fresh install or a backup from before 1.3.0); [legacy] is
     * the 1.2.0 two-way value (0 = island slider, 1 = system panel), so an
     * old "System slider" choice survives the upgrade and an old island
     * choice becomes the new default, the panel.
     */
    fun style(stored: Int?, legacy: Int): Style = when {
        stored != null -> Style.entries.getOrElse(stored) { Style.PANEL }
        legacy == 1 -> Style.SYSTEM
        else -> Style.PANEL
    }

    /**
     * Finger position inside the drawn pill -> volume fraction. Vertical:
     * top is full, bottom is silent. Horizontal: left is silent, right is
     * full. Positions outside the pill (the generous touch margin) clamp,
     * so sliding past an end still lands on 0 / 100 percent.
     */
    fun touchFraction(vertical: Boolean, x: Float, y: Float, width: Float, height: Float): Float =
        if (vertical) {
            if (height <= 0f) 0f else (1f - y / height).coerceIn(0f, 1f)
        } else {
            if (width <= 0f) 0f else (x / width).coerceIn(0f, 1f)
        }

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
