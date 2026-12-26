package com.mahdiwafy.capsule.core

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.mahdiwafy.capsule.screens.Setup
import org.json.JSONArray
import org.json.JSONObject

/**
 * Capsule settings backup/restore (poni34).
 *
 * One JSON file with EVERY settings store, enumerated from shared_prefs on
 * disk (never a manual list that can miss one): main prefs (look, behaviour,
 * haptics, shake, tools layout, pinned note, idle items, per-app rules /
 * blocklist / move-to-island), plugin on/off, and every plugin's settings
 * (calendar choice, weather place, …).
 * Weather forecast cache and alert memory are not settings and are excluded.
 * The encrypted notification Inbox is not settings either and stays out.
 *
 * System permissions cannot be backed up (Android does not allow it), so after
 * a restore [missingPermissions] lists what still needs granting — this is
 * also the migration path when the package name changes one day: install,
 * restore, grant permissions, done.
 *
 * Values are type-tagged so Int/Long/Float/String/Boolean/StringSet survive
 * the round trip exactly. Pure encode/decode is unit-tested.
 */
object Backup {
    const val FORMAT = "capsule-backup"
    const val VERSION = 1

    /** Stores that exist today; [collect] also enumerates shared_prefs on disk. */
    val KNOWN_FILES = listOf("island", "plugins", "plugin_calendar", "plugin_weather")

    /** A prefs file name we are willing to read/write from a backup file. */
    private val SAFE_NAME = Regex("[A-Za-z0-9_.-]+")
    fun isSafeFileName(name: String) = SAFE_NAME.matches(name) && !name.startsWith(".")

    /** Cache/alert-memory keys in plugin_weather that are not settings. */
    private val EXCLUDED = mapOf(
        "plugin_weather" to setOf("forecast", "air", "fetched", "rain_at", "air_cat", "air_day"),
        // Update-check cache is not a setting (the on/off toggle is, and stays).
        "island" to setOf("update_last_check", "update_etag", "update_latest_version",
            "update_latest_url", "update_latest_name", "update_notified_version"),
    )

    class BackupException(message: String) : Exception(message)

    data class Data(
        val exportedAt: Long,
        val appVersion: String,
        val files: Map<String, Map<String, Any>>,
    )

    // ---- pure encode/decode ----

    fun encode(files: Map<String, Map<String, Any?>>, exportedAt: Long, appVersion: String): String {
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("version", VERSION)
        root.put("app", "Capsule")
        root.put("appVersion", appVersion)
        root.put("exportedAt", exportedAt)
        val filesJson = JSONObject()
        for ((file, entries) in files) {
            if (!isSafeFileName(file)) continue
            val obj = JSONObject()
            for ((key, value) in entries) {
                if (key in (EXCLUDED[file] ?: emptySet())) continue
                obj.put(key, encodeValue(value) ?: continue)
            }
            filesJson.put(file, obj)
        }
        root.put("files", filesJson)
        return root.toString(2)
    }

    private fun encodeValue(value: Any?): JSONObject? = when (value) {
        is Boolean -> JSONObject().put("t", "b").put("v", value)
        is Int -> JSONObject().put("t", "i").put("v", value)
        is Long -> JSONObject().put("t", "l").put("v", value)
        is Float -> JSONObject().put("t", "f").put("v", value.toDouble())
        is String -> JSONObject().put("t", "s").put("v", value)
        is Set<*> -> JSONObject().put("t", "ss").put("v", JSONArray(value.filterIsInstance<String>().sorted()))
        else -> null
    }

