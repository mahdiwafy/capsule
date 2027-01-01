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
}
