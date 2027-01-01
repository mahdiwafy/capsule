package com.mahdiwafy.capsule.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Choreographer
import android.view.View
import android.view.ViewOutlineProvider
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

fun Context.dp(v: Float): Int = (v * resources.displayMetrics.density + 0.5f).toInt()
fun Context.dp(v: Int): Int = dp(v.toFloat())

/** Continuous-corner background (1.4.48); [radius] is nominal px. */
fun rounded(color: Int, radius: Float) = ContinuousDrawable(color, radius)

/** Ripple masked to the continuous shape (replaces ripple_round.xml). */
fun rippleContinuous(radius: Float) = android.graphics.drawable.RippleDrawable(
    android.content.res.ColorStateList.valueOf(0x33FFFFFF), null,
    ContinuousDrawable(0xFFFFFFFF.toInt(), radius))

fun circle(color: Int) = GradientDrawable().apply {
    shape = GradientDrawable.OVAL; setColor(color)
}

/** Clip a view to a continuous-corner rect (exact circle when
 *  radius < 0: avatars, queue). The outline path is reused -
 *  no allocation per outline query. */
fun View.clipRound(radius: Float) {
    outlineProvider = object : ViewOutlineProvider() {
        private val path = android.graphics.Path()
        private val rect = RectF()
        override fun getOutline(view: View, outline: Outline) {
            if (radius < 0) outline.setOval(0, 0, view.width, view.height)
            else {
                rect.set(0f, 0f, view.width.toFloat(), view.height.toFloat())
                ContinuousPath.build(path, rect, radius)
                outline.setPath(path)
            }
        }
    }
    clipToOutline = true
}

/**
 * Real spring physics, Apple-style: a mass-stiffness-damping system integrated
 * per frame until it settles, instead of a curve stretched over a fixed duration.
 *
 * Parameterised like SwiftUI/UIKit springs: [response] is roughly how long the
 * spring takes to reach its target (seconds), [dampingRatio] 1.0 = critically
 * damped (no overshoot), ~0.8 = the slight organic overshoot Capsule has.
 * With mass = 1: stiffness k = (2π/response)², damping c = 2·ζ·√k.
 *
 * Interruptible: [animateTo] only changes the target (and spring constants);
 * current position AND velocity carry over, so expand→collapse mid-flight
 * reverses smoothly instead of restarting from zero. All channels share one
 * spring so width/height/radius morph together. No per-frame allocation:
 * state lives in preallocated arrays, frames come from Choreographer.
 */
