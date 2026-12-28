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
    private val strokePath = Path()
    private val outlinePath = Path()
    private var radius = 0f
    private var topSquare = false
    private var pathDirty = true

    fun setColor(c: Int) { if (fill.color != c) { fill.color = c; invalidateSelf() } }
    fun setStroke(width: Int, c: Int) {
        if (stroke.strokeWidth != width.toFloat() || stroke.color != c) {
            stroke.strokeWidth = width.toFloat(); stroke.color = c
            pathDirty = true; invalidateSelf()
        }
    }
    /** Per-frame morph rect inside the laid-out box. Cheap: fields + invalidate. */
    fun setMorph(r: Rect, rad: Float, squareTop: Boolean) {
        setMorphF(r.left.toFloat(), r.top.toFloat(), r.right.toFloat(), r.bottom.toFloat(), rad, squareTop)
    }
    /** 1.4.33: float rect for the sidepill morph — the drawn
     *  edges follow the spring sub-pixel instead of stepping
     *  in Int quanta (anchored edge oscillated +-1px).
     *  1.4.50: capsule ends exact circular semicircles,
     *  expanded card continuous blend; path rebuilds only when
     *  rect/radius actually change (every morph frame, by
     *  design) as pure arithmetic into reused Paths - eight
     *  cubics, no allocation, same cost class as the old
     *  addRoundRect/drawRoundRect. */
    fun setMorphF(left: Float, top: Float, right: Float, bottom: Float,
                  rad: Float, squareTop: Boolean) {
        if (rect.left != left || rect.top != top || rect.right != right ||
            rect.bottom != bottom || radius != rad || topSquare != squareTop) {
            rect.set(left, top, right, bottom)
            radius = rad; topSquare = squareTop
            pathDirty = true
        }
        invalidateSelf()
    }
    private fun ensurePaths() {
        if (!pathDirty) return
        pathDirty = false
        // Notch: square top corners merging into the screen
        // edge, circular bottom corners only.
        ContinuousPath.build(path, rect, radius,
            topLeft = if (topSquare) 0f else radius,
            topRight = if (topSquare) 0f else radius)
        if (stroke.strokeWidth > 0f) {
            val i = stroke.strokeWidth / 2f
            // Notch stroke: extend above the top edge so no
            // hairline separates it from the screen edge.
            insetRect.set(rect.left + i,
                if (topSquare) rect.top - stroke.strokeWidth else rect.top + i,
                rect.right - i, rect.bottom - i)
            val sr = (radius - i).coerceAtLeast(0f)
            ContinuousPath.build(strokePath, insetRect, sr,
                topLeft = if (topSquare) 0f else sr,
                topRight = if (topSquare) 0f else sr)
        }
    }
    override fun draw(canvas: Canvas) {
        if (rect.width() <= 0f || rect.height() <= 0f) return
        ensurePaths()
        canvas.drawPath(path, fill)
        if (stroke.strokeWidth > 0f) canvas.drawPath(strokePath, stroke)
    }
    override fun getOutline(outline: Outline) {
        // The clip outline must match the drawn shape exactly
        // (capsule circular, square notch top) or children
        // leak / the notch clips back into a floating pill.
        ContinuousPath.build(outlinePath, rect, radius,
            topLeft = if (topSquare) 0f else radius,
            topRight = if (topSquare) 0f else radius)
        outline.setPath(outlinePath)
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
