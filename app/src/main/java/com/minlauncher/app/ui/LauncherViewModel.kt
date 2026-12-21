package com.minlauncher.app.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import android.text.format.DateFormat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.minlauncher.app.data.AppRepository
import com.minlauncher.app.data.AppSearch
import com.minlauncher.app.data.CalendarRepository
import com.minlauncher.app.data.PreferencesRepository
import com.minlauncher.app.data.ReminderMerger
import com.minlauncher.app.data.TimeTickObserver
import com.minlauncher.app.data.TopAppsResolver
import com.minlauncher.app.data.UsageStatsProvider
import com.minlauncher.app.model.AddonId
import com.minlauncher.app.model.AppEntry
import com.minlauncher.app.model.BookFormat
import com.minlauncher.app.model.BookProgress
import com.minlauncher.app.model.LauncherPreferences
import com.minlauncher.app.model.ReminderItem
import com.minlauncher.app.model.SwipeSide
import com.minlauncher.app.model.ThemeMode
import com.minlauncher.app.model.TopAppsMode
import com.minlauncher.app.model.TopSlot
import com.minlauncher.app.reader.BookRepository
import com.minlauncher.app.reader.EpubBookIndex
import com.minlauncher.app.reader.EpubChapter
import com.minlauncher.app.reader.PdfDocumentSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

sealed interface ReaderLoadState {
    data object Empty : ReaderLoadState
    data class Loading(val title: String) : ReaderLoadState
    data class LoadedEpub(
        val progress: BookProgress,
        val index: EpubBookIndex,
        val chapterIndex: Int,
        val chapter: EpubChapter?,
        val isLoadingChapter: Boolean = false
    ) : ReaderLoadState
    data class LoadedPdf(val progress: BookProgress, val session: PdfDocumentSession) : ReaderLoadState
    data class Error(val uriString: String, val title: String, val message: String) : ReaderLoadState
}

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
    val hasCalendarPermission: Boolean = false,
    val readerLoadState: ReaderLoadState = ReaderLoadState.Empty
)

class LauncherViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val prefsRepo = PreferencesRepository(appContext)
    private val appRepo = AppRepository(appContext)
    private val usageStatsProvider = UsageStatsProvider(appContext)
    private val calendarRepo = CalendarRepository(appContext)
    private val timeTickObserver = TimeTickObserver(appContext)
    private val bookRepo = BookRepository(appContext)

    private val searchQuery = MutableStateFlow("")
    private val rankedPackages = MutableStateFlow<List<String>>(emptyList())
    private val calendarEvents = MutableStateFlow<List<ReminderItem>>(emptyList())
    private val hasUsageAccess = MutableStateFlow(false)
    private val hasCalendarPermission = MutableStateFlow(false)
    private val is24Hour = MutableStateFlow(DateFormat.is24HourFormat(appContext))
    private val readerLoadState = MutableStateFlow<ReaderLoadState>(ReaderLoadState.Empty)
    private var activePdfSession: PdfDocumentSession? = null
    private var chapterLoadJob: Job? = null

    private data class TopSlotsKey(
        val hiddenApps: Set<String>,
        val pinnedSlots: Map<Int, String>,
        val mode: TopAppsMode,
        val localCounts: Map<String, Int>
    )

    private data class AppsLists(
        val allVisible: List<AppEntry>,
        val filtered: List<AppEntry>,
        val hiddenEntries: List<AppEntry>
    )

    private data class HomeComputed(
        val now: LocalDateTime,
        val is24Hour: Boolean,
        val topSlots: List<TopSlot>,
        val todayReminders: List<ReminderItem>,
        val appsLists: AppsLists
    )

    private val todayEpochDayFlow = timeTickObserver.now
        .map { it.toLocalDate().toEpochDay() }
        .distinctUntilChanged()

    private val topSlotsFlow = combine(
        appRepo.apps,
        prefsRepo.preferencesFlow.map {
            TopSlotsKey(it.hiddenApps, it.pinnedSlots, it.topAppsMode, it.localLaunchCounts)
        }.distinctUntilChanged(),
        rankedPackages
    ) { apps, key, ranked ->
        TopAppsResolver.resolveTopSlots(
            allApps = apps,
            hiddenApps = key.hiddenApps,
            pinnedSlots = key.pinnedSlots,
            mode = key.mode,
            rankedPackageUsage = ranked,
            localLaunchCounts = key.localCounts
        )
    }.distinctUntilChanged()

    private val remindersFlow = combine(
        prefsRepo.preferencesFlow.map { it.localReminders to it.calendarSyncEnabled }.distinctUntilChanged(),
        calendarEvents,
        hasCalendarPermission,
        todayEpochDayFlow
    ) { (localReminders, calEnabled), calEvents, calPerm, todayEpochDay ->
        ReminderMerger.mergeTodayReminders(
            localReminders = localReminders,
            calendarEvents = if (calEnabled && calPerm) calEvents else emptyList(),
            todayEpochDay = todayEpochDay
        )
    }.distinctUntilChanged()

    private val appsListsFlow = combine(
        appRepo.apps,
        prefsRepo.preferencesFlow.map { it.hiddenApps }.distinctUntilChanged(),
        searchQuery
    ) { apps, hidden, query ->
        AppsLists(
            allVisible = AppSearch.filterAndRank(apps, hidden, ""),
            filtered = AppSearch.filterAndRank(apps, hidden, query),
            hiddenEntries = apps.filter { it.componentKey in hidden }
        )
    }.distinctUntilChanged()

    private val homeComputedFlow = combine(
        timeTickObserver.now,
        is24Hour,
        topSlotsFlow,
        remindersFlow,
        appsListsFlow
    ) { now, use24h, topSlots, reminders, appsLists ->
        HomeComputed(
            now = now,
            is24Hour = use24h,
            topSlots = topSlots,
            todayReminders = reminders,
            appsLists = appsLists
        )
    }

    val uiState: StateFlow<LauncherUiState> = combine(
        homeComputedFlow,
        prefsRepo.preferencesFlow,
        searchQuery,
        combine(hasUsageAccess, hasCalendarPermission) { usage, cal -> usage to cal },
        readerLoadState
    ) { home, prefs, query, permissions, bookState ->
        LauncherUiState(
            now = home.now,
            is24Hour = home.is24Hour,
            topSlots = home.topSlots,
            todayReminders = home.todayReminders,
            filteredApps = home.appsLists.filtered,
            allVisibleApps = home.appsLists.allVisible,
            hiddenAppEntries = home.appsLists.hiddenEntries,
            searchQuery = query,
            preferences = prefs,
            hasUsageAccess = permissions.first,
            hasCalendarPermission = permissions.second,
            readerLoadState = bookState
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
        observeActiveBook()
    }

    override fun onCleared() {
        super.onCleared()
        appRepo.stopObserving()
        timeTickObserver.stopObserving()
        viewModelScope.launch(Dispatchers.IO) {
            closeActivePdfSession()
        }
    }

    private fun observeActiveBook() {
        viewModelScope.launch {
            prefsRepo.preferencesFlow
                .map { prefs ->
                    val readerInstalled = prefs.installedAddons.any { it.id == AddonId.READER }
                    readerInstalled to prefs.readerPreferences.currentBookUri
                }
                .distinctUntilChanged()
                .collect { (readerInstalled, currentUri) ->
                    if (!readerInstalled || currentUri.isNullOrBlank()) {
                        closeActivePdfSession()
                        readerLoadState.value = ReaderLoadState.Empty
                    } else {
                        val prefs = prefsRepo.preferencesFlow.first()
                        val bookProgress = prefs.readerPreferences.recentBooks
                            .firstOrNull { it.uriString == currentUri }
                        loadBook(currentUri, bookProgress)
                    }
                }
        }
    }

    private suspend fun closeActivePdfSession() {
        val session = activePdfSession
        activePdfSession = null
        session?.close()
    }

    private suspend fun loadBook(uriString: String, existingProgress: BookProgress?) {
        chapterLoadJob?.cancel()
        closeActivePdfSession()
        val uri = Uri.parse(uriString)
        val fallbackTitle = existingProgress?.title ?: "Book"
        readerLoadState.value = ReaderLoadState.Loading(fallbackTitle)

        runCatching {
            val metadata = existingProgress?.let { BookRepository.BookMetadata(it.title, it.format) }
                ?: bookRepo.inspectBook(uri)
                ?: throw IllegalArgumentException("Unsupported file format (use PDF or EPUB)")

            val progress = existingProgress ?: BookProgress(
                uriString = uriString,
                title = metadata.title,
                format = metadata.format
            )

            when (metadata.format) {
                BookFormat.EPUB -> {
                    val index = bookRepo.loadEpubIndex(uri, metadata.title)
                    val chapterIdx = progress.pageIndex.coerceIn(0, index.chapters.lastIndex)
                    val chapter = bookRepo.loadEpubChapter(uri, index.chapters[chapterIdx])
                    val normalized = progress.copy(
                        pageIndex = chapterIdx,
                        totalPages = index.chapters.size
                    )
                    readerLoadState.value = ReaderLoadState.LoadedEpub(
                        progress = normalized,
                        index = index,
                        chapterIndex = chapterIdx,
                        chapter = chapter
                    )
                }
                BookFormat.PDF -> {
                    val pdf = bookRepo.openPdf(uri)
                    activePdfSession = pdf
                    val normalized = progress.copy(totalPages = pdf.pageCount)
                    readerLoadState.value = ReaderLoadState.LoadedPdf(normalized, pdf)
                }
            }
        }.onFailure { err ->
            readerLoadState.value = ReaderLoadState.Error(
                uriString = uriString,
                title = fallbackTitle,
                message = err.message ?: "File could not be opened"
            )
        }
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

    fun setAddonPlacement(id: AddonId, side: SwipeSide?) {
        viewModelScope.launch(Dispatchers.IO) {
            prefsRepo.setAddonPlacement(id, side)
        }
    }

    fun openPickedBook(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            bookRepo.takePersistableReadPermission(uri)
            val meta = bookRepo.inspectBook(uri) ?: run {
                readerLoadState.value = ReaderLoadState.Error(
                    uriString = uri.toString(),
                    title = "Book",
                    message = "Unsupported file. Choose a .pdf or .epub file."
                )
                return@launch
            }
            prefsRepo.selectOrAddBook(
                BookProgress(
                    uriString = uri.toString(),
                    title = meta.title,
                    format = meta.format
                )
            )
        }
    }

    fun selectRecentBook(book: BookProgress) {
        viewModelScope.launch(Dispatchers.IO) {
            prefsRepo.selectOrAddBook(book)
        }
    }

    fun updateBookPosition(
        uriString: String,
        pageIndex: Int,
        scrollItemIndex: Int,
        scrollItemOffset: Int,
        totalPages: Int
    ) {
        val currentReader = readerLoadState.value
        if (currentReader is ReaderLoadState.LoadedEpub &&
            currentReader.progress.uriString == uriString
        ) {
            val targetChapter = pageIndex.coerceIn(0, currentReader.index.chapters.lastIndex)
            if (targetChapter != currentReader.chapterIndex) {
                chapterLoadJob?.cancel()
                readerLoadState.value = currentReader.copy(
                    chapterIndex = targetChapter,
                    chapter = null,
                    isLoadingChapter = true
                )
                chapterLoadJob = viewModelScope.launch(Dispatchers.IO) {
                    runCatching {
                        bookRepo.loadEpubChapter(Uri.parse(uriString), currentReader.index.chapters[targetChapter])
                    }.onSuccess { loadedChapter ->
                        val latest = readerLoadState.value
                        if (latest is ReaderLoadState.LoadedEpub &&
                            latest.progress.uriString == uriString &&
                            latest.chapterIndex == targetChapter
                        ) {
                            readerLoadState.value = latest.copy(
                                chapter = loadedChapter,
                                isLoadingChapter = false
                            )
                        }
                    }.onFailure { err ->
                        readerLoadState.value = ReaderLoadState.Error(
                            uriString = uriString,
                            title = currentReader.index.title,
                            message = err.message ?: "Could not load chapter"
                        )
                    }
                }
            }
        }

        viewModelScope.launch(Dispatchers.IO) {
            prefsRepo.updateBookProgress(
                uriString = uriString,
                pageIndex = pageIndex,
                scrollItemIndex = scrollItemIndex,
                scrollItemOffset = scrollItemOffset,
                totalPages = totalPages
            )
        }
    }

    fun trimReaderMemory() {
        viewModelScope.launch(Dispatchers.IO) {
            activePdfSession?.trimMemory()
        }
    }

    fun removeRecentBook(uriString: String) {
        viewModelScope.launch(Dispatchers.IO) {
            prefsRepo.removeRecentBook(uriString)
        }
    }

    fun setReaderFontSize(fontSizeSp: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            prefsRepo.setReaderFontSize(fontSizeSp)
        }
    }

    fun setPdfInvertInDark(invert: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            prefsRepo.setPdfInvertInDark(invert)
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
