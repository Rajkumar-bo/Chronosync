package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.alarm.RingingAlertState
import com.example.data.ActiveTimerRun
import com.example.data.AlarmItem
import com.example.data.AppPreferences
import com.example.data.BuiltInTags
import com.example.data.CustomTag
import com.example.data.ScheduleItem
import com.example.data.TimerItem
import com.example.data.UiState
import com.example.data.formatDurationCompact
import com.example.data.formatDurationSeconds
import com.example.data.formatTime12h
import com.example.data.todayDateKey
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalSectionColors
import com.example.ui.theme.NamedColorPalette
import com.example.viewmodel.ScheduledMultiTimerPlanner
import androidx.compose.ui.text.style.TextOverflow

@Composable
fun ClockScreen(
    selectedSubTab: Int,
    onSelectSubTab: (Int) -> Unit,
    alarmsState: UiState<List<AlarmItem>>,
    timersState: UiState<List<TimerItem>>,
    schedulesState: UiState<List<ScheduleItem>>,
    customTagsState: UiState<List<CustomTag>>,
    selectedTimerTagId: String?,
    onSelectTimerTag: (String?) -> Unit,
    activeTimers: List<ActiveTimerRun>,
    autoStartTagId: String?,
    isolateOtherTags: Boolean,
    autoStartMinStartSeconds: Long?,
    nowSecondsOfDay: Long,
    ringingAlert: RingingAlertState?,
    preferences: AppPreferences,
    notificationsGranted: Boolean,
    canScheduleExactAlarms: Boolean,
    onRequestNotifications: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onAddManualAlarm: (label: String, timeMinutes: Long, repeatDaily: Boolean) -> Unit,
    onSetAlarmFromSchedule: (ScheduleItem) -> Unit,
    onAutoSetAlarmsFromSchedule: () -> Unit,
    onToggleAlarmEnabled: (AlarmItem) -> Unit,
    onDeleteAlarm: (AlarmItem) -> Unit,
    onDeleteAllAlarms: () -> Unit,
    onUpdateAutoAlarmPrefs: (enabled: Boolean?, leadMinutes: Long?) -> Unit,
    onAddManualTimer: (label: String, durationSeconds: Long, selectedForBatch: Boolean, groupName: String) -> Unit,
    onAutoSetTimersFromSchedule: () -> Unit,
    onToggleTimerBatchSelection: (TimerItem) -> Unit,
    onStartSingleTimer: (TimerItem) -> Unit,
    onLaunchSelectedTimersOneClick: () -> Unit,
    onLaunchAllTimersOneClick: () -> Unit,
    onDeleteTimer: (TimerItem) -> Unit,
    onToggleActiveTimerPause: (String) -> Unit,
    onAddMinuteToActiveTimer: (String) -> Unit,
    onResetActiveTimer: (String) -> Unit,
    onDismissActiveTimer: (String) -> Unit,
    onStopRinging: () -> Unit,
    onTestTimerRing: () -> Unit,
    onSetAutoStartForTag: (tagId: String?, enabled: Boolean) -> Unit,
    onToggleIsolateOtherTags: (Boolean) -> Unit,
    onTurnOffOtherTagsScheduledTimers: () -> Unit,
    onToggleEarlyAlert: (Boolean) -> Unit,
    onTestEarlyAlert: () -> Unit,
    darkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit
) {
    val sectionColors = LocalSectionColors.current
    val haptics = rememberChronoHaptics()
    val customTags = (customTagsState as? UiState.Success)?.data.orEmpty().filterNot { it.isExpired() }
    val selectedTimerAccent = when (selectedTimerTagId) {
        null -> sectionColors.timers
        BuiltInTags.COLLEGE -> sectionColors.college
        BuiltInTags.VACATION -> sectionColors.vacation
        BuiltInTags.CALL_LIST -> sectionColors.tags
        else -> customTags.firstOrNull { it.id == selectedTimerTagId }
            ?.let { NamedColorPalette.resolve(it.colorName).color }
            ?: sectionColors.timers
    }
    val activeAccent = if (selectedSubTab == 0) sectionColors.alarms else selectedTimerAccent
    val onActiveAccent = NamedColorPalette.onColorFor(activeAccent)

    var showAddAlarmDialog by remember { mutableStateOf(false) }
    var showPickScheduleAlarmDialog by remember { mutableStateOf(false) }
    var showAddTimerDialog by remember { mutableStateOf(false) }

    val schedules = (schedulesState as? UiState.Success)?.data.orEmpty()

    Column(modifier = Modifier.fillMaxSize()) {
        // Segmented Header Banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(activeAccent, activeAccent.copy(alpha = 0.72f))
                    )
                )
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (selectedSubTab == 0) "Alarms & Auto-Alarm" else "Timers & Multi-Timer",
                            style = MaterialTheme.typography.headlineMedium,
                            color = onActiveAccent
                        )
                        Text(
                            text = if (selectedSubTab == 0) "Schedule-linked alarms & exact alerts"
                            else "Auto-timers & 1-click simultaneous execution",
                            style = MaterialTheme.typography.bodySmall,
                            color = onActiveAccent.copy(alpha = 0.85f)
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = {
                                haptics.toggle(!darkTheme)
                                onToggleTheme(!darkTheme)
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = onActiveAccent.copy(alpha = 0.2f),
                            modifier = Modifier.testTag("clock_theme_toggle_button")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (darkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                                    contentDescription = if (darkTheme) "Switch to light theme" else "Switch to dark theme",
                                    tint = onActiveAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Surface(
                            onClick = {
                                if (selectedSubTab == 0) showAddAlarmDialog = true
                                else showAddTimerDialog = true
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = onActiveAccent.copy(alpha = 0.2f),
                            modifier = Modifier.testTag(if (selectedSubTab == 0) "add_alarm_button" else "add_timer_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "Add", tint = onActiveAccent, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (selectedSubTab == 0) "Alarm" else "Timer",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = onActiveAccent
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SubTabPill(
                        label = "Alarms",
                        icon = Icons.Filled.Alarm,
                        selected = selectedSubTab == 0,
                        onBannerColor = onActiveAccent,
                        accent = activeAccent,
                        testTagName = "subtab_alarms",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptics.tick()
                            onSelectSubTab(0)
                        }
                    )
                    SubTabPill(
                        label = "Multi-Timers (${activeTimers.size})",
                        icon = Icons.Filled.Timer,
                        selected = selectedSubTab == 1,
                        onBannerColor = onActiveAccent,
                        accent = activeAccent,
                        testTagName = "subtab_timers",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptics.tick()
                            onSelectSubTab(1)
                        }
                    )
                }
            }
        }

        // Permission banner if notifications or exact alarms need granting
        if (!notificationsGranted) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = activeAccent)
                        Spacer(Modifier.width(8.dp))
                        Text("Allow notifications for ringing alarms & timers", style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = onRequestNotifications) { Text("Allow") }
                }
            }
        }

        if (selectedSubTab == 0) {
            AlarmsTabContent(
                alarmsState = alarmsState,
                enabledScheduleCount = schedules.count { it.enabled },
                preferences = preferences,
                accentColor = sectionColors.alarms,
                canScheduleExactAlarms = canScheduleExactAlarms,
                onOpenExactAlarmSettings = onOpenExactAlarmSettings,
                onAutoSetAlarmsFromSchedule = onAutoSetAlarmsFromSchedule,
                onPickFromSchedule = { showPickScheduleAlarmDialog = true },
                onToggleAlarmEnabled = onToggleAlarmEnabled,
                onDeleteAlarm = onDeleteAlarm,
                onDeleteAllAlarms = onDeleteAllAlarms,
                onUpdateAutoAlarmPrefs = onUpdateAutoAlarmPrefs,
                onToggleEarlyAlert = onToggleEarlyAlert,
                onTestEarlyAlert = onTestEarlyAlert
            )
        } else {
            TimersTabContent(
                timersState = timersState,
                schedules = schedules,
                customTags = customTags,
                selectedTimerTagId = selectedTimerTagId,
                onSelectTimerTag = onSelectTimerTag,
                activeTimers = activeTimers,
                autoStartTagId = autoStartTagId,
                isolateOtherTags = isolateOtherTags,
                autoStartMinStartSeconds = autoStartMinStartSeconds,
                nowSecondsOfDay = nowSecondsOfDay,
                ringingAlert = ringingAlert,
                canScheduleExactAlarms = canScheduleExactAlarms,
                accentColor = selectedTimerAccent,
                onOpenExactAlarmSettings = onOpenExactAlarmSettings,
                onAutoSetTimersFromSchedule = onAutoSetTimersFromSchedule,
                onToggleTimerBatchSelection = onToggleTimerBatchSelection,
                onStartSingleTimer = onStartSingleTimer,
                onLaunchSelectedTimersOneClick = onLaunchSelectedTimersOneClick,
                onLaunchAllTimersOneClick = onLaunchAllTimersOneClick,
                onDeleteTimer = onDeleteTimer,
                onToggleActiveTimerPause = onToggleActiveTimerPause,
                onAddMinuteToActiveTimer = onAddMinuteToActiveTimer,
                onResetActiveTimer = onResetActiveTimer,
                onDismissActiveTimer = onDismissActiveTimer,
                onStopRinging = onStopRinging,
                onTestTimerRing = onTestTimerRing,
                onSetAutoStartForTag = onSetAutoStartForTag,
                onToggleIsolateOtherTags = onToggleIsolateOtherTags,
                onTurnOffOtherTagsScheduledTimers = onTurnOffOtherTagsScheduledTimers
            )
        }
    }

    if (showAddAlarmDialog) {
        AddAlarmDialog(
            accentColor = sectionColors.alarms,
            onDismiss = { showAddAlarmDialog = false },
            onSave = { label, minutes, repeat ->
                haptics.confirm()
                onAddManualAlarm(label, minutes, repeat)
                showAddAlarmDialog = false
            }
        )
    }

    if (showPickScheduleAlarmDialog) {
        AlertDialog(
            onDismissRequest = { showPickScheduleAlarmDialog = false },
            title = { Text("Set Alarm from Schedule") },
            text = {
                if (schedules.isEmpty()) {
                    Text("No schedule items found yet. Add items in the Schedules tab first.")
                } else {
                    LazyColumn(
                        modifier = Modifier.height(280.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(schedules, key = { it.id }) { item ->
                            Surface(
                                onClick = {
                                    haptics.confirm()
                                    onSetAlarmFromSchedule(item)
                                    showPickScheduleAlarmDialog = false
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.title, style = MaterialTheme.typography.titleSmall)
                                        Text(item.tagId.uppercase(), style = MaterialTheme.typography.labelSmall)
                                    }
                                    Text(
                                        text = formatTime12h(item.timeMinutes),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = sectionColors.alarms,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPickScheduleAlarmDialog = false }) { Text("Close") }
            }
        )
    }

    if (showAddTimerDialog) {
        val defaultGroup = selectedTimerTagId?.let { BuiltInTags.displayName(it, customTags) } ?: "Focus Stack"
        val tagOptions = listOf("College", "Vacation", "Call List") + customTags.map { it.name }
        AddTimerDialog(
            accentColor = selectedTimerAccent,
            defaultGroupName = defaultGroup,
            availableTagNames = tagOptions.distinct(),
            onDismiss = { showAddTimerDialog = false },
            onSave = { label, seconds, selectedForBatch, groupName ->
                haptics.confirm()
                onAddManualTimer(label, seconds, selectedForBatch, groupName)
                showAddTimerDialog = false
            }
        )
    }
}

@Composable
private fun SubTabPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onBannerColor: Color,
    accent: Color,
    testTagName: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) onBannerColor else onBannerColor.copy(alpha = 0.16f),
        modifier = modifier.testTag(testTagName)
    ) {
        Row(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accent else onBannerColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) accent else onBannerColor
            )
        }
    }
}

