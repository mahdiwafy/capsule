package com.mahdiwafy.capsule.ui

import android.graphics.Paint
import android.view.Gravity
import android.widget.TextView
import kotlin.math.ceil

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
 */
object TabularNums {
    const val FEATURE = "tnum"
}

/** Same view, digits tabular. Returns the view for chaining in apply blocks. */
fun <T : TextView> T.tabularNums(): T = apply { fontFeatureSettings = TabularNums.FEATURE }

/** Same paint, digits tabular (measure/draw paths). */
fun Paint.tabularNums(): Paint = apply { fontFeatureSettings = TabularNums.FEATURE }

/**
 * Digit-count reserve (1.4.68): tnum equalises per-digit advance
 * but the slot still grows when a digit is ADDED (9:59 -> 10:00,
 * 9% -> 100%) — and a font may ignore tnum entirely. So changing
 * numbers reserve their full-format template width (core
 * Model.kt templates: "8:88:88" call/stopwatch, "88:88" timer,
 * "888%" percent), measured with the paint's actual WIDEST digit
 * substituted for every template digit, so the slot fits even
 * proportional digits. Text sits end-aligned in the slot (the
 * rata-ujung rule), so only the empty side breathes, never the
 * pill. Call after text size/typeface/padding are set.
 */
fun Paint.widestDigit(): Char =
    ('0'..'9').maxByOrNull { measureText(it.toString()) } ?: '8'

/** Px width of [template] with every digit at the widest advance. */
fun Paint.reserveWidthPx(template: String): Int {
    val wide = widestDigit()
    return ceil(measureText(template.map { if (it.isDigit()) wide else it }.joinToString(""))).toInt()
}

/** Reserve [template]'s width as this view's minimum, aligned. */
fun <T : TextView> T.reserveWidth(template: String, align: Int = Gravity.END): T = apply {
    val px = paint.reserveWidthPx(template) + paddingStart + paddingEnd
    val g = align or Gravity.CENTER_VERTICAL
    if (minWidth != px) minWidth = px
    if (gravity != g) gravity = g
}
