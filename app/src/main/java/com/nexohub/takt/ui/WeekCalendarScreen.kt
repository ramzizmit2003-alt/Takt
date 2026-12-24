package com.nexohub.takt.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexohub.takt.data.TaktDates
import com.nexohub.takt.data.TaskItem
import com.nexohub.takt.data.TaskPriority
import com.nexohub.takt.ui.theme.ElectricViolet
import com.nexohub.takt.ui.theme.LavenderAccent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeekCalendarScreen(
    tasks: List<TaskItem>,
    availableLists: List<String>,
    availableTags: List<String>,
    isAr: Boolean,
    is24Hour: Boolean,
    onCreateAtSlot: (String, Int) -> Unit,
    onEditTask: (TaskItem) -> Unit,
    onUpdateTaskSchedule: (String, String, Int, Int) -> Unit
) {
    var weekOffset by remember { mutableIntStateOf(0) }
    var hourHeightDp by remember { mutableFloatStateOf(46f) }
    var showMenu by remember { mutableStateOf(false) }
    var showArrangeSheet by remember { mutableStateOf(false) }
    var adjustingBlock by remember { mutableStateOf<TaskItem?>(null) }

    val startHour = 5
    val endHour = 23
    val hourCount = endHour - startHour + 1
    val weekDays = remember(weekOffset) { TaktDates.weekDaysIso(weekOffset) }
    val todayIso = TaktDates.todayIso()
    val monthLabel = TaktDates.monthShortLabel(weekOffset)
    val weekNum = TaktDates.weekNumber(weekOffset)

    Column(modifier = Modifier.fillMaxSize()) {
        // Compact header: Month, W##, prev/next arrows, zoom indicator, 3-dots Arrange Tasks
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = monthLabel,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.width(6.dp))
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = ElectricViolet.copy(alpha = 0.16f)
            ) {
                Text(
                    text = "W$weekNum",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = LavenderAccent,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            IconButton(onClick = { weekOffset-- }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous week", modifier = Modifier.size(18.dp))
            }
            TextButton(onClick = { weekOffset = 0 }) {
                Text(if (isAr) "اليوم" else "Today", fontSize = 11.sp)
            }
            IconButton(onClick = { weekOffset++ }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Outlined.ChevronRight, contentDescription = "Next week", modifier = Modifier.size(18.dp))
            }
            Box {
                IconButton(onClick = { showMenu = true }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = "More", modifier = Modifier.size(19.dp))
                }
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    DropdownMenuItem(
                        text = { Text(if (isAr) "ترتيب المهام (Arrange Tasks)" else "Arrange Tasks") },
                        onClick = {
                            showMenu = false
                            showArrangeSheet = true
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(if (isAr) "إعادة ضبط التكبير" else "Reset zoom") },
                        onClick = {
                            showMenu = false
                            hourHeightDp = 46f
                        }
                    )
                }
            }
        }

        // All 7 days Sun-Sat header with day number next to day name
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 36.dp, end = 4.dp, bottom = 4.dp)
        ) {
            weekDays.forEach { iso ->
                val isToday = iso == todayIso
                val label = TaktDates.shortDayName(iso)
                val dayNum = TaktDates.dayNumber(iso)
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isToday) ElectricViolet else Color.Transparent
                    ) {
                        Text(
                            text = "$label $dayNum",
                            fontSize = 9.5.sp,
                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                            color = if (isToday) Color.White else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.78f),
                            maxLines = 1,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 3.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.12f), thickness = 0.5.dp)

        // Vertical pinch-to-zoom timeline grid with connected continuous blocks
        val verticalScroll = rememberScrollState()
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectTransformGestures { _, _, zoom, _ ->
                        if (zoom != 1f) {
                            hourHeightDp = (hourHeightDp * zoom).coerceIn(28f, 96f)
                        }
                    }
                }
                .verticalScroll(verticalScroll)
        ) {
            val totalHeight = (hourCount * hourHeightDp).dp
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(totalHeight)
            ) {
                val gutterWidth = 36.dp
                val gridWidth = maxWidth - gutterWidth
                val colWidth = gridWidth / 7f

                // Hour labels + thin hairline horizontal dividers
                for (i in 0 until hourCount) {
                    val h = startHour + i
                    val yOffset = (i * hourHeightDp).dp
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .offset(y = yOffset)
                            .height(hourHeightDp.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = if (is24Hour) {
                                String.format("%02d", h)
                            } else {
                                val am = if (h < 12) "a" else "p"
                                val h12 = if (h % 12 == 0) 12 else h % 12
                                "$h12$am"
                            },
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f),
                            textAlign = TextAlign.End,
                            modifier = Modifier
                                .width(gutterWidth - 4.dp)
                                .padding(top = 2.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        // 7 clickable/long-pressable day cells for this hour
                        Row(modifier = Modifier.weight(1f)) {
                            weekDays.forEach { dayIso ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(hourHeightDp.dp)
                                        .pointerInput(dayIso, h) {
                                            detectTapGestures(
                                                onLongPress = { onCreateAtSlot(dayIso, h * 60) }
                                            )
                                        }
                                )
                            }
                        }
                    }
                    HorizontalDivider(
                        modifier = Modifier
                            .fillMaxWidth()
                            .offset(y = yOffset)
                            .padding(start = gutterWidth),
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.14f)
                    )
                }

                // Subtle vertical column dividers
                for (d in 0..6) {
                    Box(
                        modifier = Modifier
                            .offset(x = gutterWidth + colWidth * d)
                            .width(0.5.dp)
                            .height(totalHeight)
                            .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))
                    )
                }

                // Connected vertical time-blocks spanning exact durationMinutes
                weekDays.forEachIndexed { dayIndex, dayIso ->
                    val dayBlocks = tasks.filter {
                        !it.completed && it.dueDateIso == dayIso && it.startMinutes != null
                    }
                    dayBlocks.forEach { task ->
                        val sMin = task.startMinutes ?: return@forEach
                        val clampedStart = sMin.coerceIn(startHour * 60, (endHour + 1) * 60 - 15)
                        val offsetMinutes = clampedStart - startHour * 60
                        val durMin = task.durationMinutes.coerceAtLeast(15)
                        val topDp = (offsetMinutes / 60f * hourHeightDp).dp
                        val heightDp = (durMin / 60f * hourHeightDp).dp.coerceAtLeast(22.dp)
                        val pColor = priorityColor(task.priority)

                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = pColor.copy(alpha = 0.24f),
                            border = BorderStroke(1.dp, pColor.copy(alpha = 0.85f)),
                            modifier = Modifier
                                .offset(x = gutterWidth + colWidth * dayIndex + 1.dp, y = topDp)
                                .width(colWidth - 2.dp)
                                .height(heightDp)
                                .clip(RoundedCornerShape(6.dp))
                                .pointerInput(task.id) {
                                    detectTapGestures(
                                        onTap = { onEditTask(task) },
                                        onLongPress = { adjustingBlock = task }
                                    )
                                }
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 3.dp, vertical = 2.dp)) {
                                Text(
                                    text = task.title,
                                    fontSize = 9.sp,
                                    lineHeight = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (heightDp >= 34.dp) {
                                    Text(
                                        text = TaktDates.formatMinutes(sMin, is24Hour),
                                        fontSize = 7.5.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Long-press existing block: adjust Start Time & Duration in +/- 15m steps
    adjustingBlock?.let { block ->
        var newDay by remember(block.id) { mutableStateOf(block.dueDateIso.ifBlank { todayIso }) }
        var newStart by remember(block.id) { mutableIntStateOf(block.startMinutes ?: 540) }
        var newDur by remember(block.id) { mutableIntStateOf(block.durationMinutes.coerceAtLeast(15)) }

        AlertDialog(
            onDismissRequest = { adjustingBlock = null },
            title = { Text(block.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isAr) "اليوم:" else "Day:",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        weekDays.forEach { dIso ->
                            FilterChip(
                                selected = newDay == dIso,
                                onClick = { newDay = dIso },
                                label = { Text("${TaktDates.shortDayName(dIso)} ${TaktDates.dayNumber(dIso)}", fontSize = 11.sp) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Schedule, null, tint = LavenderAccent, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = TaktDates.formatMinutes(newStart, is24Hour),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(onClick = { newStart = (newStart - 15).coerceAtLeast(startHour * 60) }) {
                            Text("-15m", fontSize = 11.sp)
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        OutlinedButton(onClick = { newStart = (newStart + 15).coerceAtMost(endHour * 60) }) {
                            Text("+15m", fontSize = 11.sp)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isAr) "المدة: $newDur د" else "Duration: ${newDur}m",
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(onClick = { newDur = (newDur - 15).coerceAtLeast(15) }) {
                            Text("-15m", fontSize = 11.sp)
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        OutlinedButton(onClick = { newDur = (newDur + 15).coerceAtMost(480) }) {
                            Text("+15m", fontSize = 11.sp)
                        }
                    }
                    TextButton(onClick = {
                        adjustingBlock = null
                        onEditTask(block)
                    }) {
                        Icon(Icons.Outlined.Edit, null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isAr) "فتح المحرر الكامل" else "Open full editor")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { adjustingBlock = null }) {
                    Text(if (isAr) "إلغاء" else "Cancel")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onUpdateTaskSchedule(block.id, newDay, newStart, newDur)
                    adjustingBlock = null
                }) {
                    Text(if (isAr) "حفظ" else "Save", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // Arrange Tasks Sheet (unscheduled tasks grouped/filtered by List, Tag, Priority)
    if (showArrangeSheet) {
        ArrangeTasksSheet(
            tasks = tasks.filter { !it.completed && it.startMinutes == null },
            weekDays = weekDays,
            availableLists = availableLists,
            availableTags = availableTags,
            isAr = isAr,
            is24Hour = is24Hour,
            onPlaceTask = { taskId, dayIso, startMin, durMin ->
                onUpdateTaskSchedule(taskId, dayIso, startMin, durMin)
            },
            onDismiss = { showArrangeSheet = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArrangeTasksSheet(
    tasks: List<TaskItem>,
    weekDays: List<String>,
    availableLists: List<String>,
    availableTags: List<String>,
    isAr: Boolean,
    is24Hour: Boolean,
    onPlaceTask: (String, String, Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var mode by remember { mutableIntStateOf(0) } // 0 = List, 1 = Tag, 2 = Priority
    var selectedListFilter by remember { mutableStateOf("All") }
    var selectedTagFilter by remember { mutableStateOf("All") }
    var selectedPriorityFilter by remember { mutableStateOf<TaskPriority?>(null) }
    var placingTask by remember { mutableStateOf<TaskItem?>(null) }

    val filtered = tasks.filter { t ->
        when (mode) {
            0 -> selectedListFilter == "All" || t.listName == selectedListFilter
            1 -> when (selectedTagFilter) {
                "All" -> true
                "No Tags" -> t.tags.isEmpty()
                else -> selectedTagFilter in t.tags
            }
            else -> selectedPriorityFilter == null || t.priority == selectedPriorityFilter
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = if (isAr) "ترتيب المهام غير المجدولة" else "Arrange Tasks",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = mode == 0, onClick = { mode = 0 }, label = { Text(if (isAr) "قائمة" else "List") })
                FilterChip(selected = mode == 1, onClick = { mode = 1 }, label = { Text(if (isAr) "وسم" else "Tag") })
                FilterChip(selected = mode == 2, onClick = { mode = 2 }, label = { Text(if (isAr) "أولوية" else "Priority") })
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                when (mode) {
                    0 -> (listOf("All") + availableLists).forEach { l ->
                        FilterChip(
                            selected = selectedListFilter == l,
                            onClick = { selectedListFilter = l },
                            label = { Text(l, fontSize = 11.sp) }
                        )
                    }
                    1 -> (listOf("All", "No Tags") + availableTags).forEach { tg ->
                        FilterChip(
                            selected = selectedTagFilter == tg,
                            onClick = { selectedTagFilter = tg },
                            label = { Text(tg, fontSize = 11.sp) }
                        )
                    }
                    else -> {
                        FilterChip(
                            selected = selectedPriorityFilter == null,
                            onClick = { selectedPriorityFilter = null },
                            label = { Text("All", fontSize = 11.sp) }
                        )
                        TaskPriority.values().reversed().forEach { p ->
                            FilterChip(
                                selected = selectedPriorityFilter == p,
                                onClick = { selectedPriorityFilter = p },
                                label = { Text(p.name, fontSize = 11.sp) }
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            if (filtered.isEmpty()) {
                Text(
                    text = if (isAr) "لا توجد مهام غير مجدولة هنا." else "No unscheduled tasks in this filter.",
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.padding(vertical = 18.dp)
                )
            } else {
                filtered.forEach { t ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, priorityColor(t.priority).copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clickable { placingTask = t }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(priorityColor(t.priority), RoundedCornerShape(4.dp))
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(t.title, modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                            Text(
                                text = if (isAr) "جدولة +" else "Place +",
                                color = LavenderAccent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    placingTask?.let { task ->
        var chosenDay by remember(task.id) { mutableStateOf(weekDays.firstOrNull() ?: TaktDates.todayIso()) }
        var chosenStart by remember(task.id) { mutableIntStateOf(540) }
        AlertDialog(
            onDismissRequest = { placingTask = null },
            title = { Text(task.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        weekDays.forEach { dIso ->
                            FilterChip(
                                selected = chosenDay == dIso,
                                onClick = { chosenDay = dIso },
                                label = { Text("${TaktDates.shortDayName(dIso)} ${TaktDates.dayNumber(dIso)}", fontSize = 11.sp) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = TaktDates.formatMinutes(chosenStart, is24Hour),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(onClick = { chosenStart = (chosenStart - 30).coerceAtLeast(300) }) {
                            Text("-30m", fontSize = 11.sp)
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        OutlinedButton(onClick = { chosenStart = (chosenStart + 30).coerceAtMost(1380) }) {
                            Text("+30m", fontSize = 11.sp)
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { placingTask = null }) { Text(if (isAr) "إلغاء" else "Cancel") }
            },
            confirmButton = {
                TextButton(onClick = {
                    onPlaceTask(task.id, chosenDay, chosenStart, task.durationMinutes.coerceAtLeast(30))
                    placingTask = null
                }) {
                    Text(if (isAr) "وضع على التقويم" else "Drop on Calendar", fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}
