package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.HistoryToggleOff
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ScheduleSend
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BuiltInTags
import com.example.data.CustomTag
import com.example.data.ScheduleItem
import com.example.data.formatTime12h
import com.example.data.todayDateKey
import com.example.data.todayWeekdayIso
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalSectionColors
import com.example.ui.theme.NamedColorPalette
import com.example.viewmodel.ScheduledMultiTimerPlanner
import com.example.viewmodel.SkippedClassHealthyShifter
import com.example.viewmodel.SkippedClassShiftPlan

private const val FILTER_ALL_CUSTOM_AND_BUILT_IN = "__all_tags__"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkippedClassHealthyShiftSheet(
    allSchedules: List<ScheduleItem>,
    customTags: List<CustomTag>,
    initialTagFilterId: String,
    initialSelectedIds: Set<String> = emptySet(),
    selectedDayIso: Int? = todayWeekdayIso(),
    maxStudyMinutes: Int,
    stretchBreakMinutes: Int,
    dailySittingLimitMinutes: Int,
    accentColor: Color,
    onDismiss: () -> Unit,
    onApplyShift: (SkippedClassShiftPlan) -> Unit
) {
    val sectionColors = LocalSectionColors.current
    val haptics = rememberChronoHaptics()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val nowMinutes = remember { ScheduledMultiTimerPlanner.currentSecondsOfDay() / 60L }
    val todayKey = remember { todayDateKey() }

    val initialFilter = remember(initialTagFilterId, initialSelectedIds, allSchedules) {
        when {
            initialSelectedIds.size > 1 -> FILTER_ALL_CUSTOM_AND_BUILT_IN
            initialTagFilterId == SCHEDULE_HISTORY_SECTION_ID -> FILTER_ALL_CUSTOM_AND_BUILT_IN
            allSchedules.any { ScheduledMultiTimerPlanner.matchesTag(initialTagFilterId, it.tagId, customTags) } ->
                initialTagFilterId
            else -> FILTER_ALL_CUSTOM_AND_BUILT_IN
        }
    }

    var activeTagFilter by remember { mutableStateOf(initialFilter) }
    var selectedIds by remember {
        mutableStateOf(
            if (initialSelectedIds.isNotEmpty()) {
                initialSelectedIds
            } else {
                SkippedClassHealthyShifter.suggestMissedTodayIds(
                    schedules = allSchedules,
                    nowMinutes = nowMinutes,
                    todayKey = todayKey,
                    tagFilterId = if (initialFilter == FILTER_ALL_CUSTOM_AND_BUILT_IN) null else initialFilter,
                    customTags = customTags,
                    dayOfWeekIso = selectedDayIso
                )
            }
        )
    }

    val afterLastTakenMinutes = remember(allSchedules, selectedIds, todayKey, stretchBreakMinutes, selectedDayIso) {
        SkippedClassHealthyShifter.afterLastTakenClassMinutes(
            allSchedules = allSchedules,
            selectedSkippedIds = selectedIds,
            todayKey = todayKey,
            stretchBreakMinutes = stretchBreakMinutes,
            dayOfWeekIso = selectedDayIso
        )
    }
    val afterLastClassMinutes = remember(allSchedules, selectedIds, todayKey, stretchBreakMinutes, selectedDayIso) {
        SkippedClassHealthyShifter.afterLastClassStartMinutes(
            allSchedules = allSchedules,
            selectedSkippedIds = selectedIds,
            todayKey = todayKey,
            stretchBreakMinutes = stretchBreakMinutes,
            dayOfWeekIso = selectedDayIso
        )
    }
    val recommendedAnchorMinutes = remember(allSchedules, selectedIds, nowMinutes, todayKey, stretchBreakMinutes, selectedDayIso) {
        SkippedClassHealthyShifter.resolvedDefaultAnchorMinutes(
            allSchedules = allSchedules,
            selectedSkippedIds = selectedIds,
            nowMinutes = nowMinutes,
            todayKey = todayKey,
            stretchBreakMinutes = stretchBreakMinutes,
            dayOfWeekIso = selectedDayIso
        )
    }

    var hasCustomAnchor by remember { mutableStateOf(false) }
    var anchorStartMinutes by remember {
        mutableLongStateOf(recommendedAnchorMinutes)
    }
    LaunchedEffect(recommendedAnchorMinutes, hasCustomAnchor) {
        if (!hasCustomAnchor) {
            anchorStartMinutes = recommendedAnchorMinutes
        }
    }
    var showCustomTimePicker by remember { mutableStateOf(false) }
    var enforceDailyCap by remember { mutableStateOf(true) }

    val tagFilterOptions = remember(allSchedules, customTags) {
        buildList {
            add(Triple(FILTER_ALL_CUSTOM_AND_BUILT_IN, "All (${allSchedules.size})", accentColor))
            val collegeCount = allSchedules.count { it.tagId == BuiltInTags.COLLEGE }
            val vacationCount = allSchedules.count { it.tagId == BuiltInTags.VACATION }
            val callCount = allSchedules.count { it.tagId == BuiltInTags.CALL_LIST }
            add(Triple(BuiltInTags.COLLEGE, "College ($collegeCount)", sectionColors.college))
            add(Triple(BuiltInTags.VACATION, "Vacation ($vacationCount)", sectionColors.vacation))
            add(Triple(BuiltInTags.CALL_LIST, "Call List ($callCount)", sectionColors.tags))
            customTags.forEach { tag ->
                val count = allSchedules.count {
                    ScheduledMultiTimerPlanner.matchesTag(tag.id, it.tagId, customTags)
                }
                val color = NamedColorPalette.resolve(tag.colorName, sectionColors.tags).color
                add(Triple(tag.id, "${tag.name} ($count)", color))
            }
        }
    }

    val visibleClasses = remember(allSchedules, activeTagFilter, customTags, selectedDayIso, initialSelectedIds) {
        val sorted = allSchedules
            .filter { selectedDayIso == null || it.runsOnDay(selectedDayIso) || it.id in initialSelectedIds }
            .sortedWith(compareBy<ScheduleItem>({ it.timeMinutes }, { it.sortOrder }))
        if (activeTagFilter == FILTER_ALL_CUSTOM_AND_BUILT_IN) {
            sorted
        } else {
            sorted.filter { ScheduledMultiTimerPlanner.matchesTag(activeTagFilter, it.tagId, customTags) }
        }
    }

    val plan = remember(
        allSchedules,
        selectedIds,
        anchorStartMinutes,
        maxStudyMinutes,
        stretchBreakMinutes,
        dailySittingLimitMinutes,
        enforceDailyCap,
        selectedDayIso
    ) {
        SkippedClassHealthyShifter.planHealthyShift(
            allSchedules = allSchedules,
            selectedSkippedIds = selectedIds,
            anchorStartMinutes = anchorStartMinutes,
            maxContinuousMinutes = maxStudyMinutes,
            stretchBreakMinutes = stretchBreakMinutes,
            dailySittingCapMinutes = dailySittingLimitMinutes,
            enforceDailyCap = enforceDailyCap,
            dayOfWeekIso = selectedDayIso
        )
    }

    val capRatio by animateFloatAsState(
        targetValue = (plan.projectedDailySittingMinutes.toFloat() / dailySittingLimitMinutes.coerceAtLeast(1).toFloat())
            .coerceIn(0f, 1.2f),
        animationSpec = tween(260),
        label = "daily_sitting_ratio"
    )
    val capBarColor by animateColorAsState(
        targetValue = when {
            plan.deferredCount > 0 || plan.exceedsDailyCap -> MaterialTheme.colorScheme.error
            capRatio >= 0.85f -> sectionColors.vacation
            else -> accentColor
        },
        animationSpec = tween(220),
        label = "daily_sitting_color"
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            // Header
            item(key = "healthy_shift_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ThreeDOrbIconBadge(
                        icon = Icons.Filled.ScheduleSend,
                        tint = accentColor,
                        contentDescription = null,
                        size = 44.dp,
                        iconSize = 22.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Shift Skipped Classes (Healthy Limits)",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Pick skipped classes from any custom or built-in tag — auto-spaced with breaks & daily sitting limits.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Daily Sitting Limit Meter Card
            item(key = "daily_sitting_meter") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, capBarColor.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .threeDDepthCard(accentColor = capBarColor, cornerRadius = 18.dp, elevation = 6.dp)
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
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.HealthAndSafety, contentDescription = null, tint = capBarColor, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Daily Sitting Load",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = "${plan.projectedDailySittingMinutes}m / ${dailySittingLimitMinutes}m cap",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = capBarColor
                            )
                        }

                        LinearProgressIndicator(
                            progress = { capRatio.coerceIn(0f, 1f) },
                            color = capBarColor,
                            trackColor = capBarColor.copy(alpha = 0.16f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatPill("${maxStudyMinutes}m max block", accentColor)
                            StatPill("${stretchBreakMinutes}m stretch", sectionColors.tags)
                            StatPill("${plan.existingSeatedTodayMinutes}m fixed + ${plan.shiftedSittingMinutesToday}m shifted", capBarColor)
                            if (plan.splitClassCount > 0) {
                                StatPill("${plan.splitClassCount} auto-split", sectionColors.ai)
                            }
                        }
                    }
                }
            }

            // Any Custom / Built-In Tag Filter Strip
            item(key = "custom_tag_filter_strip") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Select Custom / Tag Section",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (selectedIds.isNotEmpty()) {
                            Text(
                                text = "${selectedIds.size} class${if (selectedIds.size == 1) "" else "es"} picked",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = accentColor
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        tagFilterOptions.forEach { (tagId, label, chipColor) ->
                            val isSelected = activeTagFilter == tagId
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    haptics.tick()
                                    activeTagFilter = tagId
                                },
                                label = { Text(label, maxLines = 1) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = chipColor.copy(alpha = 0.22f),
                                    selectedLabelColor = chipColor
                                ),
                                modifier = Modifier.testTag("shift_filter_tag_$tagId")
                            )
                        }
                    }
                }
            }

            // Quick selection pills
            item(key = "quick_select_controls") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            haptics.tick()
                            val missed = SkippedClassHealthyShifter.suggestMissedTodayIds(
                                schedules = visibleClasses,
                                nowMinutes = nowMinutes,
                                todayKey = todayKey,
                                dayOfWeekIso = selectedDayIso
                            )
                            selectedIds = selectedIds + missed
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("shift_select_missed_button")
                    ) {
                        Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp), tint = accentColor)
                        Spacer(Modifier.width(6.dp))
                        Text("Pick Missed Earlier", color = accentColor)
                    }

                    val visibleIds = visibleClasses.map { it.id }.toSet()
                    val allVisibleSelected = visibleIds.isNotEmpty() && visibleIds.all { it in selectedIds }
                    TextButton(
                        onClick = {
                            haptics.tick()
                            selectedIds = if (allVisibleSelected) selectedIds - visibleIds else selectedIds + visibleIds
                        },
                        modifier = Modifier.testTag("shift_toggle_all_visible_button")
                    ) {
                        Text(if (allVisibleSelected) "Uncheck Visible" else "Select All Visible")
                    }

                    if (selectedIds.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                haptics.tick()
                                selectedIds = emptySet()
                            },
                            modifier = Modifier.testTag("shift_clear_all_button")
                        ) {
                            Text("Clear (${selectedIds.size})", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            // Skipped Class Multi-Select List
            if (visibleClasses.isEmpty()) {
                item(key = "empty_visible_classes") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No schedule items found in this tag yet. Switch tags above or add classes first.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                items(visibleClasses, key = { "pick_${it.id}" }) { item ->
                    val checked = item.id in selectedIds
                    val itemColor = resolveItemAccent(item.tagId, customTags, sectionColors)
                    val needsSplit = item.durationMinutes > maxStudyMinutes.toLong()
                    val tagName = BuiltInTags.displayName(item.tagId, customTags)
                    val isDoneToday = item.isCompletedToday(todayKey)

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (checked) itemColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
                        border = BorderStroke(
                            width = if (checked) 1.5.dp else 1.dp,
                            color = if (checked) itemColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                haptics.tick()
                                selectedIds = if (checked) selectedIds - item.id else selectedIds + item.id
                            }
                            .testTag("shift_pick_class_${item.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    haptics.tick()
                                    selectedIds = if (isChecked) selectedIds + item.id else selectedIds - item.id
                                },
                                colors = CheckboxDefaults.colors(checkedColor = itemColor)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = itemColor.copy(alpha = 0.18f)
                                    ) {
                                        Text(
                                            text = tagName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = itemColor,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                            maxLines = 1
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "${formatTime12h(item.timeMinutes)} • ${item.durationMinutes}m",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (item.repeatDays.isNotEmpty()) {
                                        Text(
                                            text = item.repeatDaysLabel(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = itemColor,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    if (needsSplit) {
                                        Text(
                                            text = "Auto-splits (>${maxStudyMinutes}m)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = accentColor,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    if (isDoneToday) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = "Completed today",
                                            tint = sectionColors.tags,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Start Window & Daily Cap Enforcement Card
            item(key = "shift_timing_controls") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Shift Starting At", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = formatTime12h(anchorStartMinutes),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = accentColor
                                )
                                val anchorSourceNote = when {
                                    afterLastTakenMinutes != null && anchorStartMinutes == afterLastTakenMinutes ->
                                        "Right after your last taken class (+${stretchBreakMinutes}m break)"
                                    afterLastClassMinutes != null && anchorStartMinutes == afterLastClassMinutes ->
                                        "Right after your last scheduled class (+${stretchBreakMinutes}m break)"
                                    hasCustomAnchor -> "Custom start time selected"
                                    else -> "Earliest free window from current time"
                                }
                                Text(
                                    text = anchorSourceNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        haptics.tick()
                                        hasCustomAnchor = true
                                        anchorStartMinutes = (anchorStartMinutes - 15L).coerceAtLeast(0L)
                                    },
                                    modifier = Modifier.testTag("shift_anchor_minus_15")
                                ) {
                                    Icon(Icons.Filled.Remove, contentDescription = "Move start 15 minutes earlier", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = {
                                        haptics.tick()
                                        hasCustomAnchor = true
                                        anchorStartMinutes = (anchorStartMinutes + 15L).coerceAtMost(1380L)
                                    },
                                    modifier = Modifier.testTag("shift_anchor_plus_15")
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = "Move start 15 minutes later", modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val nowSlot = SkippedClassHealthyShifter.defaultAnchorStartMinutes(nowMinutes)
                            if (afterLastTakenMinutes != null) {
                                FilterChip(
                                    selected = anchorStartMinutes == afterLastTakenMinutes,
                                    onClick = {
                                        haptics.tick()
                                        hasCustomAnchor = false
                                        anchorStartMinutes = afterLastTakenMinutes
                                    },
                                    label = { Text("After Taken (${formatTime12h(afterLastTakenMinutes)})") },
                                    modifier = Modifier.testTag("shift_anchor_after_taken_chip")
                                )
                            }
                            if (afterLastClassMinutes != null && afterLastClassMinutes != afterLastTakenMinutes) {
                                FilterChip(
                                    selected = anchorStartMinutes == afterLastClassMinutes,
                                    onClick = {
                                        haptics.tick()
                                        hasCustomAnchor = false
                                        anchorStartMinutes = afterLastClassMinutes
                                    },
                                    label = { Text("After Last (${formatTime12h(afterLastClassMinutes)})") },
                                    modifier = Modifier.testTag("shift_anchor_after_last_chip")
                                )
                            }
                            FilterChip(
                                selected = anchorStartMinutes == nowSlot,
                                onClick = {
                                    haptics.tick()
                                    hasCustomAnchor = true
                                    anchorStartMinutes = nowSlot
                                },
                                label = { Text("Now (${formatTime12h(nowSlot)})") },
                                modifier = Modifier.testTag("shift_anchor_now_chip")
                            )
                            OutlinedButton(
                                onClick = {
                                    haptics.tick()
                                    showCustomTimePicker = true
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("shift_anchor_custom_time_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AccessTime,
                                    contentDescription = "Choose custom start time",
                                    tint = accentColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Custom Time", color = accentColor, maxLines = 1)
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Enforce Daily Healthy Sitting Cap", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(
                                    text = "Automatically pause overflow past ${dailySittingLimitMinutes}m/day",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = enforceDailyCap,
                                onCheckedChange = {
                                    haptics.toggle(it)
                                    enforceDailyCap = it
                                },
                                colors = SwitchDefaults.colors(checkedTrackColor = accentColor),
                                modifier = Modifier.testTag("shift_enforce_daily_cap_switch")
                            )
                        }
                    }
                }
            }

            // Live Healthy Plan Preview
            item(key = "shift_plan_preview_header") {
                AnimatedVisibility(visible = plan.slots.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Healthy Shift Preview (${plan.scheduledTodayCount} today, ${plan.stretchBreakCount} stretch break${if (plan.stretchBreakCount == 1) "" else "s"})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = accentColor
                        )
                        if (plan.deferredCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "${plan.deferredCount} block(s) exceed your ${dailySittingLimitMinutes}m daily healthy sitting limit and will be safely paused for tomorrow.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }

            items(plan.slots, key = { "preview_${it.sourceItem.id}_p${it.partIndex}" }) { slot ->
                val slotColor = resolveItemAccent(slot.sourceItem.tagId, customTags, sectionColors)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (slot.deferredOverDailyCap) {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f)
                        } else {
                            slotColor.copy(alpha = 0.12f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (slot.deferredOverDailyCap) {
                                MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                            } else {
                                slotColor.copy(alpha = 0.35f)
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = slot.resultingTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val subtitle = if (slot.deferredOverDailyCap) {
                                    slot.deferralReason
                                } else {
                                    "${formatTime12h(slot.originalTimeMinutes)} -> ${formatTime12h(slot.shiftedStartMinutes)} (${slot.shiftedDurationMinutes}m)"
                                }
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = if (slot.deferredOverDailyCap) MaterialTheme.typography.bodySmall.fontFamily else JetBrainsMonoFontFamily,
                                    color = if (slot.deferredOverDailyCap) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (slot.deferredOverDailyCap) {
                                Icon(
                                    imageVector = Icons.Filled.PauseCircleOutline,
                                    contentDescription = "Deferred by daily cap",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = slotColor.copy(alpha = 0.2f)
                                ) {
                                    Text(
                                        text = "${slot.shiftedDurationMinutes}m",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = slotColor,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (!slot.deferredOverDailyCap && slot.stretchBreakAfterMinutes > 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SelfImprovement,
                                contentDescription = null,
                                tint = sectionColors.tags,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Auto ${slot.stretchBreakAfterMinutes}m ergonomic stretch break",
                                style = MaterialTheme.typography.labelSmall,
                                color = sectionColors.tags,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Primary Apply CTA
            item(key = "shift_apply_footer") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            haptics.confirm()
                            onApplyShift(plan)
                            onDismiss()
                        },
                        enabled = plan.slots.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                        modifier = Modifier
                            .weight(1.6f)
                            .testTag("apply_healthy_shift_button")
                    ) {
                        val onAccent = NamedColorPalette.onColorFor(accentColor)
                        Icon(Icons.Filled.HistoryToggleOff, contentDescription = null, tint = onAccent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (plan.slots.isEmpty()) "Select Classes"
                            else "Apply Healthy Shift (${plan.selectedSourceClassCount})",
                            color = onAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    if (showCustomTimePicker) {
        val initHour = (anchorStartMinutes / 60L).toInt().coerceIn(0, 23)
        val initMinute = (anchorStartMinutes % 60L).toInt().coerceIn(0, 59)
        val pickerState = rememberTimePickerState(
            initialHour = initHour,
            initialMinute = initMinute,
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { showCustomTimePicker = false },
            title = {
                Text(
                    text = "Shift Skipped Classes After",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Pick exact start time for skipped classes:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TimePicker(
                        state = pickerState,
                        colors = TimePickerDefaults.colors(
                            selectorColor = accentColor,
                            clockDialSelectedContentColor = NamedColorPalette.onColorFor(accentColor),
                            timeSelectorSelectedContainerColor = accentColor.copy(alpha = 0.22f),
                            timeSelectorSelectedContentColor = accentColor
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptics.confirm()
                        hasCustomAnchor = true
                        anchorStartMinutes = (pickerState.hour * 60L + pickerState.minute).coerceIn(0L, 1380L)
                        showCustomTimePicker = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                    modifier = Modifier.testTag("shift_custom_time_confirm_button")
                ) {
                    Text("Set Time", color = NamedColorPalette.onColorFor(accentColor))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCustomTimePicker = false },
                    modifier = Modifier.testTag("shift_custom_time_cancel_button")
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun StatPill(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.16f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

private fun resolveItemAccent(
    tagId: String,
    customTags: List<CustomTag>,
    sectionColors: com.example.ui.theme.SectionColorScheme
): Color = when (tagId) {
    BuiltInTags.COLLEGE -> sectionColors.college
    BuiltInTags.VACATION -> sectionColors.vacation
    BuiltInTags.CALL_LIST -> sectionColors.tags
    else -> customTags.firstOrNull { it.id == tagId }
        ?.let { NamedColorPalette.resolve(it.colorName, sectionColors.tags).color }
        ?: sectionColors.tags
}
