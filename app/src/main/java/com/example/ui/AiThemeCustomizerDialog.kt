package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FontDownload
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.AiGeneratedPalette
import com.example.data.AiGeneratedThemeBundle
import com.example.data.ThemeCustomizerAiService
import com.example.ui.theme.AppTypographyTheme
import com.example.ui.theme.LocalTypographyTheme
import com.example.ui.theme.NamedColorPalette
import kotlinx.coroutines.launch

private sealed interface AiThemeUiState {
    data object Idle : AiThemeUiState
    data class Generating(val streamedPreview: String) : AiThemeUiState
    data class Ready(val bundle: AiGeneratedThemeBundle) : AiThemeUiState
    data class Error(val message: String) : AiThemeUiState
}

/**
 * 3D Animated AI App Customizer Dialog powered by Firebase AI Logic.
 * Generates coordinated 8-section Material 3 #RRGGBB accent palettes and font pairings,
 * lets the user inspect/tweak typography & light/dark surface, and apply app-wide with Undo support.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiThemeCustomizerDialog(
    currentDarkMode: Boolean,
    accentColor: Color,
    onDismiss: () -> Unit,
    onApplyThemeBundle: (AiGeneratedThemeBundle) -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptics = rememberChronoHaptics()
    val aiThemeService = remember { ThemeCustomizerAiService() }
    val activeTypography = LocalTypographyTheme.current

    var moodPrompt by remember { mutableStateOf("") }
    var uiState by remember { mutableStateOf<AiThemeUiState>(AiThemeUiState.Idle) }
    var selectedTypographyOverride by remember { mutableStateOf<AppTypographyTheme?>(null) }
    var selectedDarkOverride by remember { mutableStateOf<Boolean?>(null) }

    fun triggerGenerate(promptText: String) {
        val clean = promptText.trim().ifBlank { "Neon obsidian space cockpit with warm amber clocks" }
        scope.launch {
            uiState = AiThemeUiState.Generating("")
            selectedTypographyOverride = null
            selectedDarkOverride = null
            val res = aiThemeService.generateTheme(
                moodPrompt = clean,
                currentDarkMode = currentDarkMode,
                onStreamProgress = { partial ->
                    if (uiState is AiThemeUiState.Generating) {
                        uiState = AiThemeUiState.Generating(partial)
                    }
                }
            )
            res.fold(
                onSuccess = { generated ->
                    uiState = AiThemeUiState.Ready(generated)
                },
                onFailure = { err ->
                    uiState = AiThemeUiState.Error(
                        err.localizedMessage ?: "Firebase AI could not generate a theme right now."
                    )
                }
            )
        }
    }

    val quickMoods = remember {
        listOf(
            "Midnight Neon Observatory",
            "Warm Editorial Coffee",
            "Botanical Forest Zen",
            "Cyberpunk Terminal Glow",
            "Minimal Nordic Ivory",
            "Solar Pomodoro Warmth"
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .threeDDepthCard(
                    accentColor = accentColor,
                    cornerRadius = 26.dp,
                    elevation = 16.dp,
                    specularSweep = true
                )
                .testTag("ai_theme_customizer_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 680.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        ThreeDOrbIconBadge(
                            icon = Icons.Filled.Palette,
                            tint = accentColor,
                            contentDescription = null,
                            size = 44.dp,
                            iconSize = 22.dp
                        )
                        Column {
                            Text(
                                text = "AI Palette & Typography Studio",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Powered by Firebase AI Logic • Generates custom 8-section colors & fonts",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("ai_theme_dialog_close_button")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close AI Theme dialog")
                    }
                }

                // Mood Prompt Input
                OutlinedTextField(
                    value = moodPrompt,
                    onValueChange = { moodPrompt = it },
                    label = { Text("Describe your mood, aesthetic, or study vibe") },
                    placeholder = { Text("e.g., Cozy Oxford library at dusk, or Neon Tokyo sprint") },
                    maxLines = 2,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_theme_mood_input")
                )

                // Quick Aesthetic Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickMoods.forEach { mood ->
                        FilterChip(
                            selected = moodPrompt == mood,
                            onClick = {
                                haptics.tick()
                                moodPrompt = mood
                                triggerGenerate(mood)
                            },
                            label = { Text(mood, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accentColor.copy(alpha = 0.22f),
                                selectedLabelColor = accentColor
                            )
                        )
                    }
                }

                // Generate Button
                val onAccent = NamedColorPalette.onColorFor(accentColor)
                Button(
                    onClick = {
                        haptics.confirm()
                        triggerGenerate(moodPrompt)
                    },
                    enabled = uiState !is AiThemeUiState.Generating,
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("ai_theme_generate_button")
                ) {
                    if (uiState is AiThemeUiState.Generating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.2.dp,
                            color = onAccent
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Composing Palette & Fonts with Gemini...", color = onAccent)
                    } else {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = onAccent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Generate with Firebase AI", color = onAccent, fontWeight = FontWeight.Bold)
                    }
                }

                // State Views
                when (val s = uiState) {
                    is AiThemeUiState.Idle -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Current Font Theme: ${activeTypography.displayName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = accentColor
                                )
                                Text(
                                    text = "You can also switch typography directly below anytime, or ask Firebase AI to design a complete custom palette + font pairing above.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TypographyQuickPickerRow(
                                    selected = selectedTypographyOverride ?: activeTypography,
                                    accentColor = accentColor,
                                    onSelect = { chosen ->
                                        haptics.tick()
                                        selectedTypographyOverride = chosen
                                    }
                                )
                                if (selectedTypographyOverride != null && selectedTypographyOverride != activeTypography) {
                                    val chosenTypo = selectedTypographyOverride!!
                                    OutlinedButton(
                                        onClick = {
                                            haptics.confirm()
                                            onApplyThemeBundle(
                                                AiGeneratedThemeBundle(
                                                    themeName = "${chosenTypo.displayName} Typography",
                                                    rationale = chosenTypo.moodTags,
                                                    darkModeRecommended = currentDarkMode,
                                                    typographyTheme = chosenTypo,
                                                    typographyReason = chosenTypo.pairingLabel,
                                                    palette = AiGeneratedPalette(
                                                        college = "",
                                                        vacation = "",
                                                        addItem = "",
                                                        alarms = "",
                                                        timers = "",
                                                        ai = "",
                                                        tags = "",
                                                        settings = ""
                                                    )
                                                )
                                            )
                                            onDismiss()
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Filled.FontDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Apply \"${chosenTypo.displayName}\" Font Pairing")
                                    }
                                }
                            }
                        }
                    }

                    is AiThemeUiState.Generating -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = accentColor.copy(alpha = 0.10f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Streaming structured theme tokens...",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = accentColor
                                )
                                if (s.streamedPreview.isNotBlank()) {
                                    Text(
                                        text = s.streamedPreview.takeLast(140),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    is AiThemeUiState.Error -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = s.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                OutlinedButton(
                                    onClick = { triggerGenerate(moodPrompt) },
                                    modifier = Modifier.testTag("ai_theme_retry_button")
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Retry")
                                }
                            }
                        }
                    }

                    is AiThemeUiState.Ready -> {
                        val rawBundle = s.bundle
                        val effTypo = selectedTypographyOverride ?: rawBundle.typographyTheme
                        val effDark = selectedDarkOverride ?: rawBundle.darkModeRecommended
                        val effectiveBundle = rawBundle.copy(
                            typographyTheme = effTypo,
                            darkModeRecommended = effDark
                        )
                        val hexMap = remember(rawBundle) { rawBundle.palette.toSectionHexMap() }

                        AnimatedVisibility(visible = true, enter = fadeIn(), exit = fadeOut()) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = if (effDark) Color(0xFF0E1526) else Color(0xFFF6F8FC),
                                border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_theme_preview_card")
                            ) {
                                val previewOnBg = if (effDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
                                val previewMuted = if (effDark) Color(0xFF94A3B8) else Color(0xFF475569)
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = effectiveBundle.themeName,
                                                fontFamily = effTypo.displayFamily,
                                                style = MaterialTheme.typography.headlineSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = previewOnBg
                                            )
                                            Text(
                                                text = effectiveBundle.rationale,
                                                fontFamily = effTypo.bodyFamily,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = previewMuted
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                haptics.toggle(!effDark)
                                                selectedDarkOverride = !effDark
                                            },
                                            modifier = Modifier.testTag("ai_theme_toggle_dark_preview")
                                        ) {
                                            Icon(
                                                imageVector = if (effDark) Icons.Filled.DarkMode else Icons.Filled.LightMode,
                                                contentDescription = "Toggle generated dark or light mode",
                                                tint = previewOnBg
                                            )
                                        }
                                    }

                                    // 8-Section Accent Swatches
                                    val sectionLabels = listOf(
                                        "college" to "College",
                                        "vacation" to "Vacation",
                                        "addItem" to "Add",
                                        "alarms" to "Alarms",
                                        "timers" to "Timers",
                                        "ai" to "AI Studio",
                                        "tags" to "Tags",
                                        "settings" to "Settings"
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        sectionLabels.forEach { (key, title) ->
                                            val hex = hexMap[key].orEmpty()
                                            val swatchColor = NamedColorPalette.resolve(hex, accentColor).color
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = swatchColor.copy(alpha = 0.20f),
                                                border = BorderStroke(1.dp, swatchColor.copy(alpha = 0.55f))
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(14.dp)
                                                            .clip(CircleShape)
                                                            .background(swatchColor)
                                                    )
                                                    Column {
                                                        Text(
                                                            text = title,
                                                            fontFamily = effTypo.bodyFamily,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = previewOnBg,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                        Text(
                                                            text = hex,
                                                            fontFamily = effTypo.monoFamily,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = swatchColor
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    HorizontalDivider(color = previewMuted.copy(alpha = 0.25f))

                                    // Typography Specimen Preview & Switcher
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "Typography: ${effTypo.displayName} (${effTypo.pairingLabel})",
                                            fontFamily = effTypo.displayFamily,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = previewOnBg,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "09:30 AM • Physics & Quantum Lab — ${effectiveBundle.typographyReason}",
                                            fontFamily = effTypo.monoFamily,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = previewMuted
                                        )
                                        TypographyQuickPickerRow(
                                            selected = effTypo,
                                            accentColor = accentColor,
                                            onSelect = { chosen ->
                                                haptics.tick()
                                                selectedTypographyOverride = chosen
                                            }
                                        )
                                    }

                                    Button(
                                        onClick = {
                                            haptics.confirm()
                                            onApplyThemeBundle(effectiveBundle)
                                            onDismiss()
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = NamedColorPalette.resolve(hexMap["ai"].orEmpty(), accentColor).color
                                        ),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("ai_theme_apply_button")
                                    ) {
                                        val applyColor = NamedColorPalette.resolve(hexMap["ai"].orEmpty(), accentColor).color
                                        val onApply = NamedColorPalette.onColorFor(applyColor)
                                        Icon(Icons.Filled.Check, contentDescription = null, tint = onApply, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "Apply Palette & Typography",
                                            color = onApply,
                                            fontWeight = FontWeight.Bold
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
}

@Composable
private fun TypographyQuickPickerRow(
    selected: AppTypographyTheme,
    accentColor: Color,
    onSelect: (AppTypographyTheme) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AppTypographyTheme.entries.forEach { preset ->
            val isSelected = preset == selected
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) accentColor.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) accentColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                ),
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelect(preset) }
                    .testTag("typography_preset_${preset.id}")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = preset.displayName,
                        fontFamily = preset.displayFamily,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = preset.pairingLabel,
                        fontFamily = preset.bodyFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
