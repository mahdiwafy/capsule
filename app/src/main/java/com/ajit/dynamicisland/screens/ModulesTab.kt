package com.ajit.dynamicisland.screens

import android.view.View
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import com.ajit.dynamicisland.core.modules.ModuleInfo
import com.ajit.dynamicisland.core.modules.ModuleRegistry
import com.ajit.dynamicisland.ui.hig.Hig

/**
 * Tab 2: the built-in plugins. One card each — on/off, permission state, its shortcuts,
 * and a tap through to its host-rendered settings page. No separate apps to install.
 */
class ModulesTab(private val a: AppCompatActivity, private val hig: Hig) : Tab {
    private val page = hig.page("Plugins", "Built into this app. Each one adds cards and shortcuts to your island.")
    override val root: View get() = page.root
    private val dynamic = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
    /** When set, scroll to this plugin's card on the next refresh. */
    var focusPkg: String? = null

    init { page.column.addView(dynamic, hig.mp()) }

    override fun refresh() {
        dynamic.removeAllViews()
        var focusView: View? = null
        ModuleRegistry.modules.value.forEach { m ->
            val v = card(m); if (m.pkg == focusPkg) focusView = v
        }
        hig.note(dynamic, "Plugins are part of Dynamic Island — nothing extra to install. " +
            "Calendar reads the calendars already on this phone; Weather uses Open-Meteo with no account or key.")
        focusView?.let { v -> page.scroll.post { page.scroll.smoothScrollTo(0, v.top) } }
        focusPkg = null
    }

    private fun card(m: ModuleInfo): View {
        val s = hig.section(dynamic)
        val missing = m.permissions.filter { !it.granted && !it.optional }
        val status = when {
            !m.approved -> "Off"
            missing.isNotEmpty() -> "Needs ${missing.joinToString(", ") { it.label.lowercase() }} permission"
            else -> "On"
        }
        s.add(hig.row(m.label, status, hig.iconView(m.icon, 40), chevron = true,
            onClick = { ModuleRegistry.openModule(a, m) }))
        if (m.description.isNotBlank())
            s.add(hig.text(m.description, Hig.Style.SUBHEAD, hig.secondary)
                .apply { setPadding(hig.dp(16), hig.dp(10), hig.dp(16), hig.dp(10)) })
        if (m.approved) {
            val tools = ModuleRegistry.tools.value.filter { it.pkg == m.pkg }
            if (tools.isNotEmpty()) {
                val links = mutableListOf<View>()
                tools.forEach { t -> links += hig.pill(t.label, filled = links.isEmpty()) { ModuleRegistry.toolTapped(t.fullId) } }
                s.add(hig.flow(links))
            }
        } else {
            s.add(hig.action("Turn on") { ModuleRegistry.setApproved(m.pkg, true); refresh() })
        }
        return s.container
    }
}
