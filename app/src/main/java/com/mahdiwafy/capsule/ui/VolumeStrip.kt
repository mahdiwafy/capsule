package com.mahdiwafy.capsule.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import com.mahdiwafy.capsule.R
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
 * The strip is NEVER rotated (Wafy correction 2026-12-26
 * 10:13, explicit exception to identical-rotated): landscape
 * shows this exact horizontal portrait strip — in the notch,
 * while the volume bar itself stays at the side camera and the
 * expanded streams join the strip in the notch. Icon and label
 * stay horizontal and readable in both orientations; there is
 * no vertical leading/trailing strip.
 *
 * A tap on a button acts; a vertical swipe on the strip is the
 * portrait volume gesture (up hides, down expands/collapses)
 * in both orientations, reported via [onSwipe] with the raw
 * travel so the overlay judges it with VolumeLogic.
 */
class VolumeStripView(ctx: Context) : View(ctx) {

    var soundMode: VolumeLogic.SoundMode = VolumeLogic.SoundMode.RING
        set(value) { if (field != value) { field = value; describe(); invalidate() } }
    var dndOn: Boolean = false
        set(value) { if (field != value) { field = value; describe(); invalidate() } }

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
        val gapHalf = context.dp(VolumeLogic.STRIP_GAP_DP) / 2f
        val insetY = context.dp(4).toFloat()
        val cardDp = (width / resources.displayMetrics.density).roundToInt()
        val btnW = context.dp(VolumeLogic.stripButtonWidthDp(cardDp)).toFloat()
        val slotL = if (left) 0f else width / 2f + gapHalf
        val slotR = if (left) width / 2f - gapHalf else width.toFloat()
        val x = slotL + ((slotR - slotL) - btnW) / 2f
        out.set(x, insetY, x + btnW, height - insetY)
    }

    override fun onDraw(canvas: Canvas) {
        // Left: sound mode, highlight by mode (Answer-pill style).
        buttonRect(left = true, rect)
        bgPaint.color = VolumeLogic.soundModeHighlight(soundMode)
        canvas.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, bgPaint)
        val sIcon = when (soundMode) {
            VolumeLogic.SoundMode.RING -> soundIcon
            VolumeLogic.SoundMode.VIBRATE -> vibrateIcon
            VolumeLogic.SoundMode.SILENT -> muteIcon
        }
        drawButton(canvas, rect, sIcon, VolumeLogic.soundModeLabel(soundMode))
        // Right: DND, red active / grey inactive.
        buttonRect(left = false, rect)
        bgPaint.color = VolumeLogic.dndHighlight(dndOn)
        canvas.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, bgPaint)
        drawButton(canvas, rect, moonIcon, "DND")
    }

    private fun drawButton(canvas: Canvas, r: RectF,
                           icon: android.graphics.drawable.Drawable?,
                           label: String) {
        val iconSize = context.dp(16)
        val gap = context.dp(5).toFloat()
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
                    buttonRect(left = true, rect)
                    val left = rect.contains(e.x, e.y)
                    buttonRect(left = false, rect)
                    when {
                        left -> onSoundTap?.invoke()
                        rect.contains(e.x, e.y) -> onDndTap?.invoke()
                    }
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> return true
        }
        return super.onTouchEvent(e)
    }
}
