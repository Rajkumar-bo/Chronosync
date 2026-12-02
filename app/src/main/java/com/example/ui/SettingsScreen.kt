package com.example.ui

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
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AppPreferences
import com.example.data.SectionKey
import com.example.ui.theme.LocalSectionColors
import com.example.ui.theme.NamedColorPalette

@Composable
fun SettingsScreen(
    isGuestMode: Boolean,
    isSigningIn: Boolean,
    userDisplayName: String,
    userEmail: String,
    preferences: AppPreferences,
    lastSyncStatus: String,
    onUpdateSectionColorByName: (SectionKey, String) -> Unit,
    onResetAllColors: () -> Unit,
    onToggleAutoSync: (Boolean) -> Unit,
    darkTheme: Boolean,
    onToggleDarkTheme: (Boolean) -> Unit,
    onSyncNow: () -> Unit,
    onSignInWithGoogle: () -> Unit,
    onExitGuestMode: () -> Unit,
    onSignOut: () -> Unit,
    exportSummaryText: String,
    onQuickExportJson: () -> Unit,
    onQuickExportCsv: () -> Unit,
    onQuickExportPdf: () -> Unit,
    onImportScheduleFile: () -> Unit,
    onOpenExportOptions: () -> Unit,
    aiProviderSummary: String = "Built-in Gemini • gemini-3.8-flash",
    onOpenAiProviderSetup: () -> Unit = {}
) {
    val sectionColors = LocalSectionColors.current
    val haptics = rememberChronoHaptics()
    val settingsAccent = sectionColors.settings
    val onSettingsAccent = NamedColorPalette.onColorFor(settingsAccent)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Settings Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(settingsAccent, settingsAccent.copy(alpha = 0.72f))
                        )
                    )
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Settings & Color Studio",
                            style = MaterialTheme.typography.headlineMedium,
                            color = onSettingsAccent
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Type any color name to theme every section + Google Cloud Auto-Sync",
                            style = MaterialTheme.typography.bodySmall,
                            color = onSettingsAccent.copy(alpha = 0.88f)
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.Palette,
                        contentDescription = null,
                        tint = onSettingsAccent,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }

        // AI Engine & Connect Any AI Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, sectionColors.ai.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(sectionColors.ai.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = sectionColors.ai
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("AI Engine & Connect Any AI", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Active: $aiProviderSummary",
                                style = MaterialTheme.typography.labelMedium,
                                color = sectionColors.ai,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Switch between Built-in Gemini Cloud, Gemini API Key, OpenAI, Claude, Groq, OpenRouter, Custom URL, or External AI Bridge",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Button(
                        onClick = {
                            haptics.tick()
                            onOpenAiProviderSetup()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = sectionColors.ai),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_ai_provider_button")
                    ) {
                        Text(
                            text = "Configure AI / API Keys",
                            color = NamedColorPalette.onColorFor(sectionColors.ai),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Account & Storage Mode Card (Google Cloud Sync or Local Mode without Gmail)
        item {
            val statusAccent = if (isGuestMode) settingsAccent else Color(0xFF10B981)
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, statusAccent.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(statusAccent.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isGuestMode) Icons.Filled.PhoneAndroid else Icons.Filled.CloudDone,
                                    contentDescription = null,
                                    tint = statusAccent
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = if (isGuestMode) "Local Mode (No Gmail)" else userDisplayName.ifBlank { "Google Account" },
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = if (isGuestMode) "All data is stored privately on this device"
                                    else userEmail.ifBlank { "Signed in with Google" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = lastSyncStatus,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusAccent
                                )
                            }
                        }
                    }

                    if (isGuestMode) {
                        Text(
                            text = "You're using ChronoSync without a Gmail account. Sign in with Google anytime if you want automatic cloud sync across devices.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    haptics.confirm()
                                    onSignInWithGoogle()
                                },
                                enabled = !isSigningIn,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_google_sign_in_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = settingsAccent)
                            ) {
                                if (isSigningIn) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = onSettingsAccent,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        Icons.Filled.Login,
                                        contentDescription = null,
                                        tint = onSettingsAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isSigningIn) "Signing in..." else "Sign in Google",
                                    color = onSettingsAccent
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    haptics.tick()
                                    onExitGuestMode()
                                },
                                enabled = !isSigningIn,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("exit_guest_mode_button")
                            ) {
                                Text("Login Screen")
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Auto-Sync & Cloud Backup", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Restores all data automatically on any device you install ChronoSync on",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = preferences.autoSyncEnabled,
                                onCheckedChange = {
                                    haptics.toggle(it)
                                    onToggleAutoSync(it)
                                },
                                colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF10B981))
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    haptics.confirm()
                                    onSyncNow()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sync_backup_now_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = settingsAccent)
                            ) {
                                Icon(Icons.Filled.CloudSync, contentDescription = null, tint = onSettingsAccent, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Backup Now", color = onSettingsAccent)
                            }
                            OutlinedButton(
                                onClick = onSignOut,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sign_out_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Sign Out")
                            }
                        }
                    }
                }
            }
        }

        // Portable Local Backup: Export & Import (JSON, CSV, PDF) Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, settingsAccent.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(settingsAccent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.FileDownload, contentDescription = null, tint = settingsAccent)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("Local Backup: Export & Import", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Export JSON, CSV, or PDF locally and restore anytime without cloud reliance",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = exportSummaryText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = settingsAccent
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = {
                                haptics.confirm()
                                onQuickExportJson()
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_export_json_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = settingsAccent)
                        ) {
                            Icon(Icons.Filled.Code, contentDescription = null, tint = onSettingsAccent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("JSON", color = onSettingsAccent, style = MaterialTheme.typography.labelLarge)
                        }
                        Button(
                            onClick = {
                                haptics.confirm()
                                onQuickExportCsv()
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_export_csv_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = settingsAccent)
                        ) {
                            Icon(Icons.Filled.TableChart, contentDescription = null, tint = onSettingsAccent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("CSV", color = onSettingsAccent, style = MaterialTheme.typography.labelLarge)
                        }
                        Button(
                            onClick = {
                                haptics.tick()
                                onQuickExportPdf()
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_export_pdf_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = settingsAccent)
                        ) {
                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, tint = onSettingsAccent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PDF", color = onSettingsAccent, style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = {
                                haptics.tick()
                                onImportScheduleFile()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_import_schedule_button")
                        ) {
                            Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import JSON/CSV")
                        }
                        OutlinedButton(
                            onClick = {
                                haptics.tick()
                                onOpenExportOptions()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_customize_export_button")
                        ) {
                            Text("Options & Share")
                        }
                    }
                }
            }
        }

        // Material 3 Light / Dark Theme Switcher Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, settingsAccent.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                    .testTag("theme_switcher_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = if (darkTheme) Icons.Filled.DarkMode else Icons.Filled.LightMode,
                                contentDescription = null,
                                tint = settingsAccent
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("App Theme (Material 3)", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = if (darkTheme) "Dark color scheme active" else "Light color scheme active",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = darkTheme,
                            onCheckedChange = {
                                haptics.toggle(it)
                                onToggleDarkTheme(it)
                            },
                            modifier = Modifier.testTag("dark_theme_switch"),
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = settingsAccent,
                                checkedThumbColor = onSettingsAccent
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ThemeModeOptionCard(
                            label = "Light Mode",
                            icon = Icons.Filled.LightMode,
                            selected = !darkTheme,
                            accentColor = settingsAccent,
                            testTagName = "theme_option_light",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                haptics.toggle(false)
                                onToggleDarkTheme(false)
                            }
                        )
                        ThemeModeOptionCard(
                            label = "Dark Mode",
                            icon = Icons.Filled.DarkMode,
                            selected = darkTheme,
                            accentColor = settingsAccent,
                            testTagName = "theme_option_dark",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                haptics.toggle(true)
                                onToggleDarkTheme(true)
                            }
                        )
                    }
                }
            }
        }

        // Section Color-by-Name Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Color Every Section by Name", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "Type names like Coral, Emerald, Midnight Blue, Gold, Crimson, Lavender, Sunset Orange...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = {
                        haptics.tick()
                        onResetAllColors()
                    },
                    modifier = Modifier.testTag("reset_colors_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reset")
                }
            }
        }

        // One interactive Color-by-Name card per app section!
        items(SectionKey.entries, key = { it.name }) { section ->
            SectionColorNameEditorCard(
                section = section,
                savedColorName = preferences.colorNameFor(section),
                onApplyColorName = { newName ->
                    haptics.confirm()
                    onUpdateSectionColorByName(section, newName)
                }
            )
        }
    }
}

