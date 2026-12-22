package com.ajit.dynamicisland.core.plugins

import com.ajit.dynamicisland.plugins.calendar.CalendarPlugin
import com.ajit.dynamicisland.plugins.weather.WeatherPlugin

/**
 * Every internal plugin, statically registered. Adding a custom plugin later is one package
 * under `plugins/` plus one line here — no separate APK, no discovery, no trust checks.
 */
object InternalPlugins {
    val all: List<IslandPlugin> = listOf(
        CalendarPlugin(),
        WeatherPlugin(),
    )

    fun byId(id: String): IslandPlugin? = all.firstOrNull { it.id == id }
}
