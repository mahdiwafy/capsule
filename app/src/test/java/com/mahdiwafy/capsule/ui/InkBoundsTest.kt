package com.mahdiwafy.capsule.ui

import android.content.Context
import android.graphics.Typeface
import android.util.TypedValue
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mahdiwafy.capsule.R
import com.mahdiwafy.capsule.core.PillGeometryLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 1.4.25 visual audit, measured on real views: the leading tinted
 * icon's glyph ink inset vs the trailing label's right bearing.
 * Equal layout insets gave unequal visual end margins (leading
 * ~5dp farther from the end than trailing); ink compensation
 * must make both ink margins exactly the slider value.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xhdpi")
class InkBoundsTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private fun dp(v: Int) = (v * ctx.resources.displayMetrics.density).toInt()

    @Test fun leadingIconInkInsetExceedsTrailingTextBearing() {
        // Leading timer icon exactly as ContentBinder binds it:
        // 25dp box (0.74 x ~34dp thickness), padding size/10.
        val size = dp(25)
        val iv = ImageView(ctx).apply {
            setImageDrawable(ContextCompat.getDrawable(ctx, R.drawable.ic_timer))
            setPadding(size / 10, size / 10, size / 10, size / 10)
            layoutParams = FrameLayout.LayoutParams(size, size)
        }
        val leadInk = InkBounds.inkInsetPx(iv, InkBounds.Edge.LEFT)
        val leadInkBottom = InkBounds.inkInsetPx(iv, InkBounds.Edge.BOTTOM)
        // Trailing chrono label 14sp bold, as bound.
        val tv = TextView(ctx).apply {
            text = "1:05"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            includeFontPadding = false
        }
        val trailInk = InkBounds.inkInsetPx(tv, InkBounds.Edge.RIGHT)
        println("INK leadLeftPx=$leadInk leadBottomPx=$leadInkBottom " +
            "trailRightPx=$trailInk density=${ctx.resources.displayMetrics.density}")
        // The audit finding: icon glyph inset is several dp, text
        // bearing is ~1dp — the old equal layout inset was unequal
        // visually by roughly the difference.
        assertTrue("leadInk=$leadInk trailInk=$trailInk",
            leadInk >= dp(4) && leadInk > trailInk + dp(2))
        // After compensation both ink margins == slider (6dp).
        val endMargin = dp(6)
        assertEquals(endMargin, PillGeometryLogic.visualInkMarginPx(
            PillGeometryLogic.inkCompensatedInsetPx(endMargin, leadInk), leadInk))
        assertEquals(endMargin, PillGeometryLogic.visualInkMarginPx(
            PillGeometryLogic.inkCompensatedInsetPx(endMargin, trailInk), trailInk))
        // 1.4.69: digit bearing is the CONSTANT slot bearing
        // ('1' == '8'), so the chrono ticker ink-adjust delta is
        // 0 and the label never translates per second — the old
        // per-digit delta was itself the visible movement.
        tv.text = "1:01"; val b1 = InkBounds.textRightBearingPx(tv)
        tv.text = "1:08"; val b8 = InkBounds.textRightBearingPx(tv)
        println("INK bearing1Px=$b1 bearing8Px=$b8")
        assertEquals(b1, b8)
    }
}
