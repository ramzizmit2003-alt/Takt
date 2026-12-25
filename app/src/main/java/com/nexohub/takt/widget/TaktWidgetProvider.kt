package com.nexohub.takt.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.view.View
import android.widget.RemoteViews
import com.nexohub.takt.MainActivity
import com.nexohub.takt.R
import com.nexohub.takt.data.TaktDates
import com.nexohub.takt.data.TaktRepository

class TaktWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (id in appWidgetIds) {
            updateWidget(context, appWidgetManager, id)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val repo = TaktRepository(context)
        when (intent.action) {
            ACTION_PREV_WEEK -> if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                repo.setWidgetWeekOffset(widgetId, repo.getWidgetWeekOffset(widgetId) - 1)
                updateWidget(context, AppWidgetManager.getInstance(context), widgetId)
            }
            ACTION_NEXT_WEEK -> if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                repo.setWidgetWeekOffset(widgetId, repo.getWidgetWeekOffset(widgetId) + 1)
                updateWidget(context, AppWidgetManager.getInstance(context), widgetId)
            }
            ACTION_TOGGLE_TASK -> {
                val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: return
                val state = repo.loadState()
                val updated = state.copy(
                    tasks = state.tasks.map { if (it.id == taskId) it.copy(completed = !it.completed) else it }
                )
                repo.saveState(updated)
                refreshAll(context)
            }
        }
    }

    companion object {
        const val EXTRA_QUICK_ADD = "com.nexohub.takt.EXTRA_QUICK_ADD"
        const val EXTRA_OPEN_TAB = "com.nexohub.takt.EXTRA_OPEN_TAB"
        const val ACTION_PREV_WEEK = "com.nexohub.takt.WIDGET_PREV_WEEK"
        const val ACTION_NEXT_WEEK = "com.nexohub.takt.WIDGET_NEXT_WEEK"
        const val ACTION_TOGGLE_TASK = "com.nexohub.takt.WIDGET_TOGGLE_TASK"
        const val EXTRA_TASK_ID = "task_id"

        fun applyOpacityBg(views: RemoteViews, rootId: Int, theme: String, opacityPercent: Int) {
            val alpha = ((opacityPercent.coerceIn(0, 100) / 100f) * 255).toInt()
            val rgb = if (theme == "Light") Color.rgb(250, 248, 255) else Color.rgb(17, 13, 29)
            val argb = Color.argb(alpha, Color.red(rgb), Color.green(rgb), Color.blue(rgb))
            views.setInt(rootId, "setBackgroundColor", argb)
        }

        fun refreshAll(context: Context) {
            runCatching {
                val mgr = AppWidgetManager.getInstance(context)
                val weekIds = mgr.getAppWidgetIds(ComponentName(context, TaktWidgetProvider::class.java))
                weekIds.forEach { updateWidget(context, mgr, it) }
                val habitIds = mgr.getAppWidgetIds(ComponentName(context, TaktHabitWidgetProvider::class.java))
                habitIds.forEach { TaktHabitWidgetProvider.updateWidget(context, mgr, it) }
                val focusIds = mgr.getAppWidgetIds(ComponentName(context, TaktFocusWidgetProvider::class.java))
                focusIds.forEach { TaktFocusWidgetProvider.updateWidget(context, mgr, it) }
            }
        }

        fun updateWidget(context: Context, mgr: AppWidgetManager, widgetId: Int) {
            runCatching {
                val repo = TaktRepository(context)
                val state = repo.loadState()
                val offsetWeeks = repo.getWidgetWeekOffset(widgetId)
                val firstDay = state.settings.startDayOfWeek
                val theme = repo.getWidgetTheme(widgetId)
                val opacity = repo.getWidgetOpacity(widgetId)
                val isLight = theme == "Light"

                val views = RemoteViews(context.packageName, R.layout.widget_takt)
                applyOpacityBg(views, R.id.widget_root, theme, opacity)
                val textColor = if (isLight) Color.rgb(17, 13, 29) else Color.rgb(250, 248, 255)
                val subColor = if (isLight) Color.rgb(91, 76, 134) else Color.rgb(196, 181, 253)

                val pct = TaktDates.todayCompletionPercent(state.tasks)
                views.setTextViewText(R.id.widget_month, TaktDates.monthShortLabel(offsetWeeks, firstDay))
                views.setTextColor(R.id.widget_month, textColor)
                views.setTextViewText(R.id.widget_pct, "$pct%")
                views.setProgressBar(R.id.widget_progress, 100, pct, false)

                val todayIso = TaktDates.todayIso()
                val weekDays = TaktDates.weekDaysIso(offsetWeeks, firstDay)
                val strip = weekDays.joinToString("  ") { iso ->
                    val d = TaktDates.dayNumber(iso)
                    val s = TaktDates.shortDayName(iso).take(1)
                    if (iso == todayIso) "[$s$d]" else "$s$d"
                }
                views.setTextViewText(R.id.widget_week_strip, strip)
                views.setTextColor(R.id.widget_week_strip, subColor)

                val weekSet = weekDays.toSet()
                val upcoming = state.tasks
                    .filter { !it.wontDo && (it.dueDateIso.isBlank() || it.dueDateIso in weekSet) }
                    .sortedBy { it.completed }
                    .take(3)

                val rowIds = listOf(R.id.widget_task_1, R.id.widget_task_2, R.id.widget_task_3)
                for (i in rowIds.indices) {
                    val rid = rowIds[i]
                    if (i < upcoming.size) {
                        val t = upcoming[i]
                        val mark = if (t.completed) "☑ " else "☐ "
                        views.setTextViewText(rid, mark + t.title)
                        views.setTextColor(rid, if (t.completed) subColor else textColor)
                        views.setViewVisibility(rid, View.VISIBLE)
                        val toggleIntent = Intent(context, TaktWidgetProvider::class.java).apply {
                            action = ACTION_TOGGLE_TASK
                            putExtra(EXTRA_TASK_ID, t.id)
                            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                        }
                        val tpi = PendingIntent.getBroadcast(
                            context, widgetId * 100 + i + 10, toggleIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                        views.setOnClickPendingIntent(rid, tpi)
                    } else if (i == 0) {
                        views.setTextViewText(rid, context.getString(R.string.widget_empty))
                        views.setTextColor(rid, subColor)
                        views.setViewVisibility(rid, View.VISIBLE)
                    } else {
                        views.setViewVisibility(rid, View.GONE)
                    }
                }

                // Prev/Next week arrows
                val prevPi = PendingIntent.getBroadcast(
                    context, widgetId * 100 + 1,
                    Intent(context, TaktWidgetProvider::class.java).apply {
                        action = ACTION_PREV_WEEK
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val nextPi = PendingIntent.getBroadcast(
                    context, widgetId * 100 + 2,
                    Intent(context, TaktWidgetProvider::class.java).apply {
                        action = ACTION_NEXT_WEEK
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_prev_week, prevPi)
                views.setOnClickPendingIntent(R.id.widget_next_week, nextPi)

                val openPi = PendingIntent.getActivity(
                    context, widgetId * 100 + 3,
                    Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val addPi = PendingIntent.getActivity(
                    context, widgetId * 100 + 4,
                    Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra(EXTRA_QUICK_ADD, true)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_logo, openPi)
                views.setOnClickPendingIntent(R.id.widget_month, openPi)
                views.setOnClickPendingIntent(R.id.widget_add, addPi)

                mgr.updateAppWidget(widgetId, views)
            }
        }
    }
}
