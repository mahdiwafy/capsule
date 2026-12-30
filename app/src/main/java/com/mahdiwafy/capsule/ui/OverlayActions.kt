package com.mahdiwafy.capsule.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.core.content.ContextCompat
import com.mahdiwafy.capsule.core.Colors
import com.mahdiwafy.capsule.core.Haptics
import com.mahdiwafy.capsule.core.NotificationParser
import com.mahdiwafy.capsule.core.inbox.InboxStore
import com.mahdiwafy.capsule.core.tools.ToolCatalog
import com.mahdiwafy.capsule.core.modules.ModuleRegistry
import android.app.ActivityOptions
import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import com.mahdiwafy.capsule.R
import com.mahdiwafy.capsule.core.IslandAction
import com.mahdiwafy.capsule.core.IslandActivity
import com.mahdiwafy.capsule.core.IslandRepository
import com.mahdiwafy.capsule.core.Kind
import com.mahdiwafy.capsule.plugins.calendar.Calendars
import com.mahdiwafy.capsule.plugins.weather.WPrefs
import com.mahdiwafy.capsule.plugins.weather.Weather
import com.mahdiwafy.capsule.plugins.weather.WeatherActivity
import android.net.Uri
import android.text.format.DateFormat
import java.util.Calendar
import java.util.Date

/**
 * Host action helpers: tools, panel info (weather/agenda/inbox), digest, inline input, launching. ContentBinder.Host overrides stay in IslandOverlay.kt. Extension functions, extracted mechanically — same code, no behavior change.
 */
internal fun IslandOverlay.haptic(moment: Haptics.Moment = Haptics.Moment.TAP) {
    Haptics.play(ctx, moment, prefs.hapticIntensity)
}

internal fun IslandOverlay.thresholdHaptic(key: String, value: Float, threshold: Float) {
    if (thresholdHaptics.update(key, value, threshold)) haptic(Haptics.Moment.THRESHOLD)
}

// ------------------------------------------------------------------ ContentBinder.Host

/** Resolve a saved tool id into what the tools grid shows. */
internal fun IslandOverlay.toolCell(id: String): ContentBinder.ToolCell? {
    if (ToolCatalog.isApp(id)) {
        val pkg = ToolCatalog.appPackage(id)
        val icon = NotificationParser.appIcon(ctx, pkg) ?: return null
        return ContentBinder.ToolCell(id, NotificationParser.appLabel(ctx, pkg), icon, tint = false, active = false)
    }
    val d = ToolCatalog.def(id) ?: return null
    return ContentBinder.ToolCell(id, d.label, ContextCompat.getDrawable(ctx, d.icon), tint = true, active = false)
}

internal fun IslandOverlay.copyLatestOtp() {
    Thread {
        val otp = InboxStore.latestOtp(ctx)
        handler.post {
            collapse()
            if (otp != null) {
                ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("OTP", otp))
                flash("OTP $otp copied", "Paste it where you need it")
            } else flash("No recent OTP", "Nothing in the last 15 minutes")
        }
    }.start()
}

/** A short system-style glimpse in the island. */
internal fun IslandOverlay.flash(title: String, text: String) {
    val now = System.currentTimeMillis()
    IslandRepository.upsert(
        IslandActivity(
            id = "sys", kind = Kind.SYSTEM, packageName = ctx.packageName, title = title, text = text,
            icon = ContextCompat.getDrawable(ctx, R.drawable.ic_key), tintIcon = true, accent = Colors.GREEN,
            compactText = title, expiresAt = now + 2600, contentHash = now.toInt(),
        )
    )
}

// ------------------------------------------------------------------ one-page panel info

internal fun IslandOverlay.panelInfoPlaceholders(): List<ContentBinder.InfoCard> = listOf(
    ContentBinder.InfoCard(R.drawable.ic_partly, "Weather", "Loading…", Colors.BLUE) { openWeather() },
    ContentBinder.InfoCard(R.drawable.ic_event, "Agenda", "Loading…", Colors.BLUE) { openCalendarApp() },
)

internal fun IslandOverlay.openWeather() {
    collapse()
    launchIntent(Intent(ctx, WeatherActivity::class.java))
}

internal fun IslandOverlay.openPluginPage(id: String) {
    collapse()
    launchIntent(Intent(ctx, com.mahdiwafy.capsule.PluginActivity::class.java)
        .putExtra(com.mahdiwafy.capsule.PluginActivity.EXTRA_PLUGIN, id))
}

