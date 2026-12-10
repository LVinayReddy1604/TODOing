package com.aitestdevelop.todong.data.google

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.aitestdevelop.todong.auth.await
import com.aitestdevelop.todong.data.local.AppDatabase
import com.aitestdevelop.todong.data.local.GoogleTaskEntity
import com.aitestdevelop.todong.data.prefs.SettingsRepository
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.Path
import retrofit2.http.Query
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

// ---------- REST DTOs (Google Tasks API v1) ----------

@JsonClass(generateAdapter = true)
data class TaskListDto(val id: String, val title: String? = null)

@JsonClass(generateAdapter = true)
data class TaskListsDto(val items: List<TaskListDto>? = null, val nextPageToken: String? = null)

@JsonClass(generateAdapter = true)
data class GTaskDto(
    val id: String,
    val title: String? = null,
    val notes: String? = null,
    val status: String? = null,
    val due: String? = null,
    val completed: String? = null,
    val deleted: Boolean? = null,
    val webViewLink: String? = null,
)

@JsonClass(generateAdapter = true)
data class GTasksDto(val items: List<GTaskDto>? = null, val nextPageToken: String? = null)

@JsonClass(generateAdapter = true)
data class StatusPatch(val status: String)

interface TasksApi {
    @GET("tasks/v1/users/@me/lists")
    suspend fun lists(
        @Header("Authorization") auth: String,
        @Query("maxResults") max: Int = 100,
        @Query("pageToken") page: String? = null,
    ): TaskListsDto

    @GET("tasks/v1/lists/{list}/tasks")
    suspend fun tasks(
        @Header("Authorization") auth: String,
        @Path("list") list: String,
        @Query("dueMin") dueMin: String? = null,
        @Query("dueMax") dueMax: String? = null,
        @Query("showCompleted") showCompleted: Boolean = true,
        @Query("showHidden") showHidden: Boolean = true,
        @Query("maxResults") max: Int = 100,
        @Query("pageToken") page: String? = null,
    ): GTasksDto

    @PATCH("tasks/v1/lists/{list}/tasks/{task}")
    suspend fun patch(
        @Header("Authorization") auth: String,
        @Path("list") list: String,
        @Path("task") task: String,
        @Body body: StatusPatch,
    ): GTaskDto
}

sealed interface TasksAuth {
    data class Granted(val token: String) : TasksAuth
    data class NeedsConsent(val intent: PendingIntent) : TasksAuth
    data class Failed(val message: String) : TasksAuth
}

/**
 * Google Tasks (the to-dos you create inside Google Calendar) are NOT part of the
 * on-device calendar provider, so they're fetched from the Tasks REST API using an
 * OAuth access token from Play services' AuthorizationClient.
 */
