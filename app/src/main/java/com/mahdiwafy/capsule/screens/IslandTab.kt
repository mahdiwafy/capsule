package com.mahdiwafy.capsule.screens

import android.content.Intent
import android.text.format.DateUtils
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import com.mahdiwafy.capsule.InboxActivity
import com.mahdiwafy.capsule.OnboardingActivity
import com.mahdiwafy.capsule.PageActivity
import com.mahdiwafy.capsule.R
import com.mahdiwafy.capsule.core.Demo
import com.mahdiwafy.capsule.core.IslandTools
import com.mahdiwafy.capsule.core.NotificationParser
import com.mahdiwafy.capsule.core.Prefs
import com.mahdiwafy.capsule.core.inbox.InboxEntry
import com.mahdiwafy.capsule.core.inbox.InboxFilter
import com.mahdiwafy.capsule.core.inbox.InboxStore
import com.mahdiwafy.capsule.core.modules.ModuleRegistry
import com.mahdiwafy.capsule.service.IslandAccessibilityService
import com.mahdiwafy.capsule.ui.hig.Hig
import com.mahdiwafy.capsule.ui.tabularNums
import com.mahdiwafy.capsule.ui.hig.Sheet

/** Tab 1: what the island is doing, whether it's working, the Inbox, plugin tiles, tools and Try it. */
class IslandTab(private val a: AppCompatActivity, private val hig: Hig) : Tab {
    private val prefs = Prefs(a)
    private val page = hig.page("Island")
    override val root: View get() = page.root
    private val preview = IslandPreview(a)
    private val dynamic = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }

    init {
        page.column.addView(preview, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, hig.dp(96)))
        page.column.addView(dynamic, hig.mp())
    }

    /** Badge for the tab bar: "!" when setup is incomplete, else unread count. */
    fun badge(unread: Int): String? = when {
        !Setup.ready(a) -> "!"
        unread > 0 -> if (unread > 99) "99+" else unread.toString()
        else -> null
    }

    override fun refresh() {
        preview.render()
        dynamic.removeAllViews()
        status()
        inbox()
        pluginTiles()
        tools()
        tryIt()
    }

    fun refreshPreview() = preview.render()

    private fun status() {
        val s = hig.section(dynamic)
        when {
            !Setup.ready(a) -> s.add(hig.row("Finish Setup",
                listOfNotNull(if (!Setup.notificationAccess(a)) "Notifications" else null,
                    if (Setup.accessibilityState(a) == Setup.AccessibilityState.OFF) "Accessibility" else null)
                    .joinToString(" + ") + " off",
                hig.tile(R.drawable.ic_info, Hig.Tile.ORANGE), chevron = true,
                onClick = { a.startActivity(Intent(a, OnboardingActivity::class.java).putExtra(OnboardingActivity.EXTRA_STEP, 1)) }))
            Setup.accessibilityState(a) == Setup.AccessibilityState.ENABLED_NOT_RUNNING ->
                s.add(hig.row("Accessibility stopped",
                    "On in Settings but not running — switch Capsule off and on again",
                    hig.tile(R.drawable.ic_info, Hig.Tile.ORANGE), chevron = true,
                    onClick = { Setup.openAccessibility(a) }))
            !IslandAccessibilityService.running -> s.add(hig.row("Not running",
                "Check Background settings", hig.tile(R.drawable.ic_battery, Hig.Tile.ORANGE), chevron = true,
                onClick = { a.startActivity(Intent(a, OnboardingActivity::class.java).putExtra(OnboardingActivity.EXTRA_STEP, 2)) }))
            else -> {
                s.add(onOffToggle(a, hig, prefs) { refresh() })
            }
        }
    }

    private fun inbox() {
        val s = hig.section(dynamic, "Inbox", action = "See all" to { a.startActivity(Intent(a, InboxActivity::class.java)) })
        if (!prefs.inboxEnabled) {
            s.add(hig.toggle("Keep notifications", false, "Encrypted on this phone") { on -> prefs.set(Prefs.INBOX_ENABLED, on); refresh() })
            return
        }
        val placeholder = hig.row("Loading…", titleColor = hig.secondary)
        s.add(placeholder)
        Thread {
            val items = runCatching { InboxStore.query(a, InboxFilter.UNREAD, null, 3) }.getOrDefault(emptyList())
            val unread = runCatching { InboxStore.unreadCount(a) }.getOrDefault(0)
            a.runOnUiThread {
                if (a.isFinishing) return@runOnUiThread
                (placeholder.parent as? ViewGroup)?.removeView(placeholder)
                s.clear()
                if (false)
                    s.add(hig.row("Catch me up", "A short summary of what's unread, made on this phone", hig.tile(R.drawable.ic_spark, Hig.Tile.PURPLE), chevron = true,
                        onClick = { a.startActivity(Intent(a, InboxActivity::class.java).putExtra(InboxActivity.EXTRA_CATCH_UP, true)) }))
                if (items.isEmpty()) s.add(hig.row("No unread", leading = hig.tile(R.drawable.ic_inbox, Hig.Tile.BLUE)))
                items.forEach { e -> s.add(entryRow(e)) }
                if (unread > items.size) s.add(hig.action("Show all $unread unread") { a.startActivity(Intent(a, InboxActivity::class.java)) })
                (a as? com.mahdiwafy.capsule.MainActivity)?.setIslandBadge(unread)
            }
        }.start()
    }

    private fun entryRow(e: InboxEntry) = hig.row(
        e.title.ifBlank { e.app }, e.text.take(120), hig.iconView(NotificationParser.appIcon(a, e.pkg), 30),
        value = DateUtils.getRelativeTimeSpanString(e.posted, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE),
        onClick = { a.startActivity(Intent(a, InboxActivity::class.java)) },
    )

    /** Tiles that internal plugins keep up to date (next meeting, weather…). */
    private var lastTileSig = ""
    private fun pluginTiles() {
        val tiles = ModuleRegistry.tiles.value
        if (tiles.isEmpty()) { lastTileSig = ""; return }
        val sig = tiles.joinToString("|") { "${it.pkg}:${it.title}:${it.text}" }
        val changed = sig != lastTileSig; lastTileSig = sig
        val s = hig.section(dynamic, "Plugins")
        if (changed) {
            // Tile content changed (new meeting / weather): settle in instead
            // of the whole section teleporting on refresh.
            s.container.alpha = 0.35f; s.container.translationY = hig.dp(8).toFloat()
            s.container.animate().alpha(1f).translationY(0f).setDuration(Hig.Motion.DURATION)
                .setInterpolator(Hig.Motion.interpolator()).start()
        }
        tiles.forEach { t ->
            val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            box.addView(hig.row(t.title, t.text, hig.iconView(t.icon, 30), chevron = t.onTap != null, onClick = t.onTap))
            if (t.actions.isNotEmpty()) box.addView(hig.pills(t.actions.mapIndexed { i, act -> hig.pill(act.first, filled = i == 0) { act.second() } }))
            s.add(box)
        }
    }

    private fun tools() {
        val ids = prefs.tools
        val s = hig.section(dynamic, "Tools")
        s.add(hig.nav("Panel", R.drawable.ic_apps, Hig.Tile.INDIGO, value = ids.size.toString()) {
            PageActivity.open(a, PageActivity.TOOLS)
        })
        s.add(hig.nav("Pinned Note", R.drawable.ic_note, Hig.Tile.YELLOW, value = prefs.note.ifBlank { "None" }) { pinNote() })
    }

    private fun pinNote() {
        val til = com.google.android.material.textfield.TextInputLayout(a, null, com.google.android.material.R.attr.textInputOutlinedStyle).apply { hint = "e.g. Gate B12 · Boarding 18:40"; shapeAppearanceModel = com.mahdiwafy.capsule.ui.continuousShape(hig.dp(12).toFloat()) }
        val et = com.google.android.material.textfield.TextInputEditText(til.context).tabularNums().apply { setText(prefs.note) }
        til.addView(et)
        Sheet.show(a, "Pinned Note", content = til, actions = listOf(
            Sheet.Action("Unpin", Sheet.Kind.DESTRUCTIVE) { IslandTools.pinNote(a, ""); refresh() },
            Sheet.Action("Pin", Sheet.Kind.PRIMARY) { IslandTools.pinNote(a, et.text?.toString().orEmpty()); refresh() },
        ))
    }

    private fun tryIt() {
        val s = hig.section(dynamic, "Try It", when { !IslandAccessibilityService.running -> "Turn Capsule on first."; !prefs.islandOn -> "Capsule is off."; else -> null })
        fun p(t: String, f: () -> Unit) = hig.pill(t) { f() }
        s.add(hig.flow(listOf(
            p("Message") { Demo.message(a) }, p("Incoming call") { Demo.incomingCall(a) }, p("Download") { Demo.download(a) },
            p("10 s timer") { IslandTools.startTimer(a, 10_000) }, p("Stopwatch") { IslandTools.startStopwatch(a) },
            p("Charging") { Demo.charging(a) }, p("Payment") { Demo.payment(a) }, p("Earbuds") { Demo.earbuds(a) },
            p("Live score") { Demo.liveScore(a) }, p("Screen recording") { Demo.recording(a) }, p("Unlock") { Demo.unlock(a) },
            p("Three at once") { Demo.threeAtOnce(a) }, p("Clear") { Demo.clear() },
        )))
    }
}

interface Tab {
    val root: View
    fun refresh()
}

/**
 * The master switch, like Wi-Fi at the top of iPhone Settings. Off hides the island at once; the Inbox,
 * plugins and tools keep their settings. Also in Settings and as a Quick Settings tile.
 */
internal fun onOffToggle(a: android.app.Activity, hig: Hig, prefs: Prefs, after: () -> Unit) =
    hig.toggle("Capsule", prefs.islandOn,
        if (prefs.islandOn) "Long-press for tools" else "Off — Inbox still collects",
        R.drawable.ic_tab_island, Hig.Tile.BLACK) { on -> prefs.set(Prefs.ISLAND_ON, on); after() }
