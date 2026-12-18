package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CustomTag
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalSectionColors
import com.example.ui.theme.NamedColorPalette
import com.example.viewmodel.GlobalUndoEntry
import com.example.viewmodel.GlobalUndoPlanner
import com.example.viewmodel.UndoDomain

private const val UNDO_FILTER_ALL = "__all_domains__"

/**
 * Global 3D Undo Anything & Everything Bottom Sheet.
 * Lets the user undo ANY single action across the entire app (schedules, alarms, timers, tags,
 * AI themes/typography, settings), undo the last action in 1 tap, Redo, or roll back Everything.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalUndoSheet(
    undoEntries: List<GlobalUndoEntry>,
    redoEntries: List<GlobalUndoEntry>,
    customTags: List<CustomTag>,
    accentColor: Color,
    onDismiss: () -> Unit,
    onUndoLatest: () -> Unit,
    onUndoSpecific: (String) -> Unit,
    onUndoEverything: () -> Unit,
    onRedoLatest: () -> Unit,
    onClearHistory: () -> Unit
) {
    val sectionColors = LocalSectionColors.current
    val haptics = rememberChronoHaptics()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var activeFilter by remember { mutableStateOf(UNDO_FILTER_ALL) }
    var showConfirmUndoAll by remember { mutableStateOf(false) }

    val filteredEntries = remember(undoEntries, activeFilter) {
        if (activeFilter == UNDO_FILTER_ALL) undoEntries
        else undoEntries.filter { it.domain.name == activeFilter }
    }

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
            contentPadding = PaddingValues(bottom = 26.dp)
        ) {
            item(key = "undo_sheet_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ThreeDAnimatedEmoji(
                        emoji = "↩️",
                        accentColor = accentColor,
                        contentDescription = "Undo history",
                        size = 46.dp,
                        emojiFontSize = 22.sp,
                        enableOrbitRing = true
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        ThreeDAnimatedText(
                            text = "Undo Anything or Everything",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            depthColor = accentColor.copy(alpha = 0.42f),
                            extrusionDepthDp = 1.4f
                        )
                        Text(
                            text = "${undoEntries.size} reversible change(s) • ${redoEntries.size} redo ready",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (undoEntries.isNotEmpty() || redoEntries.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                haptics.heavyAction()
                                onClearHistory()
                            },
                            modifier = Modifier.testTag("global_undo_clear_history_button")
                        ) {
                            Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear undo history", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Clear")
                        }
                    }
                }
            }

            // Quick Top Actions: Undo Last, Redo, Undo Everything
            item(key = "undo_quick_action_bar") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val onAccent = NamedColorPalette.onColorFor(accentColor)
                        Button(
                            onClick = {
                                haptics.confirm()
                                onUndoLatest()
                            },
                            enabled = undoEntries.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("global_undo_last_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, tint = onAccent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Undo Last", color = onAccent, maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = {
                                haptics.confirm()
                                onRedoLatest()
                            },
                            enabled = redoEntries.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("global_redo_last_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Redo (${redoEntries.size})", maxLines = 1)
                        }
                    }

                    AnimatedVisibility(visible = undoEntries.size > 1, enter = fadeIn(), exit = fadeOut()) {
                        OutlinedButton(
                            onClick = {
                                haptics.heavyAction()
                                showConfirmUndoAll = true
                            },
                            border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("global_undo_everything_button")
                        ) {
                            Icon(Icons.Filled.History, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Undo Everything (${undoEntries.size} changes)",
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Domain Filter Strip
            if (undoEntries.isNotEmpty()) {
                item(key = "undo_domain_filter_strip") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = activeFilter == UNDO_FILTER_ALL,
                            onClick = { activeFilter = UNDO_FILTER_ALL },
                            label = { Text("All (${undoEntries.size})") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accentColor.copy(alpha = 0.22f),
                                selectedLabelColor = accentColor
                            )
                        )
                        UndoDomain.entries.forEach { domain ->
                            val count = undoEntries.count { it.domain == domain }
                            if (count > 0) {
                                val domainColor = resolveDomainAccent(domain, sectionColors)
                                FilterChip(
                                    selected = activeFilter == domain.name,
                                    onClick = { activeFilter = domain.name },
                                    label = { Text("${domain.label} ($count)") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = domainColor.copy(alpha = 0.22f),
                                        selectedLabelColor = domainColor
                                    )
                                )
                            }
                        }
                    }
                }
            }

            if (filteredEntries.isEmpty()) {
                item(key = "undo_empty_state") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, tint = accentColor, modifier = Modifier.size(30.dp))
                            Text("Nothing to undo here yet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "Any change you make to schedules, alarms, timers, custom tags, themes, or settings is automatically captured so you can undo anything anytime.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filteredEntries, key = { it.id }) { entry ->
                    val entryColor = resolveDomainAccent(entry.domain, sectionColors)
                    val bullets = remember(entry.id, customTags) {
                        GlobalUndoPlanner.describeEntry(entry, customTags)
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f),
                        border = BorderStroke(1.dp, entryColor.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .threeDDepthCard(accentColor = entryColor, cornerRadius = 16.dp, elevation = 6.dp)
                            .testTag("global_undo_entry_${entry.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = entryColor.copy(alpha = 0.18f),
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = iconForDomain(entry.domain),
                                            contentDescription = entry.domain.label,
                                            tint = entryColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.title.ifBlank { entry.domain.label },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${entry.domain.label} • ${GlobalUndoPlanner.formatTimestamp(entry.timestampMillis)}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        haptics.confirm()
                                        onUndoSpecific(entry.id)
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("undo_specific_${entry.id}")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo this change", tint = entryColor, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Undo", color = entryColor, maxLines = 1)
                                }
                            }

                            if (bullets.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    bullets.forEach { line ->
                                        Text(
                                            text = "• $line",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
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

    if (showConfirmUndoAll) {
        AlertDialog(
            onDismissRequest = { showConfirmUndoAll = false },
            title = { Text("Undo Everything (${undoEntries.size} changes)?") },
            text = {
                Text("This will roll back every recorded change in reverse order (schedules, alarms, timers, tags, themes, and settings). You can still tap Redo afterward if needed.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptics.heavyAction()
                        showConfirmUndoAll = false
                        onUndoEverything()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_undo_everything_button")
                ) {
                    Text("Undo All (${undoEntries.size})", color = MaterialTheme.colorScheme.onError)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmUndoAll = false }) { Text("Cancel") }
            }
        )
    }
}

private fun iconForDomain(domain: UndoDomain): ImageVector = when (domain) {
    UndoDomain.SCHEDULES -> Icons.Filled.CalendarMonth
    UndoDomain.ALARMS -> Icons.Filled.Alarm
    UndoDomain.TIMERS -> Icons.Filled.Timer
    UndoDomain.TAGS -> Icons.Filled.Label
    UndoDomain.THEME -> Icons.Filled.Palette
    UndoDomain.SETTINGS -> Icons.Filled.Settings
}

private fun resolveDomainAccent(
    domain: UndoDomain,
    sectionColors: com.example.ui.theme.SectionColorScheme
): Color = when (domain) {
    UndoDomain.SCHEDULES -> sectionColors.college
    UndoDomain.ALARMS -> sectionColors.alarms
    UndoDomain.TIMERS -> sectionColors.timers
    UndoDomain.TAGS -> sectionColors.tags
    UndoDomain.THEME -> sectionColors.ai
    UndoDomain.SETTINGS -> sectionColors.settings
}