@Composable
private fun AlarmsTabContent(
    alarmsState: UiState<List<AlarmItem>>,
    enabledScheduleCount: Int,
    preferences: AppPreferences,
    accentColor: Color,
    canScheduleExactAlarms: Boolean,
    onOpenExactAlarmSettings: () -> Unit,
    onAutoSetAlarmsFromSchedule: () -> Unit,
    onPickFromSchedule: () -> Unit,
    onToggleAlarmEnabled: (AlarmItem) -> Unit,
    onDeleteAlarm: (AlarmItem) -> Unit,
    onDeleteAllAlarms: () -> Unit,
    onUpdateAutoAlarmPrefs: (enabled: Boolean?, leadMinutes: Long?) -> Unit,
    onToggleEarlyAlert: (Boolean) -> Unit,
    onTestEarlyAlert: () -> Unit
) {
    val alarms = (alarmsState as? UiState.Success)?.data.orEmpty()
    val haptics = rememberChronoHaptics()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Gentle 10-Min Early Alerts Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accentColor.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Snooze,
                                contentDescription = null,
                                tint = accentColor
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Gentle 10-Min Early Alerts",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Soft heads-up 10 min before each event with Snooze (5m) & Dismiss actions",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = preferences.earlyAlertEnabled,
                            onCheckedChange = {
                                haptics.toggle(it)
                                onToggleEarlyAlert(it)
                            },
                            modifier = Modifier.testTag("early_alert_switch"),
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = accentColor,
                                checkedThumbColor = NamedColorPalette.onColorFor(accentColor)
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (preferences.earlyAlertEnabled) {
                                "Active for $enabledScheduleCount enabled schedule event(s)"
                            } else {
                                "Paused — toggle on for 10-min heads-up"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (preferences.earlyAlertEnabled) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = {
                                haptics.confirm()
                                onTestEarlyAlert()
                            },
                            modifier = Modifier.testTag("test_early_alert_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.NotificationsActive,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Test Alert")
                        }
                    }
                }
            }
        }

        // Automatically Set Alarm Control Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.AutoMode, contentDescription = null, tint = accentColor)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("Automatically Set Alarms", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Auto-arm alarms from active schedules",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = preferences.autoAlarmEnabled,
                            onCheckedChange = {
                                haptics.toggle(it)
                                onUpdateAutoAlarmPrefs(it, null)
                            },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = accentColor,
                                checkedThumbColor = NamedColorPalette.onColorFor(accentColor)
                            )
                        )
                    }

                    Text(
                        text = "Lead time before schedule: ${preferences.autoAlarmLeadMinutes} min",
                        style = MaterialTheme.typography.labelMedium,
                        color = accentColor
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(0L, 5L, 10L, 15L, 30L).forEach { mins ->
                            FilterChip(
                                selected = preferences.autoAlarmLeadMinutes == mins,
                                onClick = {
                                    haptics.tick()
                                    onUpdateAutoAlarmPrefs(null, mins)
                                },
                                label = { Text("${mins}m") }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                haptics.confirm()
                                onAutoSetAlarmsFromSchedule()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("auto_set_alarms_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                        ) {
                            Text(
                                "Auto-Sync All",
                                color = NamedColorPalette.onColorFor(accentColor)
                            )
                        }
                        OutlinedButton(
                            onClick = onPickFromSchedule,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pick_schedule_alarm_button")
                        ) {
                            Text("From Schedule")
                        }
                    }

                    if (!canScheduleExactAlarms) {
                        TextButton(onClick = onOpenExactAlarmSettings) {
                            Text("Grant Exact Alarm Permission for precise timing", color = accentColor)
                        }
                    }
                }
            }
        }

        // Alarms Header + Clear All
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Armed & Saved Alarms (${alarms.size})", style = MaterialTheme.typography.titleMedium)
                if (alarms.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            haptics.heavyAction()
                            onDeleteAllAlarms()
                        }
                    ) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear All", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        when (alarmsState) {
            is UiState.Loading -> {
                item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = accentColor)
                    }
                }
            }

            is UiState.Error -> {
                item { Text(alarmsState.message, color = MaterialTheme.colorScheme.error) }
            }

            is UiState.Success -> {
                if (alarms.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Text(
                                text = "No alarms set yet. Tap \"Auto-Sync All\" to generate alarms from your schedules, or tap \"+ Alarm\".",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                    }
                } else {
                    items(alarms, key = { it.id }) { alarm ->
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = formatTime12h(alarm.timeMinutes),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = if (alarm.enabled) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(alarm.label, style = MaterialTheme.typography.titleSmall)
                                    val badge = buildString {
                                        if (alarm.fromSchedule) append("From Schedule") else append("Manual")
                                        if (alarm.repeatDaily) append(" • Daily")
                                    }
                                    Text(
                                        text = badge,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Switch(
                                        checked = alarm.enabled,
                                        onCheckedChange = {
                                            haptics.toggle(!alarm.enabled)
                                            onToggleAlarmEnabled(alarm)
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedTrackColor = accentColor,
                                            checkedThumbColor = NamedColorPalette.onColorFor(accentColor)
                                        )
                                    )
                                    IconButton(
                                        onClick = {
                                            haptics.heavyAction()
                                            onDeleteAlarm(alarm)
                                        }
                                    ) {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = "Delete alarm",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimersTabContent(
    timersState: UiState<List<TimerItem>>,
    schedules: List<ScheduleItem>,
    customTags: List<CustomTag>,
    selectedTimerTagId: String?,
    onSelectTimerTag: (String?) -> Unit,
    activeTimers: List<ActiveTimerRun>,
    autoStartTagId: String?,
    isolateOtherTags: Boolean,
    autoStartMinStartSeconds: Long?,
    nowSecondsOfDay: Long,
    ringingAlert: RingingAlertState?,
    canScheduleExactAlarms: Boolean,
    accentColor: Color,
    onOpenExactAlarmSettings: () -> Unit,
    onAutoSetTimersFromSchedule: () -> Unit,
    onToggleTimerBatchSelection: (TimerItem) -> Unit,
    onStartSingleTimer: (TimerItem) -> Unit,
    onLaunchSelectedTimersOneClick: () -> Unit,
    onLaunchAllTimersOneClick: () -> Unit,
    onDeleteTimer: (TimerItem) -> Unit,
    onToggleActiveTimerPause: (String) -> Unit,
    onAddMinuteToActiveTimer: (String) -> Unit,
    onResetActiveTimer: (String) -> Unit,
    onDismissActiveTimer: (String) -> Unit,
    onStopRinging: () -> Unit,
    onTestTimerRing: () -> Unit,
    onSetAutoStartForTag: (tagId: String?, enabled: Boolean) -> Unit,
    onToggleIsolateOtherTags: (Boolean) -> Unit,
    onTurnOffOtherTagsScheduledTimers: () -> Unit
) {
    val sectionColors = LocalSectionColors.current
    val timers = (timersState as? UiState.Success)?.data.orEmpty()
    val sortedTimers = remember(timers, schedules, customTags, selectedTimerTagId) {
        ScheduledMultiTimerPlanner.filterTimersByTag(
            timers = timers,
            schedules = schedules,
            customTags = customTags,
            tagFilter = selectedTimerTagId
        )
    }
    val todayKey = remember(nowSecondsOfDay / 60L) { todayDateKey() }
    val isAutoStartActiveForSelectedTag = remember(autoStartTagId, selectedTimerTagId, customTags) {
        !selectedTimerTagId.isNullOrBlank() &&
            !autoStartTagId.isNullOrBlank() &&
            ScheduledMultiTimerPlanner.matchesTag(autoStartTagId, selectedTimerTagId, customTags)
    }
    val activeAutoTagName = remember(autoStartTagId, customTags) {
        autoStartTagId?.takeIf { it.isNotBlank() }?.let { BuiltInTags.displayName(it, customTags) }
    }
    val scheduledTimeline = remember(timers, schedules, customTags, todayKey, selectedTimerTagId) {
        ScheduledMultiTimerPlanner.buildScheduledTimeline(
            timers = timers,
            schedules = schedules,
            includeUnlinkedSchedules = true,
            nowEpochMillis = System.currentTimeMillis(),
            todayKey = todayKey,
            tagFilter = selectedTimerTagId,
            customTags = customTags
        )
    }
    val timelinePartition = remember(
        scheduledTimeline,
        activeTimers,
        nowSecondsOfDay / 15L,
        isAutoStartActiveForSelectedTag,
        autoStartMinStartSeconds
    ) {
        ScheduledMultiTimerPlanner.partitionTimelineForDisplay(
            timeline = scheduledTimeline,
            activeTimers = activeTimers,
            nowSecondsOfDay = nowSecondsOfDay,
            minStartSecondsOfDay = if (isAutoStartActiveForSelectedTag) autoStartMinStartSeconds else null
        )
    }
    val displayedActiveTimers = remember(activeTimers, selectedTimerTagId, customTags) {
        if (selectedTimerTagId.isNullOrBlank()) {
            activeTimers
        } else {
            // Strictly show ONLY active/waiting timers for the selected tag (never mix other tags in)
            activeTimers.filter { run ->
                run.tagId.isNotBlank() &&
                    ScheduledMultiTimerPlanner.matchesTag(run.tagId, selectedTimerTagId, customTags)
            }
        }
    }
    val otherTagRunningTimers = remember(activeTimers, selectedTimerTagId, customTags) {
        if (selectedTimerTagId.isNullOrBlank()) {
            emptyList()
        } else {
            activeTimers.filter { run ->
                run.running && !run.finished &&
                    !ScheduledMultiTimerPlanner.matchesTag(run.tagId, selectedTimerTagId, customTags)
            }
        }
    }
    val selectedTagName = remember(selectedTimerTagId, customTags) {
        selectedTimerTagId?.let { BuiltInTags.displayName(it, customTags) } ?: "All Tags"
    }
    val haptics = rememberChronoHaptics()
    val selectedCount = sortedTimers.count { it.selectedForBatch }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Per-Tag Multi-Timer Switcher (College, Vacation, Call List, Custom Tags, All Tags overview)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Multi-Timer by Schedule Tag",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val builtInEntries = listOf(
                        Triple(BuiltInTags.COLLEGE, "College", sectionColors.college),
                        Triple(BuiltInTags.VACATION, "Vacation", sectionColors.vacation),
                        Triple(BuiltInTags.CALL_LIST, "Call List", sectionColors.tags)
                    )
                    builtInEntries.forEach { (tagId, label, dotColor) ->
                        val count = schedules.count {
                            it.enabled && !it.isExpired() &&
                                ScheduledMultiTimerPlanner.matchesTag(it.tagId, tagId, customTags)
                        }
                        val hasAuto = !autoStartTagId.isNullOrBlank() &&
                            ScheduledMultiTimerPlanner.matchesTag(autoStartTagId, tagId, customTags)
                        val chipText = buildString {
                            append(label)
                            if (count > 0) append(" ($count)")
                            if (hasAuto) append(" • AUTO")
                        }
                        TimerTagChip(
                            label = chipText,
                            selected = selectedTimerTagId == tagId,
                            dotColor = dotColor,
                            testTagName = "timer_tag_chip_$tagId",
                            onClick = {
                                haptics.tick()
                                onSelectTimerTag(tagId)
                            }
                        )
                    }
                    customTags.forEach { tag ->
                        val count = schedules.count {
                            it.enabled && !it.isExpired() &&
                                ScheduledMultiTimerPlanner.matchesTag(it.tagId, tag.id, customTags)
                        }
                        val hasAuto = !autoStartTagId.isNullOrBlank() &&
                            ScheduledMultiTimerPlanner.matchesTag(autoStartTagId, tag.id, customTags)
                        val tagColor = NamedColorPalette.resolve(tag.colorName).color
                        val chipText = buildString {
                            append(tag.name)
                            if (count > 0) append(" ($count)")
                            if (hasAuto) append(" • AUTO")
                        }
                        TimerTagChip(
                            label = chipText,
                            selected = selectedTimerTagId == tag.id,
                            dotColor = tagColor,
                            testTagName = "timer_tag_chip_${tag.id}",
                            onClick = {
                                haptics.tick()
                                onSelectTimerTag(tag.id)
                            }
                        )
                    }
                    val allCount = schedules.count { it.enabled && !it.isExpired() }
                    TimerTagChip(
                        label = "All Tags ($allCount)",
                        selected = selectedTimerTagId == null,
                        dotColor = sectionColors.timers,
                        testTagName = "timer_tag_chip_all",
                        onClick = {
                            haptics.tick()
                            onSelectTimerTag(null)
                        }
                    )
                }
            }
        }

        // Non-intrusive indicator if a timer from another tag is currently running in the background
        if (otherTagRunningTimers.isNotEmpty()) {
            item {
                val otherRun = otherTagRunningTimers.first()
                val otherTagId = otherRun.tagId.takeIf { it.isNotBlank() }
                val otherTagName = otherTagId?.let { BuiltInTags.displayName(it, customTags) } ?: "Another tag"
                Surface(
                    onClick = {
                        haptics.tick()
                        onSelectTimerTag(otherTagId)
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${otherTagRunningTimers.size} timer running in $otherTagName (${formatDurationSeconds(otherRun.remainingSeconds)})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = {
                                    haptics.heavyAction()
                                    onTurnOffOtherTagsScheduledTimers()
                                },
                                modifier = Modifier.testTag("banner_off_other_tags_button")
                            ) {
                                Text(
                                    text = "Turn Off",
                                    color = MaterialTheme.colorScheme.error,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Text(
                                text = "Switch",
                                style = MaterialTheme.typography.labelLarge,
                                color = accentColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        if (!canScheduleExactAlarms) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Allow Exact Timer Ringing", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Enable exact alarms so 30-min timers ring on time even with screen off.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = onOpenExactAlarmSettings) {
                            Text("Enable", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        // Live Running & Schedule-Armed Multi-Timers Deck
        if (displayedActiveTimers.isNotEmpty()) {
            item {
                val runningCount = displayedActiveTimers.count { it.running && !it.finished }
                val waitingCount = displayedActiveTimers.count { it.waitingForSchedule && !it.finished }
                val headerText = when {
                    runningCount > 0 && waitingCount > 0 ->
                        "$selectedTagName: $runningCount Running • $waitingCount Scheduled"
                    waitingCount > 0 ->
                        "$selectedTagName Scheduled Waiting ($waitingCount)"
                    else ->
                        "Live Running Multi-Timers (${displayedActiveTimers.size})"
                }
                Text(
                    text = headerText,
                    style = MaterialTheme.typography.titleMedium,
                    color = accentColor
                )
            }
            items(displayedActiveTimers, key = { it.runId }) { run ->
                val isThisRunRinging = ringingAlert?.alertId == ScheduledMultiTimerPlanner.alertIdFor(run)
                val borderColor = when {
                    isThisRunRinging -> MaterialTheme.colorScheme.error
                    run.finished -> Color(0xFF10B981)
                    run.waitingForSchedule -> accentColor.copy(alpha = 0.55f)
                    else -> accentColor
                }
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = if (isThisRunRinging) 2.dp else 1.5.dp,
                            color = borderColor,
                            shape = RoundedCornerShape(20.dp)
                        )
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = run.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (run.scheduledTimeMinutes != null || run.tagId.isNotBlank()) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (run.tagId.isNotBlank()) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant
                                            ) {
                                                Text(
                                                    text = BuiltInTags.displayName(run.tagId, customTags),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                        if (run.scheduledTimeMinutes != null) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = accentColor.copy(alpha = 0.14f)
                                            ) {
                                                val timeTag = buildString {
                                                    append(formatTime12h(run.scheduledTimeMinutes))
                                                    if (run.waitingForSchedule) append(" • Auto-Start")
                                                    else if (run.autoStarted) append(" • Auto")
                                                    else append(" • Schedule")
                                                }
                                                Text(
                                                    text = timeTag,
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = accentColor,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                val statusLine = when {
                                    isThisRunRinging -> "RINGING & VIBRATING — TIME IS UP!"
                                    run.finished -> "COMPLETED!"
                                    run.waitingForSchedule && run.scheduledTimeMinutes != null ->
                                        ScheduledMultiTimerPlanner.scheduleStatusLabel(
                                            timeMinutes = run.scheduledTimeMinutes,
                                            durationSeconds = run.totalSeconds,
                                            nowSecondsOfDay = nowSecondsOfDay
                                        )
                                    run.waitingForSchedule -> "Waiting for scheduled start time"
                                    run.running -> "Running"
                                    else -> "Paused"
                                }
                                Text(
                                    text = statusLine,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when {
                                        isThisRunRinging -> MaterialTheme.colorScheme.error
                                        run.finished -> Color(0xFF10B981)
                                        else -> accentColor
                                    }
                                )
                            }
                            Text(
                                text = formatDurationSeconds(run.remainingSeconds),
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.displayMedium,
                                color = when {
                                    isThisRunRinging -> MaterialTheme.colorScheme.error
                                    run.finished -> Color(0xFF10B981)
                                    else -> accentColor
                                },
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { run.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = when {
                                isThisRunRinging -> MaterialTheme.colorScheme.error
                                run.finished -> Color(0xFF10B981)
                                else -> accentColor
                            }
                        )
                        Spacer(Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isThisRunRinging) {
                                Button(
                                    onClick = {
                                        haptics.heavyAction()
                                        onStopRinging()
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.NotificationsOff,
                                        contentDescription = "Stop ringing",
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Stop Ringing", maxLines = 1, softWrap = false)
                                }
                            } else {
                                FilledTonalButton(
                                    onClick = {
                                        haptics.toggle(!run.running)
                                        onToggleActiveTimerPause(run.runId)
                                    },
                                    enabled = !run.finished
                                ) {
                                    Icon(
                                        imageVector = if (run.running) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                        contentDescription = when {
                                            run.waitingForSchedule -> "Start now"
                                            run.running -> "Pause"
                                            else -> "Resume"
                                        },
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = when {
                                            run.waitingForSchedule -> "Start Now"
                                            run.running -> "Pause"
                                            else -> "Resume"
                                        },
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    haptics.tick()
                                    onAddMinuteToActiveTimer(run.runId)
                                }
                            ) {
                                Text("+1m", maxLines = 1, softWrap = false)
                            }
                            IconButton(
                                onClick = {
                                    haptics.tick()
                                    onResetActiveTimer(run.runId)
                                }
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = "Reset timer")
                            }
                            Spacer(Modifier.weight(1f))
                            IconButton(
                                onClick = {
                                    haptics.tick()
                                    onDismissActiveTimer(run.runId)
                                }
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Dismiss timer")
                            }
                        }
                    }
                }
            }
        }

        // Schedule Auto-Start & 1-Click Multi-Timer Control Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Text(
                                text = if (selectedTimerTagId != null) {
                                    "$selectedTagName Auto-Start Timer"
                                } else {
                                    "All Tags Overview"
                                },
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = when {
                                    selectedTimerTagId == null && activeAutoTagName != null ->
                                        "Auto-start is active ONLY for $activeAutoTagName. Select a tag above to switch."
                                    selectedTimerTagId == null ->
                                        "Select a specific tag above (e.g. College or a custom tag) to auto-start only that tag's schedule."
                                    isAutoStartActiveForSelectedTag ->
                                        "ON for $selectedTagName ONLY — starts from the next upcoming schedule and skips earlier passed slots."
                                    activeAutoTagName != null ->
                                        "OFF for $selectedTagName (currently active on $activeAutoTagName). Turn on to switch auto-start exclusively to $selectedTagName."
                                    else ->
                                        "OFF for $selectedTagName. Turn on to auto-start ONLY $selectedTagName schedules from the next upcoming slot."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (selectedTimerTagId != null) {
                            Switch(
                                checked = isAutoStartActiveForSelectedTag,
                                onCheckedChange = { enabled ->
                                    haptics.toggle(enabled)
                                    onSetAutoStartForTag(selectedTimerTagId, enabled)
                                },
                                modifier = Modifier.testTag("schedule_auto_start_switch"),
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = accentColor,
                                    checkedThumbColor = NamedColorPalette.onColorFor(accentColor)
                                )
                            )
                        } else if (activeAutoTagName != null) {
                            TextButton(
                                onClick = {
                                    haptics.toggle(false)
                                    onSetAutoStartForTag(null, false)
                                },
                                modifier = Modifier.testTag("turn_off_active_auto_start_button")
                            ) {
                                Text("Turn Off", maxLines = 1, softWrap = false)
                            }
                        }
                    }

                    if (selectedTimerTagId != null) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp)
                                    ) {
                                        Text(
                                            text = "Off Other Tags' Timers & Alerts",
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            text = if (isolateOtherTags) {
                                                "Blocks & stops all other tags' scheduled timers, schedule alarms, and early alerts while $selectedTagName Auto-Start is ON."
                                            } else {
                                                "Other tags' scheduled timers & alerts can run alongside $selectedTagName."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = isolateOtherTags,
                                        onCheckedChange = { enabled ->
                                            haptics.toggle(enabled)
                                            onToggleIsolateOtherTags(enabled)
                                        },
                                        modifier = Modifier.testTag("isolate_other_tags_switch"),
                                        colors = SwitchDefaults.colors(
                                            checkedTrackColor = accentColor,
                                            checkedThumbColor = NamedColorPalette.onColorFor(accentColor)
                                        )
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        haptics.heavyAction()
                                        onTurnOffOtherTagsScheduledTimers()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("off_other_tags_timers_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.NotificationsOff,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Off All Other Tags' Scheduled Timers Now",
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    if (scheduledTimeline.isNotEmpty()) {
                        val upcomingList = timelinePartition.upcomingOrActive
                        val skippedList = timelinePartition.skippedEarlierToday
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoMode,
                                        contentDescription = null,
                                        tint = accentColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = when {
                                            upcomingList.isEmpty() ->
                                                "$selectedTagName • All ${skippedList.size} earlier schedules passed today"
                                            isAutoStartActiveForSelectedTag ->
                                                "$selectedTagName Next Auto-Start Order (${upcomingList.size} upcoming)"
                                            else ->
                                                "$selectedTagName Upcoming Schedule (${upcomingList.size})"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = accentColor
                                    )
                                }
                                upcomingList.take(4).forEachIndexed { idx, entry ->
                                    val isRunningNow = activeTimers.any {
                                        !it.finished && it.running && it.scheduleId == entry.scheduleId
                                    }
                                    val statusText = if (isRunningNow) {
                                        "Running now"
                                    } else {
                                        ScheduledMultiTimerPlanner.scheduleStatusLabel(
                                            timeMinutes = entry.timeMinutes,
                                            durationSeconds = entry.durationSeconds,
                                            nowSecondsOfDay = nowSecondsOfDay
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "#${idx + 1}",
                                                fontFamily = JetBrainsMonoFontFamily,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = accentColor,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                            Text(
                                                text = formatTime12h(entry.timeMinutes),
                                                fontFamily = JetBrainsMonoFontFamily,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                            Text(
                                                text = entry.label,
                                                style = MaterialTheme.typography.bodySmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = statusText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isRunningNow) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                                if (upcomingList.size > 4) {
                                    Text(
                                        text = "+${upcomingList.size - 4} more upcoming timers in order",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (skippedList.isNotEmpty()) {
                                    val previewTimes = skippedList.take(3).joinToString(", ") { formatTime12h(it.timeMinutes) }
                                    val moreSuffix = if (skippedList.size > 3) " +${skippedList.size - 3} more" else ""
                                    Text(
                                        text = "Skipped ${skippedList.size} earlier today ($previewTimes$moreSuffix)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        onClick = {
                            haptics.confirm()
                            onLaunchSelectedTimersOneClick()
                        },
                        enabled = selectedCount > 0,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("run_multi_timers_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                    ) {
                        val onAccent = NamedColorPalette.onColorFor(accentColor)
                        Icon(Icons.Filled.PlaylistPlay, contentDescription = null, tint = onAccent)
                        Spacer(Modifier.width(8.dp))
                        val scopeWord = if (selectedTimerTagId != null) " $selectedTagName" else ""
                        Text(
                            text = "Run / Arm $selectedCount$scopeWord Timers",
                            color = onAccent,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                haptics.confirm()
                                onLaunchAllTimersOneClick()
                            },
                            enabled = sortedTimers.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("run_all_timers_button")
                        ) {
                            Text(
                                text = "Run All (${sortedTimers.size})",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                haptics.confirm()
                                onAutoSetTimersFromSchedule()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("auto_set_timers_button")
                        ) {
                            Text(
                                text = if (selectedTimerTagId != null) "Sync $selectedTagName" else "Sync Schedule",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            haptics.confirm()
                            if (ringingAlert != null) onStopRinging() else onTestTimerRing()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("test_timer_ring_button")
                    ) {
                        Icon(
                            imageVector = if (ringingAlert != null) Icons.Filled.NotificationsOff else Icons.Filled.VolumeUp,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (ringingAlert != null) "Stop Ringing & Vibration" else "Test Ring & Vibration",
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        item {
            val savedTitle = if (selectedTimerTagId != null) {
                "$selectedTagName Saved Timers (${sortedTimers.size})"
            } else {
                "Saved Timers (${sortedTimers.size})"
            }
            Text(savedTitle, style = MaterialTheme.typography.titleMedium)
        }

        when (timersState) {
            is UiState.Loading -> {
                item {
                    Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = accentColor)
                    }
                }
            }

            is UiState.Error -> {
                item { Text(timersState.message, color = MaterialTheme.colorScheme.error) }
            }

            is UiState.Success -> {
                if (sortedTimers.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Text(
                                text = when {
                                    scheduledTimeline.isNotEmpty() && isAutoStartActiveForSelectedTag ->
                                        "Auto-start is ON for $selectedTagName only. Upcoming schedules above will start automatically at their times, or tap \"Sync $selectedTagName\" to save them here for 1-click control."
                                    scheduledTimeline.isNotEmpty() && selectedTimerTagId != null ->
                                        "Auto-start is OFF for $selectedTagName. Turn on the switch above to auto-start $selectedTagName schedules from the next upcoming time, or tap \"Sync $selectedTagName\"."
                                    selectedTimerTagId != null ->
                                        "No timers saved for $selectedTagName yet. Tap \"Sync $selectedTagName\" to pull timers from your $selectedTagName schedule, or tap \"+ Timer\" to add one."
                                    else ->
                                        "No timers saved yet. Pick a specific tag above to sync or auto-start its schedule, or tap \"+ Timer\"."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                    }
                } else {
                    items(sortedTimers, key = { it.id }) { timer ->
                        val linkedSchedule = remember(timer, schedules, customTags) {
                            ScheduledMultiTimerPlanner.resolveLinkedSchedule(timer, schedules, customTags)
                        }
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = timer.selectedForBatch,
                                    onCheckedChange = {
                                        haptics.toggle(!timer.selectedForBatch)
                                        onToggleTimerBatchSelection(timer)
                                    },
                                    colors = CheckboxDefaults.colors(checkedColor = accentColor)
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = timer.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (linkedSchedule != null) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = accentColor.copy(alpha = 0.14f)
                                            ) {
                                                Text(
                                                    text = formatTime12h(linkedSchedule.timeMinutes),
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = accentColor,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = formatDurationCompact(timer.durationSeconds),
                                            fontFamily = JetBrainsMonoFontFamily,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = accentColor,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        if (timer.groupName.isNotBlank()) {
                                            Text(
                                                text = "• ${timer.groupName}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (linkedSchedule != null && linkedSchedule.enabled) {
                                        val isRunningNow = activeTimers.any {
                                            !it.finished && it.running && it.scheduleId == linkedSchedule.id
                                        }
                                        val statusLabel = if (isRunningNow) {
                                            "Running now"
                                        } else {
                                            ScheduledMultiTimerPlanner.scheduleStatusLabel(
                                                timeMinutes = linkedSchedule.timeMinutes,
                                                durationSeconds = timer.durationSeconds,
                                                nowSecondsOfDay = nowSecondsOfDay
                                            )
                                        }
                                        Text(
                                            text = statusLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isRunningNow) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        haptics.confirm()
                                        onStartSingleTimer(timer)
                                    },
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(accentColor.copy(alpha = 0.16f))
                                ) {
                                    Icon(
                                        Icons.Filled.PlayArrow,
                                        contentDescription = "Start timer now",
                                        tint = accentColor
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        haptics.heavyAction()
                                        onDeleteTimer(timer)
                                    }
                                ) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = "Delete timer",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddAlarmDialog(
    accentColor: Color,
    onDismiss: () -> Unit,
    onSave: (label: String, timeMinutes: Long, repeatDaily: Boolean) -> Unit
) {
    var label by remember { mutableStateOf("") }
    var hourText by remember { mutableStateOf("7") }
    var minText by remember { mutableStateOf("30") }
    var repeatDaily by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Alarm") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { if (it.length <= 120) label = it },
                    label = { Text("Alarm Label") },
                    placeholder = { Text("Wake Up / Morning Lab") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = hourText,
                        onValueChange = { if (it.length <= 2 && it.all(Char::isDigit)) hourText = it },
                        label = { Text("Hour (0-23)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minText,
                        onValueChange = { if (it.length <= 2 && it.all(Char::isDigit)) minText = it },
                        label = { Text("Min (0-59)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Repeat Daily")
                    Switch(checked = repeatDaily, onCheckedChange = { repeatDaily = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val h = (hourText.toIntOrNull() ?: 7).coerceIn(0, 23)
                    val m = (minText.toIntOrNull() ?: 30).coerceIn(0, 59)
                    onSave(label.ifBlank { "Alarm" }, (h * 60 + m).toLong(), repeatDaily)
                },
                colors = ButtonDefaults.buttonColors(containerColor = accentColor)
            ) {
                Text("Save", color = NamedColorPalette.onColorFor(accentColor))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun TimerTagChip(
    label: String,
    selected: Boolean,
    dotColor: Color,
    testTagName: String,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = Modifier.testTag(testTagName),
        leadingIcon = {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
        },
        label = {
            Text(
                text = label,
                maxLines = 1,
                softWrap = false,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    )
}

@Composable
private fun AddTimerDialog(
    accentColor: Color,
    defaultGroupName: String = "Focus Stack",
    availableTagNames: List<String> = listOf("College", "Vacation", "Call List"),
    onDismiss: () -> Unit,
    onSave: (label: String, durationSeconds: Long, selectedForBatch: Boolean, groupName: String) -> Unit
) {
    var label by remember { mutableStateOf("") }
    var hoursText by remember { mutableStateOf("0") }
    var minsText by remember { mutableStateOf("25") }
    var secsText by remember { mutableStateOf("0") }
    var groupName by remember(defaultGroupName) { mutableStateOf(defaultGroupName) }
    var selectedForBatch by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Timer") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { if (it.length <= 120) label = it },
                    label = { Text("Timer Name") },
                    placeholder = { Text("Pomodoro / Lab Break / Stretch") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = hoursText,
                        onValueChange = { if (it.length <= 2 && it.all(Char::isDigit)) hoursText = it },
                        label = { Text("Hr") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minsText,
                        onValueChange = { if (it.length <= 3 && it.all(Char::isDigit)) minsText = it },
                        label = { Text("Min") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = secsText,
                        onValueChange = { if (it.length <= 2 && it.all(Char::isDigit)) secsText = it },
                        label = { Text("Sec") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = "Assign to Schedule Tag",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableTagNames.forEach { tagName ->
                        FilterChip(
                            selected = groupName.equals(tagName, ignoreCase = true),
                            onClick = { groupName = tagName },
                            label = { Text(tagName, maxLines = 1, softWrap = false) }
                        )
                    }
                }
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { if (it.length <= 60) groupName = it },
                    label = { Text("Tag / Group Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Include in 1-Click Multi-Run")
                    Switch(checked = selectedForBatch, onCheckedChange = { selectedForBatch = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val h = (hoursText.toLongOrNull() ?: 0L).coerceIn(0L, 23L)
                    val m = (minsText.toLongOrNull() ?: 0L).coerceIn(0L, 1440L)
                    val s = (secsText.toLongOrNull() ?: 0L).coerceIn(0L, 59L)
                    val total = (h * 3600L + m * 60L + s).coerceIn(1L, 86400L)
                    onSave(label.ifBlank { "Timer" }, total, selectedForBatch, groupName)
                },
                colors = ButtonDefaults.buttonColors(containerColor = accentColor)
            ) {
                Text("Save Timer", color = NamedColorPalette.onColorFor(accentColor))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
