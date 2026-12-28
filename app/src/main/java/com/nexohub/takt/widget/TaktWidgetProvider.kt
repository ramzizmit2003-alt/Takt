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
import android.widget.Toast
import com.nexohub.takt.MainActivity
import com.nexohub.takt.R
import com.nexohub.takt.data.TaktDates
import com.nexohub.takt.data.TaktRepository
import com.nexohub.takt.data.TaskPriority
import com.nexohub.takt.data.TimeFormatMode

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
        val widgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        val repo = TaktRepository(context)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        when (intent.action) {
            ACTION_GO_TODAY -> if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                repo.setWidgetWeekOffset(widgetId, 0)
                prefs.edit().putString("w_sel_day_$widgetId", TaktDates.todayIso()).apply()
                updateWidget(context, AppWidgetManager.getInstance(context), widgetId)
            }
            ACTION_PREV_WEEK -> if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val nextOffset = repo.getWidgetWeekOffset(widgetId) - 1
                repo.setWidgetWeekOffset(widgetId, nextOffset)
                val firstDay = repo.loadState().settings.startDayOfWeek
                val firstIso = TaktDates.weekDaysIso(nextOffset, firstDay).firstOrNull() ?: TaktDates.todayIso()
                prefs.edit().putString("w_sel_day_$widgetId", firstIso).apply()
                updateWidget(context, AppWidgetManager.getInstance(context), widgetId)
            }
            ACTION_NEXT_WEEK -> if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val nextOffset = repo.getWidgetWeekOffset(widgetId) + 1
                repo.setWidgetWeekOffset(widgetId, nextOffset)
                val firstDay = repo.loadState().settings.startDayOfWeek
                val firstIso = TaktDates.weekDaysIso(nextOffset, firstDay).firstOrNull() ?: TaktDates.todayIso()
                prefs.edit().putString("w_sel_day_$widgetId", firstIso).apply()
                updateWidget(context, AppWidgetManager.getInstance(context), widgetId)
            }
            ACTION_SELECT_DAY -> if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val dayIso = intent.getStringExtra(EXTRA_DAY_ISO) ?: return
                prefs.edit().putString("w_sel_day_$widgetId", dayIso).apply()
                updateWidget(context, AppWidgetManager.getInstance(context), widgetId)
            }
            ACTION_TOGGLE_TASK -> {
                val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: return
                val dayIso = intent.getStringExtra(EXTRA_DAY_ISO) ?: TaktDates.todayIso()
                val state = repo.loadState()
                var markedDone = false
                val updated = state.copy(
                    tasks = state.tasks.map {
                        if (it.id == taskId) {
                            if (it.repeatRule != com.nexohub.takt.data.RepeatRule.NONE) {
                                val wasDone = dayIso in it.completedDates
                                markedDone = !wasDone
                                val nextDates = if (wasDone) it.completedDates - dayIso else (it.completedDates + dayIso).distinct()
                                it.copy(completedDates = nextDates)
                            } else {
                                val nextDone = !it.completed
                                markedDone = nextDone
                                it.copy(completed = nextDone)
                            }
                        } else it
                    }
                )
                repo.saveState(updated)
                if (markedDone) {
                    Toast.makeText(context, "Task completed", Toast.LENGTH_SHORT).show()
                }
                refreshAll(context)
            }
            ACTION_REFRESH -> refreshAll(context)
        }
    }

    companion object {
        const val PREFS_NAME = "takt_prefs_v2"
        const val EXTRA_QUICK_ADD = "com.nexohub.takt.EXTRA_QUICK_ADD"
        const val EXTRA_OPEN_TAB = "com.nexohub.takt.EXTRA_OPEN_TAB"
        const val EXTRA_DEFAULT_DATE = "com.nexohub.takt.EXTRA_DEFAULT_DATE"
        const val ACTION_GO_TODAY = "com.nexohub.takt.WIDGET_GO_TODAY"
        const val ACTION_PREV_WEEK = "com.nexohub.takt.WIDGET_PREV_WEEK"
        const val ACTION_NEXT_WEEK = "com.nexohub.takt.WIDGET_NEXT_WEEK"
        const val ACTION_SELECT_DAY = "com.nexohub.takt.WIDGET_SELECT_DAY"
        const val ACTION_TOGGLE_TASK = "com.nexohub.takt.WIDGET_TOGGLE_TASK"
        const val ACTION_REFRESH = "com.nexohub.takt.WIDGET_REFRESH"
        const val EXTRA_TASK_ID = "task_id"
        const val EXTRA_DAY_ISO = "day_iso"

        fun applyOpacityBg(views: RemoteViews, bgImgId: Int, theme: String, opacityPercent: Int) {
            val alpha = ((opacityPercent.coerceIn(0, 100) / 100f) * 255).toInt()
            val drawableRes = if (theme == "Light") {
                R.drawable.widget_rounded_light
            } else {
                R.drawable.widget_rounded_dark
            }
            views.setImageViewResource(bgImgId, drawableRes)
            views.setInt(bgImgId, "setImageAlpha", alpha)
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
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val state = repo.loadState()
                val offsetWeeks = repo.getWidgetWeekOffset(widgetId)
                val firstDay = state.settings.startDayOfWeek
                val theme = repo.getWidgetTheme(widgetId)
                val opacity = repo.getWidgetOpacity(widgetId)
                val isLight = theme == "Light"
                val is24h = state.settings.timeFormat == TimeFormatMode.H24

                val views = RemoteViews(context.packageName, R.layout.widget_takt)
                applyOpacityBg(views, R.id.widget_bg_img, theme, opacity)
                val textColor = if (isLight) Color.rgb(17, 13, 29) else Color.rgb(250, 248, 255)
                val subColor = if (isLight) Color.rgb(91, 76, 134) else Color.rgb(196, 181, 253)
                val overdueColor = Color.rgb(239, 68, 68)

                val todayIso = TaktDates.todayIso()
                views.setTextViewText(R.id.widget_today_btn, TaktDates.dayNumber(todayIso).toString())

                val pct = TaktDates.todayCompletionPercent(state.tasks)
                views.setTextViewText(R.id.widget_month, TaktDates.monthShortLabel(offsetWeeks, firstDay))
                views.setTextColor(R.id.widget_month, textColor)
                views.setTextViewText(R.id.widget_pct, "$pct%")
                views.setProgressBar(R.id.widget_progress, 100, pct, false)

                val weekDays = TaktDates.weekDaysIso(offsetWeeks, firstDay)
                val savedSel = prefs.getString("w_sel_day_$widgetId", null)
                val selectedIso = when {
                    savedSel != null && savedSel in weekDays -> savedSel
                    todayIso in weekDays -> todayIso
                    else -> weekDays.firstOrNull() ?: todayIso
                }

                val dayContainerIds = intArrayOf(
                    R.id.widget_day_0, R.id.widget_day_1, R.id.widget_day_2,
                    R.id.widget_day_3, R.id.widget_day_4, R.id.widget_day_5, R.id.widget_day_6
                )
                val dayLblIds = intArrayOf(
                    R.id.widget_day_lbl_0, R.id.widget_day_lbl_1, R.id.widget_day_lbl_2,
                    R.id.widget_day_lbl_3, R.id.widget_day_lbl_4, R.id.widget_day_lbl_5, R.id.widget_day_lbl_6
                )
                val dayNumIds = intArrayOf(
                    R.id.widget_day_num_0, R.id.widget_day_num_1, R.id.widget_day_num_2,
                    R.id.widget_day_num_3, R.id.widget_day_num_4, R.id.widget_day_num_5, R.id.widget_day_num_6
                )

                for (i in 0 until 7) {
                    val iso = weekDays.getOrNull(i) ?: continue
                    val isSelected = iso == selectedIso
                    val isToday = iso == todayIso
                    views.setTextViewText(dayLblIds[i], TaktDates.shortDayName(iso).take(1))
                    views.setTextColor(dayLblIds[i], if (isSelected || isToday) Color.rgb(167, 139, 250) else subColor)
                    views.setTextViewText(dayNumIds[i], TaktDates.dayNumber(iso).toString())

                    if (isSelected) {
                        views.setInt(dayNumIds[i], "setBackgroundResource", R.drawable.widget_day_selected_bg)
                        views.setTextColor(dayNumIds[i], Color.WHITE)
                    } else {
                        views.setInt(dayNumIds[i], "setBackgroundResource", 0)
                        views.setTextColor(dayNumIds[i], if (isToday) Color.rgb(124, 58, 237) else textColor)
                    }

                    val dayPi = PendingIntent.getBroadcast(
                        context,
                        widgetId * 100 + 40 + i,
                        Intent(context, TaktWidgetProvider::class.java).apply {
                            action = ACTION_SELECT_DAY
                            putExtra(EXTRA_DAY_ISO, iso)
                            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                        },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(dayContainerIds[i], dayPi)
                }

                val dayTasks = state.tasks
                    .filter { !it.wontDo && it.dueDateIso.isNotBlank() && TaktDates.taskOccursOnDate(it, selectedIso) }
                    .sortedBy { TaktDates.isTaskDoneOnDate(it, selectedIso) }
                    .take(3)

                val rowContainerIds = intArrayOf(R.id.widget_task_row_1, R.id.widget_task_row_2, R.id.widget_task_row_3)
                val rowCheckIds = intArrayOf(R.id.widget_task_check_1, R.id.widget_task_check_2, R.id.widget_task_check_3)
                val rowTextIds = intArrayOf(R.id.widget_task_1, R.id.widget_task_2, R.id.widget_task_3)
                val rowTimeIds = intArrayOf(R.id.widget_task_time_1, R.id.widget_task_time_2, R.id.widget_task_time_3)

                val addPi = PendingIntent.getActivity(
                    context, widgetId * 100 + 4,
                    Intent(context, QuickAddOverlayActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        putExtra(EXTRA_DEFAULT_DATE, selectedIso)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                if (dayTasks.isEmpty()) {
                    views.setViewVisibility(R.id.widget_empty, View.VISIBLE)
                    views.setTextColor(R.id.widget_empty, subColor)
                    views.setOnClickPendingIntent(R.id.widget_empty, addPi)
                    for (cid in rowContainerIds) views.setViewVisibility(cid, View.GONE)
                } else {
                    views.setViewVisibility(R.id.widget_empty, View.GONE)
                    for (i in rowContainerIds.indices) {
                        val cid = rowContainerIds[i]
                        val chkId = rowCheckIds[i]
                        val tid = rowTextIds[i]
                        val timeId = rowTimeIds[i]
                        if (i < dayTasks.size) {
                            val t = dayTasks[i]
                            val priColor = when (t.priority) {
                                TaskPriority.HIGH -> Color.rgb(239, 68, 68)
                                TaskPriority.MEDIUM -> Color.rgb(245, 158, 11)
                                TaskPriority.LOW -> Color.rgb(59, 130, 246)
                                TaskPriority.NONE -> Color.rgb(167, 139, 250)
                            }
                            val isDoneDay = TaktDates.isTaskDoneOnDate(t, selectedIso)
                            views.setTextViewText(chkId, if (isDoneDay) "☑" else "☐")
                            views.setTextColor(chkId, if (isDoneDay) subColor else priColor)
                            views.setTextViewText(tid, t.title)
                            views.setTextColor(tid, if (isDoneDay) subColor else textColor)

                            val timeLabel = when {
                                t.startMinutes != null -> TaktDates.formatMinutes(t.startMinutes, is24h)
                                t.dueDateIso.isNotBlank() && t.dueDateIso < todayIso && !t.completed ->
                                    TaktDates.dayNumber(t.dueDateIso).toString() + " " + TaktDates.shortDayName(t.dueDateIso)
                                else -> ""
                            }
                            views.setTextViewText(timeId, timeLabel)
                            val isOverdue = !t.completed && t.dueDateIso.isNotBlank() && t.dueDateIso < todayIso
                            views.setTextColor(timeId, if (isOverdue) overdueColor else subColor)

                            views.setViewVisibility(cid, View.VISIBLE)
                            val toggleIntent = Intent(context, TaktWidgetProvider::class.java).apply {
                                action = ACTION_TOGGLE_TASK
                                putExtra(EXTRA_TASK_ID, t.id)
                                putExtra(EXTRA_DAY_ISO, selectedIso)
                                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                            }
                            val togglePi = PendingIntent.getBroadcast(
                                context, widgetId * 100 + i + 10, toggleIntent,
                                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                            )
                            val editIntent = Intent(context, TaskEditorOverlayActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                putExtra(EXTRA_TASK_ID, t.id)
                            }
                            val editPi = PendingIntent.getActivity(
                                context, widgetId * 100 + i + 40, editIntent,
                                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                            )
                            views.setOnClickPendingIntent(chkId, togglePi)
                            views.setOnClickPendingIntent(tid, editPi)
                            views.setOnClickPendingIntent(timeId, editPi)
                            views.setOnClickPendingIntent(cid, editPi)
                        } else {
                            views.setViewVisibility(cid, View.GONE)
                        }
                    }
                }

                val todayPi = PendingIntent.getBroadcast(
                    context, widgetId * 100 + 6,
                    Intent(context, TaktWidgetProvider::class.java).apply {
                        action = ACTION_GO_TODAY
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_today_btn, todayPi)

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
                val settingsPi = PendingIntent.getActivity(
                    context, widgetId * 100 + 5,
                    Intent(context, WidgetConfigActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_logo, openPi)
                views.setOnClickPendingIntent(R.id.widget_month, openPi)
                views.setOnClickPendingIntent(R.id.widget_settings, settingsPi)
                views.setOnClickPendingIntent(R.id.widget_add, addPi)

                mgr.updateAppWidget(widgetId, views)
            }
        }
    }
}
