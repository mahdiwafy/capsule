package com.mahdiwafy.capsule.ui

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import com.mahdiwafy.capsule.core.ContinuousCorner

/**
 * Rounded corners (1.4.50): continuous blend on card/button
 * surfaces, exact circular on capsule surfaces (island /
 * sidepill / notch pill ends are full semicircles) - see
 * core/CornerRadius.kt for the standard and the audit.
 *
 * Building a path is pure arithmetic into a caller-owned
 * [Path]: no allocation, so the morph hot path can rebuild
 * per frame exactly as it did with addRoundRect, and callers
 * cache the path whenever the rect is unchanged.
 */
object ContinuousPath {
    /**
     * Build the continuous-corner rect [r] into [path] (reset
     * first). [radius] is the nominal radius in px; per-corner
     * radii override it (0 = square corner, e.g. notch top or
     * sheet bottom). Extents cap at half the rect side, so a
     * nominal radius larger than half the height (nested
     * concentric elements) flattens gracefully instead of
     * chopping.
     */
    fun build(
        path: Path, r: RectF, radius: Float,
        topLeft: Float = radius, topRight: Float = radius,
        bottomRight: Float = radius, bottomLeft: Float = radius,
    ) {
        val w = r.width(); val h = r.height()
        path.reset()
        if (w <= 0f || h <= 0f) return
        val minSide = minOf(w, h)
        val tlF = ContinuousCorner.capsuleFade(topLeft, minSide)
        val trF = ContinuousCorner.capsuleFade(topRight, minSide)
        val brF = ContinuousCorner.capsuleFade(bottomRight, minSide)
        val blF = ContinuousCorner.capsuleFade(bottomLeft, minSide)
        val tlx = ContinuousCorner.extent(topLeft, w / 2f, tlF)
        val tly = ContinuousCorner.extent(topLeft, h / 2f, tlF)
        val trx = ContinuousCorner.extent(topRight, w / 2f, trF)
        val trY = ContinuousCorner.extent(topRight, h / 2f, trF)
        val brx = ContinuousCorner.extent(bottomRight, w / 2f, brF)
        val bry = ContinuousCorner.extent(bottomRight, h / 2f, brF)
        val blx = ContinuousCorner.extent(bottomLeft, w / 2f, blF)
        val bly = ContinuousCorner.extent(bottomLeft, h / 2f, blF)
        // Clockwise from the top edge, after the top-left corner.
        path.moveTo(r.left + tlx, r.top)
        path.lineTo(r.right - trx, r.top)
        corner(path, r.right, r.top, r.right - trx, r.top, r.right, r.top + trY, trF)
        path.lineTo(r.right, r.bottom - bry)
        corner(path, r.right, r.bottom, r.right, r.bottom - bry, r.right - brx, r.bottom, brF)
        path.lineTo(r.left + blx, r.bottom)
        corner(path, r.left, r.bottom, r.left + blx, r.bottom, r.left, r.bottom - bly, blF)
        path.lineTo(r.left, r.top + tly)
        corner(path, r.left, r.top, r.left, r.top + tly, r.left + tlx, r.top, tlF)
        path.close()
    }

    /**
     * One corner from edge point A to edge point B around the
     * rect corner C: Apple's three cubics (unit frame (0,1) to
     * (1,0), x along C->B, y along C->A), scaled by the two
     * extents so a short axis caps without a flat chop.
     */
    private fun corner(
        path: Path, cx: Float, cy: Float,
        ax: Float, ay: Float, bx: Float, by: Float, fade: Float,
    ) {
        if ((ax == cx && ay == cy) || (bx == cx && by == cy)) {
            path.lineTo(cx, cy)
            path.lineTo(bx, by)
            return
        }
        val ux = bx - cx; val uy = by - cy   // x axis, length = extent B
        val vx = ax - cx; val vy = ay - cy   // y axis, length = extent A
        var i = 0
        while (i < 18) {
            val s0 = ContinuousCorner.segment(i, fade)
            val s1 = ContinuousCorner.segment(i + 1, fade)
            val s2 = ContinuousCorner.segment(i + 2, fade)
            val s3 = ContinuousCorner.segment(i + 3, fade)
            val s4 = ContinuousCorner.segment(i + 4, fade)
            val s5 = ContinuousCorner.segment(i + 5, fade)
            path.cubicTo(
                cx + s0 * ux + s1 * vx,
                cy + s0 * uy + s1 * vy,
                cx + s2 * ux + s3 * vx,
                cy + s2 * uy + s3 * vy,
                cx + s4 * ux + s5 * vx,
                cy + s4 * uy + s5 * vy,
            )
            i += 6
        }
    }
}

/**
 * Rounded background drawable replacing
 * GradientDrawable for rounded surfaces (1.4.48, curve 1.4.50). Fill +
 * optional stroke; the path is cached and rebuilt only when
 * bounds or radius change, never per draw. [getOutline]
 * returns the same continuous path so clipToOutline clips
 * children and ripples to the true shape. GradientDrawable
 * remains only for exact circles (queue, dots, avatars).
 */
