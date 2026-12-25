package com.nexohub.takt.ui

import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.roundToInt
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.nexohub.takt.data.*
import com.nexohub.takt.ui.theme.TaktPurple
import com.nexohub.takt.ui.theme.TaktPurpleGlow
import java.util.Calendar
import java.util.Locale

private fun calPriorityColor(p: TaskPriority): Color = when (p) {
    TaskPriority.HIGH -> Color(0xFFEF4444)
    TaskPriority.MEDIUM -> Color(0xFFF59E0B)
    TaskPriority.LOW -> Color(0xFF3B82F6)
    TaskPriority.NONE -> TaktPurple
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WeekCalendarScreen(
    tasks: List<TaskItem>,
    settings: TaktSettings,
    onCreateTaskAt: (String, Int) -> Unit,
    onCreateTaskWithRange: ((String, Int, Int) -> Unit)? = null,
    onUpdateTask: (TaskItem) -> Unit,
    onDeleteTask: (TaskItem) -> Unit,
    onDuplicateTask: (TaskItem) -> Unit,
    onEditTask: (TaskItem) -> Unit,
    lists: List<String> = emptyList(),
    listMetas: List<ListMeta> = emptyList(),
    folders: List<FolderMeta> = emptyList()
) {
    val ctx = LocalContext.current
    val isAr = settings.language == "ar"
    val is24h = is24HourEffective(ctx, settings.timeFormat)
    val todayIso = TaktDates.todayIso()

    var weekOffset by remember { mutableIntStateOf(0) }
    var selectedDayIso by remember { mutableStateOf(todayIso) }
    var viewMode by remember { mutableStateOf("WEEK") } // LIST, MONTH, DAY, 3DAY, WEEK
    var showViewStrip by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showArrangeDrawer by remember { mutableStateOf(false) }
    var arrangeTab by remember { mutableIntStateOf(0) } // 0=List, 1=Priority
    var showFilterListsDialog by remember { mutableStateOf(false) }
    var selectedListFilters by remember { mutableStateOf(setOf<String>()) } // empty = All
    var showCompletedInCal by remember { mutableStateOf(false) }
    var actionTask by remember { mutableStateOf<TaskItem?>(null) }
    var arrangeScheduleTask by remember { mutableStateOf<TaskItem?>(null) }
    var recurringDeleteTask by remember { mutableStateOf<TaskItem?>(null) }
    var undoDeletedTask by remember { mutableStateOf<TaskItem?>(null) }
    var monthOffset by remember { mutableIntStateOf(0) }
    var dragCreateDayIso by remember { mutableStateOf<String?>(null) }
    var dragCreateStartMin by remember { mutableIntStateOf(0) }
    var dragCreateEndMin by remember { mutableIntStateOf(0) }

    val weekDays = remember(weekOffset, settings.startDayOfWeek) {
        runCatching { TaktDates.weekDaysIso(weekOffset, settings.startDayOfWeek) }.getOrElse { listOf(todayIso) }
    }
    val visibleDays = remember(viewMode, weekDays, selectedDayIso) {
        when (viewMode) {
            "DAY" -> listOf(selectedDayIso)
            "3DAY" -> {
                val base = TaktDates.fromIso(selectedDayIso) ?: TaktDates.todayCalendar()
                (0..2).map { off ->
                    val c = base.clone() as Calendar
                    c.add(Calendar.DAY_OF_MONTH, off)
                    TaktDates.toIso(c)
                }
            }
            else -> weekDays
        }
    }
    val weekNum = remember(weekOffset, settings.startDayOfWeek) {
        runCatching { TaktDates.weekNumber(weekOffset, settings.startDayOfWeek) }.getOrDefault(1)
    }
    val monthHeader = remember(weekOffset, monthOffset, viewMode, settings.startDayOfWeek) {
        runCatching {
            if (viewMode == "MONTH") {
                val c = TaktDates.todayCalendar().apply {
                    set(Calendar.DAY_OF_MONTH, 1)
                    add(Calendar.MONTH, monthOffset)
                }
                val m = c.getDisplayName(Calendar.MONTH, Calendar.SHORT, Locale.US) ?: "Dec"
                "$m ${c.get(Calendar.YEAR)}"
            } else {
                TaktDates.monthShortLabel(weekOffset, settings.startDayOfWeek)
            }
        }.getOrDefault("Dec")
    }

    val allLists = remember(lists, tasks) {
        (listOf("Inbox") + lists + tasks.map { it.listName }).distinct()
    }
    val filteredTasks = remember(tasks, showCompletedInCal, selectedListFilters) {
        tasks.filter { t ->
            (showCompletedInCal || (!t.completed && !t.wontDo)) &&
                (selectedListFilters.isEmpty() || t.listName in selectedListFilters)
        }
    }

    val handleDeleteRequest: (TaskItem) -> Unit = { t ->
        if (t.repeatRule != RepeatRule.NONE) {
            recurringDeleteTask = t
        } else {
            undoDeletedTask = t
            onDeleteTask(t)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Calendar Bar: Month | Arrange | View Switcher | More
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    monthHeader,
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp,
                    modifier = Modifier.clickable {
                        weekOffset = 0
                        monthOffset = 0
                        selectedDayIso = todayIso
                    }
                )
                Spacer(Modifier.width(6.dp))
                IconButton(onClick = { weekOffset-- }, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "Prev week", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { weekOffset++ }, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "Next week", modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.weight(1f))
                // Arrange Tasks toggle
                IconButton(onClick = { showArrangeDrawer = true }) {
                    Icon(Icons.Default.FormatListBulleted, contentDescription = "Arrange Tasks", tint = if (showArrangeDrawer) TaktPurpleGlow else MaterialTheme.colorScheme.onSurface)
                }
                // Inline TickTick-style View Switcher toggle
                IconButton(onClick = { showViewStrip = !showViewStrip }) {
                    Icon(
                        Icons.Default.DateRange,
                        contentDescription = "View Mode",
                        tint = if (showViewStrip) TaktPurpleGlow else MaterialTheme.colorScheme.onSurface
                    )
                }
                // More menu
                Box {
                    IconButton(onClick = { showMoreMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "More")
                    }
                    DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(if (showCompletedInCal) "Hide Completed" else "Show Completed") },
                            onClick = { showCompletedInCal = !showCompletedInCal; showMoreMenu = false }
                        )
                        DropdownMenuItem(
                            text = { Text("Arrange Tasks") },
                            onClick = { showArrangeDrawer = true; showMoreMenu = false }
                        )
                        DropdownMenuItem(
                            text = { Text("Share") },
                            onClick = {
                                showMoreMenu = false
                                val body = filteredTasks.filter { it.dueDateIso in visibleDays }
                                    .joinToString("\n") { "• ${it.title} (${it.dueDateIso})" }
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, body.ifBlank { "No scheduled tasks" })
                                }
                                ctx.startActivity(Intent.createChooser(intent, "Share Schedule"))
                            }
                        )
                    }
                }
            }

            if (showViewStrip) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(
                            Triple("LIST", "List", Icons.Default.FormatListBulleted),
                            Triple("MONTH", "Month", Icons.Default.CalendarMonth),
                            Triple("DAY", "Day", Icons.Default.Today),
                            Triple("3DAY", "3 Day", Icons.Default.ViewDay),
                            Triple("WEEK", "Week", Icons.Default.DateRange)
                        ).forEach { (key, label, icon) ->
                            val isSel = viewMode == key
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSel) TaktPurple.copy(alpha = 0.22f) else Color.Transparent)
                                    .clickable {
                                        viewMode = key
                                        showViewStrip = false
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    icon,
                                    contentDescription = label,
                                    tint = if (isSel) TaktPurpleGlow else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    label,
                                    fontSize = 10.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSel) TaktPurpleGlow else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (viewMode == "MONTH") {
                // --- MONTH VIEW ---
                val mCal = remember(monthOffset) {
                    TaktDates.todayCalendar().apply {
                        set(Calendar.DAY_OF_MONTH, 1)
                        add(Calendar.MONTH, monthOffset)
                    }
                }
                val daysInMonth = mCal.getActualMaximum(Calendar.DAY_OF_MONTH)
                val firstDow = (mCal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY + 7) % 7
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { monthOffset-- }) { Icon(Icons.Default.ChevronLeft, null) }
                    Text(monthHeader, fontWeight = FontWeight.SemiBold)
                    IconButton(onClick = { monthOffset++ }) { Icon(Icons.Default.ChevronRight, null) }
                }
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
                    listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach {
                        Text(it, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                val rows = (firstDow + daysInMonth + 6) / 7
                Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (r in 0 until rows) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            for (c in 0 until 7) {
                                val d = r * 7 + c - firstDow + 1
                                if (d in 1..daysInMonth) {
                                    val iso = TaktDates.toIso((mCal.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, d) })
                                    val dayTasks = filteredTasks.filter { it.dueDateIso == iso }
                                    val isToday = iso == todayIso
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(78.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isToday) TaktPurple.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface)
                                            .clickable { selectedDayIso = iso; onCreateTaskAt(iso, 9 * 60) }
                                            .padding(4.dp)
                                    ) {
                                        Text("$d", fontSize = 11.sp, fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal, color = if (isToday) TaktPurpleGlow else MaterialTheme.colorScheme.onSurface)
                                        dayTasks.take(2).forEach { dt ->
                                            Text(
                                                dt.title,
                                                fontSize = 9.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                color = Color.White,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = 2.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(calPriorityColor(dt.priority))
                                                    .clickable { onEditTask(dt) }
                                                    .padding(horizontal = 3.dp, vertical = 1.dp)
                                            )
                                        }
                                        if (dayTasks.size > 2) {
                                            Text("+${dayTasks.size - 2}", fontSize = 8.sp, color = TaktPurpleGlow)
                                        }
                                    }
                                } else {
                                    Spacer(Modifier.weight(1f).height(78.dp))
                                }
                            }
                        }
                    }
                }
            } else if (viewMode == "LIST") {
                // --- AGENDA LIST VIEW ---
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val safeDays = weekDays.ifEmpty { listOf(todayIso) }
                    safeDays.forEach { iso ->
                        val dayTasks = filteredTasks.filter { it.dueDateIso == iso }.sortedBy { it.startMinutes ?: 9999 }
                        if (dayTasks.isNotEmpty() || iso == todayIso) {
                            item(key = "hdr_$iso") {
                                Text(
                                    "${TaktDates.shortDayName(iso)} ${TaktDates.dayNumber(iso)} • ${TaktDates.friendlyDateLabel(iso, isAr)}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = if (iso == todayIso) TaktPurpleGlow else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            }
                            items(dayTasks, key = { "li_${iso}_${it.id}" }) { t ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .combinedClickable(
                                            onClick = { onEditTask(t) },
                                            onLongClick = { actionTask = t }
                                        )
                                ) {
                                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.width(4.dp).height(26.dp).clip(RoundedCornerShape(2.dp)).background(calPriorityColor(t.priority)))
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            t.title,
                                            modifier = Modifier.weight(1f),
                                            textDecoration = if (t.completed) TextDecoration.LineThrough else null,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (t.startMinutes != null) {
                                            Text(formatCompactTime(t.startMinutes, is24h), fontSize = 11.sp, color = TaktPurpleGlow)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                }
            } else {
                // --- WEEK / 3 DAY / DAY TIMELINE VIEW (with horizontal swipe) ---
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()

                ) {
                    // Weekday Header Strip
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.width(44.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "W$weekNum",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        visibleDays.forEach { iso ->
                            val isToday = iso == todayIso
                            val isSel = iso == selectedDayIso
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { selectedDayIso = iso },
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    TaktDates.shortDayName(iso),
                                    fontSize = 11.sp,
                                    color = if (isToday) TaktPurpleGlow else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(2.dp))
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                isToday -> TaktPurple
                                                isSel -> TaktPurple.copy(alpha = 0.25f)
                                                else -> Color.Transparent
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        TaktDates.dayNumber(iso).toString(),
                                        fontSize = 12.sp,
                                        fontWeight = if (isToday || isSel) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isToday) Color.White else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    // All-day Tasks Strip
                    val allDayAny = visibleDays.any { iso -> filteredTasks.any { it.dueDateIso == iso && it.isAllDay } }
                    if (allDayAny) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f))
                                .padding(start = 44.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            visibleDays.forEach { iso ->
                                val ad = filteredTasks.filter { it.dueDateIso == iso && it.isAllDay }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    ad.take(2).forEach { t ->
                                        Text(
                                            t.title,
                                            fontSize = 9.sp,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(calPriorityColor(t.priority))
                                                .combinedClickable(
                                                    onClick = { onEditTask(t) },
                                                    onLongClick = { actionTask = t }
                                                )
                                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                        )
                                    }
                                    if (ad.size > 2) {
                                        Text("+${ad.size - 2}", fontSize = 8.sp, color = TaktPurpleGlow)
                                    }
                                }
                            }
                        }
                    }

                    // Scrollable 24h grid
                    val hourHeight = 56.dp
                    val scrollState = rememberScrollState()
                    LaunchedEffect(Unit) {
                        withFrameNanos { }
                        runCatching {
                            if (scrollState.maxValue > 0) {
                                scrollState.scrollTo(400.coerceAtMost(scrollState.maxValue))
                            }
                        }
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(scrollState)) {
                        Box(modifier = Modifier.fillMaxWidth().height(hourHeight * 24)) {
                            // Hour rows
                            for (h in 0..23) {
                                val lbl = if (is24h) String.format(Locale.US, "%02d:00", h) else when {
                                    h == 0 -> "12 AM"
                                    h < 12 -> "$h AM"
                                    h == 12 -> "12 PM"
                                    else -> "${h - 12} PM"
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .offset(y = hourHeight * h)
                                        .height(hourHeight)
                                ) {
                                    Text(
                                        lbl,
                                        modifier = Modifier.width(44.dp).padding(end = 4.dp),
                                        fontSize = 10.sp,
                                        textAlign = TextAlign.End,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    visibleDays.forEach { iso ->
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(hourHeight)
                                                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                                        )
                                    }
                                }
                            }

                            // Long-press & Drag-to-Create metrics
                            val density = LocalDensity.current
                            val hourHeightPx = with(density) { hourHeight.toPx() }.coerceAtLeast(1f)
                            val pxPerMin = (hourHeightPx / 60f).coerceAtLeast(0.01f)

                            // Single unified pointerInput overlay (sits behind timed task blocks)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(hourHeight * 24)
                                    .padding(start = 44.dp)
                            ) {
                                visibleDays.forEach { iso ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(hourHeight * 24)
                                            .pointerInput(iso, hourHeightPx) {
                                                val touchSlop = viewConfiguration.touchSlop
                                                val longPressMs = viewConfiguration.longPressTimeoutMillis
                                                awaitEachGesture {
                                                    val down = awaitFirstDown(requireUnconsumed = false)
                                                    val downPos = down.position
                                                    var movedBeforeLongPress = false
                                                    var releasedAsTap = false
                                                    withTimeoutOrNull(longPressMs) {
                                                        while (true) {
                                                            val event = awaitPointerEvent()
                                                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                            if (!change.pressed) {
                                                                if (!change.isConsumed) {
                                                                    releasedAsTap = true
                                                                }
                                                                break
                                                            }
                                                            val dist = (change.position - downPos).getDistance()
                                                            if (dist > touchSlop) {
                                                                movedBeforeLongPress = true
                                                                break
                                                            }
                                                        }
                                                    }
                                                    if (releasedAsTap && !movedBeforeLongPress) {
                                                        val h = ((downPos.y / hourHeightPx).toInt()).coerceIn(0, 23)
                                                        onCreateTaskAt(iso, h * 60)
                                                    } else if (!movedBeforeLongPress && !releasedAsTap) {
                                                        val rawMin = ((downPos.y / pxPerMin) / 15f).roundToInt() * 15
                                                        val sMin = rawMin.coerceIn(0, 1410)
                                                        dragCreateDayIso = iso
                                                        dragCreateStartMin = sMin
                                                        dragCreateEndMin = (sMin + 60).coerceAtMost(1440)
                                                        while (true) {
                                                            val event = awaitPointerEvent()
                                                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                            change.consume()
                                                            val curMin = ((change.position.y / pxPerMin) / 15f).roundToInt() * 15
                                                            val clamped = curMin.coerceIn(0, 1440)
                                                            if (clamped >= dragCreateStartMin + 15) {
                                                                dragCreateEndMin = clamped
                                                            } else if (clamped < dragCreateStartMin) {
                                                                dragCreateEndMin = (dragCreateStartMin + 30).coerceAtMost(1440)
                                                            }
                                                            if (!change.pressed) break
                                                        }
                                                        val targetIso = dragCreateDayIso
                                                        val s = dragCreateStartMin
                                                        val dur = (dragCreateEndMin - s).coerceAtLeast(15)
                                                        dragCreateDayIso = null
                                                        if (targetIso != null) {
                                                            if (onCreateTaskWithRange != null) {
                                                                onCreateTaskWithRange(targetIso, s, dur)
                                                            } else {
                                                                onCreateTaskAt(targetIso, s)
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                    ) {
                                        if (dragCreateDayIso == iso) {
                                            val s = dragCreateStartMin.coerceIn(0, 1425)
                                            val dur = (dragCreateEndMin - s).coerceAtLeast(15)
                                            val topDp = hourHeight * (s / 60f)
                                            val hDp = (hourHeight * (dur / 60f)).coerceAtLeast(28.dp)
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 1.dp)
                                                    .offset(y = topDp)
                                                    .height(hDp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(TaktPurple.copy(alpha = 0.85f))
                                                    .border(1.5.dp, Color.White, RoundedCornerShape(6.dp))
                                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                                            ) {
                                                Column {
                                                    Text(
                                                        if (isAr) "إضافة مهمة" else "Add a task",
                                                        color = Color.White,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1
                                                    )
                                                    Text(
                                                        "${formatCompactTime(s, is24h)} - ${formatCompactTime(s + dur, is24h)}",
                                                        color = Color.White.copy(alpha = 0.9f),
                                                        fontSize = 8.5.sp,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Timed Task Blocks overlay
                            Row(modifier = Modifier.fillMaxWidth().height(hourHeight * 24).padding(start = 44.dp)) {
                                visibleDays.forEach { iso ->
                                    val timed = filteredTasks.filter { it.dueDateIso == iso && !it.isAllDay && it.startMinutes != null }
                                    Box(modifier = Modifier.weight(1f).height(hourHeight * 24)) {
                                        timed.forEach { t ->
                                            val start = (t.startMinutes ?: 0).coerceIn(0, 1425)
                                            val dur = t.durationMinutes.coerceIn(15, 720)
                                            val topDp = hourHeight * (start / 60f)
                                            val hDp = (hourHeight * (dur / 60f)).coerceAtLeast(24.dp)
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 1.dp)
                                                    .offset(y = topDp)
                                                    .height(hDp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(calPriorityColor(t.priority).copy(alpha = if (t.completed) 0.45f else 0.92f))
                                                    .combinedClickable(
                                                        onClick = { onEditTask(t) },
                                                        onLongClick = { actionTask = t }
                                                    )
                                                    .padding(horizontal = 3.dp, vertical = 2.dp)
                                            ) {
                                                Column {
                                                    Text(
                                                        t.title,
                                                        color = Color.White,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                        textDecoration = if (t.completed) TextDecoration.LineThrough else null
                                                    )
                                                    if (dur >= 45) {
                                                        Text(
                                                            formatCompactTime(start, is24h),
                                                            color = Color.White.copy(alpha = 0.85f),
                                                            fontSize = 8.sp,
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
                    }
                }
            }
        }

        // Floating Circular Undo button
        if (undoDeletedTask != null) {
            SmallFloatingActionButton(
                onClick = {
                    val prev = undoDeletedTask!!
                    onUpdateTask(prev) // Note: re-adding handled cleanly by caller or edit
                    undoDeletedTask = null
                },
                containerColor = TaktPurple,
                contentColor = Color.White,
                modifier = Modifier.align(Alignment.BottomStart).padding(16.dp)
            ) { Icon(Icons.Default.Undo, contentDescription = "Undo") }
        }

        // --- Arrange Tasks Right-Side Drawer Panel ---
        if (showArrangeDrawer) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.4f))
                    .clickable { showArrangeDrawer = false }
            )
            Surface(
                tonalElevation = 10.dp,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(290.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Arrange Tasks", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
                        IconButton(onClick = { showArrangeDrawer = false }) { Icon(Icons.Default.Close, null) }
                    }
                    // Tabs: List | Priority
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        listOf("List", "Priority").forEachIndexed { idx, lbl ->
                            val sel = arrangeTab == idx
                            Column(modifier = Modifier.clickable { arrangeTab = idx }) {
                                Text(
                                    lbl,
                                    color = if (sel) TaktPurpleGlow else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal
                                )
                                Spacer(Modifier.height(4.dp))
                                Box(Modifier.width(40.dp).height(2.5.dp).background(if (sel) TaktPurple else Color.Transparent))
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))

                    val arrangeTasks = filteredTasks.filter { !it.completed && !it.wontDo }
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (arrangeTab == 0) {
                            allLists.filter { selectedListFilters.isEmpty() || it in selectedListFilters }.forEach { ln ->
                                val group = arrangeTasks.filter { it.listName == ln }
                                if (group.isNotEmpty()) {
                                    val ic = listMetas.firstOrNull { it.name == ln }?.icon ?: "📋"
                                    item(key = "al_$ln") {
                                        Text("$ic  $ln", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                                    }
                                    items(group, key = { "at_${it.id}" }) { t ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(calPriorityColor(t.priority))
                                                .clickable {
                                                    arrangeScheduleTask = t
                                                    showArrangeDrawer = false
                                                }
                                                .padding(horizontal = 10.dp, vertical = 7.dp)
                                        ) {
                                            Text(t.title, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        } else {
                            listOf(
                                TaskPriority.HIGH to "HIGH PRIORITY",
                                TaskPriority.MEDIUM to "MEDIUM PRIORITY",
                                TaskPriority.LOW to "LOW PRIORITY",
                                TaskPriority.NONE to "NO PRIORITY"
                            ).forEach { (pr, hdr) ->
                                val group = arrangeTasks.filter { it.priority == pr }
                                if (group.isNotEmpty()) {
                                    item(key = "ap_$hdr") {
                                        Text(hdr, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                                    }
                                    items(group, key = { "apt_${it.id}" }) { t ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(calPriorityColor(t.priority))
                                                .clickable {
                                                    arrangeScheduleTask = t
                                                    showArrangeDrawer = false
                                                }
                                                .padding(horizontal = 10.dp, vertical = 7.dp)
                                        ) {
                                            Text(t.title, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Bottom Filter Lists Button
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showFilterListsDialog = true }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.FilterList, null, tint = TaktPurpleGlow, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (selectedListFilters.isEmpty()) "Filter Lists" else "${selectedListFilters.size} Lists",
                            color = TaktPurpleGlow,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }

    // --- Floating Quick Action Dialog (Done | Duplicate | Delete) ---
    if (actionTask != null) {
        val t = actionTask!!
        Dialog(onDismissRequest = { actionTask = null }) {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 8.dp) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(onClick = { onUpdateTask(t.copy(completed = !t.completed)); actionTask = null }) {
                        Text("Done", color = TaktPurpleGlow, fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = { onDuplicateTask(t); actionTask = null }) {
                        Text("Duplicate", color = MaterialTheme.colorScheme.onSurface)
                    }
                    TextButton(onClick = { actionTask = null; handleDeleteRequest(t) }) {
                        Text("Delete", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // --- Delete Recurring Task Dialog ---
    if (recurringDeleteTask != null) {
        val t = recurringDeleteTask!!
        AlertDialog(
            onDismissRequest = { recurringDeleteTask = null },
            title = { Text("Delete Recurring Task") },
            text = {
                Column {
                    Text("You are deleting a recurring task. Please confirm the range of tasks to delete.", fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                    listOf(
                        "Only This Recurrence",
                        "All Future Recurrences",
                        "All Unfinished Recurrences"
                    ).forEach { opt ->
                        TextButton(
                            onClick = {
                                if (opt == "Only This Recurrence") {
                                    onUpdateTask(t.copy(repeatRule = RepeatRule.NONE))
                                    onDeleteTask(t)
                                } else {
                                    onDeleteTask(t)
                                }
                                recurringDeleteTask = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(opt, modifier = Modifier.fillMaxWidth()) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { recurringDeleteTask = null }) { Text("CANCEL") }
            }
        )
    }

    // --- Multi-Select Filter Lists Dialog ---
    if (showFilterListsDialog) {
        var draft by remember { mutableStateOf(selectedListFilters) }
        AlertDialog(
            onDismissRequest = { showFilterListsDialog = false },
            title = { Text("Filter") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { draft = emptySet() }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("All", modifier = Modifier.weight(1f), fontWeight = if (draft.isEmpty()) FontWeight.Bold else FontWeight.Normal)
                        RadioButton(selected = draft.isEmpty(), onClick = { draft = emptySet() })
                    }
                    allLists.forEach { ln ->
                        val ic = listMetas.firstOrNull { it.name == ln }?.icon ?: "📋"
                        val sel = ln in draft
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { draft = if (sel) draft - ln else draft + ln }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("$ic  $ln", modifier = Modifier.weight(1f))
                            Checkbox(checked = sel, onCheckedChange = { draft = if (it) draft + ln else draft - ln })
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedListFilters = draft; showFilterListsDialog = false }) {
                    Text("OK", color = TaktPurpleGlow, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showFilterListsDialog = false }) { Text("CANCEL") }
            }
        )
    }

    // --- Quick Schedule Slot Picker (from Arrange Tasks) ---
    if (arrangeScheduleTask != null) {
        val t = arrangeScheduleTask!!
        var pickedDay by remember(t.id) { mutableStateOf(selectedDayIso) }
        var pickedHour by remember(t.id) { mutableIntStateOf(((t.startMinutes ?: (9 * 60)) / 60).coerceIn(0, 23)) }
        AlertDialog(
            onDismissRequest = { arrangeScheduleTask = null },
            title = { Text("Schedule: ${t.title}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Day", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        weekDays.forEach { dIso ->
                            val sel = pickedDay == dIso
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) TaktPurple else Color.Transparent)
                                    .clickable { pickedDay = dIso }
                                    .padding(horizontal = 5.dp, vertical = 4.dp)
                            ) {
                                Text(TaktDates.shortDayName(dIso).take(1), fontSize = 10.sp, color = if (sel) Color.White else MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(TaktDates.dayNumber(dIso).toString(), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (sel) Color.White else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                    Text("Start Hour", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        IconButton(onClick = { pickedHour = (pickedHour + 23) % 24 }) { Icon(Icons.Default.Remove, null) }
                        Text(formatCompactTime(pickedHour * 60, is24h), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TaktPurpleGlow)
                        IconButton(onClick = { pickedHour = (pickedHour + 1) % 24 }) { Icon(Icons.Default.Add, null) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onUpdateTask(t.copy(dueDateIso = pickedDay, isAllDay = false, startMinutes = pickedHour * 60))
                    arrangeScheduleTask = null
                }) { Text("SCHEDULE", color = TaktPurpleGlow, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { arrangeScheduleTask = null }) { Text("CANCEL") }
            }
        )
    }
}
