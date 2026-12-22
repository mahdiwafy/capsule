package com.ajit.dynamicisland.core.modules

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.ajit.dynamicisland.PluginActivity
import com.ajit.dynamicisland.core.Colors
import com.ajit.dynamicisland.core.IslandAction
import com.ajit.dynamicisland.core.IslandActivity
import com.ajit.dynamicisland.core.IslandRepository
import com.ajit.dynamicisland.core.Kind
import com.ajit.dynamicisland.core.Launcher
import com.ajit.dynamicisland.core.Prefs
import com.ajit.dynamicisland.core.plugins.InternalPlugins
import com.ajit.dynamicisland.core.plugins.IslandPlugin
import com.ajit.dynamicisland.core.plugins.PluginCard
import com.ajit.dynamicisland.core.plugins.PluginCardStyle
import com.ajit.dynamicisland.core.plugins.PluginHost
import com.ajit.dynamicisland.core.plugins.PluginPrefs
import com.ajit.dynamicisland.core.plugins.PluginTileData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Objects

/**
 * One internal plugin as the UI sees it. [pkg] is the plugin id ("calendar", "weather") —
 * plugins are part of this app now (poni26), there are no external module APKs anymore.
 */
data class ModuleInfo(
    val pkg: String,
    val label: String,
    val description: String,
    val approved: Boolean,   // enabled by the user
    val connected: Boolean,  // running right now
    val icon: Drawable? = null,
    val permissions: List<PluginPermissionState> = emptyList(),
)

data class PluginPermissionState(val label: String, val granted: Boolean, val optional: Boolean)

/** A plugin's tile on the Island tab. */
class ModuleTile(val pkg: String, val title: String, val text: String?, val icon: Drawable?,
                 val onTap: (() -> Unit)?, val actions: List<Pair<String, () -> Unit>>)

data class ModuleTool(val fullId: String, val pkg: String, val toolId: String, val label: String,
                      val icon: Drawable?, val activity: Class<*>? = null)

/**
 * Host for the internal plugins ([InternalPlugins]): starts the enabled ones, turns their
 * cards into island activities (same priority ladder as everything else), and publishes
 * their tools and tiles. Kept under the old name/API so the overlay and screens don't change.
 */
object ModuleRegistry {
    const val TOOL_PREFIX = "mod:"
    private const val MAX_CARDS_PER_PLUGIN = 3

    private val main = Handler(Looper.getMainLooper())
    private lateinit var app: Context
    private lateinit var prefs: Prefs
    private var started = false
    private val running = HashMap<String, Running>()

    private val _modules = MutableStateFlow<List<ModuleInfo>>(emptyList())
    val modules: StateFlow<List<ModuleInfo>> = _modules

    private val _tiles = MutableStateFlow<List<ModuleTile>>(emptyList())
    val tiles: StateFlow<List<ModuleTile>> = _tiles

    private val _tools = MutableStateFlow<List<ModuleTool>>(emptyList())
    val tools: StateFlow<List<ModuleTool>> = _tools

    private class Running(val plugin: IslandPlugin) {
        val cards = LinkedHashSet<String>()
        var tile: ModuleTile? = null
    }

    // Plugin on/off lives in its own prefs file so plugin code (e.g. the weather job,
    // which can run before the host starts) can read it without the registry.
    private fun pluginPrefs() = app.getSharedPreferences("plugins", Context.MODE_PRIVATE)
    fun isEnabled(id: String) = pluginPrefs().getBoolean("enabled_$id", true)
    private fun setEnabled(id: String, on: Boolean) =
        pluginPrefs().edit().putBoolean("enabled_$id", on).apply()

    /** Idempotent. Called by the island service and by settings screens. */
    fun start(ctx: Context) {
        if (!started) {
            app = ctx.applicationContext
            prefs = Prefs(app)
            started = true
            cleanStaleTools()
            seedToolsOnce()
        }
        sync()
    }

    fun stop() {
        if (!started) return
        running.values.toList().forEach { stopPlugin(it) }
        running.clear()
        publish()
    }

    /** Start enabled plugins, stop disabled ones, refresh what the UI shows. */
    fun rescan() {
        if (!started) return
        sync()
        // Permission may have just been granted: let running plugins re-publish.
        running.values.forEach { r -> runCatching { r.plugin.onRefresh() } }
    }

    private fun sync() {
        InternalPlugins.all.forEach { p ->
            val want = isEnabled(p.id)
            val r = running[p.id]
            if (want && r == null) startPlugin(p)
            if (!want && r != null) { stopPlugin(r); running.remove(p.id) }
        }
        publish()
    }

    private fun startPlugin(p: IslandPlugin) {
        val r = Running(p)
        running[p.id] = r
        runCatching { p.onStart(app, hostFor(r)) }
    }

