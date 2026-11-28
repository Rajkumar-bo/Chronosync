package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.alarm.ChronoAlarmReceiver
import com.example.firebase.configureAppCheck
import com.example.ui.ChronoSyncRootApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent BEFORE any UI or Firebase calls
        configureAppCheck(this, intent)

        // STEP 2: Enable edge-to-edge display and ensure alarm notification channel exists
        enableEdgeToEdge()
        ChronoAlarmReceiver.ensureChannel(this)

        // STEP 3: Render auth-gated ChronoSync UI
        setContent {
            ChronoSyncRootApp()
        }
    }
}
