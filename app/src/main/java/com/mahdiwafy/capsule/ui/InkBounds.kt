package com.mahdiwafy.capsule.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

/**
 * Measured ink inset of compact content (1.4.25 visual audit,
 * Wafy: trailing end margin still looked tighter than leading
 * after 1.4.23). Equal LAYOUT insets were never equal VISUAL
 * margins: the leading tinted icon's glyph sits inside its box
 * (ImageView padding size/10 plus the vector glyph's own
 * viewport inset — ic_timer's circle starts at x=3 of 24, so
 * ~0.2x the 25dp box ≈ 5dp), an app icon/avatar/photo fills its
 * box (inset 0), and trailing text ink sits its right side
 * bearing inside the advance width (~0-2dp, digit-dependent).
 * The overlay subtracts each side's measured ink inset from the
 * one end-margin value (PillGeometryLogic.inkCompensatedInsetPx)
 * so the ink itself sits at the slider margin on both ends,
 * island and sidepill. Measured once per bind (renders are
 * signature-cached, never per frame); the chrono ticker
 * re-adjusts its digit bearing every second.
 */
internal object InkBounds {
    enum class Edge { LEFT, RIGHT, TOP, BOTTOM }

    /** Ink inset from [edge] of the content box that faces the
     *  pill end. Rows (ringing call, idle cell, answer buttons)
     *  recurse into the child at that edge. */
    fun inkInsetPx(child: View?, edge: Edge): Int {
        child ?: return 0
        return when (child) {
            is LinearLayout -> {
                if (child.childCount == 0) 0
                else inkInsetPx(
                    if (edge == Edge.LEFT || edge == Edge.TOP)
                        child.getChildAt(0)
                    else child.getChildAt(child.childCount - 1), edge)
            }
            // A background (Answer pill) is ink to the box edge.
            is TextView -> if (child.background != null) 0 else when (edge) {
                Edge.LEFT -> textLeftBearingPx(child)
                Edge.RIGHT -> textRightBearingPx(child)
                // Rotated trailing text: caller passes RIGHT (the
                // text's right end is the pill's outer end).
                Edge.TOP, Edge.BOTTOM -> 0
            }
            is ImageView -> imageInkInsetPx(child, edge)
            // Equalizer bars and the progress ring draw to their
            // box edges (last bar ends at width, ring stroke is
            // centred on the oval inset by half the stroke).
            else -> 0
        }
    }

    /** Right side bearing: advance width minus ink right edge.
     *  1.4.69: a trailing digit reports the CONSTANT slot
     *  bearing — the old per-digit bearing (1 ink sits far
     *  inside its advance) made the ticker translate the whole
     *  chrono label every second, which was the movement. */
    fun textRightBearingPx(tv: TextView): Int {
        val text = tv.text?.toString().orEmpty()
        if (text.isEmpty()) return 0
        if (text.last().isDigit()) return tv.paint.digitSlotBearingPx()
        val bounds = Rect()
        tv.paint.getTextBounds(text, 0, text.length, bounds)
        return (tv.paint.measureText(text) - bounds.right).roundToInt()
    }

    /** Left side bearing: ink left edge inside the advance box. */
    fun textLeftBearingPx(tv: TextView): Int {
        val text = tv.text?.toString().orEmpty()
        if (text.isEmpty()) return 0
        if (text.first().isDigit()) return tv.paint.digitSlotBearingPx()
        val bounds = Rect()
        tv.paint.getTextBounds(text, 0, text.length, bounds)
        return bounds.left
    }

    /** Draw the ImageView exactly as bound (padding, scale type,
     *  circular clip) into a small bitmap and scan alpha for the
     *  ink bounds — the only honest measure for arbitrary app
     *  icons, avatars and vector glyphs alike. */
    private fun imageInkInsetPx(iv: ImageView, edge: Edge): Int {
        val lp = iv.layoutParams
        val w = lp?.width?.takeIf { it > 0 } ?: iv.measuredWidth
        val h = lp?.height?.takeIf { it > 0 } ?: iv.measuredHeight
        if (w <= 0 || h <= 0) return 0
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        try {
            iv.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            iv.layout(0, 0, w, h)
            iv.draw(Canvas(bmp))
            var minX = w; var minY = h; var maxX = -1; var maxY = -1
            val row = IntArray(w)
            for (y in 0 until h) {
                bmp.getPixels(row, 0, w, 0, y, w, 1)
                for (x in 0 until w) {
                    if ((row[x] ushr 24) > 32) {
                        if (x < minX) minX = x
                        if (x > maxX) maxX = x
                        if (y < minY) minY = y
                        if (y > maxY) maxY = y
                    }
                }
            }
            if (maxX < 0) return 0 // no ink: nothing to align
            return when (edge) {
                Edge.LEFT -> minX
                Edge.RIGHT -> w - 1 - maxX
                Edge.TOP -> minY
                Edge.BOTTOM -> h - 1 - maxY
            }
        } finally {
            bmp.recycle()
        }
    }
}
