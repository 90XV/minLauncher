package com.minlauncher.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.minlauncher.app.model.AddonId
import com.minlauncher.app.model.BookProgress
import com.minlauncher.app.model.InstalledAddon
import com.minlauncher.app.model.LauncherPreferences
import com.minlauncher.app.model.ReaderPreferences
import com.minlauncher.app.model.ReminderItem
import com.minlauncher.app.model.ReminderSource
import com.minlauncher.app.model.SwipeSide
import com.minlauncher.app.model.ThemeMode
import com.minlauncher.app.model.TopAppsMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "min_launcher_prefs")

/**
 * Persists user settings, pinned 8-app slots, hidden apps, local launch counts, and local reminders.
 */
class PreferencesRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val TOP_APPS_MODE = stringPreferencesKey("top_apps_mode")
        val CALENDAR_SYNC = booleanPreferencesKey("calendar_sync_enabled")
        val PINNED_SLOTS = stringPreferencesKey("pinned_slots_json")
        val HIDDEN_APPS = stringPreferencesKey("hidden_apps_json")
        val LAUNCH_COUNTS = stringPreferencesKey("launch_counts_json")
        val LOCAL_REMINDERS = stringPreferencesKey("local_reminders_json")
        val INSTALLED_ADDONS = stringPreferencesKey("installed_addons_json")
        val READER_PREFS = stringPreferencesKey("reader_prefs_json")
    }

    val preferencesFlow: Flow<LauncherPreferences> = context.dataStore.data.map { prefs ->
        LauncherPreferences(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.DARK_OLED,
            topAppsMode = prefs[Keys.TOP_APPS_MODE]?.let { runCatching { TopAppsMode.valueOf(it) }.getOrNull() }
                ?: TopAppsMode.HYBRID,
            calendarSyncEnabled = prefs[Keys.CALENDAR_SYNC] ?: false,
            pinnedSlots = decodeOrDefault(prefs[Keys.PINNED_SLOTS], emptyMap()),
            hiddenApps = decodeOrDefault(prefs[Keys.HIDDEN_APPS], emptySet()),
            localLaunchCounts = decodeOrDefault(prefs[Keys.LAUNCH_COUNTS], emptyMap()),
            localReminders = decodeOrDefault(prefs[Keys.LOCAL_REMINDERS], emptyList()),
            installedAddons = decodeOrDefault(prefs[Keys.INSTALLED_ADDONS], emptyList()),
            readerPreferences = decodeOrDefault(prefs[Keys.READER_PREFS], ReaderPreferences())
        )
    }

    private inline fun <reified T> decodeOrDefault(raw: String?, default: T): T {
        if (raw.isNullOrBlank()) return default
        return runCatching { json.decodeFromString<T>(raw) }.getOrDefault(default)
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setTopAppsMode(mode: TopAppsMode) {
        context.dataStore.edit { it[Keys.TOP_APPS_MODE] = mode.name }
    }

    suspend fun setCalendarSyncEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.CALENDAR_SYNC] = enabled }
    }

    suspend fun pinAppToSlot(slotIndex: Int, componentKey: String) {
        if (slotIndex !in 0..7) return
        context.dataStore.edit { prefs ->
            val current = decodeOrDefault<Map<Int, String>>(prefs[Keys.PINNED_SLOTS], emptyMap())
                .filterValues { it != componentKey }
                .toMutableMap()
            current[slotIndex] = componentKey
            prefs[Keys.PINNED_SLOTS] = json.encodeToString(current)
        }
    }

    suspend fun unpinSlot(slotIndex: Int) {
        context.dataStore.edit { prefs ->
            val current = decodeOrDefault<Map<Int, String>>(prefs[Keys.PINNED_SLOTS], emptyMap())
                .toMutableMap()
            current.remove(slotIndex)
            prefs[Keys.PINNED_SLOTS] = json.encodeToString(current)
        }
    }

    suspend fun clearAllPins() {
        context.dataStore.edit { prefs ->
            prefs[Keys.PINNED_SLOTS] = json.encodeToString(emptyMap<Int, String>())
        }
    }

    suspend fun hideApp(componentKey: String) {
        context.dataStore.edit { prefs ->
            val hidden = decodeOrDefault<Set<String>>(prefs[Keys.HIDDEN_APPS], emptySet()).toMutableSet()
            hidden.add(componentKey)
            prefs[Keys.HIDDEN_APPS] = json.encodeToString(hidden)

            val pinned = decodeOrDefault<Map<Int, String>>(prefs[Keys.PINNED_SLOTS], emptyMap())
                .filterValues { it != componentKey }
            prefs[Keys.PINNED_SLOTS] = json.encodeToString(pinned)
        }
    }

    suspend fun unhideApp(componentKey: String) {
        context.dataStore.edit { prefs ->
            val hidden = decodeOrDefault<Set<String>>(prefs[Keys.HIDDEN_APPS], emptySet()).toMutableSet()
            hidden.remove(componentKey)
            prefs[Keys.HIDDEN_APPS] = json.encodeToString(hidden)
        }
    }

    suspend fun incrementLaunchCount(componentKey: String) {
        context.dataStore.edit { prefs ->
            val counts = decodeOrDefault<Map<String, Int>>(prefs[Keys.LAUNCH_COUNTS], emptyMap()).toMutableMap()
            counts[componentKey] = (counts[componentKey] ?: 0) + 1
            prefs[Keys.LAUNCH_COUNTS] = json.encodeToString(counts)
        }
    }

    suspend fun addLocalReminder(title: String, timeMinutes: Int?, epochDay: Long) {
        val sanitized = ReminderMerger.sanitizeReminderTitle(title)
        if (sanitized.isEmpty()) return
        val safeMinutes = timeMinutes?.coerceIn(0, 23 * 60 + 59)
        context.dataStore.edit { prefs ->
            val list = decodeOrDefault<List<ReminderItem>>(prefs[Keys.LOCAL_REMINDERS], emptyList()).toMutableList()
            list.add(
                ReminderItem(
                    id = UUID.randomUUID().toString(),
                    title = sanitized,
                    timeMinutes = safeMinutes,
                    isAllDay = false,
                    isCompleted = false,
                    source = ReminderSource.LOCAL,
                    epochDay = epochDay
                )
            )
            prefs[Keys.LOCAL_REMINDERS] = json.encodeToString(list)
        }
    }

    suspend fun toggleLocalReminder(id: String) {
        context.dataStore.edit { prefs ->
            val list = decodeOrDefault<List<ReminderItem>>(prefs[Keys.LOCAL_REMINDERS], emptyList())
                .map { item -> if (item.id == id) item.copy(isCompleted = !item.isCompleted) else item }
            prefs[Keys.LOCAL_REMINDERS] = json.encodeToString(list)
        }
    }

    suspend fun deleteLocalReminder(id: String) {
        context.dataStore.edit { prefs ->
            val list = decodeOrDefault<List<ReminderItem>>(prefs[Keys.LOCAL_REMINDERS], emptyList())
                .filterNot { it.id == id }
            prefs[Keys.LOCAL_REMINDERS] = json.encodeToString(list)
        }
    }

    suspend fun clearCompletedLocalReminders() {
        context.dataStore.edit { prefs ->
            val list = decodeOrDefault<List<ReminderItem>>(prefs[Keys.LOCAL_REMINDERS], emptyList())
                .filterNot { it.isCompleted }
            prefs[Keys.LOCAL_REMINDERS] = json.encodeToString(list)
        }
    }

    suspend fun pruneOldCompletedReminders(currentEpochDay: Long) {
        context.dataStore.edit { prefs ->
            val list = decodeOrDefault<List<ReminderItem>>(prefs[Keys.LOCAL_REMINDERS], emptyList())
            val pruned = list.filter { !it.isCompleted || it.epochDay >= currentEpochDay }
            if (pruned.size != list.size) {
                prefs[Keys.LOCAL_REMINDERS] = json.encodeToString(pruned)
            }
        }
    }

    suspend fun setAddonPlacement(id: AddonId, side: SwipeSide?) {
        context.dataStore.edit { prefs ->
            val current = decodeOrDefault<List<InstalledAddon>>(prefs[Keys.INSTALLED_ADDONS], emptyList())
                .filterNot { it.id == id || (side != null && it.side == side) }
                .toMutableList()
            if (side != null) {
                current.add(InstalledAddon(id = id, side = side))
            }
            prefs[Keys.INSTALLED_ADDONS] = json.encodeToString(current)
        }
    }

    suspend fun selectOrAddBook(book: BookProgress) {
        context.dataStore.edit { prefs ->
            val current = decodeOrDefault(prefs[Keys.READER_PREFS], ReaderPreferences())
            val existing = current.recentBooks.firstOrNull { it.uriString == book.uriString }
            val merged = (existing ?: book).copy(
                title = book.title,
                format = book.format,
                totalPages = if (book.totalPages > 0) book.totalPages else (existing?.totalPages ?: 0),
                lastOpenedAt = System.currentTimeMillis()
            )
            val updatedRecents = (listOf(merged) + current.recentBooks.filterNot { it.uriString == book.uriString })
                .take(20)
            prefs[Keys.READER_PREFS] = json.encodeToString(
                current.copy(currentBookUri = merged.uriString, recentBooks = updatedRecents)
            )
        }
    }

    suspend fun updateBookProgress(
        uriString: String,
        pageIndex: Int,
        scrollItemIndex: Int,
        scrollItemOffset: Int,
        totalPages: Int
    ) {
        context.dataStore.edit { prefs ->
            val current = decodeOrDefault(prefs[Keys.READER_PREFS], ReaderPreferences())
            val existing = current.recentBooks.firstOrNull { it.uriString == uriString } ?: return@edit
            val updated = existing.copy(
                pageIndex = pageIndex.coerceAtLeast(0),
                scrollItemIndex = scrollItemIndex.coerceAtLeast(0),
                scrollItemOffset = scrollItemOffset.coerceAtLeast(0),
                totalPages = totalPages.coerceAtLeast(existing.totalPages),
                lastOpenedAt = System.currentTimeMillis()
            )
            val updatedRecents = current.recentBooks.map {
                if (it.uriString == uriString) updated else it
            }
            prefs[Keys.READER_PREFS] = json.encodeToString(current.copy(recentBooks = updatedRecents))
        }
    }

    suspend fun removeRecentBook(uriString: String) {
        context.dataStore.edit { prefs ->
            val current = decodeOrDefault(prefs[Keys.READER_PREFS], ReaderPreferences())
            val remaining = current.recentBooks.filterNot { it.uriString == uriString }
            val nextCurrent = if (current.currentBookUri == uriString) {
                remaining.firstOrNull()?.uriString
            } else {
                current.currentBookUri
            }
            prefs[Keys.READER_PREFS] = json.encodeToString(
                current.copy(currentBookUri = nextCurrent, recentBooks = remaining)
            )
        }
    }

    suspend fun setReaderFontSize(fontSizeSp: Int) {
        val clamped = fontSizeSp.coerceIn(12, 28)
        context.dataStore.edit { prefs ->
            val current = decodeOrDefault(prefs[Keys.READER_PREFS], ReaderPreferences())
            prefs[Keys.READER_PREFS] = json.encodeToString(current.copy(fontSizeSp = clamped))
        }
    }

    suspend fun setPdfInvertInDark(invert: Boolean) {
        context.dataStore.edit { prefs ->
            val current = decodeOrDefault(prefs[Keys.READER_PREFS], ReaderPreferences())
            prefs[Keys.READER_PREFS] = json.encodeToString(current.copy(pdfInvertInDark = invert))
        }
    }
}
