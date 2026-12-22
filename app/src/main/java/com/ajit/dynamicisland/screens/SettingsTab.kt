package com.ajit.dynamicisland.screens

import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.ajit.dynamicisland.MainActivity
import com.ajit.dynamicisland.OnboardingActivity
import com.ajit.dynamicisland.PageActivity
import com.ajit.dynamicisland.R
import com.ajit.dynamicisland.core.Backup
import com.ajit.dynamicisland.core.IslandTools
import com.ajit.dynamicisland.core.Prefs
import com.ajit.dynamicisland.core.modules.ModuleRegistry
import com.ajit.dynamicisland.ui.Themes
import com.ajit.dynamicisland.ui.hig.Hig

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
            com.google.android.material.dialog.MaterialAlertDialogBuilder(a)
                .setTitle("Restore this backup?")
                .setMessage("Settings from Capsule ${data.appVersion.ifBlank { "?" }}" +
                    (if (data.exportedAt > 0) ", exported ${android.text.format.DateFormat.getDateFormat(a).format(java.util.Date(data.exportedAt))}" else "") +
                    " will replace your current settings. Permissions are not in the backup and stay as they are on this phone.")
                .setPositiveButton("Restore") { _, _ -> restore(data) }
                .setNegativeButton("Cancel", null)
                .show()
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
            com.google.android.material.dialog.MaterialAlertDialogBuilder(a)
                .setTitle("Settings restored")
                .setMessage("Android doesn't let backups carry permissions. Still to grant:\n\n" +
                    missing.joinToString("\n") { "• $it" })
                .setPositiveButton("Open setup") { _, _ ->
                    a.startActivity(Intent(a, OnboardingActivity::class.java).putExtra(OnboardingActivity.EXTRA_STEP, 1))
                }
                .setNegativeButton("Later", null)
                .show()
        }
    }

    private fun toast(t: String) = Toast.makeText(a, t, Toast.LENGTH_LONG).show()

    private fun open(key: String) = PageActivity.open(a, key)
    private fun web(url: String) = Setup.tryStart(a, Intent(Intent.ACTION_VIEW, Uri.parse(url)))


    override fun refresh() {
        dynamic.removeAllViews()
        if (Setup.ready(a)) hig.section(dynamic, footer = "Add the Capsule tile to Quick Settings to turn it on or off from anywhere.")
            .add(onOffToggle(a, hig, prefs) { refresh() })
        val island = hig.section(dynamic, "Capsule")
        island.add(hig.nav("Look and fit", R.drawable.ic_palette, Hig.Tile.PURPLE, value = Themes.byId(prefs.theme).name) { open(PageActivity.LOOK) })
        island.add(hig.nav("What shows", R.drawable.ic_eye, Hig.Tile.BLUE) { open(PageActivity.SHOWS) })
        island.add(hig.nav("Behaviour", R.drawable.ic_hand, Hig.Tile.ORANGE) { open(PageActivity.BEHAVIOUR) })
        island.add(hig.nav("Apps", R.drawable.ic_apps, Hig.Tile.INDIGO, value = appsValue()) { open(PageActivity.APPS) })
        island.add(hig.nav("Capsule tools", R.drawable.ic_tab_modules, Hig.Tile.TEAL, value = prefs.tools.size.toString()) { open(PageActivity.TOOLS) })

        val notif = hig.section(dynamic, "Notifications")
        notif.add(hig.nav("Inbox", R.drawable.ic_inbox, Hig.Tile.BLUE, value = if (prefs.inboxEnabled) "${prefs.inboxDays} days" else "Off") { open(PageActivity.INBOX) })
        notif.add(hig.nav("Smart Inbox", R.drawable.ic_spark, Hig.Tile.PURPLE, value = "Not in this build") { open(PageActivity.SMART) })
        notif.add(hig.nav("Duplicate pop-ups", R.drawable.ic_bell_off, Hig.Tile.RED) { open(PageActivity.POPUPS) })

        val help = hig.section(dynamic, "Setup and help")
        help.add(hig.nav("Permissions", R.drawable.ic_shield, Hig.Tile.GREEN, value = if (Setup.ready(a)) "On" else "Needs setup") {
            a.startActivity(Intent(a, OnboardingActivity::class.java).putExtra(OnboardingActivity.EXTRA_STEP, 1))
        })
        help.add(hig.nav("Keep it running", R.drawable.ic_battery, Hig.Tile.GREEN) {
            a.startActivity(Intent(a, OnboardingActivity::class.java).putExtra(OnboardingActivity.EXTRA_STEP, 2))
        })
        help.add(hig.nav("Gestures", R.drawable.ic_hand, Hig.Tile.GRAY) { open(PageActivity.GESTURES) })
        help.add(hig.nav("Diagnostics", R.drawable.ic_info, Hig.Tile.GRAY) { open(PageActivity.DIAGNOSTICS) })

        val backup = hig.section(dynamic, "Backup",
            "One JSON file with all settings: look, behaviour, haptics, shake, tools layout, " +
                "plugin settings and your weather place. Permissions can't be backed up — " +
                "after a restore, Capsule lists what still needs granting.")
        backup.add(hig.nav("Back up settings", R.drawable.ic_download, Hig.Tile.GREEN) {
            val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.US).format(java.util.Date())
            exportLauncher.launch("capsule-backup-$stamp.json")
        })
        backup.add(hig.nav("Restore settings", R.drawable.ic_stack, Hig.Tile.ORANGE) {
            importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
        })

        val about = hig.section(dynamic, "About",
            "Capsule v${a.packageManager.getPackageInfo(a.packageName, 0).versionName} · Open source (MIT) · " +
                "Android 12+ phones with a punch-hole or notch. Based on Dynamic Island by Ajit Kumar Pal (MIT).")
        about.add(hig.nav("Software Update", R.drawable.ic_download, Hig.Tile.GRAY) {
            web("https://github.com/mahdiwafy/dynamic-island-android/releases/latest")
        })
        about.add(hig.nav("Privacy", R.drawable.ic_shield, Hig.Tile.BLUE) { web("https://github.com/mahdiwafy/dynamic-island-android/blob/custom-poni/PRIVACY.md") })
        about.add(hig.nav("Source code and help", R.drawable.ic_code, Hig.Tile.BLACK) { web("https://github.com/mahdiwafy/dynamic-island-android") })
    }

    private fun appsValue(): String {
        val seen = prefs.seenApps().size
        val blocked = prefs.blockedApps().size
        return if (seen == 0) "" else "${seen - blocked} of $seen"
    }
}
