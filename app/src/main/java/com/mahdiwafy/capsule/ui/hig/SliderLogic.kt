package com.mahdiwafy.capsule.ui.hig

import kotlin.math.round

/**
 * Material Slider hard-requires value == valueFrom + n*stepSize and
 * throws IllegalStateException otherwise (onSizeChanged, i.e. the
 * moment the page lays out). Stored/migrated values are not
 * guaranteed on-grid: 1.4.7 migrated notch width percent->dp and
 * produced e.g. 208dp for a 150..320 step-5 slider, crashing the
 * Landscape page on Wafy's phone (logcat 2026-12-24). Every slider
 * value is snapped onto the grid before it reaches the widget.
 */
object SliderLogic {
    fun snap(value: Float, from: Float, to: Float, step: Float): Float {
        val clamped = value.coerceIn(from, to)
        if (step <= 0f) return clamped
        var snapped = from + round((clamped - from) / step) * step
        if (snapped > to) snapped -= step
        return snapped.coerceIn(from, to)
    }
}