class SpringMotion(
    channels: Int,
    private val settlePos: Float = 0.4f,
    private val settleVel: Float = 10f,
    private val onUpdate: (FloatArray) -> Unit,
) {
    val values = FloatArray(channels)
    private val velocities = FloatArray(channels)
    private val targets = FloatArray(channels)
    private var stiffness = 0f
    private var damping = 0f
    private var lastFrameNs = 0L
    private var onEnd: (() -> Unit)? = null
    var running = false
        private set

    private val frame = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNs: Long) {
            if (!running) return
            val dt = if (lastFrameNs == 0L) 1f / 60f
                else ((frameTimeNs - lastFrameNs) / 1e9f).coerceIn(0.001f, 0.05f)
            lastFrameNs = frameTimeNs
            // Semi-implicit Euler in fixed substeps: stable even if a frame hitches.
            val steps = (dt / SUBSTEP).toInt().coerceIn(1, 16)
            val h = dt / steps
            repeat(steps) {
                for (i in values.indices) {
                    val accel = -stiffness * (values[i] - targets[i]) - damping * velocities[i]
                    velocities[i] += accel * h
                    values[i] += velocities[i] * h
                }
            }
            var settled = true
            for (i in values.indices) {
                if (abs(values[i] - targets[i]) > settlePos || abs(velocities[i]) > settleVel) {
                    settled = false; break
                }
            }
            if (settled) {
                targets.copyInto(values)
                velocities.fill(0f)
                running = false
                onUpdate(values)
                val end = onEnd; onEnd = null
                end?.invoke()
            } else {
                onUpdate(values)
                if (running) Choreographer.getInstance().postFrameCallback(this)
            }
        }
    }

    /** Jump straight to [vals] with no velocity (initial state / hard reset). */
    fun snap(vararg vals: Float) {
        cancel()
        vals.copyInto(values); vals.copyInto(targets)
        velocities.fill(0f)
    }

    /** Allocation-free 2-channel snap (drag-follow hot path: the
     *  vararg snap allocated a FloatArray on every MOVE event). */
    fun snap2(a: Float, b: Float) {
        cancel()
        values[0] = a; values[1] = b
        targets[0] = a; targets[1] = b
        velocities.fill(0f)
    }

    /**
     * Spring toward [newTargets]. If already running this just retargets:
     * position and velocity are preserved. [speed] scales the response
     * (2 = twice as fast), matching the animation-speed setting.
     */
    /** Allocation-free retarget for 1-3 channel springs (morph hot path). */
    fun animateTo(a: Float, response: Float, dampingRatio: Float, speed: Float = 1f, onEnd: (() -> Unit)? = null) {
        targets[0] = a; start(response, dampingRatio, speed, onEnd)
    }
    fun animateTo(a: Float, b: Float, response: Float, dampingRatio: Float, speed: Float = 1f, onEnd: (() -> Unit)? = null) {
        targets[0] = a; targets[1] = b; start(response, dampingRatio, speed, onEnd)
    }
    fun animateTo(a: Float, b: Float, c: Float, response: Float, dampingRatio: Float, speed: Float = 1f, onEnd: (() -> Unit)? = null) {
        targets[0] = a; targets[1] = b; targets[2] = c; start(response, dampingRatio, speed, onEnd)
    }

    fun animateTo(newTargets: FloatArray, response: Float, dampingRatio: Float, speed: Float = 1f, onEnd: (() -> Unit)? = null) {
        newTargets.copyInto(targets)
        start(response, dampingRatio, speed, onEnd)
    }

    private fun start(response: Float, dampingRatio: Float, speed: Float, onEnd: (() -> Unit)?) {
        val omega = (2.0 * PI / (response / speed.coerceIn(0.25f, 4f))).toFloat()
        stiffness = omega * omega
        damping = 2f * dampingRatio * omega
        this.onEnd = onEnd
        if (!running) {
            running = true
            lastFrameNs = 0L
            Choreographer.getInstance().postFrameCallback(frame)
        }
    }

    /** Stop where we are. Velocity is kept unless [zeroVelocity], so a later animateTo can still pick it up. */
    fun cancel(zeroVelocity: Boolean = false) {
        if (running) Choreographer.getInstance().removeFrameCallback(frame)
        running = false
        onEnd = null
        if (zeroVelocity) velocities.fill(0f)
    }

    private companion object {
        const val SUBSTEP = 1f / 240f
        // Default settle thresholds are px-based (pill size/radius). Scale springs
        // (queue circles, bounce) pass their own: with px thresholds a 0.55->1
        // circle "settled" at ~0.6 and snapped the rest of the way (poni27 fix).
    }
}

fun letterAvatar(name: CharSequence?, color: Int, size: Int): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val p = Paint(Paint.ANTI_ALIAS_FLAG).tabularNums().apply { this.color = color }
    c.drawCircle(size / 2f, size / 2f, size / 2f, p)
    val letter = name?.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "•"
    p.color = Color.WHITE
    p.textSize = size * 0.45f
    p.typeface = Typeface.DEFAULT_BOLD
    p.textAlign = Paint.Align.CENTER
    val y = size / 2f - (p.descent() + p.ascent()) / 2
    c.drawText(letter, size / 2f, y, p)
    return bmp
}

