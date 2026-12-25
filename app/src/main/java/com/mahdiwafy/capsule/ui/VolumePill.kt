package com.mahdiwafy.capsule.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.PathInterpolator
import androidx.core.content.ContextCompat
import com.mahdiwafy.capsule.R
import com.mahdiwafy.capsule.core.VolumeLogic
import kotlin.math.roundToInt

/**
 * One volume slider as a thin Apple-style row/column (1.3.5 redesign):
 * a small icon, a slim 6dp track with a muted fill, and the percent —
 * nothing else. Before 1.3.5 each slider was a full 48dp capsule pill
 * (fill slab + icon + percent inside it), and two of them stacked in a
 * call made a fat oval that covered the UI. Now the island morphs into
 * a slim rounded-rect card below the punch-hole camera holding one
 * thin row (media), or two thin rows in a call (media + in-call); the
 * panel and the landscape island use the same thin track vertically
 * (icon on top, percent at the bottom, 48dp wide instead of 64dp).
 *
 * Sliding is RELATIVE (1.3.2): the level follows the finger's delta
 * from where the drag started (see VolumeLogic.relativeLevel), mapped
 * over the drawn track length ([dragSpanPx]), so a tap never jumps
 * the volume to the tapped spot.
 *
 * Draw path allocates nothing: paints, rects, interpolator and the
 * percent string are cached (percent text rebuilt only when the level
 * actually changes). No layout/resize per frame — the morph only
 * clips/translates (1.3.2 lesson).
 */