    fun decode(json: String): Data {
        val root = try {
            JSONObject(json)
        } catch (e: Exception) {
            throw BackupException("That file is not a Capsule backup (invalid JSON).")
        }
        if (root.optString("format") != FORMAT)
            throw BackupException("That file is not a Capsule backup.")
        val version = root.optInt("version", -1)
        if (version < 1) throw BackupException("That backup has no version.")
        if (version > VERSION)
            throw BackupException("That backup is from a newer Capsule (format v$version). Update Capsule first.")
        val filesJson = root.optJSONObject("files")
            ?: throw BackupException("That backup contains no settings.")
        val files = LinkedHashMap<String, Map<String, Any>>()
        // Every store in the file, not a hard-coded list: a future plugin's
        // prefs (plugin_<id>) restore too. Unsafe names are skipped.
        for (file in filesJson.keys()) {
            if (!isSafeFileName(file)) continue
            val obj = filesJson.optJSONObject(file) ?: continue
            val entries = LinkedHashMap<String, Any>()
            for (key in obj.keys()) {
                if (key in (EXCLUDED[file] ?: emptySet())) continue
                decodeValue(obj.optJSONObject(key))?.let { entries[key] = it }
            }
            files[file] = entries
        }
        if (files.isEmpty()) throw BackupException("That backup contains no settings.")
        return Data(root.optLong("exportedAt"), root.optString("appVersion"), files)
    }

    private fun decodeValue(obj: JSONObject?): Any? {
        obj ?: return null
        return when (obj.optString("t")) {
            "b" -> if (obj.has("v")) obj.optBoolean("v") else null
            "i" -> if (obj.has("v")) obj.optInt("v") else null
            "l" -> if (obj.has("v")) obj.optLong("v") else null
            "f" -> if (obj.has("v")) obj.optDouble("v").toFloat() else null
            "s" -> if (obj.has("v")) obj.optString("v") else null
            "ss" -> obj.optJSONArray("v")?.let { arr ->
                (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotEmpty() } }.toSet()
            }
            else -> null
        }
    }

    // ---- Android side ----

    /**
     * Every SharedPreferences store the app has: enumerated from the
     * shared_prefs directory (so a new plugin's store is included without
     * touching this code), unioned with the known stores in case one has
     * not been created yet.
     */
    fun collect(ctx: Context): Map<String, Map<String, Any?>> {
        val onDisk = try {
            java.io.File(ctx.dataDir, "shared_prefs").listFiles()
                ?.filter { it.name.endsWith(".xml") }
                ?.map { it.name.removeSuffix(".xml") }
                ?.filter { isSafeFileName(it) }
                ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
        return (KNOWN_FILES + onDisk).distinct().associateWith { file ->
            ctx.getSharedPreferences(file, Context.MODE_PRIVATE).all
                .filterKeys { it !in (EXCLUDED[file] ?: emptySet()) }
        }
    }

    fun exportJson(ctx: Context): String {
        val version = try {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
        } catch (e: Exception) {
            ""
        }
        return encode(collect(ctx), System.currentTimeMillis(), version)
    }

    /** Replace every settings store with the backup's contents. */
    fun apply(ctx: Context, data: Data) {
        for ((file, entries) in data.files) {
            val editor = ctx.getSharedPreferences(file, Context.MODE_PRIVATE).edit().clear()
            for ((key, value) in entries) {
                when (value) {
                    is Boolean -> editor.putBoolean(key, value)
                    is Int -> editor.putInt(key, value)
                    is Long -> editor.putLong(key, value)
                    is Float -> editor.putFloat(key, value)
                    is String -> editor.putString(key, value)
                    is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
                }
            }
            editor.commit()
        }
    }

    /**
     * Permissions/settings Android cannot restore from a file. Shown after a
     * restore so the user only has to grant these.
     */
    fun missingPermissions(ctx: Context): List<String> {
        val missing = mutableListOf<String>()
        if (!Setup.notificationAccess(ctx)) missing += "Notification access"
        if (!Setup.accessibility(ctx)) missing += "Accessibility service (draws the Capsule)"
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED)
            missing += "Calendar (for the agenda card)"
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED)
            missing += "Approximate location (optional, weather only)"
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED)
            missing += "Bluetooth (optional, earbuds glimpse)"
        if (!Setup.notificationPolicyAccess(ctx))
            missing += "Do Not Disturb access (optional, Silent from the volume pill)"
        val pm = ctx.getSystemService(PowerManager::class.java)
        if (pm?.isIgnoringBatteryOptimizations(ctx.packageName) != true)
            missing += "Battery: set to Unrestricted (keep Capsule running)"
        return missing
    }
}
