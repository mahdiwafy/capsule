package com.mahdiwafy.capsule.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.View
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.mahdiwafy.capsule.PageActivity
import com.mahdiwafy.capsule.R
import com.mahdiwafy.capsule.core.Haptics
import com.mahdiwafy.capsule.core.IslandDebug
import com.mahdiwafy.capsule.core.IslandRepository
import com.mahdiwafy.capsule.core.NotificationParser
import com.mahdiwafy.capsule.core.Prefs
import com.mahdiwafy.capsule.core.modules.ModuleRegistry
import com.mahdiwafy.capsule.core.tools.ToolCatalog
import com.mahdiwafy.capsule.core.tools.ToolLayout
import com.mahdiwafy.capsule.service.IslandAccessibilityService
import com.mahdiwafy.capsule.service.IslandNotificationListener
import com.mahdiwafy.capsule.ui.Themes
import com.mahdiwafy.capsule.ui.circle
import com.mahdiwafy.capsule.ui.hig.Hig
import com.mahdiwafy.capsule.ui.hig.Sheet

/** The pages behind each Settings row. Each builds into [column]; [refresh] rebuilds it. */
class SettingsPages(
    private val a: AppCompatActivity, private val hig: Hig, private val column: LinearLayout,
    /** Called with the prefs key that just changed so the real-overlay
     *  preview at the punch hole follows the slider being dragged. */
    private val onPreviewChange: (String?) -> Unit = {},
) {
    private val prefs = Prefs(a)
    private fun toast(t: String) = Toast.makeText(a, t, Toast.LENGTH_LONG).show()
    /** Live shake-trace recording (1.4.38), if any. */
    private var shakeRecorder: com.mahdiwafy.capsule.core.ShakeTraceRecorder? = null
    /** Current status line; page rebuilds swap it mid-recording. */
    private var shakeTraceStatus: android.widget.TextView? = null

    fun build(key: String) {
        column.removeAllViews()
        when (key) {
            PAGE_LOOK -> look()
            PAGE_LOOK_THEME -> lookTheme()
            PAGE_LOOK_IDLE -> idle()
            PAGE_LOOK_SIZE -> lookSize()
            PAGE_LOOK_LANDSCAPE -> lookLandscape()
            PAGE_LOOK_POPUPS -> lookPopups()
            PAGE_LOOK_FIT -> lookFit()
            PAGE_SHOWS -> shows()
            PAGE_BEHAVIOUR -> behaviour()
            PAGE_APPS -> apps()
            PAGE_TOOLS -> tools()
            PAGE_INBOX -> inbox()
            PAGE_SMART -> smart()
            PAGE_POPUPS -> popups()
            PAGE_GESTURES -> gestures()
            PAGE_DIAGNOSTICS -> diagnostics()
        }
    }

    private fun sw(s: Hig.Section, title: String, key: String, def: Boolean, subtitle: String? = null) =
        s.add(hig.toggle(title, prefs.sp.getBoolean(key, def), subtitle) { prefs.set(key, it); onPreviewChange(key) })

    private fun slider(s: Hig.Section, title: String, key: String, from: Float, to: Float, def: Float, unit: String = "",
                       step: Float = 1f, format: ((Float) -> String)? = null) =
        s.add(hig.slider(title, from, to, prefs.sp.getInt(key, def.toInt()).toFloat(), step = step,
            format = format ?: { "${it.toInt()}$unit" }) { prefs.setInt(key, it.toInt()); onPreviewChange(key) })

    /** dp slider whose initial value is the resolved (migrated) pref. */
    private fun dpSlider(s: Hig.Section, title: String, key: String,
                         minDp: Int, maxDp: Int, valueDp: Int, step: Float = 1f) =
        s.add(hig.slider(title, minDp.toFloat(), maxDp.toFloat(), valueDp.toFloat(), step = step,
            format = { "${it.toInt()} dp" }) { prefs.setInt(key, it.toInt()); onPreviewChange(key) })

    // ---- Look: hub + one customization page per topic (1.4.4).
    // Every page previews in the real overlay at the punch hole
    // (1.4.5, PageActivity/CustomizePreview), live while dragging. ----
    private fun look() {
        val s = hig.section(column)
        s.add(hig.nav("Theme", R.drawable.ic_palette, Hig.Tile.PURPLE, value = Themes.byId(prefs.theme).name) {
            PageActivity.open(a, PAGE_LOOK_THEME)
        })
        s.add(hig.nav("When Idle", R.drawable.ic_eye, Hig.Tile.BLUE, value = prefs.idleStyle.label) {
            PageActivity.open(a, PAGE_LOOK_IDLE)
        })
        s.add(hig.nav("Size", R.drawable.ic_tune, Hig.Tile.INDIGO) { PageActivity.open(a, PAGE_LOOK_SIZE) })
        s.add(hig.nav("Landscape", R.drawable.ic_island, Hig.Tile.TEAL) { PageActivity.open(a, PAGE_LOOK_LANDSCAPE) })
        s.add(hig.nav("Pop-ups", R.drawable.ic_bell, Hig.Tile.ORANGE) { PageActivity.open(a, PAGE_LOOK_POPUPS) })
        s.add(hig.nav("Fit", R.drawable.ic_hand, Hig.Tile.GREEN) { PageActivity.open(a, PAGE_LOOK_FIT) })
        val r = hig.section(column)
        r.add(hig.action("Reset", destructive = true) { prefs.resetLook(); onPreviewChange(null); build(PAGE_LOOK) })
    }

    private fun lookTheme() {
        val t = hig.section(column, "Theme")
        Themes.all.forEach { th ->
            t.add(hig.row(th.name, leading = View(a).apply { background = circle(th.bg).apply { setStroke(hig.dp(1), 0x55888888) }; layoutParams = LinearLayout.LayoutParams(hig.dp(28), hig.dp(28)) },
                trailing = if (prefs.theme == th.id) hig.text("✓", Hig.Style.HEADLINE, hig.blue) else null,
                onClick = { prefs.sp.edit().putString(Prefs.THEME, th.id).apply(); onPreviewChange(Prefs.THEME); build(PAGE_LOOK_THEME) }))
        }
        val s = hig.section(column)
        slider(s, "Opacity", Prefs.OPACITY, 20f, 100f, 100f, "%")
        sw(s, "Outline", Prefs.HAIRLINE_OUTLINE, true, "Hairline edge highlight")
        sw(s, "Glow outline", Prefs.OUTLINE, false)
    }

    /** Shared island/sidepill controls (1.4.21: island = sidepill,
     *  one rotated pill). The Size page labels them island, the
     *  Landscape page sidepill, but both edit the SAME keys:
     *  minimum/maximum length, Height (thickness), camera margin
     *  and the one symmetric End margin. */
    private fun pillLengthSliders(s: Hig.Section, label: String) {
        s.add(hig.slider("$label minimum " + if (label == "Island") "width" else "length",
            Prefs.PILL_MIN_WIDTH_MIN_DP.toFloat(), Prefs.PILL_MIN_WIDTH_MAX_DP.toFloat(),
            prefs.pillMinWidthDp.toFloat(), step = 5f,
            format = { "${it.toInt()} dp" }) { v ->
            val min = v.toInt()
            prefs.sp.edit().putInt(Prefs.PILL_MIN_WIDTH, min)
                .putInt(Prefs.PILL_MAX_WIDTH, maxOf(prefs.pillMaxWidthDp, min)).apply()
            onPreviewChange(Prefs.PILL_MIN_WIDTH)
        })
        s.add(hig.slider("$label maximum " + if (label == "Island") "width" else "length",
            Prefs.PILL_MAX_WIDTH_MIN_DP.toFloat(), Prefs.PILL_MAX_WIDTH_MAX_DP.toFloat(),
            prefs.pillMaxWidthDp.toFloat(), step = 5f,
            format = { "${it.toInt()} dp" }) { v ->
            val max = v.toInt()
            prefs.sp.edit().putInt(Prefs.PILL_MAX_WIDTH, max)
                .putInt(Prefs.PILL_MIN_WIDTH, minOf(prefs.pillMinWidthDp, max)).apply()
            onPreviewChange(Prefs.PILL_MAX_WIDTH)
        })
    }

    private fun pillSharedSliders(s: Hig.Section, label: String) {
        slider(s, "Height", Prefs.HEIGHT_SCALE, 40f, 150f, 100f, "%")
        dpSlider(s, "$label camera margin", Prefs.CAMERA_MARGIN,
            Prefs.CAMERA_MARGIN_MIN_DP, Prefs.CAMERA_MARGIN_MAX_DP, prefs.cameraMarginDp)
        // One End margin slider (1.4.25, Wafy: a single slider for
        // both ends, always symmetric — not separate leading/
        // trailing sliders), same key on Size and Landscape,
        // previewed live on the real island/sidepill.
        dpSlider(s, "End margin", Prefs.END_MARGIN,
            Prefs.END_MARGIN_MIN_DP, Prefs.END_MARGIN_MAX_DP, prefs.endMarginDp)
    }

    private fun lookSize() {
        val size = hig.section(column, "Island")
        // Island = sidepill (1.4.21): minimum/maximum width here is
        // the sidepill minimum/maximum length there — same keys,
        // generous union ranges (minimum 70-240dp, maximum
        // 90-420dp, defaults 120/180), coupled so minimum never
        // exceeds maximum. Height is the one thickness (island
        // compact height = sidepill width); camera margin is the
        // one content-start distance from the hole. No Width % /
        // circle-size slider; circles follow the thickness.
        pillLengthSliders(size, "Island")
        pillSharedSliders(size, "Island")
        slider(size, "Roundness", Prefs.ROUNDNESS, 0f, 100f, 100f, "%")
        val m = hig.section(column, "Motion")
        slider(m, "Animation speed", Prefs.ANIM_SPEED, 50f, 200f, 100f, "%")
    }

    private fun lookLandscape() {
        // 1.4.6: it is called the notch, not poni. Notch = app
        // notifications only; ongoing rests on the side island and
        // expands into the notch on tap. Circles follow the notch /
        // sidepill size automatically — no circle-size slider.
        // 1.4.15 (Wafy: landscape customization the same as
        // portrait): same structure as Size/Fit — Minimum/Maximum
        // width first (coupled sliders, exact-width preview), then
        // the landscape-only length/touch area/sidepill (width +
        // 1.4.16 min/max length), then the
        // shared Motion and Privacy Dot controls (same keys as
        // portrait, not copies). Absolute dp, not percent (1.4.7).
        // Initial values come from Prefs so migrated values show
        // resolved/snapped, never off the slider step grid.
        val s = hig.section(column, "Notch")
        s.add(hig.slider("Minimum width",
            Prefs.NOTCH_MIN_WIDTH_MIN_DP.toFloat(), Prefs.NOTCH_MIN_WIDTH_MAX_DP.toFloat(),
            prefs.notchMinWidthDp.toFloat(), step = 5f,
            format = { "${it.toInt()} dp" }) { v ->
            val min = v.toInt()
            prefs.sp.edit().putInt(Prefs.NOTCH_MIN_WIDTH, min)
                .putInt(Prefs.NOTCH_MAX_WIDTH, maxOf(prefs.notchMaxWidthDp, min)).apply()
            onPreviewChange(Prefs.NOTCH_MIN_WIDTH)
        })
        s.add(hig.slider("Maximum width",
            Prefs.NOTCH_MAX_WIDTH_MIN_DP.toFloat(), Prefs.NOTCH_MAX_WIDTH_MAX_DP.toFloat(),
            prefs.notchMaxWidthDp.toFloat(), step = 5f,
            format = { "${it.toInt()} dp" }) { v ->
            val max = v.toInt()
            prefs.sp.edit().putInt(Prefs.NOTCH_MAX_WIDTH, max)
                .putInt(Prefs.NOTCH_MIN_WIDTH, minOf(prefs.notchMinWidthDp, max)).apply()
            onPreviewChange(Prefs.NOTCH_MAX_WIDTH)
        })
        dpSlider(s, "Notch length", Prefs.NOTCH_LENGTH_DP,
            Prefs.NOTCH_LENGTH_MIN_DP, Prefs.NOTCH_LENGTH_MAX_DP, prefs.notchLengthDp)
        dpSlider(s, "Notch touch area", Prefs.NOTCH_TOUCH_AREA_DP,
            Prefs.NOTCH_TOUCH_AREA_MIN_DP, Prefs.NOTCH_TOUCH_AREA_MAX_DP, prefs.notchTouchAreaDp)
        val c = hig.section(column, "Sidepill")
        // Sidepill = island rotated (1.4.21): minimum/maximum
        // length, Height (thickness = island compact height, no
        // separate width slider anymore) and camera margin edit
        // the same keys as the Size page island controls.
        pillLengthSliders(c, "Sidepill")
        pillSharedSliders(c, "Sidepill")
        slider(c, "Roundness", Prefs.ROUNDNESS, 0f, 100f, 100f, "%")
        val m = hig.section(column, "Motion")
        slider(m, "Animation speed", Prefs.ANIM_SPEED, 50f, 200f, 100f, "%")
        val dot = hig.section(column, "Privacy Dot")
        slider(dot, "Sideways", Prefs.PRIVACY_DOT_OFFSET_X, -40f, 40f, 0f, " dp")
        slider(dot, "Down", Prefs.PRIVACY_DOT_OFFSET_Y, -40f, 40f, 0f, " dp")
        slider(dot, "Size", Prefs.PRIVACY_DOT_SIZE, 4f, 14f, 7f, " dp")
    }

    private fun lookPopups() {
        val pop = hig.section(column, "Pop-ups")
        pop.add(hig.segmented("Width", listOf("Narrow", "Standard", "Wide"), prefs.popupWidth) {
            prefs.setInt(Prefs.POPUP_WIDTH, it); onPreviewChange(Prefs.POPUP_WIDTH)
        })
        sw(pop, "Larger text", Prefs.POPUP_LARGE_TEXT, false)
    }

    private fun lookFit() {
        val fit = hig.section(column, "Fit", "Calibrate shows the resting island in red.")
        sw(fit, "Calibrate", Prefs.CALIBRATE, false)
        slider(fit, "Camera hole size", Prefs.HOLE_ADJUST, -20f, 30f, 0f, " px")
        slider(fit, "Move sideways", Prefs.OFFSET_X, -60f, 60f, 0f, " dp")
        slider(fit, "Move down", Prefs.OFFSET_Y, -20f, 40f, 0f, " dp")
        val dot = hig.section(column, "Privacy Dot")
        slider(dot, "Sideways", Prefs.PRIVACY_DOT_OFFSET_X, -40f, 40f, 0f, " dp")
        slider(dot, "Down", Prefs.PRIVACY_DOT_OFFSET_Y, -40f, 40f, 0f, " dp")
        slider(dot, "Size", Prefs.PRIVACY_DOT_SIZE, 4f, 14f, 7f, " dp")
    }

    private fun check() = hig.text("✓", Hig.Style.HEADLINE, hig.blue)

    /** When nothing is running (2.4, GitHub issue #1): hidden, just the camera, or the info pill with two items you choose. */
    private fun idle() {
        val style = prefs.idleStyle
        val s = hig.section(column, "When Idle")
        com.mahdiwafy.capsule.core.IdleInfo.Style.entries.reversed().forEach { st ->
            s.add(hig.row(st.label, trailing = if (st == style) check() else null, onClick = {
                prefs.setIdleStyle(st); onPreviewChange(Prefs.IDLE_STYLE); build(PAGE_LOOK_IDLE)
            }).apply { contentDescription = st.label + if (st == style) ", selected" else "" })
        }
        if (style == com.mahdiwafy.capsule.core.IdleInfo.Style.INFO) {
            val items = hig.section(column, "Info pill")
            fun pick(left: Boolean) {
                val all = com.mahdiwafy.capsule.core.IdleInfo.Item.entries
                val cur = if (left) prefs.idleLeft else prefs.idleRight
                Sheet.choices(a, if (left) "Left" else "Right", all.map { it.label }, all.indexOf(cur)) { i ->
                    prefs.setIdleItem(left, all[i]); onPreviewChange(null); build(PAGE_LOOK_IDLE)
                }
            }
            items.add(hig.nav("Left", value = prefs.idleLeft.label) { pick(true) })
            items.add(hig.nav("Right", value = prefs.idleRight.label) { pick(false) })
        }
    }

    // ---- What shows ----
    private fun shows() {
        val s = hig.section(column, "Show")
        sw(s, "Messages", Prefs.F_MESSAGES, true)
        sw(s, "Now playing", Prefs.F_MEDIA, true)
        sw(s, "Calls", Prefs.F_CALLS, true)
        sw(s, "Timers", Prefs.F_TIMERS, true)
        sw(s, "Navigation", Prefs.F_NAV, true)
        sw(s, "Progress", Prefs.F_PROGRESS, true)
        sw(s, "Live updates", Prefs.F_LIVE, true)
        sw(s, "Payments", Prefs.F_PAYMENTS, true)
        sw(s, "Recording", Prefs.F_RECORDING, true)
        sw(s, "Other notifications", Prefs.F_ALL, true)
        val sys = hig.section(column, "System")
        sw(sys, "System glimpses", Prefs.F_SYSTEM, true)
        sw(sys, "Connectivity", Prefs.CONNECTIVITY, true)
        sw(sys, "Camera & mic dots", Prefs.F_PRIVACY_DOTS, true)
        sw(sys, "Unlock animation", Prefs.UNLOCK_ANIM, true)
    }

    // ---- Behaviour ----
    private fun behaviour() {
        val s = hig.section(column, "Tap")
        sw(s, "Tap to preview", Prefs.TAP_PREVIEW, true)
        sw(s, "Pop open", Prefs.PEEK, true, "New messages and calls")
        slider(s, "Preview time", Prefs.PEEK_SECONDS, 2f, 10f, 5f, " s")
        slider(s, "Pill time", Prefs.PILL_SECONDS, 0f, 15f, 6f, " s")
        s.add(hig.segmented("Haptics", listOf("Off", "Soft", "Normal", "Strong"), prefs.hapticIntensity) { level ->
            prefs.setHapticIntensity(level)
            Haptics.play(a, Haptics.Moment.TAP, level) // no rebuild: thumb glides
        })
        val sh = hig.section(column, "Shake",
            "One sideways flick. Screen on and unlocked only. " +
            "Tap the speaker icon in the volume pill to cycle Ring, Vibrate and Silent.")
        sw(sh, "Shake for volume", Prefs.SHAKE_VOLUME, true)
        sh.add(hig.segmented("Sensitivity", listOf("Hard", "Normal", "Light"),
            (prefs.shakeSensitivity - 1).coerceIn(0, 2)) {
            prefs.setInt(Prefs.SHAKE_SENSITIVITY, it + 1) // no rebuild: thumb glides
        })
        // Exactly three shake-for-volume variants, in Wafy's order.
        val volumeStyles = listOf(
            com.mahdiwafy.capsule.core.VolumeLogic.Style.SYSTEM,
            com.mahdiwafy.capsule.core.VolumeLogic.Style.DYNAMIC_ISLAND,
            com.mahdiwafy.capsule.core.VolumeLogic.Style.PANEL)
        sh.add(hig.segmented("Volume slider style",
            listOf("System", "Dynamic Island", "Panel"),
            volumeStyles.indexOf(prefs.volumeSliderStyle).coerceAtLeast(0)) {
            prefs.setVolumeSliderStyle(volumeStyles[it]); onPreviewChange(Prefs.VOLUME_SLIDER_STYLE)
        })
        // Volume step (1.4.38): System = one stream step (old
        // feel, default); percent steps quantize drag + tap-step
        // on media and in-call sliders alike.
        val stepChoices = com.mahdiwafy.capsule.core.VolumeLogic.STEP_CHOICES
        sh.add(hig.segmented("Volume step",
            listOf("System", "1%", "2%", "5%", "10%"),
            stepChoices.indexOf(prefs.volumeStepPercent).coerceAtLeast(0)) {
            prefs.setVolumeStepPercent(stepChoices[it])
            onPreviewChange(Prefs.VOLUME_STEP_PERCENT)
        })
        shakeTraceRows(sh)
        val h = hig.section(column, "Hide")
        sw(h, "Message text on lock screen", Prefs.PRIVACY_LOCK, true)
        sw(h, "While its app is open", Prefs.HIDE_FG_APP, true)
        sw(h, "In landscape", Prefs.HIDE_LANDSCAPE, false)
        sw(h, "In full-screen apps", Prefs.HIDE_FULLSCREEN, false, "Experimental")
    }

    /**
     * Shake trace recorder (1.4.38): 15 s of raw accelerometer +
     * detector verdict per sample, saved as CSV under
     * Android/data/com.mahdiwafy.capsule/files/shake-traces/
     * (ADB-pullable, shareable below) so missed flicks can be
     * calibrated from a real trace instead of guessed thresholds.
     */
    private fun shakeTraceRows(sh: Hig.Section) {
        val status = hig.text(
            if (shakeRecorder?.recording == true) "Recording…"
            else "Flick sideways a few times during the 15 s; " +
                "the count shows how many the detector caught.",
            Hig.Style.FOOTNOTE, hig.secondary, lines = 3).apply {
            setPadding(hig.dp(16), hig.dp(10), hig.dp(16), hig.dp(4))
        }
        sh.add(hig.action(
            if (shakeRecorder?.recording == true) "Stop recording"
            else "Record shake trace (15 s)") {
            val live = shakeRecorder
            if (live?.recording == true) { live.stop(); return@action }
            val recorder = com.mahdiwafy.capsule.core.ShakeTraceRecorder(
                a, prefs.shakeSensitivity,
                onUpdate = { remainingMs, detected, samples ->
                    shakeTraceStatus?.text =
                        "Recording… ${(remainingMs + 999) / 1000} s left · " +
                        "detected $detected · $samples samples. Keep flicking."
                },
                onDone = { file, detected, samples ->
                    shakeRecorder = null
                    toast(if (file != null)
                        "Trace saved: ${file.name} · detected $detected"
                    else "Trace recording failed")
                    build(PAGE_BEHAVIOUR)
                })
            shakeRecorder = recorder
            if (recorder.start()) build(PAGE_BEHAVIOUR)
            else { shakeRecorder = null; toast("No accelerometer on this phone") }
        })
        shakeTraceStatus = status
        sh.add(status)
        val traces = com.mahdiwafy.capsule.core.ShakeTraceRecorder.savedTraces(a)
        traces.take(3).forEach { file ->
            sh.add(hig.row(file.name,
                "Tap to share · ${(file.length() + 1023) / 1024} KB",
                onClick = { shareShakeTrace(file) }))
        }
    }

    private fun shareShakeTrace(file: java.io.File) {
        try {
            val uri = androidx.core.content.FileProvider.getUriForFile(
                a, "${a.packageName}.fileprovider", file)
            a.startActivity(Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            })
        } catch (e: Exception) { toast("Couldn't share trace: ${e.message}") }
    }

    // ---- Apps ----
    private fun apps() {
        val pkgs = prefs.seenApps().toList().map { it to NotificationParser.appLabel(a, it) }.sortedBy { it.second.lowercase() }
        if (pkgs.isEmpty()) { hig.note(column, "Apps appear after their first notification."); return }
        val blocked = prefs.blockedApps().toMutableSet()
        val s = hig.section(column, "Allowed")
        pkgs.forEach { (pkg, label) ->
            s.add(hig.row(label, leading = hig.iconView(NotificationParser.appIcon(a, pkg), 30),
                trailing = hig.switch(pkg !in blocked, label) { on ->
                    if (on) blocked -= pkg else blocked += pkg; prefs.setBlocked(blocked)
                }))
        }
    }

    // ---- Island tools ----
    // poni34: one page only. Weather + next agenda are always on the panel;
    // below them a single grid of tools that quick settings doesn't already
    // provide (max ToolLayout.MAX, so it always fits one screen).
    private fun tools() {
        val ids = prefs.tools
        val s = hig.section(column, "Panel", "Weather and agenda are always shown. Max ${ToolLayout.MAX} tools.")
        if (ids.isEmpty()) s.add(hig.row("No tools", titleColor = hig.secondary))
        ids.forEachIndexed { i, id ->
            val (label, icon, tint) = toolLabelIcon(id)
            val btns = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
            fun btn(res: Int, desc: String, enabled: Boolean, f: () -> Unit) = btns.addView(ImageButton(a).apply {
                setImageResource(res); contentDescription = "$desc $label"; isEnabled = enabled; alpha = if (enabled) 1f else 0.3f
                setColorFilter(hig.blue); setBackgroundColor(0); setOnClickListener { f() }
            }, LinearLayout.LayoutParams(hig.dp(44), hig.dp(48)))
            btn(R.drawable.ic_up, "Move up", i > 0) { prefs.tools = ToolLayout.move(ids, i, i - 1); build(PAGE_TOOLS) }
            btn(R.drawable.ic_down, "Move down", i < ids.size - 1) { prefs.tools = ToolLayout.move(ids, i, i + 1); build(PAGE_TOOLS) }
            btn(R.drawable.ic_close, "Remove", true) { prefs.tools = ids - id; build(PAGE_TOOLS) }
            val lead = if (tint) hig.tile(iconRes(id), Hig.Tile.INDIGO) else hig.iconView(icon, 30)
            s.add(hig.row(label, leading = lead, trailing = btns))
        }
        val add = hig.section(column)
        add.add(hig.action("Add Tool") { addToolDialog() })
        add.add(hig.action("Add App") { addAppDialog() })
        add.add(hig.action("Reset", destructive = true) { prefs.sp.edit().remove(Prefs.TOOLS).apply(); build(PAGE_TOOLS) })
    }

    private fun iconRes(id: String) = ToolCatalog.def(id)?.icon ?: R.drawable.ic_apps

    private fun toolLabelIcon(id: String): Triple<String, android.graphics.drawable.Drawable?, Boolean> =
        if (ToolCatalog.isApp(id)) {
            val pkg = ToolCatalog.appPackage(id)
            Triple(NotificationParser.appLabel(a, pkg), NotificationParser.appIcon(a, pkg), false)
        } else Triple(ToolCatalog.def(id)?.label ?: id, null, true)

    private fun addToolDialog() {
        if (prefs.tools.size >= ToolLayout.MAX) { toast("Panel full — remove a tool first"); return }
        val current = prefs.tools.toSet()
        val available = ToolCatalog.builtIn.filter { it.id !in current }
            .map { it.id to "${it.label}  ·  ${it.category}" }
        if (available.isEmpty()) { toast("All tools added"); return }
        val checked = BooleanArray(available.size)
        Sheet.multiChoices(a, "Add Tools", available.map { it.second }, checked, doneLabel = "Add") { result ->
            prefs.tools = prefs.tools + available.filterIndexed { i, _ -> result[i] }.map { it.first }
            build(PAGE_TOOLS)
        }
    }

    private fun addAppDialog() {
        if (prefs.tools.size >= ToolLayout.MAX) { toast("Panel full — remove a tool first"); return }
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = a.packageManager.queryIntentActivities(intent, 0)
            .map { it.activityInfo.packageName to it.loadLabel(a.packageManager).toString() }
            .filter { it.first != a.packageName }.distinctBy { it.first }.sortedBy { it.second.lowercase() }
        Sheet.choices(a, "Add App", apps.map { it.second }) { i ->
            prefs.tools = prefs.tools + (ToolCatalog.APP_PREFIX + apps[i].first); build(PAGE_TOOLS)
        }
    }

    // ---- Inbox ----
    private fun inbox() {
        val s = hig.section(column, footer = "Encrypted on this phone.")
        sw(s, "Keep notifications", Prefs.INBOX_ENABLED, true)
        slider(s, "Keep for", Prefs.INBOX_DAYS, 1f, 30f, 7f, " days")
        val o = hig.section(column)
        o.add(hig.action("Open Inbox") { a.startActivity(Intent(a, com.mahdiwafy.capsule.InboxActivity::class.java)) })
    }

    // ---- Smart Inbox ----
    private fun smart() {
        // Smart Inbox needs an on-device AI plugin; external modules are retired in this
        // build (poni26), so the toggles stay but nothing runs until an internal AI plugin lands.
        // No live-looking toggles for a feature that cannot run: they used to
        // flip, persist, and do nothing.
        val s = hig.section(column)
        s.add(hig.row("Unavailable", "Needs an on-device AI plugin",
            hig.tile(R.drawable.ic_spark, Hig.Tile.PURPLE)))
    }

    // ---- Duplicate pop-ups ----
    private fun popups() {
        val rec = hig.section(column, "Banners", "Turn off \"Pop-up\" per app; Capsule replaces it.")
        rec.add(hig.action("Per App…") { popupSettingsDialog() })
        rec.add(hig.action("Copy ADB: All Apps") {
            a.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(
                android.content.ClipData.newPlainText("adb", "adb shell settings put global heads_up_notifications_enabled 0"))
            toast("Copied — run via ADB")
        })
        rec.add(hig.action("Copy ADB: Restore") {
            a.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(
                android.content.ClipData.newPlainText("adb", "adb shell settings put global heads_up_notifications_enabled 1"))
            toast("Copied — run via ADB")
        })
        // Built-in live activities (Samsung Now Bar / ongoing chip) duplicate the island,
        // and the call chip has no Settings toggle on One UI 8, so offer ADB commands.
        // icon_blacklist=ongoing_activity hides the status-bar chip (community-verified on
        // One UI 7/8); the per-app key_now_bar_* keys mirror the Now Bar settings toggles.
        val nowBarApps = listOf(
            "com_samsung_android_incallui", "com_samsung_android_dialer", "com_whatsapp",
            "com_samsung_android_app_clock", "servicebox_music",
        )
        fun nowBarKeys(value: String?) = nowBarApps.flatMap { app ->
            listOf("secure", "system").map { ns ->
                if (value == null) "adb shell settings delete $ns key_now_bar_$app"
                else "adb shell settings put $ns key_now_bar_$app $value"
            }
        }
        fun copyAdb(label: String, commands: List<String>, toastMsg: String) =
            hig.action(label) {
                a.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(
                    android.content.ClipData.newPlainText("adb", commands.joinToString("; ")))
                toast(toastMsg)
            }
        val nb = hig.section(column, "Samsung Now Bar",
            "Check icon_blacklist first — replacing it drops your hidden icons. Restart after.")
        nb.add(copyAdb("Copy ADB: Check icon_blacklist",
            listOf("adb shell settings get secure icon_blacklist"),
            "Copied. If it prints a list (not none/null), append ,ongoing_activity to that list instead of replacing it."))
        nb.add(copyAdb("Copy ADB: Turn Off All",
            listOf(
                "adb shell settings put global heads_up_notifications_enabled 0",
                "adb shell settings put system edge_lighting 0",
                "adb shell settings put secure icon_blacklist ongoing_activity",
                "adb shell settings put secure now_bar_aod_enabled 0",
                "adb shell settings put system now_bar_aod_enabled 0",
                "adb shell settings put secure enable_notification_nowbar_test 0",
            ) + nowBarKeys("0"),
            "Copied — run via ADB, then restart"))
        nb.add(copyAdb("Copy ADB: Restore All",
            listOf(
                "adb shell settings put global heads_up_notifications_enabled 1",
                "adb shell settings put system edge_lighting 1",
                "adb shell settings delete secure icon_blacklist",
                "adb shell settings put secure now_bar_aod_enabled 1",
                "adb shell settings put system now_bar_aod_enabled 1",
            ) + nowBarKeys(null),
            "Copied. Run it from a computer with USB debugging on, then restart the phone."))
        nb.add(copyAdb("Copy ADB: Call Chip Only",
            listOf("com_samsung_android_incallui", "com_samsung_android_dialer", "com_whatsapp").flatMap { app ->
                listOf("secure", "system").map { ns -> "adb shell settings put $ns key_now_bar_$app 0" }
            },
            "Copied (experimental: Samsung does not document this key; if the chip stays, use the all-off command above)."))
        nb.add(copyAdb("Copy ADB: Restore Call Chip",
            listOf("com_samsung_android_incallui", "com_samsung_android_dialer", "com_whatsapp").flatMap { app ->
                listOf("secure", "system").map { ns -> "adb shell settings delete $ns key_now_bar_$app" }
            },
            "Copied. Run it from a computer with USB debugging on."))
        val adv = hig.section(column, "Advanced", "Chosen apps leave the shade. Calls never move.")
        adv.add(hig.action("Move into Capsule…") { moveAppsDialog() })
    }

    private fun seenAppsSorted() = prefs.seenApps().toList().map { it to NotificationParser.appLabel(a, it) }.sortedBy { it.second.lowercase() }

    private fun popupSettingsDialog() {
        val apps = seenAppsSorted()
        if (apps.isEmpty()) { toast("No apps yet"); return }
        Sheet.choices(a, "Turn Off Pop-ups", apps.map { it.second }) { i ->
            toast("Turn off Pop-up on the next screen")
            Setup.tryStart(a, Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, apps[i].first),
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${apps[i].first}")))
        }
    }

    private fun moveAppsDialog() {
        val apps = seenAppsSorted()
        if (apps.isEmpty()) { toast("No apps yet"); return }
        val chosen = prefs.moveApps()
        val checked = BooleanArray(apps.size) { apps[it].first in chosen }
        Sheet.multiChoices(a, "Move into Capsule", apps.map { it.second }, checked, doneLabel = "Save") { result ->
            prefs.setMoveApps(apps.filterIndexed { i, _ -> result[i] }.map { it.first }.toSet())
        }
    }

    // ---- Gestures ----
    private fun gestures() {
        val s = hig.section(column, "Activity")
        listOf("Tap" to "Preview", "Long-press / swipe down" to "Expand",
            "Swipe up / sideways" to "Shrink", "Tap side bubble" to "Switch activity")
            .forEach { (g, d) -> s.add(hig.row(g, d)) }
        val e = hig.section(column, "Empty Capsule")
        listOf("Long-press" to "Tools panel", "Swipe down" to "Inbox", "Tap" to "Restore activities")
            .forEach { (g, d) -> e.add(hig.row(g, d)) }
    }

    // ---- Diagnostics ----
    private fun diagnostics() {
        val acts = IslandRepository.activities.value.values
        val d = IslandDebug
        val rows = listOf(
            "Accessibility running" to IslandAccessibilityService.running.toString(),
            "Listener connected" to IslandNotificationListener.connected.toString(),
            "Overlay attached" to d.overlayAttached.toString(),
            "Island mode" to d.mode, "Hidden because" to d.hiddenReason,
            "Status bar (overlay)" to d.statusBarReported.toString(), "Foreground app" to d.foreground,
            "Last peek" to d.lastPeek, "Last notification" to d.lastNotification, "Geometry" to d.geometry,
            "Plugins" to ModuleRegistry.summary(),
            "Activities (${acts.size})" to acts.joinToString { it.kind.name + ":" + it.title }.ifEmpty { "none" },
            "Phone" to "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} · Android ${android.os.Build.VERSION.RELEASE}",
        )
        val s = hig.section(column)
        rows.forEach { (k, v) -> s.add(hig.row(k, v.toString())) }
        val c = hig.section(column)
        c.add(hig.action("Copy") {
            a.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(
                android.content.ClipData.newPlainText("diagnostics", rows.joinToString("\n") { "${it.first}: ${it.second}" }))
            toast("Copied")
        })
        c.add(hig.action("Refresh") { build(PAGE_DIAGNOSTICS) })
    }

    companion object {
        const val PAGE_LOOK = "look"; const val PAGE_SHOWS = "shows"; const val PAGE_BEHAVIOUR = "behaviour"; const val PAGE_APPS = "apps"
        const val PAGE_LOOK_THEME = "look_theme"; const val PAGE_LOOK_IDLE = "look_idle"
        const val PAGE_LOOK_SIZE = "look_size"; const val PAGE_LOOK_LANDSCAPE = "look_landscape"
        const val PAGE_LOOK_POPUPS = "look_popups"; const val PAGE_LOOK_FIT = "look_fit"
        const val PAGE_TOOLS = "tools"; const val PAGE_INBOX = "inbox"; const val PAGE_SMART = "smart"; const val PAGE_POPUPS = "popups"
        const val PAGE_GESTURES = "gestures"; const val PAGE_DIAGNOSTICS = "diagnostics"
        val TITLES = mapOf(PAGE_LOOK to "Look", PAGE_LOOK_THEME to "Theme", PAGE_LOOK_IDLE to "When Idle",
            PAGE_LOOK_SIZE to "Size", PAGE_LOOK_LANDSCAPE to "Landscape", PAGE_LOOK_POPUPS to "Pop-ups",
            PAGE_LOOK_FIT to "Fit", PAGE_SHOWS to "Content", PAGE_BEHAVIOUR to "Behaviour", PAGE_APPS to "Apps",
            PAGE_TOOLS to "Tools", PAGE_INBOX to "Inbox", PAGE_SMART to "Smart Inbox", PAGE_POPUPS to "Pop-ups",
            PAGE_GESTURES to "Gestures", PAGE_DIAGNOSTICS to "Diagnostics")
    }
}
