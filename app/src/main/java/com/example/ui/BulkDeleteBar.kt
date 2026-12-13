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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.ScheduleSend
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Reusable Material 3 multi-select toolbar for bulk deleting schedules, alarms/reminders, or timers.
 */
@Composable
fun BulkSelectionActionBar(
    selectedCount: Int,
    totalCount: Int,
    accentColor: Color,
    onSelectAllToggle: () -> Unit,
    onDeleteSelected: () -> Unit,
    onRescheduleSelected: (() -> Unit)? = null,
    rescheduleLabel: String = "Shift",
    onCancel: (() -> Unit)? = null,
    testTagPrefix: String = "bulk_select",
    modifier: Modifier = Modifier
) {
    val allSelected = totalCount > 0 && selectedCount >= totalCount
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (selectedCount > 0) accentColor.copy(alpha = 0.45f) else accentColor.copy(alpha = 0.35f),
                shape = RoundedCornerShape(16.dp)
            )
            .testTag("${testTagPrefix}_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (onCancel != null) {
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("${testTagPrefix}_cancel_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Exit multi-select mode"
                    )
                }
            }

            Text(
                text = if (selectedCount > 0) "$selectedCount sel." else "Select",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            TextButton(
                onClick = onSelectAllToggle,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                modifier = Modifier.testTag("${testTagPrefix}_toggle_all_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.DoneAll,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                    tint = accentColor
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    text = if (allSelected) "Clear" else "All",
                    color = accentColor,
                    maxLines = 1,
                    softWrap = false
                )
            }

            if (onRescheduleSelected != null) {
                OutlinedButton(
                    onClick = onRescheduleSelected,
                    enabled = selectedCount > 0,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = accentColor
                    ),
                    modifier = Modifier.testTag("${testTagPrefix}_reschedule_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ScheduleSend,
                        contentDescription = "Shift selected schedules",
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = rescheduleLabel,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Button(
                onClick = onDeleteSelected,
                enabled = selectedCount > 0,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("${testTagPrefix}_delete_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "Delete selected items",
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (selectedCount > 0) "Del ($selectedCount)" else "Del",
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

/**
 * Reusable confirmation dialog for single-scope or two-scope bulk deletion (e.g. current tag vs all tags).
 */
@Composable
fun BulkDeleteConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    secondaryDestructiveLabel: String? = null,
    onSecondaryDestructive: (() -> Unit)? = null,
    confirmTestTag: String = "confirm_bulk_delete_button"
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(text = message, style = MaterialTheme.typography.bodyMedium)
                if (secondaryDestructiveLabel != null && onSecondaryDestructive != null) {
                    OutlinedButton(
                        onClick = onSecondaryDestructive,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("${confirmTestTag}_all_scope")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(secondaryDestructiveLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag(confirmTestTag)
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
