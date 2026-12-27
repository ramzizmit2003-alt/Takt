package com.nexohub.takt.widget

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexohub.takt.MainActivity
import com.nexohub.takt.data.ReminderOption
import com.nexohub.takt.data.RepeatRule
import com.nexohub.takt.data.TaktDates
import com.nexohub.takt.data.TaktPrioritySync
import com.nexohub.takt.data.TaktQuickParse
import com.nexohub.takt.data.TaktRepository
import com.nexohub.takt.data.TaskItem
import com.nexohub.takt.data.TaskPriority
import com.nexohub.takt.data.ThemeMode
import com.nexohub.takt.data.TimeFormatMode
import com.nexohub.takt.ui.theme.TaktPurple
import com.nexohub.takt.ui.theme.TaktTheme

class QuickAddOverlayActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val defaultDate = intent?.getStringExtra(TaktWidgetProvider.EXTRA_DEFAULT_DATE)
            ?: TaktDates.todayIso()
        val repo = TaktRepository(this)
        val initialState = repo.loadState()
        val is24h = initialState.settings.timeFormat == TimeFormatMode.H24
        val allLists = (listOf("Inbox") + initialState.lists).distinct()
        val allTags = initialState.tags.distinct()

        setContent {
            var title by remember { mutableStateOf("") }
            var description by remember { mutableStateOf("") }
            var selectedDate by remember { mutableStateOf(defaultDate) }
            var selectedStartMin by remember { mutableStateOf<Int?>(null) }
            var selectedReminder by remember { mutableStateOf(ReminderOption.ON_TIME) }
            var selectedRepeat by remember { mutableStateOf(RepeatRule.NONE) }
            var selectedList by remember { mutableStateOf("Inbox") }
            var selectedTag by remember { mutableStateOf<String?>(null) }
            var priority by remember { mutableStateOf(TaskPriority.NONE) }

            var showDateSheet by remember { mutableStateOf(false) }
            var showListMenu by remember { mutableStateOf(false) }
            var showTagMenu by remember { mutableStateOf(false) }

            val focusRequester = remember { FocusRequester() }
            LaunchedEffect(Unit) {
                runCatching { focusRequester.requestFocus() }
            }

            fun submitTask() {
                val raw = title.trim()
                if (raw.isEmpty()) {
                    finish()
                    return
                }
                val parsed = TaktQuickParse.parse(raw)
                val cleanTitle = parsed.cleanTitle.ifBlank { raw }
                val dueIso = parsed.dueDateIso ?: selectedDate
                val finalStartMin = parsed.startMinutes ?: selectedStartMin
                val finalTag = parsed.tag ?: selectedTag
                val state = repo.loadState()
                val newTags = if (!finalTag.isNullOrBlank()) listOf(finalTag) else emptyList()
                val newTask = TaskItem(
                    title = cleanTitle,
                    description = description.trim(),
                    listName = selectedList,
                    dueDateIso = dueIso,
                    startMinutes = finalStartMin,
                    isAllDay = finalStartMin == null,
                    reminder = if (finalStartMin != null) selectedReminder else ReminderOption.NONE,
                    repeatRule = selectedRepeat,
                    priority = priority,
                    quadrant = TaktPrioritySync.priorityToQuadrant(priority),
                    tags = newTags
                )
                val updatedTags = if (!finalTag.isNullOrBlank() && finalTag !in state.tags) {
                    state.tags + finalTag
                } else state.tags
                repo.saveState(state.copy(tasks = listOf(newTask) + state.tasks, tags = updatedTags))
                TaskReminderScheduler.scheduleForTask(this@QuickAddOverlayActivity, newTask)
                TaktWidgetProvider.refreshAll(this@QuickAddOverlayActivity)
                Toast.makeText(
                    this@QuickAddOverlayActivity,
                    "Added to \"$selectedList\"",
                    Toast.LENGTH_SHORT
                ).show()
                finish()
            }

            TaktTheme(ThemeMode.DARK) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Transparent)
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() }
                        ) { finish() }
                        .imePadding(),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 14.dp)
                            .clickable(
                                indication = null,
                                interactionSource = remember { MutableInteractionSource() }
                            ) { /* consume clicks */ },
                        shape = RoundedCornerShape(22.dp),
                        color = Color(0xFF1A142B),
                        tonalElevation = 8.dp
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = title,
                                    onValueChange = { title = it },
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(focusRequester),
                                    placeholder = {
                                        Text(
                                            "What would you like to do?",
                                            fontSize = 14.sp,
                                            color = Color(0xFF9F91C9)
                                        )
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = { submitTask() }),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = Color.Transparent,
                                        unfocusedBorderColor = Color.Transparent,
                                        focusedTextColor = Color(0xFFFAF8FF),
                                        unfocusedTextColor = Color(0xFFFAF8FF),
                                        cursorColor = TaktPurple
                                    )
                                )
                                IconButton(
                                    onClick = {
                                        startActivity(
                                            Intent(this@QuickAddOverlayActivity, MainActivity::class.java).apply {
                                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                                putExtra(TaktWidgetProvider.EXTRA_QUICK_ADD, true)
                                            }
                                        )
                                        finish()
                                    }
                                ) {
                                    Icon(
                                        Icons.Default.OpenInFull,
                                        contentDescription = "Expand",
                                        tint = Color(0xFFA78BFA),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = description,
                                onValueChange = { description = it },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = {
                                    Text(
                                        "Description",
                                        fontSize = 12.sp,
                                        color = Color(0xFF7B6EA5)
                                    )
                                },
                                maxLines = 2,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color.Transparent,
                                    unfocusedBorderColor = Color.Transparent,
                                    focusedTextColor = Color(0xFFE9E2FF),
                                    unfocusedTextColor = Color(0xFFE9E2FF),
                                    cursorColor = TaktPurple
                                )
                            )

                            // Rich toolbar matching TickTick's floating card
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                val todayIso = TaktDates.todayIso()
                                val dateShort = when (selectedDate) {
                                    todayIso -> "Today"
                                    TaktDates.offsetFromTodayIso(1) -> "Tomorrow"
                                    else -> TaktDates.dayNumber(selectedDate).toString() + " " + TaktDates.shortDayName(selectedDate)
                                }
                                val dateLabel = if (selectedStartMin != null) {
                                    "$dateShort, ${TaktDates.formatMinutes(selectedStartMin ?: 0, is24h)}"
                                } else dateShort

                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(TaktPurple.copy(alpha = 0.2f))
                                        .clickable { showDateSheet = true }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Default.CalendarToday,
                                        contentDescription = "Date",
                                        tint = Color(0xFFA78BFA),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        dateLabel,
                                        color = Color(0xFFE9E2FF),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }

                                val flagColor = when (priority) {
                                    TaskPriority.HIGH -> Color(0xFFEF4444)
                                    TaskPriority.MEDIUM -> Color(0xFFF59E0B)
                                    TaskPriority.LOW -> Color(0xFF3B82F6)
                                    TaskPriority.NONE -> Color(0xFF9F91C9)
                                }
                                IconButton(
                                    modifier = Modifier.size(34.dp),
                                    onClick = {
                                        priority = when (priority) {
                                            TaskPriority.NONE -> TaskPriority.HIGH
                                            TaskPriority.HIGH -> TaskPriority.MEDIUM
                                            TaskPriority.MEDIUM -> TaskPriority.LOW
                                            TaskPriority.LOW -> TaskPriority.NONE
                                        }
                                    }
                                ) {
                                    Icon(
                                        Icons.Default.Flag,
                                        contentDescription = "Priority",
                                        tint = flagColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                Box {
                                    IconButton(
                                        modifier = Modifier.size(34.dp),
                                        onClick = { showTagMenu = true }
                                    ) {
                                        Icon(
                                            Icons.Default.Tag,
                                            contentDescription = "Tag",
                                            tint = if (selectedTag != null) TaktPurple else Color(0xFF9F91C9),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showTagMenu,
                                        onDismissRequest = { showTagMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("No Tag") },
                                            onClick = { selectedTag = null; showTagMenu = false }
                                        )
                                        allTags.forEach { tg ->
                                            DropdownMenuItem(
                                                text = { Text("#$tg") },
                                                onClick = { selectedTag = tg; showTagMenu = false }
                                            )
                                        }
                                    }
                                }

                                Box {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { showListMenu = true }
                                            .padding(horizontal = 6.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Inbox,
                                            contentDescription = "List",
                                            tint = Color(0xFFA78BFA),
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            selectedList,
                                            color = Color(0xFFE9E2FF),
                                            fontSize = 11.sp
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showListMenu,
                                        onDismissRequest = { showListMenu = false }
                                    ) {
                                        allLists.forEach { ln ->
                                            DropdownMenuItem(
                                                text = { Text(ln) },
                                                onClick = { selectedList = ln; showListMenu = false }
                                            )
                                        }
                                    }
                                }

                                Spacer(Modifier.weight(1f))

                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(TaktPurple)
                                        .clickable { submitTask() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.Send,
                                        contentDescription = "Add Task",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (showDateSheet) {
                        AlertDialog(
                            onDismissRequest = { showDateSheet = false },
                            title = { Text("Date & Time", fontWeight = FontWeight.Bold) },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        val todayIso = TaktDates.todayIso()
                                        val tomorrowIso = TaktDates.offsetFromTodayIso(1)
                                        val nextWeekIso = TaktDates.offsetFromTodayIso(7)
                                        FilterChip(
                                            selected = selectedDate == todayIso,
                                            onClick = { selectedDate = todayIso },
                                            label = { Text("Today", fontSize = 11.sp) }
                                        )
                                        FilterChip(
                                            selected = selectedDate == tomorrowIso,
                                            onClick = { selectedDate = tomorrowIso },
                                            label = { Text("Tomorrow", fontSize = 11.sp) }
                                        )
                                        FilterChip(
                                            selected = selectedDate == nextWeekIso,
                                            onClick = { selectedDate = nextWeekIso },
                                            label = { Text("+7d", fontSize = 11.sp) }
                                        )
                                    }
                                    Text("Quick Time", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf(9 * 60 to "9:00", 13 * 60 to "13:00", 17 * 60 to "17:00", 20 * 60 to "20:00").forEach { (mins, lbl) ->
                                            FilterChip(
                                                selected = selectedStartMin == mins,
                                                onClick = { selectedStartMin = mins },
                                                label = { Text(lbl, fontSize = 11.sp) }
                                            )
                                        }
                                    }
                                    Text("Reminder", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf(ReminderOption.ON_TIME, ReminderOption.FIVE_MIN, ReminderOption.THIRTY_MIN).forEach { opt ->
                                            FilterChip(
                                                selected = selectedReminder == opt,
                                                onClick = { selectedReminder = opt },
                                                label = { Text(opt.labelEn, fontSize = 10.sp) }
                                            )
                                        }
                                    }
                                    Text("Repeat", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf(RepeatRule.NONE, RepeatRule.DAILY, RepeatRule.WEEKLY).forEach { rule ->
                                            FilterChip(
                                                selected = selectedRepeat == rule,
                                                onClick = { selectedRepeat = rule },
                                                label = { Text(rule.labelEn, fontSize = 10.sp) }
                                            )
                                        }
                                    }
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = {
                                    selectedStartMin = null
                                    selectedRepeat = RepeatRule.NONE
                                    showDateSheet = false
                                }) { Text("Clear") }
                            },
                            confirmButton = {
                                Button(
                                    onClick = { showDateSheet = false },
                                    colors = ButtonDefaults.buttonColors(containerColor = TaktPurple)
                                ) { Text("OK") }
                            }
                        )
                    }
                }
            }
        }
    }
}
