package com.mahdiwafy.capsule.ui

import android.graphics.Paint
import android.widget.TextView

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
 */
object TabularNums {
    const val FEATURE = "tnum"
}

/** Same view, digits tabular. Returns the view for chaining in apply blocks. */
fun <T : TextView> T.tabularNums(): T = apply { fontFeatureSettings = TabularNums.FEATURE }

/** Same paint, digits tabular (measure/draw paths). */
fun Paint.tabularNums(): Paint = apply { fontFeatureSettings = TabularNums.FEATURE }
