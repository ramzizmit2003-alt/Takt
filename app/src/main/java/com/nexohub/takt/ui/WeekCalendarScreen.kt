package com.nexohub.takt.ui

import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import kotlinx.coroutines.delay
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexohub.takt.data.*
import com.nexohub.takt.ui.theme.TaktPurple
import com.nexohub.takt.ui.theme.TaktPurpleGlow
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private fun calPriorityColor(p: TaskPriority): Color = when (p) {
    TaskPriority.HIGH -> Color(0xFFEF4444)
    TaskPriority.MEDIUM -> Color(0xFFF59E0B)
    TaskPriority.LOW -> Color(0xFF3B82F6)
    TaskPriority.NONE -> TaktPurple
}

private fun calDesaturated(base: Color, factor: Float = 0.72f, alpha: Float = 0.55f): Color {
    val gray = 0.299f * base.red + 0.587f * base.green + 0.114f * base.blue
    val r = base.red + (gray - base.red) * factor
    val g = base.green + (gray - base.green) * factor
    val b = base.blue + (gray - base.blue) * factor
    return Color(red = r, green = g, blue = b, alpha = alpha)
}

private fun calIsTaskDoneOn(t: TaskItem, iso: String, todayIso: String): Boolean =
    if (t.repeatRule == RepeatRule.NONE) t.completed
    else iso in t.completedDates

private fun dynamicListHeaderLabel(selectedIso: String, todayIso: String, isAr: Boolean): String {
    val diff = TaktDates.daysUntil(selectedIso) ?: 0
    val cal = TaktDates.fromIso(selectedIso) ?: TaktDates.todayCalendar()
    val monthShort = cal.getDisplayName(Calendar.MONTH, Calendar.SHORT, Locale.US) ?: "Dec"
    val dayWord = when (diff) {
        0 -> if (isAr) "اليوم" else "Today"
        -1 -> if (isAr) "أمس" else "Yesterday"
        1 -> if (isAr) "غداً" else "Tomorrow"
        in 2..6 -> (if (isAr) "" else "Next ") + TaktDates.shortDayName(selectedIso)
        else -> TaktDates.shortDayName(selectedIso)
    }
    return "$monthShort, $dayWord"
}

private fun smartMonthYearLabel(weekOffset: Int, monthOffset: Int, viewMode: String, startDayOfWeek: Int): String {
    return runCatching {
        val currentYear = TaktDates.todayCalendar().get(Calendar.YEAR)
        val c = if (viewMode == "MONTH") {
            TaktDates.todayCalendar().apply {
                set(Calendar.DAY_OF_MONTH, 1)
                add(Calendar.MONTH, monthOffset)
            }
        } else {
            TaktDates.startOfWeek(weekOffset, startDayOfWeek).apply {
                add(Calendar.DAY_OF_MONTH, 3)
            }
        }
        val m = c.getDisplayName(Calendar.MONTH, Calendar.SHORT, Locale.US) ?: "Dec"
        val y = c.get(Calendar.YEAR)
        if (y == currentYear) m else "$m $y"
    }.getOrDefault("Dec")
}

private data class PendingTimeEdit(
    val task: TaskItem,
    val originDateIso: String,
    val newDateIso: String,
    val newStartMin: Int,
    val newDurationMin: Int
)

