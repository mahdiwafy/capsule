package com.mahdiwafy.capsule.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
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
 * a small icon and a slim track with a muted fill — nothing else.
 * Before 1.3.5 each slider was a full 48dp capsule pill (fill slab +
 * icon + percent inside it), and two of them stacked in a call made a
 * fat oval that covered the UI. Now the island morphs into a slim
 * rounded-rect card below the punch-hole camera holding one thin row
 * (media), or two thin rows in a call (media + in-call); the panel
 * and the landscape island use the same thin track vertically.
 * 1.4.38 (Wafy): the percent text is gone in every form; the track
 * stretches into its slot (VolumeLogic insets), trailing end clean.
 * Tapping a stream's icon mutes/restores that stream (1.4.40;
 * sound mode lives on the camera strip now) and the icon shows
 * a slash at the minimum level. The icon itself always stays
 * upright, only its position rotates with the pill.
 *
 * Sliding is RELATIVE (1.3.2): the level follows the finger's delta
 * from where the drag started (see VolumeLogic.relativeLevel), mapped
 * over the drawn track length ([dragSpanPx]), so a tap never jumps
 * the volume to the tapped spot.
 *
 * Draw path allocates nothing: paints, rects and interpolator are
 * cached. No layout/resize per frame — the morph only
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
     *  row (icon left, track right) rotated (1.4.31). Fill
     *  grows from the leading end toward the trailing end. */
    var leadingAtBottom: Boolean = true
        set(value) { if (field != value) { field = value; invalidate() } }

    /** At the stream minimum (1.4.40): speaker-slash icon. */
    var muted: Boolean = false
        set(value) { if (field != value) { field = value; invalidate() } }
    /** Media slider: muted swaps in the speaker-slash glyph;
     *  other streams keep their icon with a slash drawn over. */
    var isMediaIcon: Boolean = false

    private var targetFraction = 0f
    private var shownFraction = 0f
    private var fillAnimator: ValueAnimator? = null

    /** Accessibility step (TalkBack scroll): +1 / -1 stream step. */
    var onStep: ((Int) -> Unit)? = null

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TRACK }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = FILL }
    private val icon: Drawable? = ContextCompat.getDrawable(ctx, iconRes)
    private val silentIcon: Drawable? = ContextCompat.getDrawable(ctx, R.drawable.ic_volume_off)
    private val slashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; strokeCap = Paint.Cap.ROUND
    }
    private val track = RectF()
    private val fillRect = RectF()
    private val path = android.graphics.Path()

    // Cached dp geometry (no dp() math in onDraw).
    private val iconSize = ctx.dp(18)
    // 1.4.32 (Wafy: "bar nya dibuat lebih gendut"): 6 -> 10dp,
    // portrait and landscape alike; the row grew 32 -> 36dp to
    // hold it, which is the small downward extension he asked
    // for. Panel pill shares the fatter bar too.
    private val trackThick = ctx.dp(com.mahdiwafy.capsule.core.VolumeLogic.TRACK_DP).toFloat()
    private val trackRadius = trackThick / 2f
    // Horizontal row: icon centre + track ends, from VolumeLogic
    // (one geometry set, portrait = landscape rotated, 1.4.32;
    // no percent slot since 1.4.38).
    private val hIconCx = ctx.dp(VolumeLogic.ICON_CENTER_DP).toFloat()
    private val hTrackStart = ctx.dp(VolumeLogic.TRACK_START_DP).toFloat()
    private val hTrackEndInset = ctx.dp(VolumeLogic.TRACK_END_INSET_DP).toFloat()
    // Panel vertical column: icon centre from top, track ends.
    // No percent at the bottom since 1.4.38 either — the track
    // ends the same 14dp from the bottom as the icon centre sits
    // from the top, mirroring the island row's balanced ends.
    private val vIconCy = ctx.dp(14).toFloat()
    private val vTrackStart = ctx.dp(30).toFloat()
    private val vTrackEndInset = ctx.dp(14).toFloat()

    /** Leading icon tap zone in px (mute/restore, 1.4.40). */
    fun iconTapZonePx(): Float =
        if (vertical && !rotatedRow) vTrackStart
        else context.dp(VolumeLogic.ICON_TAP_ZONE_DP).toFloat()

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

    /**
     * Draw the fill at a continuous [fraction] (1.4.55): during
     * a drag the fill tracks the finger per frame instead of
     * jumping between the stream's discrete levels. No
     * animator — the finger is the animation. Invalidates only
     * when the drawn position actually moves.
     */
    fun setFraction(fraction: Float) {
        val target = fraction.coerceIn(0f, 1f)
        targetFraction = target
        fillAnimator?.cancel(); fillAnimator = null
        if (kotlin.math.abs(target - shownFraction) < 0.0005f) {
            shownFraction = target
            return
        }
        shownFraction = target
        invalidate()
    }

    /** Set the level; [animate] glides the fill (hardware keys
     *  and drag release settling onto the quantized level). */
    fun setLevel(level: Int, max: Int, animate: Boolean) {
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
            ContinuousPath.build(path, track, trackRadius); canvas.drawPath(path, trackPaint)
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
                ContinuousPath.build(path, fillRect, trackRadius); canvas.drawPath(path, fillPaint)
            }
            iconCx = cx
            val iconInset = if (rotatedRow)
                context.dp(com.mahdiwafy.capsule.core.VolumeLogic.ICON_CENTER_DP).toFloat() else vIconCy
            iconCy = if (leadingAtBottom) height - iconInset else iconInset
        } else {
            val cy = height / 2f
            val left = hTrackStart
            val right = width - hTrackEndInset
            track.set(left, cy - trackThick / 2f, right, cy + trackThick / 2f)
            ContinuousPath.build(path, track, trackRadius); canvas.drawPath(path, trackPaint)
            if (f > 0f) {
                val fillRight = (left + (right - left) * f)
                    .coerceAtLeast(left + trackThick)
                fillRect.set(left, track.top, fillRight, track.bottom)
                ContinuousPath.build(path, fillRect, trackRadius); canvas.drawPath(path, fillPaint)
            }
            iconCx = hIconCx; iconCy = cy
        }
        // Muted (at the stream minimum, 1.4.40): speaker-slash
        // glyph for media, the stream's own icon dimmed with a
        // slash over it for the rest. Drawn upright in every
        // orientation — only its position along the pill rotates.
        val shownIcon = if (muted && isMediaIcon) silentIcon else icon
        shownIcon?.let {
            it.setTint(Color.WHITE)
            it.alpha = if (muted && !isMediaIcon) 150 else 255
            it.setBounds(
                (iconCx - iconSize / 2).roundToInt(), (iconCy - iconSize / 2).roundToInt(),
                (iconCx + iconSize / 2).roundToInt(), (iconCy + iconSize / 2).roundToInt(),
            )
            it.draw(canvas)
        }
        if (muted && !isMediaIcon) {
            slashPaint.strokeWidth = context.dp(2).toFloat()
            val r = iconSize / 2f
            canvas.drawLine(iconCx - r, iconCy + r, iconCx + r, iconCy - r, slashPaint)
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
        // (not the old near-white slab), white icon.
        private val TRACK = 0xFF3A3A3C.toInt()
        private val FILL = 0xFFD1D1D6.toInt()
        private val FILL_INTERPOLATOR = PathInterpolator(0.22f, 1f, 0.36f, 1f)
    }
}
