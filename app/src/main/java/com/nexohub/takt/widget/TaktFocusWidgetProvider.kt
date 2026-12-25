package com.nexohub.takt.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast
import com.nexohub.takt.MainActivity
import com.nexohub.takt.R
import com.nexohub.takt.data.TaktRepository
import java.util.Locale

class TaktFocusWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) updateWidget(context, appWidgetManager, id)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val prefs = context.getSharedPreferences(TaktWidgetProvider.PREFS_NAME, Context.MODE_PRIVATE)
        val repo = TaktRepository(context)
        val state = repo.loadState()
        val totalSec = state.settings.pomoDurationMinutes.coerceAtLeast(1) * 60
        val now = System.currentTimeMillis()

        when (intent.action) {
            ACTION_START -> {
                val active = prefs.getBoolean(KEY_ACTIVE, false)
                val remSec = if (active) prefs.getInt(KEY_REMAINING_SEC, totalSec).coerceAtLeast(1) else totalSec
                val endEpoch = now + remSec * 1000L
                prefs.edit()
                    .putBoolean(KEY_ACTIVE, true)
                    .putBoolean(KEY_RUNNING, true)
                    .putInt(KEY_REMAINING_SEC, remSec)
                    .putLong(KEY_END_EPOCH, endEpoch)
                    .apply()
                scheduleTick(context)
                refreshAllFocus(context)
            }
            ACTION_PAUSE -> {
                val running = prefs.getBoolean(KEY_RUNNING, false)
                if (running) {
                    val endEpoch = prefs.getLong(KEY_END_EPOCH, now)
                    val remSec = ((endEpoch - now) / 1000L).toInt().coerceAtLeast(0)
                    cancelTick(context)
                    prefs.edit()
                        .putBoolean(KEY_RUNNING, false)
                        .putInt(KEY_REMAINING_SEC, remSec)
                        .apply()
                } else {
                    val remSec = prefs.getInt(KEY_REMAINING_SEC, totalSec).coerceAtLeast(1)
                    prefs.edit()
                        .putBoolean(KEY_RUNNING, true)
                        .putLong(KEY_END_EPOCH, now + remSec * 1000L)
                        .apply()
                    scheduleTick(context)
                }
                refreshAllFocus(context)
            }
            ACTION_STOP -> {
                val active = prefs.getBoolean(KEY_ACTIVE, false)
                val running = prefs.getBoolean(KEY_RUNNING, false)
                val remSec = if (running) {
                    ((prefs.getLong(KEY_END_EPOCH, now) - now) / 1000L).toInt().coerceAtLeast(0)
                } else {
                    prefs.getInt(KEY_REMAINING_SEC, totalSec)
                }
                if (active) {
                    val elapsedMin = ((totalSec - remSec) / 60).coerceAtLeast(0)
                    if (elapsedMin > 0) {
                        repo.saveState(state.copy(focusMinutesToday = state.focusMinutesToday + elapsedMin))
                    }
                }
                cancelTick(context)
                prefs.edit()
                    .putBoolean(KEY_ACTIVE, false)
                    .putBoolean(KEY_RUNNING, false)
                    .putInt(KEY_REMAINING_SEC, totalSec)
                    .putLong(KEY_END_EPOCH, 0L)
                    .apply()
                refreshAllFocus(context)
            }
            ACTION_TICK -> {
                if (!prefs.getBoolean(KEY_RUNNING, false)) return
                val endEpoch = prefs.getLong(KEY_END_EPOCH, now)
                val remSec = ((endEpoch - now) / 1000L).toInt()
                if (remSec <= 0) {
                    cancelTick(context)
                    val doneMin = state.settings.pomoDurationMinutes.coerceAtLeast(1)
                    repo.saveState(state.copy(focusMinutesToday = state.focusMinutesToday + doneMin))
                    prefs.edit()
                        .putBoolean(KEY_ACTIVE, false)
                        .putBoolean(KEY_RUNNING, false)
                        .putInt(KEY_REMAINING_SEC, totalSec)
                        .putLong(KEY_END_EPOCH, 0L)
                        .apply()
                    Toast.makeText(context, "Focus session completed!", Toast.LENGTH_SHORT).show()
                } else {
                    prefs.edit().putInt(KEY_REMAINING_SEC, remSec).apply()
                    scheduleTick(context)
                }
                refreshAllFocus(context)
            }
        }
    }

    companion object {
        const val ACTION_START = "com.nexohub.takt.FOCUS_START"
        const val ACTION_PAUSE = "com.nexohub.takt.FOCUS_PAUSE"
        const val ACTION_STOP = "com.nexohub.takt.FOCUS_STOP"
        const val ACTION_TICK = "com.nexohub.takt.FOCUS_TICK"

        private const val KEY_ACTIVE = "focus_w_active"
        private const val KEY_RUNNING = "focus_w_running"
        private const val KEY_REMAINING_SEC = "focus_w_rem_sec"
        private const val KEY_END_EPOCH = "focus_w_end_epoch"
        private const val TICK_REQ_CODE = 9901

        private fun tickPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, TaktFocusWidgetProvider::class.java).apply { action = ACTION_TICK }
            return PendingIntent.getBroadcast(
                context, TICK_REQ_CODE, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun scheduleTick(context: Context) {
            runCatching {
                val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                am.set(AlarmManager.RTC, System.currentTimeMillis() + 1000L, tickPendingIntent(context))
            }
        }

        private fun cancelTick(context: Context) {
            runCatching {
                val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                am.cancel(tickPendingIntent(context))
            }
        }

        private fun refreshAllFocus(context: Context) {
            runCatching {
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(ComponentName(context, TaktFocusWidgetProvider::class.java))
                ids.forEach { updateWidget(context, mgr, it) }
            }
        }

        private fun formatTimer(sec: Int): String {
            val safe = sec.coerceAtLeast(0)
            val m = safe / 60
            val s = safe % 60
            return String.format(Locale.US, "%02d:%02d", m, s)
        }

        fun updateWidget(context: Context, mgr: AppWidgetManager, widgetId: Int) {
            runCatching {
                val repo = TaktRepository(context)
                val prefs = context.getSharedPreferences(TaktWidgetProvider.PREFS_NAME, Context.MODE_PRIVATE)
                val state = repo.loadState()
                val theme = repo.getWidgetTheme(widgetId)
                val opacity = repo.getWidgetOpacity(widgetId)
                val isLight = theme == "Light"

                val views = RemoteViews(context.packageName, R.layout.widget_focus)
                TaktWidgetProvider.applyOpacityBg(views, R.id.focus_widget_bg_img, theme, opacity)
                val textColor = if (isLight) Color.rgb(17, 13, 29) else Color.rgb(250, 248, 255)

                val active = prefs.getBoolean(KEY_ACTIVE, false)
                val running = prefs.getBoolean(KEY_RUNNING, false)
                val totalSec = state.settings.pomoDurationMinutes.coerceAtLeast(1) * 60
                val remSec = if (running) {
                    ((prefs.getLong(KEY_END_EPOCH, System.currentTimeMillis()) - System.currentTimeMillis()) / 1000L)
                        .toInt().coerceAtLeast(0)
                } else {
                    prefs.getInt(KEY_REMAINING_SEC, totalSec)
                }

                if (!active) {
                    views.setViewVisibility(R.id.focus_idle_group, View.VISIBLE)
                    views.setViewVisibility(R.id.focus_running_group, View.GONE)
                    views.setTextViewText(R.id.focus_widget_today, "Today: ${state.focusMinutesToday}m")
                    views.setTextColor(R.id.focus_widget_today, textColor)

                    val startPi = PendingIntent.getBroadcast(
                        context, widgetId * 100 + 31,
                        Intent(context, TaktFocusWidgetProvider::class.java).apply { action = ACTION_START },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    val openPi = PendingIntent.getActivity(
                        context, widgetId * 100 + 30,
                        Intent(context, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            putExtra(TaktWidgetProvider.EXTRA_OPEN_TAB, "FOCUS")
                        },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(R.id.focus_widget_start, startPi)
                    views.setOnClickPendingIntent(R.id.focus_widget_logo, openPi)
                } else {
                    views.setViewVisibility(R.id.focus_idle_group, View.GONE)
                    views.setViewVisibility(R.id.focus_running_group, View.VISIBLE)
                    views.setTextViewText(R.id.focus_widget_status, if (running) "Focusing" else "Paused")
                    views.setTextViewText(R.id.focus_widget_timer, formatTimer(remSec))
                    views.setTextColor(R.id.focus_widget_timer, textColor)
                    views.setTextViewText(R.id.focus_widget_pause, if (running) "||" else "▶")

                    val pausePi = PendingIntent.getBroadcast(
                        context, widgetId * 100 + 32,
                        Intent(context, TaktFocusWidgetProvider::class.java).apply { action = ACTION_PAUSE },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    val stopPi = PendingIntent.getBroadcast(
                        context, widgetId * 100 + 33,
                        Intent(context, TaktFocusWidgetProvider::class.java).apply { action = ACTION_STOP },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(R.id.focus_widget_pause, pausePi)
                    views.setOnClickPendingIntent(R.id.focus_widget_stop, stopPi)
                }

                mgr.updateAppWidget(widgetId, views)
            }
        }
    }
}
