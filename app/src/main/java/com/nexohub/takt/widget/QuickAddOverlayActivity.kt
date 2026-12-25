package com.nexohub.takt.widget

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
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Send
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
import com.nexohub.takt.data.TaktDates
import com.nexohub.takt.data.TaktPrioritySync
import com.nexohub.takt.data.TaktQuickParse
import com.nexohub.takt.data.TaktRepository
import com.nexohub.takt.data.TaskItem
import com.nexohub.takt.data.TaskPriority
import com.nexohub.takt.data.ThemeMode
import com.nexohub.takt.ui.theme.TaktPurple
import com.nexohub.takt.ui.theme.TaktTheme

class QuickAddOverlayActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val defaultDate = intent?.getStringExtra(TaktWidgetProvider.EXTRA_DEFAULT_DATE)
            ?: TaktDates.todayIso()
        val repo = TaktRepository(this)

        setContent {
            var text by remember { mutableStateOf("") }
            var selectedDate by remember { mutableStateOf(defaultDate) }
            var priority by remember { mutableStateOf(TaskPriority.NONE) }
            val focusRequester = remember { FocusRequester() }

            LaunchedEffect(Unit) {
                runCatching { focusRequester.requestFocus() }
            }

            fun submitTask() {
                val raw = text.trim()
                if (raw.isEmpty()) {
                    finish()
                    return
                }
                val parsed = TaktQuickParse.parse(raw)
                val title = parsed.cleanTitle.ifBlank { raw }
                val dueIso = parsed.dueDateIso ?: selectedDate
                val state = repo.loadState()
                val newTags = if (parsed.tag != null) listOf(parsed.tag) else emptyList()
                val newTask = TaskItem(
                    title = title,
                    dueDateIso = dueIso,
                    startMinutes = parsed.startMinutes,
                    isAllDay = parsed.startMinutes == null,
                    priority = priority,
                    quadrant = TaktPrioritySync.priorityToQuadrant(priority),
                    tags = newTags
                )
                val updatedTags = if (parsed.tag != null && parsed.tag !in state.tags) {
                    state.tags + parsed.tag
                } else state.tags
                repo.saveState(state.copy(tasks = listOf(newTask) + state.tasks, tags = updatedTags))
                TaktWidgetProvider.refreshAll(this@QuickAddOverlayActivity)
                Toast.makeText(this@QuickAddOverlayActivity, "Task added", Toast.LENGTH_SHORT).show()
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
                            .padding(horizontal = 12.dp, vertical = 16.dp)
                            .clickable(
                                indication = null,
                                interactionSource = remember { MutableInteractionSource() }
                            ) { /* consume clicks inside card */ },
                        shape = RoundedCornerShape(22.dp),
                        color = Color(0xFF1A142B),
                        tonalElevation = 8.dp
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedTextField(
                                value = text,
                                onValueChange = { text = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester),
                                placeholder = {
                                    Text(
                                        "Add task (e.g. Call Ali tomorrow 5pm #work)",
                                        fontSize = 13.sp,
                                        color = Color(0xFF9F91C9)
                                    )
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { submitTask() }),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = TaktPurple,
                                    unfocusedBorderColor = Color(0xFF342856),
                                    focusedTextColor = Color(0xFFFAF8FF),
                                    unfocusedTextColor = Color(0xFFFAF8FF),
                                    cursorColor = TaktPurple
                                ),
                                shape = RoundedCornerShape(14.dp)
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val todayIso = TaktDates.todayIso()
                                val tomorrowIso = TaktDates.offsetFromTodayIso(1)

                                FilterChip(
                                    selected = selectedDate == todayIso,
                                    onClick = { selectedDate = todayIso },
                                    label = { Text("Today", fontSize = 12.sp) }
                                )
                                FilterChip(
                                    selected = selectedDate == tomorrowIso,
                                    onClick = { selectedDate = tomorrowIso },
                                    label = { Text("Tomorrow", fontSize = 12.sp) }
                                )

                                val flagColor = when (priority) {
                                    TaskPriority.HIGH -> Color(0xFFEF4444)
                                    TaskPriority.MEDIUM -> Color(0xFFF59E0B)
                                    TaskPriority.LOW -> Color(0xFF3B82F6)
                                    TaskPriority.NONE -> Color(0xFF9F91C9)
                                }
                                IconButton(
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
                                        imageVector = Icons.Default.Flag,
                                        contentDescription = "Priority",
                                        tint = flagColor
                                    )
                                }

                                Spacer(Modifier.weight(1f))

                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(TaktPurple)
                                        .clickable { submitTask() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Send,
                                        contentDescription = "Add Task",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
