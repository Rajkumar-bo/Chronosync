package com.example.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.export.ExportFormat
import com.example.export.ExportOptions
import com.example.export.ExportSnapshot
import com.example.export.ImportedScheduleBundle
import com.example.ui.theme.NamedColorPalette

@Composable
fun ExportRecordsDialog(
    snapshot: ExportSnapshot,
    currentTagId: String?,
    currentTagName: String?,
    accentColor: Color,
    isExporting: Boolean,
    onDismiss: () -> Unit,
    onSaveToDevice: (ExportFormat, ExportOptions) -> Unit,
    onShareFile: (ExportFormat, ExportOptions) -> Unit,
    onImportFromFile: () -> Unit
) {
    val haptics = rememberChronoHaptics()
    val hasSpecificTag = !currentTagId.isNullOrBlank() && !currentTagName.isNullOrBlank()
    var exportCurrentTagOnly by remember(currentTagId) { mutableStateOf(false) }
    var includeSchedules by remember { mutableStateOf(true) }
    var includeAlarmsAndTimers by remember { mutableStateOf(true) }
    var includeAiHistory by remember { mutableStateOf(true) }

    val options = remember(
        exportCurrentTagOnly,
        currentTagId,
        currentTagName,
        includeSchedules,
        includeAlarmsAndTimers,
        includeAiHistory
    ) {
        ExportOptions(
            scopeTagId = if (exportCurrentTagOnly && hasSpecificTag) currentTagId else null,
            scopeLabel = if (exportCurrentTagOnly && hasSpecificTag) "$currentTagName Only" else "All Schedules",
            includeSchedules = includeSchedules,
            includeAlarmsAndTimers = includeAlarmsAndTimers,
            includeAiHistory = includeAiHistory
        )
    }

    val scheduleCount = snapshot.filteredSchedules(options).size
    val alarmTimerCount = snapshot.filteredAlarms(options).size + snapshot.filteredTimers(options).size
    val aiCount = snapshot.filteredAiSessions(options).size
    val totalCount = scheduleCount + alarmTimerCount + aiCount
    val canExport = !isExporting && (includeSchedules || includeAlarmsAndTimers || includeAiHistory)
    val onAccent = NamedColorPalette.onColorFor(accentColor)

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.Description,
                contentDescription = null,
                tint = accentColor
            )
        },
        title = {
            Text(
                text = "Export & Import Schedule",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Save portable JSON or CSV backups locally (or PDF reports) and import JSON/CSV files anytime without cloud reliance.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (hasSpecificTag) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !exportCurrentTagOnly,
                            onClick = {
                                haptics.tick()
                                exportCurrentTagOnly = false
                            },
                            label = { Text("All Schedules") },
                            modifier = Modifier.testTag("export_scope_all")
                        )
                        FilterChip(
                            selected = exportCurrentTagOnly,
                            onClick = {
                                haptics.tick()
                                exportCurrentTagOnly = true
                            },
                            label = { Text("$currentTagName Only") },
                            modifier = Modifier.testTag("export_scope_tag")
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, accentColor.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                ) {
                    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                        ExportIncludeRow(
                            label = "Scheduled Events & Tasks",
                            countText = "$scheduleCount items",
                            checked = includeSchedules,
                            accentColor = accentColor,
                            onCheckedChange = {
                                haptics.toggle(it)
                                includeSchedules = it
                            }
                        )
                        ExportIncludeRow(
                            label = "Alarms & Multi-Timers History",
                            countText = "$alarmTimerCount records",
                            checked = includeAlarmsAndTimers,
                            accentColor = accentColor,
                            onCheckedChange = {
                                haptics.toggle(it)
                                includeAlarmsAndTimers = it
                            }
                        )
                        ExportIncludeRow(
                            label = "AI Customization History",
                            countText = "$aiCount sessions",
                            checked = includeAiHistory,
                            accentColor = accentColor,
                            onCheckedChange = {
                                haptics.toggle(it)
                                includeAiHistory = it
                            }
                        )
                    }
                }

                Text(
                    text = "Ready to export $totalCount total record(s)",
                    style = MaterialTheme.typography.labelMedium,
                    color = accentColor,
                    fontWeight = FontWeight.SemiBold
                )

                // Save locally via zero-permission Storage Access Framework
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        onClick = {
                            haptics.confirm()
                            onSaveToDevice(ExportFormat.JSON, options)
                        },
                        enabled = canExport,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_save_json_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Code,
                            contentDescription = null,
                            tint = onAccent,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("JSON", color = onAccent, style = MaterialTheme.typography.labelLarge)
                    }

                    Button(
                        onClick = {
                            haptics.confirm()
                            onSaveToDevice(ExportFormat.CSV, options)
                        },
                        enabled = canExport,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_save_csv_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.TableChart,
                            contentDescription = null,
                            tint = onAccent,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("CSV", color = onAccent, style = MaterialTheme.typography.labelLarge)
                    }

                    Button(
                        onClick = {
                            haptics.confirm()
                            onSaveToDevice(ExportFormat.PDF, options)
                        },
                        enabled = canExport,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_save_pdf_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PictureAsPdf,
                            contentDescription = null,
                            tint = onAccent,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("PDF", color = onAccent, style = MaterialTheme.typography.labelLarge)
                    }
                }

                // One-tap Share sheet via FileProvider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            haptics.tick()
                            onShareFile(ExportFormat.JSON, options)
                        },
                        enabled = canExport,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_share_json_button")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("JSON", style = MaterialTheme.typography.labelMedium)
                    }

                    OutlinedButton(
                        onClick = {
                            haptics.tick()
                            onShareFile(ExportFormat.CSV, options)
                        },
                        enabled = canExport,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_share_csv_button")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("CSV", style = MaterialTheme.typography.labelMedium)
                    }

                    OutlinedButton(
                        onClick = {
                            haptics.tick()
                            onShareFile(ExportFormat.PDF, options)
                        },
                        enabled = canExport,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_share_pdf_button")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("PDF", style = MaterialTheme.typography.labelMedium)
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                // Portable Local Import (JSON / CSV)
                FilledTonalButton(
                    onClick = {
                        haptics.tick()
                        onImportFromFile()
                    },
                    enabled = !isExporting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_import_schedule_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.FileUpload,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Import Schedule from JSON / CSV")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
fun ImportScheduleConfirmDialog(
    bundle: ImportedScheduleBundle,
    accentColor: Color,
    onDismiss: () -> Unit,
    onConfirmImport: (replaceExistingSchedules: Boolean) -> Unit
) {
    val haptics = rememberChronoHaptics()
    val onAccent = NamedColorPalette.onColorFor(accentColor)

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.FileUpload,
                contentDescription = null,
                tint = accentColor
            )
        },
        title = {
            Text(
                text = "Import ${bundle.formatLabel} Backup",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Found portable records in your ${bundle.formatLabel} file:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, accentColor.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "• ${bundle.schedules.size} scheduled event(s)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        if (bundle.customTags.isNotEmpty()) {
                            Text(
                                text = "• ${bundle.customTags.size} custom tag(s)",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (bundle.alarms.isNotEmpty()) {
                            Text(
                                text = "• ${bundle.alarms.size} alarm(s)",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (bundle.timers.isNotEmpty()) {
                            Text(
                                text = "• ${bundle.timers.size} timer(s)",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                Text(
                    text = "Choose Merge to keep your current schedule items (skipping duplicates), or Replace to swap all current schedules with this file.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Button(
                    onClick = {
                        haptics.confirm()
                        onConfirmImport(false)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("confirm_import_merge_button")
                ) {
                    Text("Merge & Import (Keep Existing)", color = onAccent)
                }

                OutlinedButton(
                    onClick = {
                        haptics.heavyAction()
                        onConfirmImport(true)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("confirm_import_replace_button")
                ) {
                    Text("Replace Current Schedules", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun ExportIncludeRow(
    label: String,
    countText: String,
    checked: Boolean,
    accentColor: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = CheckboxDefaults.colors(checkedColor = accentColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Text(
            text = countText,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 8.dp)
        )
    }
}
