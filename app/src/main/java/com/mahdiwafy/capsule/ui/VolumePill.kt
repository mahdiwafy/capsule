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
    /** Landscape island slider: the portrait row rotated, with
     *  the portrait insets (1.4.32). The tools-panel vertical
     *  pill keeps its own compact insets. */
    val rotatedRow: Boolean = false,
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
    // 1.4.32 (Wafy: "bar nya dibuat lebih gendut"): 6 -> 10dp,
    // portrait and landscape alike; the row grew 32 -> 36dp to
    // hold it, which is the small downward extension he asked
    // for. Panel pill shares the fatter bar too.
    private val trackThick = ctx.dp(com.mahdiwafy.capsule.core.VolumeLogic.TRACK_DP).toFloat()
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
        // Rotated island slider: same drawn track length (and so
        // the same relative-drag mapping) as portrait.
        if (rotatedRow) (height - context.dp(com.mahdiwafy.capsule.core.VolumeLogic.TRACK_START_DP)
            - context.dp(com.mahdiwafy.capsule.core.VolumeLogic.TRACK_END_INSET_DP)).toFloat().coerceAtLeast(1f)
        else (height - vTrackStart - vTrackEndInset).coerceAtLeast(1f)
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
            // Rotated row (1.4.32): portrait insets along the
            // pill axis — icon centre 22dp from the leading end,
            // track 40dp from leading to 54dp from trailing,
            // percent edge 14dp from trailing. The panel pill
            // keeps its compact 14/30/30/14.
            val leadTrack = if (rotatedRow)
                context.dp(com.mahdiwafy.capsule.core.VolumeLogic.TRACK_START_DP).toFloat() else vTrackStart
            val trailTrack = if (rotatedRow)
                context.dp(com.mahdiwafy.capsule.core.VolumeLogic.TRACK_END_INSET_DP).toFloat() else vTrackEndInset
            val top = if (leadingAtBottom) trailTrack else leadTrack
            val bottom = height - if (leadingAtBottom) leadTrack else trailTrack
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
            val iconInset = if (rotatedRow)
                context.dp(com.mahdiwafy.capsule.core.VolumeLogic.ICON_CENTER_DP).toFloat() else vIconCy
            iconCy = if (leadingAtBottom) height - iconInset else iconInset
            textPaint.textAlign = Paint.Align.CENTER
            // Portrait percent is right-aligned 14dp from the
            // trailing edge, so its centre sits 14 + textWidth/2
            // from that edge; rotated, the same centre distance
            // from the trailing end (text stays upright/readable).
            val pctInset = if (rotatedRow)
                context.dp(com.mahdiwafy.capsule.core.VolumeLogic.PERCENT_EDGE_INSET_DP).toFloat() +
                    textPaint.measureText(percentText) / 2f
                else vPctBottomInset
            val pctCy = if (leadingAtBottom) pctInset
                else height - pctInset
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
