package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.alarm.AudioSynthPcmGenerator
import com.example.alarm.AudioSynthPreferences
import com.example.alarm.CustomSynthAlertConfig
import com.example.alarm.HapticVibrationPattern
import com.example.alarm.SynthMelodyMode
import com.example.alarm.SynthWaveform
import com.example.alarm.TimerAlertController
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NamedColorPalette
import kotlin.math.roundToInt

/**
 * 3D Custom Audio Synthesizer & Haptic Vibration Pattern Studio for multi-timer alarms.
 * Reactive across ClockScreen and SettingsScreen via AudioSynthPreferences.config.
 */
@Composable
internal fun AudioSynthStudioCard(
    accentColor: Color,
    initiallyExpanded: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptics = rememberChronoHaptics()
    LaunchedEffect(context) {
        AudioSynthPreferences.init(context)
    }

    val config by AudioSynthPreferences.config.collectAsStateWithLifecycle()
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    val onAccent = NamedColorPalette.onColorFor(accentColor)

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
            .fillMaxWidth()
            .threeDDepthCard(
                accentColor = accentColor,
                cornerRadius = 22.dp,
                elevation = 12.dp,
                specularSweep = config.useCustomSynthAudio
            )
            .border(1.dp, accentColor.copy(alpha = 0.42f), RoundedCornerShape(22.dp))
            .testTag("audio_synth_studio_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header row (click to expand/collapse full studio)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        haptics.tick()
                        expanded = !expanded
                    }
                    .testTag("audio_synth_studio_header"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    ThreeDOrbIconBadge(
                        icon = Icons.Filled.GraphicEq,
                        tint = accentColor,
                        contentDescription = "Audio Synthesizer",
                        size = 42.dp,
                        iconSize = 22.dp
                    )
                    Column {
                        Text(
                            text = "Audio Synth & Haptic Patterns",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = config.summaryLabel(),
                            style = MaterialTheme.typography.labelSmall,
                            color = accentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse synthesizer settings" else "Expand synthesizer settings",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }

            // Quick toggle row always accessible even when collapsed
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "Custom Multi-Timer Synth Audio",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (config.useCustomSynthAudio) {
                            "Playing synthesized ${config.waveform.displayName} (${config.melodyMode.displayName})"
                        } else {
                            "Off — using default device alarm ringtone"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = config.useCustomSynthAudio,
                    onCheckedChange = { enabled ->
                        haptics.toggle(enabled)
                        AudioSynthPreferences.update(context) { it.copy(useCustomSynthAudio = enabled) }
                        if (enabled) {
                            expanded = true
                            TimerAlertController.previewSynthSound(
                                context,
                                config.copy(useCustomSynthAudio = true)
                            )
                        }
                    },
                    modifier = Modifier.testTag("synth_audio_enabled_switch"),
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = accentColor,
                        checkedThumbColor = onAccent
                    )
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // Live 3D Oscilloscope Visualizer
                    LiveSynthOscilloscope(
                        config = config,
                        accentColor = accentColor
                    )

                    // Waveform Selector
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Oscillator Waveform",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SynthWaveform.entries.forEach { wave ->
                                val selected = config.waveform == wave
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        haptics.tick()
                                        val updated = config.copy(waveform = wave, useCustomSynthAudio = true)
                                        AudioSynthPreferences.update(context) { updated }
                                        TimerAlertController.previewSynthSound(context, updated)
                                    },
                                    label = { Text(wave.displayName) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = accentColor.copy(alpha = 0.24f),
                                        selectedLabelColor = accentColor
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 44.dp)
                                        .testTag("synth_wave_${wave.name.lowercase()}")
                                )
                            }
                        }
                    }

                    // Melody Pattern Selector
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Alarm Melody Style",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SynthMelodyMode.entries.forEach { mode ->
                                val selected = config.melodyMode == mode
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        haptics.tick()
                                        val updated = config.copy(melodyMode = mode, useCustomSynthAudio = true)
                                        AudioSynthPreferences.update(context) { updated }
                                        TimerAlertController.previewSynthSound(context, updated)
                                    },
                                    label = { Text(mode.displayName) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = accentColor.copy(alpha = 0.24f),
                                        selectedLabelColor = accentColor
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 44.dp)
                                        .testTag("synth_melody_${mode.name.lowercase()}")
                                )
                            }
                        }
                    }

                    // Base Pitch (Hz) Slider + Musical Presets
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Pitch Frequency", style = MaterialTheme.typography.labelLarge)
                            Text(
                                text = "${config.baseFrequencyHz} Hz",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = accentColor
                            )
                        }
                        Slider(
                            value = config.baseFrequencyHz.toFloat(),
                            onValueChange = { raw ->
                                AudioSynthPreferences.update(context) {
                                    it.copy(baseFrequencyHz = raw.roundToInt())
                                }
                            },
                            valueRange = CustomSynthAlertConfig.MIN_FREQ_HZ.toFloat()..CustomSynthAlertConfig.MAX_FREQ_HZ.toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = accentColor,
                                activeTrackColor = accentColor
                            ),
                            modifier = Modifier.testTag("synth_frequency_slider")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CustomSynthAlertConfig.QUICK_FREQ_PRESETS.forEach { hz ->
                                val isPreset = kotlin.math.abs(config.baseFrequencyHz - hz) <= 6
                                Surface(
                                    onClick = {
                                        haptics.tick()
                                        val updated = config.copy(baseFrequencyHz = hz, useCustomSynthAudio = true)
                                        AudioSynthPreferences.update(context) { updated }
                                        TimerAlertController.previewSynthSound(context, updated)
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isPreset) accentColor.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.border(
                                        1.dp,
                                        if (isPreset) accentColor else MaterialTheme.colorScheme.outlineVariant,
                                        RoundedCornerShape(10.dp)
                                    )
                                ) {
                                    Text(
                                        text = "${hz}Hz",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = if (isPreset) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Tempo & Volume Sliders
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Tempo", style = MaterialTheme.typography.labelMedium)
                                Text(
                                    text = "${config.tempoBpm} BPM",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = accentColor
                                )
                            }
                            Slider(
                                value = config.tempoBpm.toFloat(),
                                onValueChange = { raw ->
                                    AudioSynthPreferences.update(context) {
                                        it.copy(tempoBpm = raw.roundToInt())
                                    }
                                },
                                valueRange = CustomSynthAlertConfig.MIN_BPM.toFloat()..CustomSynthAlertConfig.MAX_BPM.toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = accentColor,
                                    activeTrackColor = accentColor
                                ),
                                modifier = Modifier.testTag("synth_tempo_slider")
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Gain", style = MaterialTheme.typography.labelMedium)
                                Text(
                                    text = "${config.volumePercent}%",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = accentColor
                                )
                            }
                            Slider(
                                value = config.volumePercent.toFloat(),
                                onValueChange = { raw ->
                                    AudioSynthPreferences.update(context) {
                                        it.copy(volumePercent = raw.roundToInt())
                                    }
                                },
                                valueRange = CustomSynthAlertConfig.MIN_VOLUME.toFloat()..CustomSynthAlertConfig.MAX_VOLUME.toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = accentColor,
                                    activeTrackColor = accentColor
                                ),
                                modifier = Modifier.testTag("synth_volume_slider")
                            )
                        }
                    }

                    // Gentle Fade-In Toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Gentle Fade-In Ramp", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Gradually swells synth volume on the first cycle",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = config.fadeInEnabled,
                            onCheckedChange = { enabled ->
                                haptics.toggle(enabled)
                                AudioSynthPreferences.update(context) { it.copy(fadeInEnabled = enabled) }
                            },
                            modifier = Modifier.testTag("synth_fade_in_switch"),
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = accentColor,
                                checkedThumbColor = onAccent
                            )
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Haptic Vibration Pattern Section
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Vibration,
                                contentDescription = "Haptic Vibration",
                                tint = accentColor,
                                modifier = Modifier.size(22.dp)
                            )
                            Column {
                                Text(
                                    text = "Haptic Vibration Pattern",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (config.hapticEnabled) {
                                        "${config.hapticPattern.displayName} — ${config.hapticPattern.description}"
                                    } else {
                                        "Vibration muted for timer & alarm alerts"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = config.hapticEnabled,
                            onCheckedChange = { enabled ->
                                haptics.toggle(enabled)
                                val updated = config.copy(hapticEnabled = enabled)
                                AudioSynthPreferences.update(context) { updated }
                                if (enabled) {
                                    TimerAlertController.previewHapticPattern(context, updated)
                                }
                            },
                            modifier = Modifier.testTag("haptic_vibration_enabled_switch"),
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = accentColor,
                                checkedThumbColor = onAccent
                            )
                        )
                    }

                    if (config.hapticEnabled) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HapticVibrationPattern.entries.forEach { pattern ->
                                val selected = config.hapticPattern == pattern
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        val updated = config.copy(hapticPattern = pattern, hapticEnabled = true)
                                        AudioSynthPreferences.update(context) { updated }
                                        TimerAlertController.previewHapticPattern(context, updated)
                                    },
                                    label = { Text(pattern.displayName) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = accentColor.copy(alpha = 0.24f),
                                        selectedLabelColor = accentColor
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 44.dp)
                                        .testTag("haptic_pattern_${pattern.name.lowercase()}")
                                )
                            }
                        }

                        // Visual haptic pulse timeline
                        HapticRhythmTimeline(
                            pattern = config.hapticPattern,
                            intensityPercent = config.hapticIntensityPercent,
                            accentColor = accentColor
                        )

                        // Vibration Strength Slider
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Vibration Strength", style = MaterialTheme.typography.labelMedium)
                                Text(
                                    text = "${config.hapticIntensityPercent}%",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = accentColor
                                )
                            }
                            Slider(
                                value = config.hapticIntensityPercent.toFloat(),
                                onValueChange = { raw ->
                                    AudioSynthPreferences.update(context) {
                                        it.copy(hapticIntensityPercent = raw.roundToInt())
                                    }
                                },
                                valueRange = CustomSynthAlertConfig.MIN_HAPTIC_INTENSITY.toFloat()..CustomSynthAlertConfig.MAX_HAPTIC_INTENSITY.toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = accentColor,
                                    activeTrackColor = accentColor
                                ),
                                modifier = Modifier.testTag("haptic_intensity_slider")
                            )
                        }
                    }

                    // 1-Tap Preview Action Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                haptics.confirm()
                                TimerAlertController.previewSynthSound(context, config)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("preview_synth_sound_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = onAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Preview Synth", color = onAccent, maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = {
                                TimerAlertController.previewHapticPattern(context, config)
                            },
                            enabled = config.hapticEnabled,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("preview_haptic_pattern_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Vibration,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Feel Pattern", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveSynthOscilloscope(
    config: CustomSynthAlertConfig,
    accentColor: Color
) {
    val infinite = rememberInfiniteTransition(label = "synth_oscilloscope")
    val durationMs = (2800 - (config.tempoBpm - 60) * 12).coerceIn(700, 2800)
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = durationMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "osc_phase"
    )

    val cycles = (1.6f + (config.baseFrequencyHz - 220f) / 380f).coerceIn(1.5f, 4.5f)
    val ampScale = (config.volumePercent / 100f).coerceIn(0.2f, 1f)
    val chamberBg = MaterialTheme.colorScheme.surfaceContainerLowest

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(82.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        chamberBg,
                        accentColor.copy(alpha = 0.12f),
                        chamberBg
                    )
                )
            )
            .border(1.dp, accentColor.copy(alpha = 0.32f), RoundedCornerShape(16.dp))
            .testTag("synth_oscilloscope_canvas")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val midY = size.height / 2f
            val maxAmp = (size.height * 0.37f) * ampScale

            // Center baseline & subtle oscilloscope grid
            drawLine(
                color = accentColor.copy(alpha = 0.22f),
                start = Offset(0f, midY),
                end = Offset(size.width, midY),
                strokeWidth = 1.dp.toPx()
            )
            for (i in 1..5) {
                val gx = size.width * (i / 6f)
                drawLine(
                    color = accentColor.copy(alpha = 0.10f),
                    start = Offset(gx, 0f),
                    end = Offset(gx, size.height),
                    strokeWidth = 1.dp.toPx()
                )
            }

            val points = AudioSynthPcmGenerator.sampleWaveformPreviewPoints(
                waveform = config.waveform,
                pointCount = 96,
                cycles = cycles,
                phaseOffsetCycles = phase
            )
            val path = Path()
            points.forEachIndexed { idx, sample ->
                val x = (idx.toFloat() / (points.size - 1).toFloat()) * size.width
                val y = midY - sample * maxAmp
                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }

            // Neon glow pass
            drawPath(
                path = path,
                color = accentColor.copy(alpha = if (config.useCustomSynthAudio) 0.34f else 0.16f),
                style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            // Main glowing signal trace
            drawPath(
                path = path,
                color = if (config.useCustomSynthAudio) accentColor else accentColor.copy(alpha = 0.5f),
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            // Specular highlight filament
            drawPath(
                path = path,
                color = Color.White.copy(alpha = if (config.useCustomSynthAudio) 0.55f else 0.2f),
                style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

@Composable
private fun HapticRhythmTimeline(
    pattern: HapticVibrationPattern,
    intensityPercent: Int,
    accentColor: Color
) {
    val scaledAmps = remember(pattern, intensityPercent) {
        AudioSynthPcmGenerator.buildScaledAmplitudes(pattern, intensityPercent)
    }
    val totalMs = pattern.timingsMs.sum().coerceAtLeast(1L)
    val trackBg = MaterialTheme.colorScheme.surfaceContainerHighest

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(trackBg)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        var elapsed = 0L
        pattern.timingsMs.forEachIndexed { idx, duration ->
            val startX = (elapsed.toFloat() / totalMs.toFloat()) * size.width
            val widthPx = (duration.toFloat() / totalMs.toFloat()) * size.width
            val amp = scaledAmps.getOrElse(idx) { 0 }
            if (amp > 0 && widthPx > 1f) {
                val heightFrac = (amp / 255f).coerceIn(0.2f, 1f)
                val barH = size.height * heightFrac
                val topY = (size.height - barH) / 2f
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(accentColor, accentColor.copy(alpha = 0.65f))
                    ),
                    topLeft = Offset(startX, topY),
                    size = Size(widthPx.coerceAtLeast(4.dp.toPx()), barH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }
            elapsed += duration
        }
    }
}
