package com.aitestdevelop.todong.data.google

import android.util.Log
import com.aitestdevelop.todong.data.local.GoogleTaskEntity
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.LocalDate
import java.time.YearMonth
import java.util.concurrent.TimeUnit

// ---------- Tasks MCP DTOs (only the fields we use) ----------

@JsonClass(generateAdapter = true)
data class McpRule(
    val interval: Int? = null,
    val dailySchedule: Map<String, Any?>? = null,
    val weeklySchedule: Map<String, Any?>? = null,
    val monthlySchedule: Map<String, Any?>? = null,
    val yearlySchedule: Map<String, Any?>? = null,
)

@JsonClass(generateAdapter = true)
data class McpTask(
    val id: String,
    val title: String? = null,
    val description: String? = null,
    val completed: Boolean? = null,
    val scheduledDate: String? = null,
    val recurrenceRule: McpRule? = null,
    val link: String? = null,
    val deleted: Boolean? = null,
)

@JsonClass(generateAdapter = true)
data class McpTasksContent(val tasks: List<McpTask>? = null, val nextPageToken: String? = null)

@JsonClass(generateAdapter = true)
data class McpText(val text: String? = null)

@JsonClass(generateAdapter = true)
data class McpResult(
    val structuredContent: McpTasksContent? = null,
    val content: List<McpText>? = null,
    val isError: Boolean? = null,
)

@JsonClass(generateAdapter = true)
data class McpError(val code: Int? = null, val message: String? = null)

@JsonClass(generateAdapter = true)
data class McpResponse(val result: McpResult? = null, val error: McpError? = null)

/**
 * Google's REST Tasks API has no notion of repeating tasks, and even the newer Tasks MCP
 * endpoint only returns the upcoming occurrences of a repeating series when it's asked for
 * a specific SCHEDULED_TIME window. So we query it month by month and keep the repeating ones.
 *
 * Requires "Tasks MCP API" enabled in the Google Cloud project (see SETUP.md). The same
 * OAuth token (tasks scope) works for both APIs.
 */
class GoogleTasksMcp(moshi: Moshi = Moshi.Builder().build()) {

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()
    private val adapter = moshi.adapter(McpResponse::class.java)

    class McpUnavailable(message: String) : Exception(message)

    /** Every repeating occurrence scheduled in [from]..[to], one window per calendar month. */
    suspend fun recurringOccurrences(token: String, from: LocalDate, to: LocalDate): List<Occurrence> =
        withContext(Dispatchers.IO) {
            val out = mutableListOf<Occurrence>()
            var month = YearMonth.from(from)
            while (!month.atDay(1).isAfter(to)) {
                val start = maxOf(month.atDay(1), from)
                val end = minOf(month.atEndOfMonth(), to)
                var page: String? = null
                do {
                    val content = listTasks(token, start, end, page)
                    content.tasks.orEmpty().forEach { t -> out += expand(t, start, end) }
                    page = content.nextPageToken
                } while (page != null)
                month = month.plusMonths(1)
            }
            out.distinctBy { it.taskId to it.date }
                .also { Log.i(TAG, "Tasks MCP: ${it.size} repeating occurrence(s) in $from..$to") }
        }

    private fun listTasks(token: String, start: LocalDate, end: LocalDate, page: String?): McpTasksContent {
        val pageArg = page?.let { ""","pageToken":"$it"""" } ?: ""
        val body = """{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"list_tasks","arguments":""" +
            """{"pageSize":100$pageArg,"filter":{"state":"ALL","timeFilter":{"property":"SCHEDULED_TIME",""" +
            """"startDate":"$start","endDate":"$end"}}}}}"""
        val req = Request.Builder()
            .url(ENDPOINT)
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json, text/event-stream")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        http.newCall(req).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw McpUnavailable("Tasks MCP HTTP ${res.code}: ${raw.take(200)}")
            // Streamable HTTP may answer as SSE ("data: {...}") or plain JSON.
            val json = raw.lineSequence().firstOrNull { it.startsWith("data:") }?.removePrefix("data:")?.trim() ?: raw
            val parsed = adapter.fromJson(json) ?: throw McpUnavailable("Tasks MCP: empty response")
            parsed.error?.let { throw McpUnavailable("Tasks MCP error ${it.code}: ${it.message}") }
            val result = parsed.result ?: throw McpUnavailable("Tasks MCP: no result")
            if (result.isError == true) {
                throw McpUnavailable(result.content?.firstOrNull()?.text?.take(300) ?: "Tasks MCP tool error")
            }
            return result.structuredContent ?: McpTasksContent()
        }
    }

    data class Occurrence(
        val taskId: String,
        val title: String,
        val notes: String?,
        val date: LocalDate,
        val completed: Boolean,
        val link: String?,
    ) {
        fun toEntity(gen: Long) = GoogleTaskEntity(
            id = "mcp:$taskId:$date",
            listId = "~default",
            listTitle = "repeating",
            title = title,
            notes = notes,
            due = date,
            completed = completed,
            completedAt = null,
            webLink = link,
            syncGen = gen,
            dirty = false,
        )
    }

    companion object {
        private const val TAG = "GoogleTasks"
        const val ENDPOINT = "https://tasksmcp.googleapis.com/mcp/v1"

        /**
         * Occurrences of a *repeating* task inside [start]..[end]. Google returns the series
         * once per window with the first scheduled date; daily/weekly series can have more
         * occurrences in the same month, which we fill in from the rule. Non-repeating tasks
         * return nothing (the REST sync owns them).
         */
        fun expand(t: McpTask, start: LocalDate, end: LocalDate): List<Occurrence> {
            val rule = t.recurrenceRule ?: return emptyList()
            if (t.deleted == true) return emptyList()
            val first = t.scheduledDate?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }
                ?: return emptyList()
            val title = t.title?.trim().orEmpty().ifBlank { "(untitled task)" }
            val notes = t.description?.takeIf { it.isNotBlank() }
            val n = (rule.interval ?: 1).coerceAtLeast(1).toLong()
            val step: ((LocalDate) -> LocalDate)? = when {
                rule.dailySchedule != null -> { d -> d.plusDays(n) }
                rule.weeklySchedule != null && rule.weeklySchedule.isEmpty() -> { d -> d.plusWeeks(n) }
                else -> null // monthly / yearly / weekly-on-specific-days: one per window from Google
            }
            val dates = mutableListOf(first)
            if (step != null) {
                var d = step(first)
                while (!d.isAfter(end) && dates.size < 62) { dates += d; d = step(d) }
            }
            return dates.filter { !it.isBefore(start) && !it.isAfter(end) }.map { d ->
                Occurrence(
                    taskId = t.id,
                    title = title,
                    notes = notes,
                    date = d,
                    // Google's completed flag describes the returned occurrence only.
                    completed = d == first && t.completed == true,
                    link = t.link,
                )
            }
        }
    }
}