internal fun IslandOverlay.openCalendarApp() {
    collapse()
    val uri = Uri.parse("content://com.android.calendar/time/${System.currentTimeMillis()}")
    launchIntent(Intent(Intent.ACTION_VIEW).setData(uri))
}

/**
 * Weather (cached Open-Meteo snapshot from the weather plugin) and the next
 * agenda item (Calendar Provider, the calendar plugin's source) for the
 * one-page panel. Loaded off the main thread; a stale weather snapshot
 * triggers the plugin's normal refresh and reloads the card when it lands.
 */
internal fun IslandOverlay.loadPanelInfo() {
    if (panelInfoLoading) return
    panelInfoLoading = true
    Thread {
        val cards = try { listOf(weatherCard(), agendaCard()) } catch (_: Exception) { panelInfo }
        handler.post {
            panelInfoLoading = false
            panelInfo = cards
            panelInfoAt = System.currentTimeMillis()
            if (expandedId == IslandOverlay.TOOLS_ID && input == null) { lastKey = ""; lastSig = ""; refresh(force = true) }
            else handler.post { prewarmToolsPanel() }
        }
    }.start()
    if (ModuleRegistry.isEnabled("weather") && WPrefs.hasPlace(ctx) && Weather.ageMs(ctx) > 15 * 60_000L) {
        Weather.refresh(ctx) { ok -> if (ok && expandedId == IslandOverlay.TOOLS_ID) { panelInfoAt = 0; loadPanelInfo() } }
    }
}

internal fun IslandOverlay.weatherCard(): ContentBinder.InfoCard {
    if (!ModuleRegistry.isEnabled("weather"))
        return ContentBinder.InfoCard(R.drawable.ic_partly, "Weather off", "Tap to turn the plugin on", Colors.GRAY) { openPluginPage("weather") }
    if (!WPrefs.hasPlace(ctx))
        return ContentBinder.InfoCard(R.drawable.ic_partly, "Weather", "Choose a place to see it here", Colors.BLUE) { openWeather() }
    val s = Weather.snapshot(ctx)
        ?: return ContentBinder.InfoCard(R.drawable.ic_partly, "Weather", "${WPrefs.placeName(ctx)} · updating…", Colors.BLUE) { openWeather() }
    val sub = listOfNotNull(
        WPrefs.placeName(ctx),
        "H ${Weather.temp(ctx, s.maxC)} L ${Weather.temp(ctx, s.minC)}",
        s.aqi?.let { "AQI ${it.aqi}" },
        Weather.rainText(s.rainInMin),
    ).joinToString(" · ")
    return ContentBinder.InfoCard(
        Weather.skyIcon(s.condition.sky, s.isDay),
        "${Weather.temp(ctx, s.tempC)} · ${s.condition.text}",
        sub,
        s.aqi?.category?.color ?: Weather.skyColor(s.condition.sky, s.isDay),
    ) { openWeather() }
}

internal fun IslandOverlay.agendaCard(): ContentBinder.InfoCard {
    if (!ModuleRegistry.isEnabled("calendar"))
        return ContentBinder.InfoCard(R.drawable.ic_event, "Agenda off", "Tap to turn the plugin on", Colors.GRAY) { openPluginPage("calendar") }
    if (!Calendars.hasPermission(ctx))
        return ContentBinder.InfoCard(R.drawable.ic_event, "Agenda", "Allow calendar access to see it here", Colors.ORANGE) { openPluginPage("calendar") }
    val sp = ctx.getSharedPreferences("plugin_calendar", Context.MODE_PRIVATE)
    val only = sp.getStringSet("calendars", emptySet())?.mapNotNull { it.toLongOrNull() }?.toSet() ?: emptySet()
    val next = Calendars.upcoming(ctx, windowMs = 7 * 24 * 3600_000L, onlyCalendars = only).firstOrNull()
        ?: return ContentBinder.InfoCard(R.drawable.ic_event, "No agenda", "Nothing in the next 7 days", Colors.GREEN) { openCalendarApp() }
    val locked = isLocked() || (sp.getBoolean("hide_title_locked", false) &&
        ctx.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true)
    val title = if (locked) "Agenda hidden" else next.title
    val tf = DateFormat.getTimeFormat(ctx)
    val now = System.currentTimeMillis()
    val whenText = when {
        now >= next.begin -> "Now · ends ${tf.format(Date(next.end))}"
        next.begin - now < 60 * 60_000L -> "in ${((next.begin - now) / 60_000L).coerceAtLeast(1)} min · ${tf.format(Date(next.begin))}"
        else -> "${dayLabel(next.begin)} ${tf.format(Date(next.begin))}–${tf.format(Date(next.end))}"
    }
    val where = if (locked) null else next.provider ?: next.location?.takeIf { it.isNotBlank() }
    val sub = if (locked) "Unlock to view" else listOfNotNull(whenText, where).joinToString(" · ")
    return ContentBinder.InfoCard(R.drawable.ic_event, title, sub, Colors.BLUE) {
        collapse()
        val join = next.joinUrl
        // Joinable and about to start (or running): one tap joins. Otherwise open the event.
        if (!locked && join != null && next.begin - System.currentTimeMillis() < 15 * 60_000L)
            launchIntent(Intent(Intent.ACTION_VIEW, Uri.parse(join)))
        else launchIntent(Intent(Intent.ACTION_VIEW, Uri.parse(next.eventUri)))
    }
}

