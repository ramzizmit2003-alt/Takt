package com.nexohub.takt.widget

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.nexohub.takt.MainActivity
import com.nexohub.takt.R
import com.nexohub.takt.data.ReminderOption
import com.nexohub.takt.data.RepeatRule
import com.nexohub.takt.data.TaktDates
import com.nexohub.takt.data.TaktRepository
import com.nexohub.takt.data.TaskItem
import java.util.Calendar

class TaskReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: return
        val repo = TaktRepository(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        when (intent.action) {
            ACTION_COMPLETE -> {
                val state = repo.loadState()
                val updated = state.copy(
                    tasks = state.tasks.map { if (it.id == taskId) it.copy(completed = true) else it }
                )
                repo.saveState(updated)
                nm.cancel(taskId.hashCode())
                Toast.makeText(context, "Task completed", Toast.LENGTH_SHORT).show()
                TaktWidgetProvider.refreshAll(context)
            }
            ACTION_SNOOZE -> {
                nm.cancel(taskId.hashCode())
                val title = intent.getStringExtra(EXTRA_TASK_TITLE) ?: "Takt Task"
                val triggerAt = System.currentTimeMillis() + 15 * 60 * 1000L
                TaskReminderScheduler.scheduleAt(context, taskId, title, triggerAt)
                Toast.makeText(context, "Snoozed for 15 min", Toast.LENGTH_SHORT).show()
            }
            else -> {
                val title = intent.getStringExtra(EXTRA_TASK_TITLE) ?: "Takt Task"
                val curTask = repo.loadState().tasks.find { it.id == taskId }
                if (curTask != null && !curTask.completed && curTask.repeatRule != RepeatRule.NONE) {
                    TaskReminderScheduler.scheduleNextOccurrence(context, curTask)
                }
                ensureChannel(nm)

                val popupIntent = Intent(context, ReminderPopupActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(EXTRA_TASK_ID, taskId)
                    putExtra(EXTRA_TASK_TITLE, title)
                }
                val openPi = PendingIntent.getActivity(
                    context, taskId.hashCode(),
                    popupIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val completePi = PendingIntent.getBroadcast(
                    context, taskId.hashCode() + 1,
                    Intent(context, TaskReminderReceiver::class.java).apply {
                        action = ACTION_COMPLETE
                        putExtra(EXTRA_TASK_ID, taskId)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val snoozePi = PendingIntent.getBroadcast(
                    context, taskId.hashCode() + 2,
                    Intent(context, TaskReminderReceiver::class.java).apply {
                        action = ACTION_SNOOZE
                        putExtra(EXTRA_TASK_ID, taskId)
                        putExtra(EXTRA_TASK_TITLE, title)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.takt_logo)
                    .setContentTitle(title)
                    .setContentText("Scheduled task reminder")
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setCategory(NotificationCompat.CATEGORY_REMINDER)
                    .setAutoCancel(true)
                    .setContentIntent(openPi)
                    .setFullScreenIntent(openPi, true)
                    .addAction(0, "Complete", completePi)
                    .addAction(0, "Snooze 15m", snoozePi)
                    .build()

                nm.notify(taskId.hashCode(), notif)
                // Play user-selected default phone notification sound if configured
                runCatching {
                    val customUriStr = repo.loadState().settings.customRingtoneUri
                    val uri = if (customUriStr.isNotBlank()) Uri.parse(customUriStr)
                        else RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    if (uri != null) RingtoneManager.getRingtone(context, uri)?.play()
                }
            }
        }
    }

    companion object {
        const val CHANNEL_ID = "takt_task_reminders"
        const val ACTION_FIRE = "com.nexohub.takt.TASK_REMINDER_FIRE"
        const val ACTION_COMPLETE = "com.nexohub.takt.TASK_REMINDER_COMPLETE"
        const val ACTION_SNOOZE = "com.nexohub.takt.TASK_REMINDER_SNOOZE"
        const val EXTRA_TASK_ID = "task_id"
        const val EXTRA_TASK_TITLE = "task_title"

        private fun ensureChannel(nm: NotificationManager) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "Task Reminders",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alerts when a scheduled task time arrives"
                }
                nm.createNotificationChannel(ch)
            }
        }
    }
}

