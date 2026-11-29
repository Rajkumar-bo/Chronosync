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
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material.icons.filled.Timer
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
import com.example.data.ActiveTimerRun
import com.example.data.AlarmItem
import com.example.data.AppPreferences
import com.example.data.ScheduleItem
import com.example.data.TimerItem
import com.example.data.UiState
import com.example.data.formatDurationCompact
import com.example.data.formatDurationSeconds
import com.example.data.formatTime12h
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalSectionColors
import com.example.ui.theme.NamedColorPalette

@Composable
fun ClockScreen(
    selectedSubTab: Int,
    onSelectSubTab: (Int) -> Unit,
    alarmsState: UiState<List<AlarmItem>>,
    timersState: UiState<List<TimerItem>>,
    schedulesState: UiState<List<ScheduleItem>>,
    activeTimers: List<ActiveTimerRun>,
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
    onUpdateAutoTimerEnabled: (Boolean) -> Unit,
    onToggleEarlyAlert: (Boolean) -> Unit,
    onTestEarlyAlert: () -> Unit,
    darkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit
) {
    val sectionColors = LocalSectionColors.current
    val haptics = rememberChronoHaptics()
    val activeAccent = if (selectedSubTab == 0) sectionColors.alarms else sectionColors.timers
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
                activeTimers = activeTimers,
                preferences = preferences,
                accentColor = sectionColors.timers,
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
                onUpdateAutoTimerEnabled = onUpdateAutoTimerEnabled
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
        AddTimerDialog(
            accentColor = sectionColors.timers,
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
    activeTimers: List<ActiveTimerRun>,
    preferences: AppPreferences,
    accentColor: Color,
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
    onUpdateAutoTimerEnabled: (Boolean) -> Unit
) {
    val timers = (timersState as? UiState.Success)?.data.orEmpty()
    val haptics = rememberChronoHaptics()
    val selectedCount = timers.count { it.selectedForBatch }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Live Running Simultaneous Timers Deck
        if (activeTimers.isNotEmpty()) {
            item {
                Text(
                    text = "Live Running Multi-Timers (${activeTimers.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = accentColor
                )
            }
            items(activeTimers, key = { it.runId }) { run ->
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = 1.5.dp,
                            color = if (run.finished) Color(0xFF10B981) else accentColor,
                            shape = RoundedCornerShape(20.dp)
                        )
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(run.label, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = if (run.finished) "COMPLETED!" else if (run.running) "Running" else "Paused",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (run.finished) Color(0xFF10B981) else accentColor
                                )
                            }
                            Text(
                                text = formatDurationSeconds(run.remainingSeconds),
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.displayMedium,
                                color = if (run.finished) Color(0xFF10B981) else accentColor
                            )
                        }

                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { run.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = if (run.finished) Color(0xFF10B981) else accentColor
                        )
                        Spacer(Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    haptics.toggle(!run.running)
                                    onToggleActiveTimerPause(run.runId)
                                },
                                enabled = !run.finished
                            ) {
                                Icon(
                                    imageVector = if (run.running) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (run.running) "Pause" else "Resume",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(if (run.running) "Pause" else "Resume")
                            }
                            OutlinedButton(
                                onClick = {
                                    haptics.tick()
                                    onAddMinuteToActiveTimer(run.runId)
                                }
                            ) {
                                Text("+1m")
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

        // 1-Click Multiple Timer Launcher + Auto-Set Timer Control Card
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text("1-Click Multi-Timer & Auto-Timer", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Check multiple timers below and execute them all with a single click.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = preferences.autoTimerEnabled,
                            onCheckedChange = {
                                haptics.toggle(it)
                                onUpdateAutoTimerEnabled(it)
                            },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = accentColor,
                                checkedThumbColor = NamedColorPalette.onColorFor(accentColor)
                            )
                        )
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
                        Text(
                            text = "Run $selectedCount Selected Timers (1-Click)",
                            color = onAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                haptics.confirm()
                                onLaunchAllTimersOneClick()
                            },
                            enabled = timers.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("run_all_timers_button")
                        ) {
                            Text("Run All (${timers.size})")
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
                            Text("Auto from Schedule")
                        }
                    }
                }
            }
        }

        item {
            Text("Saved Timers (${timers.size})", style = MaterialTheme.typography.titleMedium)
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
                if (timers.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Text(
                                text = "No timers saved yet. Tap \"+ Timer\" to create timers or tap \"Auto from Schedule\" to convert your schedule items into timers.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                    }
                } else {
                    items(timers, key = { it.id }) { timer ->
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
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(timer.label, style = MaterialTheme.typography.titleSmall)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = formatDurationCompact(timer.durationSeconds),
                                            fontFamily = JetBrainsMonoFontFamily,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = accentColor
                                        )
                                        if (timer.groupName.isNotBlank()) {
                                            Text(
                                                text = "• ${timer.groupName}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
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
                                        contentDescription = "Start timer",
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
private fun AddTimerDialog(
    accentColor: Color,
    onDismiss: () -> Unit,
    onSave: (label: String, durationSeconds: Long, selectedForBatch: Boolean, groupName: String) -> Unit
) {
    var label by remember { mutableStateOf("") }
    var hoursText by remember { mutableStateOf("0") }
    var minsText by remember { mutableStateOf("25") }
    var secsText by remember { mutableStateOf("0") }
    var groupName by remember { mutableStateOf("Focus Stack") }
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
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { if (it.length <= 60) groupName = it },
                    label = { Text("Group Label (optional)") },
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
