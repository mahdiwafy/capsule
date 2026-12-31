package com.mahdiwafy.capsule.service

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.mahdiwafy.capsule.MainActivity
import com.mahdiwafy.capsule.R
import com.mahdiwafy.capsule.core.Prefs
import com.mahdiwafy.capsule.core.ShakeLifecycle
import com.mahdiwafy.capsule.core.ShakeVolumeMonitor

/**
 * Bridge from the shake foreground service to the island overlay
 * (1.4.45). The accessibility service registers its volume panel
 * here while bound; if it dies, shake still fires and falls back
 * to the system volume panel instead of dying with it.
 */
object ShakeVolumeBridge {
    @Volatile private var islandVolume: (() -> Boolean)? = null
    fun register(handler: () -> Boolean) { islandVolume = handler }
    fun unregister(handler: () -> Boolean) {
        if (islandVolume === handler) islandVolume = null
    }
    fun showIslandVolume(): Boolean =
        try { islandVolume?.invoke() == true } catch (_: Exception) { false }
}

/**
 * Dedicated shake foreground service (1.4.45, MacroDroid pattern).
 *
 * MacroDroid's shake trigger never gaps because MacroDroid does not
 * host it in an accessibility service: it runs as a persistent
 * foreground service (its own wiki: "In order for MacroDroid to
 * function it needs to stay alive ... it is required to run as a
 * foreground service", with a persistent notification; hiding that
 * icon means it "can no longer run as a foreground service so can
 * be killed off in the background much more easily"). Capsule
 * 1.4.44 deliberately rejected an FGS and hosted shake in the
 * accessibility service, so process death / One UI killing that
 * service stopped shake until rebind — the remaining gap.
 *
 * This service owns the unchanged 1.4.44 dual-channel
 * ShakeVolumeMonitor, independent of the accessibility service:
 * - START_STICKY: if the system kills the process for resources,
 *   Android restarts this service (and re-registers both sensor
 *   channels) without waiting for an accessibility rebind.
 * - Foreground priority makes process death itself far less
 *   likely (that, not any sensor trick, is the MacroDroid edge).
 * - Shake keeps firing (system volume panel) even while the
 *   accessibility service / island is dead.
 * Honest limit: no app code runs while its process is dead, and
 * force-stop / user disabling shake stops this service by design.
 *
 * Notification trade-off, minimized: IMPORTANCE_MIN silent channel,
 * no badge, no sound/vibration, secret on the lockscreen. On One UI
 * that lands in the minimized/silent section with no status-bar
 * icon in practice; Android does not allow a truly invisible FGS
 * notification from the app side (the user can disable this
 * channel in system settings and the service still runs, exactly
 * like MacroDroid's persistent channel). Battery: the FGS itself
 * is negligible; the sensor cost is unchanged from 1.4.44
 * (50 Hz only while the screen is on, unregistered screen-off,
 * no wakelock). The real cost is the process staying resident.
 */
class ShakeForegroundService : Service() {
    private lateinit var prefs: Prefs
    private var shake: ShakeVolumeMonitor? = null

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            Prefs.SHAKE_VOLUME ->
                if (ShakeLifecycle.shouldRunForegroundService(prefs.shakeVolume)) {
                    ensureMonitor(); shake?.refresh()
                } else stopSelf()
            Prefs.SHAKE_SENSITIVITY, Prefs.SHAKE_VOLUME_STYLE,
            Prefs.VOLUME_SLIDER_STYLE -> shake?.refresh()
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        // Must call startForeground promptly after
        // startForegroundService, even if we then stop (disabled).
        startForegroundMinimal()
        prefs.sp.registerOnSharedPreferenceChangeListener(prefListener)
        if (ShakeLifecycle.shouldRunForegroundService(prefs.shakeVolume)) {
            ensureMonitor()
        } else {
            stopSelf()
        }
        running = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundMinimal()
        if (!ShakeLifecycle.shouldRunForegroundService(prefs.shakeVolume)) {
            stopSelf()
            return START_NOT_STICKY
        }
        ensureMonitor()
        shake?.refresh()
        return START_STICKY
    }

    private fun ensureMonitor() {
        if (shake == null) {
            shake = ShakeVolumeMonitor(this, prefs) {
                ShakeVolumeBridge.showIslandVolume()
            }.also { it.start() }
        }
    }

    private fun startForegroundMinimal() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm?.getNotificationChannel(CHANNEL_ID) == null) {
            nm?.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID, "Shake for volume",
                    NotificationManager.IMPORTANCE_MIN,
                ).apply {
                    description = "Keeps shake-to-volume running"
                    setShowBadge(false)
                    setSound(null, null)
                    enableVibration(false)
                    lockscreenVisibility = Notification.VISIBILITY_SECRET
                })
        }
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_island)
            .setContentTitle("Capsule")
            .setContentText("Shake for volume is active")
            .setContentIntent(open)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setForegroundServiceBehavior(
                NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(
                    NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            android.util.Log.e("Capsule", "shake startForeground failed", e)
        }
    }

    override fun onDestroy() {
        running = false
        try { prefs.sp.unregisterOnSharedPreferenceChangeListener(prefListener) }
        catch (_: Exception) {}
        shake?.stop(); shake = null
        super.onDestroy()
    }

    /** Recents-swipe kill (1.4.64): One UI may stop this FGS when
     *  the task is swiped from recents although shake is still
     *  enabled — START_STICKY alone does not cover that path.
     *  Schedule a ~1 s self-restart (allow-while-idle, inexact,
     *  no exact-alarm permission); the restarted service re-checks
     *  the setting in onStartCommand, so a disable in between
     *  still wins. No wakelock held: the alarm is one-shot. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        if (!ShakeLifecycle.shouldRestartOnTaskRemoved(prefs.shakeVolume)) return
        try {
            val restart = PendingIntent.getForegroundService(
                this, RESTART_REQUEST_CODE,
                Intent(this, ShakeForegroundService::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            getSystemService(AlarmManager::class.java)?.setAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                SystemClock.elapsedRealtime() + RESTART_DELAY_MS,
                restart,
            )
            android.util.Log.w("Capsule", "shake FGS task removed; restart scheduled")
        } catch (e: Exception) {
            android.util.Log.w("Capsule", "shake FGS restart schedule refused", e)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "shake_foreground"
        const val NOTIFICATION_ID = 0x5A17
        const val RESTART_REQUEST_CODE = 0x5A18
        const val RESTART_DELAY_MS = 1_000L
        @Volatile var running = false
            private set

        /**
         * Start/stop to match the shake setting. Safe to call from
         * anywhere: Android 12+ may refuse a background FGS start
         * (ForegroundServiceStartNotAllowedException) — that is
         * logged, never a crash; the next foreground entry point
         * (app open, accessibility connect, boot) retries.
         */
        fun sync(ctx: Context) {
            val app = ctx.applicationContext
            try {
                if (ShakeLifecycle.shouldRunForegroundService(
                        Prefs(app).shakeVolume)) {
                    ContextCompat.startForegroundService(
                        app, Intent(app, ShakeForegroundService::class.java))
                } else {
                    app.stopService(
                        Intent(app, ShakeForegroundService::class.java))
                }
            } catch (e: Exception) {
                android.util.Log.w("Capsule", "shake FGS sync refused", e)
            }
        }
    }
}

/** Restart shake after reboot / app update (1.4.45), like
 *  MacroDroid's persistent service coming back on its own. */
class ShakeBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED ->
                ShakeForegroundService.sync(context)
        }
    }
}
