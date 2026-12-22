package com.ajit.dynamicisland.plugins.weather

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context

/** Every 45 minutes (poni34, was 30), on any network: refresh for rain and air alerts. Off when the plugin is off. Opening the panel also refreshes when stale. */
class UpdateJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        if (!WPrefs.enabledByIsland(this) || !WPrefs.hasPlace(this)) return false
        Weather.refresh(this) { ok -> jobFinished(params, !ok) }
        return true
    }

    override fun onStopJob(params: JobParameters) = true

    companion object {
        private const val JOB_ID = 5211
        private const val PERIOD_MS = 45 * 60_000L
        fun schedule(ctx: Context) {
            val js = ctx.getSystemService(JobScheduler::class.java) ?: return
            if (!WPrefs.enabledByIsland(ctx) || !WPrefs.hasPlace(ctx)) { js.cancel(JOB_ID); return }
            val pending = js.getPendingJob(JOB_ID)
            if (pending != null && pending.intervalMillis == PERIOD_MS) return
            if (pending != null) js.cancel(JOB_ID) // migrate the old 30-minute period
            js.schedule(JobInfo.Builder(JOB_ID, ComponentName(ctx, UpdateJob::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(PERIOD_MS, 15 * 60_000L)
                .setPersisted(true)
                .build())
        }
    }
}
