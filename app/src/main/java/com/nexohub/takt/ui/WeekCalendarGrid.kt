package com.nexohub.takt.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexohub.takt.data.*
import com.nexohub.takt.ui.theme.TaktPurple
import com.nexohub.takt.ui.theme.TaktPurpleGlow
import kotlin.math.abs
import kotlin.math.roundToInt

internal class CalendarGridState(todayIso: String) {
    val weekOffset = mutableIntStateOf(0)
    val selectedDayIso = mutableStateOf(todayIso)
    val selectedTaskId = mutableStateOf<String?>(null)
    val selectedTaskDateIso = mutableStateOf<String?>(null)
    val activeEditTaskId = mutableStateOf<String?>(null)
    val activeEditOriginIso = mutableStateOf<String?>(null)
    val activeEditHostCol = mutableIntStateOf(-1)
    val editDraftDateIso = mutableStateOf("")
    val editDraftStartMin = mutableIntStateOf(0)
    val editDraftDurationMin = mutableIntStateOf(60)
    val dragCreateDayIso = mutableStateOf<String?>(null)
    val dragCreateStartMin = mutableIntStateOf(0)
    val dragCreateEndMin = mutableIntStateOf(0)
    val quickAddDraft = mutableStateOf<QuickAddDraft?>(null)
    val gridRootPos = mutableStateOf(Offset.Zero)
    val gridRootSize = mutableStateOf(IntSize.Zero)
    val hourHeightDp = mutableFloatStateOf(56f)
    val collapseEarlyMorning = mutableStateOf(false)
    val collapseLateNight = mutableStateOf(false)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CalendarTimelineGrid(
    gs: CalendarGridState,
    modifier: Modifier,
    isAr: Boolean,
    is24h: Boolean,
    todayIso: String,
    settings: TaktSettings,
    viewMode: String,
    visibleDays: List<String>,
    filteredTasks: List<TaskItem>,
    arrangeDraggingTask: TaskItem?,
    arrangeDragPreviewIso: String?,
    arrangeDragPreviewMin: Int,
    timeAxisWidth: Dp,
    timeAxisWidthPx: Float,
    hourHeightPx: Float,
    hourSpanFloats: FloatArray,
    hourTopFloats: FloatArray,
    totalGridHeight: Dp,
    minuteToYDp: (Int) -> Dp,
    minuteToYPx: (Int) -> Float,
    yPxToMinute: (Float) -> Int,
    nowMinutes: Int,
    axisHighlightTimes: List<Int>,
    swipeModifier: Modifier,
    onEditTask: (TaskItem) -> Unit,
    onUpdateTask: (TaskItem) -> Unit,
    onToggleTaskDetached: ((TaskItem, String) -> Unit)?,
    onDuplicateTask: (TaskItem) -> Unit,
    handleDeleteRequest: (TaskItem) -> Unit,
    commitTimeEdit: (TaskItem, String, Int, Int) -> Unit
) {
    val density = LocalDensity.current
    var weekOffset by gs.weekOffset
    var selectedDayIso by gs.selectedDayIso
    var selectedTaskId by gs.selectedTaskId
    var selectedTaskDateIso by gs.selectedTaskDateIso
    var activeEditTaskId by gs.activeEditTaskId
    var activeEditOriginIso by gs.activeEditOriginIso
    var activeEditHostCol by gs.activeEditHostCol
    var editDraftDateIso by gs.editDraftDateIso
    var editDraftStartMin by gs.editDraftStartMin
    var editDraftDurationMin by gs.editDraftDurationMin
    var dragCreateDayIso by gs.dragCreateDayIso
    var dragCreateStartMin by gs.dragCreateStartMin
    var dragCreateEndMin by gs.dragCreateEndMin
    var quickAddDraft by gs.quickAddDraft
    var gridRootPos by gs.gridRootPos
    var gridRootSize by gs.gridRootSize
    var hourHeightDp by gs.hourHeightDp
    var collapseEarlyMorning by gs.collapseEarlyMorning
    var collapseLateNight by gs.collapseLateNight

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
                            modifier = modifier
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
                                CalendarHourRows(
                                    gs = gs,
                                    visibleDays = visibleDays,
                                    todayIso = todayIso,
                                    is24h = is24h,
                                    timeAxisWidth = timeAxisWidth,
                                    hourSpanFloats = hourSpanFloats,
                                    hourTopFloats = hourTopFloats
                                )
                                CalendarAxisHighlightLabels(
                                    axisHighlightTimes = axisHighlightTimes,
                                    is24h = is24h,
                                    timeAxisWidth = timeAxisWidth,
                                    minuteToYDp = minuteToYDp
                                )
                                CalendarEmptySlotOverlay(
                                    gs = gs,
                                    isAr = isAr,
                                    is24h = is24h,
                                    visibleDays = visibleDays,
                                    arrangeDraggingTask = arrangeDraggingTask,
                                    arrangeDragPreviewIso = arrangeDragPreviewIso,
                                    arrangeDragPreviewMin = arrangeDragPreviewMin,
                                    timeAxisWidth = timeAxisWidth,
                                    hourHeightPx = hourHeightPx,
                                    totalGridHeight = totalGridHeight,
                                    minuteToYDp = minuteToYDp,
                                    yPxToMinute = yPxToMinute
                                )
                                CalendarTimedTasksOverlay(
                                    gs = gs,
                                    is24h = is24h,
                                    todayIso = todayIso,
                                    settings = settings,
                                    viewMode = viewMode,
                                    visibleDays = visibleDays,
                                    filteredTasks = filteredTasks,
                                    timeAxisWidth = timeAxisWidth,
                                    timeAxisWidthPx = timeAxisWidthPx,
                                    totalGridHeight = totalGridHeight,
                                    minuteToYDp = minuteToYDp,
                                    minuteToYPx = minuteToYPx,
                                    yPxToMinute = yPxToMinute,
                                    onEditTask = onEditTask,
                                    commitTimeEdit = commitTimeEdit
                                )
                                CalendarNowLine(
                                    gs = gs,
                                    visibleDays = visibleDays,
                                    todayIso = todayIso,
                                    nowMinutes = nowMinutes,
                                    timeAxisWidth = timeAxisWidth,
                                    minuteToYDp = minuteToYDp
                                )
                                BoxScopeSelectedTaskBar(
                                    scope = this,
                                    gs = gs,
                                    todayIso = todayIso,
                                    visibleDays = visibleDays,
                                    filteredTasks = filteredTasks,
                                    timeAxisWidth = timeAxisWidth,
                                    minuteToYDp = minuteToYDp,
                                    onToggleTaskDetached = onToggleTaskDetached,
                                    onUpdateTask = onUpdateTask,
                                    onDuplicateTask = onDuplicateTask,
                                    handleDeleteRequest = handleDeleteRequest
                                )
                            }
                        }
}

