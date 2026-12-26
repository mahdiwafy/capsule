package com.mahdiwafy.capsule.screens

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.text.TextUtils
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.mahdiwafy.capsule.Brand
import com.mahdiwafy.capsule.R
import com.mahdiwafy.capsule.core.Prefs
import com.mahdiwafy.capsule.service.IslandAccessibilityService
import com.mahdiwafy.capsule.service.IslandNotificationListener

/** Permission checks and the system screens the app sends people to. Shared by onboarding and Settings. */
object Setup {
    fun notificationAccess(ctx: Context) = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

    /** What the system says vs what is actually running. The enabled list
     *  alone lies: after a crash (or a force-stop) Android keeps Capsule in
     *  ENABLED_ACCESSIBILITY_SERVICES while the service is dead and
     *  accessibility_enabled drops to 0 — the old check still reported
     *  "on", so the app showed setup as done while no island existed. */
    enum class AccessibilityState { OFF, ENABLED_NOT_RUNNING, RUNNING }

    fun accessibilityState(listed: Boolean, running: Boolean): AccessibilityState = when {
        running -> AccessibilityState.RUNNING
        listed -> AccessibilityState.ENABLED_NOT_RUNNING
        else -> AccessibilityState.OFF
    }

    /** Capsule is named in the system's enabled-services list (full or
     *  short component form; OEMs store either). */
    fun accessibilityListed(ctx: Context): Boolean {
        val comp = ComponentName(ctx, IslandAccessibilityService::class.java)
        val names = setOf(comp.flattenToString(), comp.flattenToShortString())
        val enabled = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':').apply { setString(enabled) }
        return splitter.any { it in names }
    }

    fun accessibilityState(ctx: Context): AccessibilityState =
        accessibilityState(accessibilityListed(ctx), IslandAccessibilityService.running)

    /** True only when the service is actually bound and drawing. */
    fun accessibility(ctx: Context): Boolean =
        accessibilityState(ctx) == AccessibilityState.RUNNING

    fun bluetooth(ctx: Context) = ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    /** Do Not Disturb (notification policy) access: Android/One UI
     *  may require it before an app can set the ringer to Silent
     *  (or leave Silent) — the volume pill's speaker-icon tap
     *  (1.4.38) checks this and sends the user here instead of
     *  failing silently. */
    fun notificationPolicyAccess(ctx: Context): Boolean =
        ctx.getSystemService(android.app.NotificationManager::class.java)
            ?.isNotificationPolicyAccessGranted == true

    fun openNotificationPolicyAccess(ctx: Context) {
        try {
            ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            try { ctx.startActivity(appDetails(ctx).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            catch (_: Exception) {}
        }
    }

    /** Both required permissions granted. */
    fun ready(ctx: Context) = notificationAccess(ctx) && accessibility(ctx)

    fun tryStart(a: Activity, vararg intents: Intent) {
        for (i in intents) {
            try { a.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (_: Exception) {}
        }
        Toast.makeText(a, "Couldn't open that screen on this phone", Toast.LENGTH_LONG).show()
    }

    fun appDetails(ctx: Context, pkg: String = ctx.packageName) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))

    fun openNotificationAccess(a: Activity) = disclose(a) {
        tryStart(a,
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(a, IslandNotificationListener::class.java).flattenToString()),
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    fun openAccessibility(a: Activity) = disclose(a) {
        val msg = if (accessibilityState(a) == AccessibilityState.ENABLED_NOT_RUNNING)
            "Capsule is on but stopped — switch it off, then on again"
        else "Find \"Capsule\" under Downloaded apps and switch it on"
        Toast.makeText(a, msg, Toast.LENGTH_LONG).show()
        tryStart(a, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    fun openAppInfo(a: Activity, pkg: String = a.packageName) = tryStart(a, appDetails(a, pkg))

    // ---- keep it running (brand-specific) ----

    class KeepAliveStep(val title: String, val subtitle: String, val run: (Activity) -> Unit)

    fun keepAliveSteps(brand: Brand): List<KeepAliveStep> = if (brand == Brand.XIAOMI) listOf(
        KeepAliveStep("Autostart", "Allow Capsule to start by itself") { a ->
            tryStart(a, Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")), appDetails(a))
        },
        KeepAliveStep("Battery saver", "Set to No restrictions") { a ->
            tryStart(a, Intent().setComponent(ComponentName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"))
                .putExtra("package_name", a.packageName).putExtra("package_label", a.getString(R.string.app_name)),
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS), appDetails(a))
        },
        KeepAliveStep("Other permissions", "Allow Show on lock screen and pop-up windows") { a ->
            tryStart(a, Intent("miui.intent.action.APP_PERM_EDITOR").setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
                .putExtra("extra_pkgname", a.packageName), appDetails(a))
        },
    ) else listOfNotNull(
        brand.autostart?.let { comp -> KeepAliveStep("Auto-launch", "Allow background start") { a -> tryStart(a, Intent().setComponent(comp), appDetails(a)) } },
        KeepAliveStep("Battery", "Set to Unrestricted / Don't optimise") { a -> tryStart(a, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS), appDetails(a)) },
        KeepAliveStep("App info", "Battery and notification settings") { a -> openAppInfo(a) },
    )

    fun guideUrl(brand: Brand) = "https://dontkillmyapp.com/${brand.slug}"

    /** Prominent disclosure shown once before sending people to grant sensitive access. */
    fun disclose(a: Activity, then: () -> Unit) {
        val prefs = Prefs(a)
        if (prefs.sp.getBoolean("disclosure_ok", false)) { then(); return }
        com.mahdiwafy.capsule.ui.hig.Sheet.show(a, "How Capsule Uses This Access",
            message =
                "• Notification access: reads notifications and media sessions on this phone only, to show them in the island and let you reply or control playback.\n\n" +
                    "• Accessibility service: used only to draw the island above the status bar and lock screen, and to know which app is open so it can hide that app's own activity. It does not read text on your screen.\n\n" +
                    "• Nothing leaves your phone, except the weather plugin asking Open-Meteo for a forecast for your chosen place (about 1 km accuracy) when weather is on. No ads, no analytics."
            ,
            actions = listOf(com.mahdiwafy.capsule.ui.hig.Sheet.Action(
                "Agree and Continue", com.mahdiwafy.capsule.ui.hig.Sheet.Kind.PRIMARY) {
                prefs.set("disclosure_ok", true); then()
            }), cancelLabel = "Not Now")
    }
}
