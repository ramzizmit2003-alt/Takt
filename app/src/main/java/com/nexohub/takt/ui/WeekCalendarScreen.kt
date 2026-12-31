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

internal fun calPriorityColor(p: TaskPriority): Color = when (p) {
    TaskPriority.HIGH -> Color(0xFFEF4444)
    TaskPriority.MEDIUM -> Color(0xFFF59E0B)
    TaskPriority.LOW -> Color(0xFF3B82F6)
    TaskPriority.NONE -> TaktPurple
}

internal fun calDesaturated(base: Color, factor: Float = 0.72f, alpha: Float = 0.55f): Color {
    val gray = 0.299f * base.red + 0.587f * base.green + 0.114f * base.blue
    val r = base.red + (gray - base.red) * factor
    val g = base.green + (gray - base.green) * factor
    val b = base.blue + (gray - base.blue) * factor
    return Color(red = r.coerceIn(0f, 1f), green = g.coerceIn(0f, 1f), blue = b.coerceIn(0f, 1f), alpha = alpha.coerceIn(0f, 1f))
}

internal fun calIsTaskDoneOn(t: TaskItem, iso: String, todayIso: String): Boolean =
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

internal data class QuickAddDraft(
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
    onToggleTaskDetached: ((TaskItem, String) -> Unit)? = null,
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

    val gs = remember { CalendarGridState(todayIso) }
    var weekOffset by gs.weekOffset
    var monthOffset by remember { mutableIntStateOf(0) }
    var selectedDayIso by gs.selectedDayIso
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
    var selectedTaskId by gs.selectedTaskId
    var selectedTaskDateIso by gs.selectedTaskDateIso

    // Live drag / resize state for existing tasks
    var activeEditTaskId by gs.activeEditTaskId
    var activeEditOriginIso by gs.activeEditOriginIso
    var activeEditHostCol by gs.activeEditHostCol
    var editDraftDateIso by gs.editDraftDateIso
    var editDraftStartMin by gs.editDraftStartMin
    var editDraftDurationMin by gs.editDraftDurationMin
    var pendingRecurringEdit by remember { mutableStateOf<PendingTimeEdit?>(null) }

    // Long-press & drag on empty grid slot state
    var dragCreateDayIso by gs.dragCreateDayIso
    var dragCreateStartMin by gs.dragCreateStartMin
    var dragCreateEndMin by gs.dragCreateEndMin

    // Compact Quick-Add bottom bar after dragging empty slot
    var quickAddDraft by gs.quickAddDraft

    // Drag-and-drop directly from Arrange Tasks drawer
    var arrangeDraggingTask by remember { mutableStateOf<TaskItem?>(null) }
    var arrangeDragRootPos by remember { mutableStateOf(Offset.Zero) }
    var arrangeDragPreviewIso by remember { mutableStateOf<String?>(null) }
    var arrangeDragPreviewMin by remember { mutableIntStateOf(9 * 60) }
    var arrangeDragOverCancel by remember { mutableStateOf(false) }
    var reopenArrangeAfterDrop by remember { mutableStateOf(false) }

    // Grid & Cancel FAB geometry in root coords for Arrange drag-and-drop
    var gridRootPos by gs.gridRootPos
    var gridRootSize by gs.gridRootSize
    var cancelFabRootPos by remember { mutableStateOf(Offset.Zero) }
    var cancelFabRootSize by remember { mutableStateOf(IntSize.Zero) }

    // Dialogs & Undo
    var arrangeScheduleTask by remember { mutableStateOf<TaskItem?>(null) }
    var recurringDeleteTask by remember { mutableStateOf<TaskItem?>(null) }
    var undoDeletedTask by remember { mutableStateOf<TaskItem?>(null) }

    var hourHeightDp by gs.hourHeightDp
    var collapseEarlyMorning by gs.collapseEarlyMorning
    var collapseLateNight by gs.collapseLateNight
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
            CalendarTopBarSection(
                headerLabel = headerLabel,
                isAr = isAr,
                isAwayFromToday = isAwayFromToday,
                showArrangeDrawer = showArrangeDrawer,
                showViewStrip = showViewStrip,
                showMoreMenu = showMoreMenu,
                showCompletedInCal = showCompletedInCal,
                viewMode = viewMode,
                filteredTasks = filteredTasks,
                visibleDays = visibleDays,
                onJumpToToday = jumpToToday,
                onOpenArrange = { showArrangeDrawer = true },
                onToggleViewStrip = { showViewStrip = !showViewStrip },
                onToggleMoreMenu = { showMoreMenu = it },
                onOpenFilterLists = { showMoreMenu = false; showFilterListsDialog = true },
                onToggleCompletedInCal = { showCompletedInCal = !showCompletedInCal; showMoreMenu = false },
                onSelectViewMode = { key ->
                    viewMode = key
                    showViewStrip = false
                    selectedTaskId = null
                }
            )

            if (viewMode == "MONTH") {
                CalendarMonthView(
                    modifier = Modifier.weight(1f).fillMaxWidth().then(swipeModifier),
                    monthOffset = monthOffset,
                    todayIso = todayIso,
                    filteredTasks = filteredTasks,
                    onDayClick = { iso -> selectedDayIso = iso; quickAddDraft = QuickAddDraft(iso, 9 * 60, 60) },
                    onEditTask = onEditTask
                )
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
                        CalendarListView(
                            modifier = Modifier.weight(1f).fillMaxWidth().then(swipeModifier),
                            tasks = tasks,
                            selectedDayIso = selectedDayIso,
                            todayIso = todayIso,
                            isAr = isAr,
                            is24h = is24h,
                            selectedListFilters = selectedListFilters,
                            showCompletedInCal = showCompletedInCal,
                            completedListExpanded = completedListExpanded,
                            onToggleCompletedExpanded = { completedListExpanded = !completedListExpanded },
                            onToggleDone = { t ->
                                if (onToggleTaskDetached != null) onToggleTaskDetached(t, selectedDayIso)
                                else onUpdateTask(TaktDates.toggleTaskCompletion(t, selectedDayIso))
                            },
                            onEditTask = onEditTask,
                            onLongClickTask = handleDeleteRequest
                        )
                    } else {
                        // --- ALL-DAY TASKS STRIP ---
                        CalendarAllDayStrip(
                            visibleDays = visibleDays,
                            filteredTasks = filteredTasks,
                            todayIso = todayIso,
                            timeAxisWidth = timeAxisWidth,
                            onEditTask = onEditTask,
                            onStartDrag = { task, rootPos ->
                                arrangeDraggingTask = task
                                reopenArrangeAfterDrop = false
                                updateArrangeDragTarget(rootPos)
                            },
                            onDragMove = { rootPos -> updateArrangeDragTarget(rootPos) },
                            onDragEnd = { finishArrangeDrag() },
                            onDragCancel = {
                                arrangeDraggingTask = null
                                arrangeDragPreviewIso = null
                                arrangeDragOverCancel = false
                            }
                        )

                        CalendarTimelineGrid(
                            gs = gs,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            isAr = isAr,
                            is24h = is24h,
                            todayIso = todayIso,
                            settings = settings,
                            viewMode = viewMode,
                            visibleDays = visibleDays,
                            filteredTasks = filteredTasks,
                            arrangeDraggingTask = arrangeDraggingTask,
                            arrangeDragPreviewIso = arrangeDragPreviewIso,
                            arrangeDragPreviewMin = arrangeDragPreviewMin,
                            timeAxisWidth = timeAxisWidth,
                            timeAxisWidthPx = timeAxisWidthPx,
                            hourHeightPx = hourHeightPx,
                            hourSpanFloats = hourSpanFloats,
                            hourTopFloats = hourTopFloats,
                            totalGridHeight = totalGridHeight,
                            minuteToYDp = minuteToYDp,
                            minuteToYPx = minuteToYPx,
                            yPxToMinute = yPxToMinute,
                            nowMinutes = nowMinutes,
                            axisHighlightTimes = axisHighlightTimes,
                            swipeModifier = swipeModifier,
                            onEditTask = onEditTask,
                            onUpdateTask = onUpdateTask,
                            onToggleTaskDetached = onToggleTaskDetached,
                            onDuplicateTask = onDuplicateTask,
                            handleDeleteRequest = handleDeleteRequest,
                            commitTimeEdit = commitTimeEdit
                        )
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
            CalendarQuickAddOverlay(
                modifier = Modifier.align(Alignment.BottomCenter),
                draft = draft,
                isAr = isAr,
                is24h = is24h,
                allLists = allLists,
                onDismiss = { quickAddDraft = null },
                onSave = { task ->
                    onUpdateTask(task)
                    quickAddDraft = null
                },
                onOpenFullEditor = { task ->
                    quickAddDraft = null
                    onEditTask(task)
                },
                onOpenFullEditorRange = { dateIso, startMin, durMin ->
                    if (onCreateTaskWithRange != null) onCreateTaskWithRange(dateIso, startMin, durMin)
                    else onCreateTaskAt(dateIso, startMin)
                    quickAddDraft = null
                }
            )
        }

        // --- Arrange Tasks Right-Side Drawer Panel (Unscheduled Only + Direct Drag-and-Drop!) ---
        if (showArrangeDrawer) {
            CalendarArrangeDrawer(
                modifier = Modifier.align(Alignment.CenterEnd),
                isAr = isAr,
                isDraggingOut = arrangeDraggingTask != null,
                arrangeTab = arrangeTab,
                onChangeTab = { arrangeTab = it },
                unscheduledTasks = unscheduledTasks,
                allLists = allLists,
                listMetas = listMetas,
                selectedListFilters = selectedListFilters,
                canDragToGrid = viewMode != "MONTH" && viewMode != "LIST",
                onTapTask = { t ->
                    arrangeScheduleTask = t
                    showArrangeDrawer = false
                },
                onDragStart = { t, startRoot ->
                    arrangeDraggingTask = t
                    reopenArrangeAfterDrop = true
                    updateArrangeDragTarget(startRoot)
                },
                onDragMove = { curRoot -> updateArrangeDragTarget(curRoot) },
                onDragEnd = { finishArrangeDrag() },
                onOpenFilterLists = { showFilterListsDialog = true },
                onDismiss = { showArrangeDrawer = false }
            )
        }
    }

    // --- Edit Recurring Task Dialog (when dragging/resizing a recurring task) ---
    CalendarDialogs(
        pendingRecurringEdit = pendingRecurringEdit,
        onDismissPendingEdit = { pendingRecurringEdit = null },
        onEditThisOnly = { pe ->
            val excl = (pe.task.excludedDates + pe.originDateIso).distinct()
            onUpdateTask(pe.task.copy(excludedDates = excl))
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
            pendingRecurringEdit = null
        },
        onEditAll = { pe ->
            onUpdateTask(
                pe.task.copy(
                    isAllDay = false,
                    startMinutes = pe.newStartMin,
                    durationMinutes = pe.newDurationMin
                )
            )
            pendingRecurringEdit = null
        },
        recurringDeleteTask = recurringDeleteTask,
        selectedTaskDateIso = selectedTaskDateIso,
        onDismissRecurringDelete = { recurringDeleteTask = null },
        onDeleteThisOnly = { t, occIso ->
            onUpdateTask(t.copy(excludedDates = (t.excludedDates + occIso).distinct()))
            selectedTaskId = null
            selectedTaskDateIso = null
            recurringDeleteTask = null
        },
        onDeleteAll = { t ->
            onDeleteTask(t)
            selectedTaskId = null
            selectedTaskDateIso = null
            recurringDeleteTask = null
        },
        showFilterListsDialog = showFilterListsDialog,
        allLists = allLists,
        listMetas = listMetas,
        selectedListFilters = selectedListFilters,
        onApplyListFilters = { selectedListFilters = it; showFilterListsDialog = false },
        onDismissFilterLists = { showFilterListsDialog = false },
        arrangeScheduleTask = arrangeScheduleTask,
        selectedDayIso = selectedDayIso,
        weekDays = weekDays,
        is24h = is24h,
        onDismissArrangeSchedule = { arrangeScheduleTask = null },
        onScheduleTask = { updated ->
            onUpdateTask(updated)
            arrangeScheduleTask = null
        }
    )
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

