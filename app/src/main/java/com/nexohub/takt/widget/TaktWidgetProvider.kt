package com.nexohub.takt.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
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
        appWidgetIds.forEach { appWidgetId ->
            updateSingleWidget(context, appWidgetManager, appWidgetId)
        }
    }

    companion object {
        const val EXTRA_QUICK_ADD = "com.nexohub.takt.EXTRA_QUICK_ADD"

        fun refreshAll(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(
                    ComponentName(context, TaktWidgetProvider::class.java)
                )
                ids.forEach { id ->
                    updateSingleWidget(context, manager, id)
                }
            }
        }

        private fun updateSingleWidget(
            context: Context,
            manager: AppWidgetManager,
            appWidgetId: Int
        ) {
            runCatching {
                val repo = TaktRepository(context)
                val state = repo.loadState()
                val views = RemoteViews(context.packageName, R.layout.widget_takt)

                val month = TaktDates.monthShortLabel(0)
                val pct = TaktDates.todayCompletionPercent(state.tasks)
                views.setTextViewText(R.id.widget_header, month)
                views.setTextViewText(R.id.widget_percent, "$pct%")
                views.setProgressBar(R.id.widget_progress, 100, pct, false)

                val todayIso = TaktDates.todayIso()
                val week = TaktDates.weekDaysIso(0)
                val strip = week.joinToString(" ") { iso ->
                    val name = TaktDates.shortDayName(iso)
                    val d = TaktDates.dayNumber(iso)
                    if (iso == todayIso) "[$name $d]" else "$name $d"
                }
                views.setTextViewText(R.id.widget_week_strip, strip)

                val is24h = DateFormat.is24HourFormat(context)
                val upcoming = state.tasks
                    .filter { !it.completed }
                    .sortedWith(
                        compareBy<com.nexohub.takt.data.TaskItem> {
                            if (it.dueDateIso.isBlank()) "9999-99-99" else it.dueDateIso
                        }.thenBy { it.startMinutes ?: 9999 }
                            .thenByDescending { it.priority.level }
                    )
                    .take(3)

                val listText = if (upcoming.isEmpty()) {
                    "All caught up!"
                } else {
                    upcoming.joinToString("\n") { t ->
                        val timeStr = t.startMinutes?.let {
                            " · " + TaktDates.formatMinutes(it, is24h)
                        } ?: ""
                        "☐ ${t.title}$timeStr"
                    }
                }
                views.setTextViewText(R.id.widget_tasks_list, listText)

                val openAppIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val openPending = PendingIntent.getActivity(
                    context,
                    0,
                    openAppIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_root, openPending)

                val quickAddIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(EXTRA_QUICK_ADD, true)
                }
                val addPending = PendingIntent.getActivity(
                    context,
                    1,
                    quickAddIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_add_btn, addPending)

                manager.updateAppWidget(appWidgetId, views)
            }
        }
    }
}
