package com.mahdiwafy.capsule.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import com.mahdiwafy.capsule.R
import com.mahdiwafy.capsule.core.CornerRadius
import com.mahdiwafy.capsule.core.VolumeLogic
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Camera strip of the volume card (1.4.40, Wafy): sound mode
 * left of the punch hole (icon + current mode label, tap cycles
 * Sound/Vibrate/Mute, highlight green/yellow-orange/red like
 * the incoming-call Answer pill), DND right of the hole (moon
 * icon + "DND", tap toggles, red active / grey inactive).
 *
 * Landscape (Wafy correction 2026-12-26 10:36, superseding the
 * 10:13 misreading): the strip stays at the physical side
 * camera in the sidepill — it must NOT move to the top notch.
 * "100% like portrait" means this exact strip rotated with the
 * pill (sound on the leading side of the hole, DND trailing,
 * same button size/margins/highlights), like every other
 * landscape volume element. [vertical] draws the portrait
 * strip rotated; [soundAtBottom] is the camera-left leading
 * end (camera-right mirrors it).
 *
 * A tap on a button acts; a swipe on the strip is reported via
 * [onSwipe] with raw view travel so the overlay judges it with
 * VolumeLogic in the current orientation.
 */
class VolumeStripView(ctx: Context) : View(ctx) {

    var soundMode: VolumeLogic.SoundMode = VolumeLogic.SoundMode.RING
        set(value) { if (field != value) { field = value; describe(); invalidate() } }
    var dndOn: Boolean = false
        set(value) { if (field != value) { field = value; describe(); invalidate() } }

    /** Landscape sidepill form: portrait strip rotated. */
    var vertical: Boolean = false
        set(value) { if (field != value) { field = value; invalidate() } }
    /** Camera-left: leading (sound) end is the bottom. */
    var soundAtBottom: Boolean = true
        set(value) { if (field != value) { field = value; invalidate() } }

