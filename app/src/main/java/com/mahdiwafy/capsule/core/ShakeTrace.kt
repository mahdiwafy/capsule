package com.mahdiwafy.capsule.core

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Shake trace recording (1.4.38, Wafy: 1.4.37 still misses ~50% of
 * flicks — stop guessing thresholds, calibrate from a real trace).
 *
 * Settings -> Behaviour -> Shake -> "Record shake trace" records
 * 15 s of raw accelerometer samples at the same 50 Hz the detector
 * uses, feeding a private [ShakeDetector] at the current
 * sensitivity so every sample is marked with whether the detector
 * fired on it. The CSV lands in the app external files dir
 * (Android/data/com.mahdiwafy.capsule/files/shake-traces/), pullable
 * over ADB without any permission, and shareable from Settings.
 * Replay: feed t_ms/x/y/z back through ShakeDetector offline and
 * compare against the triggered column.
 */
object ShakeTraceLogic {
    const val DURATION_MS = 15_000L
    const val DIR_NAME = "shake-traces"

    data class Sample(
        val tMs: Long, val x: Float, val y: Float, val z: Float,
        val triggered: Boolean,
    )

    fun fileName(stamp: String): String =
        "shake-trace-" + stamp.replace(Regex("[^0-9A-Za-z-]"), "-") + ".csv"

    /** CSV with #-comment metadata header; floats pinned to US
     *  locale so a comma-decimal phone cannot corrupt columns. */
    fun csv(samples: List<Sample>, meta: Map<String, String>): String = buildString {
        append("# capsule shake trace v1\n")
        for ((k, v) in meta) append("# ").append(k).append('=')
            .append(v.replace('\n', ' ')).append('\n')
        append("t_ms,x,y,z,triggered\n")
        for (s in samples) {
            append(s.tMs).append(',')
                .append(String.format(Locale.US, "%.4f", s.x)).append(',')
                .append(String.format(Locale.US, "%.4f", s.y)).append(',')
                .append(String.format(Locale.US, "%.4f", s.z)).append(',')
                .append(if (s.triggered) '1' else '0').append('\n')
        }
    }

    /** Inverse of [csv] for offline replay/calibration. */
    fun parseCsv(text: String): List<Sample> = text.lineSequence()
        .filter { it.isNotBlank() && !it.startsWith("#") && !it.startsWith("t_ms") }
        .mapNotNull { line ->
            val p = line.split(',')
            if (p.size < 5) null else runCatching {
                Sample(p[0].trim().toLong(), p[1].trim().toFloat(),
                    p[2].trim().toFloat(), p[3].trim().toFloat(),
                    p[4].trim() == "1")
            }.getOrNull()
        }.toList()

    fun metaOf(text: String): Map<String, String> = text.lineSequence()
        .filter { it.startsWith("# ") && it.contains('=') }
        .associate {
            val body = it.removePrefix("# ")
            body.substringBefore('=') to body.substringAfter('=')
        }
}

/** One recording session; callbacks on the main thread. */
class ShakeTraceRecorder(
    private val ctx: Context,
    private val sensitivity: Int,
    private val onUpdate: (remainingMs: Long, detected: Int, samples: Int) -> Unit,
    private val onDone: (file: File?, detected: Int, samples: Int) -> Unit,
) : SensorEventListener {
    private val handler = Handler(Looper.getMainLooper())
    private val detector = ShakeDetector(sensitivity)
    private val samples = ArrayList<ShakeTraceLogic.Sample>(900)
    private var sensors: SensorManager? = null
    private var startedAtMs = 0L
    private var firstEventMs = -1L
    var detected = 0
        private set
    var recording = false
        private set

    private val tick = object : Runnable {
        override fun run() {
            if (!recording) return
            val elapsed = System.currentTimeMillis() - startedAtMs
            val remaining = ShakeTraceLogic.DURATION_MS - elapsed
            if (remaining <= 0) { stop(); return }
            onUpdate(remaining, detected, samples.size)
            handler.postDelayed(this, 250L)
        }
    }

    fun start(): Boolean {
        if (recording) return true
        val sm = ctx.getSystemService(SensorManager::class.java) ?: return false
        val accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return false
        sensors = sm
        samples.clear(); detected = 0; firstEventMs = -1L
        detector.reset(); detector.sensitivity = sensitivity
        startedAtMs = System.currentTimeMillis()
        // Same 50 Hz as the live detector; no FIFO batching so the
        // detected count in Settings updates as flicks land.
        recording = sm.registerListener(this, accel, ShakeVolumeMonitor.SAMPLE_PERIOD_US, 0)
        if (recording) handler.post(tick)
        return recording
    }

    /** Stop and save (also the auto-stop at 15 s). */
    fun stop() {
        if (!recording) return
        recording = false
        handler.removeCallbacks(tick)
        try { sensors?.unregisterListener(this) } catch (_: Exception) {}
        val file = save()
        onDone(file, detected, samples.size)
    }

    private fun save(): File? = try {
        val base = ctx.getExternalFilesDir(null) ?: ctx.filesDir
        val dir = File(base, ShakeTraceLogic.DIR_NAME).apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val version = runCatching {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName
        }.getOrNull() ?: ""
        val meta = linkedMapOf(
            "app_version" to version,
            "device" to "${Build.MANUFACTURER} ${Build.MODEL}",
            "android" to Build.VERSION.RELEASE,
            "sensitivity" to sensitivity.toString(),
            "sample_period_us" to ShakeVolumeMonitor.SAMPLE_PERIOD_US.toString(),
            "duration_ms" to ShakeTraceLogic.DURATION_MS.toString(),
            "detected" to detected.toString(),
            "samples" to samples.size.toString(),
        )
        File(dir, ShakeTraceLogic.fileName(stamp)).apply {
            writeText(ShakeTraceLogic.csv(samples, meta))
        }
    } catch (_: Exception) { null }

    override fun onSensorChanged(event: SensorEvent) {
        if (!recording || event.values.size < 3) return
        val atMs = event.timestamp / 1_000_000L
        if (firstEventMs < 0) firstEventMs = atMs
        val v = event.values
        val fired = detector.feed(v[0], v[1], v[2], atMs)
        if (fired) detected++
        samples += ShakeTraceLogic.Sample(
            atMs - firstEventMs, v[0], v[1], v[2], fired)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    companion object {
        /** Saved traces, newest first (Settings list/share). */
        fun savedTraces(ctx: Context): List<File> {
            val base = ctx.getExternalFilesDir(null) ?: ctx.filesDir
            return File(base, ShakeTraceLogic.DIR_NAME)
                .listFiles { f -> f.name.endsWith(".csv") }
                ?.sortedByDescending { it.lastModified() } ?: emptyList()
        }
    }
}
