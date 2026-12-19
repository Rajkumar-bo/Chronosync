package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.alarm.AlarmScheduler
import com.example.alarm.NotificationPermissionHelper
import com.example.analytics.AnalyticsHistoryStore
import com.example.analytics.DailyAnalyticsRecord
import com.example.data.AiCustomizerService
import com.example.data.AiProviderStore
import com.example.data.BuiltInTags
import com.example.data.ChronoRepository
import com.example.data.GuestModeCache
import com.example.data.LocalChronoRepository
import com.example.data.UiState
import com.example.data.todayDateKey
import com.example.export.ChronoExporter
import com.example.export.ChronoImporter
import com.example.export.ExportFormat
import com.example.export.ExportOptions
import com.example.export.ExportSnapshot
import com.example.export.ImportedScheduleBundle
import com.example.firebase.GoogleSignInClient
import com.example.firebase.onGoogleSignInClicked
import com.example.firebase.safeFirebaseAuth
import com.example.firebase.signOutFromGoogle
import com.example.ui.theme.ActiveCardThemePreset
import com.example.ui.theme.ChronoSyncTheme
import com.example.ui.theme.NamedColorPalette
import com.example.ui.theme.SectionColorScheme
import com.example.ui.theme.ThemePreferenceCache
import com.example.updater.AutoSyncAndUpdatePreferences
import com.example.updater.DevUpdater
import com.example.updater.GitHubUpdateCheckResult
import com.example.viewmodel.ChronoViewModel
import com.example.viewmodel.ScheduledMultiTimerPlanner
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private enum class MainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTagName: String
) {
    SCHEDULES("Schedules", Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth, "nav_schedules"),
    CLOCK("Clock", Icons.Filled.Alarm, Icons.Outlined.Alarm, "nav_clock"),
    ANALYTICS("Analytics", Icons.Filled.BarChart, Icons.Outlined.BarChart, "nav_analytics"),
    AI("AI Studio", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_ai"),
    SETTINGS("Settings", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
}

@Composable
fun ChronoSyncRootApp(
    signInClient: GoogleSignInClient? = null,
    requestedTab: String? = null,
    onConsumeRequestedTab: () -> Unit = {}
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    var cachedDarkTheme by remember {
        mutableStateOf(ThemePreferenceCache.loadDarkTheme(context, fallback = systemDark))
    }
    val firebaseAuth = remember(context) { safeFirebaseAuth(context) }
    var currentUser by remember { mutableStateOf(firebaseAuth?.currentUser) }
    var isGuestMode by remember { mutableStateOf(GuestModeCache.isGuestModeEnabled(context)) }

    DisposableEffect(firebaseAuth) {
        if (firebaseAuth == null) {
            onDispose { }
        } else {
            val listener = FirebaseAuth.AuthStateListener { auth ->
                currentUser = auth.currentUser
                if (auth.currentUser != null && isGuestMode) {
                    GuestModeCache.setGuestMode(context, false)
                    isGuestMode = false
                }
            }
            firebaseAuth.addAuthStateListener(listener)
            onDispose { firebaseAuth.removeAuthStateListener(listener) }
        }
    }

    val user = currentUser
    when {
        user != null -> {
            // Key composition & ViewModel by uid so switching accounts tears down listeners cleanly
            key("cloud_${user.uid}") {
                AuthenticatedChronoWorkspace(
                    signInClient = signInClient,
                    sessionKey = "cloud_${user.uid}",
                    currentUserId = user.uid,
                    isGuestMode = false,
                    userDisplayName = user.displayName.orEmpty(),
                    userEmail = user.email.orEmpty(),
                    initialDarkTheme = cachedDarkTheme,
                    onPersistLocalTheme = { dark ->
                        cachedDarkTheme = dark
                        ThemePreferenceCache.saveDarkTheme(context, dark)
                    },
                    onExitGuestMode = {},
                    onCloudSignInSuccess = { currentUser = safeFirebaseAuth(context)?.currentUser },
                    requestedTab = requestedTab,
                    onConsumeRequestedTab = onConsumeRequestedTab
                )
            }
        }

        isGuestMode -> {
            key("local_guest") {
                AuthenticatedChronoWorkspace(
                    signInClient = signInClient,
                    sessionKey = "local_guest",
                    currentUserId = "local_guest",
                    isGuestMode = true,
                    userDisplayName = "Local User",
                    userEmail = "Local Device Storage (No Gmail)",
                    initialDarkTheme = cachedDarkTheme,
                    onPersistLocalTheme = { dark ->
                        cachedDarkTheme = dark
                        ThemePreferenceCache.saveDarkTheme(context, dark)
                    },
                    onExitGuestMode = {
                        GuestModeCache.setGuestMode(context, false)
                        isGuestMode = false
                    },
                    onCloudSignInSuccess = {
                        GuestModeCache.setGuestMode(context, false)
                        isGuestMode = false
                        currentUser = safeFirebaseAuth(context)?.currentUser
                    },
                    requestedTab = requestedTab,
                    onConsumeRequestedTab = onConsumeRequestedTab
                )
            }
        }

        else -> {
            ChronoSyncTheme(darkTheme = cachedDarkTheme) {
                AuthScreen(
                    signInClient = signInClient,
                    darkTheme = cachedDarkTheme,
                    onToggleTheme = { dark ->
                        cachedDarkTheme = dark
                        ThemePreferenceCache.saveDarkTheme(context, dark)
                    },
                    onAuthSuccess = {
                        GuestModeCache.setGuestMode(context, false)
                        isGuestMode = false
                        currentUser = safeFirebaseAuth(context)?.currentUser
                    },
                    onContinueWithoutGoogle = {
                        GuestModeCache.setGuestMode(context, true)
                        isGuestMode = true
                    }
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedChronoWorkspace(
    signInClient: GoogleSignInClient? = null,
    sessionKey: String,
    currentUserId: String,
    isGuestMode: Boolean,
    userDisplayName: String,
    userEmail: String,
    initialDarkTheme: Boolean,
    onPersistLocalTheme: (Boolean) -> Unit,
    onExitGuestMode: () -> Unit,
    onCloudSignInSuccess: () -> Unit,
    requestedTab: String? = null,
    onConsumeRequestedTab: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fallbackCredentialManager = remember(context) { CredentialManager.create(context) }
    var isSigningInFromSettings by remember { mutableStateOf(false) }

    val viewModel: ChronoViewModel = viewModel(
        key = sessionKey,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val dataSource = if (isGuestMode) {
                    LocalChronoRepository(app.applicationContext)
                } else {
                    val databaseId = app.getString(R.string.firestore_database_id)
                    ChronoRepository(FirebaseFirestore.getInstance(databaseId))
                }
                val aiProviderStore = AiProviderStore(app.applicationContext)
                ChronoViewModel(
                    repository = dataSource,
                    aiService = AiCustomizerService(aiProviderStore),
                    aiProviderStore = aiProviderStore,
                    alarmScheduler = AlarmScheduler(app.applicationContext),
                    currentUserId = currentUserId,
                    isCloudMode = !isGuestMode
                )
            }
        }
    )

    val schedulesState by viewModel.schedulesState.collectAsStateWithLifecycle()
    val customTagsState by viewModel.customTagsState.collectAsStateWithLifecycle()
    val alarmsState by viewModel.alarmsState.collectAsStateWithLifecycle()
    val timersState by viewModel.timersState.collectAsStateWithLifecycle()
    val preferences by viewModel.preferencesState.collectAsStateWithLifecycle()
    val aiSessionsState by viewModel.aiSessionsState.collectAsStateWithLifecycle()
    val activeSessionId by viewModel.activeSessionId.collectAsStateWithLifecycle()
    val activeMessages by viewModel.activeMessagesState.collectAsStateWithLifecycle()
    val aiLoading by viewModel.aiLoading.collectAsStateWithLifecycle()
    val aiError by viewModel.aiError.collectAsStateWithLifecycle()
    val canRetryAiPrompt by viewModel.canRetryAiPrompt.collectAsStateWithLifecycle()
    val aiProviderConfig by viewModel.aiProviderConfig.collectAsStateWithLifecycle()
    val aiConnectionTestStatus by viewModel.aiConnectionTestStatus.collectAsStateWithLifecycle()
    val isTestingAiConnection by viewModel.isTestingAiConnection.collectAsStateWithLifecycle()
    val pendingFocusTagId by viewModel.pendingFocusTagId.collectAsStateWithLifecycle()
    val tagSuggestionState by viewModel.tagSuggestionState.collectAsStateWithLifecycle()
    val activeTimers by viewModel.activeTimers.collectAsStateWithLifecycle()
    val autoStartTagId by viewModel.autoStartTagId.collectAsStateWithLifecycle()
    val isolateOtherTags by viewModel.isolateOtherTags.collectAsStateWithLifecycle()
    val autoStartMinStartSeconds by viewModel.autoStartMinStartSeconds.collectAsStateWithLifecycle()
    val selectedTimerTagId by viewModel.selectedTimerTagId.collectAsStateWithLifecycle()
    val clockSecondsOfDay by viewModel.clockSecondsOfDay.collectAsStateWithLifecycle()
    val ringingAlert by viewModel.ringingAlert.collectAsStateWithLifecycle()
    val hardwareButtonDismissEnabled by viewModel.hardwareButtonDismissEnabled.collectAsStateWithLifecycle()
    val persistentScreenAlertEnabled by viewModel.persistentScreenAlertEnabled.collectAsStateWithLifecycle()
    val timerCompletionCelebration by viewModel.timerCompletionCelebration.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val lastSyncStatus by viewModel.lastSyncStatus.collectAsStateWithLifecycle()
    val isAutoSyncing by viewModel.isAutoSyncing.collectAsStateWithLifecycle()
    val cloudSyncIntervalMinutes by viewModel.cloudSyncIntervalMinutes.collectAsStateWithLifecycle()
    val conflictResolutionState by viewModel.conflictResolutionState.collectAsStateWithLifecycle()
    val pomodoroState by viewModel.pomodoroState.collectAsStateWithLifecycle()
    val scheduleChangeHistory by viewModel.scheduleChangeHistory.collectAsStateWithLifecycle()
    val typographyTheme by viewModel.typographyThemeState.collectAsStateWithLifecycle()
    val globalUndoStack by viewModel.globalUndoStack.collectAsStateWithLifecycle()
    val globalRedoStack by viewModel.globalRedoStack.collectAsStateWithLifecycle()

    // Initialize saved Google Cloud Auto-Sync check interval & honor pending Guest -> Google auto-sync request
    LaunchedEffect(context, isGuestMode) {
        val savedInterval = AutoSyncAndUpdatePreferences.loadCloudSyncIntervalMinutes(context)
        viewModel.setCloudSyncIntervalMinutes(savedInterval)
        if (!isGuestMode && AutoSyncAndUpdatePreferences.consumePendingEnableSyncAfterSignIn(context)) {
            viewModel.updateAutomationSettings(autoSyncEnabled = true)
        }
    }

    // Automatic GitHub Workflow App Update Checker state
    val (localVersionCode, localVersionName) = remember(context) {
        DevUpdater.getInstalledVersionInfo(context)
    }
    var githubAutoUpdateEnabled by remember {
        mutableStateOf(AutoSyncAndUpdatePreferences.loadGitHubAutoCheckEnabled(context))
    }
    var githubCheckIntervalMinutes by remember {
        mutableIntStateOf(AutoSyncAndUpdatePreferences.loadGitHubCheckIntervalMinutes(context))
    }
    var dismissedUpdateVersionCode by remember {
        mutableIntStateOf(AutoSyncAndUpdatePreferences.loadDismissedUpdateVersionCode(context))
    }
    var isCheckingGitHubUpdate by remember { mutableStateOf(false) }
    var isInstallingGitHubUpdate by remember { mutableStateOf(false) }
    var githubUpdateResult by remember { mutableStateOf<GitHubUpdateCheckResult?>(null) }
    var githubUpdateStatusMessage by remember {
        mutableStateOf(
            if (githubAutoUpdateEnabled) "Auto-checks GitHub workflow for new builds"
            else "Auto-check paused — tap Check Now to inspect GitHub workflow"
        )
    }

    fun runGitHubWorkflowUpdateCheck(manual: Boolean) {
        if (isCheckingGitHubUpdate || isInstallingGitHubUpdate) return
        scope.launch {
            isCheckingGitHubUpdate = true
            if (manual) {
                githubUpdateStatusMessage = "Checking GitHub workflow (${DevUpdater.REPO_SLUG})..."
            }
            try {
                val result = DevUpdater.checkForWorkflowUpdate(
                    localVersionCode = localVersionCode,
                    localVersionName = localVersionName
                )
                githubUpdateResult = result
                githubUpdateStatusMessage = result.statusMessage
                AutoSyncAndUpdatePreferences.saveGitHubLastCheckedAt(context, result.checkedAtMillis)
                if (manual) {
                    viewModel.showNotice(result.statusMessage)
                }
            } catch (_: Exception) {
                if (manual) {
                    githubUpdateStatusMessage = "GitHub workflow check failed — check internet connection"
                    viewModel.showNotice("Could not reach GitHub workflow right now")
                }
            } finally {
                isCheckingGitHubUpdate = false
            }
        }
    }

    fun installLatestGitHubUpdate() {
        val remote = githubUpdateResult?.remoteBuild ?: return
        if (isInstallingGitHubUpdate) return
        scope.launch {
            isInstallingGitHubUpdate = true
            githubUpdateStatusMessage = "Downloading ${remote.versionName.ifBlank { "v${remote.versionCode}" }}..."
            try {
                val apk = DevUpdater.downloadApk(context, remote.assetName)
                if (apk != null) {
                    githubUpdateStatusMessage = "Attempting install for ${remote.versionName}..."
                    val installedSilently = DevUpdater.trySilentShizukuInstall(context, apk)
                    if (!installedSilently) {
                        githubUpdateStatusMessage = "Opening Android installer for ${remote.versionName}..."
                        DevUpdater.launchSystemInstaller(context, apk)
                    }
                } else {
                    githubUpdateStatusMessage = "APK download failed — tap View Workflow to download manually"
                    viewModel.showNotice("APK download failed — try again or open GitHub Releases")
                }
            } catch (_: Exception) {
                githubUpdateStatusMessage = "Update install failed"
                viewModel.showNotice("Could not launch installer for update")
            } finally {
                isInstallingGitHubUpdate = false
            }
        }
    }

    // Automatic GitHub Workflow background check on app launch & periodic interval while active
    LaunchedEffect(githubAutoUpdateEnabled, githubCheckIntervalMinutes) {
        if (!githubAutoUpdateEnabled) return@LaunchedEffect
        val lastChecked = AutoSyncAndUpdatePreferences.loadGitHubLastCheckedAt(context)
        if (AutoSyncAndUpdatePreferences.shouldAutoCheckNow(
                autoCheckEnabled = true,
                lastCheckedAtMillis = lastChecked,
                intervalMinutes = githubCheckIntervalMinutes,
                nowMillis = System.currentTimeMillis()
            )
        ) {
            runGitHubWorkflowUpdateCheck(manual = false)
        }
        val intervalMs = AutoSyncAndUpdatePreferences.normalizeGitHubInterval(githubCheckIntervalMinutes) * 60_000L
        while (true) {
            delay(intervalMs)
            runGitHubWorkflowUpdateCheck(manual = false)
        }
    }

    var currentTab by rememberSaveable { mutableStateOf(MainTab.SCHEDULES) }
    val initialActiveTagId = remember(autoStartTagId, activeTimers, pomodoroState.linkedTagId) {
        autoStartTagId?.takeIf { it.isNotBlank() }
            ?: activeTimers.firstOrNull { !it.finished && it.running && it.tagId.isNotBlank() }?.tagId
            ?: pomodoroState.linkedTagId?.takeIf { pomodoroState.running && it.isNotBlank() }
            ?: BuiltInTags.COLLEGE
    }
    var selectedTagId by rememberSaveable { mutableStateOf(initialActiveTagId) }
    var hasResolvedInitialActiveSection by rememberSaveable { mutableStateOf(false) }
    var clockSubTab by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(
        schedulesState,
        customTagsState,
        autoStartTagId,
        activeTimers,
        pomodoroState.linkedTagId,
        pomodoroState.running,
        hasResolvedInitialActiveSection
    ) {
        if (hasResolvedInitialActiveSection) return@LaunchedEffect
        val schedules = (schedulesState as? UiState.Success)?.data ?: return@LaunchedEffect
        val customTags = (customTagsState as? UiState.Success)?.data ?: return@LaunchedEffect
        val runningCandidate = autoStartTagId?.takeIf { it.isNotBlank() }
            ?: activeTimers.firstOrNull { !it.finished && it.running && it.tagId.isNotBlank() }?.tagId
            ?: pomodoroState.linkedTagId?.takeIf { pomodoroState.running && it.isNotBlank() }
        val resolvedTag = when {
            runningCandidate != null ->
                ScheduledMultiTimerPlanner.canonicalTagId(runningCandidate, customTags) ?: selectedTagId
            schedules.any { it.enabled && ScheduledMultiTimerPlanner.matchesTag(selectedTagId, it.tagId, customTags) } ->
                selectedTagId
            else -> {
                val fallbackTag = schedules.firstOrNull { it.enabled }?.tagId
                    ?: schedules.firstOrNull()?.tagId
                if (!fallbackTag.isNullOrBlank()) {
                    ScheduledMultiTimerPlanner.canonicalTagId(fallbackTag, customTags) ?: selectedTagId
                } else {
                    selectedTagId
                }
            }
        }
        if (resolvedTag.isNotBlank()) {
            selectedTagId = resolvedTag
        }
        hasResolvedInitialActiveSection = true
    }

    LaunchedEffect(requestedTab) {
        when (requestedTab) {
            com.example.widget.ChronoWidgetSnapshot.TAB_CLOCK -> {
                currentTab = MainTab.CLOCK
                clockSubTab = 1
                onConsumeRequestedTab()
            }
            com.example.widget.ChronoWidgetSnapshot.TAB_SCHEDULES -> {
                currentTab = MainTab.SCHEDULES
                onConsumeRequestedTab()
            }
        }
    }
    var bottomBarAutoHideSeconds by remember {
        mutableIntStateOf(UiMotionPreferences.loadAutoHideSeconds(context))
    }
    var threeDAnimationsEnabled by remember {
        mutableStateOf(UiMotionPreferences.loadThreeDEnabled(context))
    }
    var activeCardTheme by remember {
        mutableStateOf(ThemePreferenceCache.loadActiveCardTheme(context))
    }
    var healthMaxStudyMinutes by remember {
        mutableIntStateOf(HealthLimitPreferences.loadMaxStudyMinutes(context))
    }
    var healthStretchBreakMinutes by remember {
        mutableIntStateOf(HealthLimitPreferences.loadStretchBreakMinutes(context))
    }
    var healthDailySittingLimitMinutes by remember {
        mutableIntStateOf(HealthLimitPreferences.loadDailySittingLimitMinutes(context))
    }
    // Navigation bar sits directly ABOVE the bottom Up-Bar; starts tucked down cleanly and pops up when clicked
    var bottomBarVisible by remember { mutableStateOf(bottomBarAutoHideSeconds <= 0) }
    var dockRevealToken by remember { mutableIntStateOf(0) }
    val haptics = rememberChronoHaptics()

    // Daily local analytics history synced automatically whenever schedules change
    var analyticsHistory by remember(currentUserId) {
        mutableStateOf<Map<String, DailyAnalyticsRecord>>(
            AnalyticsHistoryStore.load(context, currentUserId)
        )
    }
    LaunchedEffect(schedulesState, currentUserId) {
        val currentSchedules = (schedulesState as? UiState.Success)?.data ?: return@LaunchedEffect
        analyticsHistory = AnalyticsHistoryStore.recordSnapshot(
            context = context,
            userId = currentUserId,
            dateKey = todayDateKey(),
            schedules = currentSchedules
        )
    }

    val revealBottomDock: () -> Unit = {
        bottomBarVisible = true
        dockRevealToken++
    }

    val toggleBottomUpBar: () -> Unit = {
        haptics.tick()
        if (bottomBarVisible) {
            bottomBarVisible = false
        } else {
            bottomBarVisible = true
            dockRevealToken++
        }
    }

    LaunchedEffect(bottomBarVisible, dockRevealToken, bottomBarAutoHideSeconds) {
        if (bottomBarVisible && bottomBarAutoHideSeconds > 0) {
            delay(bottomBarAutoHideSeconds * 1000L)
            bottomBarVisible = false
        }
    }

    val bottomBarNestedScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // Smoothly fold the expanded nav bar back into the bottom section while scrolling down
                if (available.y < -12f && bottomBarVisible && bottomBarAutoHideSeconds > 0) {
                    bottomBarVisible = false
                }
                return Offset.Zero
            }
        }
    }

    // BackHandler for non-root custom state tabs & Macro History section
    BackHandler(enabled = currentTab == MainTab.SCHEDULES && selectedTagId == SCHEDULE_HISTORY_SECTION_ID) {
        selectedTagId = BuiltInTags.COLLEGE
    }
    BackHandler(enabled = currentTab != MainTab.SCHEDULES) {
        currentTab = MainTab.SCHEDULES
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var notificationsGranted by remember {
        mutableStateOf(NotificationPermissionHelper.isNotificationPermissionGranted(context))
    }
    var canScheduleExactAlarms by remember {
        mutableStateOf(viewModel.canScheduleExactAlarms())
    }
    var canUseFullScreenIntent by remember {
        mutableStateOf(viewModel.canUseFullScreenIntent())
    }
    var notificationsPermanentlyDenied by rememberSaveable { mutableStateOf(false) }
    var showNotificationRationaleDialog by remember { mutableStateOf(false) }
    var pendingNotificationAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingPreviewEarlyAlert by remember { mutableStateOf(false) }
    var hasAutoPromptedNotifications by rememberSaveable { mutableStateOf(false) }

    // Re-check permissions, run Google Cloud Auto-Sync check, and check GitHub workflow updates on resume
    DisposableEffect(lifecycleOwner, context, githubAutoUpdateEnabled, githubCheckIntervalMinutes) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val nowGranted = NotificationPermissionHelper.isNotificationPermissionGranted(context)
                val wasGranted = notificationsGranted
                notificationsGranted = nowGranted
                canScheduleExactAlarms = viewModel.canScheduleExactAlarms()
                canUseFullScreenIntent = viewModel.canUseFullScreenIntent()
                if (nowGranted) {
                    notificationsPermanentlyDenied = false
                    if (!wasGranted) {
                        viewModel.refreshStatusNotifications()
                    }
                }
                // Continuous Google Cloud Auto-Sync check whenever returning to app
                viewModel.checkCloudSyncOnAppActive()

                // Automatic GitHub Workflow check whenever interval has elapsed
                if (AutoSyncAndUpdatePreferences.shouldAutoCheckNow(
                        autoCheckEnabled = githubAutoUpdateEnabled,
                        lastCheckedAtMillis = AutoSyncAndUpdatePreferences.loadGitHubLastCheckedAt(context),
                        intervalMinutes = githubCheckIntervalMinutes,
                        nowMillis = System.currentTimeMillis()
                    )
                ) {
                    runGitHubWorkflowUpdateCheck(manual = false)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            val effectiveGranted = granted && NotificationPermissionHelper.isNotificationPermissionGranted(context)
            notificationsGranted = effectiveGranted
            if (effectiveGranted) {
                notificationsPermanentlyDenied = false
                viewModel.refreshStatusNotifications()
                viewModel.showNotice("Notifications enabled — timers can now ring and vibrate reliably")
            } else {
                val permanentlyBlocked = NotificationPermissionHelper.requiresRuntimePermission() &&
                    !NotificationPermissionHelper.shouldShowRationale(context)
                notificationsPermanentlyDenied = permanentlyBlocked
                viewModel.showNotice(
                    if (permanentlyBlocked) {
                        "Notifications are blocked — tap Open Settings to allow timer ringing alerts"
                    } else {
                        "Allow notifications so timers can ring, vibrate, and show Stop Ringing controls"
                    }
                )
            }

            if (effectiveGranted && pendingPreviewEarlyAlert) {
                pendingPreviewEarlyAlert = false
                viewModel.testGentleEarlyAlert()
            } else if (!effectiveGranted && pendingPreviewEarlyAlert) {
                pendingPreviewEarlyAlert = false
                viewModel.showNotice("Enable notification permission to receive early alerts")
            }

            val deferred = pendingNotificationAction
            pendingNotificationAction = null
            deferred?.invoke()
        }
    )

    fun requestNotificationsForTimers(
        showRationaleIfNeeded: Boolean = true,
        afterDecision: (() -> Unit)? = null
    ) {
        val currentlyGranted = NotificationPermissionHelper.isNotificationPermissionGranted(context)
        notificationsGranted = currentlyGranted
        if (currentlyGranted) {
            afterDecision?.invoke()
            return
        }
        if (!NotificationPermissionHelper.requiresRuntimePermission()) {
            // Below Android 13, notifications can only be off if the user disabled them in system Settings
            NotificationPermissionHelper.openAppNotificationSettings(context)
            viewModel.showNotice("Enable notifications in Settings so timers can ring reliably")
            afterDecision?.invoke()
            return
        }

        val runtimeGranted = NotificationPermissionHelper.isRuntimePermissionGranted(context)
        if (runtimeGranted || notificationsPermanentlyDenied) {
            // Either runtime permission is granted but master system toggle is off, or permanently denied
            NotificationPermissionHelper.openAppNotificationSettings(context)
            viewModel.showNotice("Enable notifications in Settings so timers can ring reliably")
            afterDecision?.invoke()
            return
        }

        if (showRationaleIfNeeded && NotificationPermissionHelper.shouldShowRationale(context)) {
            pendingNotificationAction = afterDecision
            showNotificationRationaleDialog = true
        } else {
            pendingNotificationAction = afterDecision
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Proactively request POST_NOTIFICATIONS on Android 13+ when entering the app or Clock tab
    LaunchedEffect(hasAutoPromptedNotifications, notificationsGranted) {
        if (!notificationsGranted &&
            !hasAutoPromptedNotifications &&
            NotificationPermissionHelper.requiresRuntimePermission()
        ) {
            hasAutoPromptedNotifications = true
            if (NotificationPermissionHelper.shouldShowRationale(context)) {
                showNotificationRationaleDialog = true
            } else {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    // Export snapshot & Storage Access Framework / Share launchers
    val exportSnapshot = remember(
        userDisplayName,
        userEmail,
        schedulesState,
        customTagsState,
        alarmsState,
        timersState,
        aiSessionsState
    ) {
        ExportSnapshot(
            userDisplayName = userDisplayName,
            userEmail = userEmail,
            schedules = (schedulesState as? UiState.Success)?.data.orEmpty(),
            customTags = (customTagsState as? UiState.Success)?.data.orEmpty(),
            alarms = (alarmsState as? UiState.Success)?.data.orEmpty(),
            timers = (timersState as? UiState.Success)?.data.orEmpty(),
            aiSessions = (aiSessionsState as? UiState.Success)?.data.orEmpty()
        )
    }

    var showExportDialog by remember { mutableStateOf(false) }
    var showAiProviderSheet by remember { mutableStateOf(false) }
    var showAiThemeDialog by remember { mutableStateOf(false) }
    var showGlobalUndoSheet by remember { mutableStateOf(false) }
    var navigateToSchedulesOnNextFocus by remember { mutableStateOf(false) }

    LaunchedEffect(pendingFocusTagId) {
        val targetTag = pendingFocusTagId
        if (!targetTag.isNullOrBlank()) {
            selectedTagId = targetTag
            hasResolvedInitialActiveSection = true
            if (navigateToSchedulesOnNextFocus) {
                currentTab = MainTab.SCHEDULES
                navigateToSchedulesOnNextFocus = false
            }
            viewModel.consumePendingFocusTagId()
        }
    }
    var exportDialogTagId by remember { mutableStateOf<String?>(null) }
    var exportDialogTagName by remember { mutableStateOf<String?>(null) }
    var pendingExportOptions by remember { mutableStateOf(ExportOptions()) }
    var isExporting by remember { mutableStateOf(false) }
    var pendingImportBundle by remember { mutableStateOf<ImportedScheduleBundle?>(null) }

    val createJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ExportFormat.JSON.mimeType),
        onResult = { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                isExporting = true
                ChronoExporter.exportToUri(
                    context = context,
                    uri = uri,
                    format = ExportFormat.JSON,
                    snapshot = exportSnapshot,
                    options = pendingExportOptions
                ).onSuccess { count ->
                    viewModel.showNotice("Saved JSON backup with $count record(s)")
                    showExportDialog = false
                }.onFailure { err ->
                    viewModel.showNotice(err.localizedMessage ?: "Failed to export JSON file")
                }
                isExporting = false
            }
        }
    )

    val createCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ExportFormat.CSV.mimeType),
        onResult = { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                isExporting = true
                ChronoExporter.exportToUri(
                    context = context,
                    uri = uri,
                    format = ExportFormat.CSV,
                    snapshot = exportSnapshot,
                    options = pendingExportOptions
                ).onSuccess { count ->
                    viewModel.showNotice("Saved CSV export with $count record(s)")
                    showExportDialog = false
                }.onFailure { err ->
                    viewModel.showNotice(err.localizedMessage ?: "Failed to export CSV file")
                }
                isExporting = false
            }
        }
    )

    val createPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ExportFormat.PDF.mimeType),
        onResult = { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                isExporting = true
                ChronoExporter.exportToUri(
                    context = context,
                    uri = uri,
                    format = ExportFormat.PDF,
                    snapshot = exportSnapshot,
                    options = pendingExportOptions
                ).onSuccess { count ->
                    viewModel.showNotice("Saved PDF report with $count record(s)")
                    showExportDialog = false
                }.onFailure { err ->
                    viewModel.showNotice(err.localizedMessage ?: "Failed to export PDF file")
                }
                isExporting = false
            }
        }
    )

    val openImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                isExporting = true
                ChronoImporter.importFromUri(context, uri)
                    .onSuccess { bundle ->
                        showExportDialog = false
                        pendingImportBundle = bundle
                    }
                    .onFailure { err ->
                        viewModel.showNotice(err.localizedMessage ?: "Could not import selected file")
                    }
                isExporting = false
            }
        }
    )

    fun launchImportPicker() {
        openImportLauncher.launch(
            arrayOf(
                "application/json",
                "text/csv",
                "text/comma-separated-values",
                "text/plain",
                "*/*"
            )
        )
    }

    fun launchSaveExport(format: ExportFormat, options: ExportOptions) {
        pendingExportOptions = options
        val fileName = ChronoExporter.buildSuggestedFileName(format, options.scopeLabel)
        when (format) {
            ExportFormat.JSON -> createJsonLauncher.launch(fileName)
            ExportFormat.CSV -> createCsvLauncher.launch(fileName)
            ExportFormat.PDF -> createPdfLauncher.launch(fileName)
        }
    }

    fun launchShareExport(format: ExportFormat, options: ExportOptions) {
        scope.launch {
            isExporting = true
            ChronoExporter.createShareFile(
                context = context,
                format = format,
                snapshot = exportSnapshot,
                options = options
            ).onSuccess { (shareUri, count) ->
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = format.mimeType
                    putExtra(Intent.EXTRA_STREAM, shareUri)
                    putExtra(Intent.EXTRA_SUBJECT, "ChronoSync ${format.label} Export (${options.scopeLabel})")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                try {
                    context.startActivity(Intent.createChooser(shareIntent, "Share ${format.label} Export"))
                    viewModel.showNotice("Prepared ${format.label} export ($count record(s))")
                    showExportDialog = false
                } catch (e: Exception) {
                    viewModel.showNotice("No app available to share ${format.label} files")
                }
            }.onFailure { err ->
                viewModel.showNotice(err.localizedMessage ?: "Failed to generate ${format.label} share file")
            }
            isExporting = false
        }
    }

    // Resolve every section's custom named color dynamically
    val sectionColorScheme = remember(preferences) {
        SectionColorScheme(
            college = NamedColorPalette.resolve(preferences.collegeColorName).color,
            vacation = NamedColorPalette.resolve(preferences.vacationColorName).color,
            addItem = NamedColorPalette.resolve(preferences.addItemColorName).color,
            alarms = NamedColorPalette.resolve(preferences.alarmsColorName).color,
            timers = NamedColorPalette.resolve(preferences.timersColorName).color,
            ai = NamedColorPalette.resolve(preferences.aiColorName).color,
            settings = NamedColorPalette.resolve(preferences.settingsColorName).color,
            tags = NamedColorPalette.resolve(preferences.tagsColorName).color
        )
    }

    val currentAccent = when (currentTab) {
        MainTab.SCHEDULES -> when (selectedTagId) {
            BuiltInTags.COLLEGE -> sectionColorScheme.college
            BuiltInTags.VACATION -> sectionColorScheme.vacation
            SCHEDULE_HISTORY_SECTION_ID -> sectionColorScheme.tags
            else -> sectionColorScheme.tags
        }
        MainTab.CLOCK -> if (clockSubTab == 0) sectionColorScheme.alarms else sectionColorScheme.timers
        MainTab.ANALYTICS -> sectionColorScheme.college
        MainTab.AI -> sectionColorScheme.ai
        MainTab.SETTINGS -> sectionColorScheme.settings
    }

    // Instant local theme state synchronized bidirectionally with Firestore preferences
    var activeDarkTheme by remember { mutableStateOf(initialDarkTheme) }
    LaunchedEffect(preferences.darkTheme, preferences.updatedAt) {
        if (preferences.updatedAt != null || preferences.createdAt != null) {
            activeDarkTheme = preferences.darkTheme
            onPersistLocalTheme(preferences.darkTheme)
        }
    }

    val handleToggleTheme: (Boolean) -> Unit = { dark ->
        activeDarkTheme = dark
        onPersistLocalTheme(dark)
        viewModel.updateAutomationSettings(darkTheme = dark)
    }

    ChronoSyncTheme(
        darkTheme = activeDarkTheme,
        sectionColors = sectionColorScheme,
        activeAccent = currentAccent,
        typographyTheme = typographyTheme,
        activeCardTheme = activeCardTheme
    ) {
        CompositionLocalProvider(LocalThreeDEnabled provides threeDAnimationsEnabled) {
            val particleController = rememberParticleInteractionController()
            val particleSecondaryColor = if (activeCardTheme.isCustomMaterial) {
                activeCardTheme.secondaryColor
            } else {
                sectionColorScheme.timers
            }
            val particleHighlightColor = if (activeCardTheme.isCustomMaterial) {
                activeCardTheme.highlightColor
            } else {
                if (activeDarkTheme) Color(0xFFE0F2FE) else Color.White
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .observeNonConsumingParticleTouch(particleController)
            ) {
                val useNavigationRail = maxWidth >= 600.dp

                // Volumetric 3D Animated Background Stage + Interactive Floating Particle Field
                ThreeDAmbientStage(
                    accentColor = currentAccent,
                    darkTheme = activeDarkTheme,
                    particleController = particleController,
                    secondaryAccentColor = particleSecondaryColor,
                    highlightColor = particleHighlightColor,
                    modifier = Modifier.fillMaxSize()
                )

                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = {
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier.padding(
                                bottom = when {
                                    useNavigationRail -> 8.dp
                                    bottomBarVisible -> 136.dp
                                    else -> 64.dp
                                }
                            )
                        )
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .nestedScroll(bottomBarNestedScroll)
                    ) {
                        if (useNavigationRail) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                                modifier = Modifier
                                    .padding(start = 8.dp, top = 8.dp, bottom = 8.dp)
                                    .threeDDepthCard(
                                        accentColor = currentAccent,
                                        cornerRadius = 22.dp,
                                        elevation = 12.dp,
                                        interactiveTilt = false,
                                        animateEntrance = false
                                    )
                            ) {
                                MainTab.entries.forEach { tab ->
                                    val isSelected = currentTab == tab
                                    val iconScale by animateFloatAsState(
                                        targetValue = if (isSelected) 1.14f else 1f,
                                        animationSpec = ChronoSpringSpecs.NavIconFloat,
                                        label = "rail_icon_scale"
                                    )
                                    NavigationRailItem(
                                        selected = isSelected,
                                        onClick = {
                                            haptics.tick()
                                            currentTab = tab
                                        },
                                        modifier = Modifier.testTag(tab.testTagName),
                                        icon = {
                                            Icon(
                                                imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label,
                                                modifier = Modifier.graphicsLayer {
                                                    scaleX = iconScale
                                                    scaleY = iconScale
                                                }
                                            )
                                        },
                                        label = { Text(tab.label) }
                                    )
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f)) {
                            val runningSessionTagId = autoStartTagId?.takeIf { it.isNotBlank() }
                                ?: activeTimers.firstOrNull { !it.finished && it.running && it.tagId.isNotBlank() }?.tagId
                            val activeRunningScheduleIds = remember(activeTimers) {
                                activeTimers
                                    .filter { !it.finished && it.running && it.scheduleId.isNotBlank() }
                                    .map { it.scheduleId }
                                    .toSet()
                            }
                            AnimatedContent(
                                targetState = currentTab,
                                transitionSpec = {
                                    val forward = targetState.ordinal >= initialState.ordinal
                                    val slideEnter = if (forward) { w: Int -> w / 7 } else { w: Int -> -w / 7 }
                                    val slideExit = if (forward) { w: Int -> -w / 9 } else { w: Int -> w / 9 }
                                    (fadeIn(tween(220)) +
                                        scaleIn(
                                            initialScale = 0.96f,
                                            animationSpec = spring(dampingRatio = 0.80f, stiffness = 360f)
                                        ) +
                                        slideInHorizontally(
                                            animationSpec = spring(dampingRatio = 0.84f, stiffness = 360f),
                                            initialOffsetX = slideEnter
                                        ))
                                        .togetherWith(
                                            fadeOut(tween(170)) +
                                                scaleOut(
                                                    targetScale = 0.97f,
                                                    animationSpec = spring(dampingRatio = 0.88f, stiffness = 420f)
                                                ) +
                                                slideOutHorizontally(
                                                    animationSpec = spring(dampingRatio = 0.88f, stiffness = 420f),
                                                    targetOffsetX = slideExit
                                                )
                                        )
                                        .using(SizeTransform(clip = false))
                                },
                                label = "three_d_tab_stage"
                            ) { activeTab ->
                                when (activeTab) {
                                    MainTab.SCHEDULES -> SchedulesScreen(
                                selectedTagId = selectedTagId,
                                onSelectTag = {
                                    selectedTagId = it
                                    hasResolvedInitialActiveSection = true
                                },
                                schedulesState = schedulesState,
                                customTagsState = customTagsState,
                                runningSessionTagId = runningSessionTagId,
                                activeRunningScheduleIds = activeRunningScheduleIds,
                                onAddSchedule = viewModel::addScheduleItem,
                                onBulkAddSchedules = viewModel::addScheduleItemsBulk,
                                onUpdateSchedule = viewModel::updateScheduleItem,
                                onToggleEnabled = viewModel::toggleScheduleEnabled,
                                onToggleCompletedToday = viewModel::toggleScheduleCompletedToday,
                                onMoveUp = viewModel::moveScheduleUp,
                                onMoveDown = viewModel::moveScheduleDown,
                                onDeleteOne = viewModel::deleteScheduleItem,
                                onDeleteSelected = viewModel::deleteSelectedScheduleItems,
                                onDeleteAllInTag = viewModel::deleteAllSchedulesForTag,
                                onDeleteAllEverywhere = viewModel::deleteAllSchedulesAcrossAllTags,
                                onSetAlarmFromSchedule = viewModel::setAlarmFromSchedule,
                                onSetTimerFromSchedule = { item ->
                                    viewModel.selectTimerTag(item.tagId)
                                    viewModel.setTimerFromSchedule(item)
                                    clockSubTab = 1
                                    currentTab = MainTab.CLOCK
                                },
                                onOpenTagMultiTimer = { tagId ->
                                    viewModel.selectTimerTag(tagId)
                                    clockSubTab = 1
                                    currentTab = MainTab.CLOCK
                                },
                                onCreateCustomTag = viewModel::createCustomTag,
                                onDeleteCustomTag = viewModel::deleteCustomTag,
                                onOpenExport = {
                                    exportDialogTagId = selectedTagId
                                    exportDialogTagName = BuiltInTags.displayName(
                                        selectedTagId,
                                        exportSnapshot.customTags
                                    )
                                    showExportDialog = true
                                },
                                tagSuggestionState = tagSuggestionState,
                                onRequestAiTagSuggestion = viewModel::requestAiTagSuggestion,
                                onClearAiTagSuggestion = viewModel::clearAiTagSuggestion,
                                onCreateSuggestedCustomTag = viewModel::createSuggestedCustomTag,
                                conflictResolutionState = conflictResolutionState,
                                onAnalyzeConflictsWithAi = viewModel::analyzeScheduleConflictsWithAi,
                                onClearConflictResolution = viewModel::clearConflictResolutionState,
                                onApplyConflictOption = viewModel::applyAiConflictResolutionOption,
                                pomodoroState = pomodoroState,
                                onTogglePomodoroStartPause = {
                                    if (!pomodoroState.running &&
                                        !notificationsGranted &&
                                        NotificationPermissionHelper.requiresRuntimePermission() &&
                                        !notificationsPermanentlyDenied
                                    ) {
                                        requestNotificationsForTimers(showRationaleIfNeeded = false) {
                                            viewModel.togglePomodoroStartPause()
                                        }
                                    } else {
                                        viewModel.togglePomodoroStartPause()
                                    }
                                },
                                onResetPomodoroPhase = viewModel::resetPomodoroPhase,
                                onSkipPomodoroPhase = viewModel::skipPomodoroPhase,
                                onAddMinutesToPomodoro = viewModel::addMinutesToPomodoro,
                                onSelectPomodoroPreset = viewModel::selectPomodoroPreset,
                                onSelectClassForPomodoro = { item, autoStart ->
                                    if (autoStart &&
                                        !notificationsGranted &&
                                        NotificationPermissionHelper.requiresRuntimePermission() &&
                                        !notificationsPermanentlyDenied
                                    ) {
                                        requestNotificationsForTimers(showRationaleIfNeeded = false) {
                                            viewModel.selectClassForPomodoro(item, true)
                                        }
                                    } else {
                                        viewModel.selectClassForPomodoro(item, autoStart)
                                    }
                                },
                                onMarkPomodoroClassDone = viewModel::markPomodoroClassDone,
                                scheduleChangeHistory = scheduleChangeHistory,
                                onRestoreScheduleHistoryEntry = viewModel::restoreScheduleHistoryEntry,
                                onClearScheduleChangeHistory = viewModel::clearScheduleChangeHistory,
                                onApplySkippedHealthyShift = viewModel::applySkippedClassHealthyShift,
                                onOpenAiThemeDialog = { showAiThemeDialog = true },
                                onOpenGlobalUndo = { showGlobalUndoSheet = true },
                                undoCount = globalUndoStack.size,
                                darkTheme = activeDarkTheme,
                                onToggleTheme = handleToggleTheme,
                                onScrollDownHideBars = {
                                    if (bottomBarAutoHideSeconds > 0) {
                                        bottomBarVisible = false
                                    }
                                }
                            )

                            MainTab.CLOCK -> ClockScreen(
                                selectedSubTab = clockSubTab,
                                onSelectSubTab = { clockSubTab = it },
                                alarmsState = alarmsState,
                                timersState = timersState,
                                schedulesState = schedulesState,
                                customTagsState = customTagsState,
                                selectedTimerTagId = selectedTimerTagId,
                                onSelectTimerTag = viewModel::selectTimerTag,
                                activeTimers = activeTimers,
                                autoStartTagId = autoStartTagId,
                                isolateOtherTags = isolateOtherTags,
                                autoStartMinStartSeconds = autoStartMinStartSeconds,
                                nowSecondsOfDay = clockSecondsOfDay,
                                ringingAlert = ringingAlert,
                                preferences = preferences,
                                notificationsGranted = notificationsGranted,
                                notificationsPermanentlyDenied = notificationsPermanentlyDenied,
                                canScheduleExactAlarms = canScheduleExactAlarms,
                                onRequestNotifications = {
                                    requestNotificationsForTimers(showRationaleIfNeeded = true)
                                },
                                onOpenExactAlarmSettings = viewModel::openExactAlarmSettings,
                                onAddManualAlarm = viewModel::addManualAlarm,
                                onSetAlarmFromSchedule = viewModel::setAlarmFromSchedule,
                                onAutoSetAlarmsFromSchedule = { viewModel.autoSetAlarmsFromSchedule() },
                                onToggleAlarmEnabled = viewModel::toggleAlarmEnabled,
                                onDeleteAlarm = viewModel::deleteAlarm,
                                onDeleteSelectedAlarms = viewModel::deleteSelectedAlarms,
                                onDeleteAllAlarms = viewModel::deleteAllAlarms,
                                onUpdateAutoAlarmPrefs = { enabled, lead ->
                                    viewModel.updateAutomationSettings(
                                        autoAlarmEnabled = enabled,
                                        autoAlarmLeadMinutes = lead
                                    )
                                },
                                onAddManualTimer = viewModel::addManualTimer,
                                onAutoSetTimersFromSchedule = { viewModel.autoSetTimersFromSchedule() },
                                onToggleTimerBatchSelection = viewModel::toggleTimerBatchSelection,
                                onSetTimersBatchSelection = viewModel::setTimersBatchSelection,
                                onStartSingleTimer = { timer ->
                                    if (!notificationsGranted &&
                                        NotificationPermissionHelper.requiresRuntimePermission() &&
                                        !notificationsPermanentlyDenied
                                    ) {
                                        requestNotificationsForTimers(showRationaleIfNeeded = false) {
                                            viewModel.startSingleTimer(timer)
                                        }
                                    } else {
                                        viewModel.startSingleTimer(timer)
                                    }
                                },
                                onLaunchSelectedTimersOneClick = {
                                    if (!notificationsGranted &&
                                        NotificationPermissionHelper.requiresRuntimePermission() &&
                                        !notificationsPermanentlyDenied
                                    ) {
                                        requestNotificationsForTimers(showRationaleIfNeeded = false) {
                                            viewModel.launchSelectedTimersOneClick()
                                        }
                                    } else {
                                        viewModel.launchSelectedTimersOneClick()
                                    }
                                },
                                onLaunchAllTimersOneClick = {
                                    if (!notificationsGranted &&
                                        NotificationPermissionHelper.requiresRuntimePermission() &&
                                        !notificationsPermanentlyDenied
                                    ) {
                                        requestNotificationsForTimers(showRationaleIfNeeded = false) {
                                            viewModel.launchAllTimersOneClick()
                                        }
                                    } else {
                                        viewModel.launchAllTimersOneClick()
                                    }
                                },
                                onDeleteTimer = viewModel::deleteTimer,
                                onDeleteSelectedTimers = viewModel::deleteSelectedTimers,
                                onDeleteAllTimers = viewModel::deleteAllTimers,
                                onToggleActiveTimerPause = viewModel::toggleActiveTimerPause,
                                onAddMinuteToActiveTimer = viewModel::addMinuteToActiveTimer,
                                onResetActiveTimer = viewModel::resetActiveTimer,
                                onDismissActiveTimer = viewModel::dismissActiveTimer,
                                onDismissAllActiveTimers = viewModel::dismissAllActiveTimers,
                                onStopRinging = viewModel::stopRingingAlert,
                                onTestTimerRing = {
                                    if (!notificationsGranted &&
                                        NotificationPermissionHelper.requiresRuntimePermission() &&
                                        !notificationsPermanentlyDenied
                                    ) {
                                        requestNotificationsForTimers(showRationaleIfNeeded = false) {
                                            viewModel.testTimerRing()
                                        }
                                    } else {
                                        viewModel.testTimerRing()
                                    }
                                },
                                onSetAutoStartForTag = { tagId, enabled ->
                                    if (enabled &&
                                        !notificationsGranted &&
                                        NotificationPermissionHelper.requiresRuntimePermission() &&
                                        !notificationsPermanentlyDenied
                                    ) {
                                        requestNotificationsForTimers(showRationaleIfNeeded = false) {
                                            viewModel.setAutoStartForTag(tagId, true)
                                        }
                                    } else {
                                        viewModel.setAutoStartForTag(tagId, enabled)
                                    }
                                },
                                onSelectExclusiveActiveTag = { tagId ->
                                    if (tagId != null &&
                                        !notificationsGranted &&
                                        NotificationPermissionHelper.requiresRuntimePermission() &&
                                        !notificationsPermanentlyDenied
                                    ) {
                                        requestNotificationsForTimers(showRationaleIfNeeded = false) {
                                            viewModel.selectExclusiveActiveTag(tagId)
                                        }
                                    } else {
                                        viewModel.selectExclusiveActiveTag(tagId)
                                    }
                                },
                                onToggleIsolateOtherTags = viewModel::setIsolateOtherTags,
                                onTurnOffOtherTagsScheduledTimers = { viewModel.turnOffOtherTagsScheduledTimers() },
                                onToggleEarlyAlert = { enabled ->
                                    viewModel.updateAutomationSettings(earlyAlertEnabled = enabled)
                                },
                                onTestEarlyAlert = {
                                    if (!notificationsGranted && NotificationPermissionHelper.requiresRuntimePermission()) {
                                        pendingPreviewEarlyAlert = true
                                        requestNotificationsForTimers(showRationaleIfNeeded = true)
                                    } else {
                                        viewModel.testGentleEarlyAlert()
                                    }
                                },
                                hardwareButtonDismissEnabled = hardwareButtonDismissEnabled,
                                persistentScreenAlertEnabled = persistentScreenAlertEnabled,
                                canUseFullScreenIntent = canUseFullScreenIntent,
                                onToggleHardwareButtonDismiss = viewModel::setHardwareButtonDismissEnabled,
                                onTogglePersistentScreenAlert = viewModel::setPersistentScreenAlertEnabled,
                                onOpenFullScreenIntentSettings = viewModel::openFullScreenIntentSettings,
                                darkTheme = activeDarkTheme,
                                onToggleTheme = handleToggleTheme,
                                pomodoroState = pomodoroState,
                                onTogglePomodoroStartPause = {
                                    if (!pomodoroState.running &&
                                        !notificationsGranted &&
                                        NotificationPermissionHelper.requiresRuntimePermission() &&
                                        !notificationsPermanentlyDenied
                                    ) {
                                        requestNotificationsForTimers(showRationaleIfNeeded = false) {
                                            viewModel.togglePomodoroStartPause()
                                        }
                                    } else {
                                        viewModel.togglePomodoroStartPause()
                                    }
                                },
                                onResetPomodoroPhase = viewModel::resetPomodoroPhase,
                                onSkipPomodoroPhase = viewModel::skipPomodoroPhase,
                                onAddMinutesToPomodoro = viewModel::addMinutesToPomodoro,
                                onSelectPomodoroPreset = viewModel::selectPomodoroPreset,
                                onSelectClassForPomodoro = { item, autoStart ->
                                    if (autoStart &&
                                        !notificationsGranted &&
                                        NotificationPermissionHelper.requiresRuntimePermission() &&
                                        !notificationsPermanentlyDenied
                                    ) {
                                        requestNotificationsForTimers(showRationaleIfNeeded = false) {
                                            viewModel.selectClassForPomodoro(item, true)
                                        }
                                    } else {
                                        viewModel.selectClassForPomodoro(item, autoStart)
                                    }
                                },
                                onMarkPomodoroClassDone = viewModel::markPomodoroClassDone
                            )

                            MainTab.ANALYTICS -> AnalyticsDashboardScreen(
                                schedulesState = schedulesState,
                                customTagsState = customTagsState,
                                activeTimers = activeTimers,
                                historyByDate = analyticsHistory,
                                darkTheme = activeDarkTheme,
                                onToggleTheme = handleToggleTheme,
                                onToggleScheduleCompletedToday = viewModel::toggleScheduleCompletedToday,
                                onGoToSchedules = {
                                    haptics.tick()
                                    currentTab = MainTab.SCHEDULES
                                }
                            )

                            MainTab.AI -> AiCustomizerScreen(
                                sessionsState = aiSessionsState,
                                activeSessionId = activeSessionId,
                                messages = activeMessages,
                                isLoading = aiLoading,
                                errorMessage = aiError,
                                canRetry = canRetryAiPrompt,
                                aiProviderConfig = aiProviderConfig,
                                onOpenAiProviderSetup = { showAiProviderSheet = true },
                                onOpenAiThemeDialog = { showAiThemeDialog = true },
                                onNewChat = viewModel::startNewAiChat,
                                onSelectSession = viewModel::selectAiSession,
                                onDeleteSession = viewModel::deleteAiSession,
                                onSendPrompt = viewModel::sendAiPrompt,
                                onRetryLastPrompt = viewModel::retryLastAiPrompt,
                                onCopiedNotice = { msg ->
                                    viewModel.showNotice(msg)
                                }
                            )

                            MainTab.SETTINGS -> SettingsScreen(
                                isGuestMode = isGuestMode,
                                isSigningIn = isSigningInFromSettings,
                                userDisplayName = userDisplayName,
                                userEmail = userEmail,
                                preferences = preferences,
                                lastSyncStatus = lastSyncStatus,
                                isAutoSyncing = isAutoSyncing,
                                cloudSyncIntervalMinutes = cloudSyncIntervalMinutes,
                                onChangeCloudSyncIntervalMinutes = { mins ->
                                    val normalized = AutoSyncAndUpdatePreferences.normalizeCloudSyncInterval(mins)
                                    AutoSyncAndUpdatePreferences.saveCloudSyncIntervalMinutes(context, normalized)
                                    viewModel.setCloudSyncIntervalMinutes(normalized)
                                    viewModel.showNotice(
                                        "Google Cloud Auto-Sync checks on every change + every ${AutoSyncAndUpdatePreferences.formatIntervalLabel(normalized)}"
                                    )
                                },
                                onUpdateSectionColorByName = viewModel::updateSectionColorByName,
                                onResetAllColors = viewModel::resetAllSectionColors,
                                onToggleAutoSync = { enabled ->
                                    viewModel.updateAutomationSettings(autoSyncEnabled = enabled)
                                },
                                darkTheme = activeDarkTheme,
                                onToggleDarkTheme = handleToggleTheme,
                                onSyncNow = viewModel::syncCloudBackupNow,
                                onSignInWithGoogle = {
                                    isSigningInFromSettings = true
                                    if (signInClient != null) {
                                        signInClient.signInWithGoogle(
                                            scope = scope,
                                            onAuthSuccess = {
                                                isSigningInFromSettings = false
                                                onCloudSignInSuccess()
                                            },
                                            onAuthError = { msg ->
                                                isSigningInFromSettings = false
                                                viewModel.showNotice(msg)
                                            },
                                            onAuthCancelled = {
                                                isSigningInFromSettings = false
                                            }
                                        )
                                    } else {
                                        onGoogleSignInClicked(
                                            context = context,
                                            credentialManager = fallbackCredentialManager,
                                            onAuthSuccess = {
                                                isSigningInFromSettings = false
                                                onCloudSignInSuccess()
                                            },
                                            onAuthError = { msg ->
                                                isSigningInFromSettings = false
                                                viewModel.showNotice(msg)
                                            },
                                            scope = scope,
                                            onAuthCancelled = {
                                                isSigningInFromSettings = false
                                            }
                                        )
                                    }
                                },
                                onExitGuestMode = onExitGuestMode,
                                onSignOut = {
                                    if (signInClient != null) {
                                        signInClient.signOut(scope = scope)
                                    } else {
                                        signOutFromGoogle(
                                            credentialManager = fallbackCredentialManager,
                                            scope = scope
                                        )
                                    }
                                },
                                exportSummaryText = "${exportSnapshot.schedules.size} events • " +
                                    "${exportSnapshot.alarms.size + exportSnapshot.timers.size} alarms/timers • " +
                                    "${exportSnapshot.aiSessions.size} AI logs",
                                onQuickExportJson = {
                                    launchSaveExport(ExportFormat.JSON, ExportOptions())
                                },
                                onQuickExportCsv = {
                                    launchSaveExport(ExportFormat.CSV, ExportOptions())
                                },
                                onQuickExportPdf = {
                                    launchSaveExport(ExportFormat.PDF, ExportOptions())
                                },
                                onImportScheduleFile = ::launchImportPicker,
                                onOpenExportOptions = {
                                    exportDialogTagId = null
                                    exportDialogTagName = null
                                    showExportDialog = true
                                },
                                aiProviderSummary = aiProviderConfig.activeDisplaySummary(),
                                onOpenAiProviderSetup = { showAiProviderSheet = true },
                                hardwareButtonDismissEnabled = hardwareButtonDismissEnabled,
                                persistentScreenAlertEnabled = persistentScreenAlertEnabled,
                                canUseFullScreenIntent = canUseFullScreenIntent,
                                onToggleHardwareButtonDismiss = viewModel::setHardwareButtonDismissEnabled,
                                onTogglePersistentScreenAlert = viewModel::setPersistentScreenAlertEnabled,
                                onOpenFullScreenIntentSettings = viewModel::openFullScreenIntentSettings,
                                bottomBarAutoHideSeconds = bottomBarAutoHideSeconds,
                                maxStudyMinutes = healthMaxStudyMinutes,
                                stretchBreakMinutes = healthStretchBreakMinutes,
                                dailySittingLimitMinutes = healthDailySittingLimitMinutes,
                                onChangeMaxStudyMinutes = { mins ->
                                    val norm = HealthLimitPreferences.normalizeMaxStudy(mins)
                                    healthMaxStudyMinutes = norm
                                    HealthLimitPreferences.saveMaxStudyMinutes(context, norm)
                                    viewModel.showNotice("Max continuous study block set to ${norm}m")
                                },
                                onChangeStretchBreakMinutes = { mins ->
                                    val norm = HealthLimitPreferences.normalizeStretchBreak(mins)
                                    healthStretchBreakMinutes = norm
                                    HealthLimitPreferences.saveStretchBreakMinutes(context, norm)
                                    viewModel.showNotice("Mandatory ergonomic stretch break set to ${norm}m")
                                },
                                onChangeDailySittingLimitMinutes = { mins ->
                                    val norm = HealthLimitPreferences.normalizeDailySittingLimit(mins)
                                    healthDailySittingLimitMinutes = norm
                                    HealthLimitPreferences.saveDailySittingLimitMinutes(context, norm)
                                    viewModel.showNotice("Daily healthy sitting cap set to ${norm / 60}h ${norm % 60}m")
                                },
                                onRefreshHomeWidget = viewModel::refreshHomeScreenWidget,
                                onHomeWidgetNotice = viewModel::showNotice,
                                threeDAnimationsEnabled = threeDAnimationsEnabled,
                                onChangeBottomBarAutoHideSeconds = { sec ->
                                    val normalized = UiMotionPreferences.normalizeAutoHideSeconds(sec)
                                    bottomBarAutoHideSeconds = normalized
                                    UiMotionPreferences.saveAutoHideSeconds(context, normalized)
                                    revealBottomDock()
                                    viewModel.showNotice(
                                        if (normalized <= 0) "Bottom navigation bar will stay open above the Up-Bar"
                                        else "Bottom navigation bar folds down after ${normalized}s — tap the bottom Up-Bar to bring it up"
                                    )
                                },
                                onToggleThreeDAnimations = { enabled ->
                                    threeDAnimationsEnabled = enabled
                                    UiMotionPreferences.saveThreeDEnabled(context, enabled)
                                    viewModel.showNotice(
                                        if (enabled) "3D animated visuals enabled"
                                        else "Flat minimal visuals enabled"
                                    )
                                },
                                githubAutoUpdateEnabled = githubAutoUpdateEnabled,
                                githubCheckIntervalMinutes = githubCheckIntervalMinutes,
                                isCheckingGitHubUpdate = isCheckingGitHubUpdate,
                                isInstallingGitHubUpdate = isInstallingGitHubUpdate,
                                githubUpdateResult = githubUpdateResult,
                                githubUpdateStatusMessage = githubUpdateStatusMessage,
                                localVersionCode = localVersionCode,
                                localVersionName = localVersionName,
                                onToggleGitHubAutoUpdate = { enabled ->
                                    githubAutoUpdateEnabled = enabled
                                    AutoSyncAndUpdatePreferences.saveGitHubAutoCheckEnabled(context, enabled)
                                    if (enabled) {
                                        viewModel.showNotice("Auto-check for GitHub workflow updates enabled")
                                        runGitHubWorkflowUpdateCheck(manual = false)
                                    } else {
                                        githubUpdateStatusMessage = "Auto-check paused — tap Check Now anytime"
                                        viewModel.showNotice("GitHub workflow auto-update check paused")
                                    }
                                },
                                onChangeGitHubCheckIntervalMinutes = { mins ->
                                    val normalized = AutoSyncAndUpdatePreferences.normalizeGitHubInterval(mins)
                                    githubCheckIntervalMinutes = normalized
                                    AutoSyncAndUpdatePreferences.saveGitHubCheckIntervalMinutes(context, normalized)
                                    viewModel.showNotice(
                                        "GitHub workflow auto-check set to every ${AutoSyncAndUpdatePreferences.formatIntervalLabel(normalized)}"
                                    )
                                },
                                onCheckGitHubUpdateNow = { runGitHubWorkflowUpdateCheck(manual = true) },
                                onInstallGitHubUpdateNow = { installLatestGitHubUpdate() },
                                currentTypographyTheme = typographyTheme,
                                onSelectTypographyTheme = viewModel::setTypographyTheme,
                                currentActiveCardTheme = activeCardTheme,
                                onSelectActiveCardTheme = { preset ->
                                    activeCardTheme = preset
                                    ThemePreferenceCache.saveActiveCardTheme(context, preset)
                                    viewModel.showNotice(
                                        "Active card theme set to ${preset.displayName} (${preset.family.label})"
                                    )
                                },
                                onOpenAiThemeDialog = { showAiThemeDialog = true },
                                undoCount = globalUndoStack.size,
                                onOpenGlobalUndo = { showGlobalUndoSheet = true }
                            )
                                }
                            }

                        timerCompletionCelebration?.let { celebration ->
                            SubtleConfettiOverlay(
                                celebrationId = celebration.id,
                                accentColor = currentAccent,
                                onAnimationFinished = {
                                    viewModel.clearTimerCompletionCelebration(celebration.id)
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        // Global 3D GitHub Workflow Update Available Banner (shown when no ringing alert is active)
                        val availableRemote = githubUpdateResult?.takeIf { it.updateAvailable }?.remoteBuild
                        if (ringingAlert == null &&
                            availableRemote != null &&
                            availableRemote.versionCode > dismissedUpdateVersionCode
                        ) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shadowElevation = 10.dp,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                                    .threeDDepthCard(
                                        accentColor = MaterialTheme.colorScheme.secondary,
                                        cornerRadius = 18.dp,
                                        elevation = 12.dp,
                                        specularSweep = true
                                    )
                                    .testTag("global_github_update_banner")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.SystemUpdate,
                                        contentDescription = "App update available",
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "New GitHub Build Ready",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        Text(
                                            text = "${availableRemote.versionName.ifBlank { "v${availableRemote.versionCode}" }} (v${availableRemote.versionCode}) from workflow",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                                            maxLines = 1
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            haptics.confirm()
                                            installLatestGitHubUpdate()
                                        },
                                        enabled = !isInstallingGitHubUpdate,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.secondary,
                                            contentColor = MaterialTheme.colorScheme.onSecondary
                                        ),
                                        modifier = Modifier.testTag("global_update_install_button")
                                    ) {
                                        Text(if (isInstallingGitHubUpdate) "Updating..." else "Update")
                                    }
                                    TextButton(
                                        onClick = {
                                            dismissedUpdateVersionCode = availableRemote.versionCode
                                            AutoSyncAndUpdatePreferences.saveDismissedUpdateVersionCode(
                                                context,
                                                availableRemote.versionCode
                                            )
                                        },
                                        modifier = Modifier.testTag("global_update_dismiss_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Dismiss update notice",
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        ringingAlert?.let { activeRing ->
                            val isRingingNow = activeRing.isAudioRinging
                            val bannerContainerColor = if (isRingingNow) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            }
                            val bannerContentColor = if (isRingingNow) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            }
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = bannerContainerColor,
                                shadowElevation = 10.dp,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                                    .threeDDepthCard(
                                        accentColor = if (isRingingNow) MaterialTheme.colorScheme.error else currentAccent,
                                        cornerRadius = 18.dp,
                                        elevation = 14.dp,
                                        floating = true,
                                        specularSweep = true
                                    )
                                    .testTag("global_stop_ringing_banner")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.NotificationsActive,
                                        contentDescription = "Alert banner",
                                        tint = bannerContentColor,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = when {
                                                activeRing.isTimer && activeRing.alertId.startsWith("start_") && isRingingNow ->
                                                    "Timer Started!"
                                                activeRing.isTimer && activeRing.alertId.startsWith("start_") ->
                                                    "Timer Started • Pinned"
                                                activeRing.isTimer && isRingingNow ->
                                                    "Timer Finished!"
                                                activeRing.isTimer ->
                                                    "Timer Finished • Pinned"
                                                isRingingNow ->
                                                    "Alarm Ringing!"
                                                else ->
                                                    "Alarm Alert • Pinned"
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            color = bannerContentColor
                                        )
                                        Text(
                                            text = activeRing.label,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = bannerContentColor.copy(alpha = 0.9f),
                                            maxLines = 1
                                        )
                                        val hintText = when {
                                            hardwareButtonDismissEnabled && isRingingNow ->
                                                "Tap Stop or press Volume Down to cancel"
                                            hardwareButtonDismissEnabled ->
                                                "Pinned until removed — or press Volume Down"
                                            !isRingingNow ->
                                                "Pinned on screen until you tap Remove"
                                            else -> ""
                                        }
                                        if (hintText.isNotEmpty()) {
                                            Text(
                                                text = hintText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = bannerContentColor.copy(alpha = 0.78f),
                                                maxLines = 1
                                            )
                                        }
                                    }
                                    Button(
                                        onClick = {
                                            haptics.heavyAction()
                                            viewModel.stopRingingAlert()
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isRingingNow) {
                                                MaterialTheme.colorScheme.error
                                            } else {
                                                MaterialTheme.colorScheme.primary
                                            },
                                            contentColor = if (isRingingNow) {
                                                MaterialTheme.colorScheme.onError
                                            } else {
                                                MaterialTheme.colorScheme.onPrimary
                                            }
                                        ),
                                        modifier = Modifier.testTag("stop_ringing_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.NotificationsOff,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = if (isRingingNow) "Stop" else "Remove",
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                        // Persistent 3D Global Undo Pill (1-tap Undo Last or open Undo Anything & Everything sheet)
                        if (globalUndoStack.isNotEmpty() || globalRedoStack.isNotEmpty()) {
                            val pillBottomPadding = when {
                                useNavigationRail -> 16.dp
                                bottomBarVisible -> 132.dp
                                else -> 68.dp
                            }
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                                shadowElevation = 10.dp,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(end = 14.dp, bottom = pillBottomPadding)
                                    .threeDDepthCard(
                                        accentColor = currentAccent,
                                        cornerRadius = 24.dp,
                                        elevation = 10.dp,
                                        specularSweep = globalUndoStack.isNotEmpty(),
                                        animateEntrance = false
                                    )
                                    .testTag("global_undo_pill")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                ) {
                                    if (globalUndoStack.isNotEmpty()) {
                                        IconButton(
                                            onClick = {
                                                haptics.confirm()
                                                viewModel.undoLatestGlobalChange()
                                            },
                                            modifier = Modifier.testTag("quick_undo_last_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Undo,
                                                contentDescription = "Undo last change",
                                                tint = currentAccent
                                            )
                                        }
                                        Surface(
                                            onClick = {
                                                haptics.tick()
                                                showGlobalUndoSheet = true
                                            },
                                            shape = RoundedCornerShape(18.dp),
                                            color = currentAccent.copy(alpha = 0.14f),
                                            modifier = Modifier
                                                .padding(end = 4.dp)
                                                .testTag("open_global_undo_sheet_button")
                                        ) {
                                            Text(
                                                text = "Undo (${globalUndoStack.size})",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = currentAccent,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                                            )
                                        }
                                    } else {
                                        IconButton(
                                            onClick = {
                                                haptics.confirm()
                                                viewModel.redoLatestGlobalChange()
                                            },
                                            modifier = Modifier.testTag("quick_redo_last_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Redo,
                                                contentDescription = "Redo last undone change",
                                                tint = currentAccent
                                            )
                                        }
                                        Surface(
                                            onClick = {
                                                haptics.tick()
                                                showGlobalUndoSheet = true
                                            },
                                            shape = RoundedCornerShape(18.dp),
                                            color = currentAccent.copy(alpha = 0.14f),
                                            modifier = Modifier
                                                .padding(end = 4.dp)
                                                .testTag("open_global_undo_sheet_button")
                                        ) {
                                            Text(
                                                text = "Redo (${globalRedoStack.size})",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = currentAccent,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Two-tier 3D Bottom Navigation: expandable 3D Navigation Bar sits directly ABOVE the Bottom Up-Bar
                if (!useNavigationRail) {
                    val dockItems = remember {
                        MainTab.entries.map { tab ->
                            DockNavItem(
                                id = tab.name,
                                label = tab.label,
                                selectedIcon = tab.selectedIcon,
                                unselectedIcon = tab.unselectedIcon,
                                testTag = tab.testTagName
                            )
                        }
                    }
                    ThreeDAutoHideBottomDock(
                        visible = bottomBarVisible,
                        revealToken = dockRevealToken,
                        autoHideSeconds = bottomBarAutoHideSeconds,
                        items = dockItems,
                        selectedId = currentTab.name,
                        accentColor = currentAccent,
                        onSelect = { selectedId ->
                            haptics.tick()
                            val chosen = MainTab.entries.firstOrNull { it.name == selectedId } ?: return@ThreeDAutoHideBottomDock
                            currentTab = chosen
                            if (bottomBarAutoHideSeconds > 0) {
                                // Smoothly fold back down into the bottom section after selecting a tab
                                bottomBarVisible = false
                            }
                        },
                        onToggleUpBar = toggleBottomUpBar,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }
    }

        if (showAiThemeDialog) {
            AiThemeCustomizerDialog(
                currentDarkMode = activeDarkTheme,
                accentColor = currentAccent,
                onDismiss = { showAiThemeDialog = false },
                onApplyThemeBundle = { bundle ->
                    activeDarkTheme = bundle.darkModeRecommended
                    onPersistLocalTheme(bundle.darkModeRecommended)
                    viewModel.applyAiThemeBundle(bundle)
                    showAiThemeDialog = false
                }
            )
        }

        if (showGlobalUndoSheet) {
            GlobalUndoSheet(
                undoEntries = globalUndoStack,
                redoEntries = globalRedoStack,
                customTags = (customTagsState as? UiState.Success)?.data.orEmpty(),
                accentColor = currentAccent,
                onDismiss = { showGlobalUndoSheet = false },
                onUndoLatest = viewModel::undoLatestGlobalChange,
                onUndoSpecific = viewModel::undoSpecificGlobalChange,
                onUndoEverything = {
                    viewModel.undoEverything()
                    showGlobalUndoSheet = false
                },
                onRedoLatest = viewModel::redoLatestGlobalChange,
                onClearHistory = viewModel::clearGlobalUndoHistory
            )
        }

        if (showAiProviderSheet) {
            AiProviderSetupSheet(
                currentConfig = aiProviderConfig,
                accentColor = sectionColorScheme.ai,
                isTestingConnection = isTestingAiConnection,
                connectionTestStatus = aiConnectionTestStatus,
                onSaveConfig = viewModel::saveAiProviderConfig,
                onTestConnection = viewModel::testAiProviderConnection,
                onClearConnectionTest = viewModel::clearAiConnectionTest,
                onBuildBridgePrompt = viewModel::buildExternalAiBridgePrompt,
                onApplyExternalJson = { rawJson, onDone ->
                    navigateToSchedulesOnNextFocus = true
                    viewModel.applyExternalAiJson(rawJson) { ok, msg ->
                        if (!ok) navigateToSchedulesOnNextFocus = false
                        onDone(ok, msg)
                    }
                },
                onShowNotice = viewModel::showNotice,
                onDismiss = { showAiProviderSheet = false }
            )
        }

        if (showExportDialog) {
            ExportRecordsDialog(
                snapshot = exportSnapshot,
                currentTagId = exportDialogTagId,
                currentTagName = exportDialogTagName,
                accentColor = currentAccent,
                isExporting = isExporting,
                onDismiss = { showExportDialog = false },
                onSaveToDevice = ::launchSaveExport,
                onShareFile = ::launchShareExport,
                onImportFromFile = ::launchImportPicker
            )
        }

        pendingImportBundle?.let { bundle ->
            ImportScheduleConfirmDialog(
                bundle = bundle,
                accentColor = currentAccent,
                onDismiss = { pendingImportBundle = null },
                onConfirmImport = { replaceExisting ->
                    pendingImportBundle = null
                    viewModel.importScheduleBundle(bundle, replaceExistingSchedules = replaceExisting)
                }
            )
        }

        if (showNotificationRationaleDialog) {
            AlertDialog(
                onDismissRequest = {
                    showNotificationRationaleDialog = false
                    val deferred = pendingNotificationAction
                    pendingNotificationAction = null
                    deferred?.invoke()
                },
                icon = {
                    Icon(
                        imageVector = Icons.Filled.NotificationsActive,
                        contentDescription = null,
                        tint = currentAccent
                    )
                },
                title = {
                    Text("Allow Timer & Alarm Notifications")
                },
                text = {
                    Text(
                        "Android 13+ requires notification permission so ChronoSync can run its ringing alert service, vibrate reliably when the screen is off, and show Stop Ringing controls when timers start or finish."
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showNotificationRationaleDialog = false
                            if (NotificationPermissionHelper.requiresRuntimePermission()) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                        modifier = Modifier.testTag("rationale_allow_notifications_button")
                    ) {
                        Text("Allow Notifications")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            showNotificationRationaleDialog = false
                            val deferred = pendingNotificationAction
                            pendingNotificationAction = null
                            deferred?.invoke()
                        },
                        modifier = Modifier.testTag("rationale_dismiss_notifications_button")
                    ) {
                        Text("Not Now")
                    }
                }
            )
        }
    }
}
