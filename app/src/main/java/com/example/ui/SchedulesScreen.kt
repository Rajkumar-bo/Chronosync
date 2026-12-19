package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AlarmAdd
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BeachAccess
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.ScheduleSend
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.BuiltInTags
import com.example.data.CustomTag
import com.example.data.ScheduleDraft
import com.example.data.ScheduleItem
import com.example.data.ScheduleWeekday
import com.example.data.UiState
import com.example.data.formatTime12h
import com.example.data.normalizeRepeatDays
import com.example.data.todayWeekdayIso
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalActiveCardTheme
import com.example.ui.theme.LocalSectionColors
import com.example.ui.theme.NamedColorPalette
import com.example.ui.theme.activeScheduleCardMaterial
import com.example.viewmodel.AiConflictResolutionOption
import com.example.viewmodel.ConflictResolutionUiState
import com.example.viewmodel.PomodoroPreset
import com.example.viewmodel.PomodoroSessionState
import com.example.viewmodel.ScheduleChangeHistoryEntry
import com.example.viewmodel.ScheduleConflictDetector
import com.example.viewmodel.ScheduleConflictReport
import com.example.viewmodel.ScheduledMultiTimerPlanner
import com.example.viewmodel.SkippedClassShiftPlan
import com.example.viewmodel.TagSuggestionUiState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SchedulesScreen(
    selectedTagId: String,
    onSelectTag: (String) -> Unit,
    schedulesState: UiState<List<ScheduleItem>>,
    customTagsState: UiState<List<CustomTag>>,
    runningSessionTagId: String? = null,
    activeRunningScheduleIds: Set<String> = emptySet(),
    onAddSchedule: (ScheduleDraft) -> Unit,
    onBulkAddSchedules: (List<ScheduleDraft>) -> Unit,
    onUpdateSchedule: (
        id: String,
        title: String,
        notes: String,
        tagId: String,
        timeMinutes: Long,
        durationMinutes: Long,
        enabled: Boolean,
        autoAlarm: Boolean,
        autoTimer: Boolean,
        permanent: Boolean,
        tempDurationHours: Long,
        repeatDays: List<Int>?
    ) -> Unit,
    onToggleEnabled: (ScheduleItem) -> Unit,
    onToggleCompletedToday: (ScheduleItem) -> Unit,
    onMoveUp: (ScheduleItem, List<ScheduleItem>) -> Unit,
    onMoveDown: (ScheduleItem, List<ScheduleItem>) -> Unit,
    onDeleteOne: (ScheduleItem) -> Unit,
    onDeleteSelected: (List<ScheduleItem>) -> Unit = {},
    onDeleteAllInTag: (String, String) -> Unit,
    onDeleteAllEverywhere: () -> Unit = {},
    onSetAlarmFromSchedule: (ScheduleItem) -> Unit,
    onSetTimerFromSchedule: (ScheduleItem) -> Unit,
    onOpenTagMultiTimer: (String) -> Unit = {},
    onCreateCustomTag: (name: String, colorName: String, permanent: Boolean, durationHours: Long) -> Unit,
    onDeleteCustomTag: (CustomTag) -> Unit,
    onOpenExport: () -> Unit,
    tagSuggestionState: TagSuggestionUiState,
    onRequestAiTagSuggestion: (title: String, notes: String) -> Unit,
    onClearAiTagSuggestion: () -> Unit,
    onCreateSuggestedCustomTag: (name: String, colorName: String, onCreated: (String) -> Unit) -> Unit,
    darkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
    onScrollDownHideBars: () -> Unit = {},
    conflictResolutionState: ConflictResolutionUiState = ConflictResolutionUiState.Idle,
    onAnalyzeConflictsWithAi: (List<ScheduleItem>, ScheduleConflictReport, Int, Int) -> Unit = { _, _, _, _ -> },
    onClearConflictResolution: () -> Unit = {},
    onApplyConflictOption: (AiConflictResolutionOption, Boolean) -> Unit = { _, _ -> },
    pomodoroState: PomodoroSessionState = PomodoroSessionState(),
    onTogglePomodoroStartPause: () -> Unit = {},
    onResetPomodoroPhase: () -> Unit = {},
    onSkipPomodoroPhase: () -> Unit = {},
    onAddMinutesToPomodoro: (Int) -> Unit = {},
    onSelectPomodoroPreset: (PomodoroPreset) -> Unit = {},
    onSelectClassForPomodoro: (ScheduleItem, Boolean) -> Unit = { _, _ -> },
    onMarkPomodoroClassDone: () -> Unit = {},
    scheduleChangeHistory: List<ScheduleChangeHistoryEntry> = emptyList(),
    onRestoreScheduleHistoryEntry: (ScheduleChangeHistoryEntry) -> Unit = {},
    onClearScheduleChangeHistory: () -> Unit = {},
    onApplySkippedHealthyShift: (SkippedClassShiftPlan) -> Unit = {},
    onOpenAiThemeDialog: () -> Unit = {},
    onOpenGlobalUndo: () -> Unit = {},
    undoCount: Int = 0
) {
    val context = LocalContext.current
    val sectionColors = LocalSectionColors.current
    val haptics = rememberChronoHaptics()
    val customTags = (customTagsState as? UiState.Success)?.data.orEmpty()
    val allSchedules = (schedulesState as? UiState.Success)?.data.orEmpty()
    val orphanTags = remember(allSchedules, customTags) {
        extractOrphanScheduleTags(allSchedules, customTags)
    }
    val allVisibleCustomTags = remember(customTags, orphanTags) {
        customTags + orphanTags
    }
    val isHistorySection = selectedTagId == SCHEDULE_HISTORY_SECTION_ID

    val activeTagObj = if (isHistorySection) null else customTags.firstOrNull { it.id == selectedTagId }
    val activeOrphanTagObj = if (isHistorySection || activeTagObj != null) null else {
        orphanTags.firstOrNull {
            ScheduledMultiTimerPlanner.matchesTag(selectedTagId, it.id, allVisibleCustomTags)
        }
    }
    val activeTagName = if (isHistorySection) {
        "Macro History"
    } else {
        BuiltInTags.displayName(selectedTagId, allVisibleCustomTags)
    }
    val hasRunningSession = !runningSessionTagId.isNullOrBlank()
    val isViewingActiveSessionTag = remember(runningSessionTagId, selectedTagId, allVisibleCustomTags, isHistorySection) {
        !isHistorySection &&
            !runningSessionTagId.isNullOrBlank() &&
            ScheduledMultiTimerPlanner.matchesTag(selectedTagId, runningSessionTagId, allVisibleCustomTags)
    }
    val isViewingInactiveTag = !isHistorySection && hasRunningSession && !isViewingActiveSessionTag
    val runningSessionTagName = remember(runningSessionTagId, customTags) {
        runningSessionTagId?.takeIf { it.isNotBlank() }?.let { BuiltInTags.displayName(it, customTags) }
    }
    val canonicalRunningTagId = remember(runningSessionTagId, customTags) {
        runningSessionTagId?.let { ScheduledMultiTimerPlanner.canonicalTagId(it, customTags) } ?: runningSessionTagId
    }
    val targetSectionColor = when (selectedTagId) {
        BuiltInTags.COLLEGE -> sectionColors.college
        BuiltInTags.VACATION -> sectionColors.vacation
        BuiltInTags.CALL_LIST, SCHEDULE_HISTORY_SECTION_ID -> sectionColors.tags
        else -> (activeTagObj ?: activeOrphanTagObj)?.let { NamedColorPalette.resolve(it.colorName, sectionColors.tags).color }
            ?: sectionColors.tags
    }
    val activeSectionColor by animateColorAsState(
        targetValue = targetSectionColor,
        animationSpec = tween(durationMillis = 280),
        label = "schedule_section_accent"
    )
    val onActiveColor = NamedColorPalette.onColorFor(targetSectionColor)
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val todayIso = remember { todayWeekdayIso() }
    var selectedDayIso by rememberSaveable { mutableStateOf<Int?>(null) }
    val filteredItems = remember(allSchedules, selectedTagId, allVisibleCustomTags, isHistorySection) {
        if (isHistorySection) {
            emptyList()
        } else {
            allSchedules.filter { item ->
                item.tagId == selectedTagId ||
                    ScheduledMultiTimerPlanner.matchesTag(item.tagId, selectedTagId, allVisibleCustomTags)
            }
        }
    }
    val dayFilteredItems = remember(filteredItems, selectedDayIso) {
        val day = selectedDayIso
        if (day == null) filteredItems else filteredItems.filter { it.runsOnDay(day) }
    }
    val displayedItems = remember(dayFilteredItems, searchQuery) {
        val query = searchQuery.trim()
        if (query.isEmpty()) {
            dayFilteredItems
        } else {
            dayFilteredItems.filter { item ->
                item.title.contains(query, ignoreCase = true) ||
                    item.notes.contains(query, ignoreCase = true)
            }
        }
    }
    val pomodoroSchedules = remember(allSchedules, selectedDayIso, todayIso) {
        val targetDay = selectedDayIso ?: todayIso
        allSchedules.filter { it.runsOnDay(targetDay) }.ifEmpty { allSchedules }
    }
    val sectionOrderList = remember(allVisibleCustomTags) {
        listOf(BuiltInTags.COLLEGE, BuiltInTags.VACATION, BuiltInTags.CALL_LIST) +
            allVisibleCustomTags.map { it.id } +
            listOf(SCHEDULE_HISTORY_SECTION_ID)
    }

    var showAddSheet by remember { mutableStateOf(false) }
    var showBulkAddSheet by remember { mutableStateOf(false) }
    var showCreateTagSheet by remember { mutableStateOf(false) }
    var showCustomHubDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<ScheduleItem?>(null) }
    var showDeleteAllConfirm by remember { mutableStateOf(false) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedScheduleIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showDeleteSelectedConfirm by remember { mutableStateOf(false) }
    var showConflictResolutionSheet by remember { mutableStateOf(false) }
    var conflictSheetCheckAllTabs by remember { mutableStateOf(false) }
    var isScheduleBarExpanded by rememberSaveable { mutableStateOf(false) }
    var showSkippedShiftSheet by remember { mutableStateOf(false) }
    var skippedShiftPreselectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    val tabConflictReport = remember(dayFilteredItems, customTags, selectedDayIso) {
        ScheduleConflictDetector.detectConflicts(dayFilteredItems, customTags, dayOfWeekIso = selectedDayIso)
    }
    val allConflictReport = remember(allSchedules, customTags, selectedDayIso) {
        ScheduleConflictDetector.detectConflicts(allSchedules, customTags, dayOfWeekIso = selectedDayIso)
    }

    LaunchedEffect(selectedTagId, selectedDayIso) {
        isSelectionMode = false
        selectedScheduleIds = emptySet()
    }
    LaunchedEffect(dayFilteredItems) {
        val validIds = dayFilteredItems.map { it.id }.toSet()
        val pruned = selectedScheduleIds.intersect(validIds)
        if (pruned != selectedScheduleIds) {
            selectedScheduleIds = pruned
        }
        if (dayFilteredItems.isEmpty() && isSelectionMode) {
            isSelectionMode = false
        }
    }

    val scheduleNestedScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -12f) {
                    if (isScheduleBarExpanded) {
                        isScheduleBarExpanded = false
                    }
                    onScrollDownHideBars()
                }
                return Offset.Zero
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scheduleNestedScroll)
    ) {
        // Streamlined 3D Header with Drawer Toggle & Quick Add
        StreamlinedScheduleHeader(
            selectedTagId = selectedTagId,
            activeTagName = activeTagName,
            activeSectionColor = activeSectionColor,
            isHistorySection = isHistorySection,
            isDrawerExpanded = isScheduleBarExpanded,
            onToggleDrawer = {
                haptics.tick()
                isScheduleBarExpanded = !isScheduleBarExpanded
            },
            onAddClick = {
                haptics.tick()
                showAddSheet = true
            },
            selectedDayIso = selectedDayIso,
            visibleItemCount = displayedItems.size,
            historyCount = scheduleChangeHistory.size,
            isViewingActiveSessionTag = isViewingActiveSessionTag,
            isViewingInactiveTag = isViewingInactiveTag,
            searchQuery = searchQuery,
            undoCount = undoCount
        )

        // Always-Visible 3D Section & Custom Tag Strip (includes recovered orphaned tags)
        VisibleSectionTagsStrip(
            selectedTagId = selectedTagId,
            customTags = customTags,
            orphanTags = orphanTags,
            allSchedules = allSchedules,
            isHistorySection = isHistorySection,
            runningSessionTagId = runningSessionTagId,
            hasRunningSession = hasRunningSession,
            scheduleChangeHistorySize = scheduleChangeHistory.size,
            onSelectTag = { tag ->
                haptics.tick()
                onSelectTag(tag)
            },
            onOpenCreateTag = {
                haptics.tick()
                showCreateTagSheet = true
            }
        )

        // Day-by-Day Interactive Filter Strip (All + Mon..Sun, defaulting to All Days)
        if (!isHistorySection) {
            WeeklyDayFilterStrip(
                selectedDayIso = selectedDayIso,
                todayIso = todayIso,
                sectionSchedules = filteredItems,
                accentColor = activeSectionColor,
                onSelectDay = { dayIso ->
                    haptics.tick()
                    selectedDayIso = dayIso
                }
            )
        }

        // One-tap recovery bar when viewing schedules whose tag record was removed/missing
        if (activeOrphanTagObj != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = activeSectionColor.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, activeSectionColor.copy(alpha = 0.42f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("recovered_tag_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Recovered \"${activeOrphanTagObj.name}\" tag (${filteredItems.size} item${if (filteredItems.size == 1) "" else "s"})",
                        style = MaterialTheme.typography.labelLarge,
                        color = activeSectionColor,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    FilledTonalButton(
                        onClick = {
                            haptics.confirm()
                            onCreateCustomTag(
                                activeOrphanTagObj.name,
                                activeOrphanTagObj.colorName,
                                true,
                                0L
                            )
                        },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = activeSectionColor,
                            contentColor = NamedColorPalette.onColorFor(activeSectionColor)
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("restore_recovered_tag_button")
                    ) {
                        Text("Restore Tag", maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        // Collapsible Streamlined Header Drawer (Search, Tags, Multi-Add, Shift, Undo, AI Theme)
        StreamlinedHeaderDrawer(
            visible = isScheduleBarExpanded,
            selectedTagId = selectedTagId,
            activeTagName = activeTagName,
            activeTagObj = activeTagObj,
            customTags = allVisibleCustomTags,
            activeSectionColor = activeSectionColor,
            isHistorySection = isHistorySection,
            runningSessionTagId = runningSessionTagId,
            hasRunningSession = hasRunningSession,
            searchQuery = searchQuery,
            onSearchQueryChange = { searchQuery = it },
            scheduleChangeHistorySize = scheduleChangeHistory.size,
            filteredSectionCount = filteredItems.size,
            overlapCount = if (tabConflictReport.hasConflicts) tabConflictReport.conflicts.size else allConflictReport.conflicts.size,
            undoCount = undoCount,
            darkTheme = darkTheme,
            onSelectTag = { tag ->
                haptics.tick()
                onSelectTag(tag)
            },
            onOpenCreateTag = {
                haptics.tick()
                isScheduleBarExpanded = false
                showCreateTagSheet = true
            },
            onDeleteActiveCustomTag = { tag ->
                haptics.heavyAction()
                onDeleteCustomTag(tag)
                onSelectTag(BuiltInTags.COLLEGE)
            },
            onOpenAdd = {
                haptics.tick()
                isScheduleBarExpanded = false
                showAddSheet = true
            },
            onOpenBulkAdd = {
                haptics.tick()
                isScheduleBarExpanded = false
                showBulkAddSheet = true
            },
            onOpenSkippedShift = {
                haptics.tick()
                isScheduleBarExpanded = false
                skippedShiftPreselectedIds = emptySet()
                showSkippedShiftSheet = true
            },
            onOpenMultiTimer = {
                haptics.tick()
                isScheduleBarExpanded = false
                onOpenTagMultiTimer(if (isHistorySection) BuiltInTags.COLLEGE else selectedTagId)
            },
            onOpenConflicts = {
                haptics.tick()
                isScheduleBarExpanded = false
                conflictSheetCheckAllTabs = !tabConflictReport.hasConflicts && allConflictReport.hasConflicts
                onClearConflictResolution()
                showConflictResolutionSheet = true
            },
            onOpenExport = {
                haptics.tick()
                isScheduleBarExpanded = false
                onOpenExport()
            },
            onOpenUndo = {
                haptics.tick()
                isScheduleBarExpanded = false
                onOpenGlobalUndo()
            },
            onOpenAiTheme = {
                haptics.tick()
                isScheduleBarExpanded = false
                onOpenAiThemeDialog()
            },
            onOpenWorkspaceHub = {
                haptics.tick()
                isScheduleBarExpanded = false
                showCustomHubDialog = true
            },
            onToggleTheme = {
                haptics.toggle(!darkTheme)
                onToggleTheme(!darkTheme)
            },
            onRequestDeleteAll = {
                haptics.heavyAction()
                isScheduleBarExpanded = false
                if (filteredItems.isNotEmpty()) {
                    showDeleteAllConfirm = true
                }
            }
        )

        if (!isScheduleBarExpanded && searchQuery.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Search: \"${searchQuery.trim()}\" (${displayedItems.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = activeSectionColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = { searchQuery = "" },
                    modifier = Modifier.testTag("compact_clear_search_button")
                ) {
                    Text("Clear")
                }
            }
        }

        // Schedule List, Day-by-Day & Macro History Content with 3D directional transitions
        AnimatedContent(
            targetState = selectedTagId to (if (isHistorySection) null else selectedDayIso),
            transitionSpec = {
                val (fromTag, fromDay) = initialState
                val (toTag, toDay) = targetState
                val forward = if (fromTag != toTag) {
                    val fromIdx = sectionOrderList.indexOf(fromTag).let { if (it < 0) 0 else it }
                    val toIdx = sectionOrderList.indexOf(toTag).let { if (it < 0) 0 else it }
                    toIdx >= fromIdx
                } else {
                    (toDay ?: 0) >= (fromDay ?: 0)
                }
                val slideIn = if (forward) { w: Int -> w / 10 } else { w: Int -> -w / 10 }
                val slideOut = if (forward) { w: Int -> -w / 12 } else { w: Int -> w / 12 }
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
            label = "schedule_section_and_day_transition",
            modifier = Modifier.fillMaxSize()
        ) { (currentSectionId, currentDayIso) ->
            if (currentSectionId == SCHEDULE_HISTORY_SECTION_ID) {
                MacroScheduleHistorySection(
                    entries = scheduleChangeHistory,
                    customTags = customTags,
                    accentColor = activeSectionColor,
                    searchQuery = searchQuery,
                    onRestoreEntry = onRestoreScheduleHistoryEntry,
                    onClearHistory = onClearScheduleChangeHistory
                )
            } else {
                when (schedulesState) {
                    is UiState.Loading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = activeSectionColor)
                        }
                    }

                    is UiState.Error -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = schedulesState.message,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }

                    is UiState.Success -> {
                        val isSearching = searchQuery.isNotBlank()
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Clear indicator when viewing an inactive schedule tag while another session is running
                            if (isViewingInactiveTag && runningSessionTagName != null && !canonicalRunningTagId.isNullOrBlank()) {
                                item(key = "inactive_session_banner") {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(
                                                width = 1.dp,
                                                color = MaterialTheme.colorScheme.outlineVariant,
                                                shape = RoundedCornerShape(16.dp)
                                            )
                                            .testTag("inactive_schedule_notice_banner")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 8.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    ActiveSessionBadge(compact = true)
                                                    Text(
                                                        text = "$runningSessionTagName is running",
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Text(
                                                    text = "$activeTagName schedules are dimmed & inactive while only one session runs.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            FilledTonalButton(
                                                onClick = {
                                                    haptics.tick()
                                                    onSelectTag(canonicalRunningTagId)
                                                },
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                                modifier = Modifier.testTag("jump_to_active_tag_button")
                                            ) {
                                                Text(
                                                    text = "View Active",
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Dedicated Pomodoro Study Timer Widget integrated with scheduled classes
                            item(key = "pomodoro_study_widget") {
                                PomodoroStudyWidgetCard(
                                    pomodoroState = pomodoroState,
                                    schedules = pomodoroSchedules,
                                    customTags = customTags,
                                    accentColor = activeSectionColor,
                                    onToggleStartPause = onTogglePomodoroStartPause,
                                    onResetPhase = onResetPomodoroPhase,
                                    onSkipPhase = onSkipPomodoroPhase,
                                    onAddMinutes = onAddMinutesToPomodoro,
                                    onSelectPreset = onSelectPomodoroPreset,
                                    onSelectClass = onSelectClassForPomodoro,
                                    onMarkClassDone = onMarkPomodoroClassDone,
                                    collapsible = true,
                                    initiallyExpanded = false
                                )
                            }

                            // Main Dashboard Summary Visualization Card (Completed vs Total Tasks for Selected Day)
                            item(key = "daily_progress_summary") {
                                Box(modifier = Modifier.alpha(if (isViewingInactiveTag) 0.62f else 1f)) {
                                    DailyProgressSummaryCard(
                                        allSchedules = allSchedules,
                                        sectionSchedules = filteredItems,
                                        activeTagName = activeTagName,
                                        accentColor = activeSectionColor,
                                        selectedDayIso = currentDayIso
                                    )
                                }
                            }

                            if (filteredItems.isEmpty()) {
                                item(key = "empty_section_state") {
                                    EmptyScheduleState(
                                        tagName = activeTagName,
                                        accentColor = activeSectionColor,
                                        onAddClick = { showAddSheet = true },
                                        onBulkAddClick = { showBulkAddSheet = true }
                                    )
                                }
                            } else if (dayFilteredItems.isEmpty() && currentDayIso != null) {
                                item(key = "empty_weekday_state") {
                                    val dayFullName = ScheduleWeekday.fromIso(currentDayIso)?.fullName ?: "this day"
                                    ThreeDAnimatedMediaStage(
                                        drawableRes = R.drawable.img_3d_schedules_orb,
                                        contentDescription = "Empty day schedule illustration",
                                        accentColor = activeSectionColor,
                                        cornerRadius = 24.dp,
                                        scrimColor = Color(0xD8060B18),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 24.dp, horizontal = 20.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            ThreeDAnimatedEmoji(
                                                emoji = weekdayEmojiForIso(currentDayIso),
                                                accentColor = activeSectionColor,
                                                size = 54.dp,
                                                emojiFontSize = 26.sp,
                                                enableOrbitRing = true
                                            )
                                            Spacer(modifier = Modifier.height(14.dp))
                                            ThreeDAnimatedText(
                                                text = "No $activeTagName classes on $dayFullName",
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color.White,
                                                depthColor = activeSectionColor.copy(alpha = 0.55f),
                                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = "You have ${filteredItems.size} item(s) on other days of the week.",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = Color.White.copy(alpha = 0.85f)
                                            )
                                            Spacer(modifier = Modifier.height(16.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                Button(
                                                    onClick = { showAddSheet = true },
                                                    colors = ButtonDefaults.buttonColors(containerColor = activeSectionColor)
                                                ) {
                                                    Text("Add Class", color = NamedColorPalette.onColorFor(activeSectionColor))
                                                }
                                                OutlinedButton(
                                                    onClick = { selectedDayIso = null },
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                                    modifier = Modifier.testTag("empty_day_show_all_button")
                                                ) {
                                                    Text("Show All Days")
                                                }
                                            }
                                        }
                                    }
                                }
                            } else if (displayedItems.isEmpty()) {
                                item(key = "empty_search_state") {
                                    ThreeDAnimatedMediaStage(
                                        drawableRes = R.drawable.img_3d_schedules_orb,
                                        contentDescription = "Empty search results illustration",
                                        accentColor = activeSectionColor,
                                        cornerRadius = 24.dp,
                                        scrimColor = Color(0xD8060B18),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 24.dp, horizontal = 20.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            ThreeDAnimatedEmoji(
                                                emoji = "🔍",
                                                accentColor = activeSectionColor,
                                                size = 54.dp,
                                                emojiFontSize = 26.sp
                                            )
                                            Spacer(modifier = Modifier.height(14.dp))
                                            ThreeDAnimatedText(
                                                text = "No matching items",
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color.White,
                                                depthColor = activeSectionColor.copy(alpha = 0.55f)
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = "No $activeTagName tasks or events matched \"${searchQuery.trim()}\" in their title or notes.",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = Color.White.copy(alpha = 0.85f)
                                            )
                                            Spacer(modifier = Modifier.height(16.dp))
                                            OutlinedButton(
                                                onClick = { searchQuery = "" },
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                                modifier = Modifier.testTag("clear_search_empty_button")
                                            ) {
                                                Text("Clear Search")
                                            }
                                        }
                                    }
                                }
                            } else {
                                if (tabConflictReport.hasConflicts || allConflictReport.hasConflicts) {
                                    item(key = "schedule_conflict_detector_banner") {
                                        ScheduleConflictBanner(
                                            tabConflictReport = tabConflictReport,
                                            allConflictReport = allConflictReport,
                                            activeTagName = activeTagName,
                                            accentColor = activeSectionColor,
                                            onOpenResolver = { startWithAll ->
                                                conflictSheetCheckAllTabs = startWithAll
                                                showConflictResolutionSheet = true
                                            }
                                        )
                                    }
                                }

                                item(key = "schedule_bulk_delete_controls") {
                                    val selectedVisibleItems = displayedItems.filter { it.id in selectedScheduleIds }
                                    if (isSelectionMode) {
                                        BulkSelectionActionBar(
                                            selectedCount = selectedVisibleItems.size,
                                            totalCount = displayedItems.size,
                                            accentColor = activeSectionColor,
                                            onSelectAllToggle = {
                                                haptics.tick()
                                                val allIds = displayedItems.map { it.id }.toSet()
                                                selectedScheduleIds = if (selectedVisibleItems.size >= displayedItems.size) {
                                                    emptySet()
                                                } else {
                                                    allIds
                                                }
                                            },
                                            onDeleteSelected = {
                                                if (selectedVisibleItems.isNotEmpty()) {
                                                    haptics.heavyAction()
                                                    showDeleteSelectedConfirm = true
                                                }
                                            },
                                            onRescheduleSelected = {
                                                if (selectedVisibleItems.isNotEmpty()) {
                                                    haptics.tick()
                                                    skippedShiftPreselectedIds = selectedVisibleItems.map { it.id }.toSet()
                                                    showSkippedShiftSheet = true
                                                }
                                            },
                                            rescheduleLabel = "Shift",
                                            onCancel = {
                                                haptics.tick()
                                                isSelectionMode = false
                                                selectedScheduleIds = emptySet()
                                            },
                                            testTagPrefix = "schedule_bulk_select"
                                        )
                                    } else {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${displayedItems.size} schedule item${if (displayedItems.size == 1) "" else "s"}",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                TextButton(
                                                    onClick = {
                                                        haptics.tick()
                                                        skippedShiftPreselectedIds = emptySet()
                                                        showSkippedShiftSheet = true
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                    modifier = Modifier.testTag("open_skipped_shift_button")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.ScheduleSend,
                                                        contentDescription = "Shift skipped classes with daily sitting healthy limits",
                                                        modifier = Modifier.size(16.dp),
                                                        tint = activeSectionColor
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Shift Skipped", color = activeSectionColor, maxLines = 1, softWrap = false)
                                                }
                                                TextButton(
                                                    onClick = {
                                                        haptics.tick()
                                                        isSelectionMode = true
                                                        selectedScheduleIds = emptySet()
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                    modifier = Modifier.testTag("schedule_select_multiple_button")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Checklist,
                                                        contentDescription = "Select multiple schedules",
                                                        modifier = Modifier.size(16.dp),
                                                        tint = activeSectionColor
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Select", color = activeSectionColor, maxLines = 1, softWrap = false)
                                                }
                                                TextButton(
                                                    onClick = {
                                                        haptics.heavyAction()
                                                        showDeleteAllConfirm = true
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                    modifier = Modifier.testTag("schedule_delete_all_inline_button")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.DeleteSweep,
                                                        contentDescription = "Delete all schedules",
                                                        modifier = Modifier.size(16.dp),
                                                        tint = MaterialTheme.colorScheme.error
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Delete", color = MaterialTheme.colorScheme.error, maxLines = 1, softWrap = false)
                                                }
                                            }
                                        }
                                    }
                                }

                                itemsIndexed(displayedItems, key = { _, item -> item.id }) { index, item ->
                                    val isSelected = item.id in selectedScheduleIds
                                    val itemTabOverlap = tabConflictReport.overlapMinutesByScheduleId[item.id] ?: 0L
                                    val itemAllOverlap = allConflictReport.overlapMinutesByScheduleId[item.id] ?: 0L
                                    val itemOverlapMinutes = if (itemTabOverlap > 0L) itemTabOverlap else itemAllOverlap
                                    ScheduleItemCard(
                                        item = item,
                                        accentColor = activeSectionColor,
                                        isDimmedInactive = isViewingInactiveTag,
                                        isRunningNow = !isViewingInactiveTag && item.id in activeRunningScheduleIds,
                                        isPomodoroLinked = pomodoroState.linkedScheduleId == item.id,
                                        overlapMinutes = itemOverlapMinutes,
                                        onConflictClick = {
                                            haptics.tick()
                                            conflictSheetCheckAllTabs = itemTabOverlap == 0L && itemAllOverlap > 0L
                                            onClearConflictResolution()
                                            showConflictResolutionSheet = true
                                        },
                                        selectionMode = isSelectionMode,
                                        isSelected = isSelected,
                                        onToggleSelection = {
                                            haptics.tick()
                                            selectedScheduleIds = if (isSelected) {
                                                selectedScheduleIds - item.id
                                            } else {
                                                selectedScheduleIds + item.id
                                            }
                                        },
                                        canMoveUp = !isSearching && !isSelectionMode && index > 0,
                                        canMoveDown = !isSearching && !isSelectionMode && index < displayedItems.lastIndex,
                                        onToggleEnabled = {
                                            haptics.toggle(!item.enabled)
                                            onToggleEnabled(item)
                                        },
                                        onToggleCompletedToday = {
                                            haptics.toggle(!item.isCompletedToday())
                                            onToggleCompletedToday(item)
                                        },
                                        onMoveUp = {
                                            haptics.tick()
                                            onMoveUp(item, dayFilteredItems)
                                        },
                                        onMoveDown = {
                                            haptics.tick()
                                            onMoveDown(item, dayFilteredItems)
                                        },
                                        onEdit = { editingItem = item },
                                        onDelete = {
                                            haptics.heavyAction()
                                            onDeleteOne(item)
                                        },
                                        onSetAlarm = {
                                            haptics.confirm()
                                            onSetAlarmFromSchedule(item)
                                        },
                                        onSetTimer = {
                                            haptics.confirm()
                                            onSetTimerFromSchedule(item)
                                        },
                                        onStartPomodoro = {
                                            haptics.confirm()
                                            onSelectClassForPomodoro(item, true)
                                        },
                                        modifier = Modifier.animateItem()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Macro & Custom Workspace Tools Dialog (Custom Tags, Multi-Add, Schedule History)
    if (showCustomHubDialog) {
        AlertDialog(
            onDismissRequest = { showCustomHubDialog = false },
            title = { Text("Macro & Workspace Tools") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Manage custom tags, multi-add schedule items, or review and restore recent changes in Macro Schedule History.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Button(
                        onClick = {
                            showCustomHubDialog = false
                            showCreateTagSheet = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hub_create_tag_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = sectionColors.tags)
                    ) {
                        Icon(Icons.Filled.Label, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Create Custom Tag (Temp / Permanent)",
                            color = NamedColorPalette.onColorFor(sectionColors.tags)
                        )
                    }
                    Button(
                        onClick = {
                            showCustomHubDialog = false
                            showBulkAddSheet = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hub_bulk_add_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = sectionColors.addItem)
                    ) {
                        Icon(Icons.Filled.PlaylistAdd, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Add Multiple Schedule Items",
                            color = NamedColorPalette.onColorFor(sectionColors.addItem)
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            haptics.tick()
                            showCustomHubDialog = false
                            skippedShiftPreselectedIds = emptySet()
                            showSkippedShiftSheet = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hub_skipped_shift_button")
                    ) {
                        Icon(Icons.Filled.ScheduleSend, contentDescription = null, tint = activeSectionColor)
                        Spacer(Modifier.width(8.dp))
                        Text("Shift Skipped Classes (Healthy Limits)")
                    }
                    OutlinedButton(
                        onClick = {
                            haptics.tick()
                            showCustomHubDialog = false
                            onSelectTag(SCHEDULE_HISTORY_SECTION_ID)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hub_schedule_history_button")
                    ) {
                        Icon(Icons.Filled.History, contentDescription = null, tint = sectionColors.tags)
                        Spacer(Modifier.width(8.dp))
                        Text("Macro Schedule History (${scheduleChangeHistory.size})")
                    }
                    OutlinedButton(
                        onClick = {
                            haptics.tick()
                            showCustomHubDialog = false
                            onOpenGlobalUndo()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hub_global_undo_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, tint = sectionColors.tags)
                        Spacer(Modifier.width(8.dp))
                        Text("Undo Anything / Everything ($undoCount)")
                    }
                    OutlinedButton(
                        onClick = {
                            haptics.tick()
                            showCustomHubDialog = false
                            onOpenAiThemeDialog()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hub_ai_theme_button")
                    ) {
                        Icon(Icons.Filled.Palette, contentDescription = null, tint = sectionColors.ai)
                        Spacer(Modifier.width(8.dp))
                        Text("AI Palette & Typography Studio")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCustomHubDialog = false }) { Text("Close") }
            }
        )
    }

    // Delete Selected Schedules Confirmation Dialog
    if (showDeleteSelectedConfirm) {
        val toDelete = displayedItems.filter { it.id in selectedScheduleIds }
        BulkDeleteConfirmDialog(
            title = "Delete ${toDelete.size} selected schedule${if (toDelete.size == 1) "" else "s"}?",
            message = "This will permanently remove the selected schedule item(s) from $activeTagName.",
            confirmLabel = "Delete (${toDelete.size})",
            onConfirm = {
                haptics.heavyAction()
                showDeleteSelectedConfirm = false
                isSelectionMode = false
                selectedScheduleIds = emptySet()
                onDeleteSelected(toDelete)
            },
            onDismiss = { showDeleteSelectedConfirm = false },
            confirmTestTag = "confirm_delete_selected_schedules_button"
        )
    }

    // Delete All Confirmation Dialog (Current Tag or All Tags)
    if (showDeleteAllConfirm) {
        val hasOtherTagsSchedules = allSchedules.size > filteredItems.size
        BulkDeleteConfirmDialog(
            title = "Delete all in $activeTagName?",
            message = "This will permanently remove all ${filteredItems.size} schedule item(s) from $activeTagName across synced devices.",
            confirmLabel = "Delete $activeTagName (${filteredItems.size})",
            onConfirm = {
                haptics.heavyAction()
                showDeleteAllConfirm = false
                isSelectionMode = false
                selectedScheduleIds = emptySet()
                onDeleteAllInTag(selectedTagId, activeTagName)
            },
            onDismiss = { showDeleteAllConfirm = false },
            secondaryDestructiveLabel = if (hasOtherTagsSchedules) {
                "Delete ALL Schedules (${allSchedules.size})"
            } else {
                null
            },
            onSecondaryDestructive = if (hasOtherTagsSchedules) {
                {
                    haptics.heavyAction()
                    showDeleteAllConfirm = false
                    isSelectionMode = false
                    selectedScheduleIds = emptySet()
                    onDeleteAllEverywhere()
                }
            } else {
                null
            },
            confirmTestTag = "confirm_delete_all_button"
        )
    }

    // Single Add / Edit Schedule Sheet
    if (showAddSheet || editingItem != null) {
        val currentEdit = editingItem
        ScheduleEditorBottomSheet(
            initialItem = currentEdit,
            defaultTagId = if (isHistorySection) BuiltInTags.COLLEGE else selectedTagId,
            defaultRepeatDays = if (currentEdit == null && selectedDayIso != null) emptyList() else emptyList(),
            customTags = customTags,
            accentColor = sectionColors.addItem,
            aiAccentColor = sectionColors.ai,
            tagSuggestionState = tagSuggestionState,
            onRequestAiTagSuggestion = onRequestAiTagSuggestion,
            onClearAiTagSuggestion = onClearAiTagSuggestion,
            onCreateSuggestedCustomTag = onCreateSuggestedCustomTag,
            onDismiss = {
                onClearAiTagSuggestion()
                showAddSheet = false
                editingItem = null
            },
            onSave = { title, notes, tagId, timeMinutes, durationMinutes, enabled, autoAlarm, autoTimer, permanent, tempDurationHours, repeatDays ->
                haptics.confirm()
                onClearAiTagSuggestion()
                if (currentEdit == null) {
                    onAddSchedule(
                        ScheduleDraft(
                            title = title,
                            notes = notes,
                            tagId = tagId,
                            timeMinutes = timeMinutes,
                            durationMinutes = durationMinutes,
                            enabled = enabled,
                            autoAlarm = autoAlarm,
                            autoTimer = autoTimer,
                            permanent = permanent,
                            tempDurationHours = tempDurationHours,
                            repeatDays = repeatDays
                        )
                    )
                } else {
                    onUpdateSchedule(
                        currentEdit.id,
                        title,
                        notes,
                        tagId,
                        timeMinutes,
                        durationMinutes,
                        enabled,
                        autoAlarm,
                        autoTimer,
                        permanent,
                        tempDurationHours,
                        repeatDays
                    )
                }
                showAddSheet = false
                editingItem = null
            }
        )
    }

    // Bulk Add Multiple Schedule Items Sheet
    if (showBulkAddSheet) {
        BulkAddScheduleSheet(
            defaultTagId = if (isHistorySection) BuiltInTags.COLLEGE else selectedTagId,
            customTags = customTags,
            accentColor = sectionColors.addItem,
            onDismiss = { showBulkAddSheet = false },
            onSaveAll = { drafts ->
                haptics.confirm()
                onBulkAddSchedules(drafts)
                showBulkAddSheet = false
            }
        )
    }

    // Create Custom Tag Sheet (Permanent or Temporary with Time Limit)
    if (showCreateTagSheet) {
        CreateCustomTagSheet(
            accentColor = sectionColors.tags,
            onDismiss = { showCreateTagSheet = false },
            onCreate = { name, colorName, permanent, durationHours ->
                haptics.confirm()
                onCreateCustomTag(name, colorName, permanent, durationHours)
                showCreateTagSheet = false
            }
        )
    }

    // AI Schedule Conflict Detector & Optimal Rescheduling Sheet
    if (showConflictResolutionSheet) {
        val maxStudy = HealthLimitPreferences.loadMaxStudyMinutes(context)
        val stretchBreak = HealthLimitPreferences.loadStretchBreakMinutes(context)
        ScheduleConflictResolutionSheet(
            activeTagName = activeTagName,
            tabSchedules = dayFilteredItems,
            allSchedules = allSchedules,
            tabConflictReport = tabConflictReport,
            allConflictReport = allConflictReport,
            customTags = customTags,
            initialCheckAllTabs = conflictSheetCheckAllTabs,
            maxStudyMinutes = maxStudy,
            stretchBreakMinutes = stretchBreak,
            accentColor = activeSectionColor,
            aiState = conflictResolutionState,
            onAnalyzeWithAi = { scopeSchedules, report ->
                onAnalyzeConflictsWithAi(scopeSchedules, report, maxStudy, stretchBreak)
            },
            onApplyOption = onApplyConflictOption,
            onDismiss = {
                showConflictResolutionSheet = false
                onClearConflictResolution()
            }
        )
    }

    // Skipped Class Healthy Limit Selector & Auto-Shifter Sheet (works across any Custom or Built-in Tag)
    if (showSkippedShiftSheet) {
        val maxStudy = HealthLimitPreferences.loadMaxStudyMinutes(context)
        val stretchBreak = HealthLimitPreferences.loadStretchBreakMinutes(context)
        val dailySittingCap = HealthLimitPreferences.loadDailySittingLimitMinutes(context)
        SkippedClassHealthyShiftSheet(
            allSchedules = allSchedules,
            customTags = customTags,
            initialTagFilterId = selectedTagId,
            initialSelectedIds = skippedShiftPreselectedIds,
            selectedDayIso = selectedDayIso,
            maxStudyMinutes = maxStudy,
            stretchBreakMinutes = stretchBreak,
            dailySittingLimitMinutes = dailySittingCap,
            accentColor = activeSectionColor,
            onDismiss = {
                showSkippedShiftSheet = false
                skippedShiftPreselectedIds = emptySet()
            },
            onApplyShift = { shiftPlan ->
                isSelectionMode = false
                selectedScheduleIds = emptySet()
                onApplySkippedHealthyShift(shiftPlan)
            }
        )
    }
}

@Composable
internal fun ActiveSessionBadge(
    compact: Boolean = false,
    onColoredBanner: Boolean = false,
    testTagName: String? = null
) {
    val activeEmerald = Color(0xFF10B981)
    val containerColor = if (onColoredBanner) {
        Color.White.copy(alpha = 0.94f)
    } else {
        activeEmerald.copy(alpha = 0.18f)
    }
    val contentColor = if (onColoredBanner) {
        Color(0xFF047857)
    } else {
        activeEmerald
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        modifier = if (testTagName != null) Modifier.testTag(testTagName) else Modifier
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 7.dp else 9.dp,
                vertical = if (compact) 2.dp else 3.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(if (compact) 6.dp else 7.dp)
                    .clip(CircleShape)
                    .background(activeEmerald)
            )
            Text(
                text = "Active",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun ScheduleItemCard(
    item: ScheduleItem,
    accentColor: Color,
    isDimmedInactive: Boolean = false,
    isRunningNow: Boolean = false,
    isPomodoroLinked: Boolean = false,
    overlapMinutes: Long = 0L,
    onConflictClick: () -> Unit = {},
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelection: () -> Unit = {},
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onToggleEnabled: () -> Unit,
    onToggleCompletedToday: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSetAlarm: () -> Unit,
    onSetTimer: () -> Unit,
    onStartPomodoro: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val completedToday = item.isCompletedToday()
    val completedGreen = Color(0xFF10B981)
    val activeCardTheme = LocalActiveCardTheme.current
    val isDarkSurface = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val useCustomCardTheme = !isDimmedInactive && item.enabled && !isSelected && activeCardTheme.isCustomMaterial
    val cardTextColor = if (useCustomCardTheme) activeCardTheme.readableTextColor(isDarkSurface) else MaterialTheme.colorScheme.onSurface
    val cardMutedColor = if (useCustomCardTheme) activeCardTheme.mutedTextColor(isDarkSurface) else MaterialTheme.colorScheme.onSurfaceVariant
    val isLightCardText = cardTextColor.luminance() > 0.5f
    val themeAccent = if (useCustomCardTheme) activeCardTheme.primaryAccent(isDarkSurface) else accentColor
    val pillBgColor = when {
        isDimmedInactive -> MaterialTheme.colorScheme.surfaceVariant
        useCustomCardTheme && isLightCardText -> Color.White.copy(alpha = 0.16f)
        useCustomCardTheme -> Color.Black.copy(alpha = 0.08f)
        else -> accentColor.copy(alpha = 0.16f)
    }
    val actionChipBg = when {
        useCustomCardTheme && isLightCardText -> Color.White.copy(alpha = 0.14f)
        useCustomCardTheme -> Color.Black.copy(alpha = 0.08f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    val cardAlpha = when {
        isSelected -> 1f
        isDimmedInactive && !item.enabled -> 0.34f
        isDimmedInactive -> 0.46f
        !item.enabled -> 0.62f
        else -> 1f
    }
    val effectiveAccent = when {
        isDimmedInactive -> MaterialTheme.colorScheme.onSurfaceVariant
        useCustomCardTheme -> themeAccent
        else -> accentColor
    }
    val highlightTextAccent = when {
        isDimmedInactive -> MaterialTheme.colorScheme.onSurfaceVariant
        useCustomCardTheme -> cardTextColor
        else -> accentColor
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .alpha(cardAlpha)
            .threeDDepthCard(
                accentColor = when {
                    isSelected -> MaterialTheme.colorScheme.error
                    useCustomCardTheme -> themeAccent
                    isRunningNow -> completedGreen
                    completedToday -> completedGreen
                    else -> effectiveAccent
                },
                cornerRadius = 20.dp,
                elevation = if (isRunningNow) 15.dp else if (useCustomCardTheme) 12.dp else 9.dp,
                floating = isRunningNow,
                specularSweep = isRunningNow && !useCustomCardTheme
            )
            .activeScheduleCardMaterial(
                preset = activeCardTheme,
                isActive = useCustomCardTheme,
                darkTheme = isDarkSurface,
                cornerRadius = 20.dp,
                animateSheen = isRunningNow || item.enabled
            )
            .then(
                if (useCustomCardTheme && overlapMinutes == 0L) {
                    Modifier
                } else {
                    Modifier.border(
                        width = when {
                            isSelected -> 2.dp
                            overlapMinutes > 0L -> 1.8.dp
                            isRunningNow -> 1.5.dp
                            else -> 1.dp
                        },
                        color = when {
                            isSelected -> MaterialTheme.colorScheme.error
                            overlapMinutes > 0L -> MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
                            isDimmedInactive -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                            isRunningNow -> completedGreen
                            completedToday -> completedGreen.copy(alpha = 0.5f)
                            item.enabled -> accentColor.copy(alpha = 0.35f)
                            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                        },
                        shape = RoundedCornerShape(20.dp)
                    )
                }
            )
            .then(
                if (selectionMode) {
                    Modifier.clickable(onClick = onToggleSelection)
                } else {
                    Modifier
                }
            ),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isSelected -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.22f)
                useCustomCardTheme -> Color.Transparent
                else -> MaterialTheme.colorScheme.surface
            },
            contentColor = cardTextColor
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    if (selectionMode) {
                        Checkbox(
                            checked = isSelected,
                            onCheckedChange = { onToggleSelection() },
                            colors = CheckboxDefaults.colors(
                                checkedColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier.testTag("select_schedule_checkbox_${item.id}")
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(pillBgColor)
                            .then(
                                if (useCustomCardTheme) {
                                    Modifier.border(
                                        0.8.dp,
                                        themeAccent.copy(alpha = 0.55f),
                                        RoundedCornerShape(10.dp)
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = formatTime12h(item.timeMinutes),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelLarge,
                            color = highlightTextAccent
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${item.durationMinutes}m",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = cardMutedColor
                    )
                    if (overlapMinutes > 0L) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            onClick = onConflictClick,
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                            modifier = Modifier.testTag("schedule_overlap_badge_${item.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.WarningAmber,
                                    contentDescription = "Overlapping schedule",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "Overlap ${overlapMinutes}m",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    } else if (isRunningNow) {
                        Spacer(modifier = Modifier.width(8.dp))
                        ActiveSessionBadge(
                            compact = true,
                            testTagName = "schedule_item_active_badge_${item.id}"
                        )
                    } else if (isDimmedInactive) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "Inactive",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (completedToday) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(completedGreen.copy(alpha = 0.18f))
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                ThreeDInlineEmoji(emoji = "✅", fontSize = 11.sp)
                                Text(
                                    text = "Done",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = completedGreen
                                )
                            }
                        }
                    }
                    if (item.repeatDays.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = pillBgColor,
                            border = BorderStroke(1.dp, effectiveAccent.copy(alpha = 0.40f)),
                            modifier = Modifier.testTag("schedule_repeat_badge_${item.id}")
                        ) {
                            Text(
                                text = item.repeatDaysLabel(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = highlightTextAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (!item.permanent) {
                        val expired = item.isExpired()
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (expired) MaterialTheme.colorScheme.errorContainer
                                    else MaterialTheme.colorScheme.tertiaryContainer
                                )
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = if (expired) "Expired" else "Temp • ${item.remainingLabel()}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (expired) MaterialTheme.colorScheme.onErrorContainer
                                else MaterialTheme.colorScheme.onTertiaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Switch(
                    checked = item.enabled,
                    onCheckedChange = { onToggleEnabled() },
                    modifier = Modifier.testTag("toggle_schedule_${item.id}"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = NamedColorPalette.onColorFor(effectiveAccent),
                        checkedTrackColor = effectiveAccent
                    )
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onToggleCompletedToday,
                    modifier = Modifier.testTag("complete_schedule_${item.id}")
                ) {
                    Icon(
                        imageVector = if (completedToday) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                        contentDescription = if (completedToday) "Mark task incomplete for today" else "Mark task completed for today",
                        tint = if (completedToday) completedGreen else highlightTextAccent,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (useCustomCardTheme) FontWeight.SemiBold else FontWeight.Medium,
                        textDecoration = if (completedToday) TextDecoration.LineThrough else TextDecoration.None,
                        color = if (completedToday) cardMutedColor else cardTextColor
                    )

                    if (item.notes.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = item.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = cardMutedColor
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Action row: Set Alarm, Set Timer, Reorder Up/Down, Edit, Delete One
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        onClick = onSetAlarm,
                        shape = RoundedCornerShape(10.dp),
                        color = actionChipBg,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("set_alarm_from_${item.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AlarmAdd,
                                contentDescription = "Set alarm from schedule",
                                modifier = Modifier.size(16.dp),
                                tint = highlightTextAccent
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Alarm", style = MaterialTheme.typography.labelMedium, color = cardTextColor)
                        }
                    }

                    Surface(
                        onClick = onSetTimer,
                        shape = RoundedCornerShape(10.dp),
                        color = actionChipBg,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("set_timer_from_${item.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Timer,
                                contentDescription = "Start timer from schedule",
                                modifier = Modifier.size(16.dp),
                                tint = highlightTextAccent
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Timer", style = MaterialTheme.typography.labelMedium, color = cardTextColor)
                        }
                    }

                    Surface(
                        onClick = onStartPomodoro,
                        shape = RoundedCornerShape(10.dp),
                        color = if (isPomodoroLinked) effectiveAccent.copy(alpha = 0.28f) else actionChipBg,
                        border = if (isPomodoroLinked) BorderStroke(1.dp, effectiveAccent) else null,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("focus_pomodoro_${item.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SelfImprovement,
                                contentDescription = "Start Pomodoro focus session for ${item.title}",
                                modifier = Modifier.size(16.dp),
                                tint = highlightTextAccent
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isPomodoroLinked) "Focused" else "Focus",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isPomodoroLinked) highlightTextAccent else cardTextColor
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onMoveUp, enabled = canMoveUp) {
                        Icon(
                            imageVector = Icons.Filled.ArrowUpward,
                            contentDescription = "Move up",
                            tint = if (canMoveUp) cardTextColor else cardMutedColor.copy(alpha = 0.4f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onMoveDown, enabled = canMoveDown) {
                        Icon(
                            imageVector = Icons.Filled.ArrowDownward,
                            contentDescription = "Move down",
                            tint = if (canMoveDown) cardTextColor else cardMutedColor.copy(alpha = 0.4f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onEdit) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Edit schedule item",
                            tint = cardTextColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_schedule_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = "Delete schedule item",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyScheduleState(
    tagName: String,
    accentColor: Color,
    onAddClick: () -> Unit,
    onBulkAddClick: () -> Unit
) {
    ThreeDAnimatedMediaStage(
        drawableRes = R.drawable.img_3d_schedules_orb,
        contentDescription = "3D schedule stage",
        accentColor = accentColor,
        cornerRadius = 26.dp,
        scrimColor = Color(0xD8060B18),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            ThreeDAnimatedEmoji(
                emoji = "✨",
                accentColor = accentColor,
                size = 62.dp,
                emojiFontSize = 28.sp,
                enableOrbitRing = true
            )
            Spacer(modifier = Modifier.height(14.dp))
            ThreeDAnimatedText(
                text = "No $tagName schedule items yet",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                depthColor = accentColor.copy(alpha = 0.55f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Add a single entry, bulk-add multiple items at once, or ask the AI tab to build your schedule.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.85f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(modifier = Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onAddClick,
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                ) {
                    Text("Add Item", color = NamedColorPalette.onColorFor(accentColor))
                }
                OutlinedButton(
                    onClick = onBulkAddClick,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) {
                    Text("Multi-Add")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleEditorBottomSheet(
    initialItem: ScheduleItem?,
    defaultTagId: String,
    defaultRepeatDays: List<Int> = emptyList(),
    customTags: List<CustomTag>,
    accentColor: Color,
    aiAccentColor: Color,
    tagSuggestionState: TagSuggestionUiState,
    onRequestAiTagSuggestion: (title: String, notes: String) -> Unit,
    onClearAiTagSuggestion: () -> Unit,
    onCreateSuggestedCustomTag: (name: String, colorName: String, onCreated: (String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        notes: String,
        tagId: String,
        timeMinutes: Long,
        durationMinutes: Long,
        enabled: Boolean,
        autoAlarm: Boolean,
        autoTimer: Boolean,
        permanent: Boolean,
        tempDurationHours: Long,
        repeatDays: List<Int>
    ) -> Unit
) {
    val haptics = rememberChronoHaptics()
    var title by remember { mutableStateOf(initialItem?.title ?: "") }
    var notes by remember { mutableStateOf(initialItem?.notes ?: "") }
    var tagId by remember { mutableStateOf(initialItem?.tagId ?: defaultTagId) }
    var hourText by remember { mutableStateOf(((initialItem?.timeMinutes ?: 540L) / 60L).toString()) }
    var minuteText by remember { mutableStateOf(((initialItem?.timeMinutes ?: 540L) % 60L).toString().padStart(2, '0')) }
    var durationText by remember { mutableStateOf((initialItem?.durationMinutes ?: 45L).toString()) }
    var repeatDays by remember {
        mutableStateOf(normalizeRepeatDays(initialItem?.repeatDays ?: defaultRepeatDays))
    }
    var enabled by remember { mutableStateOf(initialItem?.enabled ?: true) }
    var autoAlarm by remember { mutableStateOf(initialItem?.autoAlarm ?: true) }
    var autoTimer by remember { mutableStateOf(initialItem?.autoTimer ?: false) }
    var permanent by remember { mutableStateOf(initialItem?.permanent ?: true) }
    var tempUnitDays by remember {
        mutableStateOf(
            initialItem != null && !initialItem.permanent &&
                initialItem.durationHours >= 24L && initialItem.durationHours % 24L == 0L
        )
    }
    var tempTimeValueText by remember {
        mutableStateOf(
            if (initialItem != null && !initialItem.permanent && initialItem.durationHours > 0L) {
                if (initialItem.durationHours >= 24L && initialItem.durationHours % 24L == 0L) {
                    (initialItem.durationHours / 24L).toString()
                } else {
                    initialItem.durationHours.toString()
                }
            } else {
                "24"
            }
        )
    }
    var lastAutoAnalyzedKey by remember { mutableStateOf("") }

    val resolvedTempHours: Long = remember(tempTimeValueText, tempUnitDays) {
        val raw = tempTimeValueText.toLongOrNull() ?: if (tempUnitDays) 1L else 24L
        val hours = if (tempUnitDays) raw * 24L else raw
        hours.coerceIn(1L, 87600L)
    }

    DisposableEffect(Unit) {
        onDispose { onClearAiTagSuggestion() }
    }

    // Automatically run Gemini tag classification after user pauses typing a new schedule item
    LaunchedEffect(title, notes, initialItem == null) {
        if (initialItem != null) return@LaunchedEffect
        val trimmedTitle = title.trim()
        val trimmedNotes = notes.trim()
        val combinedKey = "$trimmedTitle|$trimmedNotes"
        if (trimmedTitle.length < 4 && trimmedNotes.length < 6) {
            if (trimmedTitle.isEmpty() && trimmedNotes.isEmpty()) {
                onClearAiTagSuggestion()
                lastAutoAnalyzedKey = ""
            }
            return@LaunchedEffect
        }
        if (combinedKey == lastAutoAnalyzedKey) return@LaunchedEffect
        delay(900L)
        lastAutoAnalyzedKey = combinedKey
        onRequestAiTagSuggestion(trimmedTitle, trimmedNotes)
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (initialItem == null) "Add Schedule Item" else "Edit Schedule Item",
                style = MaterialTheme.typography.headlineMedium,
                color = accentColor
            )

            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 120) title = it },
                label = { Text("Title") },
                placeholder = { Text("e.g., Data Structures Lecture") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("schedule_title_input")
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { if (it.length <= 1000) notes = it },
                label = { Text("Notes / Details") },
                placeholder = { Text("Room, links, topics, reminders...") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("schedule_notes_input")
            )

            // Time (24h Hour + Minute) & Duration
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = hourText,
                    onValueChange = { if (it.length <= 2 && it.all(Char::isDigit)) hourText = it },
                    label = { Text("Hour (0-23)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = minuteText,
                    onValueChange = { if (it.length <= 2 && it.all(Char::isDigit)) minuteText = it },
                    label = { Text("Min (0-59)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = durationText,
                    onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) durationText = it },
                    label = { Text("Dur (min)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            // Weekly Class / Repeat Day Selector
            WeekdayRepeatPickerRow(
                selectedDays = repeatDays,
                accentColor = accentColor,
                onDaysChange = {
                    haptics.tick()
                    repeatDays = it
                },
                testTagPrefix = "editor"
            )

            // Tag selection header + AI Auto-Tag trigger
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Assign Tag / Section", style = MaterialTheme.typography.labelLarge)
                FilledTonalButton(
                    onClick = {
                        haptics.tick()
                        lastAutoAnalyzedKey = "${title.trim()}|${notes.trim()}"
                        onRequestAiTagSuggestion(title.trim(), notes.trim())
                    },
                    enabled = (title.trim().length >= 2 || notes.trim().length >= 3) &&
                        tagSuggestionState !is TagSuggestionUiState.Loading,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("ai_suggest_tag_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = aiAccentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("AI Suggest Tag", style = MaterialTheme.typography.labelMedium)
                }
            }

            // Live AI Auto-Tag Suggestion Card
            when (tagSuggestionState) {
                is TagSuggestionUiState.Idle -> Unit
                is TagSuggestionUiState.Loading -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = aiAccentColor.copy(alpha = 0.12f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, aiAccentColor.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            .testTag("ai_tag_suggestion_loading")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = aiAccentColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "AI analyzing title & notes for the best tag...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                is TagSuggestionUiState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = tagSuggestionState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { onRequestAiTagSuggestion(title.trim(), notes.trim()) }
                            ) {
                                Text("Retry")
                            }
                        }
                    }
                }
                is TagSuggestionUiState.Ready -> {
                    val suggestion = tagSuggestionState.suggestion
                    val resolvedTargetTagId = when (suggestion.category) {
                        "COLLEGE" -> BuiltInTags.COLLEGE
                        "VACATION" -> BuiltInTags.VACATION
                        "CALL_LIST" -> BuiltInTags.CALL_LIST
                        else -> suggestion.existingCustomTagId.takeIf { it.isNotBlank() }
                            ?: customTags.firstOrNull {
                                it.name.equals(suggestion.suggestedTagLabel, ignoreCase = true)
                            }?.id
                    }
                    val isAlreadySelected = resolvedTargetTagId != null && tagId == resolvedTargetTagId
                    val isNewCustomTag = resolvedTargetTagId == null && suggestion.category == "CUSTOM"
                    val badgeTitle = if (suggestion.category == "CUSTOM") {
                        "Custom • ${suggestion.suggestedTagLabel}"
                    } else {
                        suggestion.suggestedTagLabel
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = aiAccentColor.copy(alpha = 0.14f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, aiAccentColor.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                            .testTag("ai_tag_suggestion_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = aiAccentColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "Suggested: $badgeTitle",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = aiAccentColor
                                    )
                                    if (suggestion.reason.isNotBlank()) {
                                        Text(
                                            text = suggestion.reason,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    haptics.confirm()
                                    if (resolvedTargetTagId != null) {
                                        tagId = resolvedTargetTagId
                                    } else {
                                        onCreateSuggestedCustomTag(
                                            suggestion.suggestedTagLabel,
                                            suggestion.suggestedColorName
                                        ) { newId ->
                                            tagId = newId
                                        }
                                    }
                                },
                                enabled = !isAlreadySelected,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = aiAccentColor),
                                modifier = Modifier.testTag("apply_ai_tag_button")
                            ) {
                                Text(
                                    text = when {
                                        isAlreadySelected -> "Applied"
                                        isNewCustomTag -> "Create & Use"
                                        else -> "Apply"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NamedColorPalette.onColorFor(aiAccentColor)
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    BuiltInTags.COLLEGE to "College",
                    BuiltInTags.VACATION to "Vacation",
                    BuiltInTags.CALL_LIST to "Call List"
                ).forEach { (id, label) ->
                    FilterChip(
                        selected = tagId == id,
                        onClick = {
                            haptics.tick()
                            tagId = id
                        },
                        label = { Text(label) }
                    )
                }
                customTags.forEach { tag ->
                    FilterChip(
                        selected = tagId == tag.id,
                        onClick = {
                            haptics.tick()
                            tagId = tag.id
                        },
                        label = { Text(tag.name) }
                    )
                }
            }

            // Duration Mode: Permanent vs Temporary with Time Limit
            Text("Duration Mode", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilterChip(
                    selected = permanent,
                    onClick = {
                        haptics.tick()
                        permanent = true
                    },
                    label = { Text("Permanent") },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("schedule_mode_permanent"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accentColor,
                        selectedLabelColor = NamedColorPalette.onColorFor(accentColor)
                    )
                )
                FilterChip(
                    selected = !permanent,
                    onClick = {
                        haptics.tick()
                        permanent = false
                    },
                    label = { Text("Temporary (With Time)") },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("schedule_mode_temporary"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accentColor,
                        selectedLabelColor = NamedColorPalette.onColorFor(accentColor)
                    )
                )
            }

            AnimatedVisibility(
                visible = !permanent,
                enter = expandVertically(animationSpec = tween(220)) + fadeIn(tween(160)),
                exit = shrinkVertically(animationSpec = tween(180)) + fadeOut(tween(120))
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = accentColor.copy(alpha = 0.08f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, accentColor.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Choose Temporary Time Limit",
                            style = MaterialTheme.typography.labelMedium,
                            color = accentColor,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                Triple(1L, false, "1 Hour"),
                                Triple(6L, false, "6 Hours"),
                                Triple(12L, false, "12 Hours"),
                                Triple(1L, true, "1 Day"),
                                Triple(3L, true, "3 Days"),
                                Triple(7L, true, "7 Days"),
                                Triple(30L, true, "30 Days")
                            ).forEach { (value, isDays, label) ->
                                val presetHours = if (isDays) value * 24L else value
                                FilterChip(
                                    selected = resolvedTempHours == presetHours,
                                    onClick = {
                                        haptics.tick()
                                        tempUnitDays = isDays
                                        tempTimeValueText = value.toString()
                                    },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("temp_preset_${presetHours}h")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = tempTimeValueText,
                                onValueChange = { input ->
                                    if (input.all(Char::isDigit) && input.length <= 5) {
                                        tempTimeValueText = input
                                    }
                                },
                                label = { Text(if (tempUnitDays) "Time Limit (Days)" else "Time Limit (Hours)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("schedule_temp_time_input")
                            )
                            FilterChip(
                                selected = !tempUnitDays,
                                onClick = {
                                    haptics.tick()
                                    if (tempUnitDays) {
                                        val days = (tempTimeValueText.toLongOrNull() ?: 1L).coerceAtLeast(1L)
                                        tempUnitDays = false
                                        tempTimeValueText = (days * 24L).coerceAtMost(87600L).toString()
                                    }
                                },
                                label = { Text("Hours") },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("temp_unit_hours")
                            )
                            FilterChip(
                                selected = tempUnitDays,
                                onClick = {
                                    haptics.tick()
                                    if (!tempUnitDays) {
                                        val hrs = (tempTimeValueText.toLongOrNull() ?: 24L).coerceAtLeast(1L)
                                        tempUnitDays = true
                                        tempTimeValueText = ((hrs + 23L) / 24L).coerceAtLeast(1L).toString()
                                    }
                                },
                                label = { Text("Days") },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("temp_unit_days")
                            )
                        }

                        val expiryPreview = remember(resolvedTempHours) {
                            val expiryDate = Date(System.currentTimeMillis() + resolvedTempHours * 3_600_000L)
                            SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(expiryDate)
                        }
                        Text(
                            text = if (initialItem != null && !initialItem.permanent) {
                                "Currently ${initialItem.remainingLabel()} • Saving sets expiry to $expiryPreview"
                            } else {
                                "Expires on $expiryPreview (${resolvedTempHours}h from now)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Enabled", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        haptics.toggle(it)
                        enabled = it
                    }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Include in Auto-Alarm", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = autoAlarm,
                    onCheckedChange = {
                        haptics.toggle(it)
                        autoAlarm = it
                    }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Include in Auto-Timer", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = autoTimer,
                    onCheckedChange = {
                        haptics.toggle(it)
                        autoTimer = it
                    }
                )
            }

            Button(
                onClick = {
                    val h = (hourText.toIntOrNull() ?: 9).coerceIn(0, 23)
                    val m = (minuteText.toIntOrNull() ?: 0).coerceIn(0, 59)
                    val dur = (durationText.toLongOrNull() ?: 45L).coerceIn(1L, 1440L)
                    onSave(
                        title,
                        notes,
                        tagId,
                        (h * 60 + m).toLong(),
                        dur,
                        enabled,
                        autoAlarm,
                        autoTimer,
                        permanent,
                        if (permanent) 0L else resolvedTempHours,
                        repeatDays
                    )
                },
                enabled = title.trim().isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_schedule_button"),
                colors = ButtonDefaults.buttonColors(containerColor = accentColor)
            ) {
                Text(
                    text = if (initialItem == null) "Save Schedule Item" else "Update Schedule Item",
                    color = NamedColorPalette.onColorFor(accentColor)
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BulkAddScheduleSheet(
    defaultTagId: String,
    customTags: List<CustomTag>,
    accentColor: Color,
    onDismiss: () -> Unit,
    onSaveAll: (List<ScheduleDraft>) -> Unit
) {
    val haptics = rememberChronoHaptics()
    var selectedTagId by remember { mutableStateOf(defaultTagId) }
    var bulkPermanent by remember { mutableStateOf(true) }
    var bulkTempHoursText by remember { mutableStateOf("24") }
    var bulkRepeatDays by remember { mutableStateOf<List<Int>>(emptyList()) }
    val rows = remember {
        mutableStateListOf(
            ScheduleDraft(title = "", timeMinutes = 540L, durationMinutes = 60L, tagId = defaultTagId),
            ScheduleDraft(title = "", timeMinutes = 660L, durationMinutes = 60L, tagId = defaultTagId)
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Multi-Add Schedule Items",
                style = MaterialTheme.typography.headlineMedium,
                color = accentColor
            )
            Text(
                text = "Add multiple schedule entries in one batch for any section or custom tag.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    BuiltInTags.COLLEGE to "College",
                    BuiltInTags.VACATION to "Vacation",
                    BuiltInTags.CALL_LIST to "Call List"
                ).forEach { (id, label) ->
                    FilterChip(
                        selected = selectedTagId == id,
                        onClick = { selectedTagId = id },
                        label = { Text(label) }
                    )
                }
                customTags.forEach { tag ->
                    FilterChip(
                        selected = selectedTagId == tag.id,
                        onClick = { selectedTagId = tag.id },
                        label = { Text(tag.name) }
                    )
                }
            }

            // Batch Weekly Repeat Days
            WeekdayRepeatPickerRow(
                selectedDays = bulkRepeatDays,
                accentColor = accentColor,
                onDaysChange = {
                    haptics.tick()
                    bulkRepeatDays = it
                },
                testTagPrefix = "bulk"
            )

            // Batch Duration Mode (Permanent vs Temporary with Time)
            Text("Duration Mode", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(
                    selected = bulkPermanent,
                    onClick = { bulkPermanent = true },
                    label = { Text("Permanent") },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("bulk_schedule_mode_permanent")
                )
                FilterChip(
                    selected = !bulkPermanent,
                    onClick = { bulkPermanent = false },
                    label = { Text("Temporary (With Time)") },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("bulk_schedule_mode_temporary")
                )
            }
            if (!bulkPermanent) {
                val bulkHours = (bulkTempHoursText.toLongOrNull() ?: 24L).coerceIn(1L, 87600L)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        6L to "6 Hours",
                        24L to "1 Day",
                        72L to "3 Days",
                        168L to "7 Days",
                        720L to "30 Days"
                    ).forEach { (hrs, label) ->
                        FilterChip(
                            selected = bulkHours == hrs,
                            onClick = { bulkTempHoursText = hrs.toString() },
                            label = { Text(label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = bulkTempHoursText,
                    onValueChange = { if (it.all(Char::isDigit) && it.length <= 5) bulkTempHoursText = it },
                    label = { Text("Temporary Time Limit (Hours)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bulk_schedule_temp_hours_input")
                )
            }

            rows.forEachIndexed { index, draft ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Item #${index + 1}", style = MaterialTheme.typography.labelLarge)
                            if (rows.size > 1) {
                                TextButton(onClick = { rows.removeAt(index) }) { Text("Remove") }
                            }
                        }
                        OutlinedTextField(
                            value = draft.title,
                            onValueChange = { rows[index] = draft.copy(title = it.take(120)) },
                            label = { Text("Title") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = (draft.timeMinutes / 60L).toString(),
                                onValueChange = {
                                    val h = (it.toIntOrNull() ?: 0).coerceIn(0, 23)
                                    rows[index] = draft.copy(timeMinutes = h * 60L + (draft.timeMinutes % 60L))
                                },
                                label = { Text("Hour") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = (draft.timeMinutes % 60L).toString(),
                                onValueChange = {
                                    val m = (it.toIntOrNull() ?: 0).coerceIn(0, 59)
                                    rows[index] = draft.copy(timeMinutes = (draft.timeMinutes / 60L) * 60L + m)
                                },
                                label = { Text("Min") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = draft.durationMinutes.toString(),
                                onValueChange = {
                                    val d = (it.toLongOrNull() ?: 30L).coerceIn(1L, 1440L)
                                    rows[index] = draft.copy(durationMinutes = d)
                                },
                                label = { Text("Dur(m)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(
                            value = draft.notes,
                            onValueChange = { rows[index] = draft.copy(notes = it.take(1000)) },
                            label = { Text("Notes (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            FilledTonalButton(
                onClick = {
                    val lastTime = rows.lastOrNull()?.timeMinutes ?: 540L
                    rows.add(
                        ScheduleDraft(
                            title = "",
                            timeMinutes = (lastTime + 60L).coerceAtMost(1439L),
                            durationMinutes = 45L,
                            tagId = selectedTagId
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Add Another Row")
            }

            val resolvedBulkHours = (bulkTempHoursText.toLongOrNull() ?: 24L).coerceIn(1L, 87600L)
            val validRows = rows
                .filter { it.title.trim().isNotEmpty() }
                .map {
                    it.copy(
                        tagId = selectedTagId,
                        permanent = bulkPermanent,
                        tempDurationHours = if (bulkPermanent) 0L else resolvedBulkHours,
                        repeatDays = bulkRepeatDays
                    )
                }
            Button(
                onClick = { onSaveAll(validRows) },
                enabled = validRows.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_bulk_schedules_button"),
                colors = ButtonDefaults.buttonColors(containerColor = accentColor)
            ) {
                Text(
                    "Save ${validRows.size} Schedule Item(s)",
                    color = NamedColorPalette.onColorFor(accentColor)
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateCustomTagSheet(
    accentColor: Color,
    onDismiss: () -> Unit,
    onCreate: (name: String, colorName: String, permanent: Boolean, durationHours: Long) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var colorInput by remember { mutableStateOf("Magenta") }
    var permanent by remember { mutableStateOf(true) }
    var selectedHours by remember { mutableIntStateOf(24) }
    var customHoursText by remember { mutableStateOf("24") }

    val resolvedPreview = remember(colorInput) { NamedColorPalette.resolve(colorInput, accentColor) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Create Custom Tag",
                style = MaterialTheme.typography.headlineMedium,
                color = resolvedPreview.color
            )

            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 50) name = it },
                label = { Text("Tag Name") },
                placeholder = { Text("e.g., Exam Prep, Gym, Internship") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_tag_name_input")
            )

            OutlinedTextField(
                value = colorInput,
                onValueChange = { if (it.length <= 40) colorInput = it },
                label = { Text("Tag Color Name") },
                placeholder = { Text("e.g., Emerald, Coral, Gold, Midnight Blue") },
                singleLine = true,
                trailingIcon = {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(resolvedPreview.color)
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )

            Text("Duration Mode", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(
                    selected = permanent,
                    onClick = { permanent = true },
                    label = { Text("Permanent") }
                )
                FilterChip(
                    selected = !permanent,
                    onClick = { permanent = false },
                    label = { Text("Temporary (Time Limit)") }
                )
            }

            if (!permanent) {
                Text("Choose Time Limit", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        6 to "6 Hours",
                        24 to "1 Day",
                        72 to "3 Days",
                        168 to "7 Days",
                        720 to "30 Days"
                    ).forEach { (hrs, label) ->
                        FilterChip(
                            selected = selectedHours == hrs,
                            onClick = {
                                selectedHours = hrs
                                customHoursText = hrs.toString()
                            },
                            label = { Text(label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = customHoursText,
                    onValueChange = {
                        if (it.all(Char::isDigit) && it.length <= 5) {
                            customHoursText = it
                            selectedHours = it.toIntOrNull() ?: 24
                        }
                    },
                    label = { Text("Custom Time Limit (Hours)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Button(
                onClick = {
                    val hrs = (customHoursText.toLongOrNull() ?: 24L).coerceIn(1L, 87600L)
                    onCreate(name.trim(), resolvedPreview.canonicalName, permanent, hrs)
                },
                enabled = name.trim().isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_custom_tag_button"),
                colors = ButtonDefaults.buttonColors(containerColor = resolvedPreview.color)
            ) {
                Text(
                    text = "Create Tag",
                    color = NamedColorPalette.onColorFor(resolvedPreview.color)
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