internal fun IslandOverlay.dayLabel(t: Long): String {
    val cal = Calendar.getInstance()
    val today = cal.get(Calendar.DAY_OF_YEAR) to cal.get(Calendar.YEAR)
    cal.timeInMillis = t
    val that = cal.get(Calendar.DAY_OF_YEAR) to cal.get(Calendar.YEAR)
    return when {
        that == today -> "Today"
        that.first == today.first + 1 && that.second == today.second -> "Tomorrow"
        else -> android.text.format.DateUtils.formatDateTime(ctx, t,
            android.text.format.DateUtils.FORMAT_SHOW_WEEKDAY or android.text.format.DateUtils.FORMAT_ABBREV_WEEKDAY or
                android.text.format.DateUtils.FORMAT_SHOW_DATE or android.text.format.DateUtils.FORMAT_ABBREV_MONTH)
    }
}

// ------------------------------------------------------------------ inbox panel

internal fun IslandOverlay.openInboxPanel() {
    loadInbox()
    expand(IslandOverlay.INBOX_ID)
}

internal fun IslandOverlay.loadInbox() {
    Thread {
        val list = InboxStore.query(ctx, limit = 60).distinctBy { it.pkg + "|" + it.title }.take(5)
        val unread = InboxStore.unreadCount(ctx)
        handler.post {
            inboxCache = list; inboxUnread = unread
            if (expandedId == IslandOverlay.INBOX_ID) { lastKey = ""; lastSig = ""; refresh() }
        }
    }.start()
}

/** Called when the inbox changes (new notification, cleared…). */
internal fun IslandOverlay.onInboxChanged() {
    if (expandedId == IslandOverlay.INBOX_ID && input == null) loadInbox()
    refreshUnread(force = true)
}

internal fun IslandOverlay.isLocked() = prefs.privacyLock && ctx.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true

