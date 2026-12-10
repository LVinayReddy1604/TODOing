package com.aitestdevelop.todong.data.google

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.aitestdevelop.todong.appContainer
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/** Two-way sync of Google Tasks completion state. */
class GoogleTasksWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext.appContainer
        if (!c.settings.settings.first().googleTasksConnected) return Result.success()
        return if (c.googleTasks.sync().isSuccess) {
            c.refreshSurfaces()
            Result.success()
        } else if (runAttemptCount < 2) Result.retry() else Result.failure()
    }

    companion object {
        private const val ONE_SHOT = "gtasks-now"
        private const val PERIODIC = "gtasks-periodic"
        private val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun enqueue(context: Context, delaySeconds: Long = 0) {
            val req = OneTimeWorkRequestBuilder<GoogleTasksWorker>()
                .setConstraints(net)
                .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(ONE_SHOT, ExistingWorkPolicy.REPLACE, req)
        }

        fun schedulePeriodic(context: Context) {
            val req = PeriodicWorkRequestBuilder<GoogleTasksWorker>(30, TimeUnit.MINUTES).setConstraints(net).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, req)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(ONE_SHOT)
            WorkManager.getInstance(context).cancelUniqueWork(PERIODIC)
        }
    }
}