@Composable
private fun SectionColorNameEditorCard(
    section: SectionKey,
    savedColorName: String,
    onApplyColorName: (String) -> Unit
) {
    var inputText by remember(savedColorName) { mutableStateOf(savedColorName) }
    val preview = remember(inputText) { NamedColorPalette.resolve(inputText) }
    val suggestions = remember(inputText) { NamedColorPalette.matchingNames(inputText, limit = 6) }
    val onPreview = NamedColorPalette.onColorFor(preview.color)

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, preview.color.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(preview.color)
                            .border(1.5.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(section.label, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = section.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = preview.color.copy(alpha = 0.2f)
                ) {
                    Text(
                        text = preview.canonicalName,
                        style = MaterialTheme.typography.labelSmall,
                        color = preview.color,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { if (it.length <= 40) inputText = it },
                    label = { Text("Color name for ${section.label}") },
                    placeholder = { Text("e.g., emerald, coral, gold") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("color_input_${section.name.lowercase()}")
                )
                Button(
                    onClick = { onApplyColorName(inputText) },
                    enabled = inputText.trim().isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = preview.color),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("apply_color_${section.name.lowercase()}")
                ) {
                    Text("Apply", color = onPreview)
                }
            }

            // Quick tappable named color suggestions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                suggestions.forEach { (name, color) ->
                    Surface(
                        onClick = {
                            inputText = name
                            onApplyColorName(name)
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = color.copy(alpha = 0.16f),
                        modifier = Modifier.border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(color)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(name, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeModeOptionCard(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accentColor: Color,
    testTagName: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val onAccent = NamedColorPalette.onColorFor(accentColor)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) accentColor else MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) accentColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                shape = RoundedCornerShape(14.dp)
            )
            .testTag(testTagName)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) onAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) onAccent else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
