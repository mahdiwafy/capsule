package com.mahdiwafy.capsule.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.PathInterpolator
import androidx.core.content.ContextCompat
import com.mahdiwafy.capsule.R
import com.mahdiwafy.capsule.core.Haptics
import com.mahdiwafy.capsule.core.Prefs
import com.mahdiwafy.capsule.core.VolumeLogic
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The flick volume slider as one full capsule (1.3.0), in either
 * orientation: a rounded pill track, a clean fill that grows from the
 * bottom (vertical) or the left (horizontal), the speaker inside the
 * pill at the quiet end and a small percent at the loud end. Nothing
 * else — no thumb, no ticks, no card around it.
 *
 * The view is larger than the pill it draws: the extra margin is touch
 * room, so a finger landing beside the pill still drags it.
 */
class VolumePillView(
    ctx: Context,
    val vertical: Boolean,
    private val outline: Boolean,
) : View(ctx) {

    /** Touch margin around the drawn pill, each side. */
    val touchPad: Int = ctx.dp(12)

    var percent: Int = 0
        private set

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
    private val icon: Drawable? = ContextCompat.getDrawable(ctx, R.drawable.ic_volume)
    private val pill = RectF()
    private val fillRect = RectF()
    private val clip = Path()

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        isClickable = true
    }

    /** Set the level; [animate] glides the fill (tap / hardware keys), a drag sets it directly. */
    fun setLevel(level: Int, max: Int, animate: Boolean) {
        percent = VolumeLogic.percent(level, max)
        targetFraction = VolumeLogic.levelToFraction(level, max)
        fillAnimator?.cancel()
        if (animate && shownFraction != targetFraction) {
            val from = shownFraction
            fillAnimator = ValueAnimator.ofFloat(from, targetFraction).apply {
                duration = 220
                interpolator = PathInterpolator(0.32f, 0.72f, 0f, 1f)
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
            canvas.drawRoundRect(
                RectF(pill.left + inset, pill.top + inset, pill.right - inset, pill.bottom - inset),
                radius - inset, radius - inset, strokePaint,
            )
        }

        // Speaker at the quiet end, percent at the loud end; each flips to
        // dark once the fill reaches it, so both stay readable at any level.
        val iconSize = context.dp(26)
        val iconCx: Float
        val iconCy: Float
        val pctCx: Float
        val pctCy: Float
        val iconOnFill: Boolean
        val pctOnFill: Boolean
        if (vertical) {
            iconCx = pill.centerX(); iconCy = pill.bottom - context.dp(34)
            pctCx = pill.centerX(); pctCy = pill.top + context.dp(30)
            iconOnFill = f * pill.height() > context.dp(47)
            pctOnFill = f * pill.height() > pill.height() - context.dp(43)
        } else {
            iconCx = pill.left + context.dp(34); iconCy = pill.centerY()
            pctCx = pill.right - context.dp(38); pctCy = pill.centerY()
            iconOnFill = f * pill.width() > context.dp(47)
            pctOnFill = f * pill.width() > pill.width() - context.dp(55)
        }
        icon?.let {
            it.setTint(if (iconOnFill) ON_FILL else Color.WHITE)
            it.alpha = if (percent == 0) 140 else 255
            it.setBounds(
                (iconCx - iconSize / 2).roundToInt(), (iconCy - iconSize / 2).roundToInt(),
                (iconCx + iconSize / 2).roundToInt(), (iconCy + iconSize / 2).roundToInt(),
            )
            it.draw(canvas)
        }
        textPaint.color = if (pctOnFill) ON_FILL else Color.WHITE
        val baseline = pctCy - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText("$percent%", pctCx, baseline, textPaint)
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
        private val TRACK = 0xF21C1C1E.toInt()
        private val FILL = 0xFFF2F2F7.toInt()
        private val ON_FILL = 0xFF1C1C1E.toInt()
    }
}

/**
 * Owns the volume pill's own overlay window (1.3.0), separate from the
 * island: the vertical pill hugs the right edge — clear of the middle of
 * the screen — and the horizontal pill floats under the island. Both
 * spring in, take drags and taps over a generous touch area, tick
 * haptically per stream step, follow hardware-button changes, and shrink
 * away after [AUTO_HIDE_MS] untouched (or on an outside tap).
 */
