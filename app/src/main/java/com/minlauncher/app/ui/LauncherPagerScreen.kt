package com.minlauncher.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.minlauncher.app.model.AddonId
import com.minlauncher.app.model.AppEntry
import com.minlauncher.app.model.BookProgress
import com.minlauncher.app.model.LauncherPage
import com.minlauncher.app.model.SwipeSide
import com.minlauncher.app.model.ThemeMode
import com.minlauncher.app.model.TopAppsMode
import com.minlauncher.app.model.resolveLauncherPages
import kotlinx.coroutines.launch

@Composable
fun LauncherPagerScreen(
    uiState: LauncherUiState,
    returnHomeTick: Int,
    onLaunchApp: (AppEntry) -> Unit,
    onOpenClock: () -> Unit,
    onOpenCalendar: () -> Unit,
    onUpdateSearchQuery: (String) -> Unit,
    onAddLocalReminder: (title: String, timeMinutes: Int?) -> Unit,
    onToggleLocalReminder: (String) -> Unit,
    onDeleteLocalReminder: (String) -> Unit,
    onClearCompletedReminders: () -> Unit,
    onPinAppToSlot: (Int, String) -> Unit,
    onUnpinSlot: (Int) -> Unit,
    onClearAllPins: () -> Unit,
    onHideApp: (String) -> Unit,
    onUnhideApp: (String) -> Unit,
    onAppInfo: (String) -> Unit,
    onUninstallApp: (String) -> Unit,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectTopAppsMode: (TopAppsMode) -> Unit,
    onToggleCalendarSync: (Boolean) -> Unit,
    onRequestCalendarPermission: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    onOpenDefaultLauncher: () -> Unit,
    onSetAddonPlacement: (AddonId, SwipeSide?) -> Unit,
    onPickBookFile: () -> Unit,
    onSelectRecentBook: (BookProgress) -> Unit,
    onRemoveRecentBook: (String) -> Unit,
    onUpdateBookPosition: (uriString: String, pageIndex: Int, scrollItemIndex: Int, scrollItemOffset: Int, totalPages: Int) -> Unit,
    onSetReaderFontSize: (Int) -> Unit,
    onTogglePdfInvert: (Boolean) -> Unit,
    onTrimReaderMemory: () -> Unit
) {
    val layout = remember(uiState.preferences.installedAddons) {
        resolveLauncherPages(uiState.preferences.installedAddons)
    }
    val pages = layout.pages
    val homeIndex = layout.homeIndex

    val pagerState = rememberPagerState(
        initialPage = homeIndex,
        pageCount = { pages.size }
    )
    val coroutineScope = rememberCoroutineScope()
    var isReaderSwipeLocked by remember { mutableStateOf(false) }

    var previousHomeIndex by remember { mutableIntStateOf(homeIndex) }
    LaunchedEffect(homeIndex, pages.size) {
        if (previousHomeIndex != homeIndex) {
            if (pagerState.currentPage == previousHomeIndex) {
                pagerState.scrollToPage(homeIndex)
            }
            previousHomeIndex = homeIndex
        } else if (pagerState.currentPage >= pages.size) {
            pagerState.scrollToPage(homeIndex)
        }
    }

    LaunchedEffect(pagerState.currentPage, homeIndex) {
        if (pagerState.currentPage == homeIndex) {
            isReaderSwipeLocked = false
            onTrimReaderMemory()
        }
    }

    LaunchedEffect(returnHomeTick) {
        if (returnHomeTick > 0 && pagerState.currentPage != homeIndex) {
            pagerState.animateScrollToPage(homeIndex)
        }
    }

    BackHandler(enabled = pagerState.currentPage != homeIndex) {
        coroutineScope.launch {
            pagerState.animateScrollToPage(homeIndex)
        }
    }

    HorizontalPager(
        state = pagerState,
        userScrollEnabled = pages.size > 1 && !isReaderSwipeLocked,
        beyondViewportPageCount = 1,
        key = { index ->
            when (val page = pages[index]) {
                LauncherPage.Home -> "home"
                is LauncherPage.Addon -> "addon_${page.addon.id.name}_${page.addon.side.name}"
            }
        },
        modifier = Modifier.fillMaxSize()
    ) { index ->
        when (val page = pages[index]) {
            LauncherPage.Home -> {
                HomeScreen(
                    uiState = uiState,
                    onLaunchApp = onLaunchApp,
                    onOpenClock = onOpenClock,
                    onOpenCalendar = onOpenCalendar,
                    onUpdateSearchQuery = onUpdateSearchQuery,
                    onAddLocalReminder = onAddLocalReminder,
                    onToggleLocalReminder = onToggleLocalReminder,
                    onDeleteLocalReminder = onDeleteLocalReminder,
                    onClearCompletedReminders = onClearCompletedReminders,
                    onPinAppToSlot = onPinAppToSlot,
                    onUnpinSlot = onUnpinSlot,
                    onClearAllPins = onClearAllPins,
                    onHideApp = onHideApp,
                    onUnhideApp = onUnhideApp,
                    onAppInfo = onAppInfo,
                    onUninstallApp = onUninstallApp,
                    onSelectTheme = onSelectTheme,
                    onSelectTopAppsMode = onSelectTopAppsMode,
                    onToggleCalendarSync = onToggleCalendarSync,
                    onRequestCalendarPermission = onRequestCalendarPermission,
                    onOpenUsageAccess = onOpenUsageAccess,
                    onOpenDefaultLauncher = onOpenDefaultLauncher,
                    onSetAddonPlacement = onSetAddonPlacement
                )
            }

            is LauncherPage.Addon -> {
                when (page.addon.id) {
                    AddonId.READER -> {
                        ReaderScreen(
                            loadState = uiState.readerLoadState,
                            readerPrefs = uiState.preferences.readerPreferences,
                            onPickBookFile = onPickBookFile,
                            onSelectRecentBook = onSelectRecentBook,
                            onRemoveRecentBook = onRemoveRecentBook,
                            onUpdateBookPosition = onUpdateBookPosition,
                            onSetFontSize = onSetReaderFontSize,
                            onTogglePdfInvert = onTogglePdfInvert,
                            onPagerSwipeLockChanged = { locked -> isReaderSwipeLocked = locked }
                        )
                    }
                }
            }
        }
    }
}
