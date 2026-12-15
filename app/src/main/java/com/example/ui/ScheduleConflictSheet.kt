package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NamedColorPalette
import com.example.viewmodel.AiConflictResolutionOption
import com.example.viewmodel.ConflictResolutionUiState
import com.example.viewmodel.ScheduleConflictPair
import com.example.viewmodel.ScheduleConflictReport

/**
 * High-visibility 3D alert banner shown on SchedulesScreen whenever overlapping classes or events are detected.
 */
@Composable
internal fun ScheduleConflictBanner(
    tabConflictReport: ScheduleConflictReport,
    allConflictReport: ScheduleConflictReport,
    activeTagName: String,
    accentColor: Color,
    onOpenResolver: (startWithAllTabs: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val hasTabConflicts = tabConflictReport.hasConflicts
    val primaryReport = if (hasTabConflicts) tabConflictReport else allConflictReport
    if (!primaryReport.hasConflicts) return

    val haptics = rememberChronoHaptics()
    val errorColor = MaterialTheme.colorScheme.error
    val count = primaryReport.conflicts.size
    val firstPair = primaryReport.conflicts.first()

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = errorColor.copy(alpha = 0.12f),
        border = BorderStroke(1.2.dp, errorColor.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .threeDDepthCard(
                accentColor = errorColor,
                cornerRadius = 18.dp,
                elevation = 11.dp,
                specularSweep = true
            )
            .testTag("schedule_conflict_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ThreeDOrbIconBadge(
                icon = Icons.Filled.WarningAmber,
                tint = errorColor,
                contentDescription = "Schedule conflict warning",
                size = 40.dp,
                iconSize = 20.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (hasTabConflicts) {
                        "$count Overlap${if (count > 1) "s" else ""} in $activeTagName"
                    } else {
                        "$count Cross-Tab Overlap${if (count > 1) "s" else ""} Detected"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = errorColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "\"${firstPair.first.title}\" & \"${firstPair.second.title}\" (${firstPair.overlapMinutes}m)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Button(
                onClick = {
                    haptics.confirm()
                    onOpenResolver(!hasTabConflicts)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = errorColor,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("open_conflict_detector_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text("Fix w/ AI", maxLines = 1, softWrap = false)
            }
        }
    }
}

/**
 * Modal sheet displaying all flagged schedule conflicts and Gemini AI's optimal rescheduling options.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScheduleConflictResolutionSheet(
    activeTagName: String,
    tabSchedules: List<ScheduleItem>,
    allSchedules: List<ScheduleItem>,
    tabConflictReport: ScheduleConflictReport,
    allConflictReport: ScheduleConflictReport,
    customTags: List<CustomTag>,
    initialCheckAllTabs: Boolean,
    maxStudyMinutes: Int,
    stretchBreakMinutes: Int,
    accentColor: Color,
    aiState: ConflictResolutionUiState,
    onAnalyzeWithAi: (scopeSchedules: List<ScheduleItem>, report: ScheduleConflictReport) -> Unit,
    onApplyOption: (option: AiConflictResolutionOption, syncPhoneAlarms: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptics = rememberChronoHaptics()
    val errorColor = MaterialTheme.colorScheme.error
    val onAccent = NamedColorPalette.onColorFor(accentColor)

    var checkAllTabs by remember { mutableStateOf(initialCheckAllTabs) }
    var syncPhoneAlarms by remember { mutableStateOf(true) }

    val activeScopeSchedules = if (checkAllTabs) allSchedules else tabSchedules
    val activeReport = if (checkAllTabs) allConflictReport else tabConflictReport

    // Automatically trigger Gemini AI analysis when opened with conflicts
    LaunchedEffect(checkAllTabs, activeReport.conflicts.size) {
        if (activeReport.hasConflicts) {
            onAnalyzeWithAi(activeScopeSchedules, activeReport)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("schedule_conflict_resolution_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ThreeDOrbIconBadge(
                    icon = Icons.Filled.AutoAwesome,
                    tint = errorColor,
                    contentDescription = "AI Conflict Detector",
                    size = 44.dp,
                    iconSize = 22.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AI Schedule Conflict Resolver",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Flags overlapping events and recommends optimal open slots via Gemini AI",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Scope Switcher (Active Tab vs All Tabs)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !checkAllTabs,
                    onClick = {
                        haptics.tick()
                        checkAllTabs = false
                    },
                    label = { Text("$activeTagName (${tabConflictReport.conflicts.size})") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accentColor.copy(alpha = 0.22f),
                        selectedLabelColor = accentColor
                    ),
                    modifier = Modifier.testTag("conflict_scope_tab")
                )
                FilterChip(
                    selected = checkAllTabs,
                    onClick = {
                        haptics.tick()
                        checkAllTabs = true
                    },
                    label = { Text("All Tabs (${allConflictReport.conflicts.size})") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accentColor.copy(alpha = 0.22f),
                        selectedLabelColor = accentColor
                    ),
                    modifier = Modifier.testTag("conflict_scope_all")
                )
            }

            if (!activeReport.hasConflicts) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF10B981).copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = Color(0xFF10B981)
                        )
                        Text(
                            text = "No overlapping classes or events in this view!",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            } else {
                // Flagged Overlaps List
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Flagged Overlaps (${activeReport.conflicts.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = errorColor
                    )
                    activeReport.conflicts.forEach { pair ->
                        ConflictPairCard(
                            pair = pair,
                            customTags = customTags,
                            errorColor = errorColor
                        )
                    }
                }

                // Sync Linked Alarms Toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Update linked phone alarms",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Automatically shift phone alarms when applying an AI plan",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = syncPhoneAlarms,
                        onCheckedChange = { syncPhoneAlarms = it },
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = accentColor,
                            checkedThumbColor = onAccent
                        ),
                        modifier = Modifier.testTag("conflict_sync_alarms_switch")
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                // Gemini AI Resolution Options Section
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "AI Optimal Rescheduling Plans",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedButton(
                        onClick = {
                            haptics.tick()
                            onAnalyzeWithAi(activeScopeSchedules, activeReport)
                        },
                        enabled = aiState !is ConflictResolutionUiState.Loading,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("ask_ai_resolve_conflicts_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Re-analyze with AI",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Re-analyze")
                    }
                }

                when (aiState) {
                    ConflictResolutionUiState.Idle -> {
                        Button(
                            onClick = {
                                haptics.confirm()
                                onAnalyzeWithAi(activeScopeSchedules, activeReport)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentColor,
                                contentColor = onAccent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("trigger_ai_conflict_button")
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Generate AI Rescheduling Options")
                        }
                    }

                    ConflictResolutionUiState.Loading -> {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = accentColor.copy(alpha = 0.1f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, accentColor.copy(alpha = 0.3f), RoundedCornerShape(18.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = accentColor,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(28.dp)
                                )
                                Column {
                                    Text(
                                        text = "Analyzing schedule & open slots...",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Checking ${activeReport.freeGaps.size} open gaps & ${maxStudyMinutes}m/${stretchBreakMinutes}m ergonomic limits",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    is ConflictResolutionUiState.Error -> {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = errorColor.copy(alpha = 0.1f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, errorColor.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ErrorOutline,
                                        contentDescription = null,
                                        tint = errorColor
                                    )
                                    Text(
                                        text = "AI Analysis Failed",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = errorColor
                                    )
                                }
                                Text(
                                    text = aiState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Button(
                                    onClick = {
                                        haptics.tick()
                                        onAnalyzeWithAi(activeScopeSchedules, activeReport)
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = errorColor,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("retry_ai_conflict_button")
                                ) {
                                    Text("Retry AI Analysis")
                                }
                            }
                        }
                    }

                    is ConflictResolutionUiState.Success -> {
                        val response = aiState.response
                        // AI Diagnosis Banner
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = accentColor.copy(alpha = 0.11f),
                            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.32f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = response.analysis,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "Powered by ${response.providerUsed}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accentColor
                                    )
                                }
                            }
                        }

                        // Rescheduling Option Cards
                        response.options.forEachIndexed { idx, option ->
                            AiConflictOptionCard(
                                index = idx,
                                option = option,
                                accentColor = accentColor,
                                onApply = {
                                    haptics.confirm()
                                    onApplyOption(option, syncPhoneAlarms)
                                    onDismiss()
                                }
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ConflictPairCard(
    pair: ScheduleConflictPair,
    customTags: List<CustomTag>,
    errorColor: Color
) {
    val tagA = BuiltInTags.displayName(pair.first.tagId, customTags)
    val tagB = BuiltInTags.displayName(pair.second.tagId, customTags)
    val endA = (pair.first.timeMinutes + pair.first.durationMinutes).coerceAtMost(1440L) % 1440L
    val endB = (pair.second.timeMinutes + pair.second.durationMinutes).coerceAtMost(1440L) % 1440L

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = errorColor.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, errorColor.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = errorColor.copy(alpha = 0.18f)
                ) {
                    Text(
                        text = "${pair.severity.label} • ${pair.overlapMinutes}m",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = errorColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = pair.overlapWindowText(),
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "1. ${pair.first.title} ($tagA) • ${formatTime12h(pair.first.timeMinutes)} – ${formatTime12h(endA)}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "2. ${pair.second.title} ($tagB) • ${formatTime12h(pair.second.timeMinutes)} – ${formatTime12h(endB)}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AiConflictOptionCard(
    index: Int,
    option: AiConflictResolutionOption,
    accentColor: Color,
    onApply: () -> Unit
) {
    val onAccent = NamedColorPalette.onColorFor(accentColor)
    val zeroConflicts = option.remainingConflictCount == 0
    val statusGreen = Color(0xFF10B981)

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .threeDDepthCard(
                accentColor = if (zeroConflicts) accentColor else MaterialTheme.colorScheme.outline,
                cornerRadius = 18.dp,
                elevation = 8.dp
            )
            .border(
                width = if (index == 0) 1.5.dp else 1.dp,
                color = if (index == 0) accentColor.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(18.dp)
            )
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
                Text(
                    text = option.optionTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = accentColor.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = option.strategyBadge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = accentColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (zeroConflicts) statusGreen.copy(alpha = 0.16f) else MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = if (zeroConflicts) "0 Overlaps" else "${option.remainingConflictCount} Left",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (zeroConflicts) statusGreen else MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Text(
                text = option.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                option.moves.forEach { move ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Schedule,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = move.scheduleTitle,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = formatTime12h(move.originalTimeMinutes),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = "rescheduled to",
                                    tint = accentColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = formatTime12h(move.suggestedTimeMinutes),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = accentColor
                                )
                                Text(
                                    text = "(${move.durationMinutes}m)",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = move.reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Button(
                onClick = onApply,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = onAccent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("apply_conflict_option_$index")
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Apply This Plan (${option.moves.size} move${if (option.moves.size > 1) "s" else ""})")
            }
        }
    }
}