class VolumePillOverlay(
    private val ctx: Context,
    private val prefs: Prefs,
    private val haptic: (Haptics.Moment) -> Unit,
) {
    private val wm = ctx.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var view: VolumePillView? = null
    private var params: WindowManager.LayoutParams? = null
    private var vertical = true
    private var dragging = false
    private var generation = 0

    private val spring = SpringMotion(1, settlePos = 0.002f, settleVel = 0.02f) { v ->
        applyProgress(v[0])
    }

    private val autoHide = Runnable { hide() }
    private var syncTick: Runnable? = null

    val isShowing get() = view != null

    /** Show the pill for [style]; false only for the system style (caller shows the panel). */
    fun show(style: VolumeLogic.Style): Boolean {
        if (style == VolumeLogic.Style.SYSTEM) return false
        val am = ctx.getSystemService(AudioManager::class.java)
        val stream = VolumeLogic.chooseStream(am?.mode ?: 0)
        val max = (am?.getStreamMaxVolume(stream) ?: 15).coerceAtLeast(1)
        var level = VolumeLogic.clampLevel(am?.getStreamVolume(stream) ?: 0, max)
        val call = VolumeLogic.isCallStream(stream)
        vertical = style == VolumeLogic.Style.VERTICAL_PILL

        hideNow()
        val gen = ++generation
        val pill = VolumePillView(ctx, vertical, prefs.hairlineOutline)
        view = pill
        dragging = false

        fun describe() {
            pill.contentDescription =
                (if (call) "Call volume " else "Media volume ") + VolumeLogic.percent(level, max) + " percent"
        }
        fun applyLevel(newLevel: Int, fromUser: Boolean, animateFill: Boolean) {
            val clamped = VolumeLogic.clampLevel(newLevel, max)
            if (clamped != level) {
                level = clamped
                if (fromUser) {
                    // No FLAG_SHOW_UI: this pill IS the volume UI.
                    try { am?.setStreamVolume(stream, level, 0) } catch (_: Exception) {}
                    haptic(Haptics.Moment.THRESHOLD) // one tick per step
                }
            }
            pill.setLevel(level, max, animateFill)
            describe()
        }
        applyLevel(level, fromUser = false, animateFill = false)
        pill.onStep = { delta ->
            applyLevel(level + delta, fromUser = true, animateFill = true)
            scheduleAutoHide()
        }
        pill.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_OUTSIDE -> { hide(); false }
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    dragging = true
                    handler.removeCallbacks(autoHide)
                    val pad = pill.touchPad.toFloat()
                    val fraction = VolumeLogic.touchFraction(
                        vertical, e.x - pad, e.y - pad,
                        (v.width - pad * 2).coerceAtLeast(1f),
                        (v.height - pad * 2).coerceAtLeast(1f),
                    )
                    // A tap glides the fill to the spot; a drag tracks the finger.
                    applyLevel(
                        VolumeLogic.fractionToLevel(fraction, max),
                        fromUser = true,
                        animateFill = e.actionMasked == MotionEvent.ACTION_DOWN,
                    )
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    dragging = false
                    scheduleAutoHide()
                    true
                }
                else -> false
            }
        }

        val bounds = wm.maximumWindowMetrics.bounds
        val screenW = bounds.width()
        val screenH = bounds.height()
        val landscape = screenW > screenH
        val w: Int
        val h: Int
        val x: Int
        val y: Int
        if (vertical) {
            w = ctx.dp(92)
            h = min(ctx.dp(340), (screenH * 0.46f).roundToInt())
                .coerceAtLeast(min(ctx.dp(260), screenH - ctx.dp(48)))
            // Right edge: the touch area runs to the screen edge, the drawn
            // pill floats ~14 dp in from it, centred a touch above middle.
            x = screenW - w - ctx.dp(2)
            y = ((screenH - h) / 2 - ctx.dp(24)).coerceAtLeast(ctx.dp(24))
        } else {
            w = min(ctx.dp(340), screenW - ctx.dp(24))
            h = ctx.dp(92)
            x = (screenW - w) / 2
            y = if (landscape) ctx.dp(18) else ctx.dp(64)
        }
        val lp = WindowManager.LayoutParams(
            w, h,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = x
            this.y = y
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            title = "CapsuleVolumePill"
        }
        params = lp
        try {
            wm.addView(pill, lp)
        } catch (_: Exception) {
            view = null
            params = null
            return false
        }

        // Spring in from a smaller, faded pill (Apple-style morph, no bounce
        // past a whisper): scale + fade + a short slide from its edge.
        spring.snap(0f)
        applyProgress(0f)
        spring.animateTo(floatArrayOf(1f), response = 0.42f, dampingRatio = 0.82f,
            speed = prefs.animSpeed)
        scheduleAutoHide()

        // Stay in sync if hardware buttons / another app change the volume.
        val tick = object : Runnable {
            override fun run() {
                if (gen != generation || view !== pill) return
                if (!dragging) {
                    val now = VolumeLogic.clampLevel(am?.getStreamVolume(stream) ?: level, max)
                    if (now != level) {
                        applyLevel(now, fromUser = false, animateFill = true)
                        scheduleAutoHide()
                    }
                }
                handler.postDelayed(this, 500)
            }
        }
        syncTick = tick
        handler.postDelayed(tick, 500)
        return true
    }

    private fun applyProgress(p: Float) {
        val v = view ?: return
        val t = p.coerceIn(0f, 1.08f)
        v.alpha = p.coerceIn(0f, 1f)
        val scale = 0.86f + 0.14f * t
        v.scaleX = scale
        v.scaleY = scale
        v.pivotX = if (vertical) v.width.toFloat() else v.width / 2f
        v.pivotY = v.height / 2f
        if (vertical) {
            v.translationX = (1f - t) * ctx.dp(28)
            v.translationY = 0f
        } else {
            v.translationX = 0f
            v.translationY = -(1f - t) * ctx.dp(18)
        }
    }

    private fun scheduleAutoHide() {
        handler.removeCallbacks(autoHide)
        handler.postDelayed(autoHide, AUTO_HIDE_MS)
    }

    /** Spring back out, then drop the window. */
    fun hide() {
        val v = view ?: return
        handler.removeCallbacks(autoHide)
        val gen = generation
        spring.animateTo(floatArrayOf(0f), response = 0.34f, dampingRatio = 0.9f,
            speed = prefs.animSpeed) {
            if (gen == generation && view === v) hideNow()
        }
    }

    /** Drop the window immediately (detach, re-show, settings change). */
    fun hideNow() {
        generation++
        handler.removeCallbacks(autoHide)
        syncTick?.let { handler.removeCallbacks(it) }
        syncTick = null
        spring.cancel(zeroVelocity = true)
        view?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        view = null
        params = null
        dragging = false
    }

    companion object {
        /** Untouched pill shrinks away after this long. */
        const val AUTO_HIDE_MS = 4_000L
    }
}