internal data class CalendarLaneInfo(val lane: Int, val laneCount: Int)

internal fun assignCalendarOverlapLanes(tasks: List<TaskItem>): Map<String, CalendarLaneInfo> {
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


@Composable
private fun CalendarMonthView(
    modifier: Modifier,
    monthOffset: Int,
    todayIso: String,
    filteredTasks: List<TaskItem>,
    onDayClick: (String) -> Unit,
    onEditTask: (TaskItem) -> Unit
) {
    val mCal = remember(monthOffset) {
        TaktDates.todayCalendar().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, monthOffset)
        }
    }
    val daysInMonth = mCal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val firstDow = (mCal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY + 7) % 7
    Column(modifier = modifier) {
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
                                    .clickable { onDayClick(iso) }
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
}

@Composable
private fun CalendarListView(
    modifier: Modifier,
    tasks: List<TaskItem>,
    selectedDayIso: String,
    todayIso: String,
    isAr: Boolean,
    is24h: Boolean,
    selectedListFilters: Set<String>,
    showCompletedInCal: Boolean,
    completedListExpanded: Boolean,
    onToggleCompletedExpanded: () -> Unit,
    onToggleDone: (TaskItem) -> Unit,
    onEditTask: (TaskItem) -> Unit,
    onLongClickTask: (TaskItem) -> Unit
) {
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

    Box(modifier = modifier) {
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
                                    onToggleDone = { onToggleDone(t) },
                                    onClick = { onEditTask(t) },
                                    onLongClick = { onLongClickTask(t) }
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
                                    .clickable { onToggleCompletedExpanded() }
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
                                        onToggleDone = { onToggleDone(t) },
                                        onClick = { onEditTask(t) },
                                        onLongClick = { onLongClickTask(t) }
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
}

@Composable
private fun CalendarQuickAddOverlay(
    modifier: Modifier,
    draft: QuickAddDraft,
    isAr: Boolean,
    is24h: Boolean,
    allLists: List<String>,
    onDismiss: () -> Unit,
    onSave: (TaskItem) -> Unit,
    onOpenFullEditor: (TaskItem) -> Unit,
    onOpenFullEditorRange: (String, Int, Int) -> Unit
) {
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
                onDismiss()
            }
    )
    Surface(
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 10.dp,
        modifier = modifier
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
                        onOpenFullEditor(t)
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
                        onOpenFullEditorRange(draft.dateIso, draft.startMin, draft.durationMin)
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
                            onSave(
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
                        } else {
                            onDismiss()
                        }
                        keyboardController?.hide()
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

@Composable
private fun CalendarArrangeDrawer(
    modifier: Modifier,
    isAr: Boolean,
    isDraggingOut: Boolean,
    arrangeTab: Int,
    onChangeTab: (Int) -> Unit,
    unscheduledTasks: List<TaskItem>,
    allLists: List<String>,
    listMetas: List<ListMeta>,
    selectedListFilters: Set<String>,
    canDragToGrid: Boolean,
    onTapTask: (TaskItem) -> Unit,
    onDragStart: (TaskItem, Offset) -> Unit,
    onDragMove: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onOpenFilterLists: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!isDraggingOut) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.4f))
                .noRippleClickable { onDismiss() }
        )
    }
    Surface(
        tonalElevation = 10.dp,
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
            .fillMaxHeight()
            .width(290.dp)
            .alpha(if (isDraggingOut) 0f else 1f)
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (isAr) "ترتيب المهام" else "Arrange Tasks", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, null) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                listOf("List", "Priority").forEachIndexed { idx, lbl ->
                    val sel = arrangeTab == idx
                    Column(modifier = Modifier.clickable { onChangeTab(idx) }) {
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
                                        canDragToGrid = canDragToGrid,
                                        onTap = { onTapTask(t) },
                                        onDragStart = { startRoot -> onDragStart(t, startRoot) },
                                        onDragMove = onDragMove,
                                        onDragEnd = onDragEnd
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
                                        canDragToGrid = canDragToGrid,
                                        onTap = { onTapTask(t) },
                                        onDragStart = { startRoot -> onDragStart(t, startRoot) },
                                        onDragMove = onDragMove,
                                        onDragEnd = onDragEnd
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
                    .clickable { onOpenFilterLists() }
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


@Composable
private fun CalendarDialogs(
    pendingRecurringEdit: PendingTimeEdit?,
    onDismissPendingEdit: () -> Unit,
    onEditThisOnly: (PendingTimeEdit) -> Unit,
    onEditAll: (PendingTimeEdit) -> Unit,
    recurringDeleteTask: TaskItem?,
    selectedTaskDateIso: String?,
    onDismissRecurringDelete: () -> Unit,
    onDeleteThisOnly: (TaskItem, String) -> Unit,
    onDeleteAll: (TaskItem) -> Unit,
    showFilterListsDialog: Boolean,
    allLists: List<String>,
    listMetas: List<ListMeta>,
    selectedListFilters: Set<String>,
    onApplyListFilters: (Set<String>) -> Unit,
    onDismissFilterLists: () -> Unit,
    arrangeScheduleTask: TaskItem?,
    selectedDayIso: String,
    weekDays: List<String>,
    is24h: Boolean,
    onDismissArrangeSchedule: () -> Unit,
    onScheduleTask: (TaskItem) -> Unit
) {
    pendingRecurringEdit?.let { pe ->
        AlertDialog(
            onDismissRequest = onDismissPendingEdit,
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
                                if (opt == "Only This Recurrence") onEditThisOnly(pe)
                                else onEditAll(pe)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(opt, modifier = Modifier.fillMaxWidth()) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissPendingEdit) { Text("CANCEL") }
            }
        )
    }

    recurringDeleteTask?.let { t ->
        AlertDialog(
            onDismissRequest = onDismissRecurringDelete,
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
                                if (opt == "Only This Recurrence") onDeleteThisOnly(t, selectedTaskDateIso ?: t.dueDateIso)
                                else onDeleteAll(t)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(opt, modifier = Modifier.fillMaxWidth()) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissRecurringDelete) { Text("CANCEL") }
            }
        )
    }

    if (showFilterListsDialog) {
        var draft by remember { mutableStateOf(selectedListFilters) }
        AlertDialog(
            onDismissRequest = onDismissFilterLists,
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
                TextButton(onClick = { onApplyListFilters(draft) }) {
                    Text("OK", color = TaktPurpleGlow, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissFilterLists) { Text("CANCEL") }
            }
        )
    }

    arrangeScheduleTask?.let { t ->
        var pickedDay by remember(t.id) { mutableStateOf(selectedDayIso) }
        var pickedHour by remember(t.id) { mutableIntStateOf(((t.startMinutes ?: (9 * 60)) / 60).coerceIn(0, 23)) }
        AlertDialog(
            onDismissRequest = onDismissArrangeSchedule,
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
                    onScheduleTask(t.copy(dueDateIso = pickedDay, isAllDay = false, startMinutes = pickedHour * 60))
                }) { Text("SCHEDULE", color = TaktPurpleGlow, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = onDismissArrangeSchedule) { Text("CANCEL") }
            }
        )
    }
}