    var onSoundTap: (() -> Unit)? = null
    var onDndTap: (() -> Unit)? = null
    /** Vertical swipe travel (dx, dy) once it passes the slop. */
    var onSwipe: ((Float, Float) -> Unit)? = null

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.LEFT
    }
    private val rect = RectF()
    private val path = Path()
    private val radii = FloatArray(8)
    private val soundIcon = ContextCompat.getDrawable(ctx, R.drawable.ic_volume)
    private val vibrateIcon = ContextCompat.getDrawable(ctx, R.drawable.ic_vibrate)
    private val muteIcon = ContextCompat.getDrawable(ctx, R.drawable.ic_volume_off)
    private val moonIcon = ContextCompat.getDrawable(ctx, R.drawable.ic_moon)

    private var downX = 0f
    private var downY = 0f
    private var swipeFired = false

    init {
        isClickable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        textPaint.textSize = ctx.resources.displayMetrics.scaledDensity * 13f
        describe()
    }

    private fun describe() {
        contentDescription = "Sound mode ${VolumeLogic.soundModeLabel(soundMode)}, " +
            "tap to change. Do Not Disturb ${if (dndOn) "on" else "off"}, tap to toggle"
    }

    /** Button rects: capped width (proportional to icon+label,
     *  1.4.41 — never stretched to the pill end), centred in
     *  each half around the centre hole gap so there is clear
     *  margin at the pill end AND before the punch hole.
     *  Identical geometry portrait and landscape. */
    private fun buttonRect(left: Boolean, out: RectF) {
        // Portrait-strip coordinates: length along x, thickness
        // along y — swapped when vertical (rotated drawing).
        val len = if (vertical) height else width
        val thick = if (vertical) width else height
        val gapHalf = context.dp(VolumeLogic.STRIP_GAP_DP) / 2f
        val insetY = context.dp(5).toFloat()
        val cardDp = (len / resources.displayMetrics.density).roundToInt()
        val btnW = context.dp(VolumeLogic.stripButtonWidthDp(cardDp)).toFloat()
        val slotL = if (left) 0f else len / 2f + gapHalf
        val slotR = if (left) len / 2f - gapHalf else len.toFloat()
        val x = slotL + ((slotR - slotL) - btnW) / 2f
        out.set(x, insetY, x + btnW, thick - insetY)
    }

    override fun onDraw(canvas: Canvas) {
        if (vertical) {
            // Rotate the exact portrait strip into the sidepill:
            // camera-left sound (portrait left) lands at the
            // bottom, camera-right at the top; the portrait top
            // edge (camera edge) faces the physical camera.
            canvas.save()
            if (soundAtBottom) {
                canvas.translate(0f, height.toFloat()); canvas.rotate(-90f)
            } else {
                canvas.translate(width.toFloat(), 0f); canvas.rotate(90f)
            }
            drawStrip(canvas)
            canvas.restore()
            return
        }
        drawStrip(canvas)
    }

    /** Button highlight shape (1.4.47): exact pill everywhere
     *  except the corner nearest the card corner (outer-top:
     *  top-left for sound, top-right for DND), which is the
     *  elliptical concentric corner from CornerRadius - rx =
     *  card radius - end margin, ry = pill height/2. Drawn in
     *  portrait-strip coords, so landscape inherits it rotated
     *  identically. */
    private fun drawHighlight(canvas: Canvas, left: Boolean) {
        val density = resources.displayMetrics.density
        val len = if (vertical) height else width
        val endMarginDp = (if (left) rect.left else len - rect.right) / density
        val (rxDp, ryDp) = CornerRadius.stripButtonOuterCorner(
            VolumeLogic.RADIUS_DP.toFloat(), endMarginDp,
            rect.top / density, rect.height() / density)
        val pill = rect.height() / 2f
        radii.fill(pill)
        val outer = if (left) 0 else 2 // TL pair / TR pair
        radii[outer] = rxDp * density
        radii[outer + 1] = ryDp * density
        path.reset()
        path.addRoundRect(rect, radii, Path.Direction.CW)
        canvas.drawPath(path, bgPaint)
    }

    private fun drawStrip(canvas: Canvas) {
        // Left: sound mode, highlight by mode (Answer-pill style).
        buttonRect(left = true, rect)
        bgPaint.color = VolumeLogic.soundModeHighlight(soundMode)
        drawHighlight(canvas, left = true)
        val sIcon = when (soundMode) {
            VolumeLogic.SoundMode.RING -> soundIcon
            VolumeLogic.SoundMode.VIBRATE -> vibrateIcon
            VolumeLogic.SoundMode.SILENT -> muteIcon
        }
        drawButton(canvas, rect, sIcon, VolumeLogic.soundModeLabel(soundMode))
        // Right: DND, red active / grey inactive.
        buttonRect(left = false, rect)
        bgPaint.color = VolumeLogic.dndHighlight(dndOn)
        drawHighlight(canvas, left = false)
        drawButton(canvas, rect, moonIcon, "DND")
    }

    private fun drawButton(canvas: Canvas, r: RectF,
                           icon: android.graphics.drawable.Drawable?,
                           label: String) {
        val iconSize = context.dp(18)
        val gap = context.dp(6).toFloat()
        val textW = textPaint.measureText(label)
        val total = iconSize + gap + textW
        val startX = r.centerX() - total / 2f
        val cy = r.centerY()
        icon?.let {
            it.setTint(Color.WHITE)
            it.alpha = 255
            it.setBounds(startX.roundToInt(), (cy - iconSize / 2f).roundToInt(),
                (startX + iconSize).roundToInt(), (cy + iconSize / 2f).roundToInt())
            it.draw(canvas)
        }
        val fm = textPaint.fontMetrics
        canvas.drawText(label, startX + iconSize + gap,
            cy - (fm.ascent + fm.descent) / 2f, textPaint)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x; downY = e.y; swipeFired = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!swipeFired &&
                    hypot(e.x - downX, e.y - downY) > context.dp(24)) {
                    swipeFired = true
                    onSwipe?.invoke(e.x - downX, e.y - downY)
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!swipeFired &&
                    hypot(e.x - downX, e.y - downY) < context.dp(12)) {
                    val (px, py) = stripCoords(e.x, e.y)
                    buttonRect(left = true, rect)
                    val left = rect.contains(px, py)
                    buttonRect(left = false, rect)
                    when {
                        left -> onSoundTap?.invoke()
                        rect.contains(px, py) -> onDndTap?.invoke()
                    }
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> return true
        }
        return super.onTouchEvent(e)
    }

    /** View coords -> portrait-strip coords (inverse rotation). */
    private fun stripCoords(x: Float, y: Float): Pair<Float, Float> = when {
        !vertical -> x to y
        soundAtBottom -> (height - y) to x
        else -> y to (width - x)
    }
}
