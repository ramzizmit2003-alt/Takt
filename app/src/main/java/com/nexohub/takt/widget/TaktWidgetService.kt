package com.nexohub.takt.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.nexohub.takt.R
import com.nexohub.takt.data.TaktDates
import com.nexohub.takt.data.TaktRepository
import com.nexohub.takt.data.TaskItem
import com.nexohub.takt.data.TaskPriority
import com.nexohub.takt.data.TimeFormatMode

class TaktWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        val widgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        return TaktWidgetFactory(applicationContext, widgetId)
    }
}

private class TaktWidgetFactory(
    private val context: Context,
    private val widgetId: Int
) : RemoteViewsService.RemoteViewsFactory {

    private var tasks: List<TaskItem> = emptyList()
    private var selectedIso: String = TaktDates.todayIso()
    private var todayIso: String = TaktDates.todayIso()
    private var isLight: Boolean = false
    private var is24h: Boolean = false

    override fun onCreate() {
        load()
    }

    override fun onDataSetChanged() {
        load()
    }

    private fun load() {
        val repo = TaktRepository(context)
        val state = repo.loadState()
        val prefs = context.getSharedPreferences(TaktWidgetProvider.PREFS_NAME, Context.MODE_PRIVATE)
        todayIso = TaktDates.todayIso()
        selectedIso = prefs.getString("w_sel_day_$widgetId", null) ?: todayIso
        isLight = repo.getWidgetTheme(widgetId) == "Light"
        is24h = state.settings.timeFormat == TimeFormatMode.H24 ||
            (state.settings.timeFormat == TimeFormatMode.SYSTEM && android.text.format.DateFormat.is24HourFormat(context))

        tasks = state.tasks
            .filter { !it.wontDo && it.dueDateIso.isNotBlank() && TaktDates.taskOccursOnDate(it, selectedIso) }
            .sortedWith(
                compareBy<TaskItem> { TaktDates.isTaskDoneOnDate(it, selectedIso) }
                    .thenBy { it.startMinutes ?: 9999 }
            )
    }

    override fun onDestroy() {
        tasks = emptyList()
    }

    override fun getCount(): Int = tasks.size

    override fun getViewAt(position: Int): RemoteViews? {
        if (position < 0 || position >= tasks.size) return null
        val t = tasks[position]
        val rv = RemoteViews(context.packageName, R.layout.widget_task_item)
        val textColor = if (isLight) Color.rgb(17, 13, 29) else Color.rgb(250, 248, 255)
        val subColor = if (isLight) Color.rgb(91, 76, 134) else Color.rgb(196, 181, 253)
        val overdueColor = Color.rgb(239, 68, 68)
        val priColor = when (t.priority) {
            TaskPriority.HIGH -> Color.rgb(239, 68, 68)
            TaskPriority.MEDIUM -> Color.rgb(245, 158, 11)
            TaskPriority.LOW -> Color.rgb(59, 130, 246)
            TaskPriority.NONE -> Color.rgb(167, 139, 250)
        }
        val isDoneDay = TaktDates.isTaskDoneOnDate(t, selectedIso)
        rv.setTextViewText(R.id.widget_item_check, if (isDoneDay) "☑" else "☐")
        rv.setTextColor(R.id.widget_item_check, if (isDoneDay) subColor else priColor)
        rv.setTextViewText(R.id.widget_item_title, t.title)
        rv.setTextColor(R.id.widget_item_title, if (isDoneDay) subColor else textColor)

        val isOverdue = TaktDates.isTaskOverdue(t, todayIso)
        val timeLabel = when {
            !t.isAllDay && t.startMinutes != null -> TaktDates.formatMinutes(t.startMinutes, is24h)
            isOverdue -> TaktDates.dayNumber(t.dueDateIso).toString() + " " + TaktDates.shortDayName(t.dueDateIso)
            else -> ""
        }
        rv.setTextViewText(R.id.widget_item_time, timeLabel)
        rv.setTextColor(R.id.widget_item_time, if (isOverdue) overdueColor else subColor)

        val toggleFill = Intent().apply {
            putExtra(TaktWidgetProvider.EXTRA_ITEM_ACTION, TaktWidgetProvider.ACTION_TOGGLE_TASK)
            putExtra(TaktWidgetProvider.EXTRA_TASK_ID, t.id)
            putExtra(TaktWidgetProvider.EXTRA_DAY_ISO, selectedIso)
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        }
        val editFill = Intent().apply {
            putExtra(TaktWidgetProvider.EXTRA_ITEM_ACTION, TaktWidgetProvider.ACTION_EDIT_TASK)
            putExtra(TaktWidgetProvider.EXTRA_TASK_ID, t.id)
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        }
        rv.setOnClickFillInIntent(R.id.widget_item_check, toggleFill)
        rv.setOnClickFillInIntent(R.id.widget_item_title, editFill)
        rv.setOnClickFillInIntent(R.id.widget_item_time, editFill)
        rv.setOnClickFillInIntent(R.id.widget_item_root, editFill)
        return rv
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 1
    override fun getItemId(position: Int): Long = tasks.getOrNull(position)?.id?.hashCode()?.toLong() ?: position.toLong()
    override fun hasStableIds(): Boolean = true
}
