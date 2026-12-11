package com.minlauncher.app.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.minlauncher.app.model.ReminderItem
import com.minlauncher.app.model.ReminderSource
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Reads today's events from Android CalendarContract when READ_CALENDAR permission is granted.
 */
class CalendarRepository(private val context: Context) {

    fun hasCalendarPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun getTodayEvents(today: LocalDate = LocalDate.now()): List<ReminderItem> {
        if (!hasCalendarPermission()) return emptyList()

        val zone = ZoneId.systemDefault()
        val startMillis = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val endMillis = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
        val todayEpochDay = today.toEpochDay()

        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY
        )

        val events = mutableListOf<ReminderItem>()
        runCatching {
            CalendarContract.Instances.query(
                context.contentResolver,
                projection,
                startMillis,
                endMillis
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(CalendarContract.Instances.EVENT_ID)
                val titleIdx = cursor.getColumnIndex(CalendarContract.Instances.TITLE)
                val beginIdx = cursor.getColumnIndex(CalendarContract.Instances.BEGIN)
                val endIdx = cursor.getColumnIndex(CalendarContract.Instances.END)
                val allDayIdx = cursor.getColumnIndex(CalendarContract.Instances.ALL_DAY)

                while (cursor.moveToNext()) {
                    val eventId = if (idIdx >= 0) cursor.getLong(idIdx) else 0L
                    val title = if (titleIdx >= 0) cursor.getString(titleIdx)?.trim().orEmpty() else ""
                    if (title.isEmpty()) continue
                    val begin = if (beginIdx >= 0) cursor.getLong(beginIdx) else startMillis
                    val end = if (endIdx >= 0) cursor.getLong(endIdx) else begin
                    val isAllDay = allDayIdx >= 0 && cursor.getInt(allDayIdx) == 1

                    if (isAllDay) {
                        // All-day instances are stored in UTC midnight; filter to avoid timezone bleed.
                        val utcStartDate = Instant.ofEpochMilli(begin).atZone(ZoneOffset.UTC).toLocalDate()
                        val utcEndDate = Instant.ofEpochMilli(end).atZone(ZoneOffset.UTC).toLocalDate()
                        val endsOnOrAfterToday = !today.isBefore(utcStartDate) && today.isBefore(utcEndDate)
                        val singleDayMatch = utcStartDate == today
                        if (!endsOnOrAfterToday && !singleDayMatch) continue

                        events.add(
                            ReminderItem(
                                id = "cal_${eventId}_$begin",
                                title = title,
                                timeMinutes = null,
                                isAllDay = true,
                                isCompleted = false,
                                source = ReminderSource.CALENDAR,
                                epochDay = todayEpochDay
                            )
                        )
                    } else {
                        val localBegin = Instant.ofEpochMilli(begin).atZone(zone).toLocalDateTime()
                        val minutes = if (localBegin.toLocalDate() == today) {
                            localBegin.hour * 60 + localBegin.minute
                        } else {
                            0
                        }
                        events.add(
                            ReminderItem(
                                id = "cal_${eventId}_$begin",
                                title = title,
                                timeMinutes = minutes,
                                isAllDay = false,
                                isCompleted = false,
                                source = ReminderSource.CALENDAR,
                                epochDay = todayEpochDay
                            )
                        )
                    }
                }
            }
        }

        return events.distinctBy { it.id }
    }
}
