package com.ajit.dynamicisland.core.tools

import com.ajit.dynamicisland.R

/**
 * A tool that can be placed in the island's one-page panel.
 * Ids are stable strings saved in settings: "note", "inbox", "app:com.whatsapp" …
 *
 * poni34 audit: the panel is information first (weather + next agenda, always
 * shown) and only carries tools the system control panel / quick settings do
 * NOT already provide. Everything that duplicated quick settings — Wi-Fi,
 * Bluetooth, NFC, volume, ringer, Do Not Disturb, flashlight, screenshot,
 * media transport, timers/stopwatch, lock/power/recents/split/shade/QS —
 * was removed from the catalog, so a saved layout naming one is stripped on
 * parse instead of rendering a dead or duplicate button. Weather/calendar
 * plugin tools went too: their information is now on the panel itself.
 */
class ToolDef(
    val id: String,
    val label: String,
    val icon: Int,
    val category: String,
)

object ToolCatalog {
    const val APP_PREFIX = "app:"

    val builtIn: List<ToolDef> = listOf(
        ToolDef("note", "Pin note", R.drawable.ic_note, "Island"),
        ToolDef("inbox", "Inbox", R.drawable.ic_inbox, "Island"),
        ToolDef("otp", "Copy OTP", R.drawable.ic_key, "Island"),
    )

    const val DEFAULT = "note,inbox,otp"

    fun def(id: String): ToolDef? = builtIn.firstOrNull { it.id == id }
    fun isApp(id: String) = id.startsWith(APP_PREFIX)
    fun appPackage(id: String) = id.removePrefix(APP_PREFIX)
    fun isKnown(id: String) = def(id) != null || (isApp(id) && appPackage(id).isNotBlank())
}

/**
 * The user's tool arrangement, stored as a comma-separated list of ids.
 * Pure Kotlin so it can be unit-tested.
 *
 * One page only (poni34): at most [MAX] tools, which fit a single grid under
 * the weather/agenda cards in both orientations — no horizontal paging.
 * Unknown ids (removed quick-settings duplicates, old plugin tools) are
 * dropped, so an upgraded layout cleans itself up.
 */
object ToolLayout {
    const val MAX = 8

    fun sanitize(ids: List<String>): List<String> =
        ids.map { it.trim() }.filter { it.isNotEmpty() && ToolCatalog.isKnown(it) }.distinct().take(MAX)

    fun parse(raw: String?): List<String> =
        sanitize((raw ?: ToolCatalog.DEFAULT).split(','))

    fun join(ids: List<String>): String = sanitize(ids).joinToString(",")

    fun move(ids: List<String>, from: Int, to: Int): List<String> {
        if (from !in ids.indices || to !in ids.indices) return ids
        val m = ids.toMutableList(); val x = m.removeAt(from); m.add(to, x); return m
    }
}
