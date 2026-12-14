package com.example.ui

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.alarm.AlertTonePreferences
import com.example.alarm.AutoAlarmTonePreset
import com.example.alarm.StretchBreakTonePreset
import com.example.alarm.TimerAlertController
import com.example.ui.theme.NamedColorPalette

/**
 * 3D Settings card for choosing custom Auto Alarm and Ergonomic Stretch Break notification tones,
 * supporting built-in synthesized presets, instant audio preview, and Android's native Ringtone Picker.
 */
@Composable
internal fun AlertToneSettingsCard(
    accentColor: Color,
    initiallyExpanded: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptics = rememberChronoHaptics()
    val onAccent = NamedColorPalette.onColorFor(accentColor)

    LaunchedEffect(context) {
        AlertTonePreferences.init(context)
    }

    DisposableEffect(Unit) {
        onDispose {
            TimerAlertController.stopTonePreview()
        }
    }

    val toneConfig by AlertTonePreferences.config.collectAsStateWithLifecycle()
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }

    val autoAlarmRingtoneLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val pickedUri = extractPickedRingtoneUri(result.data)
            if (pickedUri != null) {
                val title = resolveRingtoneTitle(context, pickedUri, fallback = "Device Alarm Tone")
                val updated = toneConfig.copy(
                    autoAlarmTone = AutoAlarmTonePreset.DEVICE_RINGTONE,
                    autoAlarmCustomUri = pickedUri.toString(),
                    autoAlarmCustomTitle = title
                )
                AlertTonePreferences.update(context) { updated }
                TimerAlertController.previewAutoAlarmTone(context, updated)
            }
        }
    }

    val stretchBreakRingtoneLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val pickedUri = extractPickedRingtoneUri(result.data)
            if (pickedUri != null) {
                val title = resolveRingtoneTitle(context, pickedUri, fallback = "Device Notification Tone")
                val updated = toneConfig.copy(
                    stretchBreakSoundEnabled = true,
                    stretchBreakTone = StretchBreakTonePreset.DEVICE_NOTIFICATION,
                    stretchBreakCustomUri = pickedUri.toString(),
                    stretchBreakCustomTitle = title
                )
                AlertTonePreferences.update(context) { updated }
                TimerAlertController.previewStretchBreakTone(context, updated)
            } else {
                val updated = toneConfig.copy(
                    stretchBreakSoundEnabled = true,
                    stretchBreakTone = StretchBreakTonePreset.SILENT_VIBRATE
                )
                AlertTonePreferences.update(context) { updated }
            }
        }
    }

    fun launchAutoAlarmPicker() {
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Select Auto Alarm Tone")
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            val existing = toneConfig.autoAlarmCustomUri.takeIf { it.isNotBlank() }
                ?.let { runCatching { Uri.parse(it) }.getOrNull() }
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existing)
        }
        runCatching { autoAlarmRingtoneLauncher.launch(intent) }
    }

    fun launchStretchBreakPicker() {
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Select Stretch Break Notification Tone")
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            val existing = toneConfig.stretchBreakCustomUri.takeIf { it.isNotBlank() }
                ?.let { runCatching { Uri.parse(it) }.getOrNull() }
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existing)
        }
        runCatching { stretchBreakRingtoneLauncher.launch(intent) }
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
            .fillMaxWidth()
            .threeDDepthCard(
                accentColor = accentColor,
                cornerRadius = 22.dp,
                elevation = 10.dp
            )
            .border(1.dp, accentColor.copy(alpha = 0.38f), RoundedCornerShape(22.dp))
            .testTag("alert_tone_settings_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Card Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        haptics.tick()
                        expanded = !expanded
                    }
                    .testTag("alert_tone_settings_header"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    ThreeDOrbIconBadge(
                        icon = Icons.Filled.NotificationsActive,
                        tint = accentColor,
                        contentDescription = "Auto Alarm and Stretch Break Tones",
                        size = 42.dp,
                        iconSize = 21.dp
                    )
                    Column {
                        Text(
                            text = "Auto Alarm & Stretch Break Tones",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = toneConfig.summaryLabel(),
                            style = MaterialTheme.typography.labelSmall,
                            color = accentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse tone settings" else "Expand tone settings",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                    // Section 1: Auto Alarm Tone Picker
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                RoundedCornerShape(16.dp)
                            )
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Alarm,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = "Auto Alarm Tone",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = toneConfig.autoAlarmTone.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = accentColor.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = toneConfig.activeAutoAlarmLabel(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = accentColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AutoAlarmTonePreset.entries.forEach { preset ->
                                val selected = toneConfig.autoAlarmTone == preset
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        haptics.tick()
                                        if (preset == AutoAlarmTonePreset.DEVICE_RINGTONE &&
                                            toneConfig.autoAlarmCustomUri.isBlank()
                                        ) {
                                            launchAutoAlarmPicker()
                                        } else {
                                            val updated = toneConfig.copy(autoAlarmTone = preset)
                                            AlertTonePreferences.update(context) { updated }
                                            TimerAlertController.previewAutoAlarmTone(context, updated)
                                        }
                                    },
                                    label = { Text(preset.displayName) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = accentColor.copy(alpha = 0.22f),
                                        selectedLabelColor = accentColor
                                    ),
                                    modifier = Modifier.testTag("auto_alarm_tone_${preset.name.lowercase()}")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    haptics.tick()
                                    launchAutoAlarmPicker()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("pick_device_auto_alarm_tone_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.LibraryMusic,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (toneConfig.autoAlarmCustomTitle.isNotBlank()) {
                                        "Phone: ${toneConfig.autoAlarmCustomTitle}"
                                    } else {
                                        "Phone Ringtone"
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            FilledTonalButton(
                                onClick = {
                                    haptics.tick()
                                    TimerAlertController.previewAutoAlarmTone(context, toneConfig)
                                },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = accentColor.copy(alpha = 0.2f),
                                    contentColor = accentColor
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("preview_auto_alarm_tone_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = "Preview Auto Alarm Tone",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Preview")
                            }
                        }
                    }

                    // Section 2: Stretch Break Notification Tone Picker
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                RoundedCornerShape(16.dp)
                            )
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SelfImprovement,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = "Stretch Break Notification Tone",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (toneConfig.stretchBreakSoundEnabled) {
                                            toneConfig.stretchBreakTone.subtitle
                                        } else {
                                            "Muted — stretch breaks vibrate silently"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Switch(
                                checked = toneConfig.stretchBreakSoundEnabled,
                                onCheckedChange = { enabled ->
                                    haptics.toggle(enabled)
                                    val updated = toneConfig.copy(stretchBreakSoundEnabled = enabled)
                                    AlertTonePreferences.update(context) { updated }
                                    if (enabled) {
                                        TimerAlertController.previewStretchBreakTone(context, updated)
                                    } else {
                                        TimerAlertController.stopTonePreview()
                                    }
                                },
                                modifier = Modifier.testTag("stretch_break_tone_enabled_switch"),
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = accentColor,
                                    checkedThumbColor = onAccent
                                )
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (toneConfig.isStretchBreakMuted()) {
                                    Icons.Filled.VolumeOff
                                } else {
                                    Icons.Filled.VolumeUp
                                },
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Active: ${toneConfig.activeStretchBreakLabel()}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = accentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        AnimatedVisibility(
                            visible = toneConfig.stretchBreakSoundEnabled,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    StretchBreakTonePreset.entries.forEach { preset ->
                                        val selected = toneConfig.stretchBreakTone == preset
                                        FilterChip(
                                            selected = selected,
                                            onClick = {
                                                haptics.tick()
                                                if (preset == StretchBreakTonePreset.DEVICE_NOTIFICATION &&
                                                    toneConfig.stretchBreakCustomUri.isBlank()
                                                ) {
                                                    launchStretchBreakPicker()
                                                } else {
                                                    val updated = toneConfig.copy(
                                                        stretchBreakSoundEnabled = true,
                                                        stretchBreakTone = preset
                                                    )
                                                    AlertTonePreferences.update(context) { updated }
                                                    TimerAlertController.previewStretchBreakTone(context, updated)
                                                }
                                            },
                                            label = { Text(preset.displayName) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = accentColor.copy(alpha = 0.22f),
                                                selectedLabelColor = accentColor
                                            ),
                                            modifier = Modifier.testTag("stretch_break_tone_${preset.name.lowercase()}")
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            haptics.tick()
                                            launchStretchBreakPicker()
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("pick_device_stretch_break_tone_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.LibraryMusic,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = if (toneConfig.stretchBreakCustomTitle.isNotBlank()) {
                                                "Phone: ${toneConfig.stretchBreakCustomTitle}"
                                            } else {
                                                "Phone Notification"
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            haptics.tick()
                                            TimerAlertController.previewStretchBreakTone(context, toneConfig)
                                        },
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = accentColor.copy(alpha = 0.2f),
                                            contentColor = accentColor
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("preview_stretch_break_tone_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.PlayArrow,
                                            contentDescription = "Preview Stretch Break Tone",
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("Preview")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun extractPickedRingtoneUri(data: Intent?): Uri? {
    if (data == null) return null
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
    } else {
        @Suppress("DEPRECATION")
        data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
    }
}

private fun resolveRingtoneTitle(
    context: android.content.Context,
    uri: Uri,
    fallback: String
): String {
    return runCatching {
        RingtoneManager.getRingtone(context, uri)?.getTitle(context)?.takeIf { it.isNotBlank() }
    }.getOrNull() ?: fallback
}
