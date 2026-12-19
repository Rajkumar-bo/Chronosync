package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.ActiveCardThemeFamily
import com.example.ui.theme.ActiveCardThemePreset
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NamedColorPalette
import com.example.ui.theme.activeScheduleCardMaterial

@Composable
fun ActiveCardThemeSettingsCard(
    selectedPreset: ActiveCardThemePreset,
    accentColor: Color,
    darkTheme: Boolean,
    onSelectPreset: (ActiveCardThemePreset) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberChronoHaptics()
    var selectedFamilyFilter by remember { mutableStateOf<ActiveCardThemeFamily?>(null) }

    val visiblePresets = remember(selectedFamilyFilter) {
        ActiveCardThemePreset.presetsFor(selectedFamilyFilter)
    }
    val cardAccent by animateColorAsState(
        targetValue = if (selectedPreset.isCustomMaterial) selectedPreset.primaryAccent(darkTheme) else accentColor,
        animationSpec = tween(durationMillis = 320),
        label = "active_card_theme_accent"
    )
    val previewTextColor = selectedPreset.readableTextColor(darkTheme)
    val previewMutedColor = selectedPreset.mutedTextColor(darkTheme)
    val previewAccent = selectedPreset.primaryAccent(darkTheme)
    val previewIsLight = !darkTheme && !selectedPreset.isCustomMaterial

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
            .fillMaxWidth()
            .threeDDepthCard(
                accentColor = cardAccent,
                cornerRadius = 22.dp,
                elevation = 11.dp,
                specularSweep = selectedPreset.isCustomMaterial
            )
            .border(1.dp, cardAccent.copy(alpha = 0.42f), RoundedCornerShape(22.dp))
            .testTag("settings_active_card_theme_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                ) {
                    ThreeDOrbIconBadge(
                        icon = Icons.Filled.Layers,
                        tint = cardAccent,
                        contentDescription = null,
                        size = 40.dp,
                        iconSize = 20.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Active Schedule Card Themes",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Preset 3D glassmorphism & metallic finishes for running cards",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (selectedPreset != ActiveCardThemePreset.DEFAULT_VOLUMETRIC) {
                    TextButton(
                        onClick = {
                            haptics.tick()
                            onSelectPreset(ActiveCardThemePreset.DEFAULT_VOLUMETRIC)
                        },
                        modifier = Modifier.testTag("active_card_theme_reset_button")
                    ) {
                        Text("Reset", color = cardAccent)
                    }
                }
            }

            // Live 3D Active Schedule Card Preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .threeDDepthCard(
                        accentColor = previewAccent,
                        cornerRadius = 18.dp,
                        elevation = 10.dp,
                        floating = selectedPreset.isCustomMaterial,
                        specularSweep = !selectedPreset.isCustomMaterial,
                        animateEntrance = false
                    )
                    .activeScheduleCardMaterial(
                        preset = selectedPreset,
                        isActive = true,
                        darkTheme = darkTheme,
                        cornerRadius = 18.dp,
                        animateSheen = true
                    )
                    .then(
                        if (!selectedPreset.isCustomMaterial) {
                            Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (previewIsLight) 0.7f else 0.55f))
                                .border(1.5.dp, previewAccent, RoundedCornerShape(18.dp))
                        } else {
                            Modifier
                        }
                    )
                    .padding(14.dp)
                    .testTag("active_card_theme_live_preview")
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(
                                        if (previewTextColor.luminance() > 0.5f) {
                                            Color.White.copy(alpha = 0.18f)
                                        } else {
                                            previewAccent.copy(alpha = 0.18f)
                                        }
                                    )
                                    .border(
                                        width = 0.9.dp,
                                        color = previewAccent.copy(alpha = 0.55f),
                                        shape = RoundedCornerShape(9.dp)
                                    )
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "09:30 AM",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selectedPreset.isCustomMaterial) previewTextColor else previewAccent
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = previewAccent.copy(alpha = if (previewTextColor.luminance() > 0.5f) 0.30f else 0.18f),
                                border = BorderStroke(1.dp, previewAccent.copy(alpha = 0.65f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        tint = if (selectedPreset.isCustomMaterial) previewTextColor else previewAccent,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text(
                                        text = "LIVE PREVIEW",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selectedPreset.isCustomMaterial) previewTextColor else previewAccent
                                    )
                                }
                            }
                        }

                        ThreeDInlineEmoji(emoji = selectedPreset.emoji, fontSize = 18.sp)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${selectedPreset.displayName} • ${selectedPreset.family.label}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = previewTextColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = selectedPreset.tagline,
                                style = MaterialTheme.typography.bodySmall,
                                color = previewMutedColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Family Filter Chips: All / Glassmorphism / Metallic / Classic
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedFamilyFilter == null,
                    onClick = {
                        haptics.tick()
                        selectedFamilyFilter = null
                    },
                    label = { Text("All (${ActiveCardThemePreset.entries.size})") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = cardAccent.copy(alpha = 0.22f),
                        selectedLabelColor = cardAccent
                    ),
                    modifier = Modifier.testTag("active_card_filter_all")
                )
                listOf(
                    ActiveCardThemeFamily.GLASSMORPHISM,
                    ActiveCardThemeFamily.METALLIC,
                    ActiveCardThemeFamily.STANDARD
                ).forEach { family ->
                    val count = remember(family) { ActiveCardThemePreset.presetsFor(family).size }
                    FilterChip(
                        selected = selectedFamilyFilter == family,
                        onClick = {
                            haptics.tick()
                            selectedFamilyFilter = family
                        },
                        label = { Text("${family.label} ($count)") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = cardAccent.copy(alpha = 0.22f),
                            selectedLabelColor = cardAccent
                        ),
                        modifier = Modifier.testTag("active_card_filter_${family.name.lowercase()}")
                    )
                }
            }

            // Selectable 3D Swatch Carousel
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                visiblePresets.forEach { preset ->
                    val isSelected = preset == selectedPreset
                    val swatchAccent = preset.primaryAccent(darkTheme)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) {
                            swatchAccent.copy(alpha = 0.16f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) swatchAccent else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .width(126.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                haptics.confirm()
                                onSelectPreset(preset)
                            }
                            .testTag("active_card_theme_${preset.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .shadow(
                                        elevation = if (isSelected) 8.dp else 3.dp,
                                        shape = RoundedCornerShape(12.dp),
                                        ambientColor = swatchAccent.copy(alpha = 0.55f),
                                        spotColor = swatchAccent.copy(alpha = 0.72f)
                                    )
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(preset.previewSwatchBrush())
                                    .border(
                                        width = 1.2.dp,
                                        brush = Brush.verticalGradient(
                                            colors = listOf(
                                                preset.rimTopColor,
                                                preset.rimMidColor,
                                                preset.rimBottomColor
                                            )
                                        ),
                                        shape = RoundedCornerShape(12.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = preset.emoji,
                                    fontSize = 20.sp
                                )
                                if (isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(swatchAccent)
                                            .border(1.dp, Color.White, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = "Selected theme",
                                            tint = NamedColorPalette.onColorFor(swatchAccent),
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    text = preset.displayName,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = preset.family.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) swatchAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
