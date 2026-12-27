package com.mahdiwafy.capsule.shots

import android.content.Intent
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mahdiwafy.capsule.MainActivity
import com.mahdiwafy.capsule.OnboardingActivity
import com.mahdiwafy.capsule.PageActivity
import com.mahdiwafy.capsule.core.Demo
import com.mahdiwafy.capsule.core.IslandAction
import com.mahdiwafy.capsule.core.IslandActivity
import com.mahdiwafy.capsule.core.IslandRepository
import com.mahdiwafy.capsule.core.Prefs
import com.mahdiwafy.capsule.ui.ContentBinder
import com.mahdiwafy.capsule.ui.Palette
import com.mahdiwafy.capsule.ui.Themes
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/**
 * Renders the app's screens and the island's states with sample data, for the README and website.
 * Run with -Pscreenshots=record to update docs/screenshots/app, -Pscreenshots=verify in CI.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xhdpi")
class ScreenshotTest {
    private val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots")
    private val opts = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.02f))
    private fun out(name: String) = File(dir, "$name.png").path

    @Before fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Prefs(ctx).set(OnboardingActivity.PREF_DONE, true)
        Prefs(ctx).note = "Gate B12 · Boarding 18:40"
        IslandRepository.removeWhere { true }
    }

    private fun settle() { repeat(3) { Thread.sleep(80); ShadowLooper.idleMainLooper() } }

    private fun shoot(intent: Intent, name: String, night: Boolean = false) {
        if (night) RuntimeEnvironment.setQualifiers("+night")
        ActivityScenario.launch<android.app.Activity>(intent).use { sc ->
            settle()
            sc.onActivity { it.window.decorView.captureRoboImage(out(name), opts) }
        }
    }

    private fun main(tab: Int) = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java).putExtra(MainActivity.EXTRA_TAB, tab)
    private fun onboarding(step: Int) = Intent(ApplicationProvider.getApplicationContext(), OnboardingActivity::class.java).putExtra(OnboardingActivity.EXTRA_STEP, step)
    private fun page(key: String) = Intent(ApplicationProvider.getApplicationContext(), PageActivity::class.java).putExtra(PageActivity.EXTRA_KEY, key)


    @Test fun appScreens() {
        Demo.message(ApplicationProvider.getApplicationContext())
        shoot(main(MainActivity.TAB_ISLAND), "app-01-island")
        shoot(main(MainActivity.TAB_MODULES), "app-02-modules")
        shoot(main(MainActivity.TAB_SETTINGS), "app-03-settings")
        shoot(page(PageActivity.LOOK), "app-04-look")
        shoot(page(PageActivity.TOOLS), "app-05-tools")
        shoot(onboarding(0), "app-06-welcome")
        shoot(onboarding(1), "app-07-permissions")
        shoot(onboarding(2), "app-08-keep-running")
    }

    @Test fun appScreensDark() {
        shoot(main(MainActivity.TAB_MODULES), "app-10-modules-dark", night = true)
        shoot(main(MainActivity.TAB_SETTINGS), "app-09-settings-dark", night = true)
    }

    /** Settings once set up: the Dynamic Island on/off switch at the top. */
    @Test fun settingsWithSwitch() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val svc = android.content.ComponentName(ctx, com.mahdiwafy.capsule.service.IslandAccessibilityService::class.java).flattenToString()
        val nls = android.content.ComponentName(ctx, com.mahdiwafy.capsule.service.IslandNotificationListener::class.java).flattenToString()
        android.provider.Settings.Secure.putString(ctx.contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, svc)
        android.provider.Settings.Secure.putString(ctx.contentResolver, "enabled_notification_listeners", nls)
        shoot(main(MainActivity.TAB_SETTINGS), "app-11-settings-switch")
    }

    /**
     * 1.2.0 regression: segmented pickers (Haptics, Sensitivity) with the
     * selected label readable in light and dark. The 1.1.0 bug was the
     * elevated thumb drawing over the selected text; assert the label row
     * sits above the thumb and the selected colour contrasts with it.
     */
    @Test fun segmentedPickers() {
        fun luminance(c: Int): Double {
            fun ch(v: Int): Double { val x = v / 255.0
                return if (x <= 0.03928) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4) }
            return 0.2126 * ch(android.graphics.Color.red(c)) +
                0.7152 * ch(android.graphics.Color.green(c)) +
                0.0722 * ch(android.graphics.Color.blue(c))
        }
        fun render(night: Boolean, name: String) {
            if (night) RuntimeEnvironment.setQualifiers("+night")
            else RuntimeEnvironment.setQualifiers("notnight")
            val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
            val themed = android.view.ContextThemeWrapper(ctx, com.mahdiwafy.capsule.R.style.Theme_Island)
            val hig = com.mahdiwafy.capsule.ui.hig.Hig(themed)
            val page = hig.page("Behaviour")
            val s1 = hig.section(page.column, "Tap")
            val haptics = hig.segmented("Haptics", listOf("Off", "Soft", "Normal", "Strong"), 2) {}
            s1.add(haptics)
            val s2 = hig.section(page.column, "Shake", "One sideways flick. Screen on and unlocked only.")
            s2.add(hig.row("Shake for volume", trailing = hig.switch(true, "Shake for volume") {}))
            val shake = hig.segmented("Sensitivity", listOf("Hard", "Normal", "Light"), 1) {}
            s2.add(shake)
            s2.add(hig.segmented("Volume slider style",
                listOf("System", "Dynamic Island", "Panel"), 2) {})
            // Z-order + contrast assertions on both pickers.
            listOf(haptics to 2, shake to 1).forEach { (box, sel) ->
                val track = box.getChildAt(1) as ViewGroup
                val thumb = track.getChildAt(0); val cells = track.getChildAt(1) as ViewGroup
                org.junit.Assert.assertTrue("labels must sit above thumb",
                    cells.elevation > thumb.elevation)
                val tv = cells.getChildAt(sel) as android.widget.TextView
                val thumbColor = androidx.core.content.ContextCompat.getColor(
                    themed, com.mahdiwafy.capsule.R.color.hig_segmented_thumb)
                val l1 = luminance(tv.currentTextColor); val l2 = luminance(thumbColor)
                val ratio = (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
                org.junit.Assert.assertTrue("selected contrast $ratio", ratio >= 4.5)
            }
            page.root.measure(View.MeasureSpec.makeMeasureSpec(786, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            val h = page.root.measuredHeight.coerceAtLeast(200)
            page.root.layout(0, 0, 786, h)
            // Segmented thumbs size themselves in a layout listener; a second
            // pass (which the real window does automatically) applies it.
            fun force(v: View) { v.forceLayout()
                if (v is ViewGroup) for (i in 0 until v.childCount) force(v.getChildAt(i)) }
            force(page.root)
            page.root.measure(View.MeasureSpec.makeMeasureSpec(786, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            page.root.layout(0, 0, 786, h)
            // Thumb must actually be sized/placed, not just coloured right.
            listOf(haptics, shake).forEach { box ->
                val track = box.getChildAt(1) as ViewGroup
                val thumb = track.getChildAt(0)
                org.junit.Assert.assertTrue("thumb w=" + thumb.width + " h=" + thumb.height +
                    " tx=" + thumb.translationX + " track=" + track.width + " lp=" + thumb.layoutParams.width + "x" + thumb.layoutParams.height + " mw=" + thumb.measuredWidth,
                    thumb.width > 50 && thumb.height > 20)
            }
            val bmp = android.graphics.Bitmap.createBitmap(786, h, android.graphics.Bitmap.Config.ARGB_8888)
            page.root.draw(android.graphics.Canvas(bmp))
            bmp.captureRoboImage(out(name), opts)
        }
        render(night = false, name = "picker-01-haptics-shake-light")
        render(night = true, name = "picker-02-haptics-shake-dark")
    }

    /** Catch Me Up sheet in each state (Inbox). */
    @Test fun catchUpSheet() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val themed = android.view.ContextThemeWrapper(ctx, com.mahdiwafy.capsule.R.style.Theme_Island)
        val hig = com.mahdiwafy.capsule.ui.hig.Hig(themed)
        val now = android.os.SystemClock.elapsedRealtime()
        val summary = "## Needs attention\n- Priya asked if you can join dinner at 7 pm\n- HDFC: payment of Rs 2,499 to Swiggy\n- Amazon: parcel arrives today\n## Everything else\n- WhatsApp: 6 messages in Family\n- Gmail: 3 newsletters"
        fun render(state: com.mahdiwafy.capsule.core.ai.CatchUp.State, name: String) {
            val sheet = com.mahdiwafy.capsule.screens.CatchUpSheet(themed, hig, {}, {}, {}, {}, {}, {})
            sheet.render(state)
            val frame = FrameLayout(themed).apply { setBackgroundColor(0xFF8E8E93.toInt()); setPadding(0, 120, 0, 0) }
            frame.addView(sheet.root, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            frame.measure(View.MeasureSpec.makeMeasureSpec(786, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1500, View.MeasureSpec.EXACTLY))
            frame.layout(0, 0, 786, 1500)
            val bmp = android.graphics.Bitmap.createBitmap(786, 1500, android.graphics.Bitmap.Config.ARGB_8888)
            frame.draw(android.graphics.Canvas(bmp))
            bmp.captureRoboImage(out(name), opts)
        }
        render(com.mahdiwafy.capsule.core.ai.CatchUp.State.Working(com.mahdiwafy.capsule.core.ai.CatchUp.Step.LOADING, 23, now - 12_000, model = "Qwen3 1.7B"), "catchup-1-loading")
        render(com.mahdiwafy.capsule.core.ai.CatchUp.State.Working(com.mahdiwafy.capsule.core.ai.CatchUp.Step.WRITING, 23, now - 41_000, model = "Qwen3 1.7B", text = summary.substringBefore("- Amazon")), "catchup-2-writing")
        render(com.mahdiwafy.capsule.core.ai.CatchUp.State.Done(summary, 23, 1761640200000, "Qwen3 1.7B"), "catchup-3-done")
        render(com.mahdiwafy.capsule.core.ai.CatchUp.State.Failed(com.mahdiwafy.capsule.core.ai.CatchUp.Reason.BUSY, "AI Engine Is Busy",
            "AI Engine is busy with Meeting Notes. Try again when it's finished."), "catchup-4-busy")
    }

    /** The island's expanded states, drawn by the same code the overlay uses. */
    @Test fun islandStates() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val themed = android.view.ContextThemeWrapper(ctx, com.mahdiwafy.capsule.R.style.Theme_Island_Overlay)
        val binder = ContentBinder(themed, FakeHost(Themes.byId("black")))
        fun render(a: IslandActivity, name: String) {
            val frame = FrameLayout(themed).apply { setBackgroundColor(0xFF1B2A4A.toInt()); setPadding(24, 24, 24, 24) }
            val card = binder.buildExpanded(a, 24, null).apply { background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, 64f) }
            frame.addView(card, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            frame.measure(View.MeasureSpec.makeMeasureSpec(786, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            frame.layout(0, 0, frame.measuredWidth, frame.measuredHeight)
            val bmp = android.graphics.Bitmap.createBitmap(frame.measuredWidth, frame.measuredHeight, android.graphics.Bitmap.Config.ARGB_8888)
            frame.draw(android.graphics.Canvas(bmp))
            bmp.captureRoboImage(out(name), opts)
        }
        Demo.message(ctx); Demo.incomingCall(ctx); Demo.payment(ctx); Demo.liveScore(ctx)
        settle()
        IslandRepository.get("demo:msg")?.let { render(it, "island-01-message") }
        IslandRepository.get("demo:call")?.let { render(it, "island-02-call") }
        IslandRepository.activities.value.values.firstOrNull { it.title.contains("Paid") }?.let { render(it, "island-03-payment") }
        IslandRepository.activities.value.values.firstOrNull { it.id.contains("score") || it.id.contains("live") }?.let { render(it, "island-04-live-score") }
    }

    /** 2.0: three at once. The compact island with the circle and "+1" badge, and the touch-and-hold list. */
    @Test fun threeAtOnce() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val themed = android.view.ContextThemeWrapper(ctx, com.mahdiwafy.capsule.R.style.Theme_Island_Overlay)
        val binder = ContentBinder(themed, FakeHost(Themes.byId("black")))
        Demo.threeAtOnce(ctx)
        settle()
        // A fixed time instead of a live timer, so the picture is the same on every run.
        IslandRepository.get("demo:rec")?.let { IslandRepository.upsert(it.copy(chronoBase = 0L, compactText = "0:42")) }
        val ordered = IslandRepository.activities.value.values.sortedWith(compareByDescending<IslandActivity> { it.priority }.thenByDescending { it.updatedAt }.thenBy { it.id })
        val stack = com.mahdiwafy.capsule.core.IslandStack.arrange(ordered, null) { it.id }
        fun draw(v: View, name: String, w: Int) {
            v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            v.layout(0, 0, v.measuredWidth, v.measuredHeight)
            val bmp = android.graphics.Bitmap.createBitmap(v.measuredWidth, v.measuredHeight, android.graphics.Bitmap.Config.ARGB_8888)
            v.draw(android.graphics.Canvas(bmp)); bmp.captureRoboImage(out(name), opts)
        }
        // Compact: pill + circle with the badge (same binder calls as the overlay).
        val h = 88
        val row = LinearLayout(themed).apply { gravity = android.view.Gravity.CENTER; setBackgroundColor(0xFF1B2A4A.toInt()); setPadding(24, 36, 24, 36) }
        val pill = LinearLayout(themed).apply { gravity = android.view.Gravity.CENTER_VERTICAL; background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, h / 2f); setPadding(18, 0, 24, 0) }
        val left = FrameLayout(themed); val right = FrameLayout(themed)
        binder.bindCompact(stack.primary!!, left, right, 64)
        pill.addView(left, LinearLayout.LayoutParams(0, h, 1f)); pill.addView(View(themed), LinearLayout.LayoutParams(70, 1)); pill.addView(right, LinearLayout.LayoutParams(0, h, 1f))
        row.addView(pill, LinearLayout.LayoutParams(470, h))
        val bubble = FrameLayout(themed)
        val circle = FrameLayout(themed).apply { background = com.mahdiwafy.capsule.ui.circle(Color.BLACK) }
        circle.addView(binder.bubbleIcon(stack.bubble!!, h - 26), FrameLayout.LayoutParams(h - 26, h - 26, android.view.Gravity.CENTER))
        bubble.addView(circle, FrameLayout.LayoutParams(h, h))
        bubble.addView(android.widget.TextView(themed).apply {
            text = com.mahdiwafy.capsule.core.IslandStack.badge(stack.hidden); setTextColor(Color.WHITE); textSize = 9.5f
            typeface = android.graphics.Typeface.DEFAULT_BOLD; gravity = android.view.Gravity.CENTER; setPadding(8, 0, 8, 0); minWidth = 38
            background = android.graphics.drawable.GradientDrawable().apply { setColor(0xFF0A84FF.toInt()); cornerRadius = 999f; setStroke(4, Color.BLACK) }
        }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, 38, android.view.Gravity.TOP or android.view.Gravity.END))
        row.addView(bubble, LinearLayout.LayoutParams(h, h).apply { marginStart = 16 })
        draw(row, "island-05-three-at-once", 786)
        // Touch and hold the circle: all of them.
        val frame = FrameLayout(themed).apply { setBackgroundColor(0xFF1B2A4A.toInt()); setPadding(24, 24, 24, 24) }
        frame.addView(binder.buildStack(24, stack.all, stack.primary?.id, stack.count).apply { background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, 64f) },
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        draw(frame, "island-06-all-activities", 786)
    }

    /** 2.4: the info pill when nothing is running (time left of the camera, battery right). */
    @Test fun infoPill() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val themed = android.view.ContextThemeWrapper(ctx, com.mahdiwafy.capsule.R.style.Theme_Island_Overlay)
        val binder = ContentBinder(themed, FakeHost(Themes.byId("black")))
        val col = LinearLayout(themed).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(0xFF1B2A4A.toInt()); setPadding(24, 30, 24, 30) }
        val h = 88
        fun pill(now: com.mahdiwafy.capsule.core.IdleInfo.Now, l: com.mahdiwafy.capsule.core.IdleInfo.Item, r: com.mahdiwafy.capsule.core.IdleInfo.Item) {
            val row = LinearLayout(themed).apply { gravity = android.view.Gravity.CENTER_VERTICAL; background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, h / 2f); setPadding(28, 0, 28, 0) }
            val left = FrameLayout(themed); val right = FrameLayout(themed)
            binder.bindIdle(com.mahdiwafy.capsule.core.IdleInfo.cell(l, now), com.mahdiwafy.capsule.core.IdleInfo.cell(r, now), left, right, 64)
            row.addView(left, LinearLayout.LayoutParams(0, h, 1f)); row.addView(View(themed), LinearLayout.LayoutParams(70, 1)); row.addView(right, LinearLayout.LayoutParams(0, h, 1f))
            col.addView(row, LinearLayout.LayoutParams(400, h).apply { gravity = android.view.Gravity.CENTER_HORIZONTAL; bottomMargin = 22 })
        }
        val n = com.mahdiwafy.capsule.core.IdleInfo.Now(9, 41, false, "Sun", 1, 84, false, 6 to 30, 3, com.mahdiwafy.capsule.core.IdleInfo.Net.WIFI)
        pill(n, com.mahdiwafy.capsule.core.IdleInfo.Item.TIME, com.mahdiwafy.capsule.core.IdleInfo.Item.BATTERY)
        pill(n.copy(battery = 12, charging = true), com.mahdiwafy.capsule.core.IdleInfo.Item.DATE, com.mahdiwafy.capsule.core.IdleInfo.Item.BATTERY)
        pill(n, com.mahdiwafy.capsule.core.IdleInfo.Item.ALARM, com.mahdiwafy.capsule.core.IdleInfo.Item.UNREAD)
        col.measure(View.MeasureSpec.makeMeasureSpec(786, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        col.layout(0, 0, col.measuredWidth, col.measuredHeight)
        val bmp = android.graphics.Bitmap.createBitmap(col.measuredWidth, col.measuredHeight, android.graphics.Bitmap.Config.ARGB_8888)
        col.draw(android.graphics.Canvas(bmp)); bmp.captureRoboImage(out("island-07-info-pill"), opts)
    }

    /**
     * 1.3.1: shake opens the tools panel — weather/agenda info stacked
     * on the left (no tap needed), the vertical volume pill on the
     * panel's right, tools shifted right below it. The horizontal pill
     * style is shown underneath for comparison.
     */
    @Test fun volumePanel() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val themed = android.view.ContextThemeWrapper(ctx, com.mahdiwafy.capsule.R.style.Theme_Island_Overlay)
        val binder = ContentBinder(themed, FakeHost(Themes.byId("black")))
        val density = themed.resources.displayMetrics.density
        fun dp(v: Int) = (v * density + 0.5f).toInt()
        val frame = FrameLayout(themed).apply { setBackgroundColor(0xFF1B2A4A.toInt()); setPadding(24, 24, 24, 24) }
        val col = LinearLayout(themed).apply { orientation = LinearLayout.VERTICAL }
        val info = listOf(
            ContentBinder.InfoCard(com.mahdiwafy.capsule.R.drawable.ic_partly,
                "29° · Partly cloudy", "Bojonegoro · H 32° L 24° · AQI 58", 0xFF64D2FF.toInt()) {},
            ContentBinder.InfoCard(com.mahdiwafy.capsule.R.drawable.ic_event,
                "Basis Data class", "Tomorrow 09:00–10:40 · A10.01.19", 0xFF0A84FF.toInt()) {},
        )
        val cells = listOf(
            ContentBinder.ToolCell("note", "Pin note",
                androidx.core.content.ContextCompat.getDrawable(themed, com.mahdiwafy.capsule.R.drawable.ic_note), true, false),
            ContentBinder.ToolCell("inbox", "Inbox",
                androidx.core.content.ContextCompat.getDrawable(themed, com.mahdiwafy.capsule.R.drawable.ic_inbox), true, false),
            ContentBinder.ToolCell("otp", "Copy OTP",
                androidx.core.content.ContextCompat.getDrawable(themed, com.mahdiwafy.capsule.R.drawable.ic_key), true, false),
        )
        val vertical = com.mahdiwafy.capsule.ui.VolumePillView(themed, vertical = true, outline = true)
            .apply { setLevel(6, 15, animate = false) }
        val verticalCall = com.mahdiwafy.capsule.ui.VolumePillView(
            themed, vertical = true, outline = true,
            iconRes = com.mahdiwafy.capsule.R.drawable.ic_phone)
            .apply { setLevel(8, 11, animate = false) }
        val volumeBox = LinearLayout(themed).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(vertical, LinearLayout.LayoutParams(dp(48),
                ViewGroup.LayoutParams.MATCH_PARENT))
            addView(verticalCall, LinearLayout.LayoutParams(dp(48),
                ViewGroup.LayoutParams.MATCH_PARENT).apply { marginStart = dp(6) })
        }
        val panel = binder.buildTools(dp(40), info, cells, landscape = false, input = null, volume = volumeBox)
            .apply { background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, 64f) }
        col.addView(panel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        // 1.3.5: slim rounded-rect volume card below the camera —
        // one thin row (264x44dp), two thin rows in a call (264x76dp).
        fun volumeCard(call: Boolean): View {
            val box = LinearLayout(themed).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, 0, 0, dp(6))
                background = com.mahdiwafy.capsule.ui.rounded(
                    Color.BLACK, dp(30).toFloat()) // portrait card radius (1.4.32)
                // Camera strip: sound mode left of the hole,
                // DND right (landscape: same strip rotated in
                // the sidepill, 1.4.42).
                addView(com.mahdiwafy.capsule.ui.VolumeStripView(themed)
                    .apply { soundMode =
                        com.mahdiwafy.capsule.core.VolumeLogic.SoundMode.VIBRATE
                        dndOn = true },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(28)))
                addView(com.mahdiwafy.capsule.ui.VolumePillView(
                    themed, vertical = false, outline = true, touchPadDp = 4)
                    .apply { setLevel(6, 15, animate = false); isMediaIcon = true },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(36)))
                if (call) addView(com.mahdiwafy.capsule.ui.VolumePillView(
                    themed, vertical = false, outline = true, touchPadDp = 4,
                    iconRes = com.mahdiwafy.capsule.R.drawable.ic_phone)
                    .apply { setLevel(8, 11, animate = false) },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(36)))
            }
            return box
        }
        col.addView(volumeCard(false), LinearLayout.LayoutParams(dp(264), dp(70)).apply {
            gravity = android.view.Gravity.CENTER_HORIZONTAL; topMargin = dp(20)
        })
        col.addView(volumeCard(true), LinearLayout.LayoutParams(dp(264), dp(106)).apply {
            gravity = android.view.Gravity.CENTER_HORIZONTAL; topMargin = dp(12)
        })
        // 1.4.32: landscape volume = portrait card rotated —
        // same 264dp length, camera strip (28dp sample) + 42dp
        // thickness single / +78dp call, 30dp radius, rotated
        // row insets (icon 22 / track 40..242, no percent since
        // 1.4.38 — track ends 22 from trailing), fatter 10dp bar.
        // 1.4.42: strip column at the camera edge of this side
        // card, rotated with the pill (never the notch).
        fun landscapeCard(call: Boolean): View {
            val box = LinearLayout(themed).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 0, dp(6), 0)
                addView(com.mahdiwafy.capsule.ui.VolumeStripView(themed).apply {
                    this.vertical = true; soundAtBottom = true
                    soundMode = com.mahdiwafy.capsule.core.VolumeLogic.SoundMode.SILENT
                    dndOn = true
                }, LinearLayout.LayoutParams(dp(28), ViewGroup.LayoutParams.MATCH_PARENT))
                background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, dp(30).toFloat())
                addView(com.mahdiwafy.capsule.ui.VolumePillView(
                    themed, vertical = true, outline = true, rotatedRow = true)
                    .apply { setLevel(0, 15, animate = false)
                        isMediaIcon = true; muted = true },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
                if (call) addView(com.mahdiwafy.capsule.ui.VolumePillView(
                    themed, vertical = true, outline = true,
                    iconRes = com.mahdiwafy.capsule.R.drawable.ic_phone,
                    rotatedRow = true)
                    .apply { setLevel(8, 11, animate = false) },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
            }
            return box
        }
        val landRow = LinearLayout(themed).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_HORIZONTAL
            addView(landscapeCard(false), LinearLayout.LayoutParams(dp(70), dp(264)))
            addView(landscapeCard(true), LinearLayout.LayoutParams(dp(106), dp(264)).apply {
                marginStart = dp(16)
            })
        }
        col.addView(landRow, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(20)
        })
        frame.addView(col, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        frame.measure(View.MeasureSpec.makeMeasureSpec(786, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        frame.layout(0, 0, frame.measuredWidth, frame.measuredHeight)
        val bmp = android.graphics.Bitmap.createBitmap(frame.measuredWidth, frame.measuredHeight, android.graphics.Bitmap.Config.ARGB_8888)
        frame.draw(android.graphics.Canvas(bmp))
        bmp.captureRoboImage(out("volume-01-panel"), opts)
    }



    /**
     * 1.4.42 strip regression proof: portrait compact +
     * expanded, landscape sidepill compact (camera-left and
     * camera-right) + expanded — strip at the physical side
     * camera rotated with the pill, never the notch. Hole
     * drawn at strip centre. Judge: button proportion, end /
     * hole margins, icon+label, highlight.
     */
    @Test fun qc143() = qc142Sheet(inCall = false)
    @Test fun qc147() = qc142Sheet(inCall = false, outName = "qc-147-strip")

    /** Same sheet during a call: media + in-call compact, in-call
     *  directly under media expanded (VolumeLogic order), both
     *  camera sides landscape. */
    @Test fun qc143InCall() = qc142Sheet(inCall = true)

    private fun qc142Sheet(inCall: Boolean, outName: String? = null) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val themed = android.view.ContextThemeWrapper(ctx, com.mahdiwafy.capsule.R.style.Theme_Island_Overlay)
        val density = themed.resources.displayMetrics.density
        fun dp(v: Int) = (v * density + 0.5f).toInt()
        fun label(t: String) = android.widget.TextView(themed).apply {
            text = t; setTextColor(Color.WHITE); textSize = 13f; setPadding(0, dp(14), 0, dp(6))
        }
        fun strip(mode: com.mahdiwafy.capsule.core.VolumeLogic.SoundMode, dnd: Boolean,
                  vertical: Boolean = false, soundAtBottom: Boolean = true) =
            com.mahdiwafy.capsule.ui.VolumeStripView(themed).apply {
                soundMode = mode; dndOn = dnd
                this.vertical = vertical; this.soundAtBottom = soundAtBottom
            }
        fun row(icon: Int, level: Int, max: Int, muted: Boolean = false) =
            com.mahdiwafy.capsule.ui.VolumePillView(themed, vertical = false, outline = true,
                touchPadDp = 4, iconRes = icon).apply {
                setLevel(level, max, animate = false); isMediaIcon = icon == com.mahdiwafy.capsule.R.drawable.ic_volume
                this.muted = muted
            }
        fun colPill(icon: Int, level: Int, max: Int, leadingAtBottom: Boolean, muted: Boolean = false) =
            com.mahdiwafy.capsule.ui.VolumePillView(themed, vertical = true, outline = true,
                touchPadDp = 8, iconRes = icon, rotatedRow = true).apply {
                setLevel(level, max, animate = false); isMediaIcon = icon == com.mahdiwafy.capsule.R.drawable.ic_volume
                this.leadingAtBottom = leadingAtBottom; this.muted = muted
            }
        val R = com.mahdiwafy.capsule.R.drawable::class.java
        fun icon(name: String) = R.getField(name).getInt(null)
        // Portrait card: strip 38 + rows 40 + pad 6, 264 wide, hole overlay.
        fun portrait(streams: List<Triple<Int, Int, Int>>, mode: com.mahdiwafy.capsule.core.VolumeLogic.SoundMode, dnd: Boolean): View {
            val box = LinearLayout(themed).apply {
                orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, dp(6))
                background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, dp(30).toFloat())
                addView(strip(mode, dnd), LinearLayout.LayoutParams(dp(264), dp(38)))
                for ((ic, lv, mx) in streams)
                    addView(row(ic, lv, mx, lv == 0), LinearLayout.LayoutParams(dp(264), dp(40)))
            }
            val frame = FrameLayout(themed)
            frame.addView(box, FrameLayout.LayoutParams(dp(264), ViewGroup.LayoutParams.WRAP_CONTENT))
            frame.addView(View(themed).apply {
                background = com.mahdiwafy.capsule.ui.circle(0xFF2A2A30.toInt())
            }, FrameLayout.LayoutParams(dp(20), dp(20), android.view.Gravity.TOP or android.view.Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(4) })
            return frame
        }
        // Landscape sidepill: strip column 38 at camera edge + stream columns 40, 264 long.
        fun side(camLeft: Boolean, streams: List<Triple<Int, Int, Int>>,
                 mode: com.mahdiwafy.capsule.core.VolumeLogic.SoundMode, dnd: Boolean): View {
            val box = LinearLayout(themed).apply {
                orientation = LinearLayout.HORIZONTAL
                if (camLeft) setPadding(0, 0, dp(6), 0) else setPadding(dp(6), 0, 0, 0)
                background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, dp(30).toFloat())
                val stripLp = LinearLayout.LayoutParams(dp(38), dp(264))
                fun addStream(t: Triple<Int, Int, Int>) =
                    addView(colPill(t.first, t.second, t.third, camLeft, t.second == 0),
                        LinearLayout.LayoutParams(dp(40), dp(264)))
                if (camLeft) { addView(strip(mode, dnd, true, true), stripLp); streams.forEach(::addStream) }
                else { streams.reversed().forEach(::addStream); addView(strip(mode, dnd, true, false), stripLp) }
            }
            val frame = FrameLayout(themed)
            frame.addView(box)
            frame.addView(View(themed).apply {
                background = com.mahdiwafy.capsule.ui.circle(0xFF2A2A30.toInt())
            }, FrameLayout.LayoutParams(dp(20), dp(20),
                (if (camLeft) android.view.Gravity.START else android.view.Gravity.END) or
                    android.view.Gravity.CENTER_VERTICAL).apply {
                if (camLeft) marginStart = dp(4) else marginEnd = dp(4)
            })
            return frame
        }
        val logic = com.mahdiwafy.capsule.core.VolumeLogic
        val call = Triple(icon("ic_phone"), 8, 11)
        val compact = listOf(Triple(icon("ic_volume"), 6, 15)) +
            if (inCall) listOf(call) else emptyList()
        val expanded = listOf(Triple(icon("ic_volume"), 6, 15)) +
            (if (inCall) listOf(call) else emptyList()) + listOf(
            Triple(icon("ic_bell"), 4, 7),
            Triple(icon("ic_ringtone"), 5, 7), Triple(icon("ic_alarm"), 5, 7),
            Triple(icon("ic_spark"), 3, 7))
        val col = LinearLayout(themed).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(0xFF1B2A4A.toInt())
            setPadding(dp(16), dp(8), dp(16), dp(16))
        }
        col.addView(label(if (inCall) "1. Portrait compact in-call — media + phone, Sound + DND off" else "1. Portrait compact — Sound + DND off, hole centre"))
        col.addView(portrait(compact, com.mahdiwafy.capsule.core.VolumeLogic.SoundMode.RING, false), LinearLayout.LayoutParams(dp(264), ViewGroup.LayoutParams.WRAP_CONTENT))
        col.addView(label(if (inCall) "2. Portrait expanded in-call — phone under media, Vibrate + DND on" else "2. Portrait expanded — Vibrate + DND on, all streams"))
        col.addView(portrait(expanded, com.mahdiwafy.capsule.core.VolumeLogic.SoundMode.VIBRATE, true), LinearLayout.LayoutParams(dp(264), ViewGroup.LayoutParams.WRAP_CONTENT))
        col.addView(label(if (inCall) "3. Landscape sidepill compact in-call camera-LEFT — media + phone, Mute + DND on" else "3. Landscape sidepill compact camera-LEFT — strip at side camera, Mute + DND on"))
        val landRow = LinearLayout(themed).apply { orientation = LinearLayout.HORIZONTAL }
        landRow.addView(side(true, compact, com.mahdiwafy.capsule.core.VolumeLogic.SoundMode.SILENT, true))
        landRow.addView(side(false, compact, com.mahdiwafy.capsule.core.VolumeLogic.SoundMode.RING, false),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(24) })
        landRow.addView(side(true, expanded, com.mahdiwafy.capsule.core.VolumeLogic.SoundMode.VIBRATE, true),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(24) })
        col.addView(landRow)
        col.addView(label(if (inCall) "4. (middle) camera-RIGHT compact in-call   5. (right) camera-left EXPANDED in-call" else "4. (middle) camera-RIGHT compact Sound/DND off   5. (right) camera-left EXPANDED sidepill"))
        col.measure(View.MeasureSpec.makeMeasureSpec(dp(560), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        col.layout(0, 0, col.measuredWidth, col.measuredHeight)
        val bmp = android.graphics.Bitmap.createBitmap(col.measuredWidth, col.measuredHeight,
            android.graphics.Bitmap.Config.ARGB_8888)
        col.draw(android.graphics.Canvas(bmp))
        bmp.captureRoboImage(out(outName ?: if (inCall) "qc-143-incall" else "qc-143-strip"), opts)
    }

    /**
     * 1.3.4 visual simulation (Robolectric native graphics, real binder
     * and pill views — the server has KVM but no emulator/system image
     * and ~0.4GiB free RAM, so this is the visual proof available):
     * Discord notification peeking over an active call with the privacy
     * dot inside the card top-left, rain alert card, landscape side
     * pill (icon / camera gap / timer, proportional height), and the
     * landscape vertical volume sliders.
     */
    @Test fun visual134() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val themed = android.view.ContextThemeWrapper(ctx, com.mahdiwafy.capsule.R.style.Theme_Island_Overlay)
        val binder = ContentBinder(themed, FakeHost(Themes.byId("black")))
        val density = themed.resources.displayMetrics.density
        fun dp(v: Int) = (v * density + 0.5f).toInt()
        val col = LinearLayout(themed).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF1B2A4A.toInt()); setPadding(24, 24, 24, 24)
        }
        // Notification expanded (peek over active call) + privacy dot
        // inside top-left, away from the system dot at the screen corner.
        val discord = IslandActivity(
            id = "sim:discord", kind = com.mahdiwafy.capsule.core.Kind.MESSAGE,
            packageName = "com.discord", title = "Discord",
            text = "Wafy: rain alert test, notification peeking over the call",
            accent = 0xFF5865F2.toInt(), compactText = "Discord", appLabel = "Discord",
            peek = true, contentHash = 1)
        val cardWrap = FrameLayout(themed)
        cardWrap.addView(binder.buildExpanded(discord, dp(42), null)
            .apply { background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, 64f) },
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT))
        cardWrap.addView(View(themed).apply {
            background = com.mahdiwafy.capsule.ui.circle(0xFFFF9F0A.toInt())
        }, FrameLayout.LayoutParams(dp(8), dp(8),
            android.view.Gravity.START or android.view.Gravity.TOP)
            .apply { marginStart = dp(14); topMargin = dp(12) })
        col.addView(cardWrap, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        // Rain alert card.
        val rain = IslandActivity(
            id = "sim:rain", kind = com.mahdiwafy.capsule.core.Kind.SYSTEM,
            packageName = ctx.packageName, title = "Raining now",
            text = "Surabaya · take an umbrella", compactText = "Rain",
            icon = androidx.core.content.ContextCompat.getDrawable(
                themed, com.mahdiwafy.capsule.R.drawable.ic_rain),
            tintIcon = true, accent = 0xFF0A84FF.toInt(), peek = true, contentHash = 2)
        col.addView(binder.buildExpanded(rain, dp(24), null)
            .apply { background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, 64f) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(16) })
        // Landscape row: proportional side pill + vertical sliders.
        val row = LinearLayout(themed).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER
        }
        val camD = dp(26)
        val sideH = com.mahdiwafy.capsule.ui.MorphLogic.sidePillHeightPx(camD, dp(6), dp(52))
        val side = LinearLayout(themed).apply {
            orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER_HORIZONTAL
            background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, dp(18).toFloat())
        }
        val top = FrameLayout(themed); val bottom = FrameLayout(themed)
        val call = discord.copy(id = "sim:call",
            kind = com.mahdiwafy.capsule.core.Kind.CALL, title = "Discord call",
            chronoBase = System.currentTimeMillis() - 42_000)
        binder.bindCompact(call, top, bottom, dp(25))
        bottom.getChildAt(0)?.rotation = 90f
        side.addView(top, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        // Camera hole in the middle.
        side.addView(View(themed).apply {
            background = com.mahdiwafy.capsule.ui.circle(0xFF222222.toInt())
        }, LinearLayout.LayoutParams(camD, camD).apply {
            gravity = android.view.Gravity.CENTER_HORIZONTAL })
        side.addView(bottom, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        row.addView(side, LinearLayout.LayoutParams(dp(36), sideH))
        val media = com.mahdiwafy.capsule.ui.VolumePillView(
            themed, vertical = true, outline = true).apply { setLevel(10, 15, false) }
        row.addView(media, LinearLayout.LayoutParams(dp(48), dp(176))
            .apply { marginStart = dp(24) })
        val callPill = com.mahdiwafy.capsule.ui.VolumePillView(
            themed, vertical = true, outline = true,
            iconRes = com.mahdiwafy.capsule.R.drawable.ic_phone)
            .apply { setLevel(4, 5, false) }
        row.addView(callPill, LinearLayout.LayoutParams(dp(48), dp(176))
            .apply { marginStart = dp(6) })
        col.addView(row, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = dp(16) })
        col.measure(View.MeasureSpec.makeMeasureSpec(786, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        col.layout(0, 0, col.measuredWidth, col.measuredHeight)
        val bmp = android.graphics.Bitmap.createBitmap(
            col.measuredWidth, col.measuredHeight, android.graphics.Bitmap.Config.ARGB_8888)
        col.draw(android.graphics.Canvas(bmp))
        bmp.captureRoboImage(out("visual-134"), opts)
    }

    /**
     * 1.3.5 QC gate renders (docs/QC.md): every state the dual-slider
     * redesign touches, labelled, at the exact dp sizes the overlay
     * uses — single slider, dual slider under a punch-hole camera with
     * the privacy dot in the card corner, shake panel, landscape
     * vertical sliders, notification peek, call ringing, call active.
     * These must be LOOKED at before release, not just generated.
     */
    @Test fun qc135() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val themed = android.view.ContextThemeWrapper(ctx, com.mahdiwafy.capsule.R.style.Theme_Island_Overlay)
        val binder = ContentBinder(themed, FakeHost(Themes.byId("black")))
        val density = themed.resources.displayMetrics.density
        fun dp(v: Int) = (v * density + 0.5f).toInt()
        fun label(text: String) = android.widget.TextView(themed).apply {
            this.text = text; setTextColor(Color.WHITE); textSize = 12f
            setPadding(0, dp(14), 0, dp(6))
        }
        fun slider(vertical: Boolean, level: Int, max: Int, call: Boolean = false) =
            com.mahdiwafy.capsule.ui.VolumePillView(
                themed, vertical = vertical, outline = true, touchPadDp = 4,
                iconRes = if (call) com.mahdiwafy.capsule.R.drawable.ic_phone
                    else com.mahdiwafy.capsule.R.drawable.ic_volume)
                .apply { setLevel(level, max, animate = false) }
        fun volumeCard(call: Boolean, privacyDot: Boolean): View {
            val box = LinearLayout(themed).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(6), 0, dp(6))
                addView(slider(false, 6, 15),
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(32)))
                if (call) addView(slider(false, 8, 11, call = true),
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(32)))
            }
            val wrap = FrameLayout(themed).apply {
                background = com.mahdiwafy.capsule.ui.rounded(
                    Color.BLACK, dp(if (call) 24 else 20).toFloat())
            }
            wrap.addView(box, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            if (privacyDot) wrap.addView(View(themed).apply {
                background = com.mahdiwafy.capsule.ui.circle(0xFFFF9F0A.toInt())
            }, FrameLayout.LayoutParams(dp(8), dp(8),
                android.view.Gravity.START or android.view.Gravity.TOP)
                .apply { marginStart = dp(10); topMargin = dp(4) })
            return wrap
        }
        fun shoot(col: LinearLayout, name: String) {
            col.measure(View.MeasureSpec.makeMeasureSpec(786, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            col.layout(0, 0, col.measuredWidth, col.measuredHeight)
            val bmp = android.graphics.Bitmap.createBitmap(
                col.measuredWidth, col.measuredHeight, android.graphics.Bitmap.Config.ARGB_8888)
            col.draw(android.graphics.Canvas(bmp))
            bmp.captureRoboImage(out(name), opts)
        }
        fun page() = LinearLayout(themed).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF1B2A4A.toInt()); setPadding(24, 8, 24, 24)
        }

        // --- volume states ---
        val vol = page()
        vol.addView(label("1. Single slider (media 40%) — 264x44dp card"))
        vol.addView(volumeCard(call = false, privacyDot = false),
            LinearLayout.LayoutParams(dp(264), dp(44)).apply {
                gravity = android.view.Gravity.CENTER_HORIZONTAL })
        vol.addView(label("2. Dual slider in call (media 40% + in-call 73%) — 264x76dp, punch hole above, privacy dot in card corner"))
        // Punch-hole camera above the card: the card must clear it.
        vol.addView(View(themed).apply {
            background = com.mahdiwafy.capsule.ui.circle(0xFF111111.toInt())
        }, LinearLayout.LayoutParams(dp(26), dp(26)).apply {
            gravity = android.view.Gravity.CENTER_HORIZONTAL; bottomMargin = dp(10) })
        vol.addView(volumeCard(call = true, privacyDot = true),
            LinearLayout.LayoutParams(dp(264), dp(76)).apply {
                gravity = android.view.Gravity.CENTER_HORIZONTAL })
        vol.addView(label("3. Shake panel (info left, dual thin sliders right)"))
        val info = listOf(
            ContentBinder.InfoCard(com.mahdiwafy.capsule.R.drawable.ic_partly,
                "29° · Partly cloudy", "Bojonegoro · H 32° L 24° · AQI 58", 0xFF64D2FF.toInt()) {},
            ContentBinder.InfoCard(com.mahdiwafy.capsule.R.drawable.ic_event,
                "Basis Data class", "Tomorrow 09:00–10:40 · A10.01.19", 0xFF0A84FF.toInt()) {},
        )
        val cells = listOf(
            ContentBinder.ToolCell("note", "Pin note",
                androidx.core.content.ContextCompat.getDrawable(themed, com.mahdiwafy.capsule.R.drawable.ic_note), true, false),
            ContentBinder.ToolCell("inbox", "Inbox",
                androidx.core.content.ContextCompat.getDrawable(themed, com.mahdiwafy.capsule.R.drawable.ic_inbox), true, false),
            ContentBinder.ToolCell("otp", "Copy OTP",
                androidx.core.content.ContextCompat.getDrawable(themed, com.mahdiwafy.capsule.R.drawable.ic_key), true, false),
        )
        val panelBox = LinearLayout(themed).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(slider(true, 6, 15), LinearLayout.LayoutParams(dp(48),
                ViewGroup.LayoutParams.MATCH_PARENT))
            addView(slider(true, 8, 11, call = true), LinearLayout.LayoutParams(dp(48),
                ViewGroup.LayoutParams.MATCH_PARENT).apply { marginStart = dp(6) })
        }
        vol.addView(binder.buildTools(dp(40), info, cells, landscape = false,
            input = null, volume = panelBox)
            .apply { background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, 64f) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT))
        vol.addView(label("4. Landscape vertical sliders (dual, 48dp columns, 176dp tall)"))
        val landCard = FrameLayout(themed).apply {
            background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, dp(24).toFloat())
        }
        val landBox = LinearLayout(themed).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(slider(true, 6, 15), LinearLayout.LayoutParams(dp(48),
                ViewGroup.LayoutParams.MATCH_PARENT))
            addView(slider(true, 8, 11, call = true), LinearLayout.LayoutParams(dp(48),
                ViewGroup.LayoutParams.MATCH_PARENT).apply { marginStart = dp(6) })
        }
        landCard.addView(landBox, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        vol.addView(landCard, LinearLayout.LayoutParams(dp(102), dp(176)).apply {
            gravity = android.view.Gravity.CENTER_HORIZONTAL })
        shoot(vol, "qc-135-volume")

        // --- island states the redesign must not break ---
        val states = page()
        fun expanded(a: IslandActivity, topPadDp: Int, privacyDot: Boolean): View {
            val wrap = FrameLayout(themed)
            wrap.addView(binder.buildExpanded(a, dp(topPadDp), null)
                .apply { background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, 64f) },
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT))
            if (privacyDot) wrap.addView(View(themed).apply {
                background = com.mahdiwafy.capsule.ui.circle(0xFFFF9F0A.toInt())
            }, FrameLayout.LayoutParams(dp(8), dp(8),
                android.view.Gravity.START or android.view.Gravity.TOP)
                .apply { marginStart = dp(14); topMargin = dp(12) })
            return wrap
        }
        val notif = IslandActivity(
            id = "qc:notif", kind = com.mahdiwafy.capsule.core.Kind.MESSAGE,
            packageName = "com.discord", title = "Discord",
            text = "Wafy: notification peeking over the active call",
            accent = 0xFF5865F2.toInt(), compactText = "Discord", appLabel = "Discord",
            peek = true, contentHash = 11)
        states.addView(label("5. Notification peek / expanded (privacy dot inside top-left)"))
        states.addView(expanded(notif, 42, privacyDot = true),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT))
        val ringing = IslandActivity(
            id = "qc:ringing", kind = com.mahdiwafy.capsule.core.Kind.CALL,
            packageName = ctx.packageName, title = "Rahul", text = "Incoming call",
            icon = androidx.core.content.ContextCompat.getDrawable(
                themed, com.mahdiwafy.capsule.R.drawable.ic_phone),
            tintIcon = true, accent = com.mahdiwafy.capsule.core.Colors.GREEN,
            compactText = "Call", incoming = true,
            actions = listOf(
                IslandAction("Decline", style = com.mahdiwafy.capsule.core.ActionStyle.NEGATIVE, onClick = {}),
                IslandAction("Answer", style = com.mahdiwafy.capsule.core.ActionStyle.POSITIVE, onClick = {}),
            ), peek = true, peekMs = 0, contentHash = 12)
        states.addView(label("6. Call ringing (expanded)"))
        states.addView(expanded(ringing, 42, privacyDot = false),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT))
        val active = ringing.copy(
            id = "qc:active", text = "On call", incoming = false,
            chronoBase = System.currentTimeMillis() - 42_000,
            actions = listOf(IslandAction("End",
                style = com.mahdiwafy.capsule.core.ActionStyle.NEGATIVE, onClick = {})),
            contentHash = 13)
        states.addView(label("7. Call active (expanded, privacy dot inside)"))
        states.addView(expanded(active, 42, privacyDot = true),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT))
        shoot(states, "qc-135-states")
    }

    /** 1.3.6 QC: island-integrated volume + privacy dot, poni landscape, tighter expanded. */
    @Test fun qc136() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val themed = android.view.ContextThemeWrapper(ctx, com.mahdiwafy.capsule.R.style.Theme_Island_Overlay)
        val binder = ContentBinder(themed, FakeHost(Themes.byId("black")))
        val density = themed.resources.displayMetrics.density
        fun dp(v: Int) = (v * density + 0.5f).toInt()
        fun label(text: String) = android.widget.TextView(themed).apply {
            this.text = text; setTextColor(Color.WHITE); textSize = 12f; setPadding(0, dp(12), 0, dp(5))
        }
        fun slider(level: Int, max: Int, call: Boolean = false) =
            com.mahdiwafy.capsule.ui.VolumePillView(themed, vertical = false, outline = true, touchPadDp = 4,
                iconRes = if (call) com.mahdiwafy.capsule.R.drawable.ic_phone else com.mahdiwafy.capsule.R.drawable.ic_volume)
                .apply { setLevel(level, max, animate = false) }
        fun dot(color: Int = 0xFFFF9F0A.toInt()) = View(themed).apply {
            background = com.mahdiwafy.capsule.ui.circle(color) }
        fun camera() = View(themed).apply { background = com.mahdiwafy.capsule.ui.circle(0xFF1A1A1E.toInt()) }
        // Portrait island shape: camera strip + slider rows in ONE shape.
        fun portraitVolume(call: Boolean, privacy: Boolean): View {
            val camStrip = dp(32)
            val box = LinearLayout(themed).apply {
                orientation = LinearLayout.VERTICAL; setPadding(0, camStrip, 0, dp(6))
                addView(slider(6, 15), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(32)))
                if (call) addView(slider(8, 11, call = true), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(32)))
            }
            val wrap = FrameLayout(themed).apply { background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, dp(30).toFloat()) }
            wrap.addView(box, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            wrap.addView(camera(), FrameLayout.LayoutParams(dp(24), dp(24), android.view.Gravity.CENTER_HORIZONTAL or android.view.Gravity.TOP).apply { topMargin = dp(6) })
            if (privacy) wrap.addView(dot(), FrameLayout.LayoutParams(dp(8), dp(8), android.view.Gravity.CENTER_HORIZONTAL or android.view.Gravity.TOP)
                .apply { marginEnd = dp(32); topMargin = dp(14) })
            return wrap
        }
        fun shoot(col: LinearLayout, name: String) {
            col.measure(View.MeasureSpec.makeMeasureSpec(786, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            col.layout(0, 0, col.measuredWidth, col.measuredHeight)
            val bmp = android.graphics.Bitmap.createBitmap(col.measuredWidth, col.measuredHeight, android.graphics.Bitmap.Config.ARGB_8888)
            col.draw(android.graphics.Canvas(bmp)); bmp.captureRoboImage(out(name), opts)
        }
        fun page() = LinearLayout(themed).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(0xFF1B2A4A.toInt()); setPadding(24, 8, 24, 24) }
        fun shootWide(col: LinearLayout, name: String) {
            col.measure(View.MeasureSpec.makeMeasureSpec(1240, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            col.layout(0, 0, col.measuredWidth, col.measuredHeight)
            val bmp = android.graphics.Bitmap.createBitmap(col.measuredWidth, col.measuredHeight, android.graphics.Bitmap.Config.ARGB_8888)
            col.draw(android.graphics.Canvas(bmp)); bmp.captureRoboImage(out(name), opts)
        }

        val port = page()
        port.addView(label("1. Portrait morph: compact island (camera inside) -> volume island, one shape"))
        // compact
        val compact = FrameLayout(themed).apply { background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, dp(18).toFloat()) }
        compact.addView(camera(), FrameLayout.LayoutParams(dp(24), dp(24), android.view.Gravity.CENTER))
        compact.addView(dot(), FrameLayout.LayoutParams(dp(7), dp(7), android.view.Gravity.CENTER_HORIZONTAL or android.view.Gravity.CENTER_VERTICAL).apply { marginEnd = dp(30) })
        port.addView(compact, LinearLayout.LayoutParams(dp(120), dp(36)).apply { gravity = android.view.Gravity.CENTER_HORIZONTAL })
        port.addView(label("2. Volume single 264x70dp — camera strip + slider, privacy dot LEFT of camera"))
        port.addView(portraitVolume(call = false, privacy = true), LinearLayout.LayoutParams(dp(264), dp(70)).apply { gravity = android.view.Gravity.CENTER_HORIZONTAL })
        port.addView(label("3. Volume dual in call 264x102dp — media + in-call, dot LEFT of camera, right side stays text"))
        port.addView(portraitVolume(call = true, privacy = true), LinearLayout.LayoutParams(dp(264), dp(102)).apply { gravity = android.view.Gravity.CENTER_HORIZONTAL })
        shoot(port, "qc-136-portrait")

        // Landscape scene: side pill at camera, poni compact, poni volume, expanded.
        val land = page()
        fun scene(title: String, poni: View, poniW: Int, poniH: Int): View {
            val col = LinearLayout(themed).apply { orientation = LinearLayout.VERTICAL }
            col.addView(label(title))
            val frame = FrameLayout(themed).apply { setBackgroundColor(0xFF24365E.toInt()) }
            // side pill (ongoing media) hugging left camera
            val side = FrameLayout(themed).apply { background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, dp(16).toFloat()) }
            val sideCol = LinearLayout(themed).apply { orientation = LinearLayout.VERTICAL; gravity = android.view.Gravity.CENTER_HORIZONTAL; setPadding(0, dp(6), 0, dp(6)) }
            sideCol.addView(android.widget.ImageView(themed).apply {
                setImageResource(com.mahdiwafy.capsule.R.drawable.ic_headphones); setColorFilter(0xFF30D158.toInt()) },
                LinearLayout.LayoutParams(dp(18), dp(18)).apply { gravity = android.view.Gravity.CENTER_HORIZONTAL })
            sideCol.addView(camera(), LinearLayout.LayoutParams(dp(22), dp(22)).apply { gravity = android.view.Gravity.CENTER_HORIZONTAL; topMargin = dp(4); bottomMargin = dp(4) })
            sideCol.addView(android.widget.TextView(themed).apply { text = "0:42"; setTextColor(Color.WHITE); textSize = 10f; gravity = android.view.Gravity.CENTER },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { gravity = android.view.Gravity.CENTER_HORIZONTAL })
            side.addView(sideCol, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            frame.addView(side, FrameLayout.LayoutParams(dp(32), dp(84), android.view.Gravity.START or android.view.Gravity.CENTER_VERTICAL).apply { marginStart = dp(6) })
            frame.addView(poni, FrameLayout.LayoutParams(dp(poniW), dp(poniH), android.view.Gravity.CENTER_HORIZONTAL or android.view.Gravity.TOP))
            col.addView(frame, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(150)))
            return col
        }
        // poni compact notification
        val notif = IslandActivity(id = "qc136:notif", kind = com.mahdiwafy.capsule.core.Kind.MESSAGE,
            packageName = "com.discord", title = "Discord", text = "Wafy: poni landscape kembali",
            accent = 0xFF5865F2.toInt(), compactText = "Discord", appLabel = "Discord", peek = true, contentHash = 21)
        val poniCompact = FrameLayout(themed).apply { background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, dp(19).toFloat()) }
        val cl = FrameLayout(themed); val cr = FrameLayout(themed)
        binder.bindCompact(notif, cl, cr, dp(24))
        val crow = LinearLayout(themed).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL; setPadding(dp(14), 0, dp(14), 0) }
        crow.addView(cl, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        crow.addView(View(themed), LinearLayout.LayoutParams(dp(20), 1))
        crow.addView(cr, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        poniCompact.addView(crow, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        land.addView(scene("4. Landscape: ongoing side pill + notification poni compact top-centre (tap to expand)", poniCompact, 232, 38))
        // poni volume
        val poniVol = FrameLayout(themed).apply { background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, dp(22).toFloat()) }
        val vbox = LinearLayout(themed).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(6), 0, dp(6))
            addView(slider(6, 15), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(32))) }
        poniVol.addView(vbox, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        poniVol.addView(dot(), FrameLayout.LayoutParams(dp(8), dp(8), android.view.Gravity.CENTER_HORIZONTAL or android.view.Gravity.TOP).apply { marginEnd = dp(88); topMargin = dp(4) })
        land.addView(scene("5. Landscape volume: poni grows into 320x44dp volume island, flush top, dot inside", poniVol, 320, 44))
        // expanded notification 380 wide
        binder.expandedScale = 0.92f
        val expWrap = FrameLayout(themed)
        expWrap.addView(binder.expanded { buildExpanded(notif, dp(12), null) }
            .apply { background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, dp(26).toFloat()) },
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        expWrap.addView(dot(), FrameLayout.LayoutParams(dp(8), dp(8), android.view.Gravity.CENTER_HORIZONTAL or android.view.Gravity.TOP).apply { marginEnd = dp(88); topMargin = dp(6) })
        land.addView(scene("6. Landscape expanded notification 380dp (was 560) — no empty right side", expWrap, 380, 118))
        // DND expanded
        val dnd = IslandActivity(id = "qc136:dnd", kind = com.mahdiwafy.capsule.core.Kind.SYSTEM,
            packageName = ctx.packageName, title = "Do Not Disturb", text = "On – notifications are silenced",
            icon = androidx.core.content.ContextCompat.getDrawable(themed, com.mahdiwafy.capsule.R.drawable.ic_moon),
            tintIcon = true, accent = 0xFFBF5AF2.toInt(), compactText = "On", peek = true, peekMs = 3500, contentHash = 22)
        val dndWrap = FrameLayout(themed)
        dndWrap.addView(binder.expanded { buildExpanded(dnd, dp(12), null) }
            .apply { background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, dp(26).toFloat()) },
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        land.addView(scene("7. Landscape DND expanded 300dp — short event, no cavern", dndWrap, 300, 84))
        binder.expandedScale = 1f
        shootWide(land, "qc-136-landscape")
    }


    /** 1.3.7 QC: active call far-left over green chip + one privacy dot in every state. */
    @Test fun qc137() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val themed = android.view.ContextThemeWrapper(ctx, com.mahdiwafy.capsule.R.style.Theme_Island_Overlay)
        val binder = ContentBinder(themed, FakeHost(Themes.byId("black")))
        binder.privacyDotVisible = true
        val density = themed.resources.displayMetrics.density
        fun dp(v: Int) = (v * density + 0.5f).toInt()
        fun label(text: String) = android.widget.TextView(themed).apply {
            this.text = text; setTextColor(Color.WHITE); textSize = 12f; setPadding(0, dp(12), 0, dp(5))
        }
        fun dot() = View(themed).apply {
            background = com.mahdiwafy.capsule.ui.circle(com.mahdiwafy.capsule.core.PrivacyDotLogic.MIC_COLOR) }
        fun dotLp() = FrameLayout.LayoutParams(
            dp(com.mahdiwafy.capsule.core.PrivacyDotLogic.SIZE_DP),
            dp(com.mahdiwafy.capsule.core.PrivacyDotLogic.SIZE_DP),
            android.view.Gravity.CENTER_HORIZONTAL or android.view.Gravity.TOP)
            .apply { marginEnd = dp(52); topMargin = dp(14) }
        fun camera() = View(themed).apply { background = com.mahdiwafy.capsule.ui.circle(0xFF1A1A1E.toInt()) }
        fun slider(level: Int, max: Int, call: Boolean = false) =
            com.mahdiwafy.capsule.ui.VolumePillView(themed, vertical = false, outline = true, touchPadDp = 4,
                iconRes = if (call) com.mahdiwafy.capsule.R.drawable.ic_phone else com.mahdiwafy.capsule.R.drawable.ic_volume)
                .apply { setLevel(level, max, animate = false) }
        val notif = IslandActivity(id = "qc137:notif", kind = com.mahdiwafy.capsule.core.Kind.MESSAGE,
            packageName = "com.discord", title = "Discord", text = "Wafy: call geser kiri ya",
            accent = 0xFF5865F2.toInt(), compactText = "Discord", appLabel = "Discord", peek = true, contentHash = 31)
        val generic = IslandActivity(id = "qc137:gen", kind = com.mahdiwafy.capsule.core.Kind.GENERIC,
            packageName = "com.example", title = "Download selesai", text = "Capsule-1.3.7.apk",
            accent = 0xFF0A84FF.toInt(), compactText = "Selesai", appLabel = "Files", peek = true, contentHash = 32)
        val ringing = IslandActivity(id = "qc137:ring", kind = com.mahdiwafy.capsule.core.Kind.CALL,
            packageName = "com.discord", title = "Wawa", text = "Incoming Discord call",
            accent = 0xFF34C759.toInt(), compactText = "Call", appLabel = "Discord", incoming = true,
            actions = listOf(IslandAction("Jawab", style = com.mahdiwafy.capsule.core.ActionStyle.POSITIVE)),
            peek = true, peekMs = 0, contentHash = 33)
        // Far-left call circle over the (drawn) system green chip.
        fun callLeft(frame: FrameLayout) {
            val chip = FrameLayout(themed).apply {
                background = com.mahdiwafy.capsule.ui.rounded(0xFF1DB954.toInt(), dp(14).toFloat()) }
            frame.addView(chip, FrameLayout.LayoutParams(dp(34), dp(28),
                android.view.Gravity.START or android.view.Gravity.TOP).apply { marginStart = dp(8); topMargin = dp(4) })
            val circle = FrameLayout(themed).apply {
                background = com.mahdiwafy.capsule.ui.circle(Color.BLACK).apply {
                    setStroke(dp(1), 0x33FFFFFF) } }
            circle.addView(android.widget.ImageView(themed).apply {
                setImageResource(com.mahdiwafy.capsule.R.drawable.ic_phone)
                setColorFilter(0xFF30D158.toInt()) },
                FrameLayout.LayoutParams(dp(18), dp(18), android.view.Gravity.CENTER))
            frame.addView(circle, FrameLayout.LayoutParams(dp(34), dp(34),
                android.view.Gravity.START or android.view.Gravity.TOP).apply { marginStart = dp(8); topMargin = dp(1) })
        }
        fun compactPill(a: IslandActivity, w: Int): View {
            val pill = FrameLayout(themed).apply { background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, dp(18).toFloat()) }
            val cl = FrameLayout(themed); val cr = FrameLayout(themed)
            binder.bindCompact(a, cl, cr, dp(26))
            val row = LinearLayout(themed).apply { orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL; setPadding(dp(8), 0, dp(8), 0) }
            row.addView(cl, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
            row.addView(View(themed), LinearLayout.LayoutParams(dp(34), 1))
            row.addView(cr, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
            pill.addView(row, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            pill.addView(camera(), FrameLayout.LayoutParams(dp(24), dp(24),
                android.view.Gravity.CENTER_HORIZONTAL or android.view.Gravity.CENTER_VERTICAL))
            pill.addView(dot(), dotLp().apply { topMargin = dp(14) })
            pill.layoutParams = FrameLayout.LayoutParams(dp(w), dp(36),
                android.view.Gravity.CENTER_HORIZONTAL or android.view.Gravity.TOP)
            return pill
        }
        fun scene(title: String, island: View, h: Int, withCallLeft: Boolean = true): View {
            val col = LinearLayout(themed).apply { orientation = LinearLayout.VERTICAL }
            col.addView(label(title))
            val frame = FrameLayout(themed).apply { setBackgroundColor(0xFF24365E.toInt()) }
            frame.addView(island)
            if (withCallLeft) callLeft(frame)
            col.addView(frame, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(h)))
            return col
        }
        fun shoot(col: LinearLayout, name: String, wPx: Int) {
            col.measure(View.MeasureSpec.makeMeasureSpec(wPx, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            col.layout(0, 0, col.measuredWidth, col.measuredHeight)
            val bmp = android.graphics.Bitmap.createBitmap(col.measuredWidth, col.measuredHeight,
                android.graphics.Bitmap.Config.ARGB_8888)
            col.draw(android.graphics.Canvas(bmp)); bmp.captureRoboImage(out(name), opts)
        }
        fun page() = LinearLayout(themed).apply { orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF1B2A4A.toInt()); setPadding(24, 8, 24, 24) }

        val port = page()
        port.addView(scene("1. Active call + message compact: call circle far LEFT over green chip, notif in island, dot left of camera",
            compactPill(notif, 230), 52))
        port.addView(scene("2. Active call + generic compact (generic peeks too now)",
            compactPill(generic, 230), 52))
        val expWrap = FrameLayout(themed)
        expWrap.addView(binder.expanded { buildExpanded(notif, dp(32), null) }
            .apply { background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, dp(28).toFloat()) },
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        expWrap.addView(camera(), FrameLayout.LayoutParams(dp(24), dp(24),
            android.view.Gravity.CENTER_HORIZONTAL or android.view.Gravity.TOP).apply { topMargin = dp(6) })
        expWrap.addView(dot(), dotLp())
        expWrap.layoutParams = FrameLayout.LayoutParams(dp(340), ViewGroup.LayoutParams.WRAP_CONTENT,
            android.view.Gravity.CENTER_HORIZONTAL or android.view.Gravity.TOP)
        port.addView(scene("3. Active call + message EXPANDED: call still far left, dot left of camera, header clear",
            expWrap, 132))
        port.addView(scene("4. Ringing compact (unchanged priority): avatar+name reserve dot room, Answer pill right",
            compactPill(ringing, 300), 52, withCallLeft = false))
        // Volume dual in call + panel strip: same dot, camera strip.
        fun volumeIsland(): View {
            val box = LinearLayout(themed).apply { orientation = LinearLayout.VERTICAL
                setPadding(0, dp(32), 0, dp(6))
                addView(slider(6, 15), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(32)))
                addView(slider(8, 11, call = true), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(32))) }
            val wrap = FrameLayout(themed).apply { background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, dp(30).toFloat()) }
            wrap.addView(box, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            wrap.addView(camera(), FrameLayout.LayoutParams(dp(24), dp(24),
                android.view.Gravity.CENTER_HORIZONTAL or android.view.Gravity.TOP).apply { topMargin = dp(6) })
            wrap.addView(dot(), dotLp())
            wrap.layoutParams = FrameLayout.LayoutParams(dp(264), dp(102),
                android.view.Gravity.CENTER_HORIZONTAL or android.view.Gravity.TOP)
            return wrap
        }
        port.addView(scene("5. Volume dual in call: same 7dp dot left of camera, sliders clear",
            volumeIsland(), 116, withCallLeft = false))
        // Panel shake: info left, vertical slider right, same dot/camera strip.
        val panel = FrameLayout(themed).apply { background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, dp(28).toFloat()) }
        val prow = LinearLayout(themed).apply { orientation = LinearLayout.HORIZONTAL
            setPadding(dp(16), dp(40), dp(16), dp(12)) }
        val info = LinearLayout(themed).apply { orientation = LinearLayout.VERTICAL }
        info.addView(android.widget.TextView(themed).apply { text = "31° Cerah"; setTextColor(Color.WHITE); textSize = 15f })
        info.addView(android.widget.TextView(themed).apply { text = "Basis Data 13:00"; setTextColor(0xFFAEAEB2.toInt()); textSize = 12f })
        prow.addView(info, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        prow.addView(com.mahdiwafy.capsule.ui.VolumePillView(themed, vertical = true, outline = true,
            iconRes = com.mahdiwafy.capsule.R.drawable.ic_volume).apply { setLevel(6, 15, animate = false) },
            LinearLayout.LayoutParams(dp(48), dp(120)))
        val tools = LinearLayout(themed).apply { orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER; setPadding(dp(16), dp(132), dp(16), 0) }
        repeat(4) { tools.addView(View(themed).apply {
            background = com.mahdiwafy.capsule.ui.circle(0xFF2C2C2E.toInt()) },
            LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginStart = dp(10); marginEnd = dp(10) }) }
        panel.addView(prow, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        panel.addView(tools, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        panel.addView(camera(), FrameLayout.LayoutParams(dp(24), dp(24),
            android.view.Gravity.CENTER_HORIZONTAL or android.view.Gravity.TOP).apply { topMargin = dp(6) })
        panel.addView(dot(), dotLp())
        panel.layoutParams = FrameLayout.LayoutParams(dp(320), dp(176),
            android.view.Gravity.CENTER_HORIZONTAL or android.view.Gravity.TOP)
        port.addView(scene("5b. Panel shake: info left, slider right, same 7dp dot left of camera",
            panel, 190, withCallLeft = false))
        shoot(port, "qc-137-portrait", 786)

        val land = page()
        // Landscape: poni notif + call far left, side pill yields.
        land.addView(scene("6. Landscape poni compact + active call far-left circle (side pill yields, no duplicate)",
            compactPill(notif, 240), 52))
        // Side pill alone with dot above camera + poni expanded dot rule.
        val sideScene = LinearLayout(themed).apply { orientation = LinearLayout.VERTICAL }
        sideScene.addView(label("7. Landscape side pill (ongoing call, no notif): single dot above camera; poni expanded dot top strip"))
        val frame = FrameLayout(themed).apply { setBackgroundColor(0xFF24365E.toInt()) }
        val side = FrameLayout(themed).apply { background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, dp(16).toFloat()) }
        val sideCol = LinearLayout(themed).apply { orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER_HORIZONTAL; setPadding(0, dp(6), 0, dp(6)) }
        sideCol.addView(android.widget.ImageView(themed).apply {
            setImageResource(com.mahdiwafy.capsule.R.drawable.ic_phone); setColorFilter(0xFF30D158.toInt()) },
            LinearLayout.LayoutParams(dp(18), dp(18)).apply { gravity = android.view.Gravity.CENTER_HORIZONTAL })
        sideCol.addView(camera(), FrameLayout.LayoutParams(dp(22), dp(22)).apply {
            gravity = android.view.Gravity.CENTER_HORIZONTAL; topMargin = dp(14); bottomMargin = dp(4) })
        sideCol.addView(android.widget.TextView(themed).apply { text = "12:34"; setTextColor(Color.WHITE)
            textSize = 10f; gravity = android.view.Gravity.CENTER },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { gravity = android.view.Gravity.CENTER_HORIZONTAL })
        side.addView(sideCol, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        side.addView(dot(), FrameLayout.LayoutParams(dp(7), dp(7), android.view.Gravity.CENTER_HORIZONTAL or android.view.Gravity.TOP)
            .apply { topMargin = dp(30) })
        frame.addView(side, FrameLayout.LayoutParams(dp(34), dp(96),
            android.view.Gravity.START or android.view.Gravity.CENTER_VERTICAL).apply { marginStart = dp(6) })
        binder.expandedScale = 0.92f
        val landExp = FrameLayout(themed)
        landExp.addView(binder.expanded { buildExpanded(notif, dp(12), null) }
            .apply { background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, dp(26).toFloat()) },
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        landExp.addView(dot(), FrameLayout.LayoutParams(dp(7), dp(7),
            android.view.Gravity.CENTER_HORIZONTAL or android.view.Gravity.TOP)
            .apply { marginEnd = dp(88); topMargin = dp(7) })
        binder.expandedScale = 1f
        frame.addView(landExp, FrameLayout.LayoutParams(dp(380), ViewGroup.LayoutParams.WRAP_CONTENT,
            android.view.Gravity.CENTER_HORIZONTAL or android.view.Gravity.TOP))
        sideScene.addView(frame, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(150)))
        land.addView(sideScene)
        shoot(land, "qc-137-landscape", 1240)
    }

    /** 1.3.8 QC frame-sequence: dot anchored same x in every morph frame; landscape volume in side pill. */
    @Test fun qc138() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val themed = android.view.ContextThemeWrapper(ctx, com.mahdiwafy.capsule.R.style.Theme_Island_Overlay)
        val density = themed.resources.displayMetrics.density
        fun dp(v: Int) = (v * density + 0.5f).toInt()
        fun label(t: String) = android.widget.TextView(themed).apply {
            text = t; setTextColor(Color.WHITE); textSize = 12f; setPadding(0, dp(10), 0, dp(4)) }
        val page = LinearLayout(themed).apply { orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF1B2A4A.toInt()); setPadding(24, 8, 24, 24) }
        page.addView(label("Frame sequence compact->expanded->shrink: ONE anchored dot, same position every frame"))
        // camera centre x fixed at 393dp/2; dot left of camera fixed offset
        for ((i, w) in listOf(120, 190, 270, 340, 190).withIndex()) {
            val frame = FrameLayout(themed).apply { setBackgroundColor(0xFF24365E.toInt()) }
            val pill = FrameLayout(themed).apply { background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, dp(24).toFloat()) }
            frame.addView(pill, FrameLayout.LayoutParams(dp(w), dp(if (w > 300) 90 else 36),
                android.view.Gravity.CENTER_HORIZONTAL or android.view.Gravity.TOP))
            val cam = View(themed).apply { background = com.mahdiwafy.capsule.ui.circle(0xFF1A1A1E.toInt()) }
            frame.addView(cam, FrameLayout.LayoutParams(dp(24), dp(24),
                android.view.Gravity.CENTER_HORIZONTAL or android.view.Gravity.TOP).apply { topMargin = dp(6) })
            val dot = View(themed).apply { background = com.mahdiwafy.capsule.ui.circle(
                com.mahdiwafy.capsule.core.PrivacyDotLogic.MIC_COLOR) }
            frame.addView(dot, FrameLayout.LayoutParams(dp(7), dp(7),
                android.view.Gravity.CENTER_HORIZONTAL or android.view.Gravity.TOP)
                .apply { marginEnd = dp(52); topMargin = dp(14) })
            val fl = android.widget.TextView(themed).apply { text = "f${i + 1}"; setTextColor(Color.WHITE); textSize = 11f }
            frame.addView(fl, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, android.view.Gravity.START or android.view.Gravity.TOP)
                .apply { marginStart = dp(8); topMargin = dp(8) })
            page.addView(frame, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(104)))
        }
        page.addView(label("Landscape volume IN side pill at camera: vertical media + in-call, poni yields, dot above camera"))
        val land = FrameLayout(themed).apply { setBackgroundColor(0xFF24365E.toInt()) }
        val side = LinearLayout(themed).apply { orientation = LinearLayout.HORIZONTAL
            background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, dp(27).toFloat())
            setPadding(dp(3), dp(10), dp(3), dp(10)) }
        side.addView(com.mahdiwafy.capsule.ui.VolumePillView(themed, vertical = true, outline = true,
            iconRes = com.mahdiwafy.capsule.R.drawable.ic_volume).apply { setLevel(6, 15, animate = false) },
            LinearLayout.LayoutParams(dp(48), ViewGroup.LayoutParams.MATCH_PARENT))
        side.addView(com.mahdiwafy.capsule.ui.VolumePillView(themed, vertical = true, outline = true,
            iconRes = com.mahdiwafy.capsule.R.drawable.ic_phone).apply { setLevel(8, 11, animate = false) },
            LinearLayout.LayoutParams(dp(48), ViewGroup.LayoutParams.MATCH_PARENT).apply { marginStart = dp(6) })
        land.addView(side, FrameLayout.LayoutParams(dp(102), dp(196),
            android.view.Gravity.START or android.view.Gravity.CENTER_VERTICAL).apply { marginStart = dp(6) })
        val dot2 = View(themed).apply { background = com.mahdiwafy.capsule.ui.circle(
            com.mahdiwafy.capsule.core.PrivacyDotLogic.MIC_COLOR) }
        land.addView(dot2, FrameLayout.LayoutParams(dp(7), dp(7),
            android.view.Gravity.START or android.view.Gravity.TOP)
            .apply { marginStart = dp(53); topMargin = dp(18) })
        page.addView(land, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(220)))
        page.measure(View.MeasureSpec.makeMeasureSpec(786, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        page.layout(0, 0, page.measuredWidth, page.measuredHeight)
        val bmp = android.graphics.Bitmap.createBitmap(page.measuredWidth, page.measuredHeight,
            android.graphics.Bitmap.Config.ARGB_8888)
        page.draw(android.graphics.Canvas(bmp)); bmp.captureRoboImage(out("qc-138-frames"), opts)
    }

    /** 1.3.9 QC frame-sequence: dot shifted right/down, call circle adjacent, preview+pill durations. */
    @Test fun qc139() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val themed = android.view.ContextThemeWrapper(ctx, com.mahdiwafy.capsule.R.style.Theme_Island_Overlay)
        val density = themed.resources.displayMetrics.density
        fun dp(v: Int) = (v * density + 0.5f).toInt()
        fun label(t: String) = android.widget.TextView(themed).apply {
            text = t; setTextColor(Color.WHITE); textSize = 12f; setPadding(0, dp(10), 0, dp(4)) }
        val page = LinearLayout(themed).apply { orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF1B2A4A.toInt()); setPadding(24, 8, 24, 24) }
        page.addView(label("Frame sequence compact->expanded->shrink: ONE anchored dot right/down, same position every frame; call circle adjacent left"))
        // camera centre x fixed at 393dp/2; dot left of camera fixed offset
        for ((i, w) in listOf(120, 190, 270, 340, 190).withIndex()) {
            val frame = FrameLayout(themed).apply { setBackgroundColor(0xFF24365E.toInt()) }
            val pill = FrameLayout(themed).apply { background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, dp(24).toFloat()) }
            frame.addView(pill, FrameLayout.LayoutParams(dp(w), dp(if (w > 300) 90 else 36),
                android.view.Gravity.CENTER_HORIZONTAL or android.view.Gravity.TOP))
            val cam = View(themed).apply { background = com.mahdiwafy.capsule.ui.circle(0xFF1A1A1E.toInt()) }
            frame.addView(cam, FrameLayout.LayoutParams(dp(24), dp(24),
                android.view.Gravity.CENTER_HORIZONTAL or android.view.Gravity.TOP).apply { topMargin = dp(6) })
            val dot = View(themed).apply { background = com.mahdiwafy.capsule.ui.circle(
                com.mahdiwafy.capsule.core.PrivacyDotLogic.MIC_COLOR) }
            frame.addView(dot, FrameLayout.LayoutParams(dp(7), dp(7),
                android.view.Gravity.CENTER_HORIZONTAL or android.view.Gravity.TOP)
                .apply { marginEnd = dp(48); topMargin = dp(17) })
            val call = View(themed).apply { background = com.mahdiwafy.capsule.ui.circle(0xFF5865F2.toInt()) }
            frame.addView(call, FrameLayout.LayoutParams(dp(34), dp(34),
                android.view.Gravity.CENTER_HORIZONTAL or android.view.Gravity.TOP)
                .apply { marginEnd = dp(minOf(w, 200) + 46); topMargin = dp(1) })
            val fl = android.widget.TextView(themed).apply { text = "f${i + 1}"; setTextColor(Color.WHITE); textSize = 11f }
            frame.addView(fl, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, android.view.Gravity.START or android.view.Gravity.TOP)
                .apply { marginStart = dp(8); topMargin = dp(8) })
            page.addView(frame, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(104)))
        }
        page.addView(label("Landscape volume IN side pill at camera: vertical media + in-call, poni yields, dot above camera"))
        val land = FrameLayout(themed).apply { setBackgroundColor(0xFF24365E.toInt()) }
        val side = LinearLayout(themed).apply { orientation = LinearLayout.HORIZONTAL
            background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, dp(27).toFloat())
            setPadding(dp(3), dp(10), dp(3), dp(10)) }
        side.addView(com.mahdiwafy.capsule.ui.VolumePillView(themed, vertical = true, outline = true,
            iconRes = com.mahdiwafy.capsule.R.drawable.ic_volume).apply { setLevel(6, 15, animate = false) },
            LinearLayout.LayoutParams(dp(48), ViewGroup.LayoutParams.MATCH_PARENT))
        side.addView(com.mahdiwafy.capsule.ui.VolumePillView(themed, vertical = true, outline = true,
            iconRes = com.mahdiwafy.capsule.R.drawable.ic_phone).apply { setLevel(8, 11, animate = false) },
            LinearLayout.LayoutParams(dp(48), ViewGroup.LayoutParams.MATCH_PARENT).apply { marginStart = dp(6) })
        land.addView(side, FrameLayout.LayoutParams(dp(102), dp(196),
            android.view.Gravity.START or android.view.Gravity.CENTER_VERTICAL).apply { marginStart = dp(6) })
        val dot2 = View(themed).apply { background = com.mahdiwafy.capsule.ui.circle(
            com.mahdiwafy.capsule.core.PrivacyDotLogic.MIC_COLOR) }
        land.addView(dot2, FrameLayout.LayoutParams(dp(7), dp(7),
            android.view.Gravity.START or android.view.Gravity.TOP)
            .apply { marginStart = dp(53); topMargin = dp(18) })
        page.addView(land, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(220)))
        page.measure(View.MeasureSpec.makeMeasureSpec(786, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        page.layout(0, 0, page.measuredWidth, page.measuredHeight)
        val bmp = android.graphics.Bitmap.createBitmap(page.measuredWidth, page.measuredHeight,
            android.graphics.Bitmap.Config.ARGB_8888)
        page.draw(android.graphics.Canvas(bmp)); bmp.captureRoboImage(out("qc-139-frames"), opts)
    }


    /**
     * 1.4.0 QC: AUTOMATIC geometry measurement (Wafy rule — measure
     * everything measurable, no manual-only judgement). Renders the
     * real binder compact (long title), expanded + two queue circles,
     * and a 5-frame morph sequence, then measures the bitmap pixels:
     * island centre vs camera centre, privacy-dot centroid vs the
     * cutout-derived position, and white text pixels inside the
     * camera-gap zone (must be zero). Values printed; asserts enforce
     * tolerances (centre <=1px, dot <=2px, text-in-gap == 0).
     */
    @Test fun qc140() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val themed = android.view.ContextThemeWrapper(ctx, com.mahdiwafy.capsule.R.style.Theme_Island_Overlay)
        val binder = ContentBinder(themed, FakeHost(Themes.byId("black")))
        binder.privacyDotVisible = true
        val density = themed.resources.displayMetrics.density
        fun dp(v: Int) = (v * density + 0.5f).toInt()
        fun label(t: String) = android.widget.TextView(themed).apply {
            text = t; setTextColor(Color.WHITE); textSize = 12f; setPadding(0, dp(10), 0, dp(4)) }
        val page = LinearLayout(themed).apply { orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF1B2A4A.toInt()); setPadding(0, 8, 0, 24) }
        val screenW = 786 // 393dp at xhdpi
        val camD = dp(24); val camGap = camD + dp(10); val compactH = dp(36)
        val camCx = screenW / 2; val dotSize = dp(com.mahdiwafy.capsule.core.PrivacyDotLogic.SIZE_DP)
        val dotGap = dp(com.mahdiwafy.capsule.core.PrivacyDotLogic.GAP_DP)
        val circleSize = dp(34)
        fun camera() = View(themed).apply { background = com.mahdiwafy.capsule.ui.circle(0xFF2A2A30.toInt()) }
        fun dot() = View(themed).apply { background = com.mahdiwafy.capsule.ui.circle(
            com.mahdiwafy.capsule.core.PrivacyDotLogic.MIC_COLOR) }
        fun queueCircle(color: Int): View {
            val c = FrameLayout(themed).apply { background = com.mahdiwafy.capsule.ui.circle(Color.BLACK)
                .apply { setStroke(dp(1), 0x33FFFFFF) } }
            c.addView(View(themed).apply { background = com.mahdiwafy.capsule.ui.circle(color) },
                FrameLayout.LayoutParams(dp(18), dp(18), android.view.Gravity.CENTER))
            return c
        }
        // Place camera + dot at cutout-derived positions inside a frame
        // whose pill top is at y=0; camera centre Y = compactH/2.
        fun addCameraAndDot(frame: FrameLayout) {
            val camCy = compactH / 2
            frame.addView(camera(), FrameLayout.LayoutParams(camD, camD,
                android.view.Gravity.TOP or android.view.Gravity.START)
                .apply { marginStart = camCx - camD / 2; topMargin = camCy - camD / 2 })
            val dotCx = com.mahdiwafy.capsule.core.PrivacyDotLogic.portraitCenterXPx(camCx, camD, dotSize, dotGap)
            val dotCy = com.mahdiwafy.capsule.core.PrivacyDotLogic.portraitCenterYPx(camCy)
            frame.addView(dot(), FrameLayout.LayoutParams(dotSize, dotSize,
                android.view.Gravity.TOP or android.view.Gravity.START)
                .apply { marginStart = (dotCx - dotSize / 2).toInt(); topMargin = (dotCy - dotSize / 2).toInt() })
        }
        fun addCircles(frame: FrameLayout, pillW: Int) {
            val maxOff = minOf(camCx, screenW - camCx) - dp(4) - circleSize / 2
            val off = com.mahdiwafy.capsule.ui.MorphLogic.circleCenterOffsetPx(pillW, circleSize, dp(6), maxOff)
            for ((sign, color) in listOf(-1 to 0xFF30D158.toInt(), 1 to 0xFF5865F2.toInt())) {
                frame.addView(queueCircle(color), FrameLayout.LayoutParams(circleSize, circleSize,
                    android.view.Gravity.TOP or android.view.Gravity.START)
                    .apply { marginStart = camCx + sign * off - circleSize / 2
                             topMargin = (compactH - circleSize) / 2 })
            }
        }
        val longMsg = IslandActivity(id = "qc140:long", kind = com.mahdiwafy.capsule.core.Kind.MESSAGE,
            packageName = "com.whatsapp", title = "GDGOC UNESA — Info Session & Workshop",
            text = "Besok jam 15.00 di A10", accent = 0xFF25D366.toInt(),
            compactText = "GDGOC UNESA — Info Session & Workshop", appLabel = "WhatsApp",
            peek = true, contentHash = 41)
        // Frame A: compact long title + two queue circles. Width from
        // the same symmetric formula the overlay uses.
        val paint = android.graphics.Paint().apply {
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            textSize = android.util.TypedValue.applyDimension(
                android.util.TypedValue.COMPLEX_UNIT_SP, 13f, themed.resources.displayMetrics) }
        val sidePad = dp(6); val avatar = (compactH * 0.74f).toInt()
        val rightNeed = sidePad + kotlin.math.ceil(paint.measureText(longMsg.compactText.toString())).toInt()
        val bubbleW = circleSize + dp(6)
        val compactW = com.mahdiwafy.capsule.ui.MorphLogic.compactWidthPx(
            sidePad + avatar, rightNeed, camGap, dp(230), screenW - dp(24) - bubbleW * 2)
        page.addView(label("A compact long title + 2 circles: text stops before camera, pill centred (w=${compactW}px)"))
        val frameA = FrameLayout(themed).apply { setBackgroundColor(0xFF24365E.toInt()) }
        val pillA = FrameLayout(themed).apply { background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, compactH / 2f) }
        val cl = FrameLayout(themed); val cr = FrameLayout(themed)
        binder.bindCompact(longMsg, cl, cr, avatar)
        val rowA = LinearLayout(themed).apply { orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL }
        cl.setPadding(sidePad, 0, 0, 0); cr.setPadding(0, 0, sidePad, 0)
        rowA.addView(cl, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        rowA.addView(View(themed), LinearLayout.LayoutParams(camGap, 1))
        rowA.addView(cr, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        pillA.addView(rowA, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        frameA.addView(pillA, FrameLayout.LayoutParams(compactW, compactH,
            android.view.Gravity.TOP or android.view.Gravity.CENTER_HORIZONTAL))
        addCircles(frameA, compactW); addCameraAndDot(frameA)
        page.addView(frameA, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)))
        // Frame B: expanded + two circles (clamped, card centred).
        page.addView(label("B expanded + 2 circles: card centre = camera centre, circles clamp on screen"))
        val exp = IslandActivity(id = "qc140:exp", kind = com.mahdiwafy.capsule.core.Kind.MESSAGE,
            packageName = "com.whatsapp", title = "Indonesia Cemas", text = "Gina TI: besok kumpul ya",
            accent = 0xFF25D366.toInt(), compactText = "Indonesia Cemas", appLabel = "WhatsApp",
            peek = true, contentHash = 42)
        val frameB = FrameLayout(themed).apply { setBackgroundColor(0xFF24365E.toInt()) }
        val expW = screenW - dp(32)
        val cardB = FrameLayout(themed).apply { background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, dp(28).toFloat()) }
        cardB.addView(binder.expanded { buildExpanded(exp, compactH - dp(4), null) },
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        frameB.addView(cardB, FrameLayout.LayoutParams(expW, ViewGroup.LayoutParams.WRAP_CONTENT,
            android.view.Gravity.TOP or android.view.Gravity.CENTER_HORIZONTAL))
        addCircles(frameB, expW); addCameraAndDot(frameB)
        page.addView(frameB, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(140)))
        // Frames C: morph sequence compact -> expanded -> shrink.
        page.addView(label("C morph sequence: dot fixed, island centre fixed every frame"))
        val morphFrames = mutableListOf<FrameLayout>()
        for ((i, w) in listOf(compactW, dp(280), expW, dp(280), compactW).withIndex()) {
            val f = FrameLayout(themed).apply { setBackgroundColor(0xFF24365E.toInt()) }
            val h = if (w > dp(320)) dp(90) else compactH
            val pill = FrameLayout(themed).apply { background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, dp(24).toFloat()) }
            f.addView(pill, FrameLayout.LayoutParams(w, h,
                android.view.Gravity.TOP or android.view.Gravity.CENTER_HORIZONTAL))
            addCircles(f, w); addCameraAndDot(f)
            val fl = android.widget.TextView(themed).apply { text = "f${i + 1}"; setTextColor(Color.WHITE); textSize = 11f }
            f.addView(fl, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, android.view.Gravity.START or android.view.Gravity.TOP)
                .apply { marginStart = dp(8); topMargin = dp(8) })
            morphFrames.add(f)
            page.addView(f, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(104)))
        }
        page.measure(View.MeasureSpec.makeMeasureSpec(screenW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        page.layout(0, 0, page.measuredWidth, page.measuredHeight)
        val bmp = android.graphics.Bitmap.createBitmap(page.measuredWidth, page.measuredHeight,
            android.graphics.Bitmap.Config.ARGB_8888)
        page.draw(android.graphics.Canvas(bmp)); bmp.captureRoboImage(out("qc-140-frames"), opts)

        // ---- automatic pixel measurement ----
        fun frameOrigin(f: View): Pair<Int, Int> {
            var x = 0; var y = 0; var v: View? = f
            while (v != null && v !== page) { x += v.left; y += v.top; v = v.parent as? View }
            return x to y
        }
        fun isBlack(px: Int) = Color.red(px) < 24 && Color.green(px) < 24 && Color.blue(px) < 24
        fun blackRunCentre(f: View, yInFrame: Int): Double {
            val (ox, oy) = frameOrigin(f); val y = oy + yInFrame
            var l = ox + camCx; while (l > ox && isBlack(bmp.getPixel(l - 1, y))) l--
            var r = ox + camCx; while (r < ox + screenW - 1 && isBlack(bmp.getPixel(r + 1, y))) r++
            return (l + r) / 2.0 - ox
        }
        fun dotCentroid(f: View): Pair<Double, Double> {
            val (ox, oy) = frameOrigin(f)
            var sx = 0.0; var sy = 0.0; var n = 0
            for (y in oy until oy + dp(52)) for (x in ox until ox + screenW) {
                val px = bmp.getPixel(x, y)
                if (Color.red(px) > 200 && Color.green(px) in 110..190 && Color.blue(px) < 80) {
                    sx += x - ox; sy += y - oy; n++
                }
            }
            check(n > 20) { "privacy dot pixels not found: $n" }
            return (sx / n) to (sy / n)
        }
        val expectDotCx = com.mahdiwafy.capsule.core.PrivacyDotLogic.portraitCenterXPx(camCx, camD, dotSize, dotGap)
        val expectDotCy = compactH / 2.0
        val results = mutableListOf<String>()
        fun checkCentre(name: String, f: View, y: Int) {
            val c = blackRunCentre(f, y); val err = kotlin.math.abs(c - camCx)
            results.add("$name islandCentre=${c}px cameraCentre=${camCx}px err=${err}px (tol 1px)")
            check(err <= 1.0) { results.last() }
        }
        fun checkDot(name: String, f: View) {
            val (dx, dy) = dotCentroid(f)
            val ex = kotlin.math.abs(dx - expectDotCx); val ey = kotlin.math.abs(dy - expectDotCy)
            results.add("$name dotCentre=(${dx},${dy})px expected=(${expectDotCx},${expectDotCy})px err=(${ex},${ey})px (tol 2px)")
            check(ex <= 2.0 && ey <= 2.0) { results.last() }
        }
        // Row near pill bottom: clear of camera marker, dot and text,
        // black run containing the centre is the pill chord.
        checkCentre("A compact", frameA, dp(32)); checkDot("A compact", frameA)
        run {
            // Expanded: row below the circles, min/max black = card edges.
            val (ox, oy) = frameOrigin(frameB); val y = oy + dp(50)
            var l = screenW; var r = -1
            for (x in 0 until screenW) if (isBlack(bmp.getPixel(ox + x, y))) {
                if (x < l) l = x; if (x > r) r = x
            }
            val c = (l + r) / 2.0; val err = kotlin.math.abs(c - camCx); val w = r - l + 1
            results.add("B expanded cardCentre=${c}px cameraCentre=${camCx}px err=${err}px (tol 1px) cardWidth=${w}px expected=${expW}px")
            check(err <= 1.0 && w >= expW - 2) { results.last() }
        }
        checkDot("B expanded", frameB)
        morphFrames.forEachIndexed { i, f ->
            checkCentre("C frame${i + 1}", f, dp(32)); checkDot("C frame${i + 1}", f)
        }
        // Text pixels inside the camera-gap zone (frame A): white-ish
        // pixels with x in the gap, outside the camera marker circle.
        run {
            val (ox, oy) = frameOrigin(frameA)
            var inGap = 0; var rightOfGap = 0
            for (y in 0 until compactH) for (x in 0 until screenW) {
                val px = bmp.getPixel(ox + x, oy + y)
                if (Color.red(px) > 200 && Color.green(px) > 200 && Color.blue(px) > 200) {
                    val dx = x - camCx; val dy = y - compactH / 2
                    if (kotlin.math.abs(dx) < camGap / 2 && dx * dx + dy * dy > (camD / 2 + 2) * (camD / 2 + 2)) inGap++
                    if (dx >= camGap / 2) rightOfGap++
                }
            }
            results.add("A textPixelsInCameraGap=$inGap (tol 0) textPixelsRightOfGap=$rightOfGap")
            check(inGap == 0) { results.last() }
            check(rightOfGap > 50) { "compact text missing right of camera: $rightOfGap" }
        }
        println("QC140-MEASURE density=$density camCx=${camCx}px camD=${camD}px compactW=${compactW}px")
        results.forEach { println("QC140-MEASURE $it PASS") }
    }

    @Test fun qc141() {
        // 1.4.1: answered call = ordinary ongoing (45) below message/system/
        // flashlight(88); compact pill width measured from content, no floor.
        val active = com.mahdiwafy.capsule.core.CallPeekLogic.effectivePriority(
            com.mahdiwafy.capsule.core.Kind.CALL, false, 100)
        check(active == 45 && active < 88 &&
            active < com.mahdiwafy.capsule.core.Kind.MESSAGE.basePriority &&
            active < com.mahdiwafy.capsule.core.Kind.SYSTEM.basePriority) { "active call priority $active" }
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val themed = android.view.ContextThemeWrapper(ctx, com.mahdiwafy.capsule.R.style.Theme_Island_Overlay)
        val binder = ContentBinder(themed, FakeHost(Themes.byId("black")))
        val density = themed.resources.displayMetrics.density
        fun dp(v: Int) = (v * density + 0.5f).toInt()
        val screenW = 786; val camGap = dp(34); val compactH = dp(36)
        val sidePad = dp(6); val avatar = (compactH * 0.74f).toInt()
        val paint = android.graphics.Paint().apply { typeface = android.graphics.Typeface.DEFAULT_BOLD
            textSize = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 14f, themed.resources.displayMetrics) }
        val timerW = kotlin.math.ceil(paint.measureText("15:04")).toInt()
        val pillW = com.mahdiwafy.capsule.ui.MorphLogic.compactWidthPx(
            sidePad + avatar, sidePad + timerW, camGap, 0, screenW - dp(24))
        println("QC141-MEASURE activeCallPriority=$active flashlight=88 message=85 system=90 pillW=${pillW}px pillDp=${pillW / density} (tol <230dp)")
        check(pillW < dp(230)) { "compact call pill too long: ${pillW}px" }
        val page = LinearLayout(themed).apply { orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF1B2A4A.toInt()); setPadding(0, 8, 0, 24) }
        fun label(t: String) = android.widget.TextView(themed).apply { text = t
            setTextColor(Color.WHITE); textSize = 12f; setPadding(dp(8), dp(10), 0, dp(4)) }
        val call = IslandActivity(id = "qc141:call", kind = com.mahdiwafy.capsule.core.Kind.CALL,
            packageName = "com.discord", title = "Discord", accent = 0xFF5865F2.toInt(),
            compactText = "15:04", chronoBase = System.currentTimeMillis() - 904_000, contentHash = 51)
        val torch = IslandActivity(id = "qc141:torch", kind = com.mahdiwafy.capsule.core.Kind.TOOL,
            packageName = ctx.packageName, title = "Flashlight", text = "Tap to turn off",
            accent = 0xFFFFD60A.toInt(), compactText = "On", priority = 88, contentHash = 52)
        // Frame sequence: call compact -> torch takes main, call circle -> back.
        for ((i, act) in listOf(call, torch, call).withIndex()) {
            page.addView(label("f${i + 1} ${act.title} main (priority ${if (act === call) active else 88}), other queues as circle"))
            val frame = FrameLayout(themed).apply { setBackgroundColor(0xFF24365E.toInt()) }
            val w = if (act === call) pillW else dp(170)
            val pill = FrameLayout(themed).apply { background = com.mahdiwafy.capsule.ui.rounded(Color.BLACK, compactH / 2f) }
            val cl = FrameLayout(themed); val cr = FrameLayout(themed)
            binder.bindCompact(act, cl, cr, avatar)
            val row = LinearLayout(themed).apply { orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL }
            cl.setPadding(sidePad, 0, 0, 0); cr.setPadding(0, 0, sidePad, 0)
            row.addView(cl, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
            row.addView(View(themed), LinearLayout.LayoutParams(camGap, 1))
            row.addView(cr, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
            pill.addView(row, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            frame.addView(pill, FrameLayout.LayoutParams(w, compactH,
                android.view.Gravity.TOP or android.view.Gravity.CENTER_HORIZONTAL))
            val circle = FrameLayout(themed).apply { background = com.mahdiwafy.capsule.ui.circle(Color.BLACK)
                .apply { setStroke(dp(1), 0x33FFFFFF) } }
            circle.addView(View(themed).apply { background = com.mahdiwafy.capsule.ui.circle(
                if (act === call) 0xFFFFD60A.toInt() else 0xFF5865F2.toInt()) },
                FrameLayout.LayoutParams(dp(18), dp(18), android.view.Gravity.CENTER))
            frame.addView(circle, FrameLayout.LayoutParams(dp(34), dp(34),
                android.view.Gravity.TOP or android.view.Gravity.START)
                .apply { marginStart = screenW / 2 + w / 2 + dp(6); topMargin = dp(1) })
            page.addView(frame, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)))
        }
        page.measure(View.MeasureSpec.makeMeasureSpec(screenW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        page.layout(0, 0, page.measuredWidth, page.measuredHeight)
        val bmp = android.graphics.Bitmap.createBitmap(page.measuredWidth, page.measuredHeight,
            android.graphics.Bitmap.Config.ARGB_8888)
        page.draw(android.graphics.Canvas(bmp)); bmp.captureRoboImage(out("qc-141-frames"), opts)
        println("QC141-MEASURE frameSequence=call->torch->call PASS")
    }


    private class FakeHost(override val palette: Palette) : ContentBinder.Host {
        override fun hideContent(a: IslandActivity) = false
        override fun open(a: IslandActivity) {}
        override fun perform(a: IslandActivity, act: IslandAction) {}
        override fun media(a: IslandActivity, cmd: ContentBinder.MediaCmd) {}
        override fun tool(id: String) {}
        override fun openInbox(e: com.mahdiwafy.capsule.core.inbox.InboxEntry) {}
        override fun inboxAction(action: String) {}
        override fun addTicker(t: () -> Unit) {}
        override fun submitInput(text: String) {}
        override fun cancelInput() {}
        override val smartReplies = false
        override fun suggestReplies(input: ContentBinder.InputState) {}
    }

    @Suppress("unused") private val keep = LinearLayout::class
}
