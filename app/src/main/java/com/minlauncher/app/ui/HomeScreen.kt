package com.minlauncher.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minlauncher.app.data.ReminderMerger
import com.minlauncher.app.model.AddonId
import com.minlauncher.app.model.AppEntry
import com.minlauncher.app.model.ReminderItem
import com.minlauncher.app.model.ReminderSource
import com.minlauncher.app.model.SwipeSide
import com.minlauncher.app.model.TopAppsMode
import com.minlauncher.app.model.TopSlot
import com.minlauncher.app.ui.theme.LocalMinPalette
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(
    uiState: LauncherUiState,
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
    onSelectTheme: (com.minlauncher.app.model.ThemeMode) -> Unit,
    onSelectTopAppsMode: (TopAppsMode) -> Unit,
    onToggleCalendarSync: (Boolean) -> Unit,
    onRequestCalendarPermission: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    onOpenDefaultLauncher: () -> Unit,
    onSetAddonPlacement: (AddonId, SwipeSide?) -> Unit
) {
    val palette = LocalMinPalette.current

    var showAddReminder by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var pickerSlotIndex by remember { mutableStateOf<Int?>(null) }
    var inspectedSlot by remember { mutableStateOf<TopSlot?>(null) }
    var inspectedApp by remember { mutableStateOf<AppEntry?>(null) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = palette.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            ClockSection(
                uiState = uiState,
                onOpenClock = onOpenClock,
                onOpenCalendar = onOpenCalendar,
                onOpenSettings = { showSettings = true }
            )

            Spacer(modifier = Modifier.height(14.dp))

            RemindersSection(
                reminders = uiState.todayReminders,
                is24Hour = uiState.is24Hour,
                onAddClick = { showAddReminder = true },
                onClearCompleted = onClearCompletedReminders,
                onToggleReminder = onToggleLocalReminder,
                onDeleteReminder = onDeleteLocalReminder
            )

            Spacer(modifier = Modifier.height(14.dp))

            TopEightSection(
                slots = uiState.topSlots,
                mode = uiState.preferences.topAppsMode,
                onSlotTap = { slot ->
                    val app = slot.app
                    if (app != null) {
                        onLaunchApp(app)
                    } else {
                        pickerSlotIndex = slot.index
                    }
                },
                onSlotLongPress = { slot ->
                    if (slot.app != null) {
                        inspectedSlot = slot
                    } else {
                        pickerSlotIndex = slot.index
                    }
                }
            )

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(thickness = 1.dp, color = palette.divider)
            Spacer(modifier = Modifier.height(8.dp))

            AppDrawerSection(
                apps = uiState.filteredApps,
                searchQuery = uiState.searchQuery,
                onUpdateQuery = onUpdateSearchQuery,
                onLaunchApp = onLaunchApp,
                onLongPressApp = { inspectedApp = it },
                modifier = Modifier.weight(1f)
            )
        }
    }

    if (showAddReminder) {
        AddReminderDialog(
            onDismiss = { showAddReminder = false },
            onSave = { title, minutes ->
                onAddLocalReminder(title, minutes)
                showAddReminder = false
            }
        )
    }

    pickerSlotIndex?.let { slotIdx ->
        AppPickerSheet(
            slotIndex = slotIdx,
            apps = uiState.allVisibleApps,
            onDismiss = { pickerSlotIndex = null },
            onSelectApp = { app ->
                onPinAppToSlot(slotIdx, app.componentKey)
                pickerSlotIndex = null
            }
        )
    }

    inspectedSlot?.let { slot ->
        SlotActionsSheet(
            slot = slot,
            onDismiss = { inspectedSlot = null },
            onReplace = {
                inspectedSlot = null
                pickerSlotIndex = slot.index
            },
            onUnpin = {
                onUnpinSlot(slot.index)
                inspectedSlot = null
            },
            onAppInfo = { app ->
                onAppInfo(app.packageName)
                inspectedSlot = null
            }
        )
    }

    inspectedApp?.let { app ->
        AppActionsSheet(
            app = app,
            onDismiss = { inspectedApp = null },
            onPinToSlot = { slotIdx ->
                onPinAppToSlot(slotIdx, app.componentKey)
                inspectedApp = null
            },
            onHide = {
                onHideApp(app.componentKey)
                inspectedApp = null
            },
            onAppInfo = {
                onAppInfo(app.packageName)
                inspectedApp = null
            },
            onUninstall = {
                onUninstallApp(app.packageName)
                inspectedApp = null
            }
        )
    }

    if (showSettings) {
        SettingsSheet(
            uiState = uiState,
            onDismiss = { showSettings = false },
            onSelectTheme = onSelectTheme,
            onSelectTopAppsMode = onSelectTopAppsMode,
            onClearPins = onClearAllPins,
            onToggleCalendarSync = onToggleCalendarSync,
            onRequestCalendarPermission = onRequestCalendarPermission,
            onOpenUsageAccess = onOpenUsageAccess,
            onOpenDefaultLauncher = onOpenDefaultLauncher,
            onUnhideApp = onUnhideApp,
            onSetAddonPlacement = onSetAddonPlacement
        )
    }
}

