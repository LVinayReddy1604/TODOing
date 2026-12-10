package com.aitestdevelop.todong.data.calendar

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

data class CalendarInfo(
    val id: Long,
    val name: String,
    val account: String,
    val color: Int,
)

/** One occurrence of a calendar event (recurring events like birthdays are expanded). */
data class CalEvent(
    val stableId: String,
    val title: String,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val startTime: LocalTime?,
    val allDay: Boolean,
    val color: Int,
    val calendarName: String,
    val isBirthday: Boolean,
) {
    fun occursOn(date: LocalDate) = !date.isBefore(startDate) && !date.isAfter(endDate)
}

/**
 * Reads Google Calendar data that Android already syncs into the on-device Calendar Provider
 * (including the "Birthdays" calendar), so no Calendar API OAuth scope is needed.
 */
class CalendarSource(private val context: Context) {

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED

    suspend fun calendars(): List<CalendarInfo> = withContext(Dispatchers.IO) {
        if (!hasPermission()) return@withContext emptyList()
        val out = mutableListOf<CalendarInfo>()
        context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            arrayOf(
                CalendarContract.Calendars._ID,
                CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
                CalendarContract.Calendars.ACCOUNT_NAME,
                CalendarContract.Calendars.CALENDAR_COLOR,
            ),
            "${CalendarContract.Calendars.VISIBLE} = 1",
            null,
            CalendarContract.Calendars.ACCOUNT_NAME,
        )?.use { c ->
            while (c.moveToNext()) {
                out += CalendarInfo(
                    id = c.getLong(0),
                    name = c.getString(1) ?: "Calendar",
                    account = c.getString(2) ?: "",
                    color = c.getInt(3),
                )
            }
        }
        out
    }

    /** All event occurrences touching [from]..[to] (inclusive), excluding hidden calendars. */
    suspend fun events(
        from: LocalDate,
        to: LocalDate,
        excludedCalendarIds: Set<String> = emptySet(),
    ): List<CalEvent> = withContext(Dispatchers.IO) {
        if (!hasPermission()) return@withContext emptyList()
        val zone = ZoneId.systemDefault()
        // Widen by a day on each side: all-day events are stored in UTC.
        val begin = from.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = to.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, begin)
            ContentUris.appendId(it, end)
        }.build()

        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.CALENDAR_ID,
            CalendarContract.Instances.DISPLAY_COLOR,
            CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
            CalendarContract.Instances.OWNER_ACCOUNT,
            CalendarContract.Instances.UID_2445,
        )
        val out = mutableListOf<CalEvent>()
        try {
            context.contentResolver.query(
                uri, projection,
                "${CalendarContract.Instances.VISIBLE} = 1", null,
                "${CalendarContract.Instances.BEGIN} ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    val eventId = c.getLong(0)
                    val startMs = c.getLong(1)
                    val endMs = c.getLong(2)
                    val title = c.getString(3)?.takeIf { it.isNotBlank() } ?: "(No title)"
                    val allDay = c.getInt(4) == 1
                    val calendarId = c.getLong(5)
                    if (calendarId.toString() in excludedCalendarIds) continue
                    val color = c.getInt(6)
                    val calName = c.getString(7) ?: ""
                    val owner = c.getString(8) ?: ""
                    val uid = c.getString(9)

                    val evZone: ZoneId = if (allDay) ZoneOffset.UTC else zone
                    val startDate = Instant.ofEpochMilli(startMs).atZone(evZone).toLocalDate()
                    val endDate = Instant.ofEpochMilli((endMs - 1).coerceAtLeast(startMs))
                        .atZone(evZone).toLocalDate()
                    if (endDate.isBefore(from) || startDate.isAfter(to)) continue

                    val isBirthday = owner.contains("#contacts@group.v.calendar.google.com") ||
                        owner.contains("addressbook#contacts") ||
                        calName.contains("birthday", ignoreCase = true) ||
                        title.contains("birthday", ignoreCase = true) ||
                        title.contains("bday", ignoreCase = true)

                    // Device-local event IDs differ between phones; prefer the iCal UID so
                    // completion state syncs across devices.
                    val stable = uid?.takeIf { it.isNotBlank() } ?: "${title.lowercase()}|$calName|$eventId"

                    out += CalEvent(
                        stableId = stable,
                        title = title,
                        startDate = startDate,
                        endDate = endDate,
                        startTime = if (allDay) null else
                            Instant.ofEpochMilli(startMs).atZone(zone).toLocalTime(),
                        allDay = allDay,
                        color = color,
                        calendarName = calName,
                        isBirthday = isBirthday,
                    )
                }
            }
        } catch (_: SecurityException) {
            return@withContext emptyList()
        }
        out.distinctBy { it.stableId to it.startDate }
    }

    /** Emits once immediately and then whenever the calendar provider changes. */
    fun changes(): Flow<Unit> = callbackFlow {
        trySend(Unit)
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        val registered = try {
            context.contentResolver.registerContentObserver(
                CalendarContract.CONTENT_URI, true, observer,
            )
            true
        } catch (_: SecurityException) {
            false
        }
        awaitClose { if (registered) context.contentResolver.unregisterContentObserver(observer) }
    }.conflate()
}