class ContinuousDrawable(
    color: Int,
    private var radiusPx: Float,
    private val topRadiusPx: Float = radiusPx,
    private val bottomRadiusPx: Float = radiusPx,
) : Drawable() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rect = RectF()
    private val insetRect = RectF()
    private val path = Path()
    private val strokePath = Path()
    private var pathKey = Long.MIN_VALUE

    fun setColor(c: Int) {
        if (fill.color != c) { fill.color = c; invalidateSelf() }
    }

    fun setStroke(widthPx: Int, c: Int) {
        if (stroke.strokeWidth != widthPx.toFloat() || stroke.color != c) {
            stroke.strokeWidth = widthPx.toFloat(); stroke.color = c; invalidateSelf()
        }
    }

    fun setRadiusPx(r: Float) {
        if (radiusPx != r) { radiusPx = r; pathKey = Long.MIN_VALUE; invalidateSelf() }
    }

    private fun ensurePath(): Boolean {
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0) return false
        val key = (b.left.toLong() shl 48) xor (b.top.toLong() shl 32) xor
            (b.right.toLong() shl 16) xor b.bottom.toLong() xor
            (radiusPx.toRawBits().toLong() shl 1)
        if (key != pathKey) {
            pathKey = key
            rect.set(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
            ContinuousPath.build(
                path, rect, radiusPx,
                topLeft = topRadiusPx, topRight = topRadiusPx,
                bottomRight = bottomRadiusPx, bottomLeft = bottomRadiusPx,
            )
            if (stroke.strokeWidth > 0f) {
                val i = stroke.strokeWidth / 2f
                insetRect.set(rect.left + i, rect.top + i, rect.right - i, rect.bottom - i)
                ContinuousPath.build(
                    strokePath, insetRect, (radiusPx - i).coerceAtLeast(0f),
                    topLeft = (topRadiusPx - i).coerceAtLeast(0f),
                    topRight = (topRadiusPx - i).coerceAtLeast(0f),
                    bottomRight = (bottomRadiusPx - i).coerceAtLeast(0f),
                    bottomLeft = (bottomRadiusPx - i).coerceAtLeast(0f),
                )
            }
        }
        return true
    }

    override fun onBoundsChange(bounds: Rect) { pathKey = Long.MIN_VALUE }

    override fun draw(canvas: Canvas) {
        if (!ensurePath()) return
        canvas.drawPath(path, fill)
        if (stroke.strokeWidth > 0f) canvas.drawPath(strokePath, stroke)
    }

    override fun getOutline(outline: Outline) {
        if (ensurePath()) outline.setPath(path)
        else super.getOutline(outline)
    }

    override fun setAlpha(alpha: Int) { fill.alpha = alpha; invalidateSelf() }
    override fun setColorFilter(cf: ColorFilter?) { fill.colorFilter = cf; invalidateSelf() }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * The same corner for Material components (buttons,
 * chips, outlined text fields), via their ShapeAppearanceModel
 * - so no Material surface keeps circular corners either.
 * Local frame (Material convention): corner at the origin,
 * path from (0, extentY) to (extentX, 0); extents cap at half
 * the bounds side, exactly like [ContinuousPath].
 */
class ContinuousCornerTreatment :
    com.google.android.material.shape.CornerTreatment() {
    override fun getCornerPath(
        shapePath: com.google.android.material.shape.ShapePath,
        angle: Float, interpolation: Float,
        bounds: RectF,
        cornerSize: com.google.android.material.shape.CornerSize,
    ) {
        val r = cornerSize.getCornerSize(bounds) * interpolation
        val fade = ContinuousCorner.capsuleFade(r, minOf(bounds.width(), bounds.height()))
        val ex = ContinuousCorner.extent(r, bounds.width() / 2f, fade)
        val ey = ContinuousCorner.extent(r, bounds.height() / 2f, fade)
        shapePath.reset(0f, ey, 180f, 180f - angle)
        var i = 0
        while (i < 18) {
            shapePath.cubicToPoint(
                ContinuousCorner.segment(i, fade) * ex,
                ContinuousCorner.segment(i + 1, fade) * ey,
                ContinuousCorner.segment(i + 2, fade) * ex,
                ContinuousCorner.segment(i + 3, fade) * ey,
                ContinuousCorner.segment(i + 4, fade) * ex,
                ContinuousCorner.segment(i + 5, fade) * ey,
            )
            i += 6
        }
    }
}

/** ShapeAppearanceModel with Capsule corners at [radiusPx]. */
fun continuousShape(radiusPx: Float):
    com.google.android.material.shape.ShapeAppearanceModel =
    com.google.android.material.shape.ShapeAppearanceModel.builder()
        .setAllCorners(ContinuousCornerTreatment())
        .setAllCornerSizes(radiusPx)
        .build()
