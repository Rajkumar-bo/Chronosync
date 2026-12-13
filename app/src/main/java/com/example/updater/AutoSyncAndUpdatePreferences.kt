package com.example.updater

import android.content.Context

/**
 * Local device preferences for continuous Google Cloud Auto-Sync intervals and
 * automatic GitHub Actions workflow update checking.
 * Stored in SharedPreferences so Firestore AppPreferences schema stays untouched.
 */
object AutoSyncAndUpdatePreferences {
    private const val PREFS_NAME = "chronosync_auto_sync_update_prefs"

    private const val KEY_CLOUD_SYNC_INTERVAL_MIN = "cloud_sync_interval_minutes"
    private const val KEY_PENDING_SYNC_AFTER_SIGNIN = "pending_cloud_sync_after_signin"

    private const val KEY_GITHUB_AUTO_CHECK = "github_auto_check_enabled"
    private const val KEY_GITHUB_INTERVAL_MIN = "github_check_interval_minutes"
    private const val KEY_GITHUB_LAST_CHECKED_MS = "github_last_checked_ms"
    private const val KEY_GITHUB_DISMISSED_VERSION = "github_dismissed_version_code"

    const val DEFAULT_CLOUD_SYNC_INTERVAL_MINUTES = 5
    val CLOUD_SYNC_INTERVAL_OPTIONS = listOf(1, 5, 15, 30)

    const val DEFAULT_GITHUB_CHECK_INTERVAL_MINUTES = 30
    val GITHUB_CHECK_INTERVAL_OPTIONS = listOf(15, 30, 60, 360)

    fun normalizeCloudSyncInterval(minutes: Int): Int = when {
        minutes in CLOUD_SYNC_INTERVAL_OPTIONS -> minutes
        minutes <= 1 -> 1
        minutes >= 60 -> 60
        else -> minutes.coerceIn(1, 60)
    }

    fun normalizeGitHubInterval(minutes: Int): Int = when {
        minutes in GITHUB_CHECK_INTERVAL_OPTIONS -> minutes
        minutes <= 5 -> 5
        minutes >= 720 -> 720
        else -> minutes.coerceIn(5, 720)
    }

    fun formatIntervalLabel(minutes: Int): String = when {
        minutes < 60 -> "${minutes}m"
        minutes % 60 == 0 -> "${minutes / 60}h"
        else -> "${minutes / 60}h ${minutes % 60}m"
    }

    fun shouldAutoCheckNow(
        autoCheckEnabled: Boolean,
        lastCheckedAtMillis: Long,
        intervalMinutes: Int,
        nowMillis: Long
    ): Boolean {
        if (!autoCheckEnabled) return false
        if (lastCheckedAtMillis <= 0L) return true
        val elapsedMs = (nowMillis - lastCheckedAtMillis).coerceAtLeast(0L)
        val intervalMs = normalizeGitHubInterval(intervalMinutes) * 60_000L
        return elapsedMs >= intervalMs
    }

    fun isUpdateAvailable(localVersionCode: Int, remoteVersionCode: Int): Boolean {
        return remoteVersionCode > 0 && remoteVersionCode > localVersionCode
    }

    fun loadCloudSyncIntervalMinutes(context: Context): Int {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return normalizeCloudSyncInterval(
            prefs.getInt(KEY_CLOUD_SYNC_INTERVAL_MIN, DEFAULT_CLOUD_SYNC_INTERVAL_MINUTES)
        )
    }

    fun saveCloudSyncIntervalMinutes(context: Context, minutes: Int) {
        val normalized = normalizeCloudSyncInterval(minutes)
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_CLOUD_SYNC_INTERVAL_MIN, normalized)
            .apply()
    }

    fun setPendingEnableSyncAfterSignIn(context: Context, pending: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PENDING_SYNC_AFTER_SIGNIN, pending)
            .apply()
    }

    fun consumePendingEnableSyncAfterSignIn(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val pending = prefs.getBoolean(KEY_PENDING_SYNC_AFTER_SIGNIN, false)
        if (pending) {
            prefs.edit().putBoolean(KEY_PENDING_SYNC_AFTER_SIGNIN, false).apply()
        }
        return pending
    }

    fun loadGitHubAutoCheckEnabled(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_GITHUB_AUTO_CHECK, true)
    }

    fun saveGitHubAutoCheckEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_GITHUB_AUTO_CHECK, enabled)
            .apply()
    }

    fun loadGitHubCheckIntervalMinutes(context: Context): Int {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return normalizeGitHubInterval(
            prefs.getInt(KEY_GITHUB_INTERVAL_MIN, DEFAULT_GITHUB_CHECK_INTERVAL_MINUTES)
        )
    }

    fun saveGitHubCheckIntervalMinutes(context: Context, minutes: Int) {
        val normalized = normalizeGitHubInterval(minutes)
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_GITHUB_INTERVAL_MIN, normalized)
            .apply()
    }

    fun loadGitHubLastCheckedAt(context: Context): Long {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getLong(KEY_GITHUB_LAST_CHECKED_MS, 0L)
    }

    fun saveGitHubLastCheckedAt(context: Context, timestampMillis: Long) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_GITHUB_LAST_CHECKED_MS, timestampMillis)
            .apply()
    }

    fun loadDismissedUpdateVersionCode(context: Context): Int {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_GITHUB_DISMISSED_VERSION, 0)
    }

    fun saveDismissedUpdateVersionCode(context: Context, versionCode: Int) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_GITHUB_DISMISSED_VERSION, versionCode)
            .apply()
    }
}
