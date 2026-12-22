package com.ajit.dynamicisland.plugins.calendar

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.text.format.DateFormat
import com.ajit.dynamicisland.R
import com.ajit.dynamicisland.core.ActionStyle
import com.ajit.dynamicisland.core.plugins.IslandPlugin
import com.ajit.dynamicisland.core.plugins.PluginAction
import com.ajit.dynamicisland.core.plugins.PluginCard
import com.ajit.dynamicisland.core.plugins.PluginCardStyle
import com.ajit.dynamicisland.core.plugins.PluginHost
import com.ajit.dynamicisland.core.plugins.PluginPermission
import com.ajit.dynamicisland.core.plugins.PluginSetting
import com.ajit.dynamicisland.core.plugins.PluginTileData
import java.util.Date

/**
 * Calendar plugin (internal): next meeting from the phone's Calendar Provider (Google Calendar
 * accounts synced on the phone included) — countdown, pop-up with Join, live progress.
 */
class CalendarPlugin : IslandPlugin {
    override val id = "calendar"
    override val name = "Calendar"
    override val description = "Counts down to your next meeting from the calendars on this phone (Google Calendar included), " +
        "pops up a few minutes before with a one-tap Join for Meet/Zoom/Teams/Webex, and shows progress while it runs."
    override val iconRes = R.drawable.ic_event
    override val accent = 0xFF0A84FF.toInt()
    override val permissions = listOf(
        PluginPermission(Manifest.permission.READ_CALENDAR, "Calendar",
            "Reads the calendars already on this phone (including your Google Calendar) to show your next meeting. Nothing leaves the phone."),
    )
    // poni34: no panel tools — the next agenda item is a card on the one-page panel itself.

