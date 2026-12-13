package com.example

import android.view.KeyEvent
import com.example.alarm.AlarmAlertActivity
import com.example.alarm.RingingAlertState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertQuickDismissTest {

    @Test
    fun hardwareVolumeAndMediaKeysCancelAlerts() {
        assertTrue(AlarmAlertActivity.isAlertCancelKeyCode(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertTrue(AlarmAlertActivity.isAlertCancelKeyCode(KeyEvent.KEYCODE_VOLUME_UP))
        assertTrue(AlarmAlertActivity.isAlertCancelKeyCode(KeyEvent.KEYCODE_VOLUME_MUTE))
        assertTrue(AlarmAlertActivity.isAlertCancelKeyCode(KeyEvent.KEYCODE_HEADSETHOOK))
        assertTrue(AlarmAlertActivity.isAlertCancelKeyCode(KeyEvent.KEYCODE_CAMERA))
    }

    @Test
    fun regularNavigationKeysDoNotUnexpectedlyDismissAlerts() {
        assertFalse(AlarmAlertActivity.isAlertCancelKeyCode(KeyEvent.KEYCODE_BACK))
        assertFalse(AlarmAlertActivity.isAlertCancelKeyCode(KeyEvent.KEYCODE_HOME))
        assertFalse(AlarmAlertActivity.isAlertCancelKeyCode(KeyEvent.KEYCODE_A))
        assertFalse(AlarmAlertActivity.isAlertCancelKeyCode(KeyEvent.KEYCODE_UNKNOWN))
    }

    @Test
    fun ringingAlertStateSupportsPinnedPostSilenceMode() {
        val ringing = RingingAlertState(
            alertId = "start_morning_1",
            label = "Morning Study",
            isTimer = true,
            notificationId = 42,
            startedAtMillis = 1_000L,
            notificationTitle = "Timer Started • 7:00 AM",
            notificationBody = "Morning Study started now"
        )
        assertTrue(ringing.isAudioRinging)

        val pinned = ringing.copy(isAudioRinging = false)
        assertFalse(pinned.isAudioRinging)
        assertEquals("start_morning_1", pinned.alertId)
        assertEquals(42, pinned.notificationId)
    }
}
