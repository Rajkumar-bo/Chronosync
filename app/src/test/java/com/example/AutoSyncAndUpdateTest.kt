package com.example

import com.example.updater.AutoSyncAndUpdatePreferences
import com.example.updater.DevUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoSyncAndUpdateTest {

    @Test
    fun normalizesIntervalsAndFormatsReadableLabels() {
        assertEquals(1, AutoSyncAndUpdatePreferences.normalizeCloudSyncInterval(0))
        assertEquals(5, AutoSyncAndUpdatePreferences.normalizeCloudSyncInterval(5))
        assertEquals(60, AutoSyncAndUpdatePreferences.normalizeCloudSyncInterval(120))

        assertEquals(5, AutoSyncAndUpdatePreferences.normalizeGitHubInterval(1))
        assertEquals(30, AutoSyncAndUpdatePreferences.normalizeGitHubInterval(30))
        assertEquals(360, AutoSyncAndUpdatePreferences.normalizeGitHubInterval(360))
        assertEquals(720, AutoSyncAndUpdatePreferences.normalizeGitHubInterval(999))

        assertEquals("5m", AutoSyncAndUpdatePreferences.formatIntervalLabel(5))
        assertEquals("1h", AutoSyncAndUpdatePreferences.formatIntervalLabel(60))
        assertEquals("6h", AutoSyncAndUpdatePreferences.formatIntervalLabel(360))
    }

    @Test
    fun gatesAutoCheckProperlyByIntervalAndToggle() {
        val now = 1_700_000_000_000L
        assertFalse(
            AutoSyncAndUpdatePreferences.shouldAutoCheckNow(
                autoCheckEnabled = false,
                lastCheckedAtMillis = 0L,
                intervalMinutes = 30,
                nowMillis = now
            )
        )
        assertTrue(
            AutoSyncAndUpdatePreferences.shouldAutoCheckNow(
                autoCheckEnabled = true,
                lastCheckedAtMillis = 0L,
                intervalMinutes = 30,
                nowMillis = now
            )
        )
        assertFalse(
            AutoSyncAndUpdatePreferences.shouldAutoCheckNow(
                autoCheckEnabled = true,
                lastCheckedAtMillis = now - 10 * 60_000L,
                intervalMinutes = 30,
                nowMillis = now
            )
        )
        assertTrue(
            AutoSyncAndUpdatePreferences.shouldAutoCheckNow(
                autoCheckEnabled = true,
                lastCheckedAtMillis = now - 31 * 60_000L,
                intervalMinutes = 30,
                nowMillis = now
            )
        )
    }

    @Test
    fun detectsAvailableUpdatesByVersionCode() {
        assertTrue(AutoSyncAndUpdatePreferences.isUpdateAvailable(localVersionCode = 1, remoteVersionCode = 2))
        assertFalse(AutoSyncAndUpdatePreferences.isUpdateAvailable(localVersionCode = 5, remoteVersionCode = 5))
        assertFalse(AutoSyncAndUpdatePreferences.isUpdateAvailable(localVersionCode = 5, remoteVersionCode = 0))
    }

    @Test
    fun parsesRemoteBuildAndGitHubWorkflowRunJson() {
        val build = DevUpdater.parseRemoteBuildJson(
            """{"versionCode":42,"versionName":"dev-a1b2c3d","commitSha":"a1b2c3d","assetName":"ChronoSync-latest.apk"}"""
        )
        assertNotNull(build)
        assertEquals(42, build?.versionCode)
        assertEquals("dev-a1b2c3d", build?.versionName)
        assertEquals("ChronoSync-latest.apk", build?.assetName)

        val run = DevUpdater.parseLatestWorkflowRunJson(
            """
            {
              "workflow_runs": [
                {
                  "run_number": 18,
                  "status": "completed",
                  "conclusion": "success",
                  "head_sha": "abcdef1234567890",
                  "html_url": "https://github.com/Rajkumar-bo/Chronosync/actions/runs/999",
                  "updated_at": "2026-12-13T08:00:00Z"
                }
              ]
            }
            """.trimIndent()
        )
        assertNotNull(run)
        assertEquals(18, run?.runNumber)
        assertEquals("Workflow #18 • Build passed (abcdef1)", run?.displayLabel())

        assertNull(DevUpdater.parseLatestWorkflowRunJson("""{"workflow_runs":[]}"""))
    }
}
