package com.example.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/**
 * Semantic haptic feedback wrapper around Android's native [View.performHapticFeedback].
 * Honors system touch-feedback preferences and requires no extra permissions.
 */
class ChronoHaptics(private val view: View) {

    /** Crisp confirmation pulse for saving items, starting timers, applying suggestions, or copying. */
    fun confirm() {
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        }
        view.performHapticFeedback(constant)
    }

    /** Tactile on/off detent for switches, checkmarks, pause/resume, and theme toggling. */
    fun toggle(isOn: Boolean) {
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (isOn) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.TOGGLE_OFF
        } else {
            if (isOn) HapticFeedbackConstants.CLOCK_TICK else HapticFeedbackConstants.KEYBOARD_TAP
        }
        view.performHapticFeedback(constant)
    }

    /** Subtle mechanical tick for step adjustments, reordering, tab switches, and filter chips. */
    fun tick() {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    /** Distinct tactile feedback for destructive actions like deleting items or clearing lists. */
    fun heavyAction() {
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.REJECT
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        view.performHapticFeedback(constant)
    }
}

@Composable
fun rememberChronoHaptics(): ChronoHaptics {
    val view = LocalView.current
    return remember(view) { ChronoHaptics(view) }
}
