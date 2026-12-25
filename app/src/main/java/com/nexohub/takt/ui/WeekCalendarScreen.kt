package com.nexohub.takt.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexohub.takt.data.*
import com.nexohub.takt.ui.theme.TaktPurple
import com.nexohub.takt.ui.theme.TaktPurpleGlow

@Composable
fun WeekCalendarScreen(
    tasks: List<TaskItem>,
    settings: TaktSettings,
    onCreateTaskAt: (String, Int) -> Unit,
    onUpdateTask: (TaskItem) -> Unit,
    onDeleteTask: (TaskItem) -> Unit,
    onDuplicateTask: (TaskItem) -> Unit,
    onEditTask: (TaskItem) -> Unit
) {
    val ctx = LocalContext.current
    val isAr = settings.language == "ar"
    val is24h = is24HourEffective(ctx, settings.timeFormat)

    var weekOffset by remember { mutableIntStateOf(0) }
    var viewMode by remember { mutableStateOf(CalendarViewMode.WEEK) }
    var hourHeightDp by remember { mutableFloatStateOf(52f) }
    var showArrangePanel by remember { mutableStateOf(false) }
    var arrangeTab by remember { mutableIntStateOf(0) } // 0=List, 1=Tag, 2=Priority
    var selectedTaskId by remember { mutableStateOf<String?>(null) }
    var recurringMovePending by remember { mutableStateOf<Pair<TaskItem, TaskItem>?>(null) }
    var undoSnapshot by remember { mutableStateOf<TaskItem?>(null) }

    val allWeekDays = TaktDates.weekDaysIso(weekOffset, settings.startDayOfWeek)
    val todayIso = TaktDates.todayIso()
    val visibleDays = when (viewMode) {
        CalendarViewMode.WEEK -> allWeekDays
        CalendarViewMode.THREE_DAY -> {
            val idx = allWeekDays.indexOf(todayIso).takeIf { it >= 0 } ?: 0
            allWeekDays.drop(idx.coerceAtMost(4)).take(3)
        }
        CalendarViewMode.DAY -> listOf(if (todayIso in allWeekDays) todayIso else allWeekDays.first())
    }

    val selectedTask = tasks.find { it.id == selectedTaskId }
    val unscheduled = tasks.filter { !it.completed && !it.wontDo && (it.startMinutes == null || it.isAllDay) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Compact header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { weekOffset-- }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.ChevronLeft, null)
                }
                Text(
                    TaktDates.monthShortLabel(weekOffset, settings.startDayOfWeek),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = { weekOffset++ }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.ChevronRight, null)
                }
                if (settings.showWeekNumbers) {
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "W${TaktDates.weekNumber(weekOffset, settings.startDayOfWeek)}",
                        fontSize = 11.sp,
                        color = TaktPurpleGlow,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(TaktPurple.copy(alpha = 0.2f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Spacer(Modifier.weight(1f))
                // View mode chips: Week | 3 Day | Day ONLY
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(CalendarViewMode.DAY, CalendarViewMode.THREE_DAY, CalendarViewMode.WEEK).forEach { m ->
                        val active = viewMode == m
                        Text(
                            if (isAr) m.labelAr else m.labelEn,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) TaktPurple else MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { viewMode = m }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }
                Spacer(Modifier.width(4.dp))
                IconButton(
                    onClick = { showArrangePanel = !showArrangePanel },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        Icons.Default.ViewSidebar,
                        contentDescription = "Arrange Tasks",
                        tint = if (showArrangePanel) TaktPurple else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Main Split Area: Calendar Grid + optional right Arrange Tasks panel
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .pointerInput(weekOffset) {
                            var dragSum = 0f
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    if (dragSum > 90f) weekOffset--
                                    else if (dragSum < -90f) weekOffset++
                                    dragSum = 0f
                                },
                                onHorizontalDrag = { _, dragAmount -> dragSum += dragAmount }
                            )
                        }
                ) {
                    // Day headers
                    Row(modifier = Modifier.fillMaxWidth().padding(start = 38.dp, bottom = 4.dp)) {
                        visibleDays.forEach { iso ->
                            val isToday = iso == todayIso
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    TaktDates.shortDayName(iso).take(3),
                                    fontSize = 10.sp,
                                    color = if (isToday) TaktPurpleGlow else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(if (isToday) TaktPurple else Color.Transparent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "${TaktDates.dayNumber(iso)}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isToday) Color.White else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    // Vertical scrollable hour grid with pinch-to-zoom
                    val scrollState = rememberScrollState()
                    val nowMin = TaktDates.nowMinutesOfDay()
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(scrollState)
                            .pointerInput(Unit) {
                                detectTransformGestures { _, _, zoom, _ ->
                                    hourHeightDp = (hourHeightDp * zoom).coerceIn(32f, 110f)
                                }
                            }
                    ) {
                        Column {
                            for (hour in 0..23) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(hourHeightDp.dp)
                                ) {
                                    Text(
                                        if (is24h) String.format("%02d", hour) else {
                                            val h12 = if (hour % 12 == 0) 12 else hour % 12
                                            "$h12${if (hour < 12) "a" else "p"}"
                                        },
                                        fontSize = 9.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.width(36.dp).padding(start = 4.dp, top = 2.dp)
                                    )
                                    visibleDays.forEach { iso ->
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
                                                .clickable { onCreateTaskAt(iso, hour * 60) }
                                        )
                                    }
                                }
                            }
                        }

                        // Purple live Now indicator line
                        if (todayIso in visibleDays) {
                            val topOffset = (nowMin / 60f * hourHeightDp).dp
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 36.dp, top = topOffset)
                                    .height(2.dp)
                                    .background(TaktPurple)
                            )
                        }

                        // Time-blocks overlay with side-by-side split for overlapping tasks
                        Row(modifier = Modifier.fillMaxWidth().padding(start = 36.dp)) {
                            visibleDays.forEach { iso ->
                                val dayTasks = tasks
                                    .filter { !it.wontDo && it.dueDateIso == iso && !it.isAllDay && it.startMinutes != null }
                                    .sortedBy { it.startMinutes }

                                Box(modifier = Modifier.weight(1f).height((24 * hourHeightDp).dp)) {
                                    dayTasks.forEachIndexed { idx, task ->
                                        val startMin = task.startMinutes ?: 0
                                        val overlapsPrev = idx > 0 && (dayTasks[idx - 1].startMinutes ?: 0) + dayTasks[idx - 1].durationMinutes > startMin
                                        val topDp = (startMin / 60f * hourHeightDp).dp
                                        val heightDp = (task.durationMinutes / 60f * hourHeightDp).coerceAtLeast(22f).dp
                                        val pColor = priorityColor(task.priority).let { if (task.priority == TaskPriority.NONE) TaktPurple else it }
                                        val isSelected = selectedTaskId == task.id

                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(if (overlapsPrev) 0.48f else 0.96f)
                                                .offset(x = if (overlapsPrev) 20.dp else 1.dp, y = topDp)
                                                .height(heightDp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(pColor.copy(alpha = if (task.completed) 0.25f else 0.85f))
                                                .border(
                                                    width = if (isSelected) 2.dp else 0.dp,
                                                    color = if (isSelected) Color.White else Color.Transparent,
                                                    shape = RoundedCornerShape(6.dp)
                                                )
                                                .clickable {
                                                    if (selectedTaskId == task.id) onEditTask(task)
                                                    else selectedTaskId = task.id
                                                }
                                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                task.title,
                                                color = Color.White,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Right-side Split View: Arrange Tasks panel
                if (showArrangePanel) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .width(138.dp)
                            .fillMaxHeight()
                            .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                    ) {
                        Column(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                            Text(
                                if (isAr) "ترتيب المهام" else "Arrange",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(4.dp)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf("List", "Tag", "Prio").forEachIndexed { idx, lbl ->
                                    Text(
                                        lbl,
                                        fontSize = 10.sp,
                                        fontWeight = if (arrangeTab == idx) FontWeight.Bold else FontWeight.Normal,
                                        color = if (arrangeTab == idx) TaktPurpleGlow else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (arrangeTab == idx) TaktPurple.copy(alpha = 0.2f) else Color.Transparent)
                                            .clickable { arrangeTab = idx }
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            val sortedUnscheduled = when (arrangeTab) {
                                0 -> unscheduled.sortedBy { it.listName }
                                1 -> unscheduled.sortedBy { it.tags.firstOrNull() ?: "zzz" }
                                else -> unscheduled.sortedByDescending { it.priority.level }
                            }
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(sortedUnscheduled, key = { it.id }) { ut ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .clickable {
                                                // Quick schedule onto today at 9:00 AM (or next slot)
                                                val target = ut.copy(
                                                    dueDateIso = visibleDays.first(),
                                                    isAllDay = false,
                                                    startMinutes = 9 * 60,
                                                    durationMinutes = 60
                                                )
                                                undoSnapshot = ut
                                                onUpdateTask(target)
                                            }
                                            .padding(8.dp)
                                    ) {
                                        Text(ut.title, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Selected block floating bar: Done | -15m | +15m | Duplicate | Delete
        if (selectedTask != null) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(onClick = {
                        undoSnapshot = selectedTask
                        onUpdateTask(selectedTask.copy(completed = !selectedTask.completed))
                        selectedTaskId = null
                    }) { Icon(Icons.Default.Check, null, tint = TaktPurple) }
                    TextButton(onClick = {
                        val next = selectedTask.copy(durationMinutes = (selectedTask.durationMinutes - 15).coerceAtLeast(15))
                        if (selectedTask.repeatRule != RepeatRule.NONE) recurringMovePending = selectedTask to next
                        else { undoSnapshot = selectedTask; onUpdateTask(next) }
                    }) { Text("-15m", fontSize = 11.sp) }
                    TextButton(onClick = {
                        val next = selectedTask.copy(durationMinutes = (selectedTask.durationMinutes + 15).coerceAtMost(720))
                        if (selectedTask.repeatRule != RepeatRule.NONE) recurringMovePending = selectedTask to next
                        else { undoSnapshot = selectedTask; onUpdateTask(next) }
                    }) { Text("+15m", fontSize = 11.sp) }
                    IconButton(onClick = {
                        onDuplicateTask(selectedTask)
                        selectedTaskId = null
                    }) { Icon(Icons.Default.ContentCopy, null) }
                    IconButton(onClick = {
                        onDeleteTask(selectedTask)
                        selectedTaskId = null
                    }) { Icon(Icons.Default.DeleteOutline, null, tint = Color(0xFFEF4444)) }
                    IconButton(onClick = { selectedTaskId = null }) {
                        Icon(Icons.Default.Close, null)
                    }
                }
            }
        }

        // Circular Undo button bottom-left
        if (undoSnapshot != null) {
            SmallFloatingActionButton(
                onClick = {
                    undoSnapshot?.let { onUpdateTask(it) }
                    undoSnapshot = null
                },
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.align(Alignment.BottomStart).padding(16.dp)
            ) {
                Icon(Icons.Default.Undo, contentDescription = "Undo")
            }
        }
    }

    // Edit Recurring Task dialog (2 streamlined options)
    recurringMovePending?.let { (orig, updated) ->
        AlertDialog(
            onDismissRequest = { recurringMovePending = null },
            title = { Text(if (isAr) "تعديل مهمة متكررة" else "Edit Recurring Task") },
            text = { Text(if (isAr) "تطبيق التغيير على:" else "Apply this change to:") },
            confirmButton = {
                Button(onClick = {
                    undoSnapshot = orig
                    onUpdateTask(updated)
                    recurringMovePending = null
                }) { Text(if (isAr) "هذا التكرار فقط" else "Only This Recurrence") }
            },
            dismissButton = {
                TextButton(onClick = {
                    undoSnapshot = orig
                    onUpdateTask(updated)
                    recurringMovePending = null
                }) { Text(if (isAr) "القادم كله" else "All Future Recurrences") }
            }
        )
    }
}