class VolumePillView(
    ctx: Context,
    val vertical: Boolean,
    @Suppress("UNUSED_PARAMETER") outline: Boolean,
    touchPadDp: Int = 8,
    iconRes: Int = R.drawable.ic_volume,
) : View(ctx) {

    /** Kept for callers that sized touch room around the old pill. */
    val touchPad: Int = ctx.dp(touchPadDp)

    /** Vertical only: leading end (icon) at the bottom when
     *  camera-left, at the top when camera-right — the portrait
     *  row (icon left, percent right) rotated (1.4.31). Fill
     *  grows from the leading end toward the trailing percent. */
    var leadingAtBottom: Boolean = true
        set(value) { if (field != value) { field = value; invalidate() } }

    var percent: Int = 0
        private set
    private var percentText = "0%"

    private var targetFraction = 0f
    private var shownFraction = 0f
    private var fillAnimator: ValueAnimator? = null

    /** Accessibility step (TalkBack scroll): +1 / -1 stream step. */
    var onStep: ((Int) -> Unit)? = null

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TRACK }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textSize = ctx.dp(13f).toFloat()
        color = Color.WHITE
    }
    private val icon: Drawable? = ContextCompat.getDrawable(ctx, iconRes)
    private val track = RectF()
    private val fillRect = RectF()

    // Cached dp geometry (no dp() math in onDraw).
    private val iconSize = ctx.dp(18)
    private val trackThick = ctx.dp(6).toFloat()
    private val trackRadius = trackThick / 2f
    // Horizontal row: icon centre, track ends, percent right edge.
    private val hIconCx = ctx.dp(22).toFloat()
    private val hTrackStart = ctx.dp(40).toFloat()
    private val hTrackEndInset = ctx.dp(54).toFloat()
    private val hPctRightInset = ctx.dp(14).toFloat()
    // Vertical column: icon centre from top, track ends, percent centre
    // from the bottom.
    private val vIconCy = ctx.dp(14).toFloat()
    private val vTrackStart = ctx.dp(30).toFloat()
    private val vTrackEndInset = ctx.dp(30).toFloat()
    private val vPctBottomInset = ctx.dp(14).toFloat()

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        isClickable = true
    }

    /** Length of the drawn track: a full-track drag = 0→100%. */
    fun dragSpanPx(): Float = if (vertical) {
        (height - vTrackStart - vTrackEndInset).coerceAtLeast(1f)
    } else {
        (width - hTrackStart - hTrackEndInset).coerceAtLeast(1f)
    }

    /** Set the level; [animate] glides the fill (hardware keys), a drag sets it directly. */
    fun setLevel(level: Int, max: Int, animate: Boolean) {
        val p = VolumeLogic.percent(level, max)
        if (p != percent) { percent = p; percentText = "$p%" }
        val target = VolumeLogic.levelToFraction(level, max)
        if (!animate && target == shownFraction && fillAnimator?.isRunning != true) {
            targetFraction = target
            return
        }
        targetFraction = target
        fillAnimator?.cancel()
        if (animate && shownFraction != targetFraction) {
            val from = shownFraction
            fillAnimator = ValueAnimator.ofFloat(from, targetFraction).apply {
                duration = 180
                interpolator = FILL_INTERPOLATOR
                addUpdateListener { shownFraction = it.animatedValue as Float; invalidate() }
                start()
            }
        } else {
            shownFraction = targetFraction
        }
        invalidate()
    }

    override fun onDetachedFromWindow() {
        fillAnimator?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val f = shownFraction.coerceIn(0f, 1f)
        val iconCx: Float
        val iconCy: Float
        if (vertical) {
            val cx = width / 2f
            val top = vTrackStart
            val bottom = height - vTrackEndInset
            track.set(cx - trackThick / 2f, top, cx + trackThick / 2f, bottom)
            canvas.drawRoundRect(track, trackRadius, trackRadius, trackPaint)
            if (f > 0f) {
                // Fill grows from the leading end; at least a round
                // cap long so a low level reads as a dot.
                if (leadingAtBottom) {
                    val fillTop = (bottom - (bottom - top) * f)
                        .coerceAtMost(bottom - trackThick)
                    fillRect.set(track.left, fillTop, track.right, bottom)
                } else {
                    val fillBottom = (top + (bottom - top) * f)
                        .coerceAtLeast(top + trackThick)
                    fillRect.set(track.left, top, track.right, fillBottom)
                }
                canvas.drawRoundRect(fillRect, trackRadius, trackRadius, fillPaint)
            }
            iconCx = cx
            iconCy = if (leadingAtBottom) height - vIconCy else vIconCy
            textPaint.textAlign = Paint.Align.CENTER
            val pctCy = if (leadingAtBottom) vPctBottomInset
                else height - vPctBottomInset
            val baseline = pctCy -
                (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(percentText, cx, baseline, textPaint)
        } else {
            val cy = height / 2f
            val left = hTrackStart
            val right = width - hTrackEndInset
            track.set(left, cy - trackThick / 2f, right, cy + trackThick / 2f)
            canvas.drawRoundRect(track, trackRadius, trackRadius, trackPaint)
            if (f > 0f) {
                val fillRight = (left + (right - left) * f)
                    .coerceAtLeast(left + trackThick)
                fillRect.set(left, track.top, fillRight, track.bottom)
                canvas.drawRoundRect(fillRect, trackRadius, trackRadius, fillPaint)
            }
            iconCx = hIconCx; iconCy = cy
            textPaint.textAlign = Paint.Align.RIGHT
            val baseline = cy - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(percentText, width - hPctRightInset, baseline, textPaint)
        }
        icon?.let {
            it.setTint(Color.WHITE)
            it.alpha = if (percent == 0) 140 else 255
            it.setBounds(
                (iconCx - iconSize / 2).roundToInt(), (iconCy - iconSize / 2).roundToInt(),
                (iconCx + iconSize / 2).roundToInt(), (iconCy + iconSize / 2).roundToInt(),
            )
            it.draw(canvas)
        }
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.className = "android.widget.SeekBar"
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD)
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD)
    }

    override fun performAccessibilityAction(action: Int, args: Bundle?): Boolean = when (action) {
        AccessibilityNodeInfo.ACTION_SCROLL_FORWARD -> { onStep?.invoke(1); true }
        AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD -> { onStep?.invoke(-1); true }
        else -> super.performAccessibilityAction(action, args)
    }

    companion object {
        // Thin track on island-black: dark grey rail, muted light fill
        // (not the old near-white slab), white icon/percent.
        private val TRACK = 0xFF3A3A3C.toInt()
        private val FILL = 0xFFD1D1D6.toInt()
        private val FILL_INTERPOLATOR = PathInterpolator(0.22f, 1f, 0.36f, 1f)
    }
}