object TaskReminderScheduler {
    fun scheduleForTask(context: Context, task: TaskItem) {
        if (task.completed || task.wontDo || task.dueDateIso.isBlank() || task.startMinutes == null) return
        if (task.reminder == ReminderOption.NONE) return
        val cal = TaktDates.fromIso(task.dueDateIso) ?: return
        cal.set(Calendar.HOUR_OF_DAY, task.startMinutes / 60)
        cal.set(Calendar.MINUTE, task.startMinutes % 60)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)

        val offsetMin = when (task.reminder) {
            ReminderOption.ON_TIME -> 0
            ReminderOption.FIVE_MIN -> 5
            ReminderOption.THIRTY_MIN -> 30
            ReminderOption.ONE_HOUR -> 60
            ReminderOption.ONE_DAY -> 24 * 60
            ReminderOption.AT_END -> -task.durationMinutes
            ReminderOption.NONE -> return
        }
        val triggerMs = cal.timeInMillis - offsetMin * 60 * 1000L
        if (triggerMs <= System.currentTimeMillis()) return
        scheduleAt(context, task.id, task.title, triggerMs)
    }

    fun rescheduleAll(context: Context) {
        runCatching {
            val state = TaktRepository(context).loadState()
            state.tasks.filter { !it.completed && it.reminder != ReminderOption.NONE }.forEach { task ->
                scheduleForTask(context, task)
            }
        }
    }

    fun scheduleNextOccurrence(context: Context, task: TaskItem) {
        if (task.repeatRule == RepeatRule.NONE || task.reminder == ReminderOption.NONE) return
        if (task.dueDateIso.isBlank()) return
        runCatching {
            val baseCal = TaktDates.fromIso(task.dueDateIso) ?: return
            when (task.repeatRule) {
                RepeatRule.DAILY -> baseCal.add(Calendar.DAY_OF_YEAR, 1)
                RepeatRule.WEEKDAYS -> {
                    baseCal.add(Calendar.DAY_OF_YEAR, 1)
                    while (baseCal.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY ||
                        baseCal.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY
                    ) {
                        baseCal.add(Calendar.DAY_OF_YEAR, 1)
                    }
                }
                RepeatRule.WEEKLY -> baseCal.add(Calendar.WEEK_OF_YEAR, 1)
                RepeatRule.MONTHLY -> baseCal.add(Calendar.MONTH, 1)
                RepeatRule.YEARLY -> baseCal.add(Calendar.YEAR, 1)
                else -> return
            }
            val nextIso = TaktDates.toIso(baseCal)
            scheduleForTask(context, task.copy(dueDateIso = nextIso))
        }
    }

    fun scheduleAt(context: Context, taskId: String, title: String, triggerMs: Long) {
        runCatching {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pi = PendingIntent.getBroadcast(
                context,
                taskId.hashCode(),
                Intent(context, TaskReminderReceiver::class.java).apply {
                    action = TaskReminderReceiver.ACTION_FIRE
                    putExtra(TaskReminderReceiver.EXTRA_TASK_ID, taskId)
                    putExtra(TaskReminderReceiver.EXTRA_TASK_TITLE, title)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val canExact = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S ||
                am.canScheduleExactAlarms()
            try {
                if (canExact && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
                } else if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
                } else {
                    am.set(AlarmManager.RTC_WAKEUP, triggerMs, pi)
                }
            } catch (_: SecurityException) {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
                } else {
                    am.set(AlarmManager.RTC_WAKEUP, triggerMs, pi)
                }
            }
        }
    }
}
