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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AppPreferences
import com.example.data.SectionKey
import com.example.ui.theme.LocalSectionColors
import com.example.ui.theme.NamedColorPalette
import com.example.updater.DevUpdater
import kotlinx.coroutines.launch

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
    aiProviderSummary: String,
    onOpenAiProviderSetup: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checkingUpdate by remember { mutableStateOf(false) }
    var updateStatusText by remember { mutableStateOf("Checks rolling dev build for updates") }
    var currentVersionCode by remember { mutableStateOf(1) }

    LaunchedEffect(context) {
        try {
            val pInfo = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    android.content.pm.PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            currentVersionCode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                pInfo.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                pInfo.versionCode
            }
        } catch (_: Exception) {
            currentVersionCode = 1
        }
    }

    val sectionColors = LocalSectionColors.current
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

        // Google Account & Auto-Sync / Backup Card
        item {
            val syncTint = if (isGuestMode) Color(0xFFF59E0B) else Color(0xFF10B981)
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, syncTint.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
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
                                    .background(syncTint.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isGuestMode) Icons.Filled.CloudOff else Icons.Filled.CloudDone,
                                    contentDescription = null,
                                    tint = syncTint
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = if (isGuestMode) "Local Guest Mode" else userDisplayName.ifBlank { "Google Account" },
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = if (isGuestMode) {
                                        "Saved on this device only — sign in to enable cloud sync"
                                    } else {
                                        userEmail.ifBlank { "Signed in with Google" }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = lastSyncStatus,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = syncTint
                                )
                            }
                        }
                    }

                    if (isGuestMode) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onSignInWithGoogle,
                                enabled = !isSigningIn,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_google_sign_in_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = settingsAccent)
                            ) {
                                if (isSigningIn) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = onSettingsAccent
                                    )
                                } else {
                                    Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null, tint = onSettingsAccent, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(if (isSigningIn) "Signing in..." else "Sign In", color = onSettingsAccent)
                            }
                            OutlinedButton(
                                onClick = onExitGuestMode,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_exit_guest_button")
                            ) {
                                Text("Switch Account")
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
                                onCheckedChange = onToggleAutoSync,
                                colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF10B981))
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onSyncNow,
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

        // AI Provider & Model Setup Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, sectionColors.ai.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(sectionColors.ai.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = sectionColors.ai)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("AI Model & Provider", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = aiProviderSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onOpenAiProviderSetup,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_ai_provider_setup_button")
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Configure AI Provider & API Keys")
                    }
                }
            }
        }

        // Export & Import Records (JSON, CSV & PDF) Card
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
                                Text("Export & Import Records", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Download JSON/CSV/PDF backups or import schedule files",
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

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onQuickExportJson,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_export_json_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = settingsAccent)
                        ) {
                            Icon(Icons.Filled.DataObject, contentDescription = null, tint = onSettingsAccent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("JSON", color = onSettingsAccent)
                        }
                        Button(
                            onClick = onQuickExportCsv,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_export_csv_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = settingsAccent)
                        ) {
                            Icon(Icons.Filled.TableChart, contentDescription = null, tint = onSettingsAccent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("CSV", color = onSettingsAccent)
                        }
                        Button(
                            onClick = onQuickExportPdf,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_export_pdf_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = settingsAccent)
                        ) {
                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, tint = onSettingsAccent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PDF", color = onSettingsAccent)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onImportScheduleFile,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_import_schedule_button")
                        ) {
                            Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import File")
                        }
                        OutlinedButton(
                            onClick = onOpenExportOptions,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_customize_export_button")
                        ) {
                            Text("Customize")
                        }
                    }
                }
            }
        }

        // Appearance Mode Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.DarkMode, contentDescription = null, tint = settingsAccent)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Dark Obsidian Surface", style = MaterialTheme.typography.titleSmall)
                            Text("Toggle between Obsidian Dark & Editorial Light", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Switch(
                        checked = darkTheme,
                        onCheckedChange = onToggleDarkTheme,
                        modifier = Modifier.testTag("dark_theme_switch")
                    )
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
                    onClick = onResetAllColors,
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
                onApplyColorName = { newName -> onUpdateSectionColorByName(section, newName) }
            )
        }

        // Developer Auto-Update Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.SystemUpdate, contentDescription = null, tint = settingsAccent)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Developer Auto-Update", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                updateStatusText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            if (checkingUpdate) return@OutlinedButton
                            checkingUpdate = true
                            updateStatusText = "Checking remote build metadata..."
                            scope.launch {
                                try {
                                    val remote = DevUpdater.fetchRemoteBuild()
                                    if (remote == null) {
                                        updateStatusText = "No release metadata found yet (push to main first)"
                                    } else if (remote.versionCode > currentVersionCode) {
                                        updateStatusText = "Downloading " + remote.versionName + " (v" + remote.versionCode + ")..."
                                        val apk = DevUpdater.downloadApk(context, remote.assetName)
                                        if (apk != null) {
                                            updateStatusText = "Attempting silent install via Shizuku..."
                                            val installedSilently = DevUpdater.trySilentShizukuInstall(context, apk)
                                            if (!installedSilently) {
                                                updateStatusText = "Launching installer for " + remote.versionName + "..."
                                                DevUpdater.launchSystemInstaller(context, apk)
                                            }
                                        } else {
                                            updateStatusText = "APK download failed for " + remote.versionName
                                        }
                                    } else {
                                        updateStatusText = "Up to date (local v" + currentVersionCode + " vs remote v" + remote.versionCode + ")"
                                    }
                                } catch (_: Exception) {
                                    updateStatusText = "Update check failed"
                                } finally {
                                    checkingUpdate = false
                                }
                            }
                        },
                        enabled = !checkingUpdate,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_check_dev_update_button")
                    ) {
                        if (checkingUpdate) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Checking Dev Build...")
                        } else {
                            Icon(Icons.Filled.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Check Dev Update")
                        }
                    }
                }
            }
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
