package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BuiltInTags
import com.example.data.CustomTag
import com.example.data.ScheduleItem
import com.example.data.formatDurationSeconds
import com.example.data.formatTime12h
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NamedColorPalette
import com.example.viewmodel.PomodoroPhase
import com.example.viewmodel.PomodoroPreset
import com.example.viewmodel.PomodoroSessionState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 3D animated Pomodoro Study Timer widget integrated directly with scheduled classes,
 * ergonomic stretch breaks, and daily focus stats.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PomodoroStudyWidgetCard(
    pomodoroState: PomodoroSessionState,
    schedules: List<ScheduleItem>,
    customTags: List<CustomTag>,
    accentColor: Color,
    onToggleStartPause: () -> Unit,
    onResetPhase: () -> Unit,
    onSkipPhase: () -> Unit,
    onAddMinutes: (Int) -> Unit,
    onSelectPreset: (PomodoroPreset) -> Unit,
    onSelectClass: (ScheduleItem, Boolean) -> Unit,
    onMarkClassDone: () -> Unit,
    collapsible: Boolean = true,
    initiallyExpanded: Boolean = false,
    modifier: Modifier = Modifier
) {
    val haptics = rememberChronoHaptics()
    var isExpanded by rememberSaveable(initiallyExpanded) {
        mutableStateOf(!collapsible || initiallyExpanded)
    }
    var showClassPickerSheet by remember { mutableStateOf(false) }

    val breakEmerald = Color(0xFF10B981)
    val longBreakCyan = Color(0xFF06B6D4)
    val targetPhaseColor = when (pomodoroState.phase) {
        PomodoroPhase.FOCUS -> accentColor
        PomodoroPhase.SHORT_BREAK -> breakEmerald
        PomodoroPhase.LONG_BREAK -> longBreakCyan
    }
    val phaseColor by animateColorAsState(
        targetValue = targetPhaseColor,
        animationSpec = tween(durationMillis = 320),
        label = "pomodoro_phase_color"
    )
    val onPhaseColor = NamedColorPalette.onColorFor(phaseColor)

    val linkedSchedule = remember(pomodoroState.linkedScheduleId, schedules) {
        schedules.firstOrNull { it.id == pomodoroState.linkedScheduleId }
    }
    val activeClasses = remember(schedules) {
        schedules
            .filter { it.enabled && !it.isExpired() }
            .sortedWith(compareBy<ScheduleItem>({ it.isCompletedToday() }, { it.timeMinutes }, { it.sortOrder }))
    }
    val formattedRemaining = formatDurationSeconds(pomodoroState.remainingSeconds)
    val classDisplayName = pomodoroState.linkedScheduleTitle.ifBlank {
        if (activeClasses.isEmpty()) "No Scheduled Class Linked" else "Free Study Block"
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
            .fillMaxWidth()
            .threeDDepthCard(
                accentColor = phaseColor,
                cornerRadius = 22.dp,
                elevation = if (pomodoroState.running) 14.dp else 10.dp,
                floating = pomodoroState.running,
                specularSweep = pomodoroState.running
            )
            .border(
                width = if (pomodoroState.running) 1.5.dp else 1.dp,
                color = phaseColor.copy(alpha = if (pomodoroState.running) 0.72f else 0.34f),
                shape = RoundedCornerShape(22.dp)
            )
            .testTag("pomodoro_study_widget_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Compact Header Row (always visible, 1-tap Play/Pause + expand/collapse)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ThreeDAnimatedEmoji(
                    emoji = when (pomodoroState.phase) {
                        PomodoroPhase.FOCUS -> "🍅"
                        PomodoroPhase.SHORT_BREAK -> "🌿"
                        PomodoroPhase.LONG_BREAK -> "🧘"
                    },
                    accentColor = phaseColor,
                    contentDescription = "Pomodoro study timer",
                    size = 44.dp,
                    emojiFontSize = 21.sp,
                    enableOrbitRing = pomodoroState.running
                )

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = phaseColor.copy(alpha = 0.16f)
                        ) {
                            val badgeLabel = if (pomodoroState.phase == PomodoroPhase.FOCUS) {
                                "${pomodoroState.phase.shortBadge} ${pomodoroState.cycleIndex}/${pomodoroState.totalCyclesInSet}"
                            } else {
                                pomodoroState.phase.shortBadge
                            }
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = phaseColor,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        if (pomodoroState.running) {
                            ActiveSessionBadge(
                                compact = true,
                                testTagName = "pomodoro_running_badge"
                            )
                        }
                        ThreeDAnimatedText(
                            text = formattedRemaining,
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = phaseColor,
                            depthColor = phaseColor.copy(alpha = 0.40f),
                            extrusionDepthDp = 1.2f,
                            enableShimmer = pomodoroState.running,
                            maxLines = 1
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = classDisplayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val classTimeText = pomodoroState.linkedTimeMinutes?.let {
                        "${formatTime12h(it)} • ${pomodoroState.linkedDurationMinutes}m class"
                    } ?: "Tap Pick Class to link any schedule"
                    Text(
                        text = "$classTimeText • ${pomodoroState.completedFocusSessionsToday} done (${pomodoroState.completedFocusMinutesToday}m)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                FilledTonalButton(
                    onClick = {
                        haptics.toggle(!pomodoroState.running)
                        onToggleStartPause()
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("pomodoro_header_play_pause_button")
                ) {
                    Icon(
                        imageVector = if (pomodoroState.running) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (pomodoroState.running) "Pause Pomodoro" else "Start Pomodoro",
                        tint = phaseColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (pomodoroState.running) "Pause" else "Start",
                        color = phaseColor,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                if (collapsible) {
                    IconButton(
                        onClick = {
                            haptics.tick()
                            isExpanded = !isExpanded
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("pomodoro_expand_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = if (isExpanded) "Collapse Pomodoro widget" else "Expand Pomodoro widget"
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically(animationSpec = tween(220)) + fadeIn(tween(180)),
                exit = shrinkVertically(animationSpec = tween(180)) + fadeOut(tween(140))
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Linked Scheduled Class Picker + Daily Focus Stats Chip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = {
                                haptics.tick()
                                showClassPickerSheet = true
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = phaseColor.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, phaseColor.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("pomodoro_pick_class_button")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.School,
                                    contentDescription = "Choose scheduled class",
                                    tint = phaseColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (linkedSchedule != null) {
                                            "Class: ${linkedSchedule.title}"
                                        } else {
                                            "Pick Scheduled Class"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = linkedSchedule?.let {
                                        val tagName = BuiltInTags.displayName(it.tagId, customTags)
                                        "$tagName • ${formatTime12h(it.timeMinutes)} (${it.durationMinutes}m)"
                                    } ?: "Bind Pomodoro directly to a class"
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "Change",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = phaseColor
                                )
                            }
                        }
                    }

                    // 3D Volumetric Pomodoro Countdown Ring
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        PomodoroCircularRing(
                            state = pomodoroState,
                            accentColor = phaseColor
                        )
                    }

                    // Ergonomic Study Presets Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PomodoroPreset.entries.forEach { preset ->
                            val selected = pomodoroState.preset == preset
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    haptics.tick()
                                    onSelectPreset(preset)
                                },
                                label = {
                                    Column {
                                        Text(
                                            text = preset.label,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = phaseColor,
                                    selectedLabelColor = onPhaseColor
                                ),
                                modifier = Modifier.testTag("pomodoro_preset_${preset.name.lowercase()}")
                            )
                        }
                    }

                    // Primary Controls: Play/Pause, +5m, Skip Phase, Reset
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                haptics.toggle(!pomodoroState.running)
                                onToggleStartPause()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = phaseColor,
                                contentColor = onPhaseColor
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("pomodoro_main_start_pause_button")
                        ) {
                            Icon(
                                imageVector = if (pomodoroState.running) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = when {
                                    pomodoroState.running -> "Pause"
                                    pomodoroState.hasElapsed -> "Resume"
                                    pomodoroState.phase == PomodoroPhase.FOCUS -> "Start Focus"
                                    else -> "Start Break"
                                },
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                haptics.tick()
                                onAddMinutes(5)
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("pomodoro_add_5m_button")
                        ) {
                            Text("+5m", maxLines = 1, softWrap = false)
                        }

                        IconButton(
                            onClick = {
                                haptics.tick()
                                onSkipPhase()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("pomodoro_skip_phase_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SkipNext,
                                contentDescription = "Skip to next Pomodoro phase",
                                tint = phaseColor
                            )
                        }

                        IconButton(
                            onClick = {
                                haptics.tick()
                                onResetPhase()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("pomodoro_reset_phase_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Reset current Pomodoro phase"
                            )
                        }
                    }

                    // Mark Linked Class Done CTA (when bound to an unfinished class)
                    if (linkedSchedule != null) {
                        val doneToday = linkedSchedule.isCompletedToday()
                        FilledTonalButton(
                            onClick = {
                                haptics.confirm()
                                onMarkClassDone()
                            },
                            enabled = !doneToday,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("pomodoro_mark_class_done_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = if (doneToday) breakEmerald else phaseColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (doneToday) {
                                    "Class Completed Today (${linkedSchedule.title})"
                                } else {
                                    "Mark \"${linkedSchedule.title}\" Done"
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    if (showClassPickerSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showClassPickerSheet = false },
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Select Scheduled Class",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Link your Pomodoro study timer directly to a class. Class Fit adapts focus intervals to the class length and your health sitting limit.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (activeClasses.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No enabled classes found. Add a schedule item first to link it with Pomodoro.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(activeClasses, key = { it.id }) { item ->
                            val isSelected = item.id == pomodoroState.linkedScheduleId
                            val tagName = BuiltInTags.displayName(item.tagId, customTags)
                            Surface(
                                onClick = {
                                    haptics.confirm()
                                    onSelectClass(item, true)
                                    showClassPickerSheet = false
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) {
                                    phaseColor.copy(alpha = 0.16f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                                },
                                border = if (isSelected) BorderStroke(1.5.dp, phaseColor) else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("pomodoro_pick_class_${item.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "$tagName • ${formatTime12h(item.timeMinutes)} • ${item.durationMinutes}m",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = phaseColor
                                    ) {
                                        Text(
                                            text = if (isSelected) "Active" else "Start",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = onPhaseColor,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = { showClassPickerSheet = false }) {
                        Text("Close")
                    }
                }
            }
        }
    }
}

@Composable
private fun PomodoroCircularRing(
    state: PomodoroSessionState,
    accentColor: Color,
    diameter: Dp = 152.dp
) {
    val threeDEnabled = LocalThreeDEnabled.current
    val density = LocalDensity.current.density
    val targetProgress = state.progress.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "pomodoro_ring_progress"
    )

    val infiniteTransition = if (threeDEnabled && state.running) {
        rememberInfiniteTransition(label = "pomodoro_ring_gyro")
    } else {
        null
    }
    val gyroPhase by (infiniteTransition?.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5_200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pomodoro_gyro_phase"
    ) ?: remember { mutableFloatStateOf(0f) })

    val pulseAlpha by (infiniteTransition?.animateFloat(
        initialValue = 0.14f,
        targetValue = 0.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pomodoro_pulse_alpha"
    ) ?: remember { mutableFloatStateOf(0.14f) })

    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
    val coreSurface = MaterialTheme.colorScheme.surfaceContainerHigh
    val formattedTime = formatDurationSeconds(state.remainingSeconds)
    val percentLeft = (targetProgress * 100f).roundToInt().coerceIn(0, 100)
    val statusLabel = when {
        state.running -> "${state.phase.label.uppercase()}"
        state.hasElapsed -> "$percentLeft% PAUSED"
        else -> "${state.focusMinutes}m / ${state.shortBreakMinutes}m"
    }

    Box(
        modifier = Modifier
            .size(diameter)
            .graphicsLayer {
                if (threeDEnabled && state.running) {
                    cameraDistance = 12f * density
                    rotationX = sin(gyroPhase) * 5.2f
                    rotationY = cos(gyroPhase) * 5.2f
                }
            }
            .testTag("pomodoro_circular_ring")
            .semantics(mergeDescendants = true) {
                contentDescription = "${state.phase.label}, $formattedTime remaining, $percentLeft percent"
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val canvasSize = size.minDimension
            val strokeWidthPx = (canvasSize * 0.085f).coerceIn(9.dp.toPx(), 13.dp.toPx())
            val inset = strokeWidthPx / 2f + 6.dp.toPx()
            val arcDiameter = (canvasSize - inset * 2f).coerceAtLeast(1f)
            val arcTopLeft = Offset(
                x = (size.width - arcDiameter) / 2f,
                y = (size.height - arcDiameter) / 2f
            )
            val arcSize = Size(arcDiameter, arcDiameter)
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = arcDiameter / 2f

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = pulseAlpha),
                        accentColor.copy(alpha = pulseAlpha * 0.35f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = radius + strokeWidthPx * 0.9f
                ),
                radius = radius + strokeWidthPx * 0.9f,
                center = center
            )

            val coreRadius = (radius - strokeWidthPx * 0.65f).coerceAtLeast(1f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.16f),
                        coreSurface.copy(alpha = 0.86f),
                        Color.Black.copy(alpha = 0.22f)
                    ),
                    center = Offset(center.x - coreRadius * 0.28f, center.y - coreRadius * 0.32f),
                    radius = coreRadius * 1.45f
                ),
                radius = coreRadius,
                center = center
            )

            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round)
            )

            val sweepAngle = (360f * animatedProgress).coerceIn(0f, 360f)
            if (sweepAngle > 0.5f) {
                drawArc(
                    color = accentColor.copy(alpha = 0.26f),
                    startAngle = -90f,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidthPx * 1.5f, cap = StrokeCap.Round)
                )
                drawArc(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.95f),
                            accentColor,
                            accentColor.copy(alpha = 0.78f)
                        ),
                        start = arcTopLeft,
                        end = Offset(arcTopLeft.x + arcSize.width, arcTopLeft.y + arcSize.height)
                    ),
                    startAngle = -90f,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round)
                )
                drawArc(
                    color = Color.White.copy(alpha = 0.42f),
                    startAngle = -90f,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = arcTopLeft + Offset(0f, -1.dp.toPx()),
                    size = arcSize,
                    style = Stroke(width = strokeWidthPx * 0.25f, cap = StrokeCap.Round)
                )

                if (sweepAngle < 359.5f) {
                    val tipRad = (sweepAngle - 90f) * PI / 180.0
                    val tip = Offset(
                        x = center.x + (radius * cos(tipRad)).toFloat(),
                        y = center.y + (radius * sin(tipRad)).toFloat()
                    )
                    val orbR = strokeWidthPx * 0.54f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White, accentColor, Color.Black.copy(alpha = 0.35f)),
                            center = tip + Offset(-orbR * 0.3f, -orbR * 0.3f),
                            radius = orbR * 1.3f
                        ),
                        radius = orbR,
                        center = tip
                    )
                }
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = formattedTime,
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = accentColor,
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.Center
            )
            Text(
                text = statusLabel,
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}