    private fun stopPlugin(r: Running) {
        runCatching { r.plugin.onStop(app) }
        r.tile = null
        r.cards.toList().forEach { IslandRepository.remove(activityId(r.plugin.id, it)) }
        r.cards.clear()
    }

    fun setApproved(id: String, approved: Boolean) {
        setEnabled(id, approved)
        sync()
    }

    fun plugin(id: String): IslandPlugin? = InternalPlugins.byId(id)
    fun toolFullId(pluginId: String, toolId: String) = "$TOOL_PREFIX$pluginId/$toolId"

    /** A schema setting was changed on the plugin page: tell the plugin, refresh tiles/tools. */
    fun settingChanged(id: String, key: String) {
        running[id]?.let { r -> runCatching { r.plugin.onSettingChanged(key) } }
        publish()
    }

    // ------------------------------------------------------------------ tools layout

    /** Drop tool ids from the old external-module era (mod:<package>/...) that no longer exist. */
    private fun cleanStaleTools() {
        val valid = InternalPlugins.all.flatMap { p -> p.tools.map { "$TOOL_PREFIX${p.id}/${it.id}" } }.toSet()
        val layout = prefs.tools
        val cleaned = layout.filter { it != "digest" && (!it.startsWith(TOOL_PREFIX) || it in valid) } // digest: Smart Inbox tool, no AI plugin in this build
        if (cleaned != layout) prefs.tools = cleaned
    }

    /** First run with internal plugins: put their tools in the island tools panel. */
    private fun seedToolsOnce() {
        val sp = pluginPrefs()
        if (sp.getBoolean("tools_seeded", false)) return
        sp.edit().putBoolean("tools_seeded", true).apply()
        val ids = InternalPlugins.all.filter { isEnabled(it.id) }
            .flatMap { p -> p.tools.map { "$TOOL_PREFIX${p.id}/${it.id}" } }
        val layout = prefs.tools
        val add = ids.filter { it !in layout }
        if (add.isNotEmpty()) prefs.tools = add + layout
    }

    fun isToolShown(fullId: String) = fullId in prefs.tools
    fun setToolShown(fullId: String, shown: Boolean) {
        val layout = prefs.tools
        prefs.tools = if (shown) (if (fullId in layout) layout else layout + fullId) else layout - fullId
        publish()
    }

    fun tool(fullId: String): ModuleTool? = _tools.value.firstOrNull { it.fullId == fullId }

    /** A plugin tool's label/icon even while the plugin is off (it is built in, not "not connected"). */
    fun toolLabel(fullId: String): Pair<String, String>? {
        val rest = fullId.removePrefix(TOOL_PREFIX)
        val plugin = InternalPlugins.byId(rest.substringBefore('/')) ?: return null
        val def = plugin.tools.firstOrNull { it.id == rest.substringAfter('/', "") } ?: return null
        return def.label to plugin.name
    }

    fun pluginName(id: String): String = InternalPlugins.byId(id)?.name ?: id

