package com.mahdiwafy.capsule.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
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
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The volume slider as one full capsule, in either orientation: a
 * rounded pill track, a clean fill that grows from the bottom
 * (vertical, inside the tools panel) or the left (horizontal, the
 * island morphs down into a slim ~260x48dp pill below the punch-hole
 * camera since 1.3.4 — expanding around the hole let the camera slice
 * through the old near-white fill), the speaker inside the pill at
 * the quiet end and a small percent at the loud end. Nothing else —
 * no thumb, no ticks, no card around it.
 *
 * Sliding is RELATIVE (1.3.2): the level follows the finger's delta
 * from where the drag started (see VolumeLogic.relativeLevel), so a
 * tap never jumps the volume to the tapped spot.
 *
 * The view is larger than the pill it draws: the extra margin is touch
 * room, so a finger landing beside the pill still drags it.
 *
 * Draw path allocates nothing: paints, rects, path, interpolator and
 * the percent string are cached (percent text rebuilt only when the
 * level actually changes).
 */
class VolumePillView(
    ctx: Context,
    val vertical: Boolean,
    private val outline: Boolean,
    touchPadDp: Int = 8,
    iconRes: Int = R.drawable.ic_volume,
) : View(ctx) {

    /** Touch margin around the drawn pill, each side. */
    val touchPad: Int = ctx.dp(touchPadDp)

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
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = ctx.dp(1f).toFloat()
        color = 0x33FFFFFF
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textSize = ctx.dp(13f).toFloat()
    }
    private val icon: Drawable? = ContextCompat.getDrawable(ctx, iconRes)
    private val pill = RectF()
    private val fillRect = RectF()
    private val strokeRect = RectF()
    private val clip = Path()

    // Cached dp geometry (no dp() math in onDraw).
    private val iconSize = ctx.dp(24)
    private val iconInset = ctx.dp(28).toFloat()
    private val pctInsetV = ctx.dp(24).toFloat()
    private val pctInsetH = ctx.dp(32).toFloat()

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        isClickable = true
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
        val pad = touchPad.toFloat()
        pill.set(pad, pad, width - pad, height - pad)
        val radius = min(pill.width(), pill.height()) / 2f
        canvas.drawRoundRect(pill, radius, radius, trackPaint)

        // Fill, clipped to the capsule so its leading edge stays pill-shaped.
        val f = shownFraction.coerceIn(0f, 1f)
        if (f > 0f) {
            if (vertical) {
                val top = pill.bottom - pill.height() * f
                fillRect.set(pill.left, top, pill.right, pill.bottom)
            } else {
                val right = pill.left + pill.width() * f
                fillRect.set(pill.left, pill.top, right, pill.bottom)
            }
            clip.reset()
            clip.addRoundRect(pill, radius, radius, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(clip)
            canvas.drawRect(fillRect, fillPaint)
            canvas.restore()
        }
        if (outline) {
            val inset = strokePaint.strokeWidth / 2f
            strokeRect.set(pill.left + inset, pill.top + inset, pill.right - inset, pill.bottom - inset)
            canvas.drawRoundRect(strokeRect, radius - inset, radius - inset, strokePaint)
        }

        // Speaker at the quiet end, percent at the loud end. Both stay
        // white: the track is island-black and the fill a muted grey
        // (1.3.4), so white reads on either side of the fill edge.
        val iconCx: Float
        val iconCy: Float
        val pctCx: Float
        val pctCy: Float
        if (vertical) {
            iconCx = pill.centerX(); iconCy = pill.bottom - iconInset
            pctCx = pill.centerX(); pctCy = pill.top + pctInsetV
        } else {
            iconCx = pill.left + iconInset; iconCy = pill.centerY()
            pctCx = pill.right - pctInsetH; pctCy = pill.centerY()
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
        textPaint.color = Color.WHITE
        val baseline = pctCy - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(percentText, pctCx, baseline, textPaint)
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
        // Dark like the island itself; the fill is a muted grey, not the
        // old near-white slab that glared (and showed the camera hole).
        private val TRACK = 0xF2000000.toInt()
        private val FILL = 0xFF636366.toInt()
        private val FILL_INTERPOLATOR = PathInterpolator(0.22f, 1f, 0.36f, 1f)
    }
}
