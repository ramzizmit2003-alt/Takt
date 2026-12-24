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
import com.nexohub.takt.data.TaktLogic
import com.nexohub.takt.data.TaktRepository
import java.text.SimpleDateFormat
import java.util.*

class TaktWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { updateWidget(context, manager, it) }
    }

    companion object {
        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, TaktWidgetProvider::class.java))
            ids.forEach { updateWidget(context, manager, it) }
        }

        private fun updateWidget(context: Context, manager: AppWidgetManager, id: Int) {
            val state = TaktRepository(context).loadState()
            val views = RemoteViews(context.packageName, R.layout.widget_takt)
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val monthName = SimpleDateFormat("MMM", Locale.US).format(Date())
            val todayTasks = state.tasks.filter { it.dueDateIso == today || it.dueDateIso.isBlank() }
            val pct = TaktLogic.completionPercent(todayTasks)
            val use24 = DateFormat.is24HourFormat(context)

            views.setTextViewText(R.id.widget_month, "Takt · $monthName")
            views.setTextViewText(R.id.widget_pct, "$pct%")
            views.setProgressBar(R.id.widget_progress, 100, pct, false)

            // Sun–Sat week strip
            val cal = Calendar.getInstance().apply {
                firstDayOfWeek = Calendar.SUNDAY
                set(Calendar.DAY_OF_WEEK, Calendar.SUNDAY)
            }
            val todayDay = Calendar.getInstance().get(Calendar.DAY_OF_MONTH)
            val dayNames = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
            val strip = buildString {
                for (i in 0..6) {
                    val d = cal.get(Calendar.DAY_OF_MONTH)
                    if (i > 0) append("   ")
                    append(if (d == todayDay) "[${dayNames[i]} $d]" else "${dayNames[i]} $d")
                    cal.add(Calendar.DAY_OF_MONTH, 1)
                }
            }
            views.setTextViewText(R.id.widget_week_strip, strip)

            val preview = todayTasks.filter { !it.completed }.take(3).joinToString("\n") { t ->
                val tm = t.startMinutes?.let { "  " + TaktLogic.formatMinutes(it, use24) } ?: ""
                "□  ${t.title}$tm"
            }.ifBlank { "All caught up!" }
            views.setTextViewText(R.id.widget_tasks_preview, preview)

            val intent = Intent(context, MainActivity::class.java)
            val pi = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            views.setOnClickPendingIntent(R.id.widget_root, pi)

            manager.updateAppWidget(id, views)
        }
    }
}
