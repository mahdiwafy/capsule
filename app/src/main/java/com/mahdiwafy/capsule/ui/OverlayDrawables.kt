package com.mahdiwafy.capsule.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.PixelFormat
import android.view.View
import androidx.core.view.isVisible

/** Overlay drawables extracted from IslandOverlay.kt (mechanical split, no behavior change). */

internal class SoftShadowView(ctx: Context) : View(ctx) {
    val pad: Int = 0
    var strength = 0f
        private set
    fun setStrength(v: Float) { strength = v.coerceIn(0f, 1f) }
    fun shape(w: Int, h: Int, r: Float, topSquare: Boolean = false) {}
    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        alpha = 0f
        isVisible = false
    }
}

/**
 * Morphing pill background (1.3.2 lag audit). The pill VIEW is laid out
 * once per morph at the bounding box (target + overshoot slack); per
 * frame only this drawable's rect/radius, the view's clipBounds/outline
 * and a translation change — no layoutParams, requestLayout or
 * updateViewLayout in the hot path, and no allocation (paints/path/
 * radii are reused). Content hosts stay locked at final size and are
 * revealed by the clip, exactly as the old resizing pill revealed them.
 */
internal class PillBackground : Drawable() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rect = RectF()
    private val insetRect = RectF()
    private val path = Path()
    private val radii = FloatArray(8)
    private var radius = 0f
    private var topSquare = false

    fun setColor(c: Int) { if (fill.color != c) { fill.color = c; invalidateSelf() } }
    fun setStroke(width: Int, c: Int) {
        if (stroke.strokeWidth != width.toFloat() || stroke.color != c) {
            stroke.strokeWidth = width.toFloat(); stroke.color = c; invalidateSelf()
        }
    }
    /** Per-frame morph rect inside the laid-out box. Cheap: fields + invalidate. */
    fun setMorph(r: Rect, rad: Float, squareTop: Boolean) {
        rect.set(r.left.toFloat(), r.top.toFloat(), r.right.toFloat(), r.bottom.toFloat())
        radius = rad; topSquare = squareTop
        invalidateSelf()
    }
    /** 1.4.33: float rect for the sidepill morph — the drawn
     *  edges follow the spring sub-pixel instead of stepping
     *  in Int quanta (anchored edge oscillated +-1px). */
    fun setMorphF(left: Float, top: Float, right: Float, bottom: Float,
                  rad: Float, squareTop: Boolean) {
        rect.set(left, top, right, bottom)
        radius = rad; topSquare = squareTop
        invalidateSelf()
    }
    override fun draw(canvas: Canvas) {
        if (rect.width() <= 0f || rect.height() <= 0f) return
        if (topSquare) {
            // Notch (1.4.6): square top corners merging into the
            // screen edge, rounded bottom corners only.
            MorphLogic.notchRadiiPx(radius).copyInto(radii)
            path.reset(); path.addRoundRect(rect, radii, Path.Direction.CW)
            canvas.drawPath(path, fill)
            if (stroke.strokeWidth > 0f) {
                // Stroke the sides/bottom only: extend the rect above
                // the top edge so no hairline separates the notch
                // from the screen edge it hangs from.
                val i = stroke.strokeWidth / 2f
                insetRect.set(rect.left + i, rect.top - stroke.strokeWidth,
                    rect.right - i, rect.bottom - i)
                path.reset(); path.addRoundRect(insetRect, radii, Path.Direction.CW)
                canvas.drawPath(path, stroke)
            }
        } else {
            canvas.drawRoundRect(rect, radius, radius, fill)
            if (stroke.strokeWidth > 0f) {
                val i = stroke.strokeWidth / 2f
                insetRect.set(rect.left + i, rect.top + i, rect.right - i, rect.bottom - i)
                canvas.drawRoundRect(insetRect, radius - i, radius - i, stroke)
            }
        }
    }
    override fun getOutline(outline: Outline) {
        if (topSquare) {
            // The clip outline must match the notch shape: a plain
            // round-rect outline rounded the top corners and clipped
            // the notch back into a floating pill (1.4.6 regression).
            MorphLogic.notchRadiiPx(radius).copyInto(radii)
            path.reset(); path.addRoundRect(rect, radii, Path.Direction.CW)
            outline.setPath(path)
        } else {
            outline.setRoundRect(kotlin.math.round(rect.left).toInt(),
                kotlin.math.round(rect.top).toInt(),
                kotlin.math.round(rect.right).toInt(),
                kotlin.math.round(rect.bottom).toInt(), radius)
        }
    }
    override fun setAlpha(alpha: Int) { fill.alpha = alpha; invalidateSelf() }
    override fun setColorFilter(cf: android.graphics.ColorFilter?) { fill.colorFilter = cf; invalidateSelf() }
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * The island itself: a black pill drawn around the punch-hole camera that morphs between
 * IDLE (just the pill), COMPACT (icon left of the camera, info right of it) and EXPANDED
 * (a full card with controls). Lives in a TYPE_ACCESSIBILITY_OVERLAY window, so it draws
 * above the status bar, the lock screen and full-screen apps without "draw over apps".
 */
