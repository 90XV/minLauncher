package com.minlauncher.app.model

import kotlinx.serialization.Serializable

/**
 * Represents a launchable Android application activity shown in the launcher.
 */
data class AppEntry(
    val componentKey: String,
    val packageName: String,
    val activityName: String,
    val label: String
)

/**
 * Represents one of the 8 quick-access app slots on the home screen.
 */
data class TopSlot(
    val index: Int,
    val app: AppEntry?,
    val isPinned: Boolean
)

@Serializable
enum class ReminderSource {
    LOCAL,
    CALENDAR
}

/**
 * A reminder or calendar event displayed under Today's Reminders.
 */
@Serializable
data class ReminderItem(
    val id: String,
    val title: String,
    val timeMinutes: Int? = null,
    val isAllDay: Boolean = false,
    val isCompleted: Boolean = false,
    val source: ReminderSource = ReminderSource.LOCAL,
    val epochDay: Long = 0L
)

enum class ThemeMode {
    DARK_OLED,
    LIGHT_EINK,
    SYSTEM
}

enum class TopAppsMode {
    HYBRID,
    MANUAL_ONLY
}

/**
 * Immutable snapshot of persisted launcher preferences.
 */
data class LauncherPreferences(
    val themeMode: ThemeMode = ThemeMode.DARK_OLED,
    val topAppsMode: TopAppsMode = TopAppsMode.HYBRID,
    val calendarSyncEnabled: Boolean = false,
    val pinnedSlots: Map<Int, String> = emptyMap(),
    val hiddenApps: Set<String> = emptySet(),
    val localLaunchCounts: Map<String, Int> = emptyMap(),
    val localReminders: List<ReminderItem> = emptyList(),
    val installedAddons: List<InstalledAddon> = emptyList(),
    val readerPreferences: ReaderPreferences = ReaderPreferences()
)
