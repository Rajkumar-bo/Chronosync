package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.PhonelinkSetup
import androidx.compose.material.icons.filled.ScheduleSend
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ScheduleItem
import com.example.data.formatTime12h
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NamedColorPalette
import com.example.viewmodel.MorningReschedulePlanner
import com.example.viewmodel.RescheduledSlotPreview
import com.example.viewmodel.SittingHealthMode
import java.util.Calendar
import kotlin.math.roundToLong

private enum class BatchShiftScope(val label: String) {
    SKIPPED_STUDY("Skipped"),
    ALL_STUDY("Morning Study"),
    ALL_MORNING("All Morning")
}

/**
 * Dedicated 1-click Morning Schedule Batch-Shift Dialog.
 * Auto-detects skipped morning study slots and lets the user slide them cleanly into
 * evening hours via an interactive evening start slider + quick presets, with instant
 * before -> after timeline preview, conflict avoidance, phone sync, and 1-click apply.
 */
@Composable
fun MorningBatchShiftDialog(
    activeTagName: String,
    tagSchedules: List<ScheduleItem>,
    preselectedIds: Set<String> = emptySet(),
    accentColor: Color,
    maxStudyMinutes: Int = HealthLimitPreferences.DEFAULT_MAX_STUDY_MINUTES,
    stretchBreakMinutes: Int = HealthLimitPreferences.DEFAULT_STRETCH_BREAK_MINUTES,
    onDismiss: () -> Unit,
    onOpenAdvancedSheet: (Set<String>) -> Unit,
    onApplyBatchShift: (
        slots: List<RescheduledSlotPreview>,
        syncPhoneAlarmsAndTimers: Boolean,
        resetCompletedToday: Boolean
    ) -> Unit
) {
    val haptics = rememberChronoHaptics()
    val onAccent = NamedColorPalette.onColorFor(accentColor)
    val eveningAmber = Color(0xFFF59E0B)
    val twilightIndigo = Color(0xFF6366F1)
    val healthEmerald = Color(0xFF10B981)

    val currentMinutesOfDay = remember {
        val cal = Calendar.getInstance()
        (cal.get(Calendar.HOUR_OF_DAY) * 60L + cal.get(Calendar.MINUTE)).coerceIn(0L, 1439L)
    }

    val morningAll = remember(tagSchedules) {
        MorningReschedulePlanner.morningCandidates(tagSchedules)
    }
    val skippedResult = remember(tagSchedules, currentMinutesOfDay) {
        MorningReschedulePlanner.skippedMorningStudyCandidates(tagSchedules, currentMinutesOfDay)
    }
    val skippedIdSet = remember(skippedResult) {
        skippedResult.skippedSlots.map { it.id }.toSet()
    }

    val initialScope = remember(skippedResult, morningAll) {
        when {
            skippedResult.skippedSlots.isNotEmpty() -> BatchShiftScope.SKIPPED_STUDY
            skippedResult.allMorningStudy.isNotEmpty() -> BatchShiftScope.ALL_STUDY
            else -> BatchShiftScope.ALL_MORNING
        }
    }
    var activeScope by remember { mutableStateOf(initialScope) }

    val visibleSlots = remember(activeScope, skippedResult, morningAll, preselectedIds, tagSchedules) {
        val base = when (activeScope) {
            BatchShiftScope.SKIPPED_STUDY -> skippedResult.skippedSlots.ifEmpty { skippedResult.allMorningStudy }
            BatchShiftScope.ALL_STUDY -> skippedResult.allMorningStudy.ifEmpty { morningAll }
            BatchShiftScope.ALL_MORNING -> morningAll
        }
        if (preselectedIds.isNotEmpty()) {
            val pre = tagSchedules.filter { it.id in preselectedIds }
            (base + pre).distinctBy { it.id }
                .sortedWith(compareBy<ScheduleItem>({ it.timeMinutes }, { it.sortOrder }))
        } else {
            base
        }
    }

    var selectedIds by remember {
        mutableStateOf(
            when {
                preselectedIds.isNotEmpty() -> preselectedIds
                skippedResult.recommendedDefaultSelection.isNotEmpty() ->
                    skippedResult.recommendedDefaultSelection.map { it.id }.toSet()
                else -> morningAll.map { it.id }.toSet()
            }
        )
    }

    val selectedItems = remember(tagSchedules, selectedIds) {
        tagSchedules
            .filter { it.id in selectedIds }
            .sortedWith(compareBy<ScheduleItem>({ it.timeMinutes }, { it.sortOrder }))
    }

    var eveningStartMinutes by remember {
        mutableLongStateOf(
            MorningReschedulePlanner.defaultEveningSlideStartMinutes(tagSchedules, selectedIds)
        )
    }
    var healthMode by remember { mutableStateOf(SittingHealthMode.HEALTHY_30_MIN) }
    var avoidConflicts by remember { mutableStateOf(true) }
    var syncPhoneAlarmsAndTimers by remember { mutableStateOf(true) }

    val shiftPlan = remember(
        tagSchedules,
        selectedItems,
        eveningStartMinutes,
        healthMode,
        avoidConflicts,
        maxStudyMinutes,
        stretchBreakMinutes
    ) {
        MorningReschedulePlanner.buildEveningSlidePlan(
            tagItems = tagSchedules,
            selectedItems = selectedItems,
            eveningStartMinutes = eveningStartMinutes,
            healthMode = healthMode,
            avoidConflicts = avoidConflicts,
            maxStudyMinutes = maxStudyMinutes,
            stretchBreakMinutes = stretchBreakMinutes
        )
    }

    val previewByItemId = remember(shiftPlan) {
        shiftPlan?.slots?.associateBy { it.item.id }.orEmpty()
    }

    val sliderFraction = (
        (eveningStartMinutes - MorningReschedulePlanner.EVENING_SLIDER_MIN_MINUTES).toFloat() /
            (MorningReschedulePlanner.EVENING_SLIDER_MAX_MINUTES - MorningReschedulePlanner.EVENING_SLIDER_MIN_MINUTES).toFloat()
        ).coerceIn(0f, 1f)
    val smoothArrowShift by animateFloatAsState(
        targetValue = sliderFraction * 8f,
        animationSpec = ChronoSpringSpecs.PillGlide,
        label = "evening_slide_arrow_shift"
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .threeDDepthCard(
                        accentColor = accentColor,
                        cornerRadius = 26.dp,
                        elevation = 18.dp,
                        interactiveTilt = false,
                        animateEntrance = true
                    )
                    .testTag("morning_batch_shift_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Twilight 3D Dialog Header
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        accentColor,
                                        twilightIndigo.copy(alpha = 0.88f)
                                    )
                                )
                            )
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ThreeDOrbIconBadge(
                                icon = Icons.Filled.WbTwilight,
                                tint = eveningAmber,
                                contentDescription = null,
                                size = 40.dp,
                                iconSize = 20.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Morning → Evening Shift",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = onAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$activeTagName • Slide skipped morning study into evening in 1 click",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = onAccent.copy(alpha = 0.90f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    haptics.tick()
                                    onDismiss()
                                },
                                modifier = Modifier.testTag("batch_shift_close_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Close morning batch shift dialog",
                                    tint = onAccent
                                )
                            }
                        }
                    }

                    // Scrollable core body
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Evening Target Hour Slider + Quick Evening Presets Card
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f)),
                            modifier = Modifier.fillMaxWidth()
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
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.WbSunny,
                                            contentDescription = null,
                                            tint = eveningAmber,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                            contentDescription = null,
                                            tint = accentColor,
                                            modifier = Modifier
                                                .size(15.dp)
                                                .graphicsLayer { translationX = smoothArrowShift }
                                        )
                                        Icon(
                                            imageVector = Icons.Filled.WbTwilight,
                                            contentDescription = null,
                                            tint = twilightIndigo,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(2.dp))
                                        Text(
                                            text = "Evening Target Start",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = accentColor.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = formatTime12h(eveningStartMinutes),
                                            fontFamily = JetBrainsMonoFontFamily,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = accentColor,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                Slider(
                                    value = eveningStartMinutes.toFloat(),
                                    onValueChange = { raw ->
                                        val snapped = ((raw / 15f).roundToLong() * 15L).coerceIn(
                                            MorningReschedulePlanner.EVENING_SLIDER_MIN_MINUTES,
                                            MorningReschedulePlanner.EVENING_SLIDER_MAX_MINUTES
                                        )
                                        if (snapped != eveningStartMinutes) {
                                            eveningStartMinutes = snapped
                                        }
                                    },
                                    valueRange = MorningReschedulePlanner.EVENING_SLIDER_MIN_MINUTES.toFloat()..
                                        MorningReschedulePlanner.EVENING_SLIDER_MAX_MINUTES.toFloat(),
                                    steps = 19,
                                    colors = SliderDefaults.colors(
                                        thumbColor = accentColor,
                                        activeTrackColor = accentColor,
                                        inactiveTrackColor = accentColor.copy(alpha = 0.22f)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("evening_target_hour_slider")
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "4:30 PM",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = shiftPlan?.windowSummary?.takeIf { it.isNotBlank() } ?: "Select slots below",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = accentColor
                                    )
                                    Text(
                                        text = "9:30 PM",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                // 1-tap evening hour presets
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val eveningPresets = listOf(
                                        1020L to "5:00 PM",
                                        1080L to "6:00 PM",
                                        1140L to "7:00 PM",
                                        1230L to "8:30 PM"
                                    )
                                    eveningPresets.forEach { (mins, label) ->
                                        FilterChip(
                                            selected = eveningStartMinutes == mins,
                                            onClick = {
                                                haptics.tick()
                                                eveningStartMinutes = mins
                                            },
                                            label = {
                                                Text(
                                                    text = label,
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = accentColor.copy(alpha = 0.22f),
                                                selectedLabelColor = accentColor
                                            ),
                                            modifier = Modifier.testTag("evening_preset_$mins")
                                        )
                                    }
                                }
                            }
                        }

                        // Scope Filter Chips + Quick Select All/Clear
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Morning Study Slots (${selectedItems.size}/${visibleSlots.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                TextButton(
                                    onClick = {
                                        haptics.tick()
                                        val allIds = visibleSlots.map { it.id }.toSet()
                                        selectedIds = if (allIds.isNotEmpty() && allIds.all { it in selectedIds }) {
                                            emptySet()
                                        } else {
                                            allIds
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("batch_shift_select_all_toggle")
                                ) {
                                    val allSelected = visibleSlots.isNotEmpty() && visibleSlots.all { it.id in selectedIds }
                                    Text(if (allSelected) "Clear" else "Select All")
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (skippedResult.skippedSlots.isNotEmpty()) {
                                    FilterChip(
                                        selected = activeScope == BatchShiftScope.SKIPPED_STUDY,
                                        onClick = {
                                            haptics.tick()
                                            activeScope = BatchShiftScope.SKIPPED_STUDY
                                            selectedIds = skippedResult.skippedSlots.map { it.id }.toSet()
                                        },
                                        label = { Text("Skipped (${skippedResult.skippedSlots.size})") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = eveningAmber.copy(alpha = 0.22f),
                                            selectedLabelColor = eveningAmber
                                        ),
                                        modifier = Modifier.testTag("batch_scope_skipped")
                                    )
                                }
                                FilterChip(
                                    selected = activeScope == BatchShiftScope.ALL_STUDY,
                                    onClick = {
                                        haptics.tick()
                                        activeScope = BatchShiftScope.ALL_STUDY
                                        selectedIds = skippedResult.allMorningStudy.map { it.id }.toSet()
                                    },
                                    label = { Text("Morning Study (${skippedResult.allMorningStudy.size})") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = accentColor.copy(alpha = 0.20f),
                                        selectedLabelColor = accentColor
                                    ),
                                    modifier = Modifier.testTag("batch_scope_study")
                                )
                                if (morningAll.size > skippedResult.allMorningStudy.size) {
                                    FilterChip(
                                        selected = activeScope == BatchShiftScope.ALL_MORNING,
                                        onClick = {
                                            haptics.tick()
                                            activeScope = BatchShiftScope.ALL_MORNING
                                            selectedIds = morningAll.map { it.id }.toSet()
                                        },
                                        label = { Text("All Morning (${morningAll.size})") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = accentColor.copy(alpha = 0.20f),
                                            selectedLabelColor = accentColor
                                        ),
                                        modifier = Modifier.testTag("batch_scope_all_morning")
                                    )
                                }
                            }

                            // Interactive Before -> After Morning Slot Cards
                            if (visibleSlots.isEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "No morning study slots found in $activeTagName right now.",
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
                                    visibleSlots.forEachIndexed { idx, item ->
                                        val isChecked = item.id in selectedIds
                                        val isSkipped = item.id in skippedIdSet
                                        val preview = previewByItemId[item.id]
                                        val rowBg by animateColorAsState(
                                            targetValue = if (isChecked) {
                                                accentColor.copy(alpha = 0.09f)
                                            } else {
                                                Color.Transparent
                                            },
                                            animationSpec = tween(180),
                                            label = "batch_row_bg"
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    haptics.tick()
                                                    selectedIds = if (isChecked) {
                                                        selectedIds - item.id
                                                    } else {
                                                        selectedIds + item.id
                                                    }
                                                }
                                                .background(rowBg)
                                                .padding(horizontal = 8.dp, vertical = 8.dp)
                                                .testTag("batch_shift_slot_${item.id}"),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Checkbox(
                                                checked = isChecked,
                                                onCheckedChange = {
                                                    haptics.tick()
                                                    selectedIds = if (isChecked) {
                                                        selectedIds - item.id
                                                    } else {
                                                        selectedIds + item.id
                                                    }
                                                },
                                                colors = CheckboxDefaults.colors(checkedColor = accentColor)
                                            )
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 6.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = item.title,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )
                                                    if (isSkipped) {
                                                        Surface(
                                                            shape = RoundedCornerShape(6.dp),
                                                            color = eveningAmber.copy(alpha = 0.18f)
                                                        ) {
                                                            Text(
                                                                text = "Skipped",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = eveningAmber,
                                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Text(
                                                        text = formatTime12h(item.timeMinutes),
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    if (preview != null) {
                                                        Icon(
                                                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                                            contentDescription = null,
                                                            tint = accentColor,
                                                            modifier = Modifier.size(12.dp)
                                                        )
                                                        Text(
                                                            text = "${formatTime12h(preview.newTimeMinutes)} (${preview.newDurationMinutes}m)",
                                                            fontFamily = JetBrainsMonoFontFamily,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = accentColor
                                                        )
                                                        if (preview.durationAdjusted) {
                                                            Text(
                                                                text = "• 30m cap",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = healthEmerald
                                                            )
                                                        }
                                                    } else {
                                                        Text(
                                                            text = "• ${item.durationMinutes}m (excluded)",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        if (idx < visibleSlots.lastIndex) {
                                            HorizontalDivider(
                                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Compact Smart Options Chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = healthMode == SittingHealthMode.HEALTHY_30_MIN,
                                onClick = {
                                    haptics.tick()
                                    healthMode = if (healthMode == SittingHealthMode.HEALTHY_30_MIN) {
                                        SittingHealthMode.KEEP_WITH_BREAK
                                    } else {
                                        SittingHealthMode.HEALTHY_30_MIN
                                    }
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.HealthAndSafety,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        if (healthMode == SittingHealthMode.HEALTHY_30_MIN) "30m Cap + 5m Break"
                                        else "Original + 5m Break"
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = healthEmerald.copy(alpha = 0.18f),
                                    selectedLabelColor = healthEmerald,
                                    selectedLeadingIconColor = healthEmerald
                                ),
                                modifier = Modifier.testTag("batch_shift_health_cap_chip")
                            )
                            FilterChip(
                                selected = avoidConflicts,
                                onClick = {
                                    haptics.tick()
                                    avoidConflicts = !avoidConflicts
                                },
                                leadingIcon = if (avoidConflicts) {
                                    { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(15.dp)) }
                                } else null,
                                label = { Text("Skip Dinner/Walks") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accentColor.copy(alpha = 0.18f),
                                    selectedLabelColor = accentColor
                                ),
                                modifier = Modifier.testTag("batch_shift_avoid_conflicts_chip")
                            )
                            FilterChip(
                                selected = syncPhoneAlarmsAndTimers,
                                onClick = {
                                    haptics.tick()
                                    syncPhoneAlarmsAndTimers = !syncPhoneAlarmsAndTimers
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.PhonelinkSetup,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                label = { Text("Sync Phone Timers") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accentColor.copy(alpha = 0.18f),
                                    selectedLabelColor = accentColor,
                                    selectedLeadingIconColor = accentColor
                                ),
                                modifier = Modifier.testTag("batch_shift_phone_sync_chip")
                            )
                        }
                    }

                    // Prominent 1-Click Apply Button + Secondary Controls
                    val canApply = shiftPlan != null && shiftPlan.slots.isNotEmpty()
                    val ctaInteraction = remember { MutableInteractionSource() }
                    val ctaPressed by ctaInteraction.collectIsPressedAsState()

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Button(
                            onClick = {
                                val plan = shiftPlan ?: return@Button
                                haptics.confirm()
                                onApplyBatchShift(
                                    plan.slots,
                                    syncPhoneAlarmsAndTimers,
                                    true
                                )
                                onDismiss()
                            },
                            enabled = canApply,
                            interactionSource = ctaInteraction,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentColor,
                                contentColor = onAccent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .threeDPressTilt(ctaPressed)
                                .testTag("batch_shift_one_click_apply_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ScheduleSend,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (canApply) {
                                    val count = shiftPlan!!.slots.size
                                    "Slide $count Slot${if (count == 1) "" else "s"} to Evening (${formatTime12h(eveningStartMinutes)})"
                                } else {
                                    "Select Morning Study Slots"
                                },
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = {
                                    haptics.tick()
                                    onOpenAdvancedSheet(selectedIds)
                                },
                                modifier = Modifier.testTag("batch_shift_more_options_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Tune,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("More Options (Split / Night)")
                            }
                            TextButton(
                                onClick = {
                                    haptics.tick()
                                    onDismiss()
                                },
                                modifier = Modifier.testTag("batch_shift_cancel_button")
                            ) {
                                Text("Cancel")
                            }
                        }
                    }
                }
            }
        }
    }
}
