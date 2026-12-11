package com.minlauncher.app.data

import com.minlauncher.app.model.AppEntry
import com.minlauncher.app.model.ReminderItem
import com.minlauncher.app.model.ReminderSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReminderSortFilterTest {

    @Test
    fun mergeTodayReminders_sortsIncompleteAllDayTimedAndCompleted() {
        val today = 20_000L
        val local = listOf(
            ReminderItem("1", "Completed today", null, false, isCompleted = true, ReminderSource.LOCAL, today),
            ReminderItem("2", "Completed yesterday", null, false, isCompleted = true, ReminderSource.LOCAL, today - 1),
            ReminderItem("3", "Untimed task", null, false, isCompleted = false, ReminderSource.LOCAL, today - 1),
            ReminderItem("4", "Morning call", 9 * 60 + 30, false, isCompleted = false, ReminderSource.LOCAL, today)
        )
        val calendar = listOf(
            ReminderItem("c1", "Holiday", null, isAllDay = true, isCompleted = false, ReminderSource.CALENDAR, today),
            ReminderItem("c2", "Standup", 9 * 60, false, isCompleted = false, ReminderSource.CALENDAR, today)
        )

        val merged = ReminderMerger.mergeTodayReminders(local, calendar, today)

        assertEquals(listOf("Holiday", "Standup", "Morning call", "Untimed task", "Completed today"), merged.map { it.title })
    }

    @Test
    fun formatAndParseTimeInput_handlesValidAndInvalidInputs() {
        assertEquals(14 * 60 + 30, ReminderMerger.parseTimeInput("14:30"))
        assertEquals(5, ReminderMerger.parseTimeInput("0:05"))
        assertNull(ReminderMerger.parseTimeInput("25:00"))
        assertNull(ReminderMerger.parseTimeInput("abc"))

        assertEquals("14:30", ReminderMerger.formatMinutes(14 * 60 + 30, is24Hour = true))
        assertEquals("2:30 PM", ReminderMerger.formatMinutes(14 * 60 + 30, is24Hour = false))
        assertEquals("12:05 AM", ReminderMerger.formatMinutes(5, is24Hour = false))
    }

    @Test
    fun filterApps_excludesHiddenAndMatchesCaseInsensitive() {
        val apps = listOf(
            AppEntry("a/1", "a", "1", "Calendar"),
            AppEntry("b/1", "b", "1", "Camera"),
            AppEntry("c/1", "c", "1", "Phone")
        )

        val filtered = ReminderMerger.filterApps(apps, hiddenApps = setOf("b/1"), query = "ca")
        assertEquals(listOf("Calendar"), filtered.map { it.label })
    }

    @Test
    fun sanitizeReminderTitle_stripsControlCharsAndCapsLength() {
        assertEquals("Buy milk", ReminderMerger.sanitizeReminderTitle("  Buy\n\tmilk\u0000  "))
        val longTitle = "a".repeat(250)
        assertEquals(200, ReminderMerger.sanitizeReminderTitle(longTitle).length)
    }
}
