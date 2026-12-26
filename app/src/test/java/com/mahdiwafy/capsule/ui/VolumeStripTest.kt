package com.mahdiwafy.capsule.ui

import android.content.Context
import android.view.MotionEvent
import android.widget.LinearLayout
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 1.4.42 regressions: (1) the ONE cached strip view moves
 * between the portrait card and the landscape sidepill —
 * 1.4.40 added it to the expanded box without detaching, so
 * expand threw IllegalStateException and killed the
 * accessibility service (shake died with it); (2) landscape
 * strip is the portrait strip rotated in the sidepill at the
 * side camera, sound leading / DND trailing, both camera
 * sides — never the notch.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xhdpi")
class VolumeStripTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private fun dp(v: Int) = (v * ctx.resources.displayMetrics.density).toInt()

    private fun tap(v: VolumeStripView, x: Float, y: Float) {
        val t = android.os.SystemClock.uptimeMillis()
        v.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0))
        v.dispatchTouchEvent(MotionEvent.obtain(t, t + 50, MotionEvent.ACTION_UP, x, y, 0))
    }

    @Test fun stripReparentsBetweenPortraitAndSidepillWithoutCrash() {
        val strip = VolumeStripView(ctx)
        val portraitBox = LinearLayout(ctx)
        val sideBox = LinearLayout(ctx)
        // Landscape compact first, then portrait expanded: the
        // exact 1.4.40 crash sequence.
        strip.vertical = true
        sideBox.addView(strip)
        strip.vertical = false
        strip.detachFromParent()
        portraitBox.addView(strip) // must not throw
        assertEquals(portraitBox, strip.parent)
        strip.vertical = true
        strip.detachFromParent()
        sideBox.addView(strip)
        assertEquals(sideBox, strip.parent)
    }

    @Test fun verticalStripTapSoundLeadingDndTrailingBothCameraSides() {
        for (camLeft in listOf(true, false)) {
            var sound = 0; var dnd = 0
            val strip = VolumeStripView(ctx).apply {
                vertical = true; soundAtBottom = camLeft
                onSoundTap = { sound++ }; onDndTap = { dnd++ }
            }
            // Sidepill strip column: 28dp thick x 264dp long.
            strip.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(dp(28), android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(dp(264), android.view.View.MeasureSpec.EXACTLY))
            strip.layout(0, 0, dp(28), dp(264))
            val cx = dp(14).toFloat()
            // Button centres: 13dp margin + 42dp half-button from
            // each end of the 264dp length.
            val nearEnd = dp(55).toFloat()
            val farEnd = dp(264 - 55).toFloat()
            // Camera-left: sound leading = bottom; camera-right: top.
            tap(strip, cx, if (camLeft) farEnd else nearEnd)
            assertEquals("sound camLeft=$camLeft", 1, sound)
            assertEquals(0, dnd)
            tap(strip, cx, if (camLeft) nearEnd else farEnd)
            assertEquals(1, sound)
            assertEquals("dnd camLeft=$camLeft", 1, dnd)
            // Punch-hole centre: neither button.
            tap(strip, cx, dp(132).toFloat())
            assertEquals(1, sound); assertEquals(1, dnd)
        }
    }

    @Test fun portraitStripTapSoundLeftDndRight() {
        var sound = 0; var dnd = 0
        val strip = VolumeStripView(ctx).apply {
            onSoundTap = { sound++ }; onDndTap = { dnd++ }
        }
        strip.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(dp(264), android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(dp(28), android.view.View.MeasureSpec.EXACTLY))
        strip.layout(0, 0, dp(264), dp(28))
        tap(strip, dp(55).toFloat(), dp(14).toFloat())
        tap(strip, dp(209).toFloat(), dp(14).toFloat())
        assertEquals(1, sound); assertEquals(1, dnd)
    }
}
