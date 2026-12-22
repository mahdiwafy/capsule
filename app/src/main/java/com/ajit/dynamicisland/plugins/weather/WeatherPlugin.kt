package com.ajit.dynamicisland.plugins.weather

import android.Manifest
import android.content.Context
import android.content.Intent
import com.ajit.dynamicisland.R
import com.ajit.dynamicisland.core.plugins.IslandPlugin
import com.ajit.dynamicisland.core.plugins.PluginAction
import com.ajit.dynamicisland.core.plugins.PluginCard
import com.ajit.dynamicisland.core.plugins.PluginCardStyle
import com.ajit.dynamicisland.core.plugins.PluginHost
import com.ajit.dynamicisland.core.plugins.PluginPermission
import com.ajit.dynamicisland.core.plugins.PluginSetting
import com.ajit.dynamicisland.core.plugins.PluginTileData
import com.ajit.dynamicisland.core.plugins.PluginToolDef

/**
 * Weather plugin (internal): Open-Meteo weather + air quality in the island — a tile, an
 * optional always-on temperature card, and rain / poor-air alerts. No API key.
 */
class WeatherPlugin : IslandPlugin {
    companion object {
        const val CARD_NOW = "now"
        const val CARD_ALERT = "alert"
        @Volatile var instance: WeatherPlugin? = null
            private set
    }

    override val id = "weather"
    override val name = "Weather & AQI"
    override val description = "The weather and air quality index in your island: a tile, an optional always-on " +
        "temperature, and alerts before rain and when the air turns poor. Data from Open-Meteo, no account or key."
    override val iconRes = R.drawable.ic_partly
    override val accent = 0xFF0A84FF.toInt()
    override val permissions = listOf(
        PluginPermission(Manifest.permission.ACCESS_COARSE_LOCATION, "Approximate location",
            "Optional: only to set your place to where you are, checked while the Weather screen is open. " +
                "You can also just choose a city. Never tracked in the background.", optional = true),
    )
    override val tools = listOf(
        PluginToolDef("now", "Weather", R.drawable.ic_partly),
        PluginToolDef("forecast", "Forecast & AQI", R.drawable.ic_leaf, WeatherActivity::class.java),
    )

    private var host: PluginHost? = null
    private val ctx: Context get() = host!!.context

