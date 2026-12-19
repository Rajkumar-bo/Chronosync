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
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FontDownload
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AppPreferences
import com.example.data.SectionKey
import com.example.ui.theme.ActiveCardThemePreset
import com.example.ui.theme.AppTypographyTheme
import com.example.ui.theme.LocalSectionColors
import com.example.ui.theme.NamedColorPalette
import com.example.updater.AutoSyncAndUpdatePreferences
import com.example.updater.DevUpdater
import com.example.updater.GitHubUpdateCheckResult
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    isGuestMode: Boolean,
    isSigningIn: Boolean,
    userDisplayName: String,
    userEmail: String,
    preferences: AppPreferences,
    lastSyncStatus: String,
    isAutoSyncing: Boolean = false,
    cloudSyncIntervalMinutes: Int = AutoSyncAndUpdatePreferences.DEFAULT_CLOUD_SYNC_INTERVAL_MINUTES,
    onChangeCloudSyncIntervalMinutes: (Int) -> Unit = {},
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
    onOpenAiProviderSetup: () -> Unit,
    hardwareButtonDismissEnabled: Boolean = true,
    persistentScreenAlertEnabled: Boolean = true,
    canUseFullScreenIntent: Boolean = true,
    onToggleHardwareButtonDismiss: (Boolean) -> Unit = {},
    onTogglePersistentScreenAlert: (Boolean) -> Unit = {},
    onOpenFullScreenIntentSettings: () -> Unit = {},
    bottomBarAutoHideSeconds: Int = UiMotionPreferences.DEFAULT_AUTO_HIDE_SECONDS,
    threeDAnimationsEnabled: Boolean = true,
    onChangeBottomBarAutoHideSeconds: (Int) -> Unit = {},
    onToggleThreeDAnimations: (Boolean) -> Unit = {},
    githubAutoUpdateEnabled: Boolean = true,
    githubCheckIntervalMinutes: Int = AutoSyncAndUpdatePreferences.DEFAULT_GITHUB_CHECK_INTERVAL_MINUTES,
    isCheckingGitHubUpdate: Boolean = false,
    isInstallingGitHubUpdate: Boolean = false,
    githubUpdateResult: GitHubUpdateCheckResult? = null,
    githubUpdateStatusMessage: String = "Auto-checks GitHub workflow for app updates",
    localVersionCode: Int = 1,
    localVersionName: String = "1.0",
    onToggleGitHubAutoUpdate: (Boolean) -> Unit = {},
    onChangeGitHubCheckIntervalMinutes: (Int) -> Unit = {},
    onCheckGitHubUpdateNow: () -> Unit = {},
    onInstallGitHubUpdateNow: () -> Unit = {},
    maxStudyMinutes: Int = HealthLimitPreferences.DEFAULT_MAX_STUDY_MINUTES,
    stretchBreakMinutes: Int = HealthLimitPreferences.DEFAULT_STRETCH_BREAK_MINUTES,
    dailySittingLimitMinutes: Int = HealthLimitPreferences.DEFAULT_DAILY_SITTING_LIMIT_MINUTES,
    onChangeMaxStudyMinutes: (Int) -> Unit = {},
    onChangeStretchBreakMinutes: (Int) -> Unit = {},
    onChangeDailySittingLimitMinutes: (Int) -> Unit = {},
    onRefreshHomeWidget: () -> Unit = {},
    onHomeWidgetNotice: (String) -> Unit = {},
    currentTypographyTheme: AppTypographyTheme = AppTypographyTheme.CHRONO_TECH,
    onSelectTypographyTheme: (AppTypographyTheme) -> Unit = {},
    currentActiveCardTheme: ActiveCardThemePreset = ActiveCardThemePreset.DEFAULT_VOLUMETRIC,
    onSelectActiveCardTheme: (ActiveCardThemePreset) -> Unit = {},
    onOpenAiThemeDialog: () -> Unit = {},
    undoCount: Int = 0,
    onOpenGlobalUndo: () -> Unit = {}
) {
    val context = LocalContext.current
    val haptics = rememberChronoHaptics()

    val sectionColors = LocalSectionColors.current
    val settingsAccent = sectionColors.settings
    val onSettingsAccent = NamedColorPalette.onColorFor(settingsAccent)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Settings Living 3D Media Hero Banner
        item {
            ThreeDAnimatedMediaStage(
                drawableRes = R.drawable.img_3d_schedules_orb,
                contentDescription = "Settings and color studio 3D scene",
                accentColor = settingsAccent,
                cornerRadius = 24.dp,
                scrimColor = Color(0xD6080D1C),
                tintOverlayAlpha = 0.62f,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        ThreeDAnimatedText(
                            text = "Settings & Color Studio",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            depthColor = settingsAccent.copy(alpha = 0.58f),
                            extrusionDepthDp = 1.6f
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "3D effects, custom palettes, Undo, Google Sync & auto-updates",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.88f)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    ThreeDAnimatedEmoji(
                        emoji = "⚙️",
                        accentColor = settingsAccent,
                        contentDescription = null,
                        size = 50.dp,
                        emojiFontSize = 25.sp,
                        enableOrbitRing = true
                    )
                }
            }
        }

        // Google Account & Continuous Auto Cloud Sync Card
        item {
            val syncTint = if (isGuestMode) Color(0xFFF59E0B) else Color(0xFF10B981)
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .threeDDepthCard(
                        accentColor = syncTint,
                        cornerRadius = 20.dp,
                        elevation = 10.dp,
                        specularSweep = !isGuestMode && preferences.autoSyncEnabled
                    )
                    .border(1.dp, syncTint.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                    .testTag("settings_google_auto_sync_card")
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
                                if (isAutoSyncing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.2.dp,
                                        color = syncTint
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (isGuestMode) Icons.Filled.CloudOff else Icons.Filled.CloudDone,
                                        contentDescription = null,
                                        tint = syncTint
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = if (isGuestMode) "Local Guest Mode" else userDisplayName.ifBlank { "Google Account" },
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = if (isGuestMode) {
                                        "Turn on Google Auto Cloud Sync below to sign in and back up everywhere"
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

                    // Master Auto Cloud Sync (Google Account) toggle — always visible
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "Auto Cloud Sync (Google Account)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (isGuestMode) {
                                    "Sign in with Google to auto-sync schedules, timers & settings on every change"
                                } else if (preferences.autoSyncEnabled) {
                                    "Syncs automatically on every change + checks every ${AutoSyncAndUpdatePreferences.formatIntervalLabel(cloudSyncIntervalMinutes)}"
                                } else {
                                    "Paused — turn on to automatically sync changes to Google Cloud at all times"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = !isGuestMode && preferences.autoSyncEnabled,
                            onCheckedChange = { enabled ->
                                haptics.toggle(enabled)
                                if (isGuestMode) {
                                    if (enabled) {
                                        AutoSyncAndUpdatePreferences.setPendingEnableSyncAfterSignIn(context, true)
                                        onSignInWithGoogle()
                                    }
                                } else {
                                    onToggleAutoSync(enabled)
                                }
                            },
                            modifier = Modifier.testTag("settings_auto_cloud_sync_switch"),
                            colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF10B981))
                        )
                    }

                    if (!isGuestMode && preferences.autoSyncEnabled) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Always-on background check interval (instant on edits + periodic verify):",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AutoSyncAndUpdatePreferences.CLOUD_SYNC_INTERVAL_OPTIONS.forEach { mins ->
                                    val selected = cloudSyncIntervalMinutes == mins
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            haptics.tick()
                                            onChangeCloudSyncIntervalMinutes(mins)
                                        },
                                        label = { Text("Every ${AutoSyncAndUpdatePreferences.formatIntervalLabel(mins)}") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = syncTint.copy(alpha = 0.22f),
                                            selectedLabelColor = syncTint
                                        ),
                                        modifier = Modifier.testTag("cloud_sync_interval_${mins}m")
                                    )
                                }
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
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onSyncNow,
                                enabled = !isAutoSyncing,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sync_backup_now_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = settingsAccent)
                            ) {
                                Icon(Icons.Filled.CloudSync, contentDescription = null, tint = onSettingsAccent, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isAutoSyncing) "Syncing..." else "Sync Now", color = onSettingsAccent)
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

        // Automatic GitHub Workflow App Update Checker Card
        item {
            val updateReady = githubUpdateResult?.updateAvailable == true
            val updateAccent = if (updateReady) Color(0xFF10B981) else sectionColors.timers
            val onUpdateAccent = NamedColorPalette.onColorFor(updateAccent)
            val checkedAtLabel = githubUpdateResult?.checkedAtMillis?.takeIf { it > 0L }?.let { ms ->
                SimpleDateFormat("hh:mm a", Locale.US).format(Date(ms))
            }

            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .threeDDepthCard(
                        accentColor = updateAccent,
                        cornerRadius = 20.dp,
                        elevation = 10.dp,
                        specularSweep = updateReady || githubAutoUpdateEnabled
                    )
                    .border(1.dp, updateAccent.copy(alpha = 0.40f), RoundedCornerShape(20.dp))
                    .testTag("settings_github_auto_update_card")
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
                                icon = Icons.Filled.SystemUpdate,
                                tint = updateAccent,
                                contentDescription = null,
                                size = 40.dp,
                                iconSize = 20.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "GitHub Workflow Auto-Update",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Auto-checks ${DevUpdater.REPO_SLUG} workflow for new builds",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = githubAutoUpdateEnabled,
                            onCheckedChange = { enabled ->
                                haptics.toggle(enabled)
                                onToggleGitHubAutoUpdate(enabled)
                            },
                            modifier = Modifier.testTag("settings_auto_update_switch"),
                            colors = SwitchDefaults.colors(checkedTrackColor = updateAccent)
                        )
                    }

                    // Live build & GitHub workflow status box
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = updateAccent.copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = githubUpdateStatusMessage,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (updateReady) updateAccent else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = buildString {
                                    append("Installed: v$localVersionCode ($localVersionName)")
                                    githubUpdateResult?.remoteBuild?.let { remote ->
                                        append(" • Remote: v${remote.versionCode} (${remote.versionName.ifBlank { "latest-dev" }})")
                                    }
                                    if (checkedAtLabel != null) {
                                        append(" • Checked $checkedAtLabel")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            githubUpdateResult?.workflowRun?.let { run ->
                                Text(
                                    text = run.displayLabel(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = updateAccent
                                )
                            }
                        }
                    }

                    if (githubAutoUpdateEnabled) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Auto-check GitHub workflow interval (also checks on app launch & resume):",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AutoSyncAndUpdatePreferences.GITHUB_CHECK_INTERVAL_OPTIONS.forEach { mins ->
                                    val selected = githubCheckIntervalMinutes == mins
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            haptics.tick()
                                            onChangeGitHubCheckIntervalMinutes(mins)
                                        },
                                        label = { Text("Every ${AutoSyncAndUpdatePreferences.formatIntervalLabel(mins)}") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = updateAccent.copy(alpha = 0.22f),
                                            selectedLabelColor = updateAccent
                                        ),
                                        modifier = Modifier.testTag("github_update_interval_${mins}m")
                                    )
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                haptics.tick()
                                onCheckGitHubUpdateNow()
                            },
                            enabled = !isCheckingGitHubUpdate && !isInstallingGitHubUpdate,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_check_dev_update_button")
                        ) {
                            if (isCheckingGitHubUpdate) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(6.dp))
                                Text("Checking...")
                            } else {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Check Now")
                            }
                        }

                        if (updateReady) {
                            Button(
                                onClick = {
                                    haptics.confirm()
                                    onInstallGitHubUpdateNow()
                                },
                                enabled = !isInstallingGitHubUpdate,
                                colors = ButtonDefaults.buttonColors(containerColor = updateAccent),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_install_dev_update_button")
                            ) {
                                if (isInstallingGitHubUpdate) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = onUpdateAccent
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Updating...", color = onUpdateAccent)
                                } else {
                                    Icon(Icons.Filled.SystemUpdate, contentDescription = null, tint = onUpdateAccent, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Install Update", color = onUpdateAccent)
                                }
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    DevUpdater.openGitHubWorkflowReleases(
                                        context = context,
                                        customUrl = githubUpdateResult?.workflowRun?.htmlUrl
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_open_github_workflow_button")
                            ) {
                                Text("View Workflow")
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
                    .threeDDepthCard(accentColor = sectionColors.ai, cornerRadius = 20.dp, elevation = 10.dp)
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
                    .threeDDepthCard(accentColor = settingsAccent, cornerRadius = 20.dp, elevation = 10.dp)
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

        // 3D Visuals & Bottom Bar Auto-Hide Time Period Card
        item {
            val haptics = rememberChronoHaptics()
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .threeDDepthCard(
                        accentColor = settingsAccent,
                        cornerRadius = 20.dp,
                        elevation = 12.dp,
                        specularSweep = true
                    )
                    .border(1.dp, settingsAccent.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            ThreeDOrbIconBadge(
                                icon = Icons.Filled.ViewInAr,
                                tint = settingsAccent,
                                contentDescription = null,
                                size = 40.dp,
                                iconSize = 20.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "3D Animated Depth & Dock",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Volumetric 3D cards, glowing rings, and auto-hiding bottom bar",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = threeDAnimationsEnabled,
                            onCheckedChange = {
                                haptics.toggle(it)
                                onToggleThreeDAnimations(it)
                            },
                            modifier = Modifier.testTag("three_d_animations_switch"),
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = settingsAccent,
                                checkedThumbColor = onSettingsAccent
                            )
                        )
                    }

                    Text(
                        text = if (bottomBarAutoHideSeconds > 0) {
                            "Bottom bar auto-hide timer: ${bottomBarAutoHideSeconds}s (tap the bottom Up-Bar anytime to bring it up)"
                        } else {
                            "Bottom bar auto-hide timer: Always visible above the Up-Bar"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = settingsAccent
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        UiMotionPreferences.AUTO_HIDE_OPTIONS_SECONDS.forEach { seconds ->
                            val selected = bottomBarAutoHideSeconds == seconds
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    haptics.tick()
                                    onChangeBottomBarAutoHideSeconds(seconds)
                                },
                                label = { Text(UiMotionPreferences.formatAutoHideLabel(seconds)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = settingsAccent.copy(alpha = 0.22f),
                                    selectedLabelColor = settingsAccent
                                ),
                                modifier = Modifier.testTag("bottom_bar_timeout_${seconds}s")
                            )
                        }
                    }
                }
            }
        }

        // Preset 3D Glassmorphism & Metallic Active Schedule Card Themes
        item {
            ActiveCardThemeSettingsCard(
                selectedPreset = currentActiveCardTheme,
                accentColor = settingsAccent,
                darkTheme = darkTheme,
                onSelectPreset = onSelectActiveCardTheme
            )
        }

        // Alert & Hardware Volume Button Controls
        item {
            QuickStopAndAlertControlsCard(
                accentColor = settingsAccent,
                hardwareButtonDismissEnabled = hardwareButtonDismissEnabled,
                persistentScreenAlertEnabled = persistentScreenAlertEnabled,
                canUseFullScreenIntent = canUseFullScreenIntent,
                onToggleHardwareButtonDismiss = onToggleHardwareButtonDismiss,
                onTogglePersistentScreenAlert = onTogglePersistentScreenAlert,
                onOpenFullScreenIntentSettings = onOpenFullScreenIntentSettings
            )
        }

        // Home Screen Widget Preview & 1-Tap Pin
        item {
            HomeWidgetSettingsCard(
                accentColor = settingsAccent,
                onRefreshWidget = onRefreshHomeWidget,
                onPinWidgetFeedback = onHomeWidgetNotice
            )
        }

        // Custom Auto Alarm & Stretch Break Notification Tones
        item {
            AlertToneSettingsCard(
                accentColor = settingsAccent,
                initiallyExpanded = true
            )
        }

        // Custom Audio Synthesizer & Haptic Vibration Pattern Studio
        item {
            AudioSynthStudioCard(
                accentColor = settingsAccent,
                initiallyExpanded = false
            )
        }

        // Posture & Evening Study Health Limits Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .threeDDepthCard(accentColor = settingsAccent, cornerRadius = 20.dp, elevation = 8.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ThreeDOrbIconBadge(
                            icon = androidx.compose.material.icons.Icons.Filled.HealthAndSafety,
                            tint = settingsAccent,
                            contentDescription = null,
                            size = 40.dp,
                            iconSize = 20.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Evening Study Posture & Health Limits", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "Restrict continuous sitting & enforce ergonomic stretch breaks",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // Max Continuous Study Slider
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Max Continuous Study Block",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "${maxStudyMinutes}m",
                                fontFamily = com.example.ui.theme.JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = settingsAccent
                            )
                        }
                        androidx.compose.material3.Slider(
                            value = maxStudyMinutes.toFloat(),
                            onValueChange = { onChangeMaxStudyMinutes(it.roundToInt()) },
                            valueRange = 15f..60f,
                            steps = 8,
                            colors = androidx.compose.material3.SliderDefaults.colors(
                                thumbColor = settingsAccent,
                                activeTrackColor = settingsAccent,
                                inactiveTrackColor = settingsAccent.copy(alpha = 0.24f)
                            ),
                            modifier = Modifier.testTag("health_limit_max_study_slider")
                        )
                    }

                    // Mandatory Ergonomic Stretch Break Slider
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Mandatory Ergonomic Stretch Break",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "${stretchBreakMinutes}m",
                                fontFamily = com.example.ui.theme.JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = settingsAccent
                            )
                        }
                        androidx.compose.material3.Slider(
                            value = stretchBreakMinutes.toFloat(),
                            onValueChange = { onChangeStretchBreakMinutes(it.roundToInt()) },
                            valueRange = 3f..15f,
                            steps = 4,
                            colors = androidx.compose.material3.SliderDefaults.colors(
                                thumbColor = settingsAccent,
                                activeTrackColor = settingsAccent,
                                inactiveTrackColor = settingsAccent.copy(alpha = 0.24f)
                            ),
                            modifier = Modifier.testTag("health_limit_stretch_break_slider")
                        )
                    }

                    // Daily Sitting Healthy Limit Slider
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Daily Sitting Healthy Cap",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "${dailySittingLimitMinutes / 60}h ${dailySittingLimitMinutes % 60}m (${dailySittingLimitMinutes}m)",
                                fontFamily = com.example.ui.theme.JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = settingsAccent
                            )
                        }
                        androidx.compose.material3.Slider(
                            value = dailySittingLimitMinutes.toFloat(),
                            onValueChange = {
                                val snapped = ((it.roundToInt() + 7) / 15) * 15
                                onChangeDailySittingLimitMinutes(snapped)
                            },
                            valueRange = 60f..480f,
                            steps = 27,
                            colors = androidx.compose.material3.SliderDefaults.colors(
                                thumbColor = settingsAccent,
                                activeTrackColor = settingsAccent,
                                inactiveTrackColor = settingsAccent.copy(alpha = 0.24f)
                            ),
                            modifier = Modifier.testTag("health_limit_daily_sitting_slider")
                        )
                    }
                }
            }
        }

        // Appearance Mode & Global Undo Time Travel + AI Palette/Typography Studio
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .threeDDepthCard(accentColor = settingsAccent, cornerRadius = 20.dp, elevation = 8.dp)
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

        // Global Undo Anything or Everything Card
        item {
            val undoAccent = sectionColors.tags
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .threeDDepthCard(accentColor = undoAccent, cornerRadius = 20.dp, elevation = 10.dp)
                    .border(1.dp, undoAccent.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    ) {
                        ThreeDOrbIconBadge(
                            icon = Icons.AutoMirrored.Filled.Undo,
                            tint = undoAccent,
                            contentDescription = null,
                            size = 40.dp,
                            iconSize = 20.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Undo Anything & Everything",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Selectively undo any past change or roll back all ($undoCount ready)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Button(
                        onClick = {
                            haptics.tick()
                            onOpenGlobalUndo()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = undoAccent),
                        modifier = Modifier.testTag("settings_open_global_undo_button")
                    ) {
                        Text(
                            text = if (undoCount > 0) "Undo ($undoCount)" else "Timeline",
                            color = NamedColorPalette.onColorFor(undoAccent)
                        )
                    }
                }
            }
        }

        // AI App Customizer & Typography Themes Card
        item {
            val aiThemeAccent = sectionColors.ai
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .threeDDepthCard(
                        accentColor = aiThemeAccent,
                        cornerRadius = 20.dp,
                        elevation = 10.dp,
                        specularSweep = true
                    )
                    .border(1.dp, aiThemeAccent.copy(alpha = 0.42f), RoundedCornerShape(20.dp))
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        ) {
                            ThreeDOrbIconBadge(
                                icon = Icons.Filled.FontDownload,
                                tint = aiThemeAccent,
                                contentDescription = null,
                                size = 40.dp,
                                iconSize = 20.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "AI Palette & Typography Studio",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Current typography: ${currentTypographyTheme.displayName} (${currentTypographyTheme.pairingLabel})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AppTypographyTheme.entries.forEach { themeOption ->
                            val selected = currentTypographyTheme == themeOption
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    haptics.tick()
                                    onSelectTypographyTheme(themeOption)
                                },
                                label = { Text(themeOption.displayName) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = aiThemeAccent.copy(alpha = 0.22f),
                                    selectedLabelColor = aiThemeAccent
                                ),
                                modifier = Modifier.testTag("typography_chip_${themeOption.id}")
                            )
                        }
                    }

                    Button(
                        onClick = {
                            haptics.tick()
                            onOpenAiThemeDialog()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = aiThemeAccent),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_ai_theme_dialog_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = NamedColorPalette.onColorFor(aiThemeAccent),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Generate Custom Palette & Fonts with AI",
                            color = NamedColorPalette.onColorFor(aiThemeAccent),
                            fontWeight = FontWeight.SemiBold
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
            .threeDDepthCard(accentColor = preview.color, cornerRadius = 18.dp, elevation = 8.dp)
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
