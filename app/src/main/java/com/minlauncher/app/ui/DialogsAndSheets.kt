package com.minlauncher.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minlauncher.app.data.AppSearch
import com.minlauncher.app.data.ReminderMerger
import com.minlauncher.app.data.TopAppsResolver
import com.minlauncher.app.model.AddonCatalog
import com.minlauncher.app.model.AddonId
import com.minlauncher.app.model.AppEntry
import com.minlauncher.app.model.SwipeSide
import com.minlauncher.app.model.ThemeMode
import com.minlauncher.app.model.TopAppsMode
import com.minlauncher.app.model.TopSlot
import com.minlauncher.app.ui.theme.LocalMinPalette

@Composable
fun AddReminderDialog(
    onDismiss: () -> Unit,
    onSave: (title: String, timeMinutes: Int?) -> Unit
) {
    val palette = LocalMinPalette.current
    var title by remember { mutableStateOf("") }
    var timeText by remember { mutableStateOf("") }
    var timeError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        titleContentColor = palette.primaryText,
        textContentColor = palette.primaryText,
        title = { Text("Add reminder for today", fontSize = 18.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Reminder") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = timeText,
                    onValueChange = {
                        timeText = it
                        timeError = false
                    },
                    label = { Text("Time (optional, HH:MM)") },
                    placeholder = { Text("e.g. 14:30") },
                    isError = timeError,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (timeError) {
                    Text(
                        text = "Use 24h format HH:MM (00:00 - 23:59)",
                        color = palette.secondaryText,
                        fontSize = 12.sp
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmedTitle = title.trim()
                    if (trimmedTitle.isEmpty()) return@TextButton
                    val trimmedTime = timeText.trim()
                    val parsedMinutes = if (trimmedTime.isEmpty()) {
                        null
                    } else {
                        ReminderMerger.parseTimeInput(trimmedTime) ?: run {
                            timeError = true
                            return@TextButton
                        }
                    }
                    onSave(trimmedTitle, parsedMinutes)
                }
            ) {
                Text("Save", color = palette.primaryText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = palette.mutedText)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppPickerSheet(
    slotIndex: Int,
    apps: List<AppEntry>,
    onDismiss: () -> Unit,
    onSelectApp: (AppEntry) -> Unit
) {
    val palette = LocalMinPalette.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(apps, query) {
        AppSearch.filterAndRank(apps, emptySet(), query)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        contentColor = palette.primaryText
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "Pick app for slot ${slotIndex + 1}",
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = palette.primaryText
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search apps...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
            ) {
                items(filtered, key = { it.componentKey }) { app ->
                    Text(
                        text = app.label,
                        color = palette.primaryText,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectApp(app) }
                            .padding(vertical = 12.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SlotActionsSheet(
    slot: TopSlot,
    onDismiss: () -> Unit,
    onReplace: () -> Unit,
    onUnpin: () -> Unit,
    onAppInfo: (AppEntry) -> Unit
) {
    val palette = LocalMinPalette.current
    val app = slot.app

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        contentColor = palette.primaryText
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = app?.label ?: "Slot ${slot.index + 1}",
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = palette.primaryText
            )
            Spacer(modifier = Modifier.height(12.dp))
            SheetActionRow("Select / Replace app") { onReplace() }
            if (slot.isPinned) {
                SheetActionRow("Unpin (use auto most-used)") { onUnpin() }
            }
            if (app != null) {
                SheetActionRow("App info") { onAppInfo(app) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppActionsSheet(
    app: AppEntry,
    onDismiss: () -> Unit,
    onPinToSlot: (Int) -> Unit,
    onHide: () -> Unit,
    onAppInfo: () -> Unit,
    onUninstall: () -> Unit
) {
    val palette = LocalMinPalette.current
    var pickingSlot by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        contentColor = palette.primaryText
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = app.label,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = palette.primaryText
            )
            Spacer(modifier = Modifier.height(12.dp))
            if (!pickingSlot) {
                SheetActionRow("Pin to Top 8") { pickingSlot = true }
                SheetActionRow("Hide from app list") { onHide() }
                SheetActionRow("App info") { onAppInfo() }
                SheetActionRow("Uninstall") { onUninstall() }
            } else {
                Text(
                    text = "Choose slot (1-8)",
                    fontSize = 13.sp,
                    color = palette.secondaryText,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (idx in 0 until TopAppsResolver.SLOT_COUNT) {
                        TextButton(
                            onClick = { onPinToSlot(idx) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("${idx + 1}", color = palette.primaryText)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    uiState: LauncherUiState,
    onDismiss: () -> Unit,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectTopAppsMode: (TopAppsMode) -> Unit,
    onClearPins: () -> Unit,
    onToggleCalendarSync: (Boolean) -> Unit,
    onRequestCalendarPermission: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    onOpenDefaultLauncher: () -> Unit,
    onUnhideApp: (String) -> Unit,
    onSetAddonPlacement: (AddonId, SwipeSide?) -> Unit
) {
    val palette = LocalMinPalette.current
    val prefs = uiState.preferences

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        contentColor = palette.primaryText
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    text = "Settings",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.primaryText
                )
            }

            item {
                SectionHeading("Theme")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemeOptionButton("OLED Dark", prefs.themeMode == ThemeMode.DARK_OLED) {
                        onSelectTheme(ThemeMode.DARK_OLED)
                    }
                    ThemeOptionButton("E-ink Light", prefs.themeMode == ThemeMode.LIGHT_EINK) {
                        onSelectTheme(ThemeMode.LIGHT_EINK)
                    }
                    ThemeOptionButton("System", prefs.themeMode == ThemeMode.SYSTEM) {
                        onSelectTheme(ThemeMode.SYSTEM)
                    }
                }
            }

            item {
                HorizontalDivider(color = palette.divider)
                Spacer(modifier = Modifier.height(8.dp))
                SectionHeading("8 Most Used Apps")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemeOptionButton("Hybrid", prefs.topAppsMode == TopAppsMode.HYBRID) {
                        onSelectTopAppsMode(TopAppsMode.HYBRID)
                    }
                    ThemeOptionButton("Manual only", prefs.topAppsMode == TopAppsMode.MANUAL_ONLY) {
                        onSelectTopAppsMode(TopAppsMode.MANUAL_ONLY)
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (uiState.hasUsageAccess) {
                            "Usage Access: Granted"
                        } else {
                            "Usage Access: Not granted"
                        },
                        fontSize = 13.sp,
                        color = palette.secondaryText
                    )
                    TextButton(onClick = onOpenUsageAccess) {
                        Text(
                            text = if (uiState.hasUsageAccess) "Manage" else "Grant",
                            color = palette.primaryText
                        )
                    }
                }
                if (prefs.pinnedSlots.isNotEmpty()) {
                    TextButton(onClick = onClearPins) {
                        Text("Clear all pinned slots", color = palette.secondaryText)
                    }
                }
            }

            item {
                HorizontalDivider(color = palette.divider)
                Spacer(modifier = Modifier.height(8.dp))
                SectionHeading("Today's Reminders")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Show Android Calendar events", fontSize = 14.sp, color = palette.primaryText)
                        Text(
                            text = if (uiState.hasCalendarPermission) {
                                "Calendar permission granted"
                            } else {
                                "Requires calendar permission"
                            },
                            fontSize = 12.sp,
                            color = palette.mutedText
                        )
                    }
                    Switch(
                        checked = prefs.calendarSyncEnabled && uiState.hasCalendarPermission,
                        onCheckedChange = { checked ->
                            if (checked && !uiState.hasCalendarPermission) {
                                onRequestCalendarPermission()
                            } else {
                                onToggleCalendarSync(checked)
                            }
                        }
                    )
                }
            }

            if (uiState.hiddenAppEntries.isNotEmpty()) {
                item {
                    HorizontalDivider(color = palette.divider)
                    Spacer(modifier = Modifier.height(8.dp))
                    SectionHeading("Hidden Apps")
                }
                items(uiState.hiddenAppEntries, key = { it.componentKey }) { hiddenApp ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = hiddenApp.label,
                            color = palette.secondaryText,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { onUnhideApp(hiddenApp.componentKey) }) {
                            Text("Unhide", color = palette.primaryText)
                        }
                    }
                }
            }

            item {
                HorizontalDivider(color = palette.divider)
                Spacer(modifier = Modifier.height(8.dp))
                SectionHeading("Add-ons (Swipe Pages)")
                AddonCatalog.all.forEach { descriptor ->
                    val currentSide = prefs.installedAddons.firstOrNull { it.id == descriptor.id }?.side
                    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                        Text(descriptor.title, fontSize = 14.sp, color = palette.primaryText)
                        Text(
                            text = when (currentSide) {
                                SwipeSide.LEFT -> "Active · Swipe left from Home"
                                SwipeSide.RIGHT -> "Active · Swipe right from Home"
                                null -> descriptor.description
                            },
                            fontSize = 12.sp,
                            color = palette.mutedText
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ThemeOptionButton("Off", currentSide == null) {
                                onSetAddonPlacement(descriptor.id, null)
                            }
                            ThemeOptionButton("Left", currentSide == SwipeSide.LEFT) {
                                onSetAddonPlacement(descriptor.id, SwipeSide.LEFT)
                            }
                            ThemeOptionButton("Right", currentSide == SwipeSide.RIGHT) {
                                onSetAddonPlacement(descriptor.id, SwipeSide.RIGHT)
                            }
                        }
                    }
                }
            }

            item {
                HorizontalDivider(color = palette.divider)
                Spacer(modifier = Modifier.height(8.dp))
                SheetActionRow("Set as default Home launcher") {
                    onOpenDefaultLauncher()
                }
            }
        }
    }
}

@Composable
private fun SectionHeading(text: String) {
    val palette = LocalMinPalette.current
    Text(
        text = text.uppercase(),
        fontSize = 11.sp,
        letterSpacing = 1.2.sp,
        color = palette.mutedText,
        modifier = Modifier.padding(bottom = 6.dp)
    )
}

@Composable
private fun SheetActionRow(label: String, onClick: () -> Unit) {
    val palette = LocalMinPalette.current
    Text(
        text = label,
        fontSize = 15.sp,
        color = palette.primaryText,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp)
    )
}

@Composable
private fun ThemeOptionButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalMinPalette.current
    TextButton(onClick = onClick) {
        Text(
            text = if (selected) "[$label]" else label,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) palette.primaryText else palette.mutedText,
            fontSize = 13.sp
        )
    }
}