@Composable
private fun CalendarAllDayStrip(
    visibleDays: List<String>,
    filteredTasks: List<TaskItem>,
    todayIso: String,
    timeAxisWidth: androidx.compose.ui.unit.Dp,
    onEditTask: (TaskItem) -> Unit,
    onStartDrag: (TaskItem, Offset) -> Unit,
    onDragMove: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit
) {
    val allDayAny = visibleDays.any { iso -> filteredTasks.any { TaktDates.taskOccursOnDate(it, iso) && (it.isAllDay || it.startMinutes == null) } }
    if (!allDayAny) return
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
                    key(t.id) {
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
                                                onStartDrag(latestAllDayT, pillRootOrigin + downPos)
                                                while (true) {
                                                    val event = awaitPointerEvent()
                                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                    change.consume()
                                                    onDragMove(pillRootOrigin + change.position)
                                                    if (!change.pressed) break
                                                }
                                                completedDrag = true
                                                onDragEnd()
                                            } finally {
                                                if (!completedDrag) {
                                                    onDragCancel()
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
                }
                if (ad.size > 3) {
                    Text("+${ad.size - 3}", fontSize = 8.sp, color = TaktPurpleGlow)
                }
            }
        }
    }
}


@Composable
private fun CalendarTopBarSection(
    headerLabel: String,
    isAr: Boolean,
    isAwayFromToday: Boolean,
    showArrangeDrawer: Boolean,
    showViewStrip: Boolean,
    showMoreMenu: Boolean,
    showCompletedInCal: Boolean,
    viewMode: String,
    filteredTasks: List<TaskItem>,
    visibleDays: List<String>,
    onJumpToToday: () -> Unit,
    onOpenArrange: () -> Unit,
    onToggleViewStrip: () -> Unit,
    onToggleMoreMenu: (Boolean) -> Unit,
    onOpenFilterLists: () -> Unit,
    onToggleCompletedInCal: () -> Unit,
    onSelectViewMode: (String) -> Unit
) {
    val ctx = LocalContext.current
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
                        .clickable { onJumpToToday() }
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
                IconButton(onClick = { onOpenArrange() }) {
                    Icon(
                        Icons.Default.FormatListBulleted,
                        contentDescription = "Arrange Tasks",
                        tint = if (showArrangeDrawer) TaktPurpleGlow else MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(onClick = { onToggleViewStrip() }) {
                    Icon(
                        Icons.Default.DateRange,
                        contentDescription = "View Mode",
                        tint = if (showViewStrip) TaktPurpleGlow else MaterialTheme.colorScheme.onSurface
                    )
                }
                Box {
                    IconButton(onClick = { onToggleMoreMenu(true) }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "More")
                    }
                    DropdownMenu(expanded = showMoreMenu, onDismissRequest = { onToggleMoreMenu(false) }) {
                        DropdownMenuItem(
                            text = { Text(if (isAr) "نطاق العرض" else "Filter View Range") },
                            onClick = { onOpenFilterLists() }
                        )
                        DropdownMenuItem(
                            text = { Text(if (showCompletedInCal) (if (isAr) "إخفاء المكتملة" else "Hide Completed") else (if (isAr) "إظهار المكتملة" else "Show Completed")) },
                            onClick = { onToggleCompletedInCal() }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isAr) "ترتيب المهام" else "Arrange Tasks") },
                            onClick = { onOpenArrange(); onToggleMoreMenu(false) }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isAr) "مشاركة الجدول" else "Share") },
                            onClick = {
                                onToggleMoreMenu(false)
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
                                        onSelectViewMode(key)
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


}
