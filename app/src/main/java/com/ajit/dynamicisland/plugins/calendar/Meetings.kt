package com.ajit.dynamicisland.plugins.calendar

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract

data class Meeting(
    val eventId: Long,
    val title: String,
    val begin: Long,
    val end: Long,
    val location: String?,
    val joinUrl: String?,
    val calendar: String?,
    val calendarId: Long = -1,
) {
    val provider: String? get() = joinUrl?.let { MeetingLinks.provider(it) }
    val eventUri: String get() = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId).toString()
}

/** Pure helpers (unit-tested). */
object MeetingLinks {
    private val LINK = Regex(
        "https://(meet\\.google\\.com/[a-z]{3,4}-[a-z]{4}-[a-z]{3,4}|[\\w.-]*zoom\\.us/(j|my|w)/[^\\s<>\"]+|teams\\.microsoft\\.com/l/meetup-join/[^\\s<>\"]+|teams\\.live\\.com/meet/[^\\s<>\"]+|[\\w.-]*webex\\.com/[^\\s<>\"]+)",
        RegexOption.IGNORE_CASE,
    )

    fun find(vararg texts: String?): String? = texts.firstNotNullOfOrNull { t -> t?.let { LINK.find(it)?.value?.trimEnd('.', ',', ')', ']', '>') } }

    fun provider(url: String): String = when {
        "meet.google.com" in url -> "Google Meet"
        "zoom.us" in url -> "Zoom"
        "teams." in url -> "Microsoft Teams"
        "webex.com" in url -> "Webex"
        else -> "Online meeting"
    }
}

/**
 * Native calendar access through Android's Calendar Provider: whatever accounts the phone
 * already syncs (Google Calendar included) show up here. No separate Google login.
 */
object Calendars {
    fun hasPermission(ctx: Context) = ctx.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /** Visible calendars on the phone: id to display name, for the plugin's picker. */
    fun list(ctx: Context): List<Pair<Long, String>> {
        if (!hasPermission(ctx)) return emptyList()
        val proj = arrayOf(CalendarContract.Calendars._ID, CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, CalendarContract.Calendars.ACCOUNT_NAME)
        val out = ArrayList<Pair<Long, String>>()
        try {
            ctx.contentResolver.query(CalendarContract.Calendars.CONTENT_URI, proj, "${CalendarContract.Calendars.VISIBLE} = 1", null, null)?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(1)?.ifBlank { null } ?: c.getString(2) ?: "Calendar"
                    out += c.getLong(0) to name
                }
            }
        } catch (_: SecurityException) {
        }
        val distinct = out.distinctBy { it.first }
        // Same display name on two accounts (e.g. two "Calendar"s) was
        // indistinguishable in the picker; the account is already in the row
        // only as a fallback, so re-query names with accounts for duplicates.
        val dupes = distinct.groupBy { it.second }.filterValues { it.size > 1 }.keys
        if (dupes.isEmpty()) return distinct.sortedBy { it.second.lowercase() }
        val accounts = HashMap<Long, String>()
        try {
            ctx.contentResolver.query(CalendarContract.Calendars.CONTENT_URI, proj, "${CalendarContract.Calendars.VISIBLE} = 1", null, null)?.use { c ->
                while (c.moveToNext()) c.getString(2)?.takeIf { it.isNotBlank() }?.let { accounts[c.getLong(0)] = it }
            }
        } catch (_: SecurityException) {}
        return distinct.map { (id, name) ->
            id to if (name in dupes) accounts[id]?.let { "$name · $it" } ?: name else name
        }.sortedBy { it.second.lowercase() }
    }

    /**
     * Meetings overlapping [from, from + windowMs], earliest first. Skips all-day and declined
     * events. [onlyCalendars] empty = every calendar.
     */
    fun upcoming(ctx: Context, from: Long = System.currentTimeMillis(), windowMs: Long = 24 * 3600_000L, onlyCalendars: Set<Long> = emptySet()): List<Meeting> {
        if (!hasPermission(ctx)) return emptyList()
        val proj = arrayOf(
            CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.DESCRIPTION, CalendarContract.Instances.SELF_ATTENDEE_STATUS,
            CalendarContract.Instances.CALENDAR_DISPLAY_NAME, CalendarContract.Instances.CALENDAR_ID,
        )
        val out = ArrayList<Meeting>()
        // "All calendars" must mean the calendars the picker can show (visible
        // ones): Instances also returns events from hidden calendars, which the
        // user could neither see in the picker nor exclude.
        val visibleIds = if (onlyCalendars.isEmpty()) list(ctx).mapTo(HashSet()) { it.first } else emptySet()
        try {
            CalendarContract.Instances.query(ctx.contentResolver, proj, from - 6 * 3600_000L, from + windowMs)?.use { c ->
                while (c.moveToNext()) {
                    if (c.getInt(4) == 1) continue
                    if (c.getInt(7) == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED) continue
                    val calId = c.getLong(9)
                    if (onlyCalendars.isNotEmpty() && calId !in onlyCalendars) continue
                    if (onlyCalendars.isEmpty() && visibleIds.isNotEmpty() && calId !in visibleIds) continue
                    val end = c.getLong(3)
                    if (end <= from) continue
                    val loc = c.getString(5); val desc = c.getString(6)
                    out += Meeting(c.getLong(0), c.getString(1)?.ifBlank { null } ?: "(No title)", c.getLong(2), end, loc, MeetingLinks.find(loc, desc), c.getString(8), calId)
                }
            }
        } catch (_: SecurityException) {
        }
        return out.sortedBy { it.begin }
    }
}
