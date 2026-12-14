package com.example

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.app.NotificationManagerCompat
import androidx.credentials.CredentialManager
import androidx.compose.runtime.mutableStateOf
import com.example.alarm.AlarmAlertActivity
import com.example.alarm.ChronoAlarmReceiver
import com.example.alarm.TimerAlertController
import com.example.firebase.GoogleSignInClient
import com.example.firebase.configureAppCheck
import com.example.ui.ChronoSyncRootApp
import com.example.widget.ChronoSyncWidgetProvider

class MainActivity : ComponentActivity() {
    private lateinit var signInClient: GoogleSignInClient
    private val widgetRequestedTabState = mutableStateOf<String?>(null)
    private var lastAlertDismissKeyTimeMs: Long = 0L
    private var lastAlertDismissKeyCode: Int = KeyEvent.KEYCODE_UNKNOWN

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        TimerAlertController.initPreferences(this)

        // Immediately stop any active alarm/timer ringtone & vibration if opened from the alert notification
        handleAlertStopIntent(intent)
        handleWidgetOpenTabIntent(intent)

        // STEP 1: Configure Firebase App Check with launch intent BEFORE any UI or Firebase calls
        configureAppCheck(this, intent)

        // STEP 2: Configure Activity-scoped Google Sign-In client with CredentialManager & Web Client ID
        val webClientId = try {
            getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            ""
        }
        signInClient = GoogleSignInClient(
            activity = this,
            credentialManager = CredentialManager.create(this),
            serverClientId = webClientId
        )

        // STEP 3: Enable edge-to-edge display and ensure alarm notification channel exists
        enableEdgeToEdge()
        ChronoAlarmReceiver.ensureChannel(this)

        // STEP 4: Render auth-gated ChronoSync UI with configured SignInClient
        setContent {
            ChronoSyncRootApp(
                signInClient = signInClient,
                requestedTab = widgetRequestedTabState.value,
                onConsumeRequestedTab = { widgetRequestedTabState.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAlertStopIntent(intent)
        handleWidgetOpenTabIntent(intent)
    }

    private fun handleWidgetOpenTabIntent(intent: Intent?) {
        val tab = intent?.getStringExtra(ChronoSyncWidgetProvider.EXTRA_OPEN_TAB)
        if (!tab.isNullOrBlank()) {
            widgetRequestedTabState.value = tab
            intent.removeExtra(ChronoSyncWidgetProvider.EXTRA_OPEN_TAB)
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (TimerAlertController.isHardwareButtonDismissEnabled(this) &&
            AlarmAlertActivity.isAlertCancelKeyCode(event.keyCode)
        ) {
            val activeAlert = TimerAlertController.ringingState.value
            if (event.action == KeyEvent.ACTION_DOWN && activeAlert != null) {
                if (event.repeatCount == 0) {
                    lastAlertDismissKeyTimeMs = System.currentTimeMillis()
                    lastAlertDismissKeyCode = event.keyCode
                    TimerAlertController.stopRinging(
                        context = this,
                        cancelNotification = true,
                        stopService = true
                    )
                }
                return true
            }
            if (event.action == KeyEvent.ACTION_UP &&
                event.keyCode == lastAlertDismissKeyCode &&
                (System.currentTimeMillis() - lastAlertDismissKeyTimeMs) < 1_000L
            ) {
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun handleAlertStopIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(ChronoAlarmReceiver.EXTRA_STOP_RINGING_ON_OPEN, false) == true) {
            val notificationId = intent.getIntExtra(ChronoAlarmReceiver.EXTRA_NOTIFICATION_ID, 0)
            intent.removeExtra(ChronoAlarmReceiver.EXTRA_STOP_RINGING_ON_OPEN)
            TimerAlertController.stopRinging(
                context = this,
                cancelNotification = true,
                stopService = true
            )
            if (notificationId != 0) {
                try {
                    NotificationManagerCompat.from(this).cancel(notificationId)
                } catch (_: Exception) {
                    // Ignore
                }
            }
        }
    }
}
