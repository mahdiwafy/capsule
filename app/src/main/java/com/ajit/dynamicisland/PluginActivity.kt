package com.ajit.dynamicisland

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.ajit.dynamicisland.core.modules.ModuleRegistry
import com.ajit.dynamicisland.core.plugins.IslandPlugin
import com.ajit.dynamicisland.core.plugins.PluginPrefs
import com.ajit.dynamicisland.core.plugins.PluginSetting
import com.ajit.dynamicisland.ui.hig.Hig
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * One internal plugin's page, rendered by the host from the plugin's declarative schema:
 * on/off, its permissions (with why), then its settings. Plugins don't ship their own
 * settings screens anymore.
 */
class PluginActivity : AppCompatActivity() {
    companion object { const val EXTRA_PLUGIN = "plugin" }

    private lateinit var hig: Hig
    private lateinit var column: LinearLayout
    private var plugin: IslandPlugin? = null

    private var askedPermission: String? = null
    private val askPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        ModuleRegistry.rescan() // let the plugin re-publish now that it may read its data
        render()
        // Denied for good ("don't ask again"): relaunching the request does
        // nothing at all, so offer the system settings page instead of a dead row.
        val perm = askedPermission
        if (!granted && perm != null && !shouldShowRequestPermissionRationale(perm)) {
            MaterialAlertDialogBuilder(this).setTitle("Permission is off")
                .setMessage("Android won't ask again. You can allow it in system Settings for Dynamic Island.")
                .setPositiveButton("Open Settings") { _, _ ->
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:$packageName")))
                }.setNegativeButton("Not now", null).show()
        }
    }
    private val sliderHandler = Handler(Looper.getMainLooper())
    private var sliderPending: Runnable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ModuleRegistry.start(this)
        plugin = ModuleRegistry.plugin(intent.getStringExtra(EXTRA_PLUGIN).orEmpty())
        hig = Hig(this)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(hig.bg) }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            minimumHeight = hig.dp(48); setPadding(hig.dp(4), 0, 0, 0)
        }
        val back = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            minimumHeight = hig.dp(48); setPadding(hig.dp(4), 0, hig.dp(12), 0)
            addView(ImageView(this@PluginActivity).apply { setImageResource(R.drawable.ic_back); setColorFilter(hig.blue) },
                LinearLayout.LayoutParams(hig.dp(22), hig.dp(22)))
            addView(hig.text("Plugins", Hig.Style.BODY, hig.blue))
            isClickable = true; contentDescription = "Back"; setOnClickListener { finish() }
        }
        bar.addView(back)
        root.addView(bar, hig.mp())
        val page = hig.page(plugin?.name ?: "Plugin", plugin?.description, topPad = 0)
        root.addView(page.root, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.column.addView(column, hig.mp())
        setContentView(root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, i ->
            val b = i.getInsets(WindowInsetsCompat.Type.systemBars()); v.setPadding(0, b.top, 0, b.bottom); i
        }
        render()
    }

    override fun onResume() {
        super.onResume()
        // Permission may have changed in system Settings while we were away.
        ModuleRegistry.rescan()
        render()
    }

    private fun prefs(p: IslandPlugin) =
        PluginPrefs(getSharedPreferences("plugin_${p.id}", Context.MODE_PRIVATE))

    private fun render() {
        val p = plugin ?: run { column.removeAllViews(); hig.note(column, "Plugin not found."); return }
        column.removeAllViews()
        val enabled = ModuleRegistry.isEnabled(p.id)

        val head = hig.section(column)
        head.add(hig.toggle(p.name, enabled, if (enabled) "On — part of this app" else "Off",
            p.iconRes, Hig.Tile.BLUE) { on -> ModuleRegistry.setApproved(p.id, on); render() })

        if (p.permissions.isNotEmpty()) {
            val s = hig.section(column, "Permissions")
            p.permissions.forEach { perm ->
                val granted = checkSelfPermission(perm.permission) == PackageManager.PERMISSION_GRANTED
                s.add(hig.row(perm.label, perm.why,
                    trailing = hig.status(granted, "Allowed", if (perm.optional) "Allow (optional)" else "Allow"),
                    onClick = if (granted) null else ({ askedPermission = perm.permission; askPermission.launch(perm.permission) })))
            }
        }

        val settings = p.settings(this)
        if (settings.isNotEmpty()) {
            val s = hig.section(column, "Settings")
            val pp = prefs(p)
            settings.forEach { setting -> s.add(row(p, pp, setting)) }
        }

        // From the plugin's own definitions, not only the running set: while the
        // plugin is off its tools section used to vanish, so the panel layout
        // could not be prepared (or cleaned up) until it was turned back on.
        if (p.tools.isNotEmpty()) {
            val s = hig.section(column, "Island tools",
                footer = if (enabled) null else "Shown in the panel once ${p.name} is on.")
            p.tools.forEach { t ->
                val fullId = ModuleRegistry.toolFullId(p.id, t.id)
                s.add(hig.toggle(t.label, ModuleRegistry.isToolShown(fullId), "Show in the island tools panel") { on ->
                    ModuleRegistry.setToolShown(fullId, on)
                })
            }
        }
    }

    private fun row(p: IslandPlugin, pp: PluginPrefs, setting: PluginSetting) = when (setting) {
        is PluginSetting.Toggle -> hig.toggle(setting.title, pp.bool(setting.key, setting.default),
            setting.subtitle, setting.iconRes, Hig.Tile.GREEN) { on ->
            pp.putBool(setting.key, on); ModuleRegistry.settingChanged(p.id, setting.key)
        }
        is PluginSetting.Slider -> hig.slider(setting.title, setting.from, setting.to,
            pp.int(setting.key, setting.default.toInt()).toFloat(), setting.step, setting.format) { v ->
            pp.putInt(setting.key, v.toInt())
            // Debounce: a drag fires per step, and listeners may query providers.
            sliderPending?.let { sliderHandler.removeCallbacks(it) }
            sliderPending = Runnable { ModuleRegistry.settingChanged(p.id, setting.key) }
                .also { sliderHandler.postDelayed(it, 250) }
        }
        is PluginSetting.Choice -> {
            val current = pp.string(setting.key, setting.default) ?: setting.default
            val label = setting.options.firstOrNull { it.first == current }?.second ?: current
            hig.row(setting.title, setting.subtitle, value = label, chevron = true) {
                MaterialAlertDialogBuilder(this).setTitle(setting.title)
                    .setItems(setting.options.map { it.second }.toTypedArray()) { _, i ->
                        pp.putString(setting.key, setting.options[i].first)
                        ModuleRegistry.settingChanged(p.id, setting.key); render()
                    }.show()
            }
        }
        is PluginSetting.MultiChoice -> {
            val selected = pp.stringSet(setting.key)
            val chosen = setting.options.filter { it.first in selected }
            val value = when {
                setting.options.isEmpty() -> "—"
                selected.isEmpty() -> "All"
                chosen.isEmpty() -> "${selected.size} unavailable"
                chosen.size == setting.options.size -> "All"
                else -> chosen.joinToString(", ") { it.second }
            }
            hig.row(setting.title, setting.subtitle, value = value, chevron = setting.options.isNotEmpty()) {
                if (setting.options.isEmpty()) return@row
                val checked = setting.options.map { it.first in selected }.toBooleanArray()
                MaterialAlertDialogBuilder(this).setTitle(setting.title)
                    .setMultiChoiceItems(setting.options.map { it.second }.toTypedArray(), checked) { _, i, on ->
                        checked[i] = on
                    }
                    .setPositiveButton("Done") { _, _ ->
                        pp.putStringSet(setting.key,
                            setting.options.filterIndexed { i, _ -> checked[i] }.map { it.first }.toSet())
                        ModuleRegistry.settingChanged(p.id, setting.key); render()
                    }
                    .setNeutralButton("All") { _, _ ->
                        pp.putStringSet(setting.key, emptySet())
                        ModuleRegistry.settingChanged(p.id, setting.key); render()
                    }
                    .setNegativeButton("Cancel", null).show()
            }
        }
        is PluginSetting.Action -> hig.row(setting.title, setting.subtitle,
            setting.iconRes?.let { hig.tile(it, Hig.Tile.BLUE) }, chevron = true) { setting.run(this) }
    }
}