    fun toolTapped(fullId: String) {
        val t = tool(fullId) ?: return
        if (t.activity != null) {
            Launcher.start(app, Intent(app, t.activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        running[t.pkg]?.let { r -> runCatching { r.plugin.onToolTapped(t.toolId) } }
    }

    /** Open the plugin's page (host-rendered settings from its schema). */
    fun openModule(ctx: Context, info: ModuleInfo) {
        ctx.startActivity(Intent(ctx, PluginActivity::class.java)
            .putExtra(PluginActivity.EXTRA_PLUGIN, info.pkg)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun openSettings(ctx: Context, info: ModuleInfo) = openModule(ctx, info)

    // ------------------------------------------------------------------ plugin host

    private fun hostFor(r: Running) = object : PluginHost {
        override val context: Context get() = app
        override val prefs = PluginPrefs(app.getSharedPreferences("plugin_${r.plugin.id}", Context.MODE_PRIVATE))
        override fun postCard(card: PluginCard) { main.post { if (running[r.plugin.id] === r) onCard(r, card) } }
        override fun removeCard(cardId: String) {
            main.post { r.cards.remove(cardId); IslandRepository.remove(activityId(r.plugin.id, cardId)) }
        }
        override fun postTile(tile: PluginTileData) { main.post { r.tile = tileOf(r.plugin, tile); publish() } }
        override fun removeTile() { main.post { r.tile = null; publish() } }
    }

    private fun tileOf(p: IslandPlugin, t: PluginTileData): ModuleTile {
        val tap = t.tapActivity?.let { cls -> { Launcher.start(app, Intent(app, cls).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
        val acts: List<Pair<String, () -> Unit>> = t.actions.take(2).map { a ->
            a.title to {
                when {
                    a.activity != null -> Launcher.start(app, Intent(app, a.activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    a.url != null -> Launcher.openUrl(app, a.url)
                    else -> running[p.id]?.let { r -> runCatching { r.plugin.onAction("__tile", a.id, null) } }
                }
            }
        }
        return ModuleTile(p.id, t.title.take(80), t.text?.take(120),
            t.iconRes?.let { ContextCompat.getDrawable(app, it) }, tap, acts)
    }

    private fun activityId(pluginId: String, cardId: String) = "plugin:$pluginId:$cardId"

    // ------------------------------------------------------------------ cards → island activities

    private fun onCard(r: Running, card: PluginCard) {
        val p = r.plugin
        val cardId = card.id.take(40)
        if (cardId !in r.cards && r.cards.size >= MAX_CARDS_PER_PLUGIN) {
            val oldest = r.cards.first(); r.cards.remove(oldest)
            IslandRepository.remove(activityId(p.id, oldest))
        }
        r.cards += cardId
        val kind = when (card.style) {
            PluginCardStyle.TIMER -> Kind.TIMER
            PluginCardStyle.PROGRESS -> Kind.PROGRESS
            PluginCardStyle.ALERT -> Kind.SYSTEM
            PluginCardStyle.LIVE -> Kind.LIVE
        }
        val icon = card.iconRes?.let { ContextCompat.getDrawable(app, it) }
        val actions = card.actions.take(3).map { a ->
            if (a.inputHint != null) {
                IslandAction(a.title.take(20), style = a.style, inputHint = a.inputHint,
                    onInput = { txt -> runCatching { p.onAction(cardId, a.id, txt) } })
            } else {
                IslandAction(a.title.take(20), style = a.style, onClick = {
                    when {
                        a.activity != null -> Launcher.start(app, Intent(app, a.activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        a.url != null -> Launcher.openUrl(app, a.url)
                        else -> runCatching { p.onAction(cardId, a.id, null) }
                    }
                })
            }
        }
        val onTap: (() -> Unit)? = when {
            card.tapActivity != null -> ({ Launcher.start(app, Intent(app, card.tapActivity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) })
            card.tapUrl != null -> ({ Launcher.openUrl(app, card.tapUrl) })
            card.tapCallback -> ({ runCatching { p.onAction(cardId, "__tap", null) } })
            else -> null
        }
        IslandRepository.upsert(
            IslandActivity(
                id = activityId(p.id, cardId), kind = kind, packageName = "plugin.${p.id}",
                title = card.title.take(80), text = card.text?.take(400), icon = icon,
                tintIcon = card.tintIcon && icon != null,
                accent = (card.accent ?: p.accent) or 0xFF000000.toInt(),
                compactText = card.compact?.take(24),
                progress = card.progress?.coerceIn(0f, 1f) ?: -1f,
                chronoBase = if (card.countdownTo > 0) card.countdownTo else card.countUpFrom,
                countDown = card.countdownTo > 0,
                onTap = onTap,
                actions = actions,
                appLabel = p.name,
                peek = card.peek,
                peekMs = card.peekMs.coerceIn(1500L, 15_000L),
                expiresAt = card.expiresAt,
                // Never outrank a call; plugin alerts sit just below system glimpses.
                priority = kind.basePriority.coerceAtMost(Kind.SYSTEM.basePriority - 5),
                contentHash = Objects.hash(card.title, card.text, card.style, card.version),
            )
        )
    }

    // ------------------------------------------------------------------ publish

    private fun publish() {
        if (!started) return
        _modules.value = InternalPlugins.all.map { p ->
            ModuleInfo(
                pkg = p.id, label = p.name, description = p.description,
                approved = isEnabled(p.id), connected = running.containsKey(p.id),
                icon = ContextCompat.getDrawable(app, p.iconRes),
                permissions = p.permissions.map { perm ->
                    PluginPermissionState(perm.label,
                        app.checkSelfPermission(perm.permission) ==
                            android.content.pm.PackageManager.PERMISSION_GRANTED,
                        perm.optional)
                },
            )
        }
        _tiles.value = running.values.mapNotNull { it.tile }
        _tools.value = running.values.flatMap { r ->
            r.plugin.tools.map { t ->
                ModuleTool("$TOOL_PREFIX${r.plugin.id}/${t.id}", r.plugin.id, t.id, t.label,
                    ContextCompat.getDrawable(app, t.iconRes), t.activity)
            }
        }
    }

    /** For the Diagnostics card. */
    fun summary(): String = if (!started) "not started" else
        _modules.value.joinToString { "${it.label}${if (it.connected) "✓" else "✗"}" }.ifEmpty { "none" }
}
