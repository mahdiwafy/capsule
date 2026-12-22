package com.ajit.dynamicisland.core.plugins

import android.content.Context
import android.content.SharedPreferences
import com.ajit.dynamicisland.core.ActionStyle

/**
 * Internal plugin API (poni26): plugins are part of this app, not separate APKs.
 *
 * Adding a custom plugin = one package under `plugins/<name>/` implementing [IslandPlugin]
 * plus one line in [InternalPlugins.all]. The host renders the plugin's settings page from
 * its declarative [PluginSetting] schema, asks for its [PluginPermission]s from the main UI,
 * and turns its [PluginCard]s / [PluginTileData] / [PluginToolDef]s into island activities,
 * Island-tab tiles and island tools. Plugins never draw in the island themselves.
 */
interface IslandPlugin {
    /** Stable id, also the prefs namespace and card-id prefix. */
    val id: String
    val name: String
    val description: String
    /** Drawable resource in this app, shown in the Plugins tab and tools. */
    val iconRes: Int
    val accent: Int
    /** Runtime permissions the host should offer to grant (with explanation) on the plugin page. */
    val permissions: List<PluginPermission> get() = emptyList()
    val tools: List<PluginToolDef> get() = emptyList()

    /** Declarative settings; evaluated when the page renders (options may be dynamic). */
    fun settings(ctx: Context): List<PluginSetting> = emptyList()

    fun onStart(ctx: Context, host: PluginHost)
    fun onStop(ctx: Context) {}
    fun onToolTapped(toolId: String) {}
    fun onAction(cardId: String, actionId: String, input: String?) {}
    /** A schema setting changed (already saved to the plugin's prefs by the host). */
    fun onSettingChanged(key: String) {}
    /** Host asks the plugin to re-publish its card/tile (e.g. permission just granted, app resumed). */
    fun onRefresh() {}
}

/** What the host gives a running plugin. All calls are safe from any thread; UI work is posted. */
interface PluginHost {
    val context: Context
    /** This plugin's own SharedPreferences (`plugin_<id>`), nobody else's. */
    val prefs: PluginPrefs
    fun postCard(card: PluginCard)
    fun removeCard(cardId: String)
    fun postTile(tile: PluginTileData)
    fun removeTile()
}

data class PluginPermission(val permission: String, val label: String, val why: String, val optional: Boolean = false)

/** A tool in the island tools panel. [activity]: open this activity of the app instead of onToolTapped. */
data class PluginToolDef(val id: String, val label: String, val iconRes: Int, val activity: Class<*>? = null)

enum class PluginCardStyle { LIVE, TIMER, PROGRESS, ALERT }

data class PluginAction(
    val id: String,
    val title: String,
    val style: ActionStyle = ActionStyle.NORMAL,
    /** Open this URL / content URI instead of calling back into the plugin. */
    val url: String? = null,
    /** Open this activity of the app instead of calling back. */
    val activity: Class<*>? = null,
    /** Show an inline text field; the text arrives in onAction. */
    val inputHint: String? = null,
)

/** What a plugin shows in the island. The host maps it onto the normal priority ladder. */
data class PluginCard(
    val id: String,
    val title: String,
    val text: String? = null,
    val compact: String? = null,
    val iconRes: Int? = null,
    val tintIcon: Boolean = true,
    val accent: Int? = null,
    val style: PluginCardStyle = PluginCardStyle.LIVE,
    /** 0..1, or null for none. */
    val progress: Float? = null,
    val countdownTo: Long = 0L,
    val countUpFrom: Long = 0L,
    val peek: Boolean = false,
    val peekMs: Long = 5000L,
    /** Wall-clock millis; 0 = stays until removed. */
    val expiresAt: Long = 0L,
    /** Bump to signal new content (re-peek). */
    val version: Int = 0,
    val tapUrl: String? = null,
    val tapActivity: Class<*>? = null,
    val tapCallback: Boolean = false,
    val actions: List<PluginAction> = emptyList(),
)

/** A plugin's tile on the Island tab: one line of status and up to two buttons. */
data class PluginTileData(
    val title: String,
    val text: String? = null,
    val iconRes: Int? = null,
    val tapActivity: Class<*>? = null,
    val actions: List<PluginAction> = emptyList(),
)

/** Declarative setting rows the host renders on the plugin's page. Values live in [PluginPrefs]. */
sealed class PluginSetting {
    abstract val key: String
    abstract val title: String
    open val subtitle: String? = null

    data class Toggle(
        override val key: String, override val title: String, val default: Boolean,
        override val subtitle: String? = null, val iconRes: Int? = null,
    ) : PluginSetting()

    data class Slider(
        override val key: String, override val title: String,
        val from: Float, val to: Float, val step: Float, val default: Float,
        val format: (Float) -> String = { it.toInt().toString() },
        override val subtitle: String? = null,
    ) : PluginSetting()

    /** Single choice; stored as the chosen option's value. */
    data class Choice(
        override val key: String, override val title: String,
        val options: List<Pair<String, String>>, val default: String,
        override val subtitle: String? = null,
    ) : PluginSetting()

    /** Multi choice; stored as a string set. Empty set means "all" by convention of the plugin. */
    data class MultiChoice(
        override val key: String, override val title: String,
        val options: List<Pair<String, String>>,
        override val subtitle: String? = null,
    ) : PluginSetting()

    /** A button row that runs plugin code (e.g. open a picker screen). Not stored. */
    data class Action(
        override val key: String, override val title: String,
        override val subtitle: String? = null, val iconRes: Int? = null,
        val run: (Context) -> Unit,
    ) : PluginSetting()
}

/** Typed access to one plugin's SharedPreferences namespace. */
class PluginPrefs(private val sp: SharedPreferences) {
    fun bool(key: String, default: Boolean) = sp.getBoolean(key, default)
    fun putBool(key: String, v: Boolean) = sp.edit().putBoolean(key, v).apply()
    fun int(key: String, default: Int) = sp.getInt(key, default)
    fun putInt(key: String, v: Int) = sp.edit().putInt(key, v).apply()
    fun long(key: String, default: Long) = sp.getLong(key, default)
    fun putLong(key: String, v: Long) = sp.edit().putLong(key, v).apply()
    fun float(key: String, default: Float) = sp.getFloat(key, default)
    fun putFloat(key: String, v: Float) = sp.edit().putFloat(key, v).apply()
    fun string(key: String, default: String? = null) = sp.getString(key, default)
    fun putString(key: String, v: String?) = sp.edit().putString(key, v).apply()
    fun stringSet(key: String): Set<String> = sp.getStringSet(key, emptySet()) ?: emptySet()
    fun putStringSet(key: String, v: Set<String>) = sp.edit().putStringSet(key, v).apply()
    fun contains(key: String) = sp.contains(key)
    fun remove(vararg keys: String) = sp.edit().apply { keys.forEach { remove(it) } }.apply()
    val raw: SharedPreferences get() = sp
}
