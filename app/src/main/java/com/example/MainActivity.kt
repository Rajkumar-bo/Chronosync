package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.credentials.CredentialManager
import com.example.alarm.ChronoAlarmReceiver
import com.example.firebase.GoogleSignInClient
import com.example.firebase.configureAppCheck
import com.example.ui.ChronoSyncRootApp

class MainActivity : ComponentActivity() {
    private lateinit var signInClient: GoogleSignInClient

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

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
            ChronoSyncRootApp(signInClient = signInClient)
        }
    }
}