    private val handler by lazy { Handler(Looper.getMainLooper()) } // lazy: unit tests instantiate the registry
    private val tick = Runnable { refresh() }
    // poni34 battery: no 30 s polling. Calendar edits arrive via ContentObserver;
    // time-based changes (lead window, pop-up, start, end) are scheduled exactly
    // at the next transition, capped at 30 min as a clock-change safety net.
    private val observer by lazy {
        object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) {
                // Sync can burst many changes: coalesce into one refresh.
                handler.removeCallbacks(tick); handler.postDelayed(tick, 1_000)
            }
        }
    }
    private val peeked = HashSet<Long>()
    private var shownId: Long = -1
    private var lastTile: String? = null
    private var host: PluginHost? = null

    override fun settings(ctx: Context): List<PluginSetting> {
        val cals = Calendars.list(ctx)
        return listOf(
            PluginSetting.Slider("lead", "Show the next meeting this many minutes before", 5f, 60f, 5f, 15f,
                format = { "${it.toInt()} minutes" }),
            PluginSetting.Toggle("popup", "Pop the island open 5 minutes before", true),
            PluginSetting.Toggle("hide_title_locked", "Hide meeting title while phone is locked", false,
                subtitle = "Shows just “Meeting” on the lock screen island"),
            PluginSetting.MultiChoice("calendars", "Calendars to watch",
                options = cals.map { it.first.toString() to it.second },
                subtitle = if (cals.isEmpty()) "Allow calendar access above to choose" else "None selected = all calendars"),
        )
    }

    override fun onStart(ctx: Context, host: PluginHost) {
        this.host = host
        try {
            ctx.contentResolver.registerContentObserver(CalendarContract.Events.CONTENT_URI, true, observer)
        } catch (_: Exception) {
        }
        handler.removeCallbacks(tick); handler.post(tick)
    }

    override fun onStop(ctx: Context) {
        handler.removeCallbacks(tick)
        try { ctx.contentResolver.unregisterContentObserver(observer) } catch (_: Exception) {}
        host = null; shownId = -1; lastTile = null
    }

    override fun onRefresh() { lastTile = null; refresh() }
    override fun onSettingChanged(key: String) { lastTile = null; refresh() }

    private fun onlyCalendars(): Set<Long> =
        host?.prefs?.stringSet("calendars")?.mapNotNull { it.toLongOrNull() }?.toSet() ?: emptySet()

    /** Show the next meeting once it is within the lead time; keep it during the meeting. */
    fun refresh() {
        val h = host ?: return
        val ctx = h.context
        val now = System.currentTimeMillis()
        val lead = h.prefs.int("lead", 15) * 60_000L
        val perm = Calendars.hasPermission(ctx)
        // One query (7 days) feeds both the tile and the card; before poni34
        // this ran two upcoming() queries every 30 s.
        val upcoming = if (perm) Calendars.upcoming(ctx, now, 7 * 24 * 3600_000L, onlyCalendars()) else emptyList()
        postTile(ctx, perm, upcoming.firstOrNull { it.begin < now + 24 * 3600_000L })
        val m = upcoming.firstOrNull { it.begin - lead <= now && it.end > now }
        if (m != null) {
            shownId = m.eventId
            val soon = now >= m.begin - 5 * 60_000L && now < m.begin
            val peek = soon && peeked.add(m.eventId) && h.prefs.bool("popup", true)
            val phase = when { now >= m.begin -> 3; soon -> 2; else -> 1 }
            h.postCard(cardFor(m, peek).copy(version = phase))
        } else if (shownId != -1L) {
            h.removeCard("meeting"); shownId = -1
        }
        scheduleNext(now, lead, upcoming.firstOrNull(), m)
    }

    /** Wake at the next moment anything visible can change; 30 min cap. */
    private fun scheduleNext(now: Long, lead: Long, next: Meeting?, shown: Meeting?) {
        handler.removeCallbacks(tick)
        var wake = now + 30 * 60_000L
        if (shown != null && now >= shown.begin) {
            // Running meeting: progress bar only needs a minute tick.
            wake = minOf(wake, now + 60_000L, shown.end + 1_000)
        }
        if (next != null) {
            for (t in listOf(next.begin - 24 * 3600_000L, next.begin - lead, next.begin - 5 * 60_000L, next.begin, next.end)) {
                if (t > now) wake = minOf(wake, t + 1_000)
            }
        }
        handler.postDelayed(tick, (wake - now).coerceIn(1_000L, 30 * 60_000L))
    }

    /** Island-tab tile: the next meeting in the coming day. */
    private fun postTile(ctx: Context, perm: Boolean, next: Meeting?) {
        val h = host ?: return
        val tf = DateFormat.getTimeFormat(ctx)
        val key = next?.let { "${it.eventId}:${it.begin}" } ?: if (perm) "none" else "noperm"
        if (key == lastTile) return
        lastTile = key
        h.postTile(when {
            !perm -> PluginTileData("Calendar", "Allow calendar access to see your next meeting", R.drawable.ic_event)
            next == null -> PluginTileData("Calendar", "No meetings in the next 24 hours", R.drawable.ic_event)
            else -> PluginTileData(displayTitle(next), "${dayPrefix(ctx, next.begin)}${tf.format(Date(next.begin))}" +
                (next.provider?.let { " · $it" } ?: ""), R.drawable.ic_event,
                actions = listOfNotNull(
                    next.joinUrl?.let { PluginAction("join", "Join", ActionStyle.POSITIVE, url = it) },
                    PluginAction("open", "Details", ActionStyle.NORMAL, url = next.eventUri)))
        })
    }

    private fun displayTitle(m: Meeting): String {
        val h = host ?: return m.title
        if (!h.prefs.bool("hide_title_locked", false)) return m.title
        val locked = h.context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        return if (locked) "Meeting" else m.title
    }

    private fun cardFor(m: Meeting, peek: Boolean): PluginCard {
        val ctx = host!!.context
        val now = System.currentTimeMillis()
        val time = DateFormat.getTimeFormat(ctx)
        val started = now >= m.begin
        val where = m.provider ?: m.location?.takeIf { it.isNotBlank() }
        val actions = buildList {
            m.joinUrl?.let { add(PluginAction("join", "Join", ActionStyle.POSITIVE, url = it)) }
            add(PluginAction("open", "Details", ActionStyle.NORMAL, url = m.eventUri))
        }
        return if (started) PluginCard(
            id = "meeting", title = displayTitle(m), iconRes = R.drawable.ic_event,
            accent = 0xFF34C759.toInt(), tapUrl = m.eventUri, style = PluginCardStyle.PROGRESS,
            progress = ((now - m.begin).toFloat() / (m.end - m.begin).coerceAtLeast(1)).coerceIn(0f, 1f),
            text = "Now · ends ${time.format(Date(m.end))}" + (where?.let { " · $it" } ?: ""),
            compact = "Now", peek = peek, peekMs = 8000, actions = actions,
        ) else PluginCard(
            id = "meeting", title = displayTitle(m), iconRes = R.drawable.ic_event,
            accent = 0xFF0A84FF.toInt(), tapUrl = m.eventUri, style = PluginCardStyle.TIMER,
            countdownTo = m.begin,
            text = "${dayPrefix(ctx, m.begin)}${time.format(Date(m.begin))}–${time.format(Date(m.end))}" + (where?.let { " · $it" } ?: ""),
            peek = peek, peekMs = 8000, actions = actions,
        )
    }

    private fun dayPrefix(ctx: Context, t: Long): String {
        val days = ((t - System.currentTimeMillis()) / (24 * 3600_000L)).toInt()
        return if (days >= 1) android.text.format.DateUtils.formatDateTime(ctx, t, android.text.format.DateUtils.FORMAT_SHOW_WEEKDAY or android.text.format.DateUtils.FORMAT_ABBREV_WEEKDAY) + " " else ""
    }
}
