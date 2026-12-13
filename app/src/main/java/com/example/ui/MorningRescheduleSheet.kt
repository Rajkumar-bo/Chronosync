package com.example.ui

import android.app.TimePickerDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.PhonelinkSetup
import androidx.compose.material.icons.filled.ScheduleSend
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ScheduleItem
import com.example.data.formatTime12h
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NamedColorPalette
import com.example.viewmodel.MorningReschedulePlanner
import com.example.viewmodel.RecommendedReschedulePlan
import com.example.viewmodel.ReschedulePresetKind
import com.example.viewmodel.RescheduledSlotPreview
import com.example.viewmodel.SittingHealthMode

private enum class CandidateScopeFilter(val label: String) {
    MORNING_SITTING("Morning Sitting"),
    ALL_MORNING("All Morning"),
    CUSTOM_ALL("Include Preselected")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MorningRescheduleSheet(
    activeTagName: String,
    tagSchedules: List<ScheduleItem>,
    preselectedIds: Set<String> = emptySet(),
    accentColor: Color,
    onDismiss: () -> Unit,
    onApplyReschedule: (
        slots: List<RescheduledSlotPreview>,
        syncPhoneAlarmsAndTimers: Boolean,
        resetCompletedToday: Boolean
    ) -> Unit
) {
    val context = LocalContext.current
    val haptics = rememberChronoHaptics()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val onAccent = NamedColorPalette.onColorFor(accentColor)

    val morningAll = remember(tagSchedules) {
        MorningReschedulePlanner.morningCandidates(tagSchedules)
    }
    val morningSitting = remember(morningAll) {
        morningAll.filter { MorningReschedulePlanner.isSittingSchedule(it) }
    }
    val hasPreselection = preselectedIds.isNotEmpty()
    val preselectedItems = remember(tagSchedules, preselectedIds) {
        if (!hasPreselection) emptyList()
        else tagSchedules.filter { it.id in preselectedIds }
            .sortedWith(compareBy<ScheduleItem>({ it.timeMinutes }, { it.sortOrder }))
    }

    val initialScope = remember(hasPreselection, morningSitting, morningAll) {
        when {
            hasPreselection -> CandidateScopeFilter.CUSTOM_ALL
            morningSitting.isNotEmpty() -> CandidateScopeFilter.MORNING_SITTING
            else -> CandidateScopeFilter.ALL_MORNING
        }
    }
    var scopeFilter by remember { mutableStateOf(initialScope) }

    val visibleCandidates = remember(scopeFilter, morningAll, morningSitting, preselectedItems) {
        when (scopeFilter) {
            CandidateScopeFilter.MORNING_SITTING -> morningSitting.ifEmpty { morningAll }
            CandidateScopeFilter.ALL_MORNING -> morningAll
            CandidateScopeFilter.CUSTOM_ALL -> (morningAll + preselectedItems)
                .distinctBy { it.id }
                .sortedWith(compareBy<ScheduleItem>({ it.timeMinutes }, { it.sortOrder }))
        }
    }

    var selectedIds by remember {
        mutableStateOf(
            when {
                hasPreselection -> preselectedIds
                morningSitting.isNotEmpty() -> morningSitting.map { it.id }.toSet()
                else -> morningAll.map { it.id }.toSet()
            }
        )
    }

    val selectedItems = remember(visibleCandidates, tagSchedules, selectedIds) {
        tagSchedules
            .filter { it.id in selectedIds }
            .sortedWith(compareBy<ScheduleItem>({ it.timeMinutes }, { it.sortOrder }))
    }

    val recommendedPlans = remember(tagSchedules, selectedItems) {
        MorningReschedulePlanner.buildRecommendedPlans(
            tagItems = tagSchedules,
            selectedItems = selectedItems
        )
    }

    val defaultRecommendedPreset = remember(recommendedPlans) {
        recommendedPlans.firstOrNull { it.isRecommended }?.preset
            ?: ReschedulePresetKind.EVENING_FOCUS
    }
    var selectedPreset by remember(defaultRecommendedPreset) {
        mutableStateOf(defaultRecommendedPreset)
    }
    var customStartMinutes by remember { mutableLongStateOf(1035L) } // 05:15 PM default
    var customHealthMode by remember { mutableStateOf(SittingHealthMode.HEALTHY_30_MIN) }
    var avoidConflicts by remember { mutableStateOf(true) }
    var syncPhoneAlarmsAndTimers by remember { mutableStateOf(true) }
    var resetCompletedToday by remember { mutableStateOf(true) }

    val customPlan = remember(
        tagSchedules,
        selectedItems,
        customStartMinutes,
        customHealthMode,
        avoidConflicts
    ) {
        MorningReschedulePlanner.buildCustomPlan(
            tagItems = tagSchedules,
            selectedItems = selectedItems,
            customStartMinutes = customStartMinutes,
            healthMode = customHealthMode,
            avoidConflicts = avoidConflicts
        )
    }

    val activePlan: RecommendedReschedulePlan? = remember(
        selectedPreset,
        recommendedPlans,
        customPlan
    ) {
        if (selectedPreset == ReschedulePresetKind.CUSTOM) {
            customPlan
        } else {
            recommendedPlans.firstOrNull { it.preset == selectedPreset }
                ?: recommendedPlans.firstOrNull()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("morning_reschedule_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp)
        ) {
            // Hero Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(accentColor, accentColor.copy(alpha = 0.74f))
                        )
                    )
                    .padding(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(onAccent.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ScheduleSend,
                            contentDescription = null,
                            tint = onAccent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Shift Morning Sitting ($activeTagName)",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = onAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Reschedule skipped morning blocks to Evening or Night with healthy sitting caps & phone sync.",
                            style = MaterialTheme.typography.bodySmall,
                            color = onAccent.copy(alpha = 0.9f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // SECTION 1: Pick Morning Schedules
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "1. Select Morning Schedules (${selectedItems.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = {
                                    haptics.tick()
                                    val unfinishedIds = visibleCandidates
                                        .filterNot { it.isCompletedToday() }
                                        .map { it.id }
                                        .toSet()
                                    selectedIds = if (unfinishedIds.isNotEmpty()) unfinishedIds
                                    else visibleCandidates.map { it.id }.toSet()
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.testTag("reschedule_pick_unfinished_btn")
                            ) {
                                Text("Unfinished", maxLines = 1, softWrap = false)
                            }
                            TextButton(
                                onClick = {
                                    haptics.tick()
                                    val allVisibleIds = visibleCandidates.map { it.id }.toSet()
                                    selectedIds = if (allVisibleIds.isNotEmpty() && allVisibleIds.all { it in selectedIds }) {
                                        emptySet()
                                    } else {
                                        allVisibleIds
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.testTag("reschedule_toggle_all_btn")
                            ) {
                                val allChecked = visibleCandidates.isNotEmpty() && visibleCandidates.all { it.id in selectedIds }
                                Text(if (allChecked) "Clear" else "All", maxLines = 1, softWrap = false)
                            }
                        }
                    }

                    // Filter chips: Morning Sitting vs All Morning
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = scopeFilter == CandidateScopeFilter.MORNING_SITTING,
                            onClick = {
                                haptics.tick()
                                scopeFilter = CandidateScopeFilter.MORNING_SITTING
                                selectedIds = morningSitting.map { it.id }.toSet()
                            },
                            label = {
                                Text("Morning Sitting (${morningSitting.size})")
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accentColor.copy(alpha = 0.2f),
                                selectedLabelColor = accentColor
                            ),
                            modifier = Modifier.testTag("filter_morning_sitting_chip")
                        )
                        FilterChip(
                            selected = scopeFilter == CandidateScopeFilter.ALL_MORNING,
                            onClick = {
                                haptics.tick()
                                scopeFilter = CandidateScopeFilter.ALL_MORNING
                                selectedIds = morningAll.map { it.id }.toSet()
                            },
                            label = {
                                Text("All Morning (${morningAll.size})")
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accentColor.copy(alpha = 0.2f),
                                selectedLabelColor = accentColor
                            ),
                            modifier = Modifier.testTag("filter_all_morning_chip")
                        )
                        if (hasPreselection) {
                            FilterChip(
                                selected = scopeFilter == CandidateScopeFilter.CUSTOM_ALL,
                                onClick = {
                                    haptics.tick()
                                    scopeFilter = CandidateScopeFilter.CUSTOM_ALL
                                    selectedIds = preselectedIds
                                },
                                label = {
                                    Text("Your Selection (${preselectedIds.size})")
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accentColor.copy(alpha = 0.2f),
                                    selectedLabelColor = accentColor
                                )
                            )
                        }
                    }

                    if (visibleCandidates.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No morning schedules found in $activeTagName yet. Add morning study/sitting items or select items manually from the list.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(16.dp)
                                )
                        ) {
                            visibleCandidates.forEachIndexed { idx, item ->
                                val isChecked = item.id in selectedIds
                                val isSitting = MorningReschedulePlanner.isSittingSchedule(item)
                                val isBreak = MorningReschedulePlanner.isBreakSchedule(item)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            haptics.tick()
                                            selectedIds = if (isChecked) selectedIds - item.id else selectedIds + item.id
                                        }
                                        .background(
                                            if (isChecked) accentColor.copy(alpha = 0.08f)
                                            else Color.Transparent
                                        )
                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                        .testTag("reschedule_candidate_${item.id}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = {
                                            haptics.tick()
                                            selectedIds = if (isChecked) selectedIds - item.id else selectedIds + item.id
                                        },
                                        colors = CheckboxDefaults.colors(checkedColor = accentColor)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${formatTime12h(item.timeMinutes)} • ${item.durationMinutes}m",
                                                fontFamily = JetBrainsMonoFontFamily,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            val tagLabel = when {
                                                isSitting -> "Sitting"
                                                isBreak -> "Break"
                                                else -> "Morning"
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = if (isSitting) accentColor.copy(alpha = 0.16f)
                                                else MaterialTheme.colorScheme.surfaceVariant
                                            ) {
                                                Text(
                                                    text = tagLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isSitting) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                )
                                            }
                                            if (item.isCompletedToday()) {
                                                Text(
                                                    text = "Skipped/Done",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.tertiary
                                                )
                                            }
                                        }
                                    }
                                }
                                if (idx < visibleCandidates.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                }
                            }
                        }
                    }
                }

                // SECTION 2: Recommended Options + Custom
                if (selectedItems.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.HealthAndSafety,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "2. Recommended Health-Wise Options",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        recommendedPlans.forEach { plan ->
                            val isSelected = selectedPreset == plan.preset
                            RecommendedPlanCard(
                                plan = plan,
                                isSelected = isSelected,
                                accentColor = accentColor,
                                onClick = {
                                    haptics.tick()
                                    selectedPreset = plan.preset
                                }
                            )
                        }

                        // Custom Time & Health Pace Option
                        val isCustomSelected = selectedPreset == ReschedulePresetKind.CUSTOM
                        Surface(
                            onClick = {
                                haptics.tick()
                                selectedPreset = ReschedulePresetKind.CUSTOM
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = if (isCustomSelected) {
                                accentColor.copy(alpha = 0.12f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            },
                            border = BorderStroke(
                                width = if (isCustomSelected) 2.dp else 1.dp,
                                color = if (isCustomSelected) accentColor else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("preset_card_custom")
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
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Tune,
                                            contentDescription = null,
                                            tint = if (isCustomSelected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "Custom Time & Sitting Pace",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = formatTime12h(customStartMinutes),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = accentColor,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                AnimatedVisibility(
                                    visible = isCustomSelected,
                                    enter = expandVertically() + fadeIn(),
                                    exit = shrinkVertically() + fadeOut()
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(
                                            text = "Target Start Time",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            val quickStarts = listOf(
                                                870L to "2:30 PM",
                                                1035L to "5:15 PM (Eve)",
                                                1140L to "7:00 PM",
                                                1230L to "8:30 PM (Night)",
                                                1260L to "9:00 PM"
                                            )
                                            quickStarts.forEach { (mins, label) ->
                                                FilterChip(
                                                    selected = customStartMinutes == mins,
                                                    onClick = {
                                                        haptics.tick()
                                                        customStartMinutes = mins
                                                    },
                                                    label = { Text(label) }
                                                )
                                            }
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                val initH = (customStartMinutes / 60L).toInt()
                                                val initM = (customStartMinutes % 60L).toInt()
                                                TimePickerDialog(
                                                    context,
                                                    { _, hourOfDay, minute ->
                                                        customStartMinutes = (hourOfDay * 60L + minute).coerceIn(0L, 1439L)
                                                    },
                                                    initH,
                                                    initM,
                                                    false
                                                ).show()
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(Icons.Filled.AccessTime, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Pick Exact Start Time (${formatTime12h(customStartMinutes)})")
                                        }

                                        Text(
                                            text = "Health-Wise Sitting Duration Rule",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            SittingHealthMode.entries.forEach { mode ->
                                                FilterChip(
                                                    selected = customHealthMode == mode,
                                                    onClick = {
                                                        haptics.tick()
                                                        customHealthMode = mode
                                                    },
                                                    label = { Text(mode.shortLabel) }
                                                )
                                            }
                                        }
                                        Text(
                                            text = customHealthMode.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Skip around Dinner, Walks & Sleep",
                                                style = MaterialTheme.typography.bodySmall,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Switch(
                                                checked = avoidConflicts,
                                                onCheckedChange = { avoidConflicts = it },
                                                colors = SwitchDefaults.colors(checkedTrackColor = accentColor)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // SECTION 3: Preview & Phone Sync Switches
                if (activePlan != null && activePlan.slots.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "3. Shifted Timeline Preview (${activePlan.totalSittingMinutes}m sitting • ${activePlan.breakCount} stand break${if (activePlan.breakCount == 1) "" else "s"})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                activePlan.slots.forEachIndexed { index, slot ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                            Text(
                                                text = slot.item.title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = formatTime12h(slot.item.timeMinutes),
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                                    contentDescription = null,
                                                    tint = accentColor,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Text(
                                                    text = "${formatTime12h(slot.newTimeMinutes)} (${slot.newDurationMinutes}m)",
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = accentColor
                                                )
                                                if (slot.durationAdjusted) {
                                                    Text(
                                                        text = "• health cap",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = Color(0xFF10B981)
                                                    )
                                                }
                                            }
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = accentColor.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = slot.targetSectionLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = accentColor,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }

                                    if (index < activePlan.slots.lastIndex &&
                                        !MorningReschedulePlanner.isBreakSchedule(slot.item)
                                    ) {
                                        Text(
                                            text = "  ↳ 5m stand & stretch breathing gap",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF10B981)
                                        )
                                    }
                                }
                            }
                        }

                        // Phone Sync Settings
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.PhonelinkSetup,
                                            contentDescription = null,
                                            tint = accentColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column {
                                            Text(
                                                text = "Sync Phone Alarms & Timers",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                text = "Updates linked phone alarms, multi-timers & alerts",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = syncPhoneAlarmsAndTimers,
                                        onCheckedChange = { syncPhoneAlarmsAndTimers = it },
                                        colors = SwitchDefaults.colors(checkedTrackColor = accentColor)
                                    )
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = "Re-arm Skipped Items for Today",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "Clears morning auto-skip/done ticks so tonight runs",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = resetCompletedToday,
                                        onCheckedChange = { resetCompletedToday = it },
                                        colors = SwitchDefaults.colors(checkedTrackColor = accentColor)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Footer Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(0.36f).heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        val planToApply = activePlan ?: return@Button
                        if (planToApply.slots.isEmpty()) return@Button
                        haptics.confirm()
                        onApplyReschedule(
                            planToApply.slots,
                            syncPhoneAlarmsAndTimers,
                            resetCompletedToday
                        )
                        onDismiss()
                    },
                    enabled = activePlan != null && activePlan.slots.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor,
                        contentColor = onAccent
                    ),
                    modifier = Modifier
                        .weight(0.64f)
                        .heightIn(min = 48.dp)
                        .testTag("apply_morning_reschedule_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    val count = activePlan?.slots?.size ?: 0
                    Text(
                        text = if (count > 0) "Shift $count & Sync Phone" else "Select Items",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun RecommendedPlanCard(
    plan: RecommendedReschedulePlan,
    isSelected: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    val icon = when (plan.preset) {
        ReschedulePresetKind.EVENING_FOCUS -> Icons.Filled.WbTwilight
        ReschedulePresetKind.BALANCED_SPLIT -> Icons.Filled.AutoAwesome
        ReschedulePresetKind.NIGHT_CALM -> Icons.Filled.NightsStay
        ReschedulePresetKind.AFTERNOON_RECOVERY -> Icons.Filled.AccessTime
        ReschedulePresetKind.CUSTOM -> Icons.Filled.Tune
    }
    val emerald = Color(0xFF10B981)

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) {
            accentColor.copy(alpha = 0.13f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        },
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = when {
                isSelected -> accentColor
                plan.isRecommended -> emerald.copy(alpha = 0.55f)
                else -> MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("preset_card_${plan.preset.name.lowercase()}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = plan.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!plan.badgeText.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (plan.isRecommended) emerald.copy(alpha = 0.18f)
                        else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (plan.isRecommended) {
                                Icon(
                                    imageVector = Icons.Filled.Star,
                                    contentDescription = null,
                                    tint = emerald,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                            Text(
                                text = plan.badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (plan.isRecommended) emerald else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Text(
                text = plan.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${plan.healthMode.shortLabel} • ${plan.totalSittingMinutes}m total",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurface
                )
                if (!plan.fitsCleanlyInWindow) {
                    Text(
                        text = "• extends near next anchor",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }
        }
    }
}
