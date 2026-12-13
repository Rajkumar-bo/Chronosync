package com.example.alarm

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainActivity
import com.example.ui.ThreeDAmbientStage
import com.example.ui.threeDDepthCard
import com.example.ui.theme.ChronoSyncTheme
import com.example.ui.theme.ThemePreferenceCache

/**
 * Full-screen / lock-screen alert popup launched immediately when an alarm or timer fires
 * (via notification fullScreenIntent) so users can cancel with a single tap or hardware
 * Volume Down click without pulling down the notification shade.
 */
class AlarmAlertActivity : ComponentActivity() {

    private var lastHandledKeyTimeMs: Long = 0L
    private var lastHandledKeyCode: Int = KeyEvent.KEYCODE_UNKNOWN

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureLockScreenDisplay()
        enableEdgeToEdge()
        TimerAlertController.initPreferences(this)

        val extraAlertId = intent?.getStringExtra(EXTRA_ALERT_ID).orEmpty()
        val extraTitle = intent?.getStringExtra(EXTRA_TITLE).orEmpty()
        val extraBody = intent?.getStringExtra(EXTRA_BODY).orEmpty()
        val extraIsTimer = intent?.getBooleanExtra(EXTRA_IS_TIMER, true) ?: true
        val extraNotificationId = intent?.getIntExtra(EXTRA_NOTIFICATION_ID, 0) ?: 0

        setContent {
            val isDarkTheme = ThemePreferenceCache.loadDarkTheme(this, fallback = true)
            val ringingState by TimerAlertController.ringingState.collectAsStateWithLifecycle()
            val hardwareDismissEnabled by TimerAlertController.hardwareButtonDismissEnabled.collectAsStateWithLifecycle()

            LaunchedEffect(ringingState) {
                if (ringingState == null) {
                    finish()
                }
            }

            ChronoSyncTheme(darkTheme = isDarkTheme) {
                val active = ringingState
                val displayTitle = active?.notificationTitle?.takeIf { it.isNotBlank() }
                    ?: extraTitle.takeIf { it.isNotBlank() }
                    ?: when {
                        active?.isTimer == true && active.alertId.startsWith("start_") -> "Timer Started!"
                        active?.isTimer == true -> "Timer Finished!"
                        else -> "ChronoSync Alarm"
                    }
                val displayBody = active?.label?.takeIf { it.isNotBlank() }
                    ?: extraBody.takeIf { it.isNotBlank() }
                    ?: "Scheduled alert active"
                val isTimer = active?.isTimer ?: extraIsTimer
                val isAudioRinging = active?.isAudioRinging ?: true

                AlarmAlertScreen(
                    title = displayTitle,
                    label = displayBody,
                    isTimer = isTimer,
                    isAudioRinging = isAudioRinging,
                    hardwareDismissEnabled = hardwareDismissEnabled,
                    onStopAndDismiss = {
                        dismissAndClose(extraNotificationId, active?.notificationId)
                    },
                    onOpenChronoSync = {
                        dismissAndClose(extraNotificationId, active?.notificationId)
                        startActivity(
                            Intent(this@AlarmAlertActivity, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            }
                        )
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (TimerAlertController.isHardwareButtonDismissEnabled(this) &&
            isAlertCancelKeyCode(event.keyCode)
        ) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (event.repeatCount == 0) {
                    lastHandledKeyTimeMs = System.currentTimeMillis()
                    lastHandledKeyCode = event.keyCode
                    val notifId = intent?.getIntExtra(EXTRA_NOTIFICATION_ID, 0) ?: 0
                    dismissAndClose(notifId, TimerAlertController.ringingState.value?.notificationId)
                }
                return true
            }
            if (event.action == KeyEvent.ACTION_UP &&
                event.keyCode == lastHandledKeyCode &&
                (System.currentTimeMillis() - lastHandledKeyTimeMs) < 1_000L
            ) {
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun dismissAndClose(extraNotificationId: Int, activeNotificationId: Int?) {
        TimerAlertController.stopRinging(
            context = this,
            cancelNotification = true,
            stopService = true
        )
        listOfNotNull(
            extraNotificationId.takeIf { it != 0 },
            activeNotificationId?.takeIf { it != 0 }
        ).distinct().forEach { id ->
            try {
                NotificationManagerCompat.from(this).cancel(id)
            } catch (_: Exception) {
                // Ignore
            }
        }
        finish()
    }

    private fun configureLockScreenDisplay() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            keyguardManager?.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    companion object {
        const val EXTRA_ALERT_ID = "extra_full_alert_id"
        const val EXTRA_TITLE = "extra_full_alert_title"
        const val EXTRA_BODY = "extra_full_alert_body"
        const val EXTRA_IS_TIMER = "extra_full_alert_is_timer"
        const val EXTRA_NOTIFICATION_ID = "extra_full_alert_notif_id"

        fun isAlertCancelKeyCode(keyCode: Int): Boolean = when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_MUTE,
            KeyEvent.KEYCODE_HEADSETHOOK,
            KeyEvent.KEYCODE_CAMERA -> true
            else -> false
        }
    }
}

@Composable
private fun AlarmAlertScreen(
    title: String,
    label: String,
    isTimer: Boolean,
    isAudioRinging: Boolean,
    hardwareDismissEnabled: Boolean,
    onStopAndDismiss: () -> Unit,
    onOpenChronoSync: () -> Unit
) {
    val pulseTransition = rememberInfiniteTransition(label = "alert_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isAudioRinging) 1.12f else 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    val accent = if (isTimer) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        ThreeDAmbientStage(
            accentColor = accent,
            darkTheme = true,
            modifier = Modifier.fillMaxSize()
        )
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
            modifier = Modifier
                .padding(24.dp)
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .threeDDepthCard(
                    accentColor = if (isAudioRinging) MaterialTheme.colorScheme.error else accent,
                    cornerRadius = 28.dp,
                    elevation = 18.dp,
                    floating = true,
                    specularSweep = true
                )
                .border(1.5.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(28.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isAudioRinging) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        accent.copy(alpha = 0.18f)
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            tint = if (isAudioRinging) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                accent
                            },
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isAudioRinging) "ALERT RINGING" else "PINNED UNTIL DISMISSED",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isAudioRinging) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                accent
                            }
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .scale(pulseScale)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.18f))
                        .border(2.dp, accent.copy(alpha = 0.65f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isTimer) Icons.Filled.Timer else Icons.Filled.Alarm,
                        contentDescription = if (isTimer) "Timer alert" else "Alarm alert",
                        tint = accent,
                        modifier = Modifier.size(44.dp)
                    )
                }

                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )

                if (hardwareDismissEnabled) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeDown,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Press Volume Down anytime to stop & dismiss",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                Button(
                    onClick = onStopAndDismiss,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .testTag("full_screen_stop_dismiss_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.NotificationsOff,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = if (isAudioRinging) "Stop & Dismiss" else "Remove From Screen",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = onOpenChronoSync,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("full_screen_open_app_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Open ChronoSync")
                }
            }
        }
    }
}
