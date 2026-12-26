package com.mahdiwafy.capsule

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.mahdiwafy.capsule.core.IslandRepository
import com.mahdiwafy.capsule.core.Prefs
import com.mahdiwafy.capsule.core.UpdateChecker
import com.mahdiwafy.capsule.screens.UpdateUi
import com.mahdiwafy.capsule.core.modules.ModuleRegistry
import com.mahdiwafy.capsule.screens.IslandTab
import com.mahdiwafy.capsule.screens.ModulesTab
import com.mahdiwafy.capsule.screens.SettingsTab
import com.mahdiwafy.capsule.screens.Setup
import com.mahdiwafy.capsule.screens.Tab
import com.mahdiwafy.capsule.ui.hig.Hig
import com.mahdiwafy.capsule.ui.hig.TabBar
import kotlinx.coroutines.launch

/** Three tabs (Apple HIG): Island · Plugins · Settings. First run goes through OnboardingActivity. */
class MainActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_TAB = "tab"
        const val EXTRA_MODULE = "module"
        const val EXTRA_UPDATE = "update"
        const val TAB_ISLAND = 0; const val TAB_MODULES = 1; const val TAB_SETTINGS = 2
    }

    private lateinit var hig: Hig
    private lateinit var content: FrameLayout
    private lateinit var bar: TabBar
    private lateinit var island: IslandTab
    private lateinit var modules: ModulesTab
    private lateinit var settings: SettingsTab
    private val tabs = mutableListOf<Tab>()
    private var current = TAB_ISLAND

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hig = Hig(this)
        // First run: existing users who already granted everything skip onboarding.
        if (!OnboardingActivity.done(this)) {
            if (Setup.ready(this)) Prefs(this).set(OnboardingActivity.PREF_DONE, true)
            else startActivity(Intent(this, OnboardingActivity::class.java))
        }
        ModuleRegistry.start(this)
        // 1.4.45: foreground entry point — (re)start the shake
        // foreground service if enabled (background starts can be
        // refused by Android 12+, opening the app always works).
        com.mahdiwafy.capsule.service.ShakeForegroundService.sync(this)
        island = IslandTab(this, hig); modules = ModulesTab(this, hig); settings = SettingsTab(this, hig)
        tabs += listOf(island, modules, settings)

        // Floating pill navbar over full-height content (1.1.0).
        val root = FrameLayout(this).apply { setBackgroundColor(hig.bg) }
        content = FrameLayout(this)
        root.addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        bar = TabBar(hig, listOf("Island" to R.drawable.ic_tab_island, "Plugins" to R.drawable.ic_tab_modules, "Settings" to R.drawable.ic_tab_settings)) { show(it) }
        root.addView(bar, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            android.view.Gravity.BOTTOM).apply {
            leftMargin = hig.dp(20); rightMargin = hig.dp(20); bottomMargin = hig.dp(14)
        })
        setContentView(root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, i ->
            val b = i.getInsets(WindowInsetsCompat.Type.systemBars())
            content.setPadding(0, b.top, 0, 0)
            (bar.layoutParams as FrameLayout.LayoutParams).bottomMargin = hig.dp(14) + b.bottom
            bar.requestLayout(); i
        }
        current = savedInstanceState?.getInt(EXTRA_TAB) ?: intent.getIntExtra(EXTRA_TAB, TAB_ISLAND)
        intent.getStringExtra(EXTRA_MODULE)?.let { modules.focusPkg = it }
        show(current)

        // Keep the live preview and module cards current.
        // Refreshes are merged (modules, tools and tiles often change together) and never rescan.
        lifecycleScope.launch { IslandRepository.activities.collect { if (current == TAB_ISLAND) island.refreshPreview() } }
        lifecycleScope.launch { ModuleRegistry.modules.collect { if (current == TAB_MODULES) refreshSoon() } }
        lifecycleScope.launch { ModuleRegistry.tools.collect { if (current == TAB_MODULES) refreshSoon() } }
        lifecycleScope.launch { ModuleRegistry.tiles.collect { if (current == TAB_ISLAND) refreshSoon() } }
        maybeCheckForUpdate()
        if (intent.getBooleanExtra(EXTRA_UPDATE, false)) showUpdateNotice()
    }

    /** Once a day on open (battery-first, no background work); silent unless newer. */
    private fun maybeCheckForUpdate() {
        if (android.os.Build.FINGERPRINT.contains("robolectric", ignoreCase = true)) return
        UpdateChecker.pending(this)?.let { bar.badge(TAB_SETTINGS, "1") }
        UpdateChecker.checkAsync(this, force = false) { r ->
            if (isFinishing) return@checkAsync
            if (r is UpdateChecker.Result.Available) {
                bar.badge(TAB_SETTINGS, "1")
                UpdateChecker.notifyIfNew(this, r.release)
                UpdateUi.showAvailable(this, r.release)
                if (current == TAB_SETTINGS) settings.refresh()
            } else if (UpdateChecker.pending(this) == null) {
                bar.badge(TAB_SETTINGS, null)
            }
        }
    }

    private fun showUpdateNotice() {
        UpdateChecker.pending(this)?.let { UpdateUi.showAvailable(this, it) }
    }

    private var refreshPending = false
    private fun refreshSoon() {
        if (refreshPending) return
        refreshPending = true
        content.post { refreshPending = false; if (!isFinishing) refreshCurrent() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(EXTRA_MODULE)?.let { modules.focusPkg = it }
        if (intent.hasExtra(EXTRA_TAB)) show(intent.getIntExtra(EXTRA_TAB, current))
        if (intent.getBooleanExtra(EXTRA_UPDATE, false)) showUpdateNotice()
    }

    override fun onSaveInstanceState(outState: Bundle) { super.onSaveInstanceState(outState); outState.putInt(EXTRA_TAB, current) }

    override fun onResume() {
        super.onResume()
        // Pick up plugin/permission changes made while we were away.
        // Skip the rebuild if show() just refreshed (onCreate -> onResume
        // used to rebuild the whole page twice before first paint).
        ModuleRegistry.rescan()
        if (System.currentTimeMillis() - lastRefreshAt > 800) refreshCurrent()
        bar.badge(TAB_ISLAND, if (!Setup.ready(this)) "!" else null)
        if (UpdateChecker.pending(this) != null) bar.badge(TAB_SETTINGS, "1")
    }

    private var lastRefreshAt = 0L
    private fun refreshCurrent() {
        lastRefreshAt = System.currentTimeMillis()
        tabs[current].refresh()
    }

    private fun show(i: Int) {
        val target = i.coerceIn(0, 2)
        val first = content.childCount == 0
        val changed = target != current || first
        current = target
        content.removeAllViews()
        content.addView(tabs[current].root)
        // Touch response first: pill glide + page settle start on this
        // frame. refresh() rebuilds the whole page (removeAllViews +
        // re-create every row) — running it synchronously here blocked
        // the first animation frames and made tab taps feel dead.
        bar.select(current)
        if (changed) hig.settle(tabs[current].root, fromY = 6)
        if (first) refreshCurrent()
        else content.post { if (!isFinishing) refreshCurrent() }
    }

    /** Called by the Island tab once it knows the unread count. */
    fun setIslandBadge(unread: Int) = bar.badge(TAB_ISLAND, island.badge(unread))
}

