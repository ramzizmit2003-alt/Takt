package com.nexohub.takt.ui

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexohub.takt.data.*
import com.nexohub.takt.ui.theme.TaktPurple
import com.nexohub.takt.ui.theme.TaktPurpleGlow
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

// ==========================================
// EISENHOWER MATRIX (Drag & Drop, Full View)
// ==========================================
@Composable
fun MatrixScreen(
    tasks: List<TaskItem>,
    settings: TaktSettings,
    onToggleTask: (TaskItem) -> Unit,
    onMoveToQuadrant: (TaskItem, Quadrant) -> Unit,
    onQuickAddInQuadrant: (String, Quadrant) -> Unit,
    onEditTask: (TaskItem) -> Unit
) {
    val ctx = LocalContext.current
    val isAr = settings.language == "ar"
    val is24h = is24HourEffective(ctx, settings.timeFormat)
    val todayIso = TaktDates.todayIso()
    var showCompleted by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var quickText by remember { mutableStateOf("") }
    var quickQuadrant by remember { mutableStateOf(Quadrant.DO_FIRST) }
    var showQuickBar by remember { mutableStateOf(false) }
    var movePickerTask by remember { mutableStateOf<TaskItem?>(null) }
    var expandedQuadrant by remember { mutableStateOf<Quadrant?>(null) }

    // Direct Drag & Drop state across quadrants
    val quadrantBounds = remember { mutableStateMapOf<Quadrant, Rect>() }
    var draggingTask by remember { mutableStateOf<TaskItem?>(null) }
    var dragRootPos by remember { mutableStateOf(Offset.Zero) }
    var hoverQuadrant by remember { mutableStateOf<Quadrant?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            draggingTask = null
            hoverQuadrant = null
        }
    }

    fun formatMatrixTaskSub(t: TaskItem): String {
        if (t.dueDateIso.isBlank()) return ""
        val day = TaktDates.friendlyDateLabel(t.dueDateIso, isAr, false)
        return if (!t.isAllDay && t.startMinutes != null) {
            val s = TaktDates.formatMinutes(t.startMinutes, is24h)
            val e = TaktDates.formatMinutes((t.startMinutes + t.durationMinutes).coerceAtMost(1440), is24h)
            "$day, $s - $e"
        } else day
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (isAr) "المصفوفة" else "Matrix",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.weight(1f))
                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Menu")
                    }
                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (showCompleted) {
                                        if (isAr) "إخفاء المكتملة" else "Hide Completed"
                                    } else {
                                        if (isAr) "إظهار المكتملة" else "Show Completed"
                                    }
                                )
                            },
                            onClick = {
                                showCompleted = !showCompleted
                                showMenu = false
                            }
                        )
                    }
                }
            }

            // 2x2 Quadrant Grid
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val rows = listOf(
                    listOf(Quadrant.DO_FIRST, Quadrant.SCHEDULE),
                    listOf(Quadrant.DELEGATE, Quadrant.ELIMINATE)
                )
                rows.forEach { pair ->
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEach { q ->
                            val qColor = quadrantColor(q)
                            val isHover = draggingTask != null && hoverQuadrant == q
                            val qTasks = tasks.filter {
                                !it.wontDo && it.quadrant == q && (showCompleted || !it.completed)
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isHover) qColor.copy(alpha = 0.22f) else qColor.copy(alpha = 0.08f),
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .onGloballyPositioned { coords ->
                                        quadrantBounds[q] = coords.boundsInRoot()
                                    }
                                    .border(
                                        width = if (isHover) 2.dp else 1.dp,
                                        color = if (isHover) qColor else qColor.copy(alpha = 0.28f),
                                        shape = RoundedCornerShape(16.dp)
                                    )
                            ) {
                                Column(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                                    // Tappable Header -> Opens Quadrant Full View
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .noRippleClickable { expandedQuadrant = q }
                                            .padding(vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(q.roman, color = qColor, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            if (isAr) q.labelAr else q.labelEn,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            "${qTasks.size}",
                                            fontSize = 11.sp,
                                            color = qColor,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(qColor.copy(alpha = 0.16f))
                                                .padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    if (qTasks.isEmpty()) {
                                        Box(
                                            modifier = Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                if (isAr) "لا توجد مهام" else "No Tasks",
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                            )
                                        }
                                    } else {
                                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            items(qTasks, key = { it.id }) { t ->
                                                var itemRootOrigin by remember { mutableStateOf(Offset.Zero) }
                                                val sub = formatMatrixTaskSub(t)
                                                val isBeingDragged = draggingTask?.id == t.id
                                                val isOverdue = t.dueDateIso.isNotBlank() && t.dueDateIso < todayIso && !t.completed
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .onGloballyPositioned { coords ->
                                                            itemRootOrigin = coords.boundsInRoot().topLeft
                                                        }
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(
                                                            if (isBeingDragged) qColor.copy(alpha = 0.25f)
                                                            else MaterialTheme.colorScheme.surface
                                                        )
                                                        .pointerInput(t.id, q) {
                                                            detectDragGesturesAfterLongPress(
                                                                onDragStart = { startOffset ->
                                                                    draggingTask = t
                                                                    dragRootPos = itemRootOrigin + startOffset
                                                                    hoverQuadrant = q
                                                                },
                                                                onDrag = { change, _ ->
                                                                    change.consume()
                                                                    val curPos = itemRootOrigin + change.position
                                                                    dragRootPos = curPos
                                                                    hoverQuadrant = quadrantBounds.entries
                                                                        .firstOrNull { (_, rect) -> rect.contains(curPos) }?.key
                                                                },
                                                                onDragEnd = {
                                                                    val dropQ = hoverQuadrant
                                                                    val dt = draggingTask
                                                                    draggingTask = null
                                                                    hoverQuadrant = null
                                                                    if (dt != null && dropQ != null && dropQ != dt.quadrant) {
                                                                        onMoveToQuadrant(dt, dropQ)
                                                                    }
                                                                },
                                                                onDragCancel = {
                                                                    draggingTask = null
                                                                    hoverQuadrant = null
                                                                }
                                                            )
                                                        }
                                                        .clickable { onEditTask(t) }
                                                        .padding(horizontal = 8.dp, vertical = 7.dp),
                                                    verticalAlignment = Alignment.Top
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .padding(top = 2.dp)
                                                            .size(16.dp)
                                                            .clip(RoundedCornerShape(4.dp))
                                                            .background(if (t.completed) qColor else Color.Transparent)
                                                            .border(1.5.dp, qColor, RoundedCornerShape(4.dp))
                                                            .clickable { onToggleTask(t) },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        if (t.completed) {
                                                            Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(11.dp))
                                                        }
                                                    }
                                                    Spacer(Modifier.width(7.dp))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            t.title,
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis,
                                                            textDecoration = if (t.completed && settings.strikethroughCompleted) TextDecoration.LineThrough else TextDecoration.None,
                                                            color = if (t.completed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                                                        )
                                                        if (sub.isNotBlank()) {
                                                            Spacer(Modifier.height(1.dp))
                                                            Text(
                                                                sub,
                                                                fontSize = 10.sp,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                                color = if (isOverdue) Color(0xFFEF4444) else qColor.copy(alpha = 0.85f)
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

            if (showQuickBar) {
                Surface(tonalElevation = 4.dp, modifier = Modifier.fillMaxWidth().imePadding()) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Quadrant.values().forEach { q ->
                                FilterChip(
                                    selected = quickQuadrant == q,
                                    onClick = { quickQuadrant = q },
                                    label = { Text(q.roman, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = quickText,
                                onValueChange = { quickText = it },
                                placeholder = { Text(if (isAr) "إضافة مهمة..." else "Add a task...") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(6.dp))
                            IconButton(
                                onClick = {
                                    if (quickText.isNotBlank()) {
                                        onQuickAddInQuadrant(quickText.trim(), quickQuadrant)
                                        quickText = ""
                                        showQuickBar = false
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Send, null, tint = TaktPurple)
                            }
                        }
                    }
                }
            }
        }

        // Circular + FAB (matching Tasks, Calendar, Habits)
        if (!showQuickBar && draggingTask == null) {
            FloatingActionButton(
                onClick = { showQuickBar = true },
                shape = CircleShape,
                containerColor = TaktPurple,
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add")
            }
        }

        // Floating Drag Ghost Pill
        draggingTask?.let { dt ->
            val qColor = quadrantColor(hoverQuadrant ?: dt.quadrant)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = qColor,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (dragRootPos.x - 100f).roundToInt(),
                            (dragRootPos.y - 180f).roundToInt()
                        )
                    }
            ) {
                Text(
                    dt.title,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp).widthIn(max = 180.dp)
                )
            }
        }
    }

    // Full-Screen Quadrant View when tapping any quadrant title
    expandedQuadrant?.let { q ->
        val qColor = quadrantColor(q)
        val qTasks = tasks.filter { !it.wontDo && it.quadrant == q && (showCompleted || !it.completed) }
        val next7Iso = TaktDates.offsetFromTodayIso(7)
        val sections = remember(qTasks, todayIso, next7Iso) {
            val overdue = qTasks.filter { !it.completed && it.dueDateIso.isNotBlank() && it.dueDateIso < todayIso }
            val today = qTasks.filter { !it.completed && it.dueDateIso == todayIso }
            val next7 = qTasks.filter { !it.completed && it.dueDateIso > todayIso && it.dueDateIso <= next7Iso }
            val later = qTasks.filter { !it.completed && it.dueDateIso > next7Iso }
            val noDate = qTasks.filter { !it.completed && it.dueDateIso.isBlank() }
            val done = qTasks.filter { it.completed }
            buildList {
                if (overdue.isNotEmpty()) add("OVERDUE" to overdue)
                if (today.isNotEmpty()) add("TODAY" to today)
                if (next7.isNotEmpty()) add("NEXT 7 DAYS" to next7)
                if (later.isNotEmpty()) add("LATER" to later)
                if (noDate.isNotEmpty()) add("NO DATE" to noDate)
                if (done.isNotEmpty()) add("COMPLETED" to done)
            }
        }

        Dialog(
            onDismissRequest = { expandedQuadrant = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                Box(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { expandedQuadrant = null }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                            }
                            Text(
                                if (isAr) q.labelAr else q.labelEn,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                color = qColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "${qTasks.size}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = qColor,
                                modifier = Modifier
                                    .padding(end = 12.dp)
                                    .clip(CircleShape)
                                    .background(qColor.copy(alpha = 0.16f))
                                    .padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }

                        if (sections.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    if (isAr) "لا توجد مهام في هذا الربع" else "No tasks in this quadrant",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 92.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                sections.forEach { (secTitle, list) ->
                                    item(key = "qsec_$secTitle") {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                secTitle,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (secTitle == "OVERDUE") Color(0xFFEF4444) else qColor
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                "${list.size}",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    items(list, key = { "qfull_${it.id}" }) { t ->
                                        val sub = formatMatrixTaskSub(t)
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.surface,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    expandedQuadrant = null
                                                    onEditTask(t)
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(20.dp)
                                                        .clip(RoundedCornerShape(5.dp))
                                                        .background(if (t.completed) qColor else Color.Transparent)
                                                        .border(2.dp, qColor, RoundedCornerShape(5.dp))
                                                        .clickable { onToggleTask(t) },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (t.completed) {
                                                        Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(13.dp))
                                                    }
                                                }
                                                Spacer(Modifier.width(12.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        t.title,
                                                        fontSize = 15.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        textDecoration = if (t.completed && settings.strikethroughCompleted) TextDecoration.LineThrough else TextDecoration.None
                                                    )
                                                    if (sub.isNotBlank()) {
                                                        Text(
                                                            sub,
                                                            fontSize = 12.sp,
                                                            color = if (secTitle == "OVERDUE") Color(0xFFEF4444) else qColor.copy(alpha = 0.85f)
                                                        )
                                                    }
                                                }
                                                IconButton(onClick = { movePickerTask = t }) {
                                                    Icon(
                                                        Icons.Default.SwapHoriz,
                                                        contentDescription = "Move Quadrant",
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    FloatingActionButton(
                        onClick = {
                            quickQuadrant = q
                            expandedQuadrant = null
                            showQuickBar = true
                        },
                        shape = CircleShape,
                        containerColor = TaktPurple,
                        contentColor = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(16.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add to quadrant")
                    }
                }
            }
        }
    }

    movePickerTask?.let { t ->
        AlertDialog(
            onDismissRequest = { movePickerTask = null },
            title = { Text(if (isAr) "نقل إلى الربع" else "Move to Quadrant") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Quadrant.values().forEach { q ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(quadrantColor(q).copy(alpha = 0.14f))
                                .clickable {
                                    onMoveToQuadrant(t, q)
                                    movePickerTask = null
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${q.roman}  ", color = quadrantColor(q), fontWeight = FontWeight.Bold)
                            Text(if (isAr) q.labelAr else q.labelEn)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { movePickerTask = null }) {
                    Text(if (isAr) "إغلاق" else "Close")
                }
            }
        )
    }
}

// ==========================================
// FOCUS SCREEN (Pomo ONLY, Minimal Digital)
// ==========================================
@Composable
fun FocusScreen(
    tasks: List<TaskItem>,
    habits: List<HabitItem>,
    timers: List<FocusTimerPreset>,
    focusMinutesToday: Int,
    settings: TaktSettings,
    linkedTaskInitial: TaskItem?,
    onClearLinkedInitial: () -> Unit,
    onAddTimer: (FocusTimerPreset) -> Unit,
    onSessionFinished: (Int, String?, String) -> Unit
) {
    val ctx = LocalContext.current
    val isAr = settings.language == "ar"

    var selectedMinutes by remember { mutableIntStateOf(settings.pomoDurationMinutes) }
    var remainingSeconds by remember { mutableIntStateOf(settings.pomoDurationMinutes * 60) }
    var isRunning by remember { mutableStateOf(false) }
    var isFullScreen by remember { mutableStateOf(false) }
    var focusNote by remember { mutableStateOf("") }
    var activeTaskId by remember { mutableStateOf<String?>(null) }
    var activeLabel by remember { mutableStateOf("Focus") }
    var showAddTimer by remember { mutableStateOf(false) }

    LaunchedEffect(linkedTaskInitial?.id) {
        if (linkedTaskInitial != null) {
            activeTaskId = linkedTaskInitial.id
            activeLabel = linkedTaskInitial.title
            selectedMinutes = settings.pomoDurationMinutes
            remainingSeconds = selectedMinutes * 60
            onClearLinkedInitial()
        }
    }

    // Keep screen on when full-screen timer is open
    DisposableEffect(isFullScreen) {
        val window = (ctx as? Activity)?.window
        if (isFullScreen) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    LaunchedEffect(isRunning) {
        while (isRunning && remainingSeconds > 0) {
            delay(1000L)
            remainingSeconds--
        }
        if (isRunning && remainingSeconds == 0) {
            isRunning = false
            playSoundTone(settings.soundTone, gentle = true)
            onSessionFinished(selectedMinutes, activeTaskId, focusNote.trim())
            focusNote = ""
            remainingSeconds = selectedMinutes * 60
        }
    }

    val mins = remainingSeconds / 60
    val secs = remainingSeconds % 60
    val timeStr = String.format("%02d:%02d", mins, secs)

    if (isFullScreen) {
        // ONLY Minimal Digital full-screen clock (clean + anti burn-in friendly)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable { isFullScreen = false },
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(activeLabel, color = TaktPurpleGlow, fontSize = 16.sp)
                Spacer(Modifier.height(12.dp))
                Text(timeStr, color = Color.White, fontSize = 84.sp, fontWeight = FontWeight.Light)
                Spacer(Modifier.height(20.dp))
                Text(if (isAr) "اضغط للخروج" else "Tap to exit", color = Color.Gray, fontSize = 12.sp)
            }
        }
        return
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (isAr) "التركيز (Pomo)" else "Focus • Pomo", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { showAddTimer = true }) {
                Icon(Icons.Default.Add, contentDescription = "Add Timer", tint = TaktPurple)
            }
            IconButton(onClick = { isFullScreen = true }) {
                Icon(Icons.Default.Fullscreen, contentDescription = "Minimal Digital Full-Screen")
            }
        }

        // Custom timer presets strip
        if (timers.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                timers.forEach { preset ->
                    FilterChip(
                        selected = activeLabel == preset.name,
                        onClick = {
                            isRunning = false
                            activeLabel = preset.name
                            activeTaskId = preset.linkedTaskId
                            selectedMinutes = preset.durationMinutes
                            remainingSeconds = preset.durationMinutes * 60
                        },
                        label = { Text("${preset.icon} ${preset.name} (${preset.durationMinutes}m)") }
                    )
                }
            }
        }

        Spacer(Modifier.weight(1f))

        Text(activeLabel, color = TaktPurpleGlow, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(16.dp))

        // Countdown circle
        Box(
            modifier = Modifier
                .size(230.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(6.dp, TaktPurple, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(timeStr, fontSize = 52.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(20.dp))

        // Duration quick selector
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(15, 25, 45, 60).forEach { m ->
                FilterChip(
                    selected = selectedMinutes == m && !isRunning,
                    onClick = {
                        if (!isRunning) {
                            selectedMinutes = m
                            remainingSeconds = m * 60
                        }
                    },
                    label = { Text("${m}m") }
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Controls
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = {
                    isRunning = !isRunning
                    if (isRunning && settings.autoFullScreenFocus) isFullScreen = true
                },
                colors = ButtonDefaults.buttonColors(containerColor = TaktPurple),
                modifier = Modifier.height(48.dp).width(140.dp)
            ) {
                Icon(if (isRunning) Icons.Default.Pause else Icons.Default.PlayArrow, null)
                Spacer(Modifier.width(6.dp))
                Text(if (isRunning) (if (isAr) "إيقاف مؤقت" else "Pause") else (if (isAr) "ابدأ" else "Start"))
            }
            OutlinedButton(
                onClick = {
                    isRunning = false
                    remainingSeconds = selectedMinutes * 60
                },
                modifier = Modifier.height(48.dp)
            ) {
                Text(if (isAr) "إعادة" else "Reset")
            }
        }

        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = focusNote,
            onValueChange = { focusNote = it },
            placeholder = { Text(if (isAr) "ملاحظة التركيز..." else "Add focus note...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "${if (isAr) "اليوم:" else "Today:"} ${focusMinutesToday}m",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp
        )
        Spacer(Modifier.weight(1f))
    }

    if (showAddTimer) {
        var name by remember { mutableStateOf("") }
        var minsInput by remember { mutableStateOf("25") }
        var pickedTaskId by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showAddTimer = false },
            title = { Text(if (isAr) "إضافة مؤقت Pomo" else "Add Pomo Timer") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(if (isAr) "الاسم" else "Name") }, singleLine = true)
                    OutlinedTextField(value = minsInput, onValueChange = { minsInput = it.filter(Char::isDigit) }, label = { Text(if (isAr) "الدقائق" else "Minutes") }, singleLine = true)
                    if (tasks.isNotEmpty()) {
                        Text(if (isAr) "ربط بمهمة:" else "Link to task:", fontSize = 12.sp)
                        tasks.take(3).forEach { t ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { pickedTaskId = t.id; if (name.isBlank()) name = t.title }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = pickedTaskId == t.id, onClick = { pickedTaskId = t.id; if (name.isBlank()) name = t.title })
                                Text(t.title, fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val m = minsInput.toIntOrNull()?.coerceIn(1, 180) ?: 25
                    if (name.isNotBlank()) {
                        onAddTimer(FocusTimerPreset(name = name.trim(), durationMinutes = m, linkedTaskId = pickedTaskId))
                    }
                    showAddTimer = false
                }) { Text(if (isAr) "إضافة" else "Add") }
            },
            dismissButton = { TextButton(onClick = { showAddTimer = false }) { Text(if (isAr) "إلغاء" else "Cancel") } }
        )
    }
}
