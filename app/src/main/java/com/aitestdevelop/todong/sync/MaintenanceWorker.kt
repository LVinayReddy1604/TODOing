package com.aitestdevelop.todong.sync

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.aitestdevelop.todong.appContainer
import com.aitestdevelop.todong.widget.TodayWidget
import java.util.concurrent.TimeUnit

/**
 * Hourly housekeeping: fetch the daily joke when the day changes, re-render widgets
 * (picks up calendar edits) and keep the rolling 7-day reminder window scheduled.
 */
class MaintenanceWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext.appContainer
        runCatching { c.jokes.refresh() }
        runCatching { TodayWidget().updateAll(applicationContext) }
        runCatching { c.reminders.rescheduleAll(c.repo) }
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            val req = PeriodicWorkRequestBuilder<MaintenanceWorker>(1, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "maintenance", ExistingPeriodicWorkPolicy.KEEP, req,
            )
        }
    }
}
