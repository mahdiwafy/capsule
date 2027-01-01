package com.mahdiwafy.capsule.ui

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mahdiwafy.capsule.ui.hig.Hig
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * 1.4.67 tabular numbers: digit width must not depend on which
 * digit it is, so timer/countdown/percent text never changes
 * width (1 -> 8) and never nudges its neighbours. Every
 * TextView funnel and text Paint carries "tnum"; this pins the
 * feature on the funnels and the equal-advance result on Paint.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xhdpi")
class TabularNumsTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    @Test fun featureIsTnumOnViewAndPaint() {
        assertEquals("tnum", TabularNums.FEATURE)
        assertEquals("tnum", TextView(ctx).tabularNums().fontFeatureSettings)
        assertEquals("tnum", Paint().tabularNums().fontFeatureSettings)
    }

    @Test fun higFunnelsCarryTnum() {
        val hig = Hig(ctx)
        // text() is the settings/slider-value/badge/sheet funnel;
        // primary/link are the button funnels.
        assertEquals("tnum", hig.text("64%").fontFeatureSettings)
        assertEquals("tnum", hig.primary("Pin") {}.fontFeatureSettings)
        assertEquals("tnum", hig.link("1%") {}.fontFeatureSettings)
    }

    @Test fun everyDigitSameAdvanceWithTnum() {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).tabularNums().apply {
            typeface = Typeface.DEFAULT_BOLD
            textSize = 56f
        }
        val widths = ('0'..'9').map { paint.measureText(it.toString()) }
        val spread = widths.max() - widths.min()
        assertEquals("digit widths $widths", 0f, spread, 0.01f)
        // Timer shapes: only the digits change, width must not.
        assertEquals(paint.measureText("1:11"), paint.measureText("8:88"), 0.01f)
        assertEquals(paint.measureText("11:11"), paint.measureText("88:88"), 0.01f)
        assertEquals(paint.measureText("11%"), paint.measureText("88%"), 0.01f)
        assert(abs(paint.measureText("1:11") - paint.measureText("8:88")) < 0.01f)
    }

    @Test fun reserveSlotFitsEveryDigitCountVariant() {
        // 1.4.68: the reserved slot must fit the widest rendering
        // of every digit-count stage, end-aligned, so the pill
        // width (sized from the template) never changes mid-run.
        val tv = TextView(ctx).tabularNums().apply {
            typeface = Typeface.DEFAULT_BOLD; textSize = 14f
        }
        tv.reserveWidth("8:88:88")
        for (t in listOf("0:01", "9:59", "10:00", "59:59", "1:00:00", "8:88:88"))
            assert(tv.minWidth >= tv.paint.measureText(t).toInt()) { "$t wider than slot" }
        assertEquals(android.view.Gravity.END or android.view.Gravity.CENTER_VERTICAL, tv.gravity)
        val pct = TextView(ctx).tabularNums().apply {
            typeface = Typeface.DEFAULT_BOLD; textSize = 13f
        }
        pct.reserveWidth("888%")
        for (t in listOf("9%", "64%", "100%"))
            assert(pct.minWidth >= pct.paint.measureText(t).toInt()) { "$t wider than slot" }
        // Widest-digit measurement: slot >= any single-digit swap,
        // even if a font ignored tnum and digits were proportional.
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.DEFAULT_BOLD; textSize = 56f
        }
        val slot = paint.reserveWidthPx("88:88")
        for (d in '0'..'9')
            assert(slot >= paint.measureText("$d$d:$d$d").toInt()) { "digit $d wider than slot" }
    }

    @Test fun forcedDigitSlotsPixelIdenticalForEveryDigit() {
        // 1.4.69 (Wafy 21:32: "one different width vs others"):
        // advances were already equal on his FlipFonts, ink was
        // not, and the per-digit ink bearing translated the whole
        // label. Now every digit renders in a forced slot: layout
        // width, slot size and colon position pixel-identical.
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.DEFAULT_BOLD; textSize = 56f
        }
        val slot = paint.digitSlotPx()
        for (d in '0'..'9') {
            assertEquals(slot, FixedDigitSpan().getSize(paint, d.toString(), 0, 1, null))
            assertEquals(paint.fixedDigitsWidthPx("0:00"),
                paint.fixedDigitsWidthPx("0:0$d"), 0.001f)
            assertEquals(paint.fixedDigitsWidthPx("888%"),
                paint.fixedDigitsWidthPx("$d$d$d%"), 0.001f)
        }
        // Rendered: same measured width, colon ink in same columns.
        fun render(t: String): Pair<Int, List<Int>> {
            val tv = TextView(ctx).tabularNums().apply {
                typeface = Typeface.DEFAULT_BOLD; textSize = 56f
                setTextColor(0xFF000000.toInt()); includeFontPadding = false
            }
            tv.fixedDigits()
            tv.text = t
            tv.measure(android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED),
                android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED))
            tv.layout(0, 0, tv.measuredWidth, tv.measuredHeight)
            val bmp = android.graphics.Bitmap.createBitmap(
                tv.measuredWidth, tv.measuredHeight, android.graphics.Bitmap.Config.ARGB_8888)
            tv.draw(android.graphics.Canvas(bmp))
            val colonCols = mutableListOf<Int>()
            val tvSlot = tv.paint.digitSlotPx()
            val colonX0 = tvSlot
            val colonX1 = tvSlot + tv.paint.measureText(":").toInt() + 2
            for (x in colonX0 until colonX1) {
                var ink = false
                for (y in 0 until bmp.height)
                    if ((bmp.getPixel(x, y) ushr 24) > 32) { ink = true; break }
                if (ink) colonCols += x
            }
            return tv.measuredWidth to colonCols
        }
        val base = render("0:00")
        for (d in '0'..'9') {
            val r = render("0:1$d")
            assertEquals("width digit $d", base.first, r.first)
            assertEquals("colon cols digit $d", base.second, r.second)
        }
        // Ticker path: reserveWidth installs the watcher, so a
        // plain setText per second comes back spanned.
        val tv = TextView(ctx).tabularNums().apply {
            typeface = Typeface.DEFAULT_BOLD; textSize = 14f
        }
        tv.reserveWidth("8:88:88")
        tv.text = "0:11"
        val spanned = tv.text as android.text.Spanned
        assertEquals(3, spanned.getSpans(0, spanned.length, FixedDigitSpan::class.java).size)
        // Bearing constant: ink adjust delta is 0 for every digit.
        val bearings = ('0'..'9').map { d ->
            tv.text = "0:1$d"; InkBounds.textRightBearingPx(tv)
        }
        assertEquals("bearings $bearings", 1, bearings.toSet().size)
    }
}
