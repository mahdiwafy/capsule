package com.mahdiwafy.capsule.core

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.mahdiwafy.capsule.MainActivity
import com.mahdiwafy.capsule.R
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Built-in update checker (1.1.0). Battery-first: no background work at all —
 * one conditional GET to the GitHub Releases API when the app opens, at most
 * once per day, plus a manual "Check now". Never downloads or installs on its
 * own; the user taps through every step and Android confirms the install.
 *
 * Release contract (see README): tag `v<version>`, APK asset exactly
 * `Capsule-<version>.apk` on github.com/mahdiwafy/capsule. Anything else is
 * ignored. No release yet (404) is a normal, silent result.
 */
object UpdateChecker {
    const val REPO = "mahdiwafy/capsule"
    const val PACKAGE = "com.mahdiwafy.capsule"
    const val AUTO = "auto_update_check"
    const val LAST_CHECK = "update_last_check"
    const val ETAG = "update_etag"
    const val LATEST_VERSION = "update_latest_version"
    const val LATEST_URL = "update_latest_url"
    const val LATEST_NAME = "update_latest_name"
    const val NOTIFIED_VERSION = "update_notified_version"
    const val DAY_MS = 24L * 60 * 60 * 1000
    private const val API = "https://api.github.com/repos/$REPO/releases/latest"

    data class Release(val version: String, val apkName: String, val downloadUrl: String)

    sealed class Result {
        data class Available(val release: Release) : Result()
        object UpToDate : Result()
        object NoRelease : Result()
        object Skipped : Result()
        data class Failed(val message: String) : Result()
    }

    // ---- pure logic (unit-tested) ----

    /** "1.10.2" -> [1,10,2]; null for anything that is not plain semver. */
    fun parseSemver(v: String): List<Int>? {
        val parts = v.trim().removePrefix("v").split(".")
        if (parts.size != 3) return null
        return parts.map { it.toIntOrNull()?.takeIf { n -> n >= 0 } ?: return null }
    }

    fun isNewer(candidate: String, current: String): Boolean {
        val c = parseSemver(candidate) ?: return false
        val cur = parseSemver(current) ?: return false
        for (i in 0..2) if (c[i] != cur[i]) return c[i] > cur[i]
        return false
    }

    fun expectedAsset(version: String) = "Capsule-$version.apk"

    /** Only our own release asset on github.com is ever accepted. */
    fun isTrustedAssetUrl(url: String, version: String): Boolean = try {
        val u = URL(url)
        u.protocol == "https" && u.host == "github.com" &&
            u.path == "/$REPO/releases/download/v$version/${expectedAsset(version)}"
    } catch (_: Exception) { false }

    /** Parse a releases/latest payload; null when malformed or asset missing. */
    fun parseRelease(json: String): Release? = try {
        val root = JSONObject(json)
        if (root.optBoolean("draft") || root.optBoolean("prerelease")) null
        else {
            val version = root.optString("tag_name").trim().removePrefix("v")
            if (parseSemver(version) == null) null
            else {
                val want = expectedAsset(version)
                val assets = root.optJSONArray("assets")
                var found: Release? = null
                if (assets != null) for (i in 0 until assets.length()) {
                    val a = assets.optJSONObject(i) ?: continue
                    if (a.optString("name") == want) {
                        val url = a.optString("browser_download_url")
                        if (isTrustedAssetUrl(url, version)) found = Release(version, want, url)
                    }
                }
                found
            }
        }
    } catch (_: Exception) { null }

    fun shouldAutoCheck(autoOn: Boolean, lastCheck: Long, now: Long): Boolean =
        autoOn && (lastCheck <= 0L || now - lastCheck >= DAY_MS)

    // ---- state ----

    fun autoEnabled(ctx: Context) = Prefs(ctx).sp.getBoolean(AUTO, true)
    fun setAutoEnabled(ctx: Context, on: Boolean) = Prefs(ctx).set(AUTO, on)

