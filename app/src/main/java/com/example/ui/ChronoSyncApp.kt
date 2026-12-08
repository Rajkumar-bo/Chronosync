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
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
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
import com.example.data.AiCustomizerService
import com.example.data.AiProviderStore
import com.example.data.BuiltInTags
import com.example.data.ChronoRepository
import com.example.data.GuestModeCache
import com.example.data.LocalChronoRepository
import com.example.data.UiState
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
import com.example.ui.theme.ChronoSyncTheme
import com.example.ui.theme.NamedColorPalette
import com.example.ui.theme.SectionColorScheme
import com.example.ui.theme.ThemePreferenceCache
import com.example.viewmodel.ChronoViewModel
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
    CLOCK("Alarms & Timers", Icons.Filled.Alarm, Icons.Outlined.Alarm, "nav_clock"),
    AI("AI Studio", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_ai"),
    SETTINGS("Settings", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
}

@Composable
fun ChronoSyncRootApp(
    signInClient: GoogleSignInClient? = null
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
                    onCloudSignInSuccess = { currentUser = safeFirebaseAuth(context)?.currentUser }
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
                    }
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
    onCloudSignInSuccess: () -> Unit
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
    val timerCompletionCelebration by viewModel.timerCompletionCelebration.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val lastSyncStatus by viewModel.lastSyncStatus.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(MainTab.SCHEDULES) }
    var selectedTagId by rememberSaveable { mutableStateOf(BuiltInTags.COLLEGE) }
    var clockSubTab by rememberSaveable { mutableIntStateOf(0) }
    var bottomBarExpanded by rememberSaveable { mutableStateOf(false) }
    val haptics = rememberChronoHaptics()

    val bottomBarNestedScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -12f && bottomBarExpanded) {
                    bottomBarExpanded = false
                }
                return Offset.Zero
            }
        }
    }

    // BackHandler for non-root custom state tabs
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
    var notificationsPermanentlyDenied by rememberSaveable { mutableStateOf(false) }
    var showNotificationRationaleDialog by remember { mutableStateOf(false) }
    var pendingNotificationAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingPreviewEarlyAlert by remember { mutableStateOf(false) }
    var hasAutoPromptedNotifications by rememberSaveable { mutableStateOf(false) }

    // Re-check Notification & Exact Alarm permissions whenever user returns from Android Settings
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val nowGranted = NotificationPermissionHelper.isNotificationPermissionGranted(context)
                val wasGranted = notificationsGranted
                notificationsGranted = nowGranted
                canScheduleExactAlarms = viewModel.canScheduleExactAlarms()
                if (nowGranted) {
                    notificationsPermanentlyDenied = false
                    if (!wasGranted) {
                        viewModel.refreshStatusNotifications()
                    }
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
    var navigateToSchedulesOnNextFocus by remember { mutableStateOf(false) }

    LaunchedEffect(pendingFocusTagId) {
        val targetTag = pendingFocusTagId
        if (!targetTag.isNullOrBlank()) {
            selectedTagId = targetTag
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
            else -> sectionColorScheme.tags
        }
        MainTab.CLOCK -> if (clockSubTab == 0) sectionColorScheme.alarms else sectionColorScheme.timers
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
        activeAccent = currentAccent
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!useNavigationRail) {
                        AnimatedContent(
                            targetState = bottomBarExpanded,
                            transitionSpec = {
                                (fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 2 })
                                    .togetherWith(
                                        fadeOut(tween(140)) + slideOutVertically(tween(180)) { it / 2 }
                                    )
                                    .using(SizeTransform(clip = false))
                            },
                            label = "bottom_bar_visibility"
                        ) { expanded ->
                            if (expanded) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    // Compact hide handle above NavigationBar
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Surface(
                                            onClick = {
                                                haptics.tick()
                                                bottomBarExpanded = false
                                            },
                                            shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainer,
                                            tonalElevation = 3.dp,
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("hide_bottom_bar_button")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.KeyboardArrowDown,
                                                    contentDescription = "Hide navigation bar",
                                                    tint = currentAccent,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "Hide Menu",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }

                                    NavigationBar {
                                        MainTab.entries.forEach { tab ->
                                            val isSelected = currentTab == tab
                                            NavigationBarItem(
                                                selected = isSelected,
                                                onClick = {
                                                    haptics.tick()
                                                    currentTab = tab
                                                    bottomBarExpanded = false
                                                },
                                                modifier = Modifier.testTag(tab.testTagName),
                                                icon = {
                                                    Icon(
                                                        imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                                        contentDescription = tab.label
                                                    )
                                                },
                                                label = { Text(tab.label) },
                                                colors = NavigationBarItemDefaults.colors(
                                                    selectedIconColor = currentAccent,
                                                    selectedTextColor = currentAccent,
                                                    indicatorColor = currentAccent.copy(alpha = 0.16f)
                                                )
                                            )
                                        }
                                    }
                                }
                            } else {
                                // Show-on-tap compact floating pill for NavigationBar
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .navigationBarsPadding()
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        onClick = {
                                            haptics.tick()
                                            bottomBarExpanded = true
                                        },
                                        shape = RoundedCornerShape(24.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        tonalElevation = 4.dp,
                                        shadowElevation = 3.dp,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("show_bottom_bar_pill")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = currentTab.selectedIcon,
                                                contentDescription = null,
                                                tint = currentAccent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = currentTab.label,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Icon(
                                                imageVector = Icons.Filled.KeyboardArrowUp,
                                                contentDescription = "Show navigation bar",
                                                tint = currentAccent,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .nestedScroll(bottomBarNestedScroll)
                ) {
                    if (useNavigationRail) {
                        NavigationRail {
                            MainTab.entries.forEach { tab ->
                                val isSelected = currentTab == tab
                                NavigationRailItem(
                                    selected = isSelected,
                                    onClick = { currentTab = tab },
                                    modifier = Modifier.testTag(tab.testTagName),
                                    icon = {
                                        Icon(
                                            imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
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
                        when (currentTab) {
                            MainTab.SCHEDULES -> SchedulesScreen(
                                selectedTagId = selectedTagId,
                                onSelectTag = { selectedTagId = it },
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
                                darkTheme = activeDarkTheme,
                                onToggleTheme = handleToggleTheme,
                                onScrollDownHideBars = { bottomBarExpanded = false }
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
                                darkTheme = activeDarkTheme,
                                onToggleTheme = handleToggleTheme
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
                                onOpenAiProviderSetup = { showAiProviderSheet = true }
                            )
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

                        ringingAlert?.let { activeRing ->
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                shadowElevation = 10.dp,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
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
                                        contentDescription = "Ringing alert",
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = when {
                                                activeRing.isTimer && activeRing.alertId.startsWith("start_") -> "Timer Started!"
                                                activeRing.isTimer -> "Timer Finished!"
                                                else -> "Alarm Ringing!"
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                        Text(
                                            text = activeRing.label,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.88f),
                                            maxLines = 1
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            haptics.heavyAction()
                                            viewModel.stopRingingAlert()
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.error,
                                            contentColor = MaterialTheme.colorScheme.onError
                                        ),
                                        modifier = Modifier.testTag("stop_ringing_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.NotificationsOff,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Stop", maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                    }
                }
            }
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
