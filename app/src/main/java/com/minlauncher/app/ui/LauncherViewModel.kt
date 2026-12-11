package com.minlauncher.app.ui

import android.app.Application
import android.content.Intent
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import android.text.format.DateFormat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.minlauncher.app.data.AppRepository
import com.minlauncher.app.data.CalendarRepository
import com.minlauncher.app.data.PreferencesRepository
import com.minlauncher.app.data.ReminderMerger
import com.minlauncher.app.data.TimeTickObserver
import com.minlauncher.app.data.TopAppsResolver
import com.minlauncher.app.data.UsageStatsProvider
import com.minlauncher.app.model.AppEntry
import com.minlauncher.app.model.LauncherPreferences
import com.minlauncher.app.model.ReminderItem
import com.minlauncher.app.model.ThemeMode
import com.minlauncher.app.model.TopAppsMode
import com.minlauncher.app.model.TopSlot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

data class LauncherUiState(
    val now: LocalDateTime = LocalDateTime.now(),
    val is24Hour: Boolean = false,
    val topSlots: List<TopSlot> = List(TopAppsResolver.SLOT_COUNT) { TopSlot(it, null, false) },
    val todayReminders: List<ReminderItem> = emptyList(),
    val filteredApps: List<AppEntry> = emptyList(),
    val allVisibleApps: List<AppEntry> = emptyList(),
    val hiddenAppEntries: List<AppEntry> = emptyList(),
    val searchQuery: String = "",
    val preferences: LauncherPreferences = LauncherPreferences(),
    val hasUsageAccess: Boolean = false,
    val hasCalendarPermission: Boolean = false
)

class LauncherViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val prefsRepo = PreferencesRepository(appContext)
    private val appRepo = AppRepository(appContext)
    private val usageStatsProvider = UsageStatsProvider(appContext)
    private val calendarRepo = CalendarRepository(appContext)
    private val timeTickObserver = TimeTickObserver(appContext)

    private val searchQuery = MutableStateFlow("")
    private val rankedPackages = MutableStateFlow<List<String>>(emptyList())
    private val calendarEvents = MutableStateFlow<List<ReminderItem>>(emptyList())
    private val hasUsageAccess = MutableStateFlow(false)
    private val hasCalendarPermission = MutableStateFlow(false)
    private val is24Hour = MutableStateFlow(DateFormat.is24HourFormat(appContext))

    private data class SystemSignals(
        val now: LocalDateTime,
        val is24Hour: Boolean,
        val rankedPackages: List<String>,
        val calendarEvents: List<ReminderItem>,
        val hasUsageAccess: Boolean,
        val hasCalendarPermission: Boolean
    )

    private val systemSignalsFlow = combine(
        timeTickObserver.now,
        is24Hour,
        rankedPackages,
        calendarEvents,
        combine(hasUsageAccess, hasCalendarPermission) { usage, cal -> usage to cal }
    ) { now, use24h, ranked, calEvents, permissions ->
        SystemSignals(
            now = now,
            is24Hour = use24h,
            rankedPackages = ranked,
            calendarEvents = calEvents,
            hasUsageAccess = permissions.first,
            hasCalendarPermission = permissions.second
        )
    }

    val uiState: StateFlow<LauncherUiState> = combine(
        appRepo.apps,
        prefsRepo.preferencesFlow,
        searchQuery,
        systemSignalsFlow
    ) { apps, prefs, query, signals ->
        val todayEpochDay = signals.now.toLocalDate().toEpochDay()
        val topSlots = TopAppsResolver.resolveTopSlots(
            allApps = apps,
            hiddenApps = prefs.hiddenApps,
            pinnedSlots = prefs.pinnedSlots,
            mode = prefs.topAppsMode,
            rankedPackageUsage = signals.rankedPackages,
            localLaunchCounts = prefs.localLaunchCounts
        )
        val mergedReminders = ReminderMerger.mergeTodayReminders(
            localReminders = prefs.localReminders,
            calendarEvents = if (prefs.calendarSyncEnabled && signals.hasCalendarPermission) {
                signals.calendarEvents
            } else {
                emptyList()
            },
            todayEpochDay = todayEpochDay
        )
        val allVisible = ReminderMerger.filterApps(apps, prefs.hiddenApps, "")
        val filtered = ReminderMerger.filterApps(apps, prefs.hiddenApps, query)
        val hiddenEntries = apps.filter { it.componentKey in prefs.hiddenApps }

        LauncherUiState(
            now = signals.now,
            is24Hour = signals.is24Hour,
            topSlots = topSlots,
            todayReminders = mergedReminders,
            filteredApps = filtered,
            allVisibleApps = allVisible,
            hiddenAppEntries = hiddenEntries,
            searchQuery = query,
            preferences = prefs,
            hasUsageAccess = signals.hasUsageAccess,
            hasCalendarPermission = signals.hasCalendarPermission
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LauncherUiState()
    )

    init {
        appRepo.startObserving()
        timeTickObserver.startObserving()
        refreshSystemSignals()
    }

    override fun onCleared() {
        super.onCleared()
        appRepo.stopObserving()
        timeTickObserver.stopObserving()
    }

    fun refreshSystemSignals() {
        timeTickObserver.refresh()
        is24Hour.value = DateFormat.is24HourFormat(appContext)
        viewModelScope.launch(Dispatchers.IO) {
            val usageGranted = usageStatsProvider.hasUsageAccess()
            hasUsageAccess.value = usageGranted
            rankedPackages.value = if (usageGranted) {
                usageStatsProvider.getRankedPackagesLast7Days()
            } else {
                emptyList()
            }

            val calGranted = calendarRepo.hasCalendarPermission()
            hasCalendarPermission.value = calGranted
            calendarEvents.value = if (calGranted) {
                calendarRepo.getTodayEvents(LocalDate.now())
            } else {
                emptyList()
            }

            prefsRepo.pruneOldCompletedReminders(LocalDate.now().toEpochDay())
        }
    }

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun launchApp(app: AppEntry) {
        if (appRepo.launchApp(app)) {
            searchQuery.value = ""
            viewModelScope.launch(Dispatchers.IO) {
                prefsRepo.incrementLaunchCount(app.componentKey)
            }
        }
    }

    fun pinAppToSlot(slotIndex: Int, componentKey: String) {
        viewModelScope.launch(Dispatchers.IO) {
            prefsRepo.pinAppToSlot(slotIndex, componentKey)
        }
    }

    fun unpinSlot(slotIndex: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            prefsRepo.unpinSlot(slotIndex)
        }
    }

    fun clearAllPins() {
        viewModelScope.launch(Dispatchers.IO) {
            prefsRepo.clearAllPins()
        }
    }

    fun hideApp(componentKey: String) {
        viewModelScope.launch(Dispatchers.IO) {
            prefsRepo.hideApp(componentKey)
        }
    }

    fun unhideApp(componentKey: String) {
        viewModelScope.launch(Dispatchers.IO) {
            prefsRepo.unhideApp(componentKey)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch(Dispatchers.IO) {
            prefsRepo.setThemeMode(mode)
        }
    }

    fun setTopAppsMode(mode: TopAppsMode) {
        viewModelScope.launch(Dispatchers.IO) {
            prefsRepo.setTopAppsMode(mode)
        }
    }

    fun setCalendarSyncEnabled(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            prefsRepo.setCalendarSyncEnabled(enabled)
            if (enabled && calendarRepo.hasCalendarPermission()) {
                calendarEvents.value = calendarRepo.getTodayEvents(LocalDate.now())
            }
        }
    }

    fun addLocalReminder(title: String, timeMinutes: Int?) {
        val todayEpochDay = LocalDate.now().toEpochDay()
        viewModelScope.launch(Dispatchers.IO) {
            prefsRepo.addLocalReminder(title, timeMinutes, todayEpochDay)
        }
    }

    fun toggleLocalReminder(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            prefsRepo.toggleLocalReminder(id)
        }
    }

    fun deleteLocalReminder(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            prefsRepo.deleteLocalReminder(id)
        }
    }

    fun clearCompletedLocalReminders() {
        viewModelScope.launch(Dispatchers.IO) {
            prefsRepo.clearCompletedLocalReminders()
        }
    }

    fun openAppInfo(packageName: String) {
        appRepo.openAppInfo(packageName)
    }

    fun requestUninstall(packageName: String) {
        appRepo.requestUninstall(packageName)
    }

    fun openClockApp() {
        runCatching {
            val intent = Intent(AlarmClock.ACTION_SHOW_ALARMS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
        }
    }

    fun openCalendarApp() {
        runCatching {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_APP_CALENDAR)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
        }.onFailure {
            runCatching {
                val uri = CalendarContract.CONTENT_URI.buildUpon()
                    .appendPath("time")
                    .appendPath(System.currentTimeMillis().toString())
                    .build()
                val fallback = Intent(Intent.ACTION_VIEW, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                appContext.startActivity(fallback)
            }
        }
    }

    fun openUsageAccessSettings() {
        runCatching {
            val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
        }
    }

    fun openDefaultLauncherSettings() {
        runCatching {
            val intent = Intent(Settings.ACTION_HOME_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
        }
    }
}
