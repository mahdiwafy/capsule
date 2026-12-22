package com.mahdiwafy.capsule.screens

import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.mahdiwafy.capsule.MainActivity
import com.mahdiwafy.capsule.OnboardingActivity
import com.mahdiwafy.capsule.PageActivity
import com.mahdiwafy.capsule.R
import com.mahdiwafy.capsule.core.Backup
import com.mahdiwafy.capsule.core.IslandTools
import com.mahdiwafy.capsule.core.Prefs
import com.mahdiwafy.capsule.core.UpdateChecker
import com.mahdiwafy.capsule.core.modules.ModuleRegistry
import com.mahdiwafy.capsule.ui.Themes
import com.mahdiwafy.capsule.ui.hig.Hig
import com.mahdiwafy.capsule.ui.hig.Sheet

/** Tab 3: every setting, grouped like iPhone Settings; each row opens its own page. */
class SettingsTab(private val a: AppCompatActivity, private val hig: Hig) : Tab {
    private val prefs = Prefs(a)
    private val page = hig.page("Settings")
    override val root: View get() = page.root
    private val dynamic = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }

    init { page.column.addView(dynamic, hig.mp()) }

    // Backup/restore via the Storage Access Framework: the user picks where
    // the JSON file lives, no storage permission needed.
    private val exportLauncher = a.registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@registerForActivityResult
        try {
            a.contentResolver.openOutputStream(uri)?.use { it.write(Backup.exportJson(a).toByteArray()) }
                ?: throw IllegalStateException("no output stream")
            toast("Backup saved")
        } catch (e: Exception) {
            toast("Backup failed: ${e.message}")
        }
    }

    private val importLauncher = a.registerForActivityResult(
        ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        try {
            val json = a.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
                ?: throw IllegalStateException("could not read that file")
            val data = Backup.decode(json)
            Sheet.show(a, "Restore Backup?",
                "Capsule ${data.appVersion.ifBlank { "?" }}" +
                    (if (data.exportedAt > 0) " · ${android.text.format.DateFormat.getDateFormat(a).format(java.util.Date(data.exportedAt))}" else "") +
                    "\nThis replaces your current settings.",
                actions = listOf(Sheet.Action("Restore", Sheet.Kind.PRIMARY) { restore(data) }))
        } catch (e: Backup.BackupException) {
            toast(e.message ?: "Not a Capsule backup")
        } catch (e: Exception) {
            toast("Restore failed: ${e.message}")
        }
    }

    private fun restore(data: Backup.Data) {
        Backup.apply(a, data)
        // Make everything pick the restored settings up right away.
        ModuleRegistry.rescan()
        IslandTools.restore(a)
        refresh()
        val missing = Backup.missingPermissions(a)
        if (missing.isEmpty()) {
            toast("Settings restored")
        } else {
            Sheet.show(a, "Settings Restored",
                "Still to grant:\n" + missing.joinToString("\n") { "• $it" },
                actions = listOf(Sheet.Action("Open Setup", Sheet.Kind.PRIMARY) {
                    a.startActivity(Intent(a, OnboardingActivity::class.java).putExtra(OnboardingActivity.EXTRA_STEP, 1))
                }), cancelLabel = "Later")
        }
    }

    private fun toast(t: String) = Toast.makeText(a, t, Toast.LENGTH_LONG).show()

    private fun open(key: String) = PageActivity.open(a, key)
    private fun web(url: String) = Setup.tryStart(a, Intent(Intent.ACTION_VIEW, Uri.parse(url)))


    private var checking = false

    override fun refresh() {
        dynamic.removeAllViews()
        UpdateChecker.pending(a)?.let { rel ->
            val s = hig.section(dynamic)
            s.add(hig.row("Capsule ${rel.version} available", "Tap to download and install",
                hig.tile(R.drawable.ic_download, Hig.Tile.BLUE), chevron = true,
                onClick = { UpdateUi.showAvailable(a, rel) }))
        }
        if (Setup.ready(a)) hig.section(dynamic).add(onOffToggle(a, hig, prefs) { refresh() })

        val island = hig.section(dynamic, "Capsule")
        island.add(hig.nav("Look", R.drawable.ic_palette, Hig.Tile.PURPLE, value = Themes.byId(prefs.theme).name) { open(PageActivity.LOOK) })
        island.add(hig.nav("Content", R.drawable.ic_eye, Hig.Tile.BLUE) { open(PageActivity.SHOWS) })
        island.add(hig.nav("Behaviour", R.drawable.ic_hand, Hig.Tile.ORANGE) { open(PageActivity.BEHAVIOUR) })
        island.add(hig.nav("Apps", R.drawable.ic_apps, Hig.Tile.INDIGO, value = appsValue()) { open(PageActivity.APPS) })
        island.add(hig.nav("Tools", R.drawable.ic_tab_modules, Hig.Tile.TEAL, value = prefs.tools.size.toString()) { open(PageActivity.TOOLS) })

        val notif = hig.section(dynamic, "Notifications")
        notif.add(hig.nav("Inbox", R.drawable.ic_inbox, Hig.Tile.BLUE, value = if (prefs.inboxEnabled) "${prefs.inboxDays} days" else "Off") { open(PageActivity.INBOX) })
        notif.add(hig.nav("Smart Inbox", R.drawable.ic_spark, Hig.Tile.PURPLE, value = "Unavailable") { open(PageActivity.SMART) })
        notif.add(hig.nav("Pop-ups", R.drawable.ic_bell_off, Hig.Tile.RED) { open(PageActivity.POPUPS) })

        val help = hig.section(dynamic, "Help")
        help.add(hig.nav("Permissions", R.drawable.ic_shield, Hig.Tile.GREEN, value = if (Setup.ready(a)) "On" else "Set up") {
            a.startActivity(Intent(a, OnboardingActivity::class.java).putExtra(OnboardingActivity.EXTRA_STEP, 1))
        })
        help.add(hig.nav("Background", R.drawable.ic_battery, Hig.Tile.GREEN) {
            a.startActivity(Intent(a, OnboardingActivity::class.java).putExtra(OnboardingActivity.EXTRA_STEP, 2))
        })
        help.add(hig.nav("Gestures", R.drawable.ic_hand, Hig.Tile.GRAY) { open(PageActivity.GESTURES) })
        help.add(hig.nav("Diagnostics", R.drawable.ic_info, Hig.Tile.GRAY) { open(PageActivity.DIAGNOSTICS) })

        val backup = hig.section(dynamic, "Backup", "Permissions are not included.")
        backup.add(hig.nav("Back Up", R.drawable.ic_download, Hig.Tile.GREEN) {
            val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.US).format(java.util.Date())
            exportLauncher.launch("capsule-backup-$stamp.json")
        })
        backup.add(hig.nav("Restore", R.drawable.ic_stack, Hig.Tile.ORANGE) {
            importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
        })

        val about = hig.section(dynamic, "About")
        about.add(hig.row("Version", leading = hig.tile(R.drawable.ic_info, Hig.Tile.GRAY),
            value = UpdateChecker.currentVersion(a)))
        about.add(hig.toggle("Automatic Updates", prefs.autoUpdate, "Check daily on open",
            R.drawable.ic_download, Hig.Tile.BLUE) { on ->
            UpdateChecker.setAutoEnabled(a, on)
            if (on) requestNotificationPermission()
        })
        about.add(hig.nav("Check for Updates", R.drawable.ic_download, Hig.Tile.GRAY,
            value = if (checking) "Checking…" else null) { checkNow() })
        about.add(hig.nav("Privacy", R.drawable.ic_shield, Hig.Tile.BLUE) {
            web("https://github.com/${UpdateChecker.REPO}/blob/custom-poni/PRIVACY.md")
        })
        about.add(hig.nav("Source Code", R.drawable.ic_code, Hig.Tile.BLACK) {
            web("https://github.com/${UpdateChecker.REPO}")
        })
    }

    private fun requestNotificationPermission() {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            a.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED)
            a.requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1101)
    }

    private fun checkNow() {
        if (checking) return
        checking = true; refresh()
        requestNotificationPermission()
        UpdateChecker.checkAsync(a, force = true) { r ->
            checking = false
            if (a.isFinishing) return@checkAsync
            when (r) {
                is UpdateChecker.Result.Available -> {
                    UpdateChecker.notifyIfNew(a, r.release)
                    refresh(); UpdateUi.showAvailable(a, r.release)
                }
                UpdateChecker.Result.UpToDate -> { refresh(); toast("Capsule is up to date") }
                UpdateChecker.Result.NoRelease -> { refresh(); toast("No releases yet") }
                is UpdateChecker.Result.Failed -> { refresh(); toast("Couldn't check: ${r.message}") }
                UpdateChecker.Result.Skipped -> refresh()
            }
        }
    }

    private fun appsValue(): String {
        val seen = prefs.seenApps().size
        val blocked = prefs.blockedApps().size
        return if (seen == 0) "" else "${seen - blocked} of $seen"
    }
}
