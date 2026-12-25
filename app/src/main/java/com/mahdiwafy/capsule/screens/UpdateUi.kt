package com.mahdiwafy.capsule.screens

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import com.mahdiwafy.capsule.ui.hig.Sheet
import com.mahdiwafy.capsule.core.UpdateChecker
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Update download + install hand-off. The user confirms every step:
 * notice → Download → (allow installs, once) → Android's own installer.
 * Nothing installs silently. The downloaded APK must be
 * com.mahdiwafy.capsule, the expected version, and signed with the same
 * certificate as the running app, or it is deleted and refused.
 */
object UpdateUi {

    fun showAvailable(a: Activity, release: UpdateChecker.Release) {
        Sheet.show(a, "Capsule ${release.version} Available",
            "You're on ${UpdateChecker.currentVersion(a)}.\n\n" + INSTALLER_WARNING,
            actions = listOf(
                Sheet.Action("Release Notes") {
                    Setup.tryStart(a, Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://github.com/${UpdateChecker.REPO}/releases/tag/v${release.version}")))
                },
                Sheet.Action("Download", Sheet.Kind.PRIMARY) { download(a, release) },
            ), cancelLabel = "Later")
    }

    fun download(a: Activity, release: UpdateChecker.Release) {
        val progress = Sheet.show(a, "Downloading Capsule ${release.version}", "Starting…",
            cancelLabel = null, cancelable = false)
        Thread {
            val dir = File(a.cacheDir, "updates").apply { mkdirs() }
            val out = File(dir, release.apkName)
            var error: String? = null
            var conn: HttpURLConnection? = null
            try {
                if (!UpdateChecker.isTrustedAssetUrl(release.downloadUrl, release.version))
                    throw IllegalStateException("Untrusted download address")
                conn = (URL(release.downloadUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000; readTimeout = 30_000
                    setRequestProperty("User-Agent", "Capsule/${UpdateChecker.currentVersion(a)}")
                    instanceFollowRedirects = true
                }
                if (conn.responseCode !in 200..299) throw IllegalStateException("Download failed (${conn.responseCode})")
                val total = conn.contentLengthLong
                conn.inputStream.use { input ->
                    out.outputStream().use { sink ->
                        val buf = ByteArray(64 * 1024); var done = 0L; var lastPct = -1
                        while (true) {
                            val n = input.read(buf); if (n < 0) break
                            sink.write(buf, 0, n); done += n
                            if (total > 0) {
                                val pct = (done * 100 / total).toInt()
                                if (pct != lastPct) {
                                    lastPct = pct
                                    a.runOnUiThread { progress.setMessage("$pct%") }
                                }
                            }
                        }
                    }
                }
                verify(a, out, release)?.let { throw IllegalStateException(it) }
            } catch (e: Exception) {
                error = e.message ?: "Download failed"
                out.delete()
            } finally { conn?.disconnect() }
            a.runOnUiThread {
                progress.dismiss()
                if (a.isFinishing) return@runOnUiThread
                val err = error
                if (err != null) toast(a, err) else offerInstall(a, out, release)
            }
        }.apply { name = "capsule-update-download"; isDaemon = true }.start()
    }

    /** Null when the APK is exactly the expected, same-signed Capsule build. */
    private fun verify(a: Activity, apk: File, release: UpdateChecker.Release): String? {
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val info = a.packageManager.getPackageArchiveInfo(apk.absolutePath, flags)
            ?: return "Downloaded file is not an APK"
        if (info.packageName != UpdateChecker.PACKAGE) return "Wrong app in download — refused"
        if (info.versionName != release.version) return "Version mismatch — refused"
        val theirs = certDigests(info.signingInfo?.apkContentsSigners?.map { it.toByteArray() })
        val mineInfo = a.packageManager.getPackageInfo(a.packageName, flags)
        val mine = certDigests(mineInfo.signingInfo?.apkContentsSigners?.map { it.toByteArray() })
        if (theirs.isEmpty() || mine.isEmpty() || theirs != mine) return "Signature mismatch — refused"
        return null
    }

    private fun certDigests(certs: List<ByteArray>?): Set<String> =
        certs.orEmpty().map {
            MessageDigest.getInstance("SHA-256").digest(it).joinToString("") { b -> "%02x".format(b) }
        }.toSet()

    private fun offerInstall(a: Activity, apk: File, release: UpdateChecker.Release) {
        if (!a.packageManager.canRequestPackageInstalls()) {
            Sheet.show(a, "Allow Installs", "Allow Capsule to install updates, then tap Install again.",
                actions = listOf(Sheet.Action("Open Settings", Sheet.Kind.PRIMARY) {
                    Setup.tryStart(a, Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${a.packageName}")))
                }))
            return
        }
        Sheet.show(a, "Install Capsule ${release.version}?",
            "Verified. Android will confirm.\n\n" + INSTALLER_WARNING,
            actions = listOf(Sheet.Action("Install", Sheet.Kind.PRIMARY) { launchInstaller(a, apk) }),
            cancelLabel = "Later")
    }

    private fun launchInstaller(a: Activity, apk: File) {
        val uri = FileProvider.getUriForFile(a, "${a.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        Setup.tryStart(a, intent)
    }

    // 1.4.14 (SeaBank block, 25 Dec 2026): installing from inside the
    // app goes through the system installer, which replaces the
    // recorded installer package. If Capsule was installed with the
    // Play Store installer (adb -i com.android.vending), that spoof is
    // lost and banking apps like SeaBank may block Capsule for
    // sideload + accessibility. Warn, never block the update.
    private const val INSTALLER_WARNING =
        "Heads up: updating from inside Capsule changes the recorded " +
        "installer, so banking apps (e.g. SeaBank) may block Capsule " +
        "for its accessibility access. If you use SeaBank, update via " +
        "ADB with the Play Store installer instead: " +
        "adb install -r -i com.android.vending Capsule.apk"

    private fun toast(a: Activity, t: String) = Toast.makeText(a, t, Toast.LENGTH_LONG).show()
}
