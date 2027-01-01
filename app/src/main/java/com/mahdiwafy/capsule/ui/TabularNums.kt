package com.mahdiwafy.capsule.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.text.Editable
import android.text.SpannableString
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.ReplacementSpan
import android.view.Gravity
import android.widget.EditText
import android.widget.TextView
import java.util.WeakHashMap
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Tabular numbers everywhere (1.4.67, Wafy 2027-01-01 from a
 * mutazdotdev reel): every digit gets the same advance width via
 * the OpenType "tnum" feature, so a changing number never changes
 * width — timer/countdown/call chrono on island, notch and
 * sidepill, charging/progress percent, media elapsed/remaining,
 * panel and idle cells, slider values, badges and counts stop
 * jittering (or nudging their neighbours) when 1 becomes 8.
 *
 * Applied at every TextView construction funnel (Hig.text/
 * primary/link, ContentBinder.label/actionButton/chip/Answer/
 * input, IslandPreview.label, badges, Inbox rows) plus the
 * direct constructions, and to the Paints that measure or draw
 * text (compactPaint pill-width measure, volume strip labels,
 * letter avatar) so measurement always matches rendering.
 * Letters are unaffected; static text gets it too for consistency.
 *
 * 1.4.68: on Wafy's S22+/A51 Roboto digits are already tabular
 * (1151/2048 em, 1175 bold — pulled-font measurement), so tnum
 * alone changed nothing he could see; the visible jitter was
 * digit COUNT. reserveWidth() below is the actual fix.
 *
 * 1.4.69 (Wafy 21:32, English: "after zero then one two three,
 * one different width vs others"): still moving. Measured on
 * the phones' actual FlipFonts (S22+ SamsungSans, A51
 * SamsungOne UI): digit ADVANCES are already identical
 * (558/1000 em and 561/1024 em for every digit, tnum or not —
 * SamsungOne has no tnum feature at all), but the INK is not:
 * '1' ink is ~half the slot (SamsungOne ink 284/1024 em, right
 * bearing 182; '0' ink 477, right bearing 42; '2' 428/78,
 * '3' 446/75). Two things turned that into motion: (a) the
 * 1.4.25 chrono ink compensation translated the WHOLE label by
 * the last digit's right-bearing delta every second, so colon
 * and every digit stepped sideways when the seconds hit 1;
 * (b) a proportional-digit font (tnum ignored) would still
 * shift every following character. Fix: forced per-digit
 * slots. Every digit of a changing number renders in a slot
 * exactly digitSlotPx() wide (the paint's widest digit advance,
 * ceil to whole px), ink centred in the slot, whatever the
 * font says — FixedDigitSpan on the TextView, drawFixedDigits
 * on Paint paths, fixedDigitsWidthPx on every measure path,
 * and InkBounds bearings for digit edges are now the constant
 * slot bearing, so the per-second ink adjust delta is 0.
 * Slot positions are pixel-identical for 0-9; only the glyph
 * shape inside its own slot changes.
 */
object TabularNums {
    const val FEATURE = "tnum"
}

/** Same view, digits tabular. Returns the view for chaining in apply blocks. */
fun <T : TextView> T.tabularNums(): T = apply { fontFeatureSettings = TabularNums.FEATURE }

/** Same paint, digits tabular (measure/draw paths). */
fun Paint.tabularNums(): Paint = apply { fontFeatureSettings = TabularNums.FEATURE }

/** Widest digit advance of this paint, whole px: the forced slot. */
fun Paint.digitSlotPx(): Int =
    ceil(('0'..'9').maxOf { measureText(it.toString()) }).toInt().coerceAtLeast(1)

fun Paint.widestDigit(): Char =
    ('0'..'9').maxByOrNull { measureText(it.toString()) } ?: '8'

/**
 * Width of [text] as rendered with forced digit slots: each
 * digit costs digitSlotPx(), everything else its real advance.
 * This is THE measure for changing numbers — pill sizing,
 * ellipsize fit and reserve templates all use it, so measure
 * always equals render even if the font ignores tnum.
 */
fun Paint.fixedDigitsWidthPx(text: CharSequence): Float {
    val s = text.toString()
    if (s.none { it in '0'..'9' }) return measureText(s)
    val slot = digitSlotPx().toFloat()
    var w = 0f
    var runStart = 0
    for (i in s.indices) {
        if (s[i] in '0'..'9') {
            if (i > runStart) w += measureText(s.substring(runStart, i))
            w += slot
            runStart = i + 1
        }
    }
    if (runStart < s.length) w += measureText(s.substring(runStart))
    return w
}

/** Draw [text] with forced digit slots (Paint paths, e.g. volume strip). */
fun Paint.drawFixedDigits(canvas: Canvas, text: String, x: Float, y: Float) {
    var cx = x
    var runStart = 0
    fun flush(end: Int) {
        if (end > runStart) {
            val run = text.substring(runStart, end)
            canvas.drawText(run, cx, y, this)
            cx += measureText(run)
        }
    }
    for (i in text.indices) {
        if (text[i] in '0'..'9') {
            flush(i)
            cx += drawDigitInSlot(canvas, text, i, cx, y, this)
            runStart = i + 1
        }
    }
    flush(text.length)
}