    fun currentVersion(ctx: Context): String =
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "0.0.0"

    /** A newer release found earlier and not yet installed (in-app notice). */
    fun pending(ctx: Context): Release? {
        val sp = Prefs(ctx).sp
        val v = sp.getString(LATEST_VERSION, null) ?: return null
        val url = sp.getString(LATEST_URL, null) ?: return null
        val name = sp.getString(LATEST_NAME, null) ?: return null
        if (!isNewer(v, currentVersion(ctx)) || name != expectedAsset(v) || !isTrustedAssetUrl(url, v)) {
            clearPending(ctx); return null
        }
        return Release(v, name, url)
    }

    private fun clearPending(ctx: Context) = Prefs(ctx).sp.edit()
        .remove(LATEST_VERSION).remove(LATEST_URL).remove(LATEST_NAME).apply()

    private fun storePending(ctx: Context, r: Release) = Prefs(ctx).sp.edit()
        .putString(LATEST_VERSION, r.version).putString(LATEST_URL, r.downloadUrl)
        .putString(LATEST_NAME, r.apkName).apply()

    /**
     * Blocking check; call off the main thread. [force] = manual "Check now"
     * (ignores the once-a-day gate and the auto toggle).
     */
    fun check(ctx: Context, force: Boolean, now: Long = System.currentTimeMillis()): Result {
        val prefs = Prefs(ctx)
        if (!force && !shouldAutoCheck(autoEnabled(ctx), prefs.sp.getLong(LAST_CHECK, 0L), now))
            return Result.Skipped
        // Stamp before the request: a failed/offline attempt still counts for
        // the day, so opening the app repeatedly never hammers the network.
        prefs.sp.edit().putLong(LAST_CHECK, now).apply()
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(API).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000; readTimeout = 8_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Capsule/${currentVersion(ctx)}")
                prefs.sp.getString(ETAG, null)?.let { setRequestProperty("If-None-Match", it) }
            }
            when (conn.responseCode) {
                304 -> pending(ctx)?.let { Result.Available(it) } ?: Result.UpToDate
                404 -> { clearPending(ctx); Result.NoRelease }
                200 -> {
                    conn.getHeaderField("ETag")?.let { prefs.sp.edit().putString(ETAG, it).apply() }
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val release = parseRelease(body)
                    when {
                        release == null -> Result.NoRelease
                        isNewer(release.version, currentVersion(ctx)) -> {
                            storePending(ctx, release); Result.Available(release)
                        }
                        else -> { clearPending(ctx); Result.UpToDate }
                    }
                }
                else -> Result.Failed("GitHub returned ${conn.responseCode}")
            }
        } catch (e: Exception) {
            Result.Failed(e.message ?: "Network error")
        } finally {
            conn?.disconnect()
        }
    }

    /** Async wrapper; [onResult] runs on the main thread. */
    fun checkAsync(ctx: Context, force: Boolean, onResult: (Result) -> Unit) {
        val app = ctx.applicationContext
        Thread {
            val r = check(app, force)
            android.os.Handler(android.os.Looper.getMainLooper()).post { onResult(r) }
        }.apply { name = "capsule-update-check"; isDaemon = true }.start()
    }

    /** One notification per new version; tapping opens Settings → About. */
    fun notifyIfNew(ctx: Context, release: Release) {
        val prefs = Prefs(ctx)
        if (prefs.sp.getString(NOTIFIED_VERSION, null) == release.version) return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(
            "updates", "Software updates", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "A new Capsule version is available"
        })
        val open = Intent(ctx, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_TAB, MainActivity.TAB_SETTINGS)
            .putExtra(MainActivity.EXTRA_UPDATE, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(ctx, 1100, open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, "updates")
            .setSmallIcon(R.drawable.ic_download)
            .setContentTitle("Capsule ${release.version} available")
            .setContentText("Tap to review and install.")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(1100, n) }
            .onSuccess { prefs.sp.edit().putString(NOTIFIED_VERSION, release.version).apply() }
    }
}
