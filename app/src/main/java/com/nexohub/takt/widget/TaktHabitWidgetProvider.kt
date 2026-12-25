package com.nexohub.takt.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import com.nexohub.takt.R
import com.nexohub.takt.data.TaktDates
import com.nexohub.takt.data.TaktRepository

class TaktHabitWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) updateWidget(context, appWidgetManager, id)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_TOGGLE_HABIT) {
            val habitId = intent.getStringExtra(EXTRA_HABIT_ID) ?: return
            val repo = TaktRepository(context)
            val state = repo.loadState()
            val today = TaktDates.todayIso()
            val updated = state.copy(
                habits = state.habits.map { h ->
                    if (h.id == habitId) {
                        val next = if (today in h.completedDates) h.completedDates - today else h.completedDates + today
                        h.copy(completedDates = next)
                    } else h
                }
            )
            repo.saveState(updated)
            TaktWidgetProvider.refreshAll(context)
        }
    }

    companion object {
        const val ACTION_TOGGLE_HABIT = "com.nexohub.takt.WIDGET_TOGGLE_HABIT"
        const val EXTRA_HABIT_ID = "habit_id"

        fun updateWidget(context: Context, mgr: AppWidgetManager, widgetId: Int) {
            runCatching {
                val repo = TaktRepository(context)
                val state = repo.loadState()
                val chosenId = repo.getWidgetHabitId(widgetId)
                val habit = state.habits.find { it.id == chosenId } ?: state.habits.firstOrNull()
                val theme = repo.getWidgetTheme(widgetId)
                val opacity = repo.getWidgetOpacity(widgetId)
                val isLight = theme == "Light"

                val views = RemoteViews(context.packageName, R.layout.widget_habit)
                TaktWidgetProvider.applyOpacityBg(views, R.id.habit_widget_root, theme, opacity)
                val textColor = if (isLight) Color.rgb(17, 13, 29) else Color.rgb(250, 248, 255)
                val subColor = if (isLight) Color.rgb(91, 76, 134) else Color.rgb(196, 181, 253)

                if (habit == null) {
                    views.setTextViewText(R.id.habit_widget_icon, "✨")
                    views.setTextViewText(R.id.habit_widget_name, "No habits")
                    views.setTextColor(R.id.habit_widget_name, textColor)
                    views.setTextViewText(R.id.habit_widget_streak, "Tap to add")
                    views.setProgressBar(R.id.habit_widget_progress, 7, 0, false)
                    views.setTextViewText(R.id.habit_widget_days, "S  M  T  W  T  F  S")
                } else {
                    val iconDisplay = habit.monogramLetter.ifBlank { habit.icon }
                    val streak = TaktDates.computeStreak(habit.completedDates, habit.skippedDates)
                    val week = TaktDates.weekDaysIso(0, state.settings.startDayOfWeek)
                    val doneCount = week.count { it in habit.completedDates }
                    val dots = week.joinToString("  ") { iso ->
                        when {
                            iso in habit.completedDates -> "●"
                            iso in habit.skippedDates -> "–"
                            else -> "○"
                        }
                    }
                    views.setTextViewText(R.id.habit_widget_icon, iconDisplay)
                    views.setTextViewText(R.id.habit_widget_name, habit.name)
                    views.setTextColor(R.id.habit_widget_name, textColor)
                    views.setTextViewText(R.id.habit_widget_streak, "$streak streak")
                    views.setProgressBar(R.id.habit_widget_progress, 7, doneCount, false)
                    views.setTextViewText(R.id.habit_widget_days, dots)
                    views.setTextColor(R.id.habit_widget_days, subColor)

                    val pi = PendingIntent.getBroadcast(
                        context, widgetId * 100 + 20,
                        Intent(context, TaktHabitWidgetProvider::class.java).apply {
                            action = ACTION_TOGGLE_HABIT
                            putExtra(EXTRA_HABIT_ID, habit.id)
                        },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(R.id.habit_widget_root, pi)
                }
                mgr.updateAppWidget(widgetId, views)
            }
        }
    }
}
