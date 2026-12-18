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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.sp
import com.example.data.BuiltInTags
import com.example.data.CustomTag
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NamedColorPalette
import com.example.viewmodel.ScheduleChangeHistoryEntry
import com.example.viewmodel.ScheduleChangeHistoryPlanner
import com.example.viewmodel.ScheduleChangeType

const val SCHEDULE_HISTORY_SECTION_ID = "__macro_history__"

/**
 * Macro Schedule History section showing recent schedule additions, edits, AI conflict fixes,
 * toggles, deletions, and restores with before -> after diffs and 1-tap rollback.
 */
@Composable
fun MacroScheduleHistorySection(
    entries: List<ScheduleChangeHistoryEntry>,
    customTags: List<CustomTag>,
    accentColor: Color,
    searchQuery: String = "",
    onRestoreEntry: (ScheduleChangeHistoryEntry) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberChronoHaptics()
    var showClearConfirm by remember { mutableStateOf(false) }

    val filteredEntries = remember(entries, searchQuery, customTags) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            entries
        } else {
            entries.filter { entry ->
                entry.summary.contains(q, ignoreCase = true) ||
                    entry.changeType.label.contains(q, ignoreCase = true) ||
                    BuiltInTags.displayName(entry.affectedTagId, customTags).contains(q, ignoreCase = true) ||
                    entry.beforeSnapshots.any { it.title.contains(q, ignoreCase = true) } ||
                    entry.afterSnapshots.any { it.title.contains(q, ignoreCase = true) }
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("macro_schedule_history_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "macro_history_header_card") {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = accentColor.copy(alpha = 0.11f),
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.34f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .threeDDepthCard(
                        accentColor = accentColor,
                        cornerRadius = 20.dp,
                        elevation = 10.dp,
                        specularSweep = true
                    )
                    .testTag("macro_history_header_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ThreeDAnimatedEmoji(
                        emoji = "📜",
                        accentColor = accentColor,
                        contentDescription = "Macro Schedule History",
                        size = 46.dp,
                        emojiFontSize = 22.sp,
                        enableOrbitRing = true
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        ThreeDAnimatedText(
                            text = "Macro Schedule History (${entries.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            depthColor = accentColor.copy(alpha = 0.40f),
                            extrusionDepthDp = 1.3f
                        )
                        Text(
                            text = "Every add, edit, AI conflict fix, toggle, or deletion is saved here automatically for 1-tap restore.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (entries.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                haptics.heavyAction()
                                showClearConfirm = true
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("clear_macro_history_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteSweep,
                                contentDescription = "Clear history log",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Clear", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        if (filteredEntries.isEmpty()) {
            item(key = "macro_history_empty_state") {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .threeDDepthCard(accentColor = accentColor, cornerRadius = 20.dp, elevation = 8.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.History,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Text(
                            text = if (entries.isEmpty()) "No schedule changes yet" else "No matching history entries",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (entries.isEmpty()) {
                                "Whenever you add, edit, resolve AI conflicts, toggle, or delete schedules, a snapshot will appear right here."
                            } else {
                                "Try clearing your search filter to see all ${entries.size} saved schedule change(s)."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredEntries, key = { it.entryId }) { entry ->
                ScheduleHistoryEntryCard(
                    entry = entry,
                    customTags = customTags,
                    accentColor = accentColor,
                    onRestore = {
                        haptics.confirm()
                        onRestoreEntry(entry)
                    },
                    modifier = Modifier.animateItem()
                )
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear Macro History?") },
            text = {
                Text("This will remove all ${entries.size} saved schedule change snapshots from Macro History. Your current schedules will stay untouched.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptics.heavyAction()
                        showClearConfirm = false
                        onClearHistory()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_clear_macro_history_button")
                ) {
                    Text("Clear All")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ScheduleHistoryEntryCard(
    entry: ScheduleChangeHistoryEntry,
    customTags: List<CustomTag>,
    accentColor: Color,
    onRestore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val badgeColor = when (entry.changeType) {
        ScheduleChangeType.ADDED,
        ScheduleChangeType.BULK_ADDED -> Color(0xFF10B981)
        ScheduleChangeType.EDITED -> Color(0xFF3B82F6)
        ScheduleChangeType.AI_CONFLICT_FIX -> Color(0xFF8B5CF6)
        ScheduleChangeType.MORNING_SHIFT,
        ScheduleChangeType.HEALTHY_SHIFT -> Color(0xFFF59E0B)
        ScheduleChangeType.TOGGLED -> Color(0xFF06B6D4)
        ScheduleChangeType.DELETED -> MaterialTheme.colorScheme.error
        ScheduleChangeType.RESTORED -> accentColor
    }
    val tagName = remember(entry.affectedTagId, customTags) {
        BuiltInTags.displayName(entry.affectedTagId, customTags)
    }
    val diffLines = remember(entry, customTags) {
        ScheduleChangeHistoryPlanner.formatDiffLines(entry, customTags = customTags)
    }
    val timestampText = remember(entry.timestampMillis) {
        ScheduleChangeHistoryPlanner.formatTimestamp(entry.timestampMillis)
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
            .fillMaxWidth()
            .threeDDepthCard(accentColor = badgeColor, cornerRadius = 20.dp, elevation = 9.dp)
            .border(1.dp, badgeColor.copy(alpha = 0.34f), RoundedCornerShape(20.dp))
            .testTag("history_entry_card_${entry.entryId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = badgeColor.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = entry.changeType.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = badgeColor,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = tagName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    text = timestampText,
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }

            if (entry.summary.isNotBlank()) {
                Text(
                    text = entry.summary,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (diffLines.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        diffLines.forEach { line ->
                            Text(
                                text = line,
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                FilledTonalButton(
                    onClick = onRestore,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("restore_history_${entry.entryId}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Restore,
                        contentDescription = "Restore schedule snapshot",
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (entry.changeType == ScheduleChangeType.ADDED || entry.changeType == ScheduleChangeType.BULK_ADDED) {
                            "Revert Add"
                        } else {
                            "Restore"
                        },
                        color = accentColor,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
