package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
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
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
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
import com.example.ui.theme.LocalActiveCardTheme
import com.example.ui.theme.LocalSectionColors
import com.example.ui.theme.NamedColorPalette
import com.example.ui.theme.activeScheduleCardMaterial
import com.example.viewmodel.PomodoroPreset
import com.example.viewmodel.PomodoroSessionState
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
    notificationsPermanentlyDenied: Boolean = false,
    canScheduleExactAlarms: Boolean,
    onRequestNotifications: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onAddManualAlarm: (label: String, timeMinutes: Long, repeatDaily: Boolean) -> Unit,
    onSetAlarmFromSchedule: (ScheduleItem) -> Unit,
    onAutoSetAlarmsFromSchedule: () -> Unit,
    onToggleAlarmEnabled: (AlarmItem) -> Unit,
    onDeleteAlarm: (AlarmItem) -> Unit,
    onDeleteSelectedAlarms: (List<AlarmItem>) -> Unit = {},
    onDeleteAllAlarms: () -> Unit,
    onUpdateAutoAlarmPrefs: (enabled: Boolean?, leadMinutes: Long?) -> Unit,
    onAddManualTimer: (label: String, durationSeconds: Long, selectedForBatch: Boolean, groupName: String) -> Unit,
    onAutoSetTimersFromSchedule: () -> Unit,
    onToggleTimerBatchSelection: (TimerItem) -> Unit,
    onSetTimersBatchSelection: (List<TimerItem>, Boolean) -> Unit = { _, _ -> },
    onStartSingleTimer: (TimerItem) -> Unit,
    onLaunchSelectedTimersOneClick: () -> Unit,
    onLaunchAllTimersOneClick: () -> Unit,
    onDeleteTimer: (TimerItem) -> Unit,
    onDeleteSelectedTimers: (List<TimerItem>) -> Unit = {},
    onDeleteAllTimers: (List<TimerItem>, String) -> Unit = { _, _ -> },
    onToggleActiveTimerPause: (String) -> Unit,
    onAddMinuteToActiveTimer: (String) -> Unit,
    onResetActiveTimer: (String) -> Unit,
    onDismissActiveTimer: (String) -> Unit,
    onDismissAllActiveTimers: () -> Unit = {},
    onStopRinging: () -> Unit,
    onTestTimerRing: () -> Unit,
    onSetAutoStartForTag: (tagId: String?, enabled: Boolean) -> Unit,
    onSelectExclusiveActiveTag: (String?) -> Unit,
    onToggleIsolateOtherTags: (Boolean) -> Unit,
    onTurnOffOtherTagsScheduledTimers: () -> Unit,
    onToggleEarlyAlert: (Boolean) -> Unit,
    onTestEarlyAlert: () -> Unit,
    hardwareButtonDismissEnabled: Boolean = true,
    persistentScreenAlertEnabled: Boolean = true,
    canUseFullScreenIntent: Boolean = true,
    onToggleHardwareButtonDismiss: (Boolean) -> Unit = {},
    onTogglePersistentScreenAlert: (Boolean) -> Unit = {},
    onOpenFullScreenIntentSettings: () -> Unit = {},
    darkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
    pomodoroState: PomodoroSessionState = PomodoroSessionState(),
    onTogglePomodoroStartPause: () -> Unit = {},
    onResetPomodoroPhase: () -> Unit = {},
    onSkipPomodoroPhase: () -> Unit = {},
    onAddMinutesToPomodoro: (Int) -> Unit = {},
    onSelectPomodoroPreset: (PomodoroPreset) -> Unit = {},
    onSelectClassForPomodoro: (ScheduleItem, Boolean) -> Unit = { _, _ -> },
    onMarkPomodoroClassDone: () -> Unit = {}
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
    val targetAccent = if (selectedSubTab == 0) sectionColors.alarms else selectedTimerAccent
    val activeAccent by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(durationMillis = 280),
        label = "clock_section_accent"
    )
    val onActiveAccent = NamedColorPalette.onColorFor(targetAccent)

    var showAddAlarmDialog by remember { mutableStateOf(false) }
    var showPickScheduleAlarmDialog by remember { mutableStateOf(false) }
    var showAddTimerDialog by remember { mutableStateOf(false) }

    val schedules = (schedulesState as? UiState.Success)?.data.orEmpty()

    Column(modifier = Modifier.fillMaxSize()) {
        // Segmented 3D Living Media Hero Header Banner
        ThreeDAnimatedMediaStage(
            drawableRes = R.drawable.img_3d_clock_portal,
            contentDescription = "3D hourglass and timer rings",
            accentColor = activeAccent,
            cornerRadius = 24.dp,
            scrimColor = Color(0xD6050A18),
            tintOverlayAlpha = 0.62f,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AnimatedContent(
                        targetState = selectedSubTab,
                        transitionSpec = {
                            (fadeIn(tween(180)) togetherWith fadeOut(tween(130)))
                                .using(SizeTransform(clip = false))
                        },
                        label = "clock_banner_title",
                        modifier = Modifier.weight(1f)
                    ) { subTab ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ThreeDAnimatedEmoji(
                                emoji = if (subTab == 0) "⏰" else "⏱️",
                                accentColor = activeAccent,
                                size = 44.dp,
                                emojiFontSize = 22.sp,
                                enableOrbitRing = true
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                ThreeDAnimatedText(
                                    text = if (subTab == 0) "Alarms & Auto-Alarm" else "Timers & Pomodoro",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    depthColor = activeAccent.copy(alpha = 0.58f),
                                    extrusionDepthDp = 1.6f,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (subTab == 0) "Schedule-linked alarms & exact alerts"
                                    else "Class Pomodoro, auto-timers & 1-click multi-run",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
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
                            color = Color.White.copy(alpha = 0.20f),
                            modifier = Modifier.testTag("clock_theme_toggle_button")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                ThreeDAnimatedIcon(
                                    imageVector = if (darkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                                    contentDescription = if (darkTheme) "Switch to light theme" else "Switch to dark theme",
                                    tint = Color.White,
                                    size = 18.dp
                                )
                            }
                        }
                        Surface(
                            onClick = {
                                if (selectedSubTab == 0) showAddAlarmDialog = true
                                else showAddTimerDialog = true
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = activeAccent,
                            modifier = Modifier.testTag(if (selectedSubTab == 0) "add_alarm_button" else "add_timer_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ThreeDAnimatedIcon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "Add",
                                    tint = onActiveAccent,
                                    size = 18.dp
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (selectedSubTab == 0) "Alarm" else "Timer",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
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
                    val isolatedHeaderTag = if (isolateOtherTags) autoStartTagId?.takeIf { it.isNotBlank() } else null
                    val visibleActiveCount = remember(activeTimers, isolatedHeaderTag, customTags) {
                        if (isolatedHeaderTag == null) activeTimers.size
                        else activeTimers.count { run ->
                            !ScheduledMultiTimerPlanner.isScheduledTimerRun(run) ||
                                (run.tagId.isNotBlank() && ScheduledMultiTimerPlanner.matchesTag(run.tagId, isolatedHeaderTag, customTags))
                        }
                    }
                    SubTabPill(
                        label = "Timers ($visibleActiveCount)",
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

        // Android 13+ notification permission banner so timers can ring, vibrate & show Stop Ringing controls
        if (!notificationsGranted) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("notification_permission_banner"),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.errorContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.NotificationsActive,
                        contentDescription = "Notification permission required",
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Notifications Required for Timer Ringing",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = if (notificationsPermanentlyDenied) {
                                "Permission was blocked. Open Settings to enable notifications so timers can ring and vibrate."
                            } else {
                                "Allow notifications so scheduled timers can ring, vibrate, and show Stop Ringing alerts."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.88f)
                        )
                    }
                    Button(
                        onClick = {
                            haptics.confirm()
                            onRequestNotifications()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("allow_notifications_button")
                    ) {
                        Text(
                            text = if (notificationsPermanentlyDenied) "Open Settings" else "Allow",
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        AnimatedContent(
            targetState = selectedSubTab,
            transitionSpec = {
                val forward = targetState >= initialState
                val slideIn = if (forward) { w: Int -> w / 9 } else { w: Int -> -w / 9 }
                val slideOut = if (forward) { w: Int -> -w / 11 } else { w: Int -> w / 11 }
                (fadeIn(tween(220)) +
                    scaleIn(initialScale = 0.985f, animationSpec = spring(dampingRatio = 0.84f, stiffness = 380f)) +
                    slideInHorizontally(
                        animationSpec = spring(dampingRatio = 0.86f, stiffness = 380f),
                        initialOffsetX = slideIn
                    ))
                    .togetherWith(
                        fadeOut(tween(160)) +
                            scaleOut(targetScale = 0.985f, animationSpec = tween(160)) +
                            slideOutHorizontally(
                                animationSpec = tween(170),
                                targetOffsetX = slideOut
                            )
                    )
                    .using(SizeTransform(clip = false))
            },
            label = "clock_subtab_transition",
            modifier = Modifier.fillMaxSize()
        ) { subTab ->
            if (subTab == 0) {
                AlarmsTabContent(
                    alarmsState = alarmsState,
                    schedules = schedules,
                    customTags = customTags,
                    autoStartTagId = autoStartTagId,
                    isolateOtherTags = isolateOtherTags,
                    nowSecondsOfDay = nowSecondsOfDay,
                    preferences = preferences,
                    accentColor = sectionColors.alarms,
                    canScheduleExactAlarms = canScheduleExactAlarms,
                    onSelectExclusiveActiveTag = onSelectExclusiveActiveTag,
                    onTurnOffOtherTagsScheduledTimers = onTurnOffOtherTagsScheduledTimers,
                    onOpenExactAlarmSettings = onOpenExactAlarmSettings,
                    onAutoSetAlarmsFromSchedule = onAutoSetAlarmsFromSchedule,
                    onPickFromSchedule = { showPickScheduleAlarmDialog = true },
                    onToggleAlarmEnabled = onToggleAlarmEnabled,
                    onDeleteAlarm = onDeleteAlarm,
                    onDeleteSelectedAlarms = onDeleteSelectedAlarms,
                    onDeleteAllAlarms = onDeleteAllAlarms,
                    onUpdateAutoAlarmPrefs = onUpdateAutoAlarmPrefs,
                    onToggleEarlyAlert = onToggleEarlyAlert,
                    onTestEarlyAlert = onTestEarlyAlert,
                    hardwareButtonDismissEnabled = hardwareButtonDismissEnabled,
                    persistentScreenAlertEnabled = persistentScreenAlertEnabled,
                    canUseFullScreenIntent = canUseFullScreenIntent,
                    onToggleHardwareButtonDismiss = onToggleHardwareButtonDismiss,
                    onTogglePersistentScreenAlert = onTogglePersistentScreenAlert,
                    onOpenFullScreenIntentSettings = onOpenFullScreenIntentSettings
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
                    accentColor = activeAccent,
                    onOpenExactAlarmSettings = onOpenExactAlarmSettings,
                    onAutoSetTimersFromSchedule = onAutoSetTimersFromSchedule,
                    onToggleTimerBatchSelection = onToggleTimerBatchSelection,
                    onSetTimersBatchSelection = onSetTimersBatchSelection,
                    onStartSingleTimer = onStartSingleTimer,
                    onLaunchSelectedTimersOneClick = onLaunchSelectedTimersOneClick,
                    onLaunchAllTimersOneClick = onLaunchAllTimersOneClick,
                    onDeleteTimer = onDeleteTimer,
                    onDeleteSelectedTimers = onDeleteSelectedTimers,
                    onDeleteAllTimers = onDeleteAllTimers,
                    onToggleActiveTimerPause = onToggleActiveTimerPause,
                    onAddMinuteToActiveTimer = onAddMinuteToActiveTimer,
                    onResetActiveTimer = onResetActiveTimer,
                    onDismissActiveTimer = onDismissActiveTimer,
                    onDismissAllActiveTimers = onDismissAllActiveTimers,
                    onStopRinging = onStopRinging,
                    onTestTimerRing = onTestTimerRing,
                    onSetAutoStartForTag = onSetAutoStartForTag,
                    onSelectExclusiveActiveTag = onSelectExclusiveActiveTag,
                    onToggleIsolateOtherTags = onToggleIsolateOtherTags,
                    onTurnOffOtherTagsScheduledTimers = onTurnOffOtherTagsScheduledTimers,
                    hardwareButtonDismissEnabled = hardwareButtonDismissEnabled,
                    persistentScreenAlertEnabled = persistentScreenAlertEnabled,
                    canUseFullScreenIntent = canUseFullScreenIntent,
                    onToggleHardwareButtonDismiss = onToggleHardwareButtonDismiss,
                    onTogglePersistentScreenAlert = onTogglePersistentScreenAlert,
                    onOpenFullScreenIntentSettings = onOpenFullScreenIntentSettings,
                    pomodoroState = pomodoroState,
                    onTogglePomodoroStartPause = onTogglePomodoroStartPause,
                    onResetPomodoroPhase = onResetPomodoroPhase,
                    onSkipPomodoroPhase = onSkipPomodoroPhase,
                    onAddMinutesToPomodoro = onAddMinutesToPomodoro,
                    onSelectPomodoroPreset = onSelectPomodoroPreset,
                    onSelectClassForPomodoro = onSelectClassForPomodoro,
                    onMarkPomodoroClassDone = onMarkPomodoroClassDone
                )
            }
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
                color = if (selected) accent else onBannerColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AlarmsTabContent(
    alarmsState: UiState<List<AlarmItem>>,
    schedules: List<ScheduleItem>,
    customTags: List<CustomTag>,
    autoStartTagId: String?,
    isolateOtherTags: Boolean,
    nowSecondsOfDay: Long,
    preferences: AppPreferences,
    accentColor: Color,
    canScheduleExactAlarms: Boolean,
    onSelectExclusiveActiveTag: (String?) -> Unit,
    onTurnOffOtherTagsScheduledTimers: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onAutoSetAlarmsFromSchedule: () -> Unit,
    onPickFromSchedule: () -> Unit,
    onToggleAlarmEnabled: (AlarmItem) -> Unit,
    onDeleteAlarm: (AlarmItem) -> Unit,
    onDeleteSelectedAlarms: (List<AlarmItem>) -> Unit = {},
    onDeleteAllAlarms: () -> Unit,
    onUpdateAutoAlarmPrefs: (enabled: Boolean?, leadMinutes: Long?) -> Unit,
    onToggleEarlyAlert: (Boolean) -> Unit,
    onTestEarlyAlert: () -> Unit,
    hardwareButtonDismissEnabled: Boolean,
    persistentScreenAlertEnabled: Boolean,
    canUseFullScreenIntent: Boolean,
    onToggleHardwareButtonDismiss: (Boolean) -> Unit,
    onTogglePersistentScreenAlert: (Boolean) -> Unit,
    onOpenFullScreenIntentSettings: () -> Unit
) {
    val allAlarms = (alarmsState as? UiState.Success)?.data.orEmpty()
    val isolatedTag = if (isolateOtherTags) autoStartTagId?.takeIf { it.isNotBlank() } else null
    val activeAutoTagName = remember(autoStartTagId, customTags) {
        autoStartTagId?.takeIf { it.isNotBlank() }?.let { BuiltInTags.displayName(it, customTags) }
    }
    val displayedAlarms = remember(allAlarms, isolatedTag, customTags) {
        if (isolatedTag == null) {
            allAlarms
        } else {
            allAlarms.filter { alarm ->
                ScheduledMultiTimerPlanner.isAlarmAllowedInSingleTagMode(alarm, isolatedTag, customTags)
            }
        }
    }
    val mutedOtherAlarmsCount = (allAlarms.size - displayedAlarms.size).coerceAtLeast(0)
    val scopedEnabledScheduleCount = remember(schedules, isolatedTag, customTags) {
        schedules.count { item ->
            item.enabled && !item.isExpired() && (
                isolatedTag == null || ScheduledMultiTimerPlanner.matchesTag(item.tagId, isolatedTag, customTags)
                )
        }
    }
    val haptics = rememberChronoHaptics()
    var isAlarmSelectionMode by remember { mutableStateOf(false) }
    var selectedAlarmIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showDeleteSelectedAlarmsConfirm by remember { mutableStateOf(false) }
    var showDeleteAllAlarmsConfirm by remember { mutableStateOf(false) }

    val validDisplayedAlarmIds = remember(displayedAlarms) { displayedAlarms.map { it.id }.toSet() }
    val effectiveSelectedAlarms = displayedAlarms.filter { it.id in selectedAlarmIds && it.id in validDisplayedAlarmIds }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Master Single-Tag Focus Picker (Synced with Multi-Timers)
        item {
            SingleActiveTagFocusCard(
                customTags = customTags,
                schedules = schedules,
                activeAutoTagId = autoStartTagId,
                accentColor = accentColor,
                onSelectExclusiveActiveTag = onSelectExclusiveActiveTag,
                onTurnOffOtherTagsScheduledTimers = onTurnOffOtherTagsScheduledTimers
            )
        }

        // Quick Stop (Volume Down) & Immediate Persistent Screen Alert Controls
        item {
            QuickStopAndAlertControlsCard(
                accentColor = accentColor,
                hardwareButtonDismissEnabled = hardwareButtonDismissEnabled,
                persistentScreenAlertEnabled = persistentScreenAlertEnabled,
                canUseFullScreenIntent = canUseFullScreenIntent,
                onToggleHardwareButtonDismiss = onToggleHardwareButtonDismiss,
                onTogglePersistentScreenAlert = onTogglePersistentScreenAlert,
                onOpenFullScreenIntentSettings = onOpenFullScreenIntentSettings
            )
        }

        // Custom Audio Synthesizer & Haptic Vibration Pattern Studio
        item {
            AudioSynthStudioCard(
                accentColor = accentColor,
                initiallyExpanded = false
            )
        }

        // Gentle 10-Min Early Alerts Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .threeDDepthCard(accentColor = accentColor, cornerRadius = 20.dp, elevation = 10.dp)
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
                        val scopeText = if (isolatedTag != null && activeAutoTagName != null) {
                            "ONLY $activeAutoTagName ($scopedEnabledScheduleCount event(s))"
                        } else {
                            "$scopedEnabledScheduleCount enabled schedule event(s)"
                        }
                        Text(
                            text = if (preferences.earlyAlertEnabled) {
                                "Active for $scopeText"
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
                    .threeDDepthCard(accentColor = accentColor, cornerRadius = 20.dp, elevation = 10.dp)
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
                                    if (isolatedTag != null && activeAutoTagName != null) {
                                        "Auto-arm alarms for $activeAutoTagName only"
                                    } else {
                                        "Auto-arm alarms from active schedules"
                                    },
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
                                text = if (isolatedTag != null && activeAutoTagName != null) {
                                    "Sync $activeAutoTagName"
                                } else {
                                    "Auto-Sync All"
                                },
                                color = NamedColorPalette.onColorFor(accentColor),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = onPickFromSchedule,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pick_schedule_alarm_button")
                        ) {
                            Text("From Schedule", maxLines = 1, softWrap = false)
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

        // Alarms Header + Select Multiple / Delete All
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val headerTitle = if (isolatedTag != null && activeAutoTagName != null) {
                        "$activeAutoTagName Alarms (${displayedAlarms.size})"
                    } else {
                        "Armed & Saved Alarms (${displayedAlarms.size})"
                    }
                    Text(
                        text = headerTitle,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (displayedAlarms.isNotEmpty() && !isAlarmSelectionMode) {
                            TextButton(
                                onClick = {
                                    haptics.tick()
                                    isAlarmSelectionMode = true
                                    selectedAlarmIds = emptySet()
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("alarm_select_multiple_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Checklist,
                                    contentDescription = "Select multiple alarms",
                                    modifier = Modifier.size(16.dp),
                                    tint = accentColor
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Select", color = accentColor, maxLines = 1, softWrap = false)
                            }
                        }
                        if (allAlarms.isNotEmpty()) {
                            TextButton(
                                onClick = {
                                    haptics.heavyAction()
                                    showDeleteAllAlarmsConfirm = true
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("alarm_delete_all_button")
                            ) {
                                Icon(
                                    Icons.Filled.DeleteSweep,
                                    contentDescription = "Delete all alarms",
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.error
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Delete All", color = MaterialTheme.colorScheme.error, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
                if (isAlarmSelectionMode && displayedAlarms.isNotEmpty()) {
                    BulkSelectionActionBar(
                        selectedCount = effectiveSelectedAlarms.size,
                        totalCount = displayedAlarms.size,
                        accentColor = accentColor,
                        onSelectAllToggle = {
                            haptics.tick()
                            selectedAlarmIds = if (effectiveSelectedAlarms.size >= displayedAlarms.size) {
                                emptySet()
                            } else {
                                validDisplayedAlarmIds
                            }
                        },
                        onDeleteSelected = {
                            if (effectiveSelectedAlarms.isNotEmpty()) {
                                haptics.heavyAction()
                                showDeleteSelectedAlarmsConfirm = true
                            }
                        },
                        onCancel = {
                            haptics.tick()
                            isAlarmSelectionMode = false
                            selectedAlarmIds = emptySet()
                        },
                        testTagPrefix = "alarm_bulk_select"
                    )
                }
                if (mutedOtherAlarmsCount > 0 && activeAutoTagName != null) {
                    Text(
                        text = "$mutedOtherAlarmsCount alarm(s) from other tags are stopped & hidden while ONLY $activeAutoTagName is active.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                if (displayedAlarms.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Text(
                                text = if (isolatedTag != null && activeAutoTagName != null) {
                                    "No alarms active for $activeAutoTagName yet. Tap \"Sync $activeAutoTagName\" to generate alarms for this tag only, or tap \"+ Alarm\"."
                                } else {
                                    "No alarms set yet. Tap \"Auto-Sync All\" to generate alarms from your schedules, or tap \"+ Alarm\"."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                    }
                } else {
                    items(displayedAlarms, key = { it.id }) { alarm ->
                        val alarmTagName = alarm.tagId.takeIf { it.isNotBlank() }
                            ?.let { BuiltInTags.displayName(it, customTags) }
                        val isSelected = isAlarmSelectionMode && alarm.id in selectedAlarmIds
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) {
                                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.22f)
                                } else {
                                    MaterialTheme.colorScheme.surface
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem()
                                .threeDDepthCard(
                                    accentColor = if (isSelected) MaterialTheme.colorScheme.error else accentColor,
                                    cornerRadius = 18.dp,
                                    elevation = if (alarm.enabled) 10.dp else 6.dp
                                )
                                .then(
                                    if (isSelected) {
                                        Modifier.border(
                                            width = 1.5.dp,
                                            color = MaterialTheme.colorScheme.error,
                                            shape = RoundedCornerShape(18.dp)
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .then(
                                    if (isAlarmSelectionMode) {
                                        Modifier.clickable {
                                            haptics.tick()
                                            selectedAlarmIds = if (isSelected) {
                                                selectedAlarmIds - alarm.id
                                            } else {
                                                selectedAlarmIds + alarm.id
                                            }
                                        }
                                    } else {
                                        Modifier
                                    }
                                )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                if (isAlarmSelectionMode) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = {
                                            haptics.tick()
                                            selectedAlarmIds = if (isSelected) {
                                                selectedAlarmIds - alarm.id
                                            } else {
                                                selectedAlarmIds + alarm.id
                                            }
                                        },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = MaterialTheme.colorScheme.error
                                        ),
                                        modifier = Modifier.testTag("select_alarm_checkbox_${alarm.id}")
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = formatTime12h(alarm.timeMinutes),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = if (alarm.enabled) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(alarm.label, style = MaterialTheme.typography.titleSmall)
                                    val badge = buildString {
                                        if (alarmTagName != null) append(alarmTagName)
                                        else if (alarm.fromSchedule) append("From Schedule")
                                        else append("Manual")
                                        if (alarm.repeatDaily) append(" • Daily")
                                    }
                                    Text(
                                        text = badge,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    val showCountdown = alarm.enabled && (
                                        alarm.tagId.isBlank() ||
                                            isolatedTag != null
                                        )
                                    Text(
                                        text = when {
                                            !alarm.enabled -> "Stopped"
                                            showCountdown -> ScheduledMultiTimerPlanner.alarmCountdownLabel(
                                                alarmTimeMinutes = alarm.timeMinutes,
                                                nowSecondsOfDay = nowSecondsOfDay
                                            )
                                            else -> "Armed (pick a single tag above to isolate)"
                                        },
                                        fontFamily = if (showCountdown) JetBrainsMonoFontFamily else null,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (showCountdown) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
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

    if (showDeleteSelectedAlarmsConfirm) {
        BulkDeleteConfirmDialog(
            title = "Delete ${effectiveSelectedAlarms.size} selected alarm${if (effectiveSelectedAlarms.size == 1) "" else "s"}?",
            message = "Selected alarms and reminders will be cancelled and permanently removed.",
            confirmLabel = "Delete (${effectiveSelectedAlarms.size})",
            onConfirm = {
                haptics.heavyAction()
                showDeleteSelectedAlarmsConfirm = false
                isAlarmSelectionMode = false
                selectedAlarmIds = emptySet()
                onDeleteSelectedAlarms(effectiveSelectedAlarms)
            },
            onDismiss = { showDeleteSelectedAlarmsConfirm = false },
            confirmTestTag = "confirm_delete_selected_alarms_button"
        )
    }

    if (showDeleteAllAlarmsConfirm) {
        val hasHiddenOtherTagAlarms = isolatedTag != null && allAlarms.size > displayedAlarms.size && displayedAlarms.isNotEmpty()
        BulkDeleteConfirmDialog(
            title = if (hasHiddenOtherTagAlarms && activeAutoTagName != null) {
                "Delete $activeAutoTagName alarms?"
            } else {
                "Delete all ${allAlarms.size} alarms?"
            },
            message = if (hasHiddenOtherTagAlarms && activeAutoTagName != null) {
                "Remove all ${displayedAlarms.size} alarm(s) for $activeAutoTagName, or clear every alarm across all tags."
            } else {
                "This will cancel and permanently remove all ${allAlarms.size} saved alarms and reminders."
            },
            confirmLabel = if (hasHiddenOtherTagAlarms && activeAutoTagName != null) {
                "Delete $activeAutoTagName (${displayedAlarms.size})"
            } else {
                "Delete All (${allAlarms.size})"
            },
            onConfirm = {
                haptics.heavyAction()
                showDeleteAllAlarmsConfirm = false
                isAlarmSelectionMode = false
                selectedAlarmIds = emptySet()
                if (hasHiddenOtherTagAlarms) {
                    onDeleteSelectedAlarms(displayedAlarms)
                } else {
                    onDeleteAllAlarms()
                }
            },
            onDismiss = { showDeleteAllAlarmsConfirm = false },
            secondaryDestructiveLabel = if (hasHiddenOtherTagAlarms) {
                "Delete ALL Alarms (${allAlarms.size})"
            } else {
                null
            },
            onSecondaryDestructive = if (hasHiddenOtherTagAlarms) {
                {
                    haptics.heavyAction()
                    showDeleteAllAlarmsConfirm = false
                    isAlarmSelectionMode = false
                    selectedAlarmIds = emptySet()
                    onDeleteAllAlarms()
                }
            } else {
                null
            },
            confirmTestTag = "confirm_delete_all_alarms_button"
        )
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
    onSetTimersBatchSelection: (List<TimerItem>, Boolean) -> Unit = { _, _ -> },
    onStartSingleTimer: (TimerItem) -> Unit,
    onLaunchSelectedTimersOneClick: () -> Unit,
    onLaunchAllTimersOneClick: () -> Unit,
    onDeleteTimer: (TimerItem) -> Unit,
    onDeleteSelectedTimers: (List<TimerItem>) -> Unit = {},
    onDeleteAllTimers: (List<TimerItem>, String) -> Unit = { _, _ -> },
    onToggleActiveTimerPause: (String) -> Unit,
    onAddMinuteToActiveTimer: (String) -> Unit,
    onResetActiveTimer: (String) -> Unit,
    onDismissActiveTimer: (String) -> Unit,
    onDismissAllActiveTimers: () -> Unit = {},
    onStopRinging: () -> Unit,
    onTestTimerRing: () -> Unit,
    onSetAutoStartForTag: (tagId: String?, enabled: Boolean) -> Unit,
    onSelectExclusiveActiveTag: (String?) -> Unit,
    onToggleIsolateOtherTags: (Boolean) -> Unit,
    onTurnOffOtherTagsScheduledTimers: () -> Unit,
    hardwareButtonDismissEnabled: Boolean,
    persistentScreenAlertEnabled: Boolean,
    canUseFullScreenIntent: Boolean,
    onToggleHardwareButtonDismiss: (Boolean) -> Unit,
    onTogglePersistentScreenAlert: (Boolean) -> Unit,
    onOpenFullScreenIntentSettings: () -> Unit,
    pomodoroState: PomodoroSessionState,
    onTogglePomodoroStartPause: () -> Unit,
    onResetPomodoroPhase: () -> Unit,
    onSkipPomodoroPhase: () -> Unit,
    onAddMinutesToPomodoro: (Int) -> Unit,
    onSelectPomodoroPreset: (PomodoroPreset) -> Unit,
    onSelectClassForPomodoro: (ScheduleItem, Boolean) -> Unit,
    onMarkPomodoroClassDone: () -> Unit
) {
    val sectionColors = LocalSectionColors.current
    var showDeleteSelectedTimersConfirm by remember { mutableStateOf(false) }
    var showDeleteAllTimersConfirm by remember { mutableStateOf(false) }
    val timers = (timersState as? UiState.Success)?.data.orEmpty()
    val isolatedTag = if (isolateOtherTags) autoStartTagId?.takeIf { it.isNotBlank() } else null
    // In "All Tags" view when Single-Tag Mode is active, strictly scope to the single active tag only
    val effectiveTagFilter = selectedTimerTagId ?: isolatedTag
    val sortedTimers = remember(timers, schedules, customTags, effectiveTagFilter) {
        ScheduledMultiTimerPlanner.filterTimersByTag(
            timers = timers,
            schedules = schedules,
            customTags = customTags,
            tagFilter = effectiveTagFilter
        )
    }
    val todayKey = remember(nowSecondsOfDay / 60L) { todayDateKey() }
    val isAutoStartActiveForSelectedTag = remember(autoStartTagId, selectedTimerTagId, customTags) {
        !selectedTimerTagId.isNullOrBlank() &&
            !autoStartTagId.isNullOrBlank() &&
            ScheduledMultiTimerPlanner.matchesTag(autoStartTagId, selectedTimerTagId, customTags)
    }
    val isEffectiveTimelineRunning = isAutoStartActiveForSelectedTag || (selectedTimerTagId == null && isolatedTag != null)
    val activeAutoTagName = remember(autoStartTagId, customTags) {
        autoStartTagId?.takeIf { it.isNotBlank() }?.let { BuiltInTags.displayName(it, customTags) }
    }
    val scheduledTimeline = remember(timers, schedules, customTags, todayKey, effectiveTagFilter) {
        ScheduledMultiTimerPlanner.buildScheduledTimeline(
            timers = timers,
            schedules = schedules,
            includeUnlinkedSchedules = true,
            nowEpochMillis = System.currentTimeMillis(),
            todayKey = todayKey,
            tagFilter = effectiveTagFilter,
            customTags = customTags
        )
    }
    val timelinePartition = remember(
        scheduledTimeline,
        activeTimers,
        nowSecondsOfDay / 15L,
        isEffectiveTimelineRunning,
        autoStartMinStartSeconds
    ) {
        ScheduledMultiTimerPlanner.partitionTimelineForDisplay(
            timeline = scheduledTimeline,
            activeTimers = activeTimers,
            nowSecondsOfDay = nowSecondsOfDay,
            minStartSecondsOfDay = if (isEffectiveTimelineRunning) autoStartMinStartSeconds else null
        )
    }
    val displayedActiveTimers = remember(activeTimers, effectiveTagFilter, customTags) {
        if (effectiveTagFilter.isNullOrBlank()) {
            activeTimers
        } else {
            // Strictly show ONLY active/waiting timers for the selected/active tag (never mix other tags in)
            activeTimers.filter { run ->
                run.tagId.isNotBlank() &&
                    ScheduledMultiTimerPlanner.matchesTag(run.tagId, effectiveTagFilter, customTags)
            }
        }
    }
    val otherTagRunningTimers = remember(activeTimers, effectiveTagFilter, customTags) {
        if (effectiveTagFilter.isNullOrBlank()) {
            emptyList()
        } else {
            activeTimers.filter { run ->
                run.running && !run.finished &&
                    !ScheduledMultiTimerPlanner.matchesTag(run.tagId, effectiveTagFilter, customTags)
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
        // Dedicated Pomodoro Study Timer Widget integrated with scheduled classes
        item(key = "clock_pomodoro_study_widget") {
            PomodoroStudyWidgetCard(
                pomodoroState = pomodoroState,
                schedules = schedules,
                customTags = customTags,
                accentColor = accentColor,
                onToggleStartPause = onTogglePomodoroStartPause,
                onResetPhase = onResetPomodoroPhase,
                onSkipPhase = onSkipPomodoroPhase,
                onAddMinutes = onAddMinutesToPomodoro,
                onSelectPreset = onSelectPomodoroPreset,
                onSelectClass = onSelectClassForPomodoro,
                onMarkClassDone = onMarkPomodoroClassDone,
                collapsible = true,
                initiallyExpanded = true
            )
        }

        // Master Single-Tag Focus Picker: choose which ONE tag runs (every other tag stays completely Stopped)
        item {
            SingleActiveTagFocusCard(
                customTags = customTags,
                schedules = schedules,
                activeAutoTagId = autoStartTagId,
                accentColor = accentColor,
                onSelectExclusiveActiveTag = onSelectExclusiveActiveTag,
                onTurnOffOtherTagsScheduledTimers = onTurnOffOtherTagsScheduledTimers
            )
        }

        // Per-Tag Multi-Timer Switcher (College, Vacation, Call List, Custom Tags, All Tags overview)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Browse Tag Workspace",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val hasActiveAutoTag = !autoStartTagId.isNullOrBlank()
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
                        val hasAuto = hasActiveAutoTag &&
                            ScheduledMultiTimerPlanner.matchesTag(autoStartTagId.orEmpty(), tagId, customTags)
                        val chipText = if (count > 0) "$label ($count)" else label
                        TimerTagChip(
                            label = chipText,
                            selected = selectedTimerTagId == tagId,
                            dotColor = dotColor,
                            isActiveSession = hasAuto,
                            isDimmed = hasActiveAutoTag && !hasAuto,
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
                        val hasAuto = hasActiveAutoTag &&
                            ScheduledMultiTimerPlanner.matchesTag(autoStartTagId.orEmpty(), tag.id, customTags)
                        val tagColor = NamedColorPalette.resolve(tag.colorName).color
                        val chipText = if (count > 0) "${tag.name} ($count)" else tag.name
                        TimerTagChip(
                            label = chipText,
                            selected = selectedTimerTagId == tag.id,
                            dotColor = tagColor,
                            isActiveSession = hasAuto,
                            isDimmed = hasActiveAutoTag && !hasAuto,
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
                        isDimmed = hasActiveAutoTag,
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = headerText,
                        style = MaterialTheme.typography.titleMedium,
                        color = accentColor,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (displayedActiveTimers.size > 1) {
                        TextButton(
                            onClick = {
                                haptics.heavyAction()
                                onDismissAllActiveTimers()
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("clear_all_active_timers_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteSweep,
                                contentDescription = "Stop and clear all active timers",
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.error
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Clear All", color = MaterialTheme.colorScheme.error, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
            items(displayedActiveTimers, key = { it.runId }) { run ->
                val baseAlertId = ScheduledMultiTimerPlanner.alertIdFor(run)
                val isThisRunRinging = ringingAlert?.alertId == baseAlertId ||
                    ringingAlert?.alertId == ScheduledMultiTimerPlanner.startAlertIdFor(baseAlertId)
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
                        .animateItem()
                        .threeDDepthCard(
                            accentColor = borderColor,
                            cornerRadius = 20.dp,
                            elevation = if (isThisRunRinging || run.running) 14.dp else 9.dp,
                            floating = run.running && !run.finished,
                            specularSweep = isThisRunRinging || (run.running && !run.finished)
                        )
                        .border(
                            width = if (isThisRunRinging) 2.dp else 1.5.dp,
                            color = borderColor,
                            shape = RoundedCornerShape(20.dp)
                        )
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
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
                                run.running -> "Running • ${formatDurationCompact(run.totalSeconds)} total"
                                else -> "Paused • ${formatDurationCompact(run.totalSeconds)} total"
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

                        Spacer(Modifier.height(12.dp))
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            ActiveTimerCircularDisplay(
                                run = run,
                                accentColor = accentColor,
                                isRinging = isThisRunRinging
                            )
                        }
                        Spacer(Modifier.height(12.dp))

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
                    .threeDDepthCard(accentColor = accentColor, cornerRadius = 20.dp, elevation = 11.dp)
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
                                            .padding(end = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "Only Run Active Tag",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = if (isolateOtherTags) Color(0xFF10B981).copy(alpha = 0.16f)
                                                else MaterialTheme.colorScheme.error.copy(alpha = 0.16f)
                                            ) {
                                                Text(
                                                    text = if (isolateOtherTags) "LOCKED" else "OFF",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isolateOtherTags) Color(0xFF10B981) else MaterialTheme.colorScheme.error,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = if (isolateOtherTags) {
                                                "Blocks all other tags' timers, alarms & background alerts so only the active tag runs."
                                            } else {
                                                "Other tags' timers & alerts are NOT blocked. Turn ON to isolate a single tag."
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
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error
                                    ),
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
                                        text = if (activeAutoTagName != null) {
                                            "Stop All Other Tags Now"
                                        } else {
                                            "Stop ALL Timers & Alerts Now"
                                        },
                                        fontWeight = FontWeight.SemiBold,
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
                        val timelineScopeLabel = if (selectedTimerTagId == null && activeAutoTagName != null && isolateOtherTags) {
                            activeAutoTagName
                        } else {
                            selectedTagName
                        }
                        var showStoppedSchedules by remember(selectedTimerTagId, isEffectiveTimelineRunning) {
                            mutableStateOf(false)
                        }

                        if (!isEffectiveTimelineRunning) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(
                                        width = 1.dp,
                                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.35f),
                                        shape = RoundedCornerShape(14.dp)
                                    )
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.NotificationsOff,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "$timelineScopeLabel Timers Are STOPPED",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                    Text(
                                        text = if (activeAutoTagName != null) {
                                            "Only $activeAutoTagName is running. None of these ${scheduledTimeline.size} schedule(s) will start, count down, or ring."
                                        } else {
                                            "Auto-Start is OFF. None of these ${scheduledTimeline.size} schedule(s) will start, count down, or ring."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    TextButton(
                                        onClick = { showStoppedSchedules = !showStoppedSchedules },
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                                        modifier = Modifier.testTag("toggle_stopped_schedules_button")
                                    ) {
                                        Text(
                                            text = if (showStoppedSchedules) {
                                                "Hide stopped schedules"
                                            } else {
                                                "View ${scheduledTimeline.size} stopped schedule(s)"
                                            },
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                    if (showStoppedSchedules) {
                                        scheduledTimeline.take(6).forEachIndexed { idx, entry ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "#${idx + 1}  ${formatTime12h(entry.timeMinutes)}  ${entry.label}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .padding(end = 8.dp)
                                                )
                                                Text(
                                                    text = "Stopped",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.error,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                        if (scheduledTimeline.size > 6) {
                                            Text(
                                                text = "+${scheduledTimeline.size - 6} more stopped schedule(s)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                            text = if (upcomingList.isEmpty()) {
                                                "$timelineScopeLabel • All ${skippedList.size} earlier schedules passed today"
                                            } else {
                                                "$timelineScopeLabel Active Auto-Start (${upcomingList.size} upcoming)"
                                            },
                                            style = MaterialTheme.typography.labelLarge,
                                            color = accentColor
                                        )
                                    }
                                    upcomingList.take(4).forEachIndexed { idx, entry ->
                                        val isRunningNow = activeTimers.any {
                                            !it.finished && it.running && it.scheduleId == entry.scheduleId
                                        }
                                        val isWaitingArmed = activeTimers.any {
                                            !it.finished && it.waitingForSchedule && it.scheduleId == entry.scheduleId
                                        }
                                        val statusText = ScheduledMultiTimerPlanner.scheduleDisplayStatus(
                                            entryTagId = entry.tagId,
                                            timeMinutes = entry.timeMinutes,
                                            durationSeconds = entry.durationSeconds,
                                            nowSecondsOfDay = nowSecondsOfDay,
                                            isRunningNow = isRunningNow,
                                            isWaitingCardArmed = isWaitingArmed,
                                            activeAutoStartTagId = autoStartTagId,
                                            customTags = customTags
                                        )
                                        val isCountingDown = statusText.startsWith("Starts in") || statusText == "Active slot now"
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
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
                                                }
                                                Text(
                                                    text = statusText,
                                                    fontFamily = if (isCountingDown) JetBrainsMonoFontFamily else null,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = when {
                                                        isRunningNow -> Color(0xFF10B981)
                                                        isCountingDown -> accentColor
                                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                            Text(
                                                text = entry.label,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(start = 24.dp)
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
                            text = "Run Selected ($selectedCount)",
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
                            text = when {
                                ringingAlert?.isAudioRinging == true -> "Stop Ringing & Vibration"
                                ringingAlert != null -> "Dismiss Pinned Alert"
                                else -> "Test Ring & Vibration"
                            },
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    QuickStopAndAlertControlsCard(
                        accentColor = accentColor,
                        hardwareButtonDismissEnabled = hardwareButtonDismissEnabled,
                        persistentScreenAlertEnabled = persistentScreenAlertEnabled,
                        canUseFullScreenIntent = canUseFullScreenIntent,
                        onToggleHardwareButtonDismiss = onToggleHardwareButtonDismiss,
                        onTogglePersistentScreenAlert = onTogglePersistentScreenAlert,
                        onOpenFullScreenIntentSettings = onOpenFullScreenIntentSettings
                    )
                }
            }
        }

        // Custom Audio Synthesizer & Haptic Vibration Pattern Studio (Expanded in Multi-Timer Tab)
        item {
            AudioSynthStudioCard(
                accentColor = accentColor,
                initiallyExpanded = true
            )
        }

        item {
            val savedTitle = if (selectedTimerTagId != null) {
                "$selectedTagName Saved Timers (${sortedTimers.size})"
            } else {
                "Saved Timers (${sortedTimers.size})"
            }
            val selectedSavedTimers = sortedTimers.filter { it.selectedForBatch }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = savedTitle,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (timers.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                haptics.heavyAction()
                                showDeleteAllTimersConfirm = true
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("delete_all_timers_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteSweep,
                                contentDescription = "Delete all saved timers",
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.error
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Delete All", color = MaterialTheme.colorScheme.error, maxLines = 1, softWrap = false)
                        }
                    }
                }
                if (sortedTimers.isNotEmpty()) {
                    BulkSelectionActionBar(
                        selectedCount = selectedSavedTimers.size,
                        totalCount = sortedTimers.size,
                        accentColor = accentColor,
                        onSelectAllToggle = {
                            haptics.tick()
                            val selectAll = selectedSavedTimers.size < sortedTimers.size
                            onSetTimersBatchSelection(sortedTimers, selectAll)
                        },
                        onDeleteSelected = {
                            if (selectedSavedTimers.isNotEmpty()) {
                                haptics.heavyAction()
                                showDeleteSelectedTimersConfirm = true
                            }
                        },
                        onCancel = null,
                        testTagPrefix = "timer_bulk_select"
                    )
                }
            }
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
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier
                                .fillMaxWidth()
                                .threeDDepthCard(accentColor = accentColor, cornerRadius = 18.dp, elevation = 8.dp)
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
                        val resolvedTimerTag = remember(timer, schedules, customTags) {
                            linkedSchedule?.tagId?.takeIf { it.isNotBlank() }
                                ?: ScheduledMultiTimerPlanner.resolveTimerTagId(timer, schedules, customTags)
                        }
                        val isRunningNow = linkedSchedule != null && activeTimers.any {
                            !it.finished && it.running && it.scheduleId == linkedSchedule.id
                        }
                        val isTimerDimmedInactive = !autoStartTagId.isNullOrBlank() &&
                            !resolvedTimerTag.isNullOrBlank() &&
                            !ScheduledMultiTimerPlanner.matchesTag(resolvedTimerTag, autoStartTagId, customTags)
                        val activeCardTheme = LocalActiveCardTheme.current
                        val isDarkSurface = MaterialTheme.colorScheme.surface.luminance() < 0.5f
                        val useCustomCardTheme = !isTimerDimmedInactive && isRunningNow && activeCardTheme.isCustomMaterial
                        val cardTextColor = if (useCustomCardTheme) activeCardTheme.readableTextColor(isDarkSurface) else MaterialTheme.colorScheme.onSurface
                        val cardMutedColor = if (useCustomCardTheme) activeCardTheme.mutedTextColor(isDarkSurface) else MaterialTheme.colorScheme.onSurfaceVariant
                        val cardAccent = when {
                            isTimerDimmedInactive -> MaterialTheme.colorScheme.onSurfaceVariant
                            useCustomCardTheme -> activeCardTheme.primaryAccent(isDarkSurface)
                            else -> accentColor
                        }
                        val cardHighlightText = if (useCustomCardTheme) cardTextColor else cardAccent
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (useCustomCardTheme) Color.Transparent else MaterialTheme.colorScheme.surface,
                                contentColor = cardTextColor
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem()
                                .alpha(if (isTimerDimmedInactive) 0.46f else 1f)
                                .threeDDepthCard(
                                    accentColor = if (useCustomCardTheme) cardAccent else if (isRunningNow) Color(0xFF10B981) else cardAccent,
                                    cornerRadius = 18.dp,
                                    elevation = if (isRunningNow) 14.dp else 9.dp,
                                    floating = isRunningNow,
                                    specularSweep = isRunningNow && !useCustomCardTheme
                                )
                                .activeScheduleCardMaterial(
                                    preset = activeCardTheme,
                                    isActive = useCustomCardTheme,
                                    darkTheme = isDarkSurface,
                                    cornerRadius = 18.dp,
                                    animateSheen = true
                                )
                                .then(
                                    if (isRunningNow && !useCustomCardTheme) {
                                        Modifier.border(
                                            width = 1.5.dp,
                                            color = Color(0xFF10B981),
                                            shape = RoundedCornerShape(18.dp)
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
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
                                    colors = CheckboxDefaults.colors(checkedColor = cardAccent)
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = timer.label,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = cardTextColor,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (isRunningNow) {
                                            ActiveSessionBadge(
                                                compact = true,
                                                testTagName = "saved_timer_active_badge_${timer.id}"
                                            )
                                        }
                                    }
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (linkedSchedule != null) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = when {
                                                    isTimerDimmedInactive -> MaterialTheme.colorScheme.surfaceVariant
                                                    useCustomCardTheme && cardTextColor.luminance() > 0.5f -> Color.White.copy(alpha = 0.16f)
                                                    useCustomCardTheme -> Color.Black.copy(alpha = 0.08f)
                                                    else -> accentColor.copy(alpha = 0.14f)
                                                }
                                            ) {
                                                Text(
                                                    text = formatTime12h(linkedSchedule.timeMinutes),
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = cardHighlightText,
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
                                            color = cardHighlightText,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        if (timer.groupName.isNotBlank()) {
                                            Text(
                                                text = "• ${timer.groupName}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = cardMutedColor,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (linkedSchedule != null && linkedSchedule.enabled) {
                                        val isWaitingArmed = activeTimers.any {
                                            !it.finished && it.waitingForSchedule && it.scheduleId == linkedSchedule.id
                                        }
                                        val statusLabel = ScheduledMultiTimerPlanner.scheduleDisplayStatus(
                                            entryTagId = linkedSchedule.tagId,
                                            timeMinutes = linkedSchedule.timeMinutes,
                                            durationSeconds = timer.durationSeconds,
                                            nowSecondsOfDay = nowSecondsOfDay,
                                            isRunningNow = isRunningNow,
                                            isWaitingCardArmed = isWaitingArmed,
                                            activeAutoStartTagId = autoStartTagId,
                                            customTags = customTags
                                        )
                                        val isCountingDown = statusLabel.startsWith("Starts in") || statusLabel == "Active slot now"
                                        Text(
                                            text = statusLabel,
                                            fontFamily = if (isCountingDown) JetBrainsMonoFontFamily else null,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = when {
                                                useCustomCardTheme -> cardHighlightText
                                                isRunningNow -> Color(0xFF10B981)
                                                isCountingDown -> accentColor
                                                else -> cardMutedColor
                                            }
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
                                        .background(
                                            if (useCustomCardTheme && cardTextColor.luminance() > 0.5f) {
                                                Color.White.copy(alpha = 0.20f)
                                            } else {
                                                cardAccent.copy(alpha = 0.16f)
                                            }
                                        )
                                ) {
                                    Icon(
                                        Icons.Filled.PlayArrow,
                                        contentDescription = "Start timer now",
                                        tint = cardHighlightText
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

    if (showDeleteSelectedTimersConfirm) {
        val selectedSavedTimers = sortedTimers.filter { it.selectedForBatch }
        BulkDeleteConfirmDialog(
            title = "Delete ${selectedSavedTimers.size} selected timer${if (selectedSavedTimers.size == 1) "" else "s"}?",
            message = "The checked saved timers will be permanently removed and any active countdowns for them will stop.",
            confirmLabel = "Delete (${selectedSavedTimers.size})",
            onConfirm = {
                haptics.heavyAction()
                showDeleteSelectedTimersConfirm = false
                onDeleteSelectedTimers(selectedSavedTimers)
            },
            onDismiss = { showDeleteSelectedTimersConfirm = false },
            confirmTestTag = "confirm_delete_selected_timers_button"
        )
    }

    if (showDeleteAllTimersConfirm) {
        val scopedTimers = if (sortedTimers.isNotEmpty()) sortedTimers else timers
        val hasOtherTagTimers = sortedTimers.isNotEmpty() && timers.size > sortedTimers.size
        val scopeLabel = if (selectedTimerTagId != null && sortedTimers.isNotEmpty()) selectedTagName else "All Timers"
        BulkDeleteConfirmDialog(
            title = if (hasOtherTagTimers) {
                "Delete all $selectedTagName timers?"
            } else {
                "Delete all ${scopedTimers.size} saved timers?"
            },
            message = if (hasOtherTagTimers) {
                "Remove all ${sortedTimers.size} timer(s) in $selectedTagName, or clear every saved timer across all tags."
            } else {
                "This will permanently remove all ${scopedTimers.size} saved timers and stop their active countdowns."
            },
            confirmLabel = if (hasOtherTagTimers) {
                "Delete $selectedTagName (${sortedTimers.size})"
            } else {
                "Delete All (${scopedTimers.size})"
            },
            onConfirm = {
                haptics.heavyAction()
                showDeleteAllTimersConfirm = false
                onDeleteAllTimers(scopedTimers, scopeLabel)
            },
            onDismiss = { showDeleteAllTimersConfirm = false },
            secondaryDestructiveLabel = if (hasOtherTagTimers) {
                "Delete ALL Timers (${timers.size})"
            } else {
                null
            },
            onSecondaryDestructive = if (hasOtherTagTimers) {
                {
                    haptics.heavyAction()
                    showDeleteAllTimersConfirm = false
                    onDeleteAllTimers(timers, "All Tags")
                }
            } else {
                null
            },
            confirmTestTag = "confirm_delete_all_timers_button"
        )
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
private fun SingleActiveTagFocusCard(
    customTags: List<CustomTag>,
    schedules: List<ScheduleItem>,
    activeAutoTagId: String?,
    accentColor: Color,
    onSelectExclusiveActiveTag: (String?) -> Unit,
    onTurnOffOtherTagsScheduledTimers: () -> Unit
) {
    val sectionColors = LocalSectionColors.current
    val haptics = rememberChronoHaptics()
    val activeTagName = remember(activeAutoTagId, customTags) {
        activeAutoTagId?.takeIf { it.isNotBlank() }?.let { BuiltInTags.displayName(it, customTags) }
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .threeDDepthCard(accentColor = accentColor, cornerRadius = 20.dp, elevation = 11.dp, specularSweep = activeTagName != null)
            .border(
                width = 1.5.dp,
                color = if (activeTagName != null) accentColor.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(20.dp)
            )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Active Single Tag Only",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (activeTagName != null) Color(0xFF10B981).copy(alpha = 0.16f)
                    else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = if (activeTagName != null) "ONLY $activeTagName ON" else "ALL STOPPED",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (activeTagName != null) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Text(
                text = if (activeTagName != null) {
                    "Only $activeTagName schedules, timers & alarms run and count down. Every other tag is completely stopped."
                } else {
                    "All schedule tags are stopped. Pick ONE tag below to run only its timers & upcoming alarms."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val hasActiveSession = !activeAutoTagId.isNullOrBlank()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TimerTagChip(
                    label = "All Off",
                    selected = !hasActiveSession,
                    dotColor = MaterialTheme.colorScheme.error,
                    isDimmed = hasActiveSession,
                    testTagName = "exclusive_tag_chip_none",
                    onClick = {
                        haptics.toggle(false)
                        onSelectExclusiveActiveTag(null)
                    }
                )
                val builtInEntries = listOf(
                    Triple(BuiltInTags.COLLEGE, "College", sectionColors.college),
                    Triple(BuiltInTags.VACATION, "Vacation", sectionColors.vacation),
                    Triple(BuiltInTags.CALL_LIST, "Call List", sectionColors.tags)
                )
                builtInEntries.forEach { (tagId, label, dotColor) ->
                    val isSelected = hasActiveSession &&
                        ScheduledMultiTimerPlanner.matchesTag(activeAutoTagId.orEmpty(), tagId, customTags)
                    val count = schedules.count {
                        it.enabled && !it.isExpired() &&
                            ScheduledMultiTimerPlanner.matchesTag(it.tagId, tagId, customTags)
                    }
                    TimerTagChip(
                        label = if (count > 0) "$label ($count)" else label,
                        selected = isSelected,
                        dotColor = dotColor,
                        isActiveSession = isSelected,
                        isDimmed = hasActiveSession && !isSelected,
                        testTagName = "exclusive_tag_chip_$tagId",
                        onClick = {
                            haptics.toggle(true)
                            onSelectExclusiveActiveTag(tagId)
                        }
                    )
                }
                customTags.forEach { tag ->
                    val isSelected = hasActiveSession &&
                        ScheduledMultiTimerPlanner.matchesTag(activeAutoTagId.orEmpty(), tag.id, customTags)
                    val count = schedules.count {
                        it.enabled && !it.isExpired() &&
                            ScheduledMultiTimerPlanner.matchesTag(it.tagId, tag.id, customTags)
                    }
                    val tagColor = NamedColorPalette.resolve(tag.colorName).color
                    TimerTagChip(
                        label = if (count > 0) "${tag.name} ($count)" else tag.name,
                        selected = isSelected,
                        dotColor = tagColor,
                        isActiveSession = isSelected,
                        isDimmed = hasActiveSession && !isSelected,
                        testTagName = "exclusive_tag_chip_${tag.id}",
                        onClick = {
                            haptics.toggle(true)
                            onSelectExclusiveActiveTag(tag.id)
                        }
                    )
                }
            }
            Button(
                onClick = {
                    haptics.heavyAction()
                    onTurnOffOtherTagsScheduledTimers()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("quick_stop_other_tags_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.NotificationsOff,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (activeTagName != null) {
                        "Stop All Other Tags Now"
                    } else {
                        "Stop ALL Timers & Alerts Now"
                    },
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun TimerTagChip(
    label: String,
    selected: Boolean,
    dotColor: Color,
    isActiveSession: Boolean = false,
    isDimmed: Boolean = false,
    testTagName: String,
    onClick: () -> Unit
) {
    val activeEmerald = Color(0xFF10B981)
    val chipAlpha = when {
        isActiveSession -> 1f
        isDimmed && !selected -> 0.48f
        isDimmed && selected -> 0.85f
        else -> 1f
    }
    FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = Modifier
            .alpha(chipAlpha)
            .testTag(testTagName),
        border = if (isActiveSession) {
            BorderStroke(1.5.dp, activeEmerald)
        } else {
            FilterChipDefaults.filterChipBorder(enabled = true, selected = selected)
        },
        leadingIcon = {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(if (isActiveSession) activeEmerald else dotColor)
            )
        },
        label = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = label,
                    maxLines = 1,
                    softWrap = false,
                    fontWeight = if (selected || isActiveSession) FontWeight.Bold else FontWeight.Medium
                )
                if (isActiveSession) {
                    ActiveSessionBadge(
                        compact = true,
                        testTagName = "${testTagName}_active_badge"
                    )
                }
            }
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

@Composable
internal fun QuickStopAndAlertControlsCard(
    accentColor: Color,
    hardwareButtonDismissEnabled: Boolean,
    persistentScreenAlertEnabled: Boolean,
    canUseFullScreenIntent: Boolean,
    onToggleHardwareButtonDismiss: (Boolean) -> Unit,
    onTogglePersistentScreenAlert: (Boolean) -> Unit,
    onOpenFullScreenIntentSettings: () -> Unit
) {
    val haptics = rememberChronoHaptics()
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .threeDDepthCard(accentColor = accentColor, cornerRadius = 18.dp, elevation = 10.dp)
            .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeDown,
                        contentDescription = null,
                        tint = accentColor
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Volume Button Stops Alert",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Click Volume Down (or Up) to stop ringing and clear the alert immediately",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = hardwareButtonDismissEnabled,
                    onCheckedChange = {
                        haptics.toggle(it)
                        onToggleHardwareButtonDismiss(it)
                    },
                    modifier = Modifier.testTag("hardware_button_dismiss_switch"),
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.NotificationsActive,
                        contentDescription = null,
                        tint = accentColor
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Pin Alert On Screen",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Pop alert out right when timers/alarms fire and keep it visible until removed",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = persistentScreenAlertEnabled,
                    onCheckedChange = {
                        haptics.toggle(it)
                        onTogglePersistentScreenAlert(it)
                    },
                    modifier = Modifier.testTag("persistent_screen_alert_switch"),
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = accentColor,
                        checkedThumbColor = NamedColorPalette.onColorFor(accentColor)
                    )
                )
            }

            if (persistentScreenAlertEnabled && !canUseFullScreenIntent) {
                TextButton(
                    onClick = {
                        haptics.confirm()
                        onOpenFullScreenIntentSettings()
                    },
                    modifier = Modifier.testTag("allow_fullscreen_intent_button")
                ) {
                    Text(
                        text = "Allow Full-Screen Popups when phone is locked",
                        color = accentColor
                    )
                }
            }
        }
    }
}

