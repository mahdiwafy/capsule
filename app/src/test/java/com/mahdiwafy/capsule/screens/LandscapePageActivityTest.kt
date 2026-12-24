package com.mahdiwafy.capsule.screens

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mahdiwafy.capsule.PageActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 1.4.9 emergency: the Landscape customization page crashed on
 * Wafy's phone in 1.4.7 (auto-rotate) and STILL crashed in 1.4.8.
 * Auto-rotate is disabled; this test launches the page in portrait
 * and across a manual rotation and asserts it stays alive, forces
 * no orientation, and shows the notch sliders.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xhdpi")
class LandscapePageActivityTest {

    private fun texts(root: View, out: MutableList<String> = mutableListOf()): List<String> {
        if (root is TextView) root.text?.toString()?.let { out += it }
        if (root is ViewGroup) for (i in 0 until root.childCount) texts(root.getChildAt(i), out)
        return out
    }

    @Test fun landscapePageOpensInPortraitWithoutForcingOrientation() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val intent = Intent(ctx, PageActivity::class.java)
            .putExtra(PageActivity.EXTRA_KEY, SettingsPages.PAGE_LOOK_LANDSCAPE)
        ActivityScenario.launch<PageActivity>(intent).use { scenario ->
            scenario.onActivity { a ->
                assertFalse(a.isFinishing)
                assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, a.requestedOrientation)
                val shown = texts(a.window.decorView)
                assertTrue("notch sliders visible: $shown", shown.any { it.contains("Notch width") })
                assertTrue(shown.any { it.contains("Notch touch area") })
                assertTrue(shown.any { it.contains("Side pill") })
                // Manual rotation must not crash or force orientation back.
                val cfg = Configuration(a.resources.configuration)
                cfg.orientation = Configuration.ORIENTATION_LANDSCAPE
                a.onConfigurationChanged(cfg)
                assertFalse(a.isFinishing)
                assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, a.requestedOrientation)
                assertTrue(texts(a.window.decorView).any { it.contains("Notch width") })
            }
        }
    }
}