private data class QuickAddDraft(
    val dateIso: String,
    val startMin: Int,
    val durationMin: Int
)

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
    onAddStandaloneTask: ((TaskItem) -> Unit)? = null,
    lists: List<String> = emptyList(),
    listMetas: List<ListMeta> = emptyList(),
    folders: List<FolderMeta> = emptyList()
) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val isAr = settings.language == "ar"
    val is24h = is24HourEffective(ctx, settings.timeFormat)
    val todayIso = TaktDates.todayIso()

    var weekOffset by remember { mutableIntStateOf(0) }
    var monthOffset by remember { mutableIntStateOf(0) }
    var selectedDayIso by remember { mutableStateOf(todayIso) }
    var viewMode by remember { mutableStateOf("WEEK") } // LIST, MONTH, DAY, 3DAY, WEEK
    var showViewStrip by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showArrangeDrawer by remember { mutableStateOf(false) }
    var arrangeTab by remember { mutableIntStateOf(0) } // 0=List, 1=Priority
    var showFilterListsDialog by remember { mutableStateOf(false) }
    var selectedListFilters by remember { mutableStateOf(setOf<String>()) }
    var showCompletedInCal by remember { mutableStateOf(true) }
    var completedListExpanded by remember { mutableStateOf(true) }

    // Non-blocking selected task (shows floating Done | Duplicate | Delete pill + resize handles)
    var selectedTaskId by remember { mutableStateOf<String?>(null) }
    var selectedTaskDateIso by remember { mutableStateOf<String?>(null) }

    // Live drag / resize state for existing tasks
    var activeEditTaskId by remember { mutableStateOf<String?>(null) }
    var activeEditOriginIso by remember { mutableStateOf<String?>(null) }
    var activeEditHostCol by remember { mutableIntStateOf(-1) }
    var editDraftDateIso by remember { mutableStateOf("") }
    var editDraftStartMin by remember { mutableIntStateOf(0) }
    var editDraftDurationMin by remember { mutableIntStateOf(60) }
    var pendingRecurringEdit by remember { mutableStateOf<PendingTimeEdit?>(null) }

    // Long-press & drag on empty grid slot state
    var dragCreateDayIso by remember { mutableStateOf<String?>(null) }
    var dragCreateStartMin by remember { mutableIntStateOf(0) }
    var dragCreateEndMin by remember { mutableIntStateOf(0) }

    // Compact Quick-Add bottom bar after dragging empty slot
    var quickAddDraft by remember { mutableStateOf<QuickAddDraft?>(null) }

    // Drag-and-drop directly from Arrange Tasks drawer
    var arrangeDraggingTask by remember { mutableStateOf<TaskItem?>(null) }
    var arrangeDragRootPos by remember { mutableStateOf(Offset.Zero) }
    var arrangeDragPreviewIso by remember { mutableStateOf<String?>(null) }
    var arrangeDragPreviewMin by remember { mutableIntStateOf(9 * 60) }
    var arrangeDragOverCancel by remember { mutableStateOf(false) }
    var reopenArrangeAfterDrop by remember { mutableStateOf(false) }

    // Grid & Cancel FAB geometry in root coords for Arrange drag-and-drop
    var gridRootPos by remember { mutableStateOf(Offset.Zero) }
    var gridRootSize by remember { mutableStateOf(IntSize.Zero) }
    var cancelFabRootPos by remember { mutableStateOf(Offset.Zero) }
    var cancelFabRootSize by remember { mutableStateOf(IntSize.Zero) }

    // Dialogs & Undo
    var arrangeScheduleTask by remember { mutableStateOf<TaskItem?>(null) }
    var recurringDeleteTask by remember { mutableStateOf<TaskItem?>(null) }
    var undoDeletedTask by remember { mutableStateOf<TaskItem?>(null) }

    var hourHeightDp by remember { mutableFloatStateOf(56f) }
    var collapseEarlyMorning by remember { mutableStateOf(false) }
    var collapseLateNight by remember { mutableStateOf(false) }
    val hourHeight = hourHeightDp.dp
    val hourHeightPx = with(density) { hourHeight.toPx() }.coerceAtLeast(1f)
    val pxPerMin = (hourHeightPx / 60f).coerceAtLeast(0.01f)
    val quietBandDp = 34f
    val hourSpanFloats = remember(hourHeightDp, collapseEarlyMorning, collapseLateNight) {
        FloatArray(24) { h ->
            when {
                collapseEarlyMorning && h == 0 -> quietBandDp
                collapseEarlyMorning && h in 1..5 -> 0f
                collapseLateNight && h == 21 -> quietBandDp
                collapseLateNight && h in 22..23 -> 0f
                else -> hourHeightDp
            }
        }
    }
    val hourTopFloats = remember(hourSpanFloats) {
        FloatArray(25).also { arr ->
            for (i in 0..23) arr[i + 1] = arr[i] + hourSpanFloats[i]
        }
    }
    val totalGridHeight = hourTopFloats[24].dp
    val minuteToYFloat: (Int) -> Float = { min ->
        val m = min.coerceIn(0, 1440)
        when {
            collapseEarlyMorning && m < 360 -> hourTopFloats[0] + (m / 360f) * quietBandDp
            collapseLateNight && m >= 1260 -> hourTopFloats[21] + ((m - 1260) / 180f) * quietBandDp
            else -> {
                val h = (m / 60).coerceIn(0, 23)
                val frac = (m % 60) / 60f
                hourTopFloats[h] + frac * hourSpanFloats[h]
            }
        }
    }
    val minuteToYDp: (Int) -> androidx.compose.ui.unit.Dp = { min -> minuteToYFloat(min).dp }
    val minuteToYPx: (Int) -> Float = { min -> with(density) { minuteToYFloat(min).dp.toPx() } }
    var nowMinutes by remember {
        val cal = java.util.Calendar.getInstance()
        mutableIntStateOf(cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE))
    }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(60_000L)
            val cal = java.util.Calendar.getInstance()
            nowMinutes = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
        }
    }
    val yPxToMinute: (Float) -> Int = { yPx ->
        val yDp = with(density) { yPx.toDp().value }.coerceIn(0f, hourTopFloats[24])
        when {
            collapseEarlyMorning && yDp < hourTopFloats[6] ->
                ((yDp / quietBandDp) * 360f).roundToInt().coerceIn(0, 359)
            collapseLateNight && yDp >= hourTopFloats[21] ->
                (1260f + ((yDp - hourTopFloats[21]) / quietBandDp) * 180f).roundToInt().coerceIn(1260, 1440)
            else -> {
                var found = 1440
                for (h in 0..23) {
                    val span = hourSpanFloats[h]
                    if (span > 0f && yDp >= hourTopFloats[h] && yDp < hourTopFloats[h + 1]) {
                        val frac = (yDp - hourTopFloats[h]) / span
                        found = (h * 60 + frac * 60f).roundToInt().coerceIn(0, 1440)
                        break
                    }
                }
                found
            }
        }
    }
    val timeAxisWidth = 52.dp
    val timeAxisWidthPx = with(density) { timeAxisWidth.toPx() }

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
    val headerLabel = remember(weekOffset, monthOffset, viewMode, selectedDayIso, settings.startDayOfWeek, isAr) {
        if (viewMode == "LIST") {
            runCatching { dynamicListHeaderLabel(selectedDayIso, todayIso, isAr) }.getOrDefault("Dec, Today")
        } else {
            smartMonthYearLabel(weekOffset, monthOffset, viewMode, settings.startDayOfWeek)
        }
    }
    val isAwayFromToday = when (viewMode) {
        "MONTH" -> monthOffset != 0
        "LIST" -> selectedDayIso != todayIso || weekOffset != 0
        else -> weekOffset != 0
    }

    val allLists = remember(lists, tasks) {
        (listOf("Inbox") + lists + tasks.map { it.listName }).distinct()
    }
    val filteredTasks = remember(tasks, showCompletedInCal, selectedListFilters, selectedDayIso, todayIso) {
        tasks.filter { t ->
            (showCompletedInCal || (!calIsTaskDoneOn(t, selectedDayIso, todayIso) && !t.wontDo)) &&
                (selectedListFilters.isEmpty() || t.listName in selectedListFilters)
        }
    }
    val unscheduledTasks = remember(tasks, selectedListFilters, todayIso) {
        tasks.filter { t ->
            !TaktDates.isTaskDoneOnDate(t, todayIso) && !t.wontDo &&
                (t.startMinutes == null || t.dueDateIso.isBlank()) &&
                (selectedListFilters.isEmpty() || t.listName in selectedListFilters)
        }
    }

    // Active highlight times on the left time axis
    val axisHighlightTimes: List<Int> = remember(
        activeEditTaskId, editDraftStartMin, editDraftDurationMin,
        dragCreateDayIso, dragCreateStartMin, dragCreateEndMin,
        arrangeDraggingTask, arrangeDragPreviewMin
    ) {
        when {
            activeEditTaskId != null -> listOf(
                editDraftStartMin.coerceIn(0, 1439),
                (editDraftStartMin + editDraftDurationMin).coerceIn(0, 1439)
            )
            dragCreateDayIso != null -> listOf(
                dragCreateStartMin.coerceIn(0, 1439),
                dragCreateEndMin.coerceIn(0, 1439)
            )
            arrangeDraggingTask != null -> listOf(
                arrangeDragPreviewMin.coerceIn(0, 1439)
            )
            else -> emptyList()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activeEditTaskId = null
            dragCreateDayIso = null
            arrangeDraggingTask = null
        }
    }

    val handleDeleteRequest: (TaskItem) -> Unit = { t ->
        selectedTaskId = null
        if (t.repeatRule != RepeatRule.NONE) {
            recurringDeleteTask = t
        } else {
            undoDeletedTask = t
            onDeleteTask(t)
        }
    }

    val commitTimeEdit: (TaskItem, String, Int, Int) -> Unit = { t, dateIso, startMin, durMin ->
        val safeStart = startMin.coerceIn(0, 1425)
        val safeDur = durMin.coerceIn(15, 1440)
        if (t.repeatRule != RepeatRule.NONE && (dateIso != t.dueDateIso || safeStart != t.startMinutes || safeDur != t.durationMinutes)) {
            pendingRecurringEdit = PendingTimeEdit(t, selectedTaskDateIso ?: activeEditOriginIso ?: t.dueDateIso, dateIso, safeStart, safeDur)
        } else {
            onUpdateTask(t.copy(dueDateIso = dateIso, isAllDay = false, startMinutes = safeStart, durationMinutes = safeDur))
        }
    }

    val jumpToToday: () -> Unit = {
        weekOffset = 0
        monthOffset = 0
        selectedDayIso = todayIso
        selectedTaskId = null
    }

    val swipeModifier = Modifier.pointerInput(viewMode) {
        var accumulated = 0f
        detectHorizontalDragGestures(
            onDragStart = { accumulated = 0f },
            onHorizontalDrag = { _, dragAmount ->
                if (activeEditTaskId == null && dragCreateDayIso == null && arrangeDraggingTask == null) {
                    accumulated += dragAmount
                }
            },
            onDragEnd = {
                if (activeEditTaskId == null && dragCreateDayIso == null && arrangeDraggingTask == null) {
                    val threshold = 70f
                    if (accumulated < -threshold) {
                        if (viewMode == "MONTH") monthOffset++ else weekOffset++
                        selectedTaskId = null
                    } else if (accumulated > threshold) {
                        if (viewMode == "MONTH") monthOffset-- else weekOffset--
                        selectedTaskId = null
                    }
                }
                accumulated = 0f
            },
            onDragCancel = { accumulated = 0f }
        )
    }

    fun updateArrangeDragTarget(rootPos: Offset) {
        arrangeDragRootPos = rootPos
        // Check cancel zone (bottom-right FAB)
        val inCancel = cancelFabRootSize.width > 0 &&
            rootPos.x >= cancelFabRootPos.x - 24f &&
            rootPos.x <= cancelFabRootPos.x + cancelFabRootSize.width + 24f &&
            rootPos.y >= cancelFabRootPos.y - 24f &&
            rootPos.y <= cancelFabRootPos.y + cancelFabRootSize.height + 24f
        arrangeDragOverCancel = inCancel

        if (!inCancel && gridRootSize.width > 0 && visibleDays.isNotEmpty()) {
            val relX = (rootPos.x - gridRootPos.x - timeAxisWidthPx).coerceAtLeast(0f)
            val colsWidth = (gridRootSize.width - timeAxisWidthPx).coerceAtLeast(1f)
            val colW = colsWidth / visibleDays.size.toFloat()
            val colIdx = (relX / colW).toInt().coerceIn(0, visibleDays.lastIndex)
            arrangeDragPreviewIso = visibleDays[colIdx]
            val relY = (rootPos.y - gridRootPos.y).coerceAtLeast(0f)
            val rawMin = (yPxToMinute(relY) / 15f).roundToInt() * 15
            arrangeDragPreviewMin = rawMin.coerceIn(0, 1410)
        }
    }

    fun finishArrangeDrag() {
        val dragging = arrangeDraggingTask
        val targetIso = arrangeDragPreviewIso
        val targetMin = arrangeDragPreviewMin
        val cancelled = arrangeDragOverCancel
        arrangeDraggingTask = null
        arrangeDragOverCancel = false
        arrangeDragPreviewIso = null
        if (dragging != null && !cancelled && targetIso != null) {
            onUpdateTask(
                dragging.copy(
                    dueDateIso = targetIso,
                    isAllDay = false,
                    startMinutes = targetMin,
                    durationMinutes = dragging.durationMinutes.coerceIn(30, 1440)
                )
            )
        }
        reopenArrangeAfterDrop = false
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // --- Clean Top Calendar Bar (NO ‹ › navigation arrows!) ---
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { jumpToToday() }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Text(
                        headerLabel,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        maxLines = 1
                    )
                    if (isAwayFromToday) {
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            color = TaktPurple.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                if (isAr) "اليوم" else "Today",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TaktPurpleGlow,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { showArrangeDrawer = true }) {
                    Icon(
                        Icons.Default.FormatListBulleted,
                        contentDescription = "Arrange Tasks",
                        tint = if (showArrangeDrawer) TaktPurpleGlow else MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(onClick = { showViewStrip = !showViewStrip }) {
                    Icon(
                        Icons.Default.DateRange,
                        contentDescription = "View Mode",
                        tint = if (showViewStrip) TaktPurpleGlow else MaterialTheme.colorScheme.onSurface
                    )
                }
                Box {
                    IconButton(onClick = { showMoreMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "More")
                    }
                    DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(if (isAr) "نطاق العرض" else "Filter View Range") },
                            onClick = { showMoreMenu = false; showFilterListsDialog = true }
                        )
                        DropdownMenuItem(
                            text = { Text(if (showCompletedInCal) (if (isAr) "إخفاء المكتملة" else "Hide Completed") else (if (isAr) "إظهار المكتملة" else "Show Completed")) },
                            onClick = { showCompletedInCal = !showCompletedInCal; showMoreMenu = false }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isAr) "ترتيب المهام" else "Arrange Tasks") },
                            onClick = { showArrangeDrawer = true; showMoreMenu = false }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isAr) "مشاركة الجدول" else "Share") },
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

            // --- Inline TickTick-style View Switcher ---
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
                                        selectedTaskId = null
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
                // --- MONTH VIEW (swipe horizontally to change month, no arrows needed) ---
                val mCal = remember(monthOffset) {
                    TaktDates.todayCalendar().apply {
                        set(Calendar.DAY_OF_MONTH, 1)
                        add(Calendar.MONTH, monthOffset)
                    }
                }
                val daysInMonth = mCal.getActualMaximum(Calendar.DAY_OF_MONTH)
                val firstDow = (mCal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY + 7) % 7
                Column(modifier = Modifier.weight(1f).fillMaxWidth().then(swipeModifier)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp)) {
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
                                        val dayTasks = filteredTasks.filter { TaktDates.taskOccursOnDate(it, iso) }
                                        val isToday = iso == todayIso
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(78.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isToday) TaktPurple.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface)
                                                .clickable { selectedDayIso = iso; quickAddDraft = QuickAddDraft(iso, 9 * 60, 60) }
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
                                                        .background(if (calIsTaskDoneOn(dt, iso, todayIso)) calDesaturated(calPriorityColor(dt.priority), factor = 0.78f, alpha = 0.48f) else calPriorityColor(dt.priority))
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
                }
            } else {
                // --- PINNED WEEK STRIP (Shared across LIST, DAY, 3DAY, WEEK!) ---
                Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(swipeModifier)
                            .padding(end = 4.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.width(timeAxisWidth),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "W$weekNum",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        val headerDays = if (viewMode == "LIST") weekDays else visibleDays
                        headerDays.forEach { iso ->
                            val isToday = iso == todayIso
                            val isSel = iso == selectedDayIso
                            val dayInteraction = remember(iso) { MutableInteractionSource() }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(
                                        interactionSource = dayInteraction,
                                        indication = null
                                    ) { selectedDayIso = iso; selectedTaskId = null },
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
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                isToday && isSel -> TaktPurple
                                                isToday -> TaktPurple.copy(alpha = 0.85f)
                                                isSel -> TaktPurple.copy(alpha = 0.28f)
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

                    if (viewMode == "LIST") {
                        // --- UPGRADED TICKTICK-STYLE LIST VIEW ---
                        val dayAll = tasks.filter {
                            TaktDates.taskOccursOnDate(it, selectedDayIso) &&
                                !it.wontDo &&
                                (selectedListFilters.isEmpty() || it.listName in selectedListFilters)
                        }.sortedBy { it.startMinutes ?: 9999 }
                        val activeDayTasks = dayAll.filter { !calIsTaskDoneOn(it, selectedDayIso, todayIso) }
                        val completedDayTasks = dayAll.filter { calIsTaskDoneOn(it, selectedDayIso, todayIso) }
                        val sectionTitle = when (TaktDates.daysUntil(selectedDayIso)) {
                            0 -> if (isAr) "اليوم" else "TODAY"
                            -1 -> if (isAr) "أمس" else "YESTERDAY"
                            1 -> if (isAr) "غداً" else "TOMORROW"
                            else -> "${TaktDates.dayNumber(selectedDayIso)} ${TaktDates.shortDayName(selectedDayIso).uppercase(Locale.US)}"
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxWidth().then(swipeModifier)) {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 84.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (activeDayTasks.isNotEmpty()) {
                                    item(key = "sec_active_$selectedDayIso") {
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.surface,
                                            tonalElevation = 1.dp,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                                                Text(
                                                    sectionTitle,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                                )
                                                activeDayTasks.forEachIndexed { idx, t ->
                                                    ListDayTaskRow(
                                                        task = t,
                                                        isDone = calIsTaskDoneOn(t, selectedDayIso, todayIso),
                                                        is24h = is24h,
                                                        onToggleDone = { onUpdateTask(TaktDates.toggleTaskCompletion(t, selectedDayIso)) },
                                                        onClick = { onEditTask(t) },
                                                        onLongClick = { handleDeleteRequest(t) }
                                                    )
                                                    if (idx < activeDayTasks.lastIndex) {
                                                        HorizontalDivider(
                                                            modifier = Modifier.padding(start = 46.dp, end = 14.dp),
                                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                if (completedDayTasks.isNotEmpty() && showCompletedInCal) {
                                    item(key = "sec_done_$selectedDayIso") {
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable { completedListExpanded = !completedListExpanded }
                                                        .padding(horizontal = 14.dp, vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        if (isAr) "المكتملة" else "COMPLETED",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Text(
                                                        "${completedDayTasks.size}",
                                                        fontSize = 11.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                if (completedListExpanded) {
                                                    completedDayTasks.forEachIndexed { idx, t ->
                                                        ListDayTaskRow(
                                                            task = t,
                                                            isDone = calIsTaskDoneOn(t, selectedDayIso, todayIso),
                                                            is24h = is24h,
                                                            onToggleDone = { onUpdateTask(TaktDates.toggleTaskCompletion(t, selectedDayIso)) },
                                                            onClick = { onEditTask(t) },
                                                            onLongClick = { handleDeleteRequest(t) }
                                                        )
                                                        if (idx < completedDayTasks.lastIndex) {
                                                            HorizontalDivider(
                                                                modifier = Modifier.padding(start = 46.dp, end = 14.dp),
                                                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                if (activeDayTasks.isEmpty() && (!showCompletedInCal || completedDayTasks.isEmpty())) {
                                    item(key = "empty_$selectedDayIso") {
                                        Box(
                                            modifier = Modifier.fillMaxWidth().padding(top = 64.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                if (isAr) "لا توجد مهام لهذا اليوم" else "No tasks for this day",
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontSize = 13.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // --- ALL-DAY TASKS STRIP ---
                        val allDayAny = visibleDays.any { iso -> filteredTasks.any { TaktDates.taskOccursOnDate(it, iso) && (it.isAllDay || it.startMinutes == null) } }
                        if (allDayAny) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 92.dp)
                                    .verticalScroll(rememberScrollState())
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f))
                                    .padding(start = timeAxisWidth, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                visibleDays.forEach { iso ->
                                    val ad = filteredTasks.filter { TaktDates.taskOccursOnDate(it, iso) && (it.isAllDay || it.startMinutes == null) }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        ad.take(3).forEach { t ->
                                            var pillRootOrigin by remember(t.id) { mutableStateOf(Offset.Zero) }
                                            val latestAllDayT by rememberUpdatedState(t)
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .onGloballyPositioned { coords -> pillRootOrigin = coords.positionInRoot() }
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(if (calIsTaskDoneOn(t, iso, todayIso)) calDesaturated(calPriorityColor(t.priority), factor = 0.78f, alpha = 0.48f) else calPriorityColor(t.priority))
                                                    .pointerInput(t.id) {
                                                        val touchSlop = viewConfiguration.touchSlop
                                                        val longPressMs = viewConfiguration.longPressTimeoutMillis
                                                        awaitEachGesture {
                                                            val down = awaitFirstDown(requireUnconsumed = false)
                                                            val downPos = down.position
                                                            var movedEarly = false
                                                            var releasedAsTap = false
                                                            withTimeoutOrNull(longPressMs) {
                                                                while (true) {
                                                                    val event = awaitPointerEvent()
                                                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                                    if (!change.pressed) {
                                                                        if (!change.isConsumed) releasedAsTap = true
                                                                        break
                                                                    }
                                                                    if ((change.position - downPos).getDistance() > touchSlop) {
                                                                        movedEarly = true
                                                                        break
                                                                    }
                                                                }
                                                            }
                                                            if (releasedAsTap && !movedEarly) {
                                                                onEditTask(latestAllDayT)
                                                            } else if (!movedEarly && !releasedAsTap) {
                                                                var completedDrag = false
                                                                try {
                                                                    arrangeDraggingTask = latestAllDayT
                                                                    reopenArrangeAfterDrop = false
                                                                    updateArrangeDragTarget(pillRootOrigin + downPos)
                                                                    while (true) {
                                                                        val event = awaitPointerEvent()
                                                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                                        change.consume()
                                                                        updateArrangeDragTarget(pillRootOrigin + change.position)
                                                                        if (!change.pressed) break
                                                                    }
                                                                    completedDrag = true
                                                                    finishArrangeDrag()
                                                                } finally {
                                                                    if (!completedDrag) {
                                                                        arrangeDraggingTask = null
                                                                        arrangeDragPreviewIso = null
                                                                        arrangeDragOverCancel = false
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    t.title,
                                                    fontSize = 9.sp,
                                                    color = Color.White,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        if (ad.size > 3) {
                                            Text("+${ad.size - 3}", fontSize = 8.sp, color = TaktPurpleGlow)
                                        }
                                    }
                                }
                            }
                        }

                        // --- SCROLLABLE 24H TIMELINE GRID ---
                        val scrollState = rememberScrollState()
                        LaunchedEffect(Unit) {
                            withFrameNanos { }
                            runCatching {
                                if (scrollState.maxValue > 0) {
                                    scrollState.scrollTo(400.coerceAtMost(scrollState.maxValue))
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val pressed = event.changes.filter { it.pressed }
                                            if (pressed.size >= 2) {
                                                val zoom = event.calculateZoom()
                                                if (zoom != 1f && zoom.isFinite()) {
                                                    hourHeightDp = (hourHeightDp * zoom).coerceIn(32f, 120f)
                                                    event.changes.forEach { it.consume() }
                                                }
                                            }
                                            if (pressed.isEmpty()) break
                                        }
                                    }
                                }
                                .then(swipeModifier)
                                .verticalScroll(scrollState)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(totalGridHeight)
                                    .onGloballyPositioned { coords ->
                                        gridRootPos = coords.positionInRoot()
                                        gridRootSize = coords.size
                                    }
                            ) {
                                // 1. Hour rows & subtle Today column highlight (with real quiet-hour collapse bands)
                                for (h in 0..23) {
                                    val rowSpan = hourSpanFloats[h]
                                    if (rowSpan <= 0f) continue
                                    val rowH = rowSpan.dp
                                    val lbl = formatCompactTime(h * 60, is24h)
                                    val isCollapsedBand = (h == 0 && collapseEarlyMorning) || (h == 21 && collapseLateNight)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .offset(y = hourTopFloats[h].dp)
                                            .height(rowH)
                                    ) {
                                        Box(modifier = Modifier.width(timeAxisWidth).fillMaxHeight().padding(end = 4.dp)) {
                                            Text(
                                                lbl,
                                                modifier = Modifier.fillMaxWidth().align(Alignment.TopEnd),
                                                fontSize = 9.sp,
                                                maxLines = 1,
                                                softWrap = false,
                                                textAlign = TextAlign.End,
                                                color = if (isCollapsedBand) TaktPurpleGlow else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (h == 0 || h == 21) {
                                                val isActive = if (h == 0) collapseEarlyMorning else collapseLateNight
                                                Box(
                                                    modifier = Modifier
                                                        .align(if (isActive) Alignment.BottomCenter else Alignment.CenterEnd)
                                                        .padding(bottom = if (isActive) 2.dp else 0.dp, end = if (isActive) 0.dp else 2.dp)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(
                                                            if (isActive) TaktPurple.copy(alpha = 0.35f)
                                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                                        )
                                                        .clickable {
                                                            if (h == 0) collapseEarlyMorning = !collapseEarlyMorning
                                                            else collapseLateNight = !collapseLateNight
                                                        }
                                                        .padding(horizontal = 6.dp, vertical = 1.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        "↕",
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (isActive) TaktPurpleGlow else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                        visibleDays.forEach { iso ->
                                            val isTodayCol = iso == todayIso
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(rowH)
                                                    .background(
                                                        when {
                                                            isCollapsedBand -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.14f)
                                                            isTodayCol -> TaktPurple.copy(alpha = 0.08f)
                                                            else -> Color.Transparent
                                                        }
                                                    )
                                                    .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f))
                                            )
                                        }
                                    }
                                }

                                // 2. Exact highlighted time labels on the left time axis (during drag/resize/create)
                                axisHighlightTimes.distinct().forEach { mins ->
                                    val yDp = (minuteToYDp(mins) - 8.dp).coerceAtLeast(0.dp)
                                    Text(
                                        formatCompactTime(mins, is24h),
                                        fontSize = 8.5.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .offset(y = yDp)
                                            .width(timeAxisWidth)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(TaktPurple)
                                            .padding(horizontal = 2.dp, vertical = 1.dp)
                                    )
                                }

                                // 3. Unified Tap + Long-press Drag-to-Create empty slot overlay
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(totalGridHeight)
                                        .padding(start = timeAxisWidth)
                                ) {
                                    visibleDays.forEach { iso ->
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(totalGridHeight)
                                                .pointerInput(iso, hourHeightPx, collapseEarlyMorning, collapseLateNight) {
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
                                                                    if (!change.isConsumed) releasedAsTap = true
                                                                    break
                                                                }
                                                                if ((change.position - downPos).getDistance() > touchSlop) {
                                                                    movedBeforeLongPress = true
                                                                    break
                                                                }
                                                            }
                                                        }
                                                        if (releasedAsTap && !movedBeforeLongPress) {
                                                            if (selectedTaskId != null) {
                                                                selectedTaskId = null
                                                            } else {
                                                                val h = (yPxToMinute(downPos.y) / 60).coerceIn(0, 23)
                                                                quickAddDraft = QuickAddDraft(iso, h * 60, 60)
                                                            }
                                                        } else if (!movedBeforeLongPress && !releasedAsTap) {
                                                            var targetIso: String? = null
                                                            var s = 0
                                                            var dur = 60
                                                            try {
                                                                selectedTaskId = null
                                                                val rawMin = (yPxToMinute(downPos.y) / 15f).roundToInt() * 15
                                                                val sMin = rawMin.coerceIn(0, 1410)
                                                                dragCreateDayIso = iso
                                                                dragCreateStartMin = sMin
                                                                dragCreateEndMin = (sMin + 60).coerceAtMost(1440)
                                                                while (true) {
                                                                    val event = awaitPointerEvent()
                                                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                                    change.consume()
                                                                    val curMin = (yPxToMinute(change.position.y) / 15f).roundToInt() * 15
                                                                    val clamped = curMin.coerceIn(0, 1440)
                                                                    if (clamped >= dragCreateStartMin + 15) {
                                                                        dragCreateEndMin = clamped
                                                                    } else if (clamped < dragCreateStartMin) {
                                                                        dragCreateEndMin = (dragCreateStartMin + 30).coerceAtMost(1440)
                                                                    }
                                                                    if (!change.pressed) break
                                                                }
                                                                targetIso = dragCreateDayIso
                                                                s = dragCreateStartMin
                                                                dur = (dragCreateEndMin - s).coerceAtLeast(15)
                                                            } finally {
                                                                dragCreateDayIso = null
                                                            }
                                                            if (targetIso != null) {
                                                                targetIso?.let { quickAddDraft = QuickAddDraft(it, s, dur) }
                                                            }
                                                        }
                                                    }
                                                }
                                        ) {
                                            // Live "Add a task" block during empty-slot drag
                                            if (dragCreateDayIso == iso) {
                                                val s = dragCreateStartMin.coerceIn(0, 1425)
                                                val dur = (dragCreateEndMin - s).coerceAtLeast(15)
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 1.dp)
                                                        .offset(y = minuteToYDp(s))
                                                        .height((minuteToYDp(s + dur) - minuteToYDp(s)).coerceAtLeast(28.dp))
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(TaktPurple.copy(alpha = 0.88f))
                                                        .border(1.5.dp, Color.White, RoundedCornerShape(6.dp))
                                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                                ) {
                                                    Column {
                                                        Text(
                                                            if (visibleDays.size >= 5) {
                                                                if (isAr) "إضافة" else "+ Task"
                                                            } else {
                                                                if (isAr) "إضافة مهمة" else "Add a task"
                                                            },
                                                            color = Color.White,
                                                            fontSize = 9.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                            softWrap = false,
                                                            overflow = TextOverflow.Ellipsis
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

                                            // Live preview block during Arrange Tasks drag-and-drop
                                            val dtPreview = arrangeDraggingTask
                                            if (dtPreview != null && arrangeDragPreviewIso == iso) {
                                                val dt = dtPreview
                                                val s = arrangeDragPreviewMin.coerceIn(0, 1425)
                                                val dur = dt.durationMinutes.coerceIn(30, 1440)
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 1.dp)
                                                        .offset(y = minuteToYDp(s))
                                                        .height((minuteToYDp(s + dur) - minuteToYDp(s)).coerceAtLeast(28.dp))
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(calPriorityColor(dt.priority).copy(alpha = 0.88f))
                                                        .border(1.5.dp, Color.White, RoundedCornerShape(6.dp))
                                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                                ) {
                                                    Text(dt.title, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                            }
                                        }
                                    }
                                }

                                // 4. Timed Task Blocks Overlay (with direct drag-to-move & circular top/bottom resize handles!)
                                val gridColsWidthPx = (gridRootSize.width - timeAxisWidthPx).coerceAtLeast(1f)
                                val colWidthPx = gridColsWidthPx / visibleDays.size.coerceAtLeast(1).toFloat()

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(totalGridHeight)
                                        .padding(start = timeAxisWidth)
                                ) {
                                    visibleDays.forEachIndexed { colIdx, iso ->
                                        val timed = filteredTasks.filter {
                                            val isDraggedHere = activeEditTaskId == it.id && activeEditHostCol == colIdx
                                            (TaktDates.taskOccursOnDate(it, iso) || isDraggedHere) &&
                                                !it.isAllDay && it.startMinutes != null
                                        }
                                        val laneMap = remember(timed) { assignCalendarOverlapLanes(timed) }
                                        BoxWithConstraints(modifier = Modifier.weight(1f).height(totalGridHeight)) {
                                            val totalColW = maxWidth
                                            timed.forEach { t ->
                                                val isEditing = activeEditTaskId == t.id && (activeEditHostCol == colIdx || (activeEditHostCol < 0 && (activeEditOriginIso == null || activeEditOriginIso == iso)))
                                                val isSelected = selectedTaskId == t.id && (selectedTaskDateIso == null || selectedTaskDateIso == iso)
                                                val start = (if (isEditing) editDraftStartMin else (t.startMinutes ?: 0)).coerceIn(0, 1425)
                                                val dur = (if (isEditing) editDraftDurationMin else t.durationMinutes).coerceIn(15, 1440)
                                                val topDp = minuteToYDp(start)
                                                val endDp = minuteToYDp(start + dur)
                                                val hDp = (endDp - topDp - 2.5.dp).coerceAtLeast(20.dp)
                                                val laneInfo = laneMap[t.id] ?: CalendarLaneInfo(0, 1)
                                                val segW = totalColW / laneInfo.laneCount.toFloat()
                                                val dragColShift = if (isEditing) {
                                                    val targetIdx = visibleDays.indexOf(editDraftDateIso)
                                                    if (targetIdx >= 0) targetIdx - colIdx else 0
                                                } else 0
                                                val xOff = segW * laneInfo.lane.toFloat() + totalColW * dragColShift.toFloat()

                                                Box(
                                                    modifier = Modifier
                                                        .offset(x = xOff, y = topDp)
                                                        .width(segW)
                                                        .height(hDp)
                                                        .padding(horizontal = 1.5.dp, vertical = 1.dp)
                                                ) {
                                                    // Main task block body (tap = edit, long-press = select + direct drag move!)
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .background(
                                                                run {
                                                                    val doneNow = calIsTaskDoneOn(t, iso, todayIso)
                                                                    val baseCol = calPriorityColor(t.priority)
                                                                    when {
                                                                        doneNow -> calDesaturated(baseCol, factor = 0.78f, alpha = 0.48f)
                                                                        isEditing || isSelected -> baseCol.copy(alpha = 1f)
                                                                        iso < todayIso -> calDesaturated(baseCol, factor = 0.35f, alpha = 0.60f)
                                                                        else -> baseCol.copy(alpha = 0.92f)
                                                                    }
                                                                }
                                                            )
                                                            .then(
                                                                if (isSelected || isEditing) Modifier.border(1.5.dp, Color.White, RoundedCornerShape(6.dp))
                                                                else Modifier
                                                            )
                                                            .pointerInput(t, colWidthPx, hourHeightDp, collapseEarlyMorning, collapseLateNight) {
                                                                val touchSlop = viewConfiguration.touchSlop
                                                                val longPressMs = viewConfiguration.longPressTimeoutMillis
                                                                awaitEachGesture {
                                                                    val down = awaitFirstDown(requireUnconsumed = false)
                                                                    val downPos = down.position
                                                                    var movedEarly = false
                                                                    var releasedAsTap = false
                                                                    withTimeoutOrNull(longPressMs) {
                                                                        while (true) {
                                                                            val event = awaitPointerEvent()
                                                                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                                            if (!change.pressed) {
                                                                                if (!change.isConsumed) releasedAsTap = true
                                                                                break
                                                                            }
                                                                            if ((change.position - downPos).getDistance() > touchSlop) {
                                                                                movedEarly = true
                                                                                break
                                                                            }
                                                                        }
                                                                    }
                                                                    if (releasedAsTap && !movedEarly) {
                                                                        if (selectedTaskId == t.id && selectedTaskDateIso == iso) {
                                                                            onEditTask(t)
                                                                        } else {
                                                                            selectedTaskId = t.id
                                                                            selectedTaskDateIso = iso
                                                                        }
                                                                    } else if (!movedEarly && !releasedAsTap) {
                                                                        var moved = false
                                                                        var fDate = t.dueDateIso
                                                                        var fStart = t.startMinutes ?: 0
                                                                        var fDur = t.durationMinutes.coerceIn(15, 1440)
                                                                        try {
                                                                            selectedTaskId = t.id
                                                                            selectedTaskDateIso = iso
                                                                            activeEditTaskId = t.id
                                                                            activeEditOriginIso = iso
                                                                            activeEditHostCol = colIdx
                                                                            editDraftDateIso = iso
                                                                            editDraftStartMin = t.startMinutes ?: 0
                                                                            editDraftDurationMin = t.durationMinutes.coerceIn(15, 1440)
                                                                            var cumDx = 0f
                                                                            var cumDy = 0f
                                                                            var dragWeekOffset = weekOffset
                                                                            var dragDays = visibleDays
                                                                            var dragOriginCol = colIdx
                                                                            var lastEdgeFlipMs = 0L
                                                                            while (true) {
                                                                                val event = awaitPointerEvent()
                                                                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                                                val delta = change.position - change.previousPosition
                                                                                cumDx += delta.x
                                                                                cumDy += delta.y
                                                                                change.consume()
                                                                                val baseY = minuteToYPx(t.startMinutes ?: 0)
                                                                                val newMinRaw = yPxToMinute(baseY + cumDy)
                                                                                val snapped = (newMinRaw / 15f).roundToInt() * 15
                                                                                editDraftStartMin = snapped.coerceIn(0, (1440 - editDraftDurationMin).coerceAtLeast(0))
                                                                                val colDelta = (cumDx / colWidthPx).roundToInt()
                                                                                val rawIdx = dragOriginCol + colDelta
                                                                                val nowMs = System.currentTimeMillis()
                                                                                if ((viewMode == "WEEK" || viewMode == "3DAY") && rawIdx > dragDays.lastIndex && (nowMs - lastEdgeFlipMs) >= 550L) {
                                                                                    lastEdgeFlipMs = nowMs
                                                                                    dragWeekOffset++
                                                                                    weekOffset = dragWeekOffset
                                                                                    dragDays = runCatching { TaktDates.weekDaysIso(dragWeekOffset, settings.startDayOfWeek) }.getOrDefault(dragDays)
                                                                                    editDraftDateIso = dragDays.firstOrNull() ?: editDraftDateIso
                                                                                    selectedDayIso = editDraftDateIso
                                                                                    dragOriginCol = 0
                                                                                    cumDx = 0f
                                                                                } else if ((viewMode == "WEEK" || viewMode == "3DAY") && rawIdx < 0 && (nowMs - lastEdgeFlipMs) >= 550L) {
                                                                                    lastEdgeFlipMs = nowMs
                                                                                    dragWeekOffset--
                                                                                    weekOffset = dragWeekOffset
                                                                                    dragDays = runCatching { TaktDates.weekDaysIso(dragWeekOffset, settings.startDayOfWeek) }.getOrDefault(dragDays)
                                                                                    editDraftDateIso = dragDays.lastOrNull() ?: editDraftDateIso
                                                                                    selectedDayIso = editDraftDateIso
                                                                                    dragOriginCol = dragDays.lastIndex
                                                                                    cumDx = 0f
                                                                                } else if (rawIdx in 0..dragDays.lastIndex) {
                                                                                    editDraftDateIso = dragDays[rawIdx]
                                                                                    selectedDayIso = editDraftDateIso
                                                                                }
                                                                                if (!change.pressed) break
                                                                            }
                                                                            moved = editDraftDateIso != iso || abs(editDraftStartMin - (t.startMinutes ?: 0)) >= 15
                                                                            fDate = editDraftDateIso
                                                                            fStart = editDraftStartMin
                                                                            fDur = editDraftDurationMin
                                                                        } finally {
                                                                            activeEditTaskId = null
                                                                            activeEditHostCol = -1
                                                                            activeEditOriginIso = null
                                                                        }
                                                                        if (moved) {
                                                                            commitTimeEdit(t, fDate, fStart, fDur)
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                            .padding(horizontal = 3.dp, vertical = 2.dp)
                                                    ) {
                                                        Column {
                                                            val allowWrap = dur >= 120 && segW >= 42.dp
                                                            val isDoneBlock = calIsTaskDoneOn(t, iso, todayIso)
                                                            Text(
                                                                t.title,
                                                                color = if (isDoneBlock) Color.White.copy(alpha = 0.58f) else Color.White,
                                                                fontSize = 9.5.sp,
                                                                lineHeight = 11.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                maxLines = if (allowWrap) 2 else 1,
                                                                softWrap = allowWrap,
                                                                overflow = TextOverflow.Ellipsis,
                                                                textDecoration = if (isDoneBlock) TextDecoration.LineThrough else null
                                                            )
                                                            if (dur >= 45 && segW >= 54.dp) {
                                                                Text(
                                                                    formatCompactTime(start, is24h),
                                                                    color = if (isDoneBlock) Color.White.copy(alpha = 0.50f) else Color.White.copy(alpha = 0.85f),
                                                                    fontSize = 8.sp,
                                                                    maxLines = 1,
                                                                    softWrap = false,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                        }
                                                    }

                                                    // Top Resize Handle (white circle) when selected
                                                    if (isSelected) {
                                                        Box(
                                                            modifier = Modifier
                                                                .align(Alignment.TopCenter)
                                                                .offset(y = (-7).dp)
                                                                .size(16.dp)
                                                                .clip(CircleShape)
                                                                .background(Color.White)
                                                                .border(2.dp, TaktPurple, CircleShape)
                                                                .pointerInput(t, hourHeightDp, collapseEarlyMorning, collapseLateNight) {
                                                                    var cumDy = 0f
                                                                    detectDragGestures(
                                                                        onDragStart = {
                                                                            cumDy = 0f
                                                                            activeEditTaskId = t.id
                                                                            activeEditOriginIso = iso
                                                                            editDraftDateIso = iso
                                                                            editDraftStartMin = t.startMinutes ?: 0
                                                                            editDraftDurationMin = t.durationMinutes.coerceIn(15, 1440)
                                                                        },
                                                                        onDrag = { change, dragAmount ->
                                                                            change.consume()
                                                                            cumDy += dragAmount.y
                                                                            val origStart = t.startMinutes ?: 0
                                                                            val origEnd = origStart + t.durationMinutes.coerceIn(15, 1440)
                                                                            val targetMin = (yPxToMinute(minuteToYPx(origStart) + cumDy) / 15f).roundToInt() * 15
                                                                            val newStart = targetMin.coerceIn(0, (origEnd - 15).coerceAtLeast(0))
                                                                            editDraftStartMin = newStart
                                                                            editDraftDurationMin = (origEnd - newStart).coerceAtLeast(15)
                                                                        },
                                                                        onDragEnd = {
                                                                            val fDate = editDraftDateIso
                                                                            val fStart = editDraftStartMin
                                                                            val fDur = editDraftDurationMin
                                                                            activeEditTaskId = null
                                                                            commitTimeEdit(t, fDate, fStart, fDur)
                                                                        },
                                                                        onDragCancel = { activeEditTaskId = null }
                                                                    )
                                                                }
                                                        )
                                                        // Bottom Resize Handle (white circle) when selected
                                                        Box(
                                                            modifier = Modifier
                                                                .align(Alignment.BottomCenter)
                                                                .offset(y = 7.dp)
                                                                .size(16.dp)
                                                                .clip(CircleShape)
                                                                .background(Color.White)
                                                                .border(2.dp, TaktPurple, CircleShape)
                                                                .pointerInput(t, hourHeightDp, collapseEarlyMorning, collapseLateNight) {
                                                                    var cumDy = 0f
                                                                    detectDragGestures(
                                                                        onDragStart = {
                                                                            cumDy = 0f
                                                                            activeEditTaskId = t.id
                                                                            activeEditOriginIso = iso
                                                                            editDraftDateIso = iso
                                                                            editDraftStartMin = t.startMinutes ?: 0
                                                                            editDraftDurationMin = t.durationMinutes.coerceIn(15, 1440)
                                                                        },
                                                                        onDrag = { change, dragAmount ->
                                                                            change.consume()
                                                                            cumDy += dragAmount.y
                                                                            val origStart = t.startMinutes ?: 0
                                                                            val origDur = t.durationMinutes.coerceIn(15, 1440)
                                                                            val targetEnd = (yPxToMinute(minuteToYPx(origStart + origDur) + cumDy) / 15f).roundToInt() * 15
                                                                            val maxDur = (1440 - editDraftStartMin).coerceAtLeast(15)
                                                                            editDraftDurationMin = (targetEnd - editDraftStartMin).coerceIn(15, maxDur)
                                                                        },
                                                                        onDragEnd = {
                                                                            val fDate = editDraftDateIso
                                                                            val fStart = editDraftStartMin
                                                                            val fDur = editDraftDurationMin
                                                                            activeEditTaskId = null
                                                                            commitTimeEdit(t, fDate, fStart, fDur)
                                                                        },
                                                                        onDragCancel = { activeEditTaskId = null }
                                                                    )
                                                                }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // 4.5. Live current-time red indicator line + dot on Today's column
                                val todayColIdx = visibleDays.indexOf(todayIso)
                                if (todayColIdx >= 0 && gridRootSize.width > 0) {
                                    val nowY = minuteToYDp(nowMinutes)
                                    val gridWdpNow = with(density) { gridRootSize.width.toDp() }
                                    val colsWdpNow = (gridWdpNow - timeAxisWidth).coerceAtLeast(1.dp)
                                    val colWdpNow = colsWdpNow / visibleDays.size.coerceAtLeast(1).toFloat()
                                    val lineStartX = timeAxisWidth + colWdpNow * todayColIdx
                                    Box(
                                        modifier = Modifier
                                            .offset(x = lineStartX - 3.dp, y = nowY - 3.dp)
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFEF4444))
                                    )
                                    Box(
                                        modifier = Modifier
                                            .offset(x = lineStartX, y = nowY - 0.75.dp)
                                            .width(colWdpNow)
                                            .height(1.5.dp)
                                            .background(Color(0xFFEF4444))
                                    )
                                }

                                // 5. Non-blocking floating action bar ABOVE selected task (Done | Duplicate | Delete)
                                val selTask = remember(selectedTaskId, filteredTasks) {
                                    if (selectedTaskId == null) null else filteredTasks.firstOrNull { it.id == selectedTaskId }
                                }
                                if (selTask != null && activeEditTaskId == null) {
                                    val taskStartMin = (selTask.startMinutes ?: 0).coerceIn(0, 1425)
                                    val taskDurMin = selTask.durationMinutes.coerceIn(15, 1440)
                                    val taskTopDp = minuteToYDp(taskStartMin)
                                    val taskHeightDp = (minuteToYDp(taskStartMin + taskDurMin) - taskTopDp).coerceAtLeast(24.dp)
                                    val barY = if (taskTopDp < 60.dp) {
                                        taskTopDp + taskHeightDp + 14.dp
                                    } else {
                                        taskTopDp - 50.dp
                                    }
                                    val gridWdp = with(density) { gridRootSize.width.toDp() }.coerceAtLeast(260.dp)
                                    val pillWdp = 196.dp
                                    val colsWdp = (gridWdp - timeAxisWidth).coerceAtLeast(pillWdp)
                                    val colWdp = colsWdp / visibleDays.size.coerceAtLeast(1).toFloat()
                                    val selColIdx = visibleDays.indexOf(selectedTaskDateIso ?: selTask.dueDateIso).coerceAtLeast(0)
                                    val desiredX = timeAxisWidth + colWdp * (selColIdx + 0.5f) - (pillWdp / 2f)
                                    val maxX = (gridWdp - pillWdp - 4.dp).coerceAtLeast(timeAxisWidth)
                                    val barX = desiredX.coerceIn(timeAxisWidth + 2.dp, maxX)
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        shadowElevation = 8.dp,
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .offset(x = barX, y = barY)
                                            .height(36.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            val selOccIso = selectedTaskDateIso ?: selTask.dueDateIso
                                            val selIsDone = calIsTaskDoneOn(selTask, selOccIso, todayIso)
                                            Text(
                                                if (selIsDone) "Undo" else "Done",
                                                color = TaktPurpleGlow,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .noRippleClickable {
                                                        val occIso = selOccIso
                                                        if (selTask.repeatRule == RepeatRule.NONE) {
                                                            onUpdateTask(selTask.copy(completed = !selTask.completed))
                                                        } else {
                                                            val nextDates = if (selIsDone) {
                                                                selTask.completedDates - occIso
                                                            } else {
                                                                (selTask.completedDates + occIso).distinct()
                                                            }
                                                            onUpdateTask(selTask.copy(completedDates = nextDates))
                                                        }
                                                        selectedTaskId = null
                                                        selectedTaskDateIso = null
                                                    }
                                                    .padding(horizontal = 6.dp, vertical = 6.dp)
                                            )
                                            Text(
                                                "Duplicate",
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontSize = 12.sp,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .noRippleClickable { onDuplicateTask(selTask); selectedTaskId = null }
                                                    .padding(horizontal = 6.dp, vertical = 6.dp)
                                            )
                                            Text(
                                                "Delete",
                                                color = Color(0xFFEF4444),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .noRippleClickable { handleDeleteRequest(selTask) }
                                                    .padding(horizontal = 6.dp, vertical = 6.dp)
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

        // --- Floating Circular Undo Button (Bottom-Left) ---
        undoDeletedTask?.let { prev ->
            SmallFloatingActionButton(
                onClick = {
                    onUpdateTask(prev)
                    undoDeletedTask = null
                },
                containerColor = TaktPurple,
                contentColor = Color.White,
                modifier = Modifier.align(Alignment.BottomStart).padding(16.dp)
            ) { Icon(Icons.Default.Undo, contentDescription = "Undo") }
        }

        // --- Floating Circular + FAB (becomes × cancel target while dragging from Arrange Tasks!) ---
        FloatingActionButton(
            onClick = {
                if (arrangeDraggingTask == null) {
                    quickAddDraft = QuickAddDraft(selectedDayIso, 9 * 60, 60)
                }
            },
            shape = CircleShape,
            containerColor = if (arrangeDraggingTask != null) {
                if (arrangeDragOverCancel) Color(0xFFEF4444) else Color(0xFF2B243D)
            } else TaktPurple,
            contentColor = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .onGloballyPositioned { coords ->
                    cancelFabRootPos = coords.positionInRoot()
                    cancelFabRootSize = coords.size
                }
        ) {
            Icon(
                if (arrangeDraggingTask != null) Icons.Default.Close else Icons.Default.Add,
                contentDescription = if (arrangeDraggingTask != null) "Cancel Drag" else "Add Task"
            )
        }

        // --- Floating Drag Ghost Badge while dragging from Arrange Tasks ---
        arrangeDraggingTask?.let { dt ->
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (arrangeDragRootPos.x - 80f).roundToInt(),
                            (arrangeDragRootPos.y - 40f).roundToInt()
                        )
                    }
                    .shadow(8.dp, RoundedCornerShape(8.dp))
                    .clip(RoundedCornerShape(8.dp))
                    .background(calPriorityColor(dt.priority))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    "${dt.title} • ${formatCompactTime(arrangeDragPreviewMin, is24h)}",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }

        // --- Compact Bottom Quick-Add Bar (TickTick-style, auto-focus, imePadding, List & Priority) ---
        quickAddDraft?.let { draft ->
            val focusRequester = remember(draft) { FocusRequester() }
            val keyboardController = LocalSoftwareKeyboardController.current
            var qaTitle by remember(draft) { mutableStateOf("") }
            var qaDesc by remember(draft) { mutableStateOf("") }
            var qaPriority by remember(draft) { mutableStateOf(TaskPriority.NONE) }
            var qaList by remember(draft) { mutableStateOf("Inbox") }
            var showPriMenu by remember { mutableStateOf(false) }
            var showListMenu by remember { mutableStateOf(false) }

            LaunchedEffect(draft) {
                delay(80)
                runCatching { focusRequester.requestFocus() }
                keyboardController?.show()
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f))
                    .noRippleClickable {
                        keyboardController?.hide()
                        quickAddDraft = null
                    }
            )
            Surface(
                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 10.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .imePadding()
                    .pointerInput(Unit) { }
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                        if (qaTitle.isEmpty()) {
                            Text(
                                if (isAr) "ماذا تريد أن تفعل؟" else "What would you like to do?",
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                fontSize = 16.sp
                            )
                        }
                        BasicTextField(
                            value = qaTitle,
                            onValueChange = { qaTitle = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            cursorBrush = SolidColor(TaktPurpleGlow),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                        )
                    }
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                        if (qaDesc.isEmpty()) {
                            Text(
                                if (isAr) "وصف (اختياري)" else "Description",
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                fontSize = 13.sp
                            )
                        }
                        BasicTextField(
                            value = qaDesc,
                            onValueChange = { qaDesc = it },
                            maxLines = 2,
                            textStyle = TextStyle(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp
                            ),
                            cursorBrush = SolidColor(TaktPurpleGlow),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = TaktPurple.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable {
                                val t = TaskItem(
                                    title = qaTitle.trim(),
                                    description = qaDesc.trim(),
                                    listName = qaList,
                                    priority = qaPriority,
                                    dueDateIso = draft.dateIso,
                                    isAllDay = false,
                                    startMinutes = draft.startMin,
                                    durationMinutes = draft.durationMin,
                                    reminder = ReminderOption.ON_TIME
                                )
                                keyboardController?.hide()
                                quickAddDraft = null
                                onEditTask(t)
                            }
                        ) {
                            Text(
                                "${TaktDates.shortDayName(draft.dateIso)} ${TaktDates.dayNumber(draft.dateIso)}, ${formatCompactTime(draft.startMin, is24h)} - ${formatCompactTime(draft.startMin + draft.durationMin, is24h)}",
                                color = TaktPurpleGlow,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                        Box {
                            IconButton(onClick = { showPriMenu = true }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.Flag, contentDescription = "Priority", tint = if (qaPriority == TaskPriority.NONE) MaterialTheme.colorScheme.onSurfaceVariant else calPriorityColor(qaPriority), modifier = Modifier.size(18.dp))
                            }
                            DropdownMenu(expanded = showPriMenu, onDismissRequest = { showPriMenu = false }) {
                                listOf(TaskPriority.HIGH to "High", TaskPriority.MEDIUM to "Medium", TaskPriority.LOW to "Low", TaskPriority.NONE to "None").forEach { (p, lbl) ->
                                    DropdownMenuItem(text = { Text(lbl) }, onClick = { qaPriority = p; showPriMenu = false })
                                }
                            }
                        }
                        Box {
                            IconButton(onClick = { showListMenu = true }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.Inbox, contentDescription = "List", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            }
                            DropdownMenu(expanded = showListMenu, onDismissRequest = { showListMenu = false }) {
                                allLists.forEach { ln ->
                                    DropdownMenuItem(text = { Text(ln) }, onClick = { qaList = ln; showListMenu = false })
                                }
                            }
                        }
                        IconButton(
                            onClick = {
                                keyboardController?.hide()
                                if (onCreateTaskWithRange != null) onCreateTaskWithRange(draft.dateIso, draft.startMin, draft.durationMin)
                                else onCreateTaskAt(draft.dateIso, draft.startMin)
                                quickAddDraft = null
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.OpenInFull, contentDescription = "Full Editor", modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.weight(1f))
                        FloatingActionButton(
                            onClick = {
                                val title = qaTitle.trim()
                                if (title.isNotEmpty()) {
                                    onUpdateTask(
                                        TaskItem(
                                            title = title,
                                            description = qaDesc.trim(),
                                            listName = qaList,
                                            priority = qaPriority,
                                            dueDateIso = draft.dateIso,
                                            isAllDay = false,
                                            startMinutes = draft.startMin,
                                            durationMinutes = draft.durationMin,
                                            reminder = ReminderOption.ON_TIME
                                        )
                                    )
                                }
                                keyboardController?.hide()
                                quickAddDraft = null
                            },
                            shape = CircleShape,
                            containerColor = if (qaTitle.isNotBlank()) TaktPurple else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (qaTitle.isNotBlank()) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(Icons.Default.Send, contentDescription = "Save", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // --- Arrange Tasks Right-Side Drawer Panel (Unscheduled Only + Direct Drag-and-Drop!) ---
        if (showArrangeDrawer) {
            val isDraggingOut = arrangeDraggingTask != null
            if (!isDraggingOut) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.4f))
                        .noRippleClickable { showArrangeDrawer = false }
                )
            }
            Surface(
                tonalElevation = 10.dp,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(290.dp)
                    .alpha(if (isDraggingOut) 0f else 1f)
            ) {
                Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (isAr) "ترتيب المهام" else "Arrange Tasks", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
                        IconButton(onClick = { showArrangeDrawer = false }) { Icon(Icons.Default.Close, null) }
                    }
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

                    if (unscheduledTasks.isEmpty()) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(
                                if (isAr) "كل المهام مجدولة 🎉" else "All tasks are scheduled",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp
                            )
                        }
                    } else {
                        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (arrangeTab == 0) {
                                allLists.filter { selectedListFilters.isEmpty() || it in selectedListFilters }.forEach { ln ->
                                    val group = unscheduledTasks.filter { it.listName == ln }
                                    if (group.isNotEmpty()) {
                                        val ic = listMetas.firstOrNull { it.name == ln }?.icon ?: "📋"
                                        item(key = "al_$ln") {
                                            Text("$ic  $ln", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                                        }
                                        items(group, key = { "at_${it.id}" }) { t ->
                                            ArrangeDraggableTaskChip(
                                                task = t,
                                                canDragToGrid = viewMode != "MONTH" && viewMode != "LIST",
                                                onTap = {
                                                    arrangeScheduleTask = t
                                                    showArrangeDrawer = false
                                                },
                                                onDragStart = { startRoot ->
                                                    arrangeDraggingTask = t
                                                    reopenArrangeAfterDrop = true
                                                    updateArrangeDragTarget(startRoot)
                                                },
                                                onDragMove = { curRoot ->
                                                    updateArrangeDragTarget(curRoot)
                                                },
                                                onDragEnd = { finishArrangeDrag() }
                                            )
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
                                    val group = unscheduledTasks.filter { it.priority == pr }
                                    if (group.isNotEmpty()) {
                                        item(key = "ap_$hdr") {
                                            Text(hdr, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                                        }
                                        items(group, key = { "apt_${it.id}" }) { t ->
                                            ArrangeDraggableTaskChip(
                                                task = t,
                                                canDragToGrid = viewMode != "MONTH" && viewMode != "LIST",
                                                onTap = {
                                                    arrangeScheduleTask = t
                                                    showArrangeDrawer = false
                                                },
                                                onDragStart = { startRoot ->
                                                    arrangeDraggingTask = t
                                                    reopenArrangeAfterDrop = true
                                                    updateArrangeDragTarget(startRoot)
                                                },
                                                onDragMove = { curRoot ->
                                                    updateArrangeDragTarget(curRoot)
                                                },
                                                onDragEnd = { finishArrangeDrag() }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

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

    // --- Edit Recurring Task Dialog (when dragging/resizing a recurring task) ---
    pendingRecurringEdit?.let { pe ->
        AlertDialog(
            onDismissRequest = { pendingRecurringEdit = null },
            title = { Text("Edit Recurring Task") },
            text = {
                Column {
                    Text("You are changing the time of a recurring task. Please confirm the range of changes.", fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                    listOf(
                        "Only This Recurrence",
                        "All Future Recurrences",
                        "All Unfinished Recurrences"
                    ).forEach { opt ->
                        TextButton(
                            onClick = {
                                if (opt == "Only This Recurrence") {
                                    // Exclude the original occurrence date from the series
                                    val excl = (pe.task.excludedDates + pe.originDateIso).distinct()
                                    onUpdateTask(pe.task.copy(excludedDates = excl))
                                    // Create a standalone one-time override task at the new day/time
                                    val standalone = pe.task.copy(
                                        id = java.util.UUID.randomUUID().toString(),
                                        dueDateIso = pe.newDateIso,
                                        isAllDay = false,
                                        startMinutes = pe.newStartMin,
                                        durationMinutes = pe.newDurationMin,
                                        repeatRule = RepeatRule.NONE,
                                        excludedDates = emptyList(),
                                        completedDates = emptyList()
                                    )
                                    if (onAddStandaloneTask != null) onAddStandaloneTask(standalone)
                                    else onDuplicateTask(standalone)
                                } else {
                                    // Update time/duration across the series without shifting start anchor accidentally
                                    onUpdateTask(
                                        pe.task.copy(
                                            isAllDay = false,
                                            startMinutes = pe.newStartMin,
                                            durationMinutes = pe.newDurationMin
                                        )
                                    )
                                }
                                pendingRecurringEdit = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(opt, modifier = Modifier.fillMaxWidth()) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pendingRecurringEdit = null }) { Text("CANCEL") }
            }
        )
    }

    // --- Delete Recurring Task Dialog ---
    recurringDeleteTask?.let { t ->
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
                                    val occIso = selectedTaskDateIso ?: t.dueDateIso
                                    onUpdateTask(t.copy(excludedDates = (t.excludedDates + occIso).distinct()))
                                    selectedTaskId = null
                                    selectedTaskDateIso = null
                                } else {
                                    onDeleteTask(t)
                                    selectedTaskId = null
                                    selectedTaskDateIso = null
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

    // --- Quick Schedule Slot Picker (tap fallback in Arrange Tasks) ---
    arrangeScheduleTask?.let { t ->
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ListDayTaskRow(
    task: TaskItem,
    isDone: Boolean,
    is24h: Boolean,
    onToggleDone: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val priColor = calPriorityColor(task.priority)
    val contentAlpha = if (isDone) 0.5f else 1f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(if (isDone) priColor.copy(alpha = 0.65f) else Color.Transparent)
                .border(1.8.dp, if (isDone) Color.Transparent else priColor, RoundedCornerShape(5.dp))
                .clickable { onToggleDone() },
            contentAlignment = Alignment.Center
        ) {
            if (isDone) {
                Icon(Icons.Default.Check, contentDescription = "Done", tint = Color.White, modifier = Modifier.size(13.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            task.title,
            modifier = Modifier.weight(1f),
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
            textDecoration = if (isDone) TextDecoration.LineThrough else null,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            if (task.startMinutes != null) {
                Text(
                    formatCompactTime(task.startMinutes, is24h),
                    fontSize = 11.5.sp,
                    color = TaktPurpleGlow.copy(alpha = contentAlpha),
                    fontWeight = FontWeight.Medium
                )
            }
            if (task.repeatRule != RepeatRule.NONE || task.reminder != ReminderOption.NONE) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (task.repeatRule != RepeatRule.NONE) {
                        Icon(Icons.Default.Repeat, null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f), modifier = Modifier.size(11.dp))
                    }
                    if (task.reminder != ReminderOption.NONE) {
                        Icon(Icons.Default.NotificationsNone, null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f), modifier = Modifier.size(11.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ArrangeDraggableTaskChip(
    task: TaskItem,
    canDragToGrid: Boolean,
    onTap: () -> Unit,
    onDragStart: (Offset) -> Unit,
    onDragMove: (Offset) -> Unit,
    onDragEnd: () -> Unit
) {
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords -> rootOrigin = coords.positionInRoot() }
            .clip(RoundedCornerShape(6.dp))
            .background(calPriorityColor(task.priority))
            .pointerInput(task.id, canDragToGrid) {
                val touchSlop = viewConfiguration.touchSlop
                val longPressMs = viewConfiguration.longPressTimeoutMillis
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downPos = down.position
                    var movedEarly = false
                    var releasedAsTap = false
                    withTimeoutOrNull(longPressMs) {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (!change.isConsumed) releasedAsTap = true
                                break
                            }
                            if ((change.position - downPos).getDistance() > touchSlop) {
                                movedEarly = true
                                break
                            }
                        }
                    }
                    if (releasedAsTap && !movedEarly) {
                        onTap()
                    } else if (canDragToGrid && !movedEarly && !releasedAsTap) {
                        onDragStart(rootOrigin + downPos)
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            onDragMove(rootOrigin + change.position)
                            if (!change.pressed) break
                        }
                        onDragEnd()
                    }
                }
            }
            .padding(horizontal = 10.dp, vertical = 7.dp)
    ) {
        Text(task.title, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private data class CalendarLaneInfo(val lane: Int, val laneCount: Int)

private fun assignCalendarOverlapLanes(tasks: List<TaskItem>): Map<String, CalendarLaneInfo> {
    if (tasks.isEmpty()) return emptyMap()
    val sorted = tasks.sortedWith(compareBy<TaskItem> { it.startMinutes ?: 0 }.thenByDescending { it.durationMinutes })
    val result = mutableMapOf<String, CalendarLaneInfo>()
    var cluster = mutableListOf<TaskItem>()
    var clusterEnd = -1

    fun flushCluster() {
        if (cluster.isEmpty()) return
        val laneEnds = mutableListOf<Int>()
        val assigned = mutableListOf<Pair<String, Int>>()
        for (t in cluster) {
            val s = t.startMinutes ?: 0
            val e = s + t.durationMinutes.coerceIn(15, 1440)
            var foundLane = laneEnds.indexOfFirst { it <= s }
            if (foundLane == -1) {
                foundLane = laneEnds.size
                laneEnds.add(e)
            } else {
                laneEnds[foundLane] = e
            }
            assigned.add(t.id to foundLane)
        }
        val count = laneEnds.size.coerceAtLeast(1)
        for ((id, ln) in assigned) {
            result[id] = CalendarLaneInfo(ln, count)
        }
        cluster = mutableListOf()
        clusterEnd = -1
    }

    for (t in sorted) {
        val s = t.startMinutes ?: 0
        val e = s + t.durationMinutes.coerceIn(15, 1440)
        if (cluster.isEmpty() || s < clusterEnd) {
            cluster.add(t)
            if (e > clusterEnd) clusterEnd = e
        } else {
            flushCluster()
            cluster.add(t)
            clusterEnd = e
        }
    }
    flushCluster()
    return result
}
