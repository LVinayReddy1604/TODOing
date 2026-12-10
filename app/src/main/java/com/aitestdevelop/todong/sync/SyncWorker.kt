package com.aitestdevelop.todong.sync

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
import androidx.work.workDataOf
import com.aitestdevelop.todong.appContainer
import com.aitestdevelop.todong.auth.await
import com.aitestdevelop.todong.data.local.ItemStateEntity
import com.aitestdevelop.todong.data.local.TaskEntity
import com.aitestdevelop.todong.domain.ItemStatus
import com.aitestdevelop.todong.domain.Repeat
import com.aitestdevelop.todong.domain.TaskType
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * Two-way sync between Room (source of truth) and Firestore `users/{uid}/...`.
 * Conflict rule: last write (updatedAt) wins.
 */
class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val c = applicationContext.appContainer
        val account = c.auth.currentAccount ?: return Result.success()
        val fs = FirebaseFirestore.getInstance()
        val user = fs.collection("users").document(account.uid)
        val tasksCol = user.collection("tasks")
        val statesCol = user.collection("states")
        val taskDao = c.db.tasks()
        val stateDao = c.db.states()

        return try {
            // Push
            taskDao.dirty().forEach { t ->
                tasksCol.document(t.id).set(t.toMap(), SetOptions.merge()).await()
                taskDao.markClean(t.id, t.updatedAt)
            }
            stateDao.dirty().forEach { s ->
                statesCol.document(s.docId()).set(s.toMap(), SetOptions.merge()).await()
                stateDao.markClean(s.itemKey, s.date, s.updatedAt)
            }

            // Pull (incremental)
            val full = inputData.getBoolean(KEY_FULL, false)
            val since = if (full) 0L else c.settings.lastPull()
            var maxSeen = since
            tasksCol.whereGreaterThan("updatedAt", since).get().await().documents.forEach { d ->
                val remote = d.toTask() ?: return@forEach
                maxSeen = maxOf(maxSeen, remote.updatedAt)
                val local = taskDao.byId(remote.id)
                if (local == null || local.updatedAt < remote.updatedAt) taskDao.upsert(remote)
            }
            statesCol.whereGreaterThan("updatedAt", since).get().await().documents.forEach { d ->
                val remote = d.toState() ?: return@forEach
                maxSeen = maxOf(maxSeen, remote.updatedAt)
                val local = stateDao.get(remote.itemKey, remote.date)
                if (local == null || local.updatedAt < remote.updatedAt) stateDao.upsert(remote)
            }
            c.settings.setLastPull(maxSeen)
            c.settings.setLastSync(System.currentTimeMillis())
            c.refreshSurfaces()
            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val KEY_FULL = "full"
        private const val ONE_SHOT = "sync-now"
        private const val PERIODIC = "sync-periodic"

        private val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun enqueue(context: Context, full: Boolean = false) {
            val req = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(constraints)
                .setInitialDelay(if (full) 0 else 3, TimeUnit.SECONDS)
                .setInputData(workDataOf(KEY_FULL to full))
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(ONE_SHOT, ExistingWorkPolicy.REPLACE, req)
        }

        fun schedulePeriodic(context: Context) {
            val req = PeriodicWorkRequestBuilder<SyncWorker>(6, TimeUnit.HOURS)
                .setConstraints(constraints).build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}

private fun TaskEntity.toMap(): Map<String, Any?> = mapOf(
    "id" to id, "title" to title, "notes" to notes, "type" to type.name,
    "startDate" to startDate.toEpochDay(), "endDate" to endDate.toEpochDay(),
    "time" to time?.toSecondOfDay(), "link" to link, "notify" to notify,
    "notifyTime" to notifyTime?.toSecondOfDay(), "createdAt" to createdAt,
    "updatedAt" to updatedAt, "deleted" to deleted, "customVibe" to customVibe,
    "repeat" to repeat.name, "repeatUntil" to repeatUntil?.toEpochDay(),
)

private fun DocumentSnapshot.toTask(): TaskEntity? = runCatching {
    TaskEntity(
        id = getString("id") ?: id,
        title = getString("title") ?: "",
        notes = getString("notes"),
        type = TaskType.fromName(getString("type")),
        startDate = LocalDate.ofEpochDay(getLong("startDate")!!),
        endDate = LocalDate.ofEpochDay(getLong("endDate")!!),
        time = getLong("time")?.let { LocalTime.ofSecondOfDay(it) },
        link = getString("link"),
        notify = getBoolean("notify") ?: false,
        notifyTime = getLong("notifyTime")?.let { LocalTime.ofSecondOfDay(it) },
        createdAt = getLong("createdAt") ?: 0L,
        updatedAt = getLong("updatedAt") ?: 0L,
        deleted = getBoolean("deleted") ?: false,
        dirty = false,
        customVibe = getString("customVibe"),
        repeat = Repeat.fromName(getString("repeat")),
        repeatUntil = getLong("repeatUntil")?.let(LocalDate::ofEpochDay),
    )
}.getOrNull()

private fun ItemStateEntity.docId() =
    "${itemKey}_${date.toEpochDay()}".replace(Regex("[^A-Za-z0-9_:@.\\-]"), "_").take(700)

private fun ItemStateEntity.toMap(): Map<String, Any?> = mapOf(
    "itemKey" to itemKey, "date" to date.toEpochDay(), "status" to status.name,
    "postponedTo" to postponedTo?.toEpochDay(), "postponedDone" to postponedDone,
    "title" to title, "type" to type.name, "updatedAt" to updatedAt,
)

private fun DocumentSnapshot.toState(): ItemStateEntity? = runCatching {
    ItemStateEntity(
        itemKey = getString("itemKey")!!,
        date = LocalDate.ofEpochDay(getLong("date")!!),
        status = ItemStatus.valueOf(getString("status")!!),
        postponedTo = getLong("postponedTo")?.let(LocalDate::ofEpochDay),
        postponedDone = getBoolean("postponedDone") ?: false,
        title = getString("title") ?: "",
        type = TaskType.fromName(getString("type")),
        updatedAt = getLong("updatedAt") ?: 0L,
        dirty = false,
    )
}.getOrNull()
