package com.nexohub.takt.widget

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationChannelGroup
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
import com.nexohub.takt.data.HabitItem
import com.nexohub.takt.data.ReminderOption
import com.nexohub.takt.data.RepeatRule
import com.nexohub.takt.data.TaktDates
import com.nexohub.takt.data.TaktRepository
import com.nexohub.takt.data.TaskItem
import java.util.Calendar

class TaskReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val repo = TaktRepository(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (intent.action == ACTION_HABIT_FIRE) {
            val habitId = intent.getStringExtra(EXTRA_HABIT_ID) ?: return
            val habitName = intent.getStringExtra(EXTRA_HABIT_NAME) ?: "Habit"
            val timeStr = intent.getStringExtra(EXTRA_HABIT_TIME) ?: return
            ensureChannel(nm)
            val openMain = PendingIntent.getActivity(
                context,
                (habitId + timeStr).hashCode(),
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val habitNotif = NotificationCompat.Builder(context, CHANNEL_HABIT_REMINDERS)
                .setSmallIcon(R.drawable.takt_logo)
                .setContentTitle(habitName)
                .setContentText("Habit reminder • $timeStr")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(openMain)
                .build()
            nm.notify((habitId + timeStr).hashCode(), habitNotif)
            runCatching {
                val customUriStr = repo.loadState().settings.customRingtoneUri
                val uri = if (customUriStr.isNotBlank()) Uri.parse(customUriStr)
                    else RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                if (uri != null) RingtoneManager.getRingtone(context, uri)?.play()
            }
            // Reschedule for tomorrow
            TaskReminderScheduler.scheduleHabitTime(context, habitId, habitName, timeStr, forceNextDay = true)
            return
        }
        val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: return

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
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION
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
                // If user granted 'Appear on top' (SYSTEM_ALERT_WINDOW), open ReminderPopupActivity immediately over any app
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || android.provider.Settings.canDrawOverlays(context)) {
                    runCatching { context.startActivity(popupIntent) }
                }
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
        const val ACTION_HABIT_FIRE = "com.nexohub.takt.HABIT_REMINDER_FIRE"
        const val EXTRA_HABIT_ID = "habit_id"
        const val EXTRA_HABIT_NAME = "habit_name"
        const val EXTRA_HABIT_TIME = "habit_time"

        const val GROUP_POMO = "takt_group_pomo"
        const val GROUP_TASKS = "takt_group_tasks"
        const val CHANNEL_POMO_TIMER = "takt_pomo_timer"
        const val CHANNEL_COUNTDOWN = "takt_countdown_ringtone"
        const val CHANNEL_HABIT_REMINDERS = "takt_habit_reminders"

        fun ensureAllChannels(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            ensureChannel(nm)
        }

        private fun ensureChannel(nm: NotificationManager) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannelGroups(
                    listOf(
                        NotificationChannelGroup(GROUP_POMO, "Pomo Notifications"),
                        NotificationChannelGroup(GROUP_TASKS, "Task Notifications")
                    )
                )
                val pomoTimer = NotificationChannel(
                    CHANNEL_POMO_TIMER,
                    "Pomo timer in the notification center",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    group = GROUP_POMO
                    setSound(null, null)
                    enableVibration(false)
                    description = "Shows the active Focus timer silently in the notification shade"
                }
                val countdown = NotificationChannel(
                    CHANNEL_COUNTDOWN,
                    "Countdown Ringtone",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    group = GROUP_POMO
                    enableVibration(true)
                    description = "Alerts when a Focus countdown finishes"
                }
                val taskCh = NotificationChannel(
                    CHANNEL_ID,
                    "Task Ringtone",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    group = GROUP_TASKS
                    enableVibration(true)
                    description = "Alerts when a scheduled task reminder arrives"
                }
                val habitCh = NotificationChannel(
                    CHANNEL_HABIT_REMINDERS,
                    "Habit Ringtone",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    group = GROUP_TASKS
                    enableVibration(true)
                    description = "Alerts for scheduled habit reminders"
                }
                nm.createNotificationChannels(listOf(pomoTimer, countdown, taskCh, habitCh))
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

    fun ensureAllChannels(context: Context) {
        TaskReminderReceiver.ensureAllChannels(context)
    }

    fun cancelForTask(context: Context, taskId: String) {
        runCatching {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pi = PendingIntent.getBroadcast(
                context,
                taskId.hashCode(),
                Intent(context, TaskReminderReceiver::class.java).apply {
                    action = TaskReminderReceiver.ACTION_FIRE
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            am.cancel(pi)
        }
    }

    fun syncTasks(context: Context, oldTasks: List<TaskItem>, newTasks: List<TaskItem>) {
        val oldMap = oldTasks.associateBy { it.id }
        val newMap = newTasks.associateBy { it.id }
        oldMap.keys.filter { it !in newMap }.forEach { cancelForTask(context, it) }
        newTasks.forEach { t ->
            val prev = oldMap[t.id]
            val changed = prev == null ||
                prev.dueDateIso != t.dueDateIso ||
                prev.startMinutes != t.startMinutes ||
                prev.durationMinutes != t.durationMinutes ||
                prev.reminder != t.reminder ||
                prev.repeatRule != t.repeatRule ||
                prev.completed != t.completed ||
                prev.wontDo != t.wontDo ||
                prev.title != t.title
            if (changed) {
                if (t.completed || t.wontDo || t.reminder == ReminderOption.NONE || t.startMinutes == null) {
                    cancelForTask(context, t.id)
                } else {
                    scheduleForTask(context, t)
                }
            }
        }
    }

    fun scheduleHabitTime(context: Context, habitId: String, habitName: String, timeStr: String, forceNextDay: Boolean = false) {
        runCatching {
            val parts = timeStr.trim().split(":")
            if (parts.size != 2) return
            val hour = parts[0].toIntOrNull()?.coerceIn(0, 23) ?: return
            val minute = parts[1].toIntOrNull()?.coerceIn(0, 59) ?: return
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (forceNextDay || timeInMillis <= System.currentTimeMillis()) {
                    add(Calendar.DAY_OF_YEAR, 1)
                }
            }
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val reqCode = (habitId + timeStr).hashCode()
            val pi = PendingIntent.getBroadcast(
                context,
                reqCode,
                Intent(context, TaskReminderReceiver::class.java).apply {
                    action = TaskReminderReceiver.ACTION_HABIT_FIRE
                    putExtra(TaskReminderReceiver.EXTRA_HABIT_ID, habitId)
                    putExtra(TaskReminderReceiver.EXTRA_HABIT_NAME, habitName)
                    putExtra(TaskReminderReceiver.EXTRA_HABIT_TIME, timeStr)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val triggerMs = cal.timeInMillis
            val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
            try {
                if (canExact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
                } else {
                    am.set(AlarmManager.RTC_WAKEUP, triggerMs, pi)
                }
            } catch (_: SecurityException) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
                } else {
                    am.set(AlarmManager.RTC_WAKEUP, triggerMs, pi)
                }
            }
        }
    }

    fun cancelHabitTime(context: Context, habitId: String, timeStr: String) {
        runCatching {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pi = PendingIntent.getBroadcast(
                context,
                (habitId + timeStr).hashCode(),
                Intent(context, TaskReminderReceiver::class.java).apply {
                    action = TaskReminderReceiver.ACTION_HABIT_FIRE
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            am.cancel(pi)
        }
    }

    fun scheduleForHabit(context: Context, habit: HabitItem) {
        habit.reminders.forEach { timeStr ->
            scheduleHabitTime(context, habit.id, habit.name, timeStr, forceNextDay = false)
        }
    }

    fun syncHabits(context: Context, oldHabits: List<HabitItem>, newHabits: List<HabitItem>) {
        val oldMap = oldHabits.associateBy { it.id }
        val newMap = newHabits.associateBy { it.id }
        oldMap.values.filter { it.id !in newMap }.forEach { h ->
            h.reminders.forEach { t -> cancelHabitTime(context, h.id, t) }
        }
        newHabits.forEach { h ->
            val prev = oldMap[h.id]
            if (prev == null || prev.reminders != h.reminders || prev.name != h.name) {
                prev?.reminders?.filter { it !in h.reminders }?.forEach { t -> cancelHabitTime(context, h.id, t) }
                scheduleForHabit(context, h)
            }
        }
    }

    fun rescheduleAll(context: Context) {
        runCatching {
            val state = TaktRepository(context).loadState()
            state.tasks.filter { !it.completed && it.reminder != ReminderOption.NONE }.forEach { task ->
                scheduleForTask(context, task)
            }
            state.habits.forEach { habit ->
                scheduleForHabit(context, habit)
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
                RepeatRule.CUSTOM -> {
                    val step = task.repeatInterval.coerceAtLeast(1)
                    when (task.repeatUnit) {
                        "DAY" -> baseCal.add(Calendar.DAY_OF_YEAR, step)
                        "WEEK" -> baseCal.add(Calendar.WEEK_OF_YEAR, step)
                        "MONTH" -> baseCal.add(Calendar.MONTH, step)
                        "YEAR" -> baseCal.add(Calendar.YEAR, step)
                        else -> baseCal.add(Calendar.DAY_OF_YEAR, step)
                    }
                }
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