class ProgressRing(ctx: Context) : View(ctx) {
    private val stroke = ctx.dp(3f).toFloat()
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = stroke }
    private val fg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = stroke; strokeCap = Paint.Cap.ROUND
    }
    private val oval = RectF()
    private var rotation0 = 0f
    private var lastDrawMs = 0L
    private val spin = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 1000; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator()
        // 1.4.13 perf: cap redraws at ~30 fps; at 120 Hz this spinner
        // invalidated (and recomposited its overlay layer) every frame.
        addUpdateListener {
            rotation0 = it.animatedValue as Float
            val now = android.os.SystemClock.uptimeMillis()
            if (now - lastDrawMs >= 33L) { lastDrawMs = now; invalidate() }
        }
    }

    var color: Int = Color.WHITE
        set(v) { field = v; fg.color = v; bg.color = v; bg.alpha = 70; invalidate() }
    var progress: Float = 0f
        set(v) { field = v; invalidate() }
    var indeterminate: Boolean = false
        set(v) { field = v; if (v && isAttachedToWindow) spin.start() else spin.cancel(); invalidate() }

    init { color = Color.WHITE }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (indeterminate) spin.start() }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); spin.cancel() }

    override fun onDraw(canvas: Canvas) {
        val s = stroke / 2
        oval.set(s, s, width - s, height - s)
        canvas.drawArc(oval, 0f, 360f, false, bg)
        if (indeterminate) canvas.drawArc(oval, rotation0 - 90f, 100f, false, fg)
        else canvas.drawArc(oval, -90f, 360f * progress.coerceIn(0f, 1f), false, fg)
    }
}

class LineProgress(ctx: Context) : View(ctx) {
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fg = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()
    private val path = android.graphics.Path()
    var color: Int = Color.WHITE
        set(v) { field = v; fg.color = v; bg.color = Color.WHITE; bg.alpha = 40; invalidate() }
    var progress: Float = 0f
        set(v) { field = v; invalidate() }

    init { color = Color.WHITE }

    override fun onDraw(canvas: Canvas) {
        val h = height.toFloat()
        r.set(0f, 0f, width.toFloat(), h)
        ContinuousPath.build(path, r, h / 2); canvas.drawPath(path, bg)
        r.set(0f, 0f, width * progress.coerceIn(0f, 1f), h)
        ContinuousPath.build(path, r, h / 2); canvas.drawPath(path, fg)
    }
}

/** Animated "now playing" bars. */
class EqualizerView(ctx: Context) : View(ctx) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val path = android.graphics.Path()
    private var t = 0f
    private var lastDrawMs = 0L
    private val anim = ValueAnimator.ofFloat(0f, (2 * PI).toFloat()).apply {
        duration = 1100; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator()
        // 1.4.13 perf: bars animate for the whole song; ~30 fps is
        // indistinguishable for 4 sine bars and quarters the redraws
        // on a 120 Hz panel.
        addUpdateListener {
            t = it.animatedValue as Float
            val now = android.os.SystemClock.uptimeMillis()
            if (now - lastDrawMs >= 33L) { lastDrawMs = now; invalidate() }
        }
    }
    var color: Int = Color.WHITE
        set(v) { field = v; paint.color = v; invalidate() }
    var playing: Boolean = false
        set(v) { field = v; if (v && isAttachedToWindow) anim.start() else anim.cancel(); invalidate() }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (playing) anim.start() }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); anim.cancel() }

    override fun onDraw(canvas: Canvas) {
        val bars = 4
        val bw = width / (bars * 2f - 1)
        for (i in 0 until bars) {
            val f = if (playing) 0.25f + 0.75f * abs(sin(t * (1 + i * 0.35f) + i * 1.3f)) else 0.2f
            val h = height * f
            val x = i * bw * 2
            rect.set(x, (height - h) / 2, x + bw, (height + h) / 2)
            ContinuousPath.build(path, rect, bw / 2); canvas.drawPath(path, paint)
        }
    }
}