@Composable
private fun ClockSection(
    uiState: LauncherUiState,
    onOpenClock: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val palette = LocalMinPalette.current
    val timePattern = if (uiState.is24Hour) "HH:mm" else "h:mm a"
    val timeFormatter = remember(timePattern) { DateTimeFormatter.ofPattern(timePattern, Locale.getDefault()) }
    val dateFormatter = remember { DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Column {
            Text(
                text = uiState.now.format(timeFormatter),
                style = MaterialTheme.typography.displayLarge,
                color = palette.primaryText,
                modifier = Modifier.clickable(onClick = onOpenClock)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = uiState.now.format(dateFormatter),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.secondaryText,
                modifier = Modifier.clickable(onClick = onOpenCalendar)
            )
        }

        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.size(36.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Settings,
                contentDescription = "Settings",
                tint = palette.mutedText,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun RemindersSection(
    reminders: List<ReminderItem>,
    is24Hour: Boolean,
    onAddClick: () -> Unit,
    onClearCompleted: () -> Unit,
    onToggleReminder: (String) -> Unit,
    onDeleteReminder: (String) -> Unit
) {
    val palette = LocalMinPalette.current
    val hasCompletedLocal = remember(reminders) {
        reminders.any { it.source == ReminderSource.LOCAL && it.isCompleted }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "TODAY",
                style = MaterialTheme.typography.labelSmall,
                color = palette.mutedText
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (hasCompletedLocal) {
                    Text(
                        text = "Clear",
                        fontSize = 12.sp,
                        color = palette.mutedText,
                        modifier = Modifier.clickable(onClick = onClearCompleted)
                    )
                }
                Text(
                    text = "+ Add",
                    fontSize = 12.sp,
                    color = palette.secondaryText,
                    modifier = Modifier.clickable(onClick = onAddClick)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (reminders.isEmpty()) {
            Text(
                text = "No reminders for today",
                fontSize = 13.sp,
                color = palette.mutedText,
                modifier = Modifier.padding(vertical = 2.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 132.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(reminders, key = { it.id }) { item ->
                    ReminderRow(
                        item = item,
                        is24Hour = is24Hour,
                        onToggle = { onToggleReminder(item.id) },
                        onDelete = { onDeleteReminder(item.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ReminderRow(
    item: ReminderItem,
    is24Hour: Boolean,
    onToggle: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalMinPalette.current
    val isLocal = item.source == ReminderSource.LOCAL
    val timeLabel = when {
        item.isAllDay -> "ALL DAY"
        item.timeMinutes != null -> ReminderMerger.formatMinutes(item.timeMinutes, is24Hour)
        else -> null
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .let { mod -> if (isLocal) mod.clickable(onClick = onToggle) else mod }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = when {
                !isLocal -> "•"
                item.isCompleted -> "[x]"
                else -> "[ ]"
            },
            fontSize = 12.sp,
            color = if (item.isCompleted) palette.mutedText else palette.secondaryText,
            modifier = Modifier.width(24.dp)
        )

        if (timeLabel != null) {
            Text(
                text = timeLabel,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 12.sp,
                color = palette.mutedText,
                modifier = Modifier.padding(end = 8.dp)
            )
        }

        Text(
            text = item.title,
            fontSize = 14.sp,
            color = if (item.isCompleted) palette.mutedText else palette.primaryText,
            textDecoration = if (item.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        if (isLocal) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Delete reminder",
                tint = palette.mutedText,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(16.dp)
                    .clickable(onClick = onDelete)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TopEightSection(
    slots: List<TopSlot>,
    mode: TopAppsMode,
    onSlotTap: (TopSlot) -> Unit,
    onSlotLongPress: (TopSlot) -> Unit
) {
    val palette = LocalMinPalette.current
    val rows = remember(slots) { slots.chunked(2) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = if (mode == TopAppsMode.HYBRID) "MOST USED" else "FAVORITES",
            style = MaterialTheme.typography.labelSmall,
            color = palette.mutedText
        )
        Spacer(modifier = Modifier.height(6.dp))

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            rows.forEach { rowSlots ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    rowSlots.forEach { slot ->
                        val app = slot.app
                        val displayLabel = when {
                            app == null -> "+ Pick"
                            slot.isPinned && mode == TopAppsMode.HYBRID -> "· ${app.label}"
                            else -> app.label
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 34.dp)
                                .combinedClickable(
                                    onClick = { onSlotTap(slot) },
                                    onLongClick = { onSlotLongPress(slot) }
                                ),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = displayLabel,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Normal,
                                color = if (app == null) palette.mutedText else palette.primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (rowSlots.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppDrawerSection(
    apps: List<AppEntry>,
    searchQuery: String,
    onUpdateQuery: (String) -> Unit,
    onLaunchApp: (AppEntry) -> Unit,
    onLongPressApp: (AppEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMinPalette.current
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(searchQuery) {
        if (apps.isNotEmpty()) {
            listState.scrollToItem(0)
        }
    }

    val alphabetIndex = remember(apps) {
        val map = linkedMapOf<Char, Int>()
        apps.forEachIndexed { index, app ->
            val first = app.label.firstOrNull()?.uppercaseChar() ?: '#'
            val key = if (first in 'A'..'Z') first else '#'
            if (key !in map) {
                map[key] = index
            }
        }
        map.entries.toList()
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = "Search apps...",
                        fontSize = 14.sp,
                        color = palette.mutedText
                    )
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = onUpdateQuery,
                    singleLine = true,
                    textStyle = TextStyle(
                        color = palette.primaryText,
                        fontSize = 14.sp
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(
                        onGo = { apps.firstOrNull()?.let(onLaunchApp) }
                    ),
                    cursorBrush = SolidColor(palette.primaryText),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (searchQuery.isNotEmpty()) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear filter",
                    tint = palette.mutedText,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable { onUpdateQuery("") }
                )
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (apps.isEmpty()) {
                Text(
                    text = "No matching apps",
                    fontSize = 14.sp,
                    color = palette.mutedText,
                    modifier = Modifier.padding(top = 12.dp)
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(end = 24.dp)
                ) {
                    items(apps, key = { it.componentKey }) { app ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 42.dp)
                                .combinedClickable(
                                    onClick = { onLaunchApp(app) },
                                    onLongClick = { onLongPressApp(app) }
                                ),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = app.label,
                                fontSize = 16.sp,
                                color = palette.primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (searchQuery.isBlank() && alphabetIndex.size > 3) {
                    AlphabetRail(
                        entries = alphabetIndex,
                        onJumpTo = { targetIndex ->
                            coroutineScope.launch {
                                listState.scrollToItem(targetIndex)
                            }
                        },
                        modifier = Modifier.align(Alignment.CenterEnd)
                    )
                }
            }
        }
    }
}

@Composable
private fun AlphabetRail(
    entries: List<Map.Entry<Char, Int>>,
    onJumpTo: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMinPalette.current
    var railHeightPx by remember { mutableIntStateOf(1) }

    fun jumpForY(y: Float) {
        if (entries.isEmpty() || railHeightPx <= 0) return
        val fraction = (y / railHeightPx.toFloat()).coerceIn(0f, 0.999f)
        val idx = (fraction * entries.size).toInt().coerceIn(0, entries.lastIndex)
        onJumpTo(entries[idx].value)
    }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(20.dp)
            .onSizeChanged { railHeightPx = it.height.coerceAtLeast(1) }
            .pointerInput(entries) {
                detectTapGestures { offset -> jumpForY(offset.y) }
            }
            .pointerInput(entries) {
                detectVerticalDragGestures { change, _ ->
                    change.consume()
                    jumpForY(change.position.y)
                }
            },
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        entries.forEach { (letter, _) ->
            Text(
                text = letter.toString(),
                fontSize = 10.sp,
                color = palette.mutedText
            )
        }
    }
}
