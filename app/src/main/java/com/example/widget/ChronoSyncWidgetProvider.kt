package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R

/**
 * Android Home Screen AppWidgetProvider that displays the active Multi-Timer live countdown
 * (via native Chronometer) or the next upcoming class/schedule slot.
 */
class ChronoSyncWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val snapshot = ChronoWidgetStore.loadSnapshot(context)
        for (appWidgetId in appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, appWidgetId, snapshot)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH_WIDGET) {
            updateAllWidgets(context)
        }
    }

    companion object {
        const val ACTION_REFRESH_WIDGET = "com.example.widget.ACTION_REFRESH_WIDGET"
        const val EXTRA_OPEN_TAB = "extra_widget_open_tab"

        fun updateAllWidgets(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext) ?: return
            val component = ComponentName(appContext, ChronoSyncWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            val snapshot = ChronoWidgetStore.loadSnapshot(appContext)
            for (id in ids) {
                updateSingleWidget(appContext, manager, id, snapshot)
            }
        }

        fun hasActiveWidgets(context: Context): Boolean {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext) ?: return false
            val component = ComponentName(appContext, ChronoSyncWidgetProvider::class.java)
            return manager.getAppWidgetIds(component).isNotEmpty()
        }

        fun isPinWidgetSupported(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
            val manager = AppWidgetManager.getInstance(context.applicationContext) ?: return false
            return manager.isRequestPinAppWidgetSupported
        }

        fun requestPinWidget(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext) ?: return false
            if (!manager.isRequestPinAppWidgetSupported) return false
            val provider = ComponentName(appContext, ChronoSyncWidgetProvider::class.java)
            return runCatching {
                manager.requestPinAppWidget(provider, null, null)
            }.getOrDefault(false)
        }

        private fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            snapshot: ChronoWidgetSnapshot
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_chronosync)

            // Badge styling & icon
            val isLive = snapshot.mode == WidgetDisplayMode.LIVE_TIMER
            views.setInt(
                R.id.widget_badge_container,
                "setBackgroundResource",
                if (isLive) R.drawable.widget_badge_pill_live else R.drawable.widget_badge_pill
            )
            views.setImageViewResource(
                R.id.widget_mode_icon,
                if (isLive || snapshot.mode == WidgetDisplayMode.PAUSED_TIMER) {
                    R.drawable.ic_notif_timer
                } else {
                    R.drawable.ic_notif_alarm
                }
            )
            views.setTextViewText(R.id.widget_badge_text, snapshot.badgeLabel)
            views.setTextViewText(R.id.widget_primary_title, snapshot.primaryTitle)
            views.setTextViewText(R.id.widget_secondary_subtitle, snapshot.secondarySubtitle)
            views.setTextViewText(R.id.widget_footer_text, snapshot.nextUpFooter)

            // Hero Time / Live Chronometer Countdown
            val targetEpoch = snapshot.countdownTargetEpochMillis
            val nowEpoch = System.currentTimeMillis()
            if (isLive && targetEpoch != null && targetEpoch > nowEpoch) {
                val remainingMs = (targetEpoch - nowEpoch).coerceAtLeast(0L)
                val baseElapsed = SystemClock.elapsedRealtime() + remainingMs
                views.setViewVisibility(R.id.widget_chronometer, View.VISIBLE)
                views.setViewVisibility(R.id.widget_static_time, View.GONE)
                views.setChronometer(R.id.widget_chronometer, baseElapsed, null, true)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    views.setChronometerCountDown(R.id.widget_chronometer, true)
                }
                views.setTextColor(R.id.widget_chronometer, 0xFFFBBF24.toInt())
            } else {
                views.setViewVisibility(R.id.widget_chronometer, View.GONE)
                views.setViewVisibility(R.id.widget_static_time, View.VISIBLE)
                val fallbackTime = if (isLive && targetEpoch != null && targetEpoch <= nowEpoch) {
                    "00:00"
                } else {
                    snapshot.staticTimeDisplay
                }
                views.setTextViewText(R.id.widget_static_time, fallbackTime)
                val accentTextColor = when (snapshot.mode) {
                    WidgetDisplayMode.LIVE_TIMER, WidgetDisplayMode.PAUSED_TIMER -> 0xFFFBBF24.toInt()
                    WidgetDisplayMode.UPCOMING_CLASS -> 0xFF38BDF8.toInt()
                    WidgetDisplayMode.EMPTY -> 0xFF94A3B8.toInt()
                }
                views.setTextColor(R.id.widget_static_time, accentTextColor)
            }

            // Quick action button label & destination
            val quickButtonTab = if (snapshot.openTabKey == ChronoWidgetSnapshot.TAB_CLOCK) {
                ChronoWidgetSnapshot.TAB_SCHEDULES
            } else {
                ChronoWidgetSnapshot.TAB_CLOCK
            }
            val quickButtonLabel = if (quickButtonTab == ChronoWidgetSnapshot.TAB_CLOCK) "Timers" else "Classes"
            views.setTextViewText(R.id.widget_quick_timer_button, quickButtonLabel)

            // Main card click -> opens relevant tab in MainActivity
            val openMainIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_OPEN_TAB, snapshot.openTabKey)
            }
            val openMainPending = PendingIntent.getActivity(
                context,
                appWidgetId * 10 + 1,
                openMainIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openMainPending)

            // Quick button click -> opens opposite tab (Timers / Classes)
            val openQuickIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_OPEN_TAB, quickButtonTab)
            }
            val openQuickPending = PendingIntent.getActivity(
                context,
                appWidgetId * 10 + 2,
                openQuickIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_quick_timer_button, openQuickPending)

            // Refresh icon click -> immediately re-renders widget
            val refreshIntent = Intent(context, ChronoSyncWidgetProvider::class.java).apply {
                action = ACTION_REFRESH_WIDGET
            }
            val refreshPending = PendingIntent.getBroadcast(
                context,
                appWidgetId * 10 + 3,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_refresh_button, refreshPending)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
