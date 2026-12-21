package com.minlauncher.app

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.minlauncher.app.model.ThemeMode
import com.minlauncher.app.ui.LauncherPagerScreen
import com.minlauncher.app.ui.LauncherViewModel
import com.minlauncher.app.ui.theme.MinLauncherTheme

class MainActivity : ComponentActivity() {

    private val viewModel: LauncherViewModel by viewModels()
    private val returnHomeTick = mutableIntStateOf(0)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) {
            returnHomeTick.intValue += 1
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Pressing Back on a home launcher should only clear search, never exit the home screen.
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (viewModel.uiState.value.searchQuery.isNotEmpty()) {
                        viewModel.updateSearchQuery("")
                    }
                }
            }
        )

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val lifecycleOwner = LocalLifecycleOwner.current

            val calendarPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { granted ->
                viewModel.refreshSystemSignals()
                if (granted) {
                    viewModel.setCalendarSyncEnabled(true)
                }
            }

            val openBookLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    viewModel.openPickedBook(uri)
                }
            }

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_RESUME -> viewModel.refreshSystemSignals()
                        Lifecycle.Event.ON_STOP -> viewModel.trimReaderMemory()
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            val isDark = when (uiState.preferences.themeMode) {
                ThemeMode.DARK_OLED -> true
                ThemeMode.LIGHT_EINK -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            LaunchedEffect(isDark) {
                val barStyle = if (isDark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }

            MinLauncherTheme(themeMode = uiState.preferences.themeMode) {
                LauncherPagerScreen(
                    uiState = uiState,
                    returnHomeTick = returnHomeTick.intValue,
                    onLaunchApp = viewModel::launchApp,
                    onOpenClock = viewModel::openClockApp,
                    onOpenCalendar = viewModel::openCalendarApp,
                    onUpdateSearchQuery = viewModel::updateSearchQuery,
                    onAddLocalReminder = viewModel::addLocalReminder,
                    onToggleLocalReminder = viewModel::toggleLocalReminder,
                    onDeleteLocalReminder = viewModel::deleteLocalReminder,
                    onClearCompletedReminders = viewModel::clearCompletedLocalReminders,
                    onPinAppToSlot = viewModel::pinAppToSlot,
                    onUnpinSlot = viewModel::unpinSlot,
                    onClearAllPins = viewModel::clearAllPins,
                    onHideApp = viewModel::hideApp,
                    onUnhideApp = viewModel::unhideApp,
                    onAppInfo = viewModel::openAppInfo,
                    onUninstallApp = viewModel::requestUninstall,
                    onSelectTheme = viewModel::setThemeMode,
                    onSelectTopAppsMode = viewModel::setTopAppsMode,
                    onToggleCalendarSync = viewModel::setCalendarSyncEnabled,
                    onRequestCalendarPermission = {
                        calendarPermissionLauncher.launch(Manifest.permission.READ_CALENDAR)
                    },
                    onOpenUsageAccess = viewModel::openUsageAccessSettings,
                    onOpenDefaultLauncher = viewModel::openDefaultLauncherSettings,
                    onSetAddonPlacement = viewModel::setAddonPlacement,
                    onPickBookFile = {
                        openBookLauncher.launch(arrayOf("application/pdf", "application/epub+zip"))
                    },
                    onSelectRecentBook = viewModel::selectRecentBook,
                    onRemoveRecentBook = viewModel::removeRecentBook,
                    onUpdateBookPosition = viewModel::updateBookPosition,
                    onSetReaderFontSize = viewModel::setReaderFontSize,
                    onTogglePdfInvert = viewModel::setPdfInvertInDark,
                    onTrimReaderMemory = viewModel::trimReaderMemory
                )
            }
        }
    }
}