    override fun settings(ctx: Context): List<PluginSetting> = listOf(
        PluginSetting.Action("place", "Place & forecast",
            subtitle = when { !WPrefs.hasPlace(ctx) -> "Choose your location or a city"; WPrefs.useLocation(ctx) -> "Current Location · ${WPrefs.placeName(ctx)}"; else -> WPrefs.placeName(ctx) },
            iconRes = R.drawable.ic_location) { c ->
            c.startActivity(Intent(c, WeatherActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        },
        PluginSetting.Toggle("keep", "Keep in the island", false,
            subtitle = "Temperature and AQI beside the camera", iconRes = R.drawable.ic_island),
        PluginSetting.Toggle("alert_rain", "Rain alerts", true, iconRes = R.drawable.ic_rain),
        PluginSetting.Toggle("alert_air", "Poor air alerts", true, iconRes = R.drawable.ic_leaf),
        PluginSetting.Toggle("fahrenheit", "Fahrenheit",
            java.util.Locale.getDefault().country in setOf("US", "LR", "MM"), iconRes = R.drawable.ic_thermo),
    )

    override fun onStart(ctx: Context, host: PluginHost) {
        this.host = host
        instance = this
        UpdateJob.schedule(ctx)
        val s = Weather.snapshot(ctx)
        if (s != null) { postTile(s); postNow(s, peek = false) } else postTile(null)
        if (Weather.ageMs(ctx) > 20 * 60_000L) Weather.refresh(ctx)
    }

    override fun onStop(ctx: Context) {
        if (instance === this) instance = null
        host = null
        UpdateJob.schedule(ctx) // cancels: plugin off
    }

    override fun onRefresh() {
        val h = host ?: return
        val s = Weather.snapshot(h.context)
        postTile(s)
        if (s != null) postNow(s, peek = false)
    }

    override fun onSettingChanged(key: String) {
        val h = host ?: return
        if (key == "keep" || key == "fahrenheit") Weather.publish(h.context)
        postTile(Weather.snapshot(h.context))
    }

    override fun onToolTapped(toolId: String) {
        if (toolId != "now" || host == null) return
        if (!WPrefs.hasPlace(ctx)) { postSetup(); return }
        val s = Weather.snapshot(ctx)
        if (s != null) postNow(s, peek = true)
        if (s == null || Weather.ageMs(ctx) > 15 * 60_000L)
            Weather.refresh(ctx) { ok -> if (ok) Weather.snapshot(ctx)?.let { postNow(it, peek = true) } }
    }

    private fun aqiText(s: Snapshot) = s.aqi?.let { "AQI ${it.aqi} ${it.category.label}" }

    fun postTile(s: Snapshot?) {
        val h = host ?: return
        h.postTile(
            if (s == null || !WPrefs.hasPlace(ctx))
                PluginTileData("Weather & AQI", "Choose a place to see the weather and air quality.",
                    R.drawable.ic_partly, tapActivity = WeatherActivity::class.java)
            else PluginTileData(
                "${Weather.temp(ctx, s.tempC)} · ${s.condition.text}",
                listOfNotNull(WPrefs.placeName(ctx), aqiText(s), Weather.rainText(s.rainInMin)).joinToString(" · "),
                R.drawable.ic_partly, tapActivity = WeatherActivity::class.java)
        )
    }

    /** The weather now. With [peek] it pops open for a few seconds; with "Keep in the island" it stays (compact). */
    fun postNow(s: Snapshot, peek: Boolean) {
        val h = host ?: return
        val keep = WPrefs.keepInIsland(ctx)
        if (!keep && !peek) { h.removeCard(CARD_NOW); return }
        val c = s.condition
        h.postCard(PluginCard(
            id = CARD_NOW,
            title = "${Weather.temp(ctx, s.tempC)} · ${c.text}",
            text = listOfNotNull(
                "${WPrefs.placeName(ctx)} · H ${Weather.temp(ctx, s.maxC)} L ${Weather.temp(ctx, s.minC)}",
                aqiText(s), Weather.rainText(s.rainInMin),
            ).joinToString("\n"),
            compact = listOfNotNull(Weather.temp(ctx, s.tempC), s.aqi?.aqi?.toString()).joinToString(" · "),
            iconRes = Weather.skyIcon(c.sky, s.isDay),
            accent = s.aqi?.category?.color ?: Weather.skyColor(c.sky, s.isDay),
            tapActivity = WeatherActivity::class.java,
            version = (s.time / 60).toInt(),
            peek = peek, peekMs = 6000,
            expiresAt = if (keep) 0L else System.currentTimeMillis() + 12_000,
        ))
    }

    fun postRainAlert(s: Snapshot) {
        val h = host ?: return
        h.postCard(PluginCard(
            id = CARD_ALERT, style = PluginCardStyle.ALERT,
            title = Weather.rainText(s.rainInMin) ?: "Rain soon",
            text = "${WPrefs.placeName(ctx)} · take an umbrella",
            compact = "Rain", iconRes = R.drawable.ic_rain, accent = 0xFF0A84FF.toInt(),
            peek = true, peekMs = 6000, expiresAt = System.currentTimeMillis() + 20 * 60_000L,
            tapActivity = WeatherActivity::class.java,
        ))
    }

    fun postAirAlert(s: Snapshot) {
        val h = host ?: return
        val a = s.aqi ?: return
        h.postCard(PluginCard(
            id = CARD_ALERT, style = PluginCardStyle.ALERT,
            title = "Air quality ${a.category.label} · AQI ${a.aqi}", text = a.category.advice,
            compact = "AQI ${a.aqi}", iconRes = R.drawable.ic_leaf, accent = a.category.color,
            peek = true, peekMs = 6000, expiresAt = System.currentTimeMillis() + 60 * 60_000L,
            tapActivity = WeatherActivity::class.java,
        ))
    }

    private fun postSetup() {
        val h = host ?: return
        h.postCard(PluginCard(
            id = CARD_NOW, title = "Weather & AQI",
            text = "Choose a place first: open Weather and pick your location or a city.",
            iconRes = R.drawable.ic_location, accent = 0xFF0A84FF.toInt(),
            actions = listOf(PluginAction("open", "Choose Place", activity = WeatherActivity::class.java)),
            peek = true, peekMs = 5000, expiresAt = System.currentTimeMillis() + 12_000,
        ))
    }
}
