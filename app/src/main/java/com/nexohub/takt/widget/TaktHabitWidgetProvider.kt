package com.nexohub.takt.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.Rect
import android.net.Uri
import java.io.File
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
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

        private fun loadHabitBitmap(context: Context, imagePathOrUri: String): Bitmap? {
            if (imagePathOrUri.isBlank()) return null
            return runCatching {
                if (imagePathOrUri.startsWith("content://") || imagePathOrUri.startsWith("file://")) {
                    context.contentResolver.openInputStream(Uri.parse(imagePathOrUri))?.use { stream ->
                        BitmapFactory.decodeStream(stream)
                    }
                } else {
                    val f = File(imagePathOrUri)
                    if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
                }
            }.getOrNull()
        }

        private fun renderProgressRing(
            context: Context,
            progressFraction: Float,
            centerText: String,
            accentHex: String,
            isLight: Boolean,
            imagePathOrUri: String = ""
        ): Bitmap {
            val size = 216
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val stroke = 20f
            val pad = stroke / 2f + 6f
            val rect = RectF(pad, pad, size - pad, size - pad)

            val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = stroke
                strokeCap = Paint.Cap.ROUND
                color = if (isLight) Color.argb(40, 124, 58, 237) else Color.argb(55, 167, 139, 250)
            }
            canvas.drawArc(rect, 0f, 360f, false, trackPaint)

            val accentColor = runCatching { Color.parseColor(accentHex) }.getOrDefault(Color.rgb(124, 58, 237))
            val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = stroke
                strokeCap = Paint.Cap.ROUND
                color = accentColor
            }
            val sweep = (progressFraction.coerceIn(0f, 1f)) * 360f
            if (sweep > 0f) {
                canvas.drawArc(rect, -90f, sweep, false, arcPaint)
            }

            val avatarBmp = loadHabitBitmap(context, imagePathOrUri)
            if (avatarBmp != null) {
                val radius = (size / 2f) - pad - (stroke / 2f) - 4f
                val cx = size / 2f
                val cy = size / 2f
                val clipPath = Path().apply { addCircle(cx, cy, radius, Path.Direction.CW) }
                canvas.save()
                canvas.clipPath(clipPath)
                val side = minOf(avatarBmp.width, avatarBmp.height)
                val srcLeft = (avatarBmp.width - side) / 2
                val srcTop = (avatarBmp.height - side) / 2
                val srcRect = Rect(srcLeft, srcTop, srcLeft + side, srcTop + side)
                val dstRect = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
                val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                canvas.drawBitmap(avatarBmp, srcRect, dstRect, bmpPaint)
                canvas.restore()
                avatarBmp.recycle()
            } else {
                val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (isLight) Color.rgb(17, 13, 29) else Color.rgb(250, 248, 255)
                    textSize = 68f
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val textY = size / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(centerText, size / 2f, textY, textPaint)
            }
            return bmp
        }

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
                TaktWidgetProvider.applyOpacityBg(views, R.id.habit_widget_bg_img, theme, opacity)
                val textColor = if (isLight) Color.rgb(17, 13, 29) else Color.rgb(250, 248, 255)
                val subColor = if (isLight) Color.rgb(91, 76, 134) else Color.rgb(196, 181, 253)

                val dayIds = intArrayOf(
                    R.id.habit_day_0, R.id.habit_day_1, R.id.habit_day_2,
                    R.id.habit_day_3, R.id.habit_day_4, R.id.habit_day_5, R.id.habit_day_6
                )
                val week = TaktDates.weekDaysIso(0, state.settings.startDayOfWeek)

                if (habit == null) {
                    views.setTextViewText(R.id.habit_widget_name, "No habits")
                    views.setTextColor(R.id.habit_widget_name, textColor)
                    views.setTextViewText(R.id.habit_widget_streak, "0/7")
                    views.setImageViewBitmap(
                        R.id.habit_widget_ring,
                        renderProgressRing(context, 0f, "✨", "#7C3AED", isLight)
                    )
                    for (i in 0 until 7) {
                        val lbl = week.getOrNull(i)?.let { TaktDates.shortDayName(it).take(1) } ?: "S"
                        views.setTextViewText(dayIds[i], lbl)
                        views.setInt(dayIds[i], "setBackgroundResource", R.drawable.widget_habit_dot_empty)
                        views.setTextColor(dayIds[i], subColor)
                    }
                } else {
                    val iconDisplay = habit.monogramLetter.ifBlank { habit.icon }
                    val streak = TaktDates.computeStreak(habit.completedDates, habit.skippedDates)
                    val doneCount = week.count { it in habit.completedDates }

                    views.setTextViewText(R.id.habit_widget_name, habit.name)
                    views.setTextColor(R.id.habit_widget_name, textColor)
                    views.setTextViewText(R.id.habit_widget_streak, "${streak}🔥")
                    views.setImageViewBitmap(
                        R.id.habit_widget_ring,
                        renderProgressRing(context, doneCount / 7f, iconDisplay, habit.monogramColorHex, isLight, habit.customImageUri)
                    )

                    for (i in 0 until 7) {
                        val iso = week.getOrNull(i) ?: continue
                        val lbl = TaktDates.shortDayName(iso).take(1)
                        val done = iso in habit.completedDates
                        views.setTextViewText(dayIds[i], lbl)
                        if (done) {
                            views.setInt(dayIds[i], "setBackgroundResource", R.drawable.widget_habit_dot_done)
                            views.setTextColor(dayIds[i], Color.WHITE)
                        } else {
                            views.setInt(dayIds[i], "setBackgroundResource", R.drawable.widget_habit_dot_empty)
                            views.setTextColor(dayIds[i], subColor)
                        }
                    }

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
