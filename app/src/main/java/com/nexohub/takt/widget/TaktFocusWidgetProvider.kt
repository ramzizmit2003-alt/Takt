package com.nexohub.takt.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import com.nexohub.takt.MainActivity
import com.nexohub.takt.R
import com.nexohub.takt.data.TaktRepository

class TaktFocusWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) updateWidget(context, appWidgetManager, id)
    }

    companion object {
        fun updateWidget(context: Context, mgr: AppWidgetManager, widgetId: Int) {
            runCatching {
                val repo = TaktRepository(context)
                val state = repo.loadState()
                val theme = repo.getWidgetTheme(widgetId)
                val opacity = repo.getWidgetOpacity(widgetId)
                val isLight = theme == "Light"

                val views = RemoteViews(context.packageName, R.layout.widget_focus)
                TaktWidgetProvider.applyOpacityBg(views, R.id.focus_widget_root, theme, opacity)
                val textColor = if (isLight) Color.rgb(17, 13, 29) else Color.rgb(250, 248, 255)

                views.setTextViewText(R.id.focus_widget_today, "Today: ${state.focusMinutesToday}m")
                views.setTextColor(R.id.focus_widget_today, textColor)

                val pi = PendingIntent.getActivity(
                    context, widgetId * 100 + 30,
                    Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra(TaktWidgetProvider.EXTRA_OPEN_TAB, "FOCUS")
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.focus_widget_start, pi)
                views.setOnClickPendingIntent(R.id.focus_widget_root, pi)
                mgr.updateAppWidget(widgetId, views)
            }
        }
    }
}
