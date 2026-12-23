package com.mahdiwafy.capsule.core

import android.content.Context
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Precise, moment-specific touch feedback (poni33). */
object Haptics {
    enum class Moment(val primitive: Int, val scale: Float, val fallback: Int) {
        TAP(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.4f, VibrationEffect.EFFECT_CLICK),
        EXPAND_SNAP(VibrationEffect.Composition.PRIMITIVE_TICK, 0.6f, VibrationEffect.EFFECT_TICK),
        COLLAPSE(VibrationEffect.Composition.PRIMITIVE_TICK, 0.35f, VibrationEffect.EFFECT_TICK),
        THRESHOLD(VibrationEffect.Composition.PRIMITIVE_TICK, 0.5f, VibrationEffect.EFFECT_TICK),
        SWAP(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.5f, VibrationEffect.EFFECT_CLICK),
        DISMISS(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.7f, VibrationEffect.EFFECT_TICK),
        LONG_PRESS_TOOLS(VibrationEffect.Composition.PRIMITIVE_THUD, 0.5f, VibrationEffect.EFFECT_HEAVY_CLICK),
        ANSWER(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.8f, VibrationEffect.EFFECT_CLICK),
        DECLINE(VibrationEffect.Composition.PRIMITIVE_THUD, 0.8f, VibrationEffect.EFFECT_HEAVY_CLICK),
        TOOL_ON(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.55f, VibrationEffect.EFFECT_CLICK),
        TOOL_OFF(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.45f, VibrationEffect.EFFECT_TICK),
    }

    /** 0 off, 1 soft, 2 normal, 3 strong. */
    fun multiplier(level: Int): Float = when (level.coerceIn(0, 3)) {
        0 -> 0f; 1 -> 0.55f; 2 -> 1f; else -> 1.35f
    }

    fun scaledScale(moment: Moment, level: Int): Float =
        (moment.scale * multiplier(level)).coerceIn(0.05f, 1f)

    private var cachedVibrator: Vibrator? = null
    private val supportCache = mutableMapOf<Int, Boolean>()

    fun play(context: Context, moment: Moment, level: Int) {
        if (level <= 0) return
        try {
            val vibrator = cachedVibrator ?: context.applicationContext
                .getSystemService(VibratorManager::class.java)?.defaultVibrator?.also { cachedVibrator = it }
                ?: return
            if (!vibrator.hasVibrator()) return
            val supported = supportCache.getOrPut(moment.primitive) {
                vibrator.areAllPrimitivesSupported(moment.primitive)
            }
            val effect = if (supported) {
                VibrationEffect.startComposition()
                    .addPrimitive(moment.primitive, scaledScale(moment, level))
                    .compose()
            } else {
                VibrationEffect.createPredefined(moment.fallback)
            }
            // USAGE_TOUCH lets One UI/Android touch-feedback and intensity
            // settings govern the result instead of bypassing them.
            // VibrationAttributes is API 33+; on 31/32 fall back plainly
            // (unguarded, this threw and haptics silently never fired).
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
            } else {
                @Suppress("DEPRECATION") vibrator.vibrate(effect)
            }
        } catch (_: Exception) {
        }
    }
}

/** Fires once when a drag crosses [threshold]; rearms only below 45% of it. */
class ThresholdHapticTracker {
    private val fired = mutableSetOf<String>()
    fun reset() = fired.clear()
    fun update(key: String, value: Float, threshold: Float): Boolean {
        if (value < threshold * 0.45f) fired.remove(key)
        return value >= threshold && fired.add(key)
    }
}