@Composable
private fun CalendarHourRows(
    gs: CalendarGridState,
    visibleDays: List<String>,
    todayIso: String,
    is24h: Boolean,
    timeAxisWidth: Dp,
    hourSpanFloats: FloatArray,
    hourTopFloats: FloatArray
) {
    var collapseEarlyMorning by gs.collapseEarlyMorning
    var collapseLateNight by gs.collapseLateNight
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


}

@Composable
private fun CalendarAxisHighlightLabels(
    axisHighlightTimes: List<Int>,
    is24h: Boolean,
    timeAxisWidth: Dp,
    minuteToYDp: (Int) -> Dp
) {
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


}

@Composable
private fun CalendarEmptySlotOverlay(
    gs: CalendarGridState,
    isAr: Boolean,
    is24h: Boolean,
    visibleDays: List<String>,
    arrangeDraggingTask: TaskItem?,
    arrangeDragPreviewIso: String?,
    arrangeDragPreviewMin: Int,
    timeAxisWidth: Dp,
    hourHeightPx: Float,
    totalGridHeight: Dp,
    minuteToYDp: (Int) -> Dp,
    yPxToMinute: (Float) -> Int
) {
    var selectedTaskId by gs.selectedTaskId
    var dragCreateDayIso by gs.dragCreateDayIso
    var dragCreateStartMin by gs.dragCreateStartMin
    var dragCreateEndMin by gs.dragCreateEndMin
    var quickAddDraft by gs.quickAddDraft
    val collapseEarlyMorning by gs.collapseEarlyMorning
    val collapseLateNight by gs.collapseLateNight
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


}

@Composable
private fun CalendarTimedTasksOverlay(
    gs: CalendarGridState,
    is24h: Boolean,
    todayIso: String,
    settings: TaktSettings,
    viewMode: String,
    visibleDays: List<String>,
    filteredTasks: List<TaskItem>,
    timeAxisWidth: Dp,
    timeAxisWidthPx: Float,
    totalGridHeight: Dp,
    minuteToYDp: (Int) -> Dp,
    minuteToYPx: (Int) -> Float,
    yPxToMinute: (Float) -> Int,
    onEditTask: (TaskItem) -> Unit,
    commitTimeEdit: (TaskItem, String, Int, Int) -> Unit
) {
    var weekOffset by gs.weekOffset
    var selectedDayIso by gs.selectedDayIso
    var selectedTaskId by gs.selectedTaskId
    var selectedTaskDateIso by gs.selectedTaskDateIso
    var activeEditTaskId by gs.activeEditTaskId
    var activeEditOriginIso by gs.activeEditOriginIso
    var activeEditHostCol by gs.activeEditHostCol
    var editDraftDateIso by gs.editDraftDateIso
    var editDraftStartMin by gs.editDraftStartMin
    var editDraftDurationMin by gs.editDraftDurationMin
    val gridRootSize by gs.gridRootSize
    val hourHeightDp by gs.hourHeightDp
    val collapseEarlyMorning by gs.collapseEarlyMorning
    val collapseLateNight by gs.collapseLateNight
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


}

@Composable
private fun CalendarNowLine(
    gs: CalendarGridState,
    visibleDays: List<String>,
    todayIso: String,
    nowMinutes: Int,
    timeAxisWidth: Dp,
    minuteToYDp: (Int) -> Dp
) {
    val density = LocalDensity.current
    val gridRootSize by gs.gridRootSize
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


}

@Composable
private fun BoxScopeSelectedTaskBar(
    scope: BoxScope,
    gs: CalendarGridState,
    todayIso: String,
    visibleDays: List<String>,
    filteredTasks: List<TaskItem>,
    timeAxisWidth: Dp,
    minuteToYDp: (Int) -> Dp,
    onToggleTaskDetached: ((TaskItem, String) -> Unit)?,
    onUpdateTask: (TaskItem) -> Unit,
    onDuplicateTask: (TaskItem) -> Unit,
    handleDeleteRequest: (TaskItem) -> Unit
) {
    val density = LocalDensity.current
    var selectedTaskId by gs.selectedTaskId
    var selectedTaskDateIso by gs.selectedTaskDateIso
    val activeEditTaskId by gs.activeEditTaskId
    val gridRootSize by gs.gridRootSize
    with(scope) {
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
                                                        if (onToggleTaskDetached != null) {
                                                            onToggleTaskDetached(selTask, occIso)
                                                        } else {
                                                            onUpdateTask(TaktDates.toggleTaskCompletion(selTask, occIso))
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
