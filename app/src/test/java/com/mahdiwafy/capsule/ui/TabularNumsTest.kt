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
}