/** Phone maker detection for keep-alive guidance. Component names are best-effort; we fall back to App info. */
enum class Brand(val label: String, val slug: String, val autostart: ComponentName?) {
    XIAOMI("Xiaomi / Redmi / POCO (HyperOS, MIUI)", "xiaomi", null),
    SAMSUNG("Samsung (One UI)", "samsung", ComponentName("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity")),
    ONEPLUS("OnePlus (OxygenOS)", "oneplus", ComponentName("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity")),
    OPPO("OPPO / realme (ColorOS, realme UI)", "oppo", ComponentName("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity")),
    VIVO("vivo / iQOO (Funtouch OS, OriginOS)", "vivo", ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity")),
    HUAWEI("Huawei / Honor", "huawei", null),
    MOTOROLA("Motorola", "motorola", null),
    GOOGLE("Google Pixel", "google", null),
    OTHER("Android", "", null);

    companion object {
        fun detect(): Brand = when (android.os.Build.MANUFACTURER.lowercase()) {
            "xiaomi", "redmi", "poco" -> XIAOMI
            "samsung" -> SAMSUNG
            "oneplus" -> ONEPLUS
            "oppo", "realme" -> OPPO
            "vivo", "iqoo" -> VIVO
            "huawei", "honor" -> HUAWEI
            "motorola" -> MOTOROLA
            "google" -> GOOGLE
            else -> OTHER
        }
    }
}
