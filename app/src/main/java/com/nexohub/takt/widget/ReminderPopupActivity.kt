package com.nexohub.takt.widget

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexohub.takt.MainActivity
import com.nexohub.takt.data.RepeatRule
import com.nexohub.takt.data.TaktDates
import com.nexohub.takt.data.TaktRepository
import com.nexohub.takt.data.ThemeMode
import com.nexohub.takt.data.TimeFormatMode
import com.nexohub.takt.ui.theme.TaktPurple
import com.nexohub.takt.ui.theme.TaktPurpleGlow
import com.nexohub.takt.ui.theme.TaktTheme

class ReminderPopupActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }

        val repo = TaktRepository(this)
        val state = repo.loadState()
        val isAr = state.settings.language == "ar"
        val is24h = state.settings.timeFormat == TimeFormatMode.H24 ||
            (state.settings.timeFormat == TimeFormatMode.SYSTEM && android.text.format.DateFormat.is24HourFormat(this))
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val isHabit = intent.getBooleanExtra(TaskReminderReceiver.EXTRA_IS_HABIT, false)
        val habitId = if (isHabit) intent.getStringExtra(TaskReminderReceiver.EXTRA_HABIT_ID) else null
        val habitTime = if (isHabit) intent.getStringExtra(TaskReminderReceiver.EXTRA_HABIT_TIME).orEmpty() else ""
        val taskId = if (!isHabit) intent.getStringExtra(TaskReminderReceiver.EXTRA_TASK_ID) else null

        if ((isHabit && habitId.isNullOrBlank()) || (!isHabit && taskId.isNullOrBlank())) {
            finish()
            return
        }

        // Play the reminder sound ONCE from the card itself (top notification banner is silent)
        runCatching {
            val customUriStr = state.settings.customRingtoneUri
            val uri = if (customUriStr.isNotBlank()) Uri.parse(customUriStr)
            else RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            if (uri != null) RingtoneManager.getRingtone(this, uri)?.play()
        }

        val initialHabit = if (isHabit) state.habits.find { it.id == habitId } else null
        val initialTask = if (!isHabit) state.tasks.find { it.id == taskId } else null

        val notifId = if (isHabit) (habitId + habitTime).hashCode() else taskId.hashCode()
        val title = if (isHabit) {
            initialHabit?.name ?: intent.getStringExtra(TaskReminderReceiver.EXTRA_HABIT_NAME) ?: "Habit"
        } else {
            initialTask?.title ?: intent.getStringExtra(TaskReminderReceiver.EXTRA_TASK_TITLE) ?: "Takt Reminder"
        }
        val listName = if (isHabit) (if (isAr) "عادة" else "Habit") else (initialTask?.listName ?: "Inbox")
        val dateStr = if (isHabit) {
            if (isAr) "اليوم" else "Today"
        } else {
            initialTask?.dueDateIso?.takeIf { it.isNotBlank() }?.let { TaktDates.friendlyDateLabel(it, isAr) } ?: ""
        }
        val timeRangeStr = if (isHabit) {
            habitTime
        } else {
            initialTask?.startMinutes?.let { sm ->
                val endM = (sm + initialTask.durationMinutes) % 1440
                "${TaktDates.formatMinutes(sm, is24h)} - ${TaktDates.formatMinutes(endM, is24h)}"
            } ?: ""
        }

        setContent {
            TaktTheme(ThemeMode.DARK) {
                var showSnoozeGrid by remember { mutableStateOf(false) }
                var subtasks by remember { mutableStateOf(initialTask?.subtasks.orEmpty()) }
                var descriptionText by remember { mutableStateOf(initialTask?.description.orEmpty()) }
                val visibleSubtasks = subtasks.filter { it.title.isNotBlank() }
                val descLines = descriptionText.lines()
                val inlineCheckIndices = descLines.mapIndexedNotNull { idx, raw ->
                    val tr = raw.trimStart()
                    if (tr.startsWith("- [ ] ") || tr.startsWith("- [x] ") || tr.startsWith("- [X] ")) idx else null
                }
                val todayIso = remember { TaktDates.todayIso() }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.50f))
                        .clickable { finish() }
                        .navigationBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 18.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = Color(0xFF1C1728),
                        shadowElevation = 14.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = false) {}
                    ) {
                        Column(
                            modifier = Modifier.padding(26.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            if (!showSnoozeGrid) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        listOf(dateStr, timeRangeStr).filter { it.isNotBlank() }.joinToString(", "),
                                        color = TaktPurpleGlow,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(listName, color = Color.LightGray, fontSize = 14.sp)
                                    Spacer(Modifier.width(8.dp))
                                    if (!isHabit && taskId != null) {
                                        IconButton(
                                            onClick = {
                                                nm.cancel(notifId)
                                                startActivity(Intent(this@ReminderPopupActivity, MainActivity::class.java).apply {
                                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                                    putExtra("open_reminder_task_id", taskId)
                                                })
                                                finish()
                                            },
                                            modifier = Modifier.size(30.dp)
                                        ) { Icon(Icons.Default.Timer, null, tint = Color.LightGray, modifier = Modifier.size(19.dp)) }
                                    }
                                    IconButton(
                                        onClick = { finish() },
                                        modifier = Modifier.size(30.dp)
                                    ) { Icon(Icons.Default.Close, null, tint = Color.LightGray, modifier = Modifier.size(19.dp)) }
                                }

                                Text(
                                    title,
                                    color = Color.White,
                                    fontSize = 26.sp,
                                    lineHeight = 31.sp,
                                    fontWeight = FontWeight.Bold
                                )

                                if (isHabit && !initialHabit?.quote.isNullOrBlank()) {
                                    Text(
                                        initialHabit?.quote.orEmpty(),
                                        color = Color.LightGray.copy(alpha = 0.8f),
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp
                                    )
                                }

                                if (!isHabit && taskId != null && (visibleSubtasks.isNotEmpty() || inlineCheckIndices.isNotEmpty())) {
                                    val subDone = visibleSubtasks.count { it.completed }
                                    val inlineDone = inlineCheckIndices.count { idx ->
                                        val tr = descLines[idx].trimStart()
                                        tr.startsWith("- [x] ") || tr.startsWith("- [X] ")
                                    }
                                    val totalItems = visibleSubtasks.size + inlineCheckIndices.size
                                    val doneCount = subDone + inlineDone
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(Color(0xFF251F36))
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            if (isAr) "القائمة الفرعية ($doneCount/$totalItems)" else "Checklist ($doneCount/$totalItems)",
                                            color = TaktPurpleGlow,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                                        )
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(max = 260.dp)
                                                .verticalScroll(rememberScrollState()),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            visibleSubtasks.forEach { st ->
                                                val toggleSubtask: (Boolean) -> Unit = { checked ->
                                                    val nextSubs = subtasks.map {
                                                        if (it.id == st.id) it.copy(completed = checked) else it
                                                    }
                                                    subtasks = nextSubs
                                                    val realSubs = nextSubs.filter { it.title.isNotBlank() }
                                                    val allDone = realSubs.isNotEmpty() && realSubs.all { it.completed } && inlineCheckIndices.isEmpty()
                                                    val cur = repo.loadState()
                                                    val nextTasks = cur.tasks.map { t ->
                                                        if (t.id == taskId) {
                                                            if (t.repeatRule != RepeatRule.NONE) {
                                                                val nextDates = when {
                                                                    allDone -> (t.completedDates + todayIso).distinct()
                                                                    !checked -> t.completedDates - todayIso
                                                                    else -> t.completedDates
                                                                }
                                                                t.copy(subtasks = nextSubs, completedDates = nextDates)
                                                            } else {
                                                                val nextParentDone = when {
                                                                    allDone -> true
                                                                    !checked && t.completed -> false
                                                                    else -> t.completed
                                                                }
                                                                t.copy(subtasks = nextSubs, completed = nextParentDone)
                                                            }
                                                        } else t
                                                    }
                                                    repo.saveState(cur.copy(tasks = nextTasks))
                                                    TaktWidgetProvider.refreshAll(this@ReminderPopupActivity)
                                                    if (allDone) {
                                                        nm.cancel(notifId)
                                                        Toast.makeText(
                                                            this@ReminderPopupActivity,
                                                            if (isAr) "تم إتمام المهمة" else "Task completed",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                        finish()
                                                    }
                                                }
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .clickable { toggleSubtask(!st.completed) }
                                                        .padding(vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Checkbox(
                                                        checked = st.completed,
                                                        onCheckedChange = toggleSubtask,
                                                        colors = CheckboxDefaults.colors(
                                                            checkedColor = TaktPurple,
                                                            uncheckedColor = Color.LightGray.copy(alpha = 0.7f),
                                                            checkmarkColor = Color.White
                                                        ),
                                                        modifier = Modifier.size(34.dp)
                                                    )
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(
                                                        st.title,
                                                        color = if (st.completed) Color.LightGray.copy(alpha = 0.6f) else Color.White,
                                                        fontSize = 15.sp,
                                                        lineHeight = 20.sp,
                                                        textDecoration = if (st.completed) TextDecoration.LineThrough else TextDecoration.None,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                }
                                            }
                                            inlineCheckIndices.forEach { lineIdx ->
                                                val tr = descLines[lineIdx].trimStart()
                                                val isChecked = tr.startsWith("- [x] ") || tr.startsWith("- [X] ")
                                                val label = tr.drop(6)
                                                val toggleInline: (Boolean) -> Unit = { nextChecked ->
                                                    val mut = descLines.toMutableList()
                                                    mut[lineIdx] = (if (nextChecked) "- [x] " else "- [ ] ") + label
                                                    val nextDesc = mut.joinToString("\n")
                                                    descriptionText = nextDesc
                                                    val cur = repo.loadState()
                                                    repo.saveState(
                                                        cur.copy(
                                                            tasks = cur.tasks.map { t ->
                                                                if (t.id == taskId) t.copy(description = nextDesc) else t
                                                            }
                                                        )
                                                    )
                                                    TaktWidgetProvider.refreshAll(this@ReminderPopupActivity)
                                                }
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .clickable { toggleInline(!isChecked) }
                                                        .padding(vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Checkbox(
                                                        checked = isChecked,
                                                        onCheckedChange = toggleInline,
                                                        colors = CheckboxDefaults.colors(
                                                            checkedColor = TaktPurple,
                                                            uncheckedColor = Color.LightGray.copy(alpha = 0.7f),
                                                            checkmarkColor = Color.White
                                                        ),
                                                        modifier = Modifier.size(34.dp)
                                                    )
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(
                                                        label,
                                                        color = if (isChecked) Color.LightGray.copy(alpha = 0.6f) else Color.White,
                                                        fontSize = 15.sp,
                                                        lineHeight = 20.sp,
                                                        textDecoration = if (isChecked) TextDecoration.LineThrough else TextDecoration.None,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    if (isHabit && habitId != null) {
                                        Button(
                                            onClick = {
                                                val cur = repo.loadState()
                                                repo.saveState(
                                                    cur.copy(
                                                        habits = cur.habits.map { h ->
                                                            if (h.id == habitId) {
                                                                h.copy(
                                                                    skippedDates = (h.skippedDates + todayIso).distinct(),
                                                                    completedDates = h.completedDates - todayIso
                                                                )
                                                            } else h
                                                        }
                                                    )
                                                )
                                                nm.cancel(notifId)
                                                TaktWidgetProvider.refreshAll(this@ReminderPopupActivity)
                                                Toast.makeText(
                                                    this@ReminderPopupActivity,
                                                    if (isAr) "تم تخطي اليوم (الستريك محفوظ)" else "Skipped (streak preserved)",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                                finish()
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF334155)),
                                            modifier = Modifier.weight(0.9f).height(58.dp),
                                            shape = RoundedCornerShape(16.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp)
                                        ) { Text(if (isAr) "تخطي" else "Skip", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                                    }
                                    Button(
                                        onClick = { showSnoozeGrid = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2D2640)),
                                        modifier = Modifier.weight(1f).height(58.dp),
                                        shape = RoundedCornerShape(16.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp)
                                    ) { Text(if (isAr) "تأجيل" else "Snooze", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
                                    Button(
                                        onClick = {
                                            val cur = repo.loadState()
                                            if (isHabit && habitId != null) {
                                                repo.saveState(
                                                    cur.copy(
                                                        habits = cur.habits.map { h ->
                                                            if (h.id == habitId) h.copy(completedDates = (h.completedDates + todayIso).distinct()) else h
                                                        }
                                                    )
                                                )
                                                nm.cancel(notifId)
                                                TaktWidgetProvider.refreshAll(this@ReminderPopupActivity)
                                                Toast.makeText(this@ReminderPopupActivity, if (isAr) "تم إتمام العادة" else "Habit completed", Toast.LENGTH_SHORT).show()
                                                finish()
                                            } else if (taskId != null) {
                                                repo.saveState(
                                                    cur.copy(
                                                        tasks = cur.tasks.map {
                                                            if (it.id == taskId) {
                                                                if (it.repeatRule != RepeatRule.NONE) {
                                                                    it.copy(completedDates = (it.completedDates + todayIso).distinct())
                                                                } else {
                                                                    it.copy(completed = true)
                                                                }
                                                            } else it
                                                        }
                                                    )
                                                )
                                                nm.cancel(notifId)
                                                TaktWidgetProvider.refreshAll(this@ReminderPopupActivity)
                                                Toast.makeText(this@ReminderPopupActivity, if (isAr) "تم إتمام المهمة" else "Task completed", Toast.LENGTH_SHORT).show()
                                                finish()
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = TaktPurple),
                                        modifier = Modifier.weight(1f).height(58.dp),
                                        shape = RoundedCornerShape(16.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp)
                                    ) { Text(if (isAr) "إتمام" else "Complete", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                                }
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { showSnoozeGrid = false }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White)
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (isAr) "تأجيل التذكير" else "Snooze", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                                }
                                val snoozeOpts = listOf(
                                    "15m" to 15L,
                                    "30m" to 30L,
                                    "1h" to 60L,
                                    "3h" to 180L,
                                    "Tomorrow" to 1440L,
                                    "Next 2d" to 2880L
                                )
                                val scheduleSnooze: (String, Long) -> Unit = { lbl, mins ->
                                    val triggerAt = System.currentTimeMillis() + mins * 60_000L
                                    if (isHabit && habitId != null) {
                                        TaskReminderScheduler.scheduleAt(this@ReminderPopupActivity, "habit_$habitId", title, triggerAt, isHabit = true, habitId = habitId, habitTime = habitTime)
                                    } else if (taskId != null) {
                                        TaskReminderScheduler.scheduleAt(this@ReminderPopupActivity, taskId, title, triggerAt)
                                    }
                                    nm.cancel(notifId)
                                    Toast.makeText(this@ReminderPopupActivity, "Snoozed $lbl", Toast.LENGTH_SHORT).show()
                                    finish()
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    snoozeOpts.take(3).forEach { (lbl, mins) ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = Color(0xFF2D2640),
                                            modifier = Modifier.weight(1f).clickable { scheduleSnooze(lbl, mins) }
                                        ) {
                                            Text(lbl, color = TaktPurpleGlow, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 15.dp).wrapContentWidth(Alignment.CenterHorizontally))
                                        }
                                    }
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    snoozeOpts.drop(3).forEach { (lbl, mins) ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = Color(0xFF2D2640),
                                            modifier = Modifier.weight(1f).clickable { scheduleSnooze(lbl, mins) }
                                        ) {
                                            Text(lbl, color = TaktPurpleGlow, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 15.dp).wrapContentWidth(Alignment.CenterHorizontally))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