/** Draw text[start] ink-centred in its slot at [x]; returns slot px. */
internal fun drawDigitInSlot(
    canvas: Canvas, text: CharSequence, start: Int, x: Float, y: Float, paint: Paint,
): Int {
    val slot = paint.digitSlotPx()
    val bounds = Rect()
    paint.getTextBounds(text.toString(), start, start + 1, bounds)
    val dx = x + (slot - bounds.width()) / 2f - bounds.left
    canvas.drawText(text, start, start + 1, dx, y, paint)
    return slot
}

/**
 * One digit, one forced slot: getSize is always digitSlotPx()
 * and the glyph ink is centred in it, so '1' occupies exactly
 * the pixels '8' does and neighbours never move.
 */
class FixedDigitSpan : ReplacementSpan() {
    override fun getSize(
        paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?,
    ): Int {
        if (fm != null) {
            val pfm = paint.fontMetricsInt
            fm.top = pfm.top; fm.ascent = pfm.ascent
            fm.descent = pfm.descent; fm.bottom = pfm.bottom
            fm.leading = pfm.leading
        }
        return paint.digitSlotPx()
    }

    override fun draw(
        canvas: Canvas, text: CharSequence, start: Int, end: Int,
        x: Float, top: Int, y: Int, bottom: Int, paint: Paint,
    ) {
        drawDigitInSlot(canvas, text, start, x, y.toFloat(), paint)
    }
}

/** [this] with every ASCII digit wrapped in a FixedDigitSpan. */
fun CharSequence.fixedDigits(): CharSequence {
    if (none { it in '0'..'9' }) return this
    if (this is Spanned &&
        getSpans(0, length, FixedDigitSpan::class.java).isNotEmpty()) return this
    val out = SpannableString(this)
    for (i in indices) if (this[i] in '0'..'9')
        out.setSpan(FixedDigitSpan(), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    return out
}

private val fixedDigitWatchers = WeakHashMap<TextView, Boolean>()

/**
 * Force digit slots on this view for its whole life: current
 * text re-spanned now, and a watcher re-spans every future
 * setText (the per-second ticker), so no call site can forget.
 * EditText is left alone (cursor/selection); it keeps tnum.
 */
fun <T : TextView> T.fixedDigits(): T = apply {
    if (this is EditText) return@apply
    synchronized(fixedDigitWatchers) {
        if (fixedDigitWatchers.containsKey(this)) return@apply
        fixedDigitWatchers[this] = true
    }
    var applying = false
    addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun afterTextChanged(s: Editable?) {
            if (applying || s == null) return
            if (s.none { it in '0'..'9' }) return
            if (s.getSpans(0, s.length, FixedDigitSpan::class.java).isNotEmpty()) return
            applying = true
            try {
                text = s.toString().fixedDigits()
            } finally {
                applying = false
            }
        }
    })
    text?.let { if (it.any { c -> c in '0'..'9' }) text = it.fixedDigits() }
}

/**
 * Digit-count reserve (1.4.68) + forced slots (1.4.69): tnum
 * equalises per-digit advance but the slot still grows when a
 * digit is ADDED (9:59 -> 10:00, 9% -> 100%) — and a font may
 * ignore tnum entirely. So changing numbers reserve their
 * full-format template width (core Model.kt templates:
 * "8:88:88" call/stopwatch, "88:88" timer, "888%" percent) in
 * forced-slot px, end-aligned inside the slot (the rata-ujung
 * rule), and every digit renders in its own identical slot.
 * Call after text size/typeface/padding are set.
 */
fun Paint.reserveWidthPx(template: String): Int =
    ceil(fixedDigitsWidthPx(template)).toInt()

/** Reserve [template]'s width as this view's minimum, aligned,
 *  with forced per-digit slots on the view. */
fun <T : TextView> T.reserveWidth(template: String, align: Int = Gravity.END): T = apply {
    fixedDigits()
    val px = paint.reserveWidthPx(template) + paddingStart + paddingEnd
    val g = align or Gravity.CENTER_VERTICAL
    if (minWidth != px) minWidth = px
    if (gravity != g) gravity = g
}

/**
 * Constant ink bearing of a digit slot edge: (slot - widest
 * digit ink) / 2. Independent of WHICH digit is showing, so
 * ink-compensated margins and the chrono ticker adjust never
 * step when 0 becomes 1 (1.4.69 — the old per-digit bearing
 * was itself the movement).
 */
fun Paint.digitSlotBearingPx(): Int {
    val bounds = Rect()
    var widestInk = 0
    for (d in '0'..'9') {
        getTextBounds(d.toString(), 0, 1, bounds)
        if (bounds.width() > widestInk) widestInk = bounds.width()
    }
    return ((digitSlotPx() - widestInk) / 2f).roundToInt().coerceAtLeast(0)
}