class GoogleTasksClient(
    private val context: Context,
    private val db: AppDatabase,
    private val settings: SettingsRepository,
) {
    private val dao = db.googleTasks()
    private val mcp = GoogleTasksMcp()

    private val api: TasksApi = Retrofit.Builder()
        .baseUrl("https://tasks.googleapis.com/")
        .client(OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build())
        .addConverterFactory(MoshiConverterFactory.create(Moshi.Builder().build()))
        .build()
        .create(TasksApi::class.java)

    private fun request() = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope(SCOPE)))
        .build()

    /** Asks Play services for a token; returns a consent intent the first time. */
    suspend fun authorize(): TasksAuth = try {
        val r = Identity.getAuthorizationClient(context).authorize(request()).await()
        val token = r.accessToken
        when {
            r.hasResolution() && r.pendingIntent != null -> TasksAuth.NeedsConsent(r.pendingIntent!!)
            token != null -> TasksAuth.Granted(token)
            else -> TasksAuth.Failed("No access token")
        }
    } catch (e: Exception) {
        Log.w(TAG, "authorize() failed", e)
        val status = (e as? ApiException)?.statusCode
        TasksAuth.Failed(explain(status, Activity.RESULT_OK, e.message ?: e.javaClass.simpleName))
    }

    /**
     * Call with the result of the account-chooser / consent screen. Returns the token or a
     * human-readable reason. With several Google accounts on the phone, the consent result
     * sometimes carries no token even though access was granted, so we retry silently.
     */
    suspend fun tokenFromConsent(resultCode: Int, data: Intent?): Result<String> {
        val parsed = runCatching {
            Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data)
        }
        parsed.exceptionOrNull()?.let { e ->
            Log.w(TAG, "Consent result error (resultCode=$resultCode)", e)
            val status = (e as? ApiException)?.statusCode
            return Result.failure(IllegalStateException(explain(status, resultCode, e.message)))
        }
        val result = parsed.getOrNull()
        Log.i(TAG, "Consent resultCode=$resultCode token=${result?.accessToken != null} scopes=${result?.grantedScopes}")
        if (result != null && result.grantedScopes.isNotEmpty() && SCOPE !in result.grantedScopes) {
            return Result.failure(IllegalStateException(
                "Google didn't grant Tasks access — reconnect and tick “View and edit your tasks” on the consent screen",
            ))
        }
        result?.accessToken?.let { return Result.success(it) }

        // No token in the intent: ask again silently (consent is remembered once granted).
        return when (val again = authorize()) {
            is TasksAuth.Granted -> Result.success(again.token)
            is TasksAuth.NeedsConsent -> Result.failure(IllegalStateException(
                if (resultCode == Activity.RESULT_CANCELED) CANCELLED_MSG
                else "Google Tasks access wasn't granted — tick the Tasks permission on the consent screen",
            ))
            is TasksAuth.Failed -> Result.failure(IllegalStateException(again.message))
        }
    }

    private fun explain(status: Int?, resultCode: Int, raw: String?): String = when {
        raw?.contains("UNREGISTERED_ON_API_CONSOLE") == true ->
            "This build isn't registered with Google yet: create an Android OAuth client for package com.aitestdevelop.todong with this build's SHA-1 (see SETUP.md §3), then try again"
        else -> explainStatus(status, resultCode, raw)
    }

    private fun explainStatus(status: Int?, resultCode: Int, raw: String?): String = when (status) {
        CommonStatusCodes.DEVELOPER_ERROR ->
            "Google Tasks isn't set up for this build (DEVELOPER_ERROR). Check the OAuth Android client's package name + SHA-1 — see SETUP.md"
        CommonStatusCodes.CANCELED, 12501 -> CANCELLED_MSG
        CommonStatusCodes.NETWORK_ERROR -> "No internet — try again"
        null -> if (resultCode == Activity.RESULT_CANCELED) CANCELLED_MSG else (raw ?: "Google Tasks access wasn't granted")
        else -> "Google Tasks access failed ($status): ${raw ?: "unknown"}"
    }

    suspend fun onConnected() {
        settings.setGoogleTasksConnected(true)
        GoogleTasksWorker.enqueue(context)
        GoogleTasksWorker.schedulePeriodic(context)
    }

    suspend fun disconnect() {
        settings.setGoogleTasksConnected(false)
        dao.clear()
        GoogleTasksWorker.cancel(context)
    }

    /** Push local check-offs, then pull a window of tasks. */
    suspend fun sync(): Result<Int> {
        val token = when (val a = authorize()) {
            is TasksAuth.Granted -> a.token
            is TasksAuth.NeedsConsent -> return Result.failure(IllegalStateException("Reconnect Google Tasks in Settings"))
            is TasksAuth.Failed -> return Result.failure(IllegalStateException(a.message))
        }
        val bearer = "Bearer $token"
        return try {
            // Push
            dao.dirty().forEach { t ->
                api.patch(bearer, t.listId, t.id, StatusPatch(if (t.completed) "completed" else "needsAction"))
                dao.upsert(t.copy(dirty = false))
            }

            // Pull
            val gen = System.currentTimeMillis()
            val from = LocalDate.now().minusDays(PAST_DAYS)
            val to = LocalDate.now().plusDays(FUTURE_DAYS)
            val dueMin = from.atStartOfDay(ZoneOffset.UTC).format(DateTimeFormatter.ISO_INSTANT)
            val dueMax = to.plusDays(1).atStartOfDay(ZoneOffset.UTC).format(DateTimeFormatter.ISO_INSTANT)
            val dirtyIds = dao.dirty().map { it.id }.toSet()
            var count = 0
            // (title, due) of everything REST gave us, so repeating occurrences aren't doubled.
            val restKeys = mutableSetOf<Pair<String, LocalDate>>()

            var listPage: String? = null
            do {
                val lists = api.lists(bearer, page = listPage)
                lists.items.orEmpty().forEach { list ->
                    // 1) Every OPEN task, no date window: the current occurrence of a repeating
                    //    task can sit outside any window we'd guess.
                    // 2) Completed tasks inside the window (history for stats / ticked rows).
                    val passes = listOf<(String?) -> suspend () -> GTasksDto>(
                        { p -> { api.tasks(bearer, list.id, showCompleted = false, showHidden = false, page = p) } },
                        { p -> { api.tasks(bearer, list.id, dueMin, dueMax, page = p) } },
                    )
                    passes.forEach { call ->
                        var page: String? = null
                        do {
                            val res = call(page)()
                            val raw = res.items.orEmpty()
                            val noDue = raw.count { it.due == null && it.deleted != true }
                            if (noDue > 0) Log.i(TAG, "[${list.title}] $noDue open task(s) without a due date skipped")
                            val batch = raw
                                .filter { it.deleted != true && it.due != null && it.id !in dirtyIds }
                                .mapNotNull { it.toEntity(list, gen) }
                            dao.upsertAll(batch)
                            batch.forEach { restKeys += it.title.trim().lowercase() to it.due }
                            count += batch.size
                            page = res.nextPageToken
                        } while (page != null)
                    }
                }
                listPage = lists.nextPageToken
            } while (listPage != null)

            Log.i(TAG, "REST: $count task rows")

            // Repeating tasks: only the Tasks MCP endpoint exposes their upcoming occurrences.
            var warning: String? = null
            try {
                val occurrences = mcp.recurringOccurrences(token, from, to)
                    .filter { (it.title.lowercase() to it.date) !in restKeys }
                    .map { it.toEntity(gen) }
                    .filter { it.id !in dirtyIds }
                dao.upsertAll(occurrences)
                count += occurrences.size
            } catch (e: GoogleTasksMcp.McpUnavailable) {
                Log.w(TAG, "repeating tasks unavailable: ${e.message}")
                // Keep the previously synced occurrences rather than wiping them.
                dao.keepRecurring(gen)
                warning = if (e.message?.contains("has not been used") == true || e.message?.contains("disabled") == true)
                    "Repeating Google tasks need the “Tasks MCP API” enabled in Google Cloud (see SETUP.md)"
                else "Couldn't load repeating Google tasks — will retry"
            }

            dao.deleteStale(gen, from, to)
            settings.setGoogleTasksSynced(System.currentTimeMillis(), warning)
            Result.success(count)
        } catch (e: HttpException) {
            Log.w(TAG, "sync HTTP ${e.code()}: ${e.response()?.errorBody()?.string()?.take(500)}")
            val msg = when (e.code()) {
                401, 403 -> "Google Tasks access expired or API not enabled (${e.code()})"
                else -> "Google Tasks sync failed (${e.code()})"
            }
            settings.setGoogleTasksSynced(0, msg)
            Result.failure(e)
        } catch (e: Exception) {
            Log.w(TAG, "sync failed", e)
            Result.failure(e)
        }
    }

    private fun GTaskDto.toEntity(list: TaskListDto, gen: Long): GoogleTaskEntity? {
        val dueDate = runCatching { OffsetDateTime.parse(due).withOffsetSameInstant(ZoneOffset.UTC).toLocalDate() }
            .getOrNull() ?: return null
        val done = status == "completed"
        return GoogleTaskEntity(
            id = id,
            listId = list.id,
            listTitle = list.title ?: "Tasks",
            title = title?.takeIf { it.isNotBlank() } ?: "(untitled task)",
            notes = notes?.takeIf { it.isNotBlank() },
            due = dueDate,
            completed = done,
            completedAt = completed?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() },
            webLink = webViewLink,
            syncGen = gen,
            dirty = false,
        )
    }

    companion object {
        const val SCOPE = "https://www.googleapis.com/auth/tasks"
        private const val TAG = "GoogleTasks"
        private const val CANCELLED_MSG =
            "Google Tasks sign-in was cancelled. If Google said “access blocked”, add that account as a test user in Google Cloud (see SETUP.md)"
        private const val PAST_DAYS = 90L
        private const val FUTURE_DAYS = 365L
    }
}