/** Start an activity from the overlay (works with Android 14+ background-start rules). */
internal fun IslandOverlay.launchIntent(intent: Intent) {
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val pi = PendingIntent.getActivity(ctx, intent.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    if (!sendPending(pi)) try { ctx.startActivity(intent) } catch (_: Exception) {}
}

internal fun IslandOverlay.startInput(forId: String, hint: String, replyTo: Pair<String, String>? = null, onSend: (String) -> Unit) {
    handler.removeCallbacks(collapseRunnable)
    collapseDeadlineUptime = 0L
    IslandRepository.get(forId)?.takeIf { isNotification(it) }?.let { IslandRepository.hold(it.id) }
    input = ContentBinder.InputState(hint, onSend, replyTo)
    inputFor = forId
    expandedId = forId
    stickyPeekId = null
    // Make the window focusable so the keyboard can type into it.
    params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
    params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or
        WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
    refresh(force = true)
    val et = input?.editText ?: return
    handler.postDelayed({
        et.requestFocus()
        ctx.getSystemService(InputMethodManager::class.java)?.showSoftInput(et, InputMethodManager.SHOW_IMPLICIT)
    }, 200)
}

// ---- "Catch me up" in the island (Smart Inbox, on-device AI Engine) ----

internal fun IslandOverlay.digestCard(title: String, text: String, actions: List<IslandAction>, done: Boolean, progress: Float? = null) = IslandActivity(
    id = IslandOverlay.DIGEST_ID, kind = Kind.LIVE, packageName = ctx.packageName, title = title, text = text,
    icon = ContextCompat.getDrawable(ctx, R.drawable.ic_spark), tintIcon = true, accent = com.mahdiwafy.capsule.core.Colors.PURPLE,
    compactText = if (done) "Catch-up" else "…", indeterminate = !done && progress == null, actions = actions,
    expiresAt = System.currentTimeMillis() + if (done) 120_000 else 600_000, contentHash = 7,
    onTap = { IslandRepository.remove(IslandOverlay.DIGEST_ID); launchIntent(Intent(ctx, com.mahdiwafy.capsule.InboxActivity::class.java)) },
)

internal fun IslandOverlay.renderDigest(st: com.mahdiwafy.capsule.core.ai.CatchUp.State) {
    val cu = com.mahdiwafy.capsule.core.ai.CatchUp
    val openInbox = IslandAction("Open Inbox", onClick = { closeDigest(); launchIntent(Intent(ctx, com.mahdiwafy.capsule.InboxActivity::class.java)) })
    val card = when (st) {
        is com.mahdiwafy.capsule.core.ai.CatchUp.State.Working -> digestCard(
            "Catching Up · ${cu.elapsed(st)} s",
            st.text?.takeIf { it.isNotBlank() }?.let { com.mahdiwafy.capsule.core.ai.SmartInbox.forIsland(it) } ?: cu.stepText(st),
            listOf(IslandAction("Cancel", onClick = { cu.cancel() })), false)
        is com.mahdiwafy.capsule.core.ai.CatchUp.State.Done -> digestCard(
            if (st.unchanged) "Catch-Up · nothing new" else "Catch-Up · ${st.count} notifications",
            com.mahdiwafy.capsule.core.ai.SmartInbox.forIsland(st.text),
            listOf(openInbox, IslandAction("Mark Read", onClick = { InboxStore.markAllRead(ctx); closeDigest() })), true)
        com.mahdiwafy.capsule.core.ai.CatchUp.State.Empty -> digestCard("All Caught Up", "Nothing new in the last day.", listOf(openInbox), true)
        is com.mahdiwafy.capsule.core.ai.CatchUp.State.Failed -> digestCard(st.title, st.message, when (st.reason) {
            com.mahdiwafy.capsule.core.ai.CatchUp.Reason.BUSY, com.mahdiwafy.capsule.core.ai.CatchUp.Reason.ERROR ->
                listOf(IslandAction("Try Again", onClick = { cu.dismiss(); catchUp() }))
            com.mahdiwafy.capsule.core.ai.CatchUp.Reason.OFF -> listOf(IslandAction("Settings", onClick = { closeDigest(); launchIntent(Intent(ctx, com.mahdiwafy.capsule.MainActivity::class.java).putExtra(com.mahdiwafy.capsule.MainActivity.EXTRA_TAB, com.mahdiwafy.capsule.MainActivity.TAB_SETTINGS)) }))
            else -> listOf(IslandAction("Settings", onClick = { closeDigest(); launchIntent(Intent(ctx, com.mahdiwafy.capsule.MainActivity::class.java).putExtra(com.mahdiwafy.capsule.MainActivity.EXTRA_TAB, com.mahdiwafy.capsule.MainActivity.TAB_SETTINGS)) }))
        }, true)
        com.mahdiwafy.capsule.core.ai.CatchUp.State.Idle -> { closeDigest(); return }
    }
    IslandRepository.upsert(card)
}

internal fun IslandOverlay.closeDigest() {
    digestShown = false
    com.mahdiwafy.capsule.core.ai.CatchUp.removeListener(digestListener)
    IslandRepository.remove(IslandOverlay.DIGEST_ID)
    com.mahdiwafy.capsule.core.ai.CatchUp.dismiss()
}

internal fun IslandOverlay.catchUp() {
    val cu = com.mahdiwafy.capsule.core.ai.CatchUp
    if (isLocked()) {
        IslandRepository.upsert(digestCard("Unlock to Catch Up", "Your catch-up includes message text, so it's hidden on the lock screen.", emptyList(), true))
        expand(IslandOverlay.DIGEST_ID); return
    }
    // Tapping again while it runs shows the running one; it never starts a second request.
    if (!cu.running) cu.start(ctx)
    if (!digestShown) { digestShown = true; cu.addListener(digestListener) } else renderDigest(cu.state)
    expand(IslandOverlay.DIGEST_ID)
}

// ---- Smart replies (needs an internal AI plugin; not in this build) ----

internal fun IslandOverlay.endInput() {
    input?.let { i -> if (i.loading) { i.loading = false; com.mahdiwafy.capsule.core.ai.AiGate.release(IslandOverlay.REPLY_LABEL) } }
    input?.editText?.let { et ->
        ctx.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(et.windowToken, 0)
    }
    input = null
    inputFor = null
    params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
    params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
    if (attached) applyWindow(root, params, touch = false)
}

// ------------------------------------------------------------------ launching

internal fun IslandOverlay.bgStartOptions() = ActivityOptions.makeBasic().apply {
    if (Build.VERSION.SDK_INT >= 34) {
        @Suppress("DEPRECATION")
        setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
    }
}.toBundle()

internal fun IslandOverlay.sendPending(pi: PendingIntent): Boolean = try {
    pi.send(ctx, 0, null, null, null, null, bgStartOptions())
    true
} catch (e: Exception) {
    false
}

/**
 * 1.4.59 (Wafy): swipe down on the expanded card opens the app in Samsung
 * pop-up view (freeform). ActivityOptions bundle carries launch bounds +
 * windowingMode=5 (freeform) written by AOSP key, so no hidden-API call is
 * needed; One UI honours it as pop-up view. ContentIntent first (deep link
 * into the chat/call), package launch intent as fallback, plain launch last.
 */
internal fun IslandOverlay.launchPopUp(a: com.mahdiwafy.capsule.core.IslandActivity) {
    val dm = ctx.resources.displayMetrics
    val b = com.mahdiwafy.capsule.core.PopupLogic.bounds(dm.widthPixels, dm.heightPixels)
    val rect = android.graphics.Rect(b[0], b[1], b[2], b[3])
    fun options(): android.os.Bundle {
        val opts = ActivityOptions.makeBasic()
        opts.setLaunchBounds(rect)
        val bundle = opts.toBundle()
        bundle.putInt(com.mahdiwafy.capsule.core.PopupLogic.KEY_WINDOWING_MODE,
            com.mahdiwafy.capsule.core.PopupLogic.WINDOWING_MODE_FREEFORM)
        bundle.putParcelable(com.mahdiwafy.capsule.core.PopupLogic.KEY_LAUNCH_BOUNDS, rect)
        if (Build.VERSION.SDK_INT >= 34) {
            @Suppress("DEPRECATION")
            bundle.putInt("android.pendingIntent.backgroundActivityStartMode",
                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
        }
        return bundle
    }
    // 1.4.60 (Wafy: worked only 1 of several tries, pop-up small): sending
    // the contentIntent first reuses the app's existing fullscreen task,
    // which silently ignores windowingMode/bounds. Launch the package as
    // a NEW freeform task first (MULTIPLE_TASK + LAUNCH_ADJACENT is the
    // documented separate-window recipe), then send the contentIntent
    // into that task for the deep link (chat/call) once it exists.
    var sent = false
    sent = try {
        val i = ctx.packageManager.getLaunchIntentForPackage(a.packageName)
        if (i == null) false else {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_MULTIPLE_TASK or
                Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT)
            ctx.startActivity(i, options()); true
        }
    } catch (_: Exception) { false }
    val pi = a.contentIntent
    if (sent && pi != null) {
        handler.postDelayed({
            try { pi.send(ctx, 0, null, null, null, null, options()) } catch (_: Exception) {}
        }, 450L)
    } else if (!sent && pi != null) {
        val fill = Intent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_MULTIPLE_TASK or Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT)
        sent = try { pi.send(ctx, 0, fill, null, null, null, options()); true }
        catch (_: Exception) { false }
    }
    if (!sent) launch(a.contentIntent, a.packageName)
    if (mode == IslandOverlay.Mode.EXPANDED) collapse()
    if (a.kind == com.mahdiwafy.capsule.core.Kind.MESSAGE ||
        a.kind == com.mahdiwafy.capsule.core.Kind.GENERIC) IslandRepository.remove(a.id)
}

internal fun IslandOverlay.launch(pi: PendingIntent?, pkg: String) {
    if (pi != null && sendPending(pi)) return
    try {
        ctx.packageManager.getLaunchIntentForPackage(pkg)?.let {
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(it)
        }
    } catch (_: Exception) {
    }
}
