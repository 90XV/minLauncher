package com.minlauncher.app.data

import com.minlauncher.app.model.AppEntry
import com.minlauncher.app.model.ReminderItem
import java.util.Locale

/**
 * Pure domain helpers for merging/sorting today's reminders and filtering apps.
 */
object ReminderMerger {

    fun mergeTodayReminders(
        localReminders: List<ReminderItem>,
        calendarEvents: List<ReminderItem>,
        todayEpochDay: Long
    ): List<ReminderItem> {
        val activeLocal = localReminders.filter { !it.isCompleted || it.epochDay >= todayEpochDay }
        return (activeLocal + calendarEvents).sortedWith(
            compareBy<ReminderItem> { it.isCompleted }
                .thenByDescending { it.isAllDay }
                .thenBy { it.timeMinutes ?: Int.MAX_VALUE }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
        )
    }

    fun formatMinutes(timeMinutes: Int, is24Hour: Boolean): String {
        val clamped = timeMinutes.coerceIn(0, 23 * 60 + 59)
        val hour24 = clamped / 60
        val minute = clamped % 60
        return if (is24Hour) {
            String.format(Locale.US, "%02d:%02d", hour24, minute)
        } else {
            val suffix = if (hour24 < 12) "AM" else "PM"
            val hour12 = when {
                hour24 == 0 -> 12
                hour24 > 12 -> hour24 - 12
                else -> hour24
            }
            String.format(Locale.US, "%d:%02d %s", hour12, minute, suffix)
        }
    }

    fun parseTimeInput(raw: String): Int? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val parts = trimmed.split(":")
        if (parts.size != 2) return null
        val hour = parts[0].toIntOrNull() ?: return null
        val minute = parts[1].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour * 60 + minute
    }

    fun sanitizeReminderTitle(raw: String, maxLength: Int = 200): String {
        return raw.replace(Regex("[\\p{Cntrl}\\s]+"), " ")
            .trim()
            .take(maxLength)
    }

    fun filterApps(
        allApps: List<AppEntry>,
        hiddenApps: Set<String>,
        query: String
    ): List<AppEntry> {
        val normalizedQuery = query.trim()
        return allApps.filter { app ->
            app.componentKey !in hiddenApps &&
                (normalizedQuery.isEmpty() || app.label.contains(normalizedQuery, ignoreCase = true))
        }
    }
}
