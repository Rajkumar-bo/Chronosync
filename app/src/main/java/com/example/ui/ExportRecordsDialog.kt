package com.example.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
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
    onShareFile: (ExportFormat, ExportOptions) -> Unit
) {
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
                text = "Export Records (CSV / PDF)",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Save or share a spreadsheet (CSV) or formatted report (PDF) for external record keeping.",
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
                            onClick = { exportCurrentTagOnly = false },
                            label = { Text("All Schedules") },
                            modifier = Modifier.testTag("export_scope_all")
                        )
                        FilterChip(
                            selected = exportCurrentTagOnly,
                            onClick = { exportCurrentTagOnly = true },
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
                            onCheckedChange = { includeSchedules = it }
                        )
                        ExportIncludeRow(
                            label = "Alarms & Multi-Timers History",
                            countText = "$alarmTimerCount records",
                            checked = includeAlarmsAndTimers,
                            accentColor = accentColor,
                            onCheckedChange = { includeAlarmsAndTimers = it }
                        )
                        ExportIncludeRow(
                            label = "AI Customization History",
                            countText = "$aiCount sessions",
                            checked = includeAiHistory,
                            accentColor = accentColor,
                            onCheckedChange = { includeAiHistory = it }
                        )
                    }
                }

                Text(
                    text = "Ready to export $totalCount total record(s)",
                    style = MaterialTheme.typography.labelMedium,
                    color = accentColor,
                    fontWeight = FontWeight.SemiBold
                )

                // Save directly to device storage (Downloads / Drive) via Storage Access Framework
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onSaveToDevice(ExportFormat.CSV, options) },
                        enabled = canExport,
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_save_csv_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.TableChart,
                            contentDescription = null,
                            tint = onAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text("Save CSV", color = onAccent)
                    }

                    Button(
                        onClick = { onSaveToDevice(ExportFormat.PDF, options) },
                        enabled = canExport,
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_save_pdf_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PictureAsPdf,
                            contentDescription = null,
                            tint = onAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text("Save PDF", color = onAccent)
                    }
                }

                // One-tap Share sheet via FileProvider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onShareFile(ExportFormat.CSV, options) },
                        enabled = canExport,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_share_csv_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Share CSV")
                    }

                    OutlinedButton(
                        onClick = { onShareFile(ExportFormat.PDF, options) },
                        enabled = canExport,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_share_pdf_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Share PDF")
                    }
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
