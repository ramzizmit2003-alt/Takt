package com.nexohub.takt.widget

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexohub.takt.MainActivity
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
        val taskId = intent.getStringExtra(TaskReminderReceiver.EXTRA_TASK_ID) ?: run { finish(); return }
        val fallbackTitle = intent.getStringExtra(TaskReminderReceiver.EXTRA_TASK_TITLE) ?: "Takt Reminder"
        val repo = TaktRepository(this)
        val state = repo.loadState()
        val task = state.tasks.find { it.id == taskId }
        val isAr = state.settings.language == "ar"
        val is24h = state.settings.timeFormat == TimeFormatMode.H24 ||
            (state.settings.timeFormat == TimeFormatMode.SYSTEM && android.text.format.DateFormat.is24HourFormat(this))
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val title = task?.title ?: fallbackTitle
        val listName = task?.listName ?: "Inbox"
        val dateStr = if (!task?.dueDateIso.isNullOrBlank()) TaktDates.friendlyDateLabel(task!!.dueDateIso, isAr) else ""
        val timeRangeStr = task?.startMinutes?.let { sm ->
            val endM = (sm + task.durationMinutes) % 1440
            "${TaktDates.formatMinutes(sm, is24h)} - ${TaktDates.formatMinutes(endM, is24h)}"
        } ?: ""

        setContent {
            TaktTheme(ThemeMode.DARK) {
                var showSnoozeGrid by remember { mutableStateOf(false) }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f))
                        .clickable { finish() }
                        .navigationBarsPadding()
                        .padding(horizontal = 10.dp, vertical = 18.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = Color(0xFF1C1728),
                        shadowElevation = 12.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = false) {}
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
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
                                    IconButton(
                                        onClick = {
                                            nm.cancel(taskId.hashCode())
                                            startActivity(Intent(this@ReminderPopupActivity, MainActivity::class.java).apply {
                                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                                putExtra("open_reminder_task_id", taskId)
                                            })
                                            finish()
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) { Icon(Icons.Default.Timer, null, tint = Color.LightGray, modifier = Modifier.size(18.dp)) }
                                    IconButton(
                                        onClick = { finish() },
                                        modifier = Modifier.size(28.dp)
                                    ) { Icon(Icons.Default.Close, null, tint = Color.LightGray, modifier = Modifier.size(18.dp)) }
                                }
                                Text(title, color = Color.White, fontSize = 24.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = { showSnoozeGrid = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2D2640)),
                                        modifier = Modifier.weight(1f).height(54.dp),
                                        shape = RoundedCornerShape(16.dp)
                                    ) { Text(if (isAr) "تأجيل" else "Snooze", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
                                    Button(
                                        onClick = {
                                            val cur = repo.loadState()
                                            repo.saveState(cur.copy(tasks = cur.tasks.map { if (it.id == taskId) it.copy(completed = true) else it }))
                                            nm.cancel(taskId.hashCode())
                                            TaktWidgetProvider.refreshAll(this@ReminderPopupActivity)
                                            Toast.makeText(this@ReminderPopupActivity, if (isAr) "تم إتمام المهمة" else "Task completed", Toast.LENGTH_SHORT).show()
                                            finish()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = TaktPurple),
                                        modifier = Modifier.weight(1f).height(54.dp),
                                        shape = RoundedCornerShape(16.dp)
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
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    snoozeOpts.take(3).forEach { (lbl, mins) ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = Color(0xFF2D2640),
                                            modifier = Modifier.weight(1f).clickable {
                                                TaskReminderScheduler.scheduleAt(this@ReminderPopupActivity, taskId, title, System.currentTimeMillis() + mins * 60_000L)
                                                nm.cancel(taskId.hashCode())
                                                Toast.makeText(this@ReminderPopupActivity, "Snoozed $lbl", Toast.LENGTH_SHORT).show()
                                                finish()
                                            }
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
                                            modifier = Modifier.weight(1f).clickable {
                                                TaskReminderScheduler.scheduleAt(this@ReminderPopupActivity, taskId, title, System.currentTimeMillis() + mins * 60_000L)
                                                nm.cancel(taskId.hashCode())
                                                Toast.makeText(this@ReminderPopupActivity, "Snoozed $lbl", Toast.LENGTH_SHORT).show()
                                                finish()
                                            }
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
