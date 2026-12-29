package com.nexohub.takt.ui

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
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
import android.app.TimePickerDialog
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.style.TextAlign
import java.util.Calendar
import kotlin.math.max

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
    onEditTask: (TaskItem) -> Unit,
    onDeleteTasks: (Set<String>) -> Unit = {}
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
    var selectedIds by remember { mutableStateOf(setOf<String>()) }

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
        val eff = TaktDates.effectiveDueDateIso(t, todayIso)
        val day = TaktDates.friendlyDateLabel(eff, isAr, false)
        return if (!t.isAllDay && t.startMinutes != null) {
            val s = TaktDates.formatMinutes(t.startMinutes, is24h)
            val e = TaktDates.formatMinutes((t.startMinutes + t.durationMinutes).coerceAtMost(1440), is24h)
            "$day, $s - $e"
        } else day
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            val visibleMatrixIds = tasks.filter { !it.wontDo && (showCompleted || !it.completed) }.map { it.id }.toSet()
            val allMatrixSelected = visibleMatrixIds.isNotEmpty() && visibleMatrixIds.all { it in selectedIds }

            // Header (swaps to Select All + Delete during Multi-Select)
            if (selectedIds.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { selectedIds = emptySet() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Exit selection")
                    }
                    Text(
                        "${selectedIds.size} Selected",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            selectedIds = if (allMatrixSelected) emptySet() else visibleMatrixIds
                        }
                    ) {
                        Icon(Icons.Default.SelectAll, contentDescription = "Select All", tint = TaktPurpleGlow, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (allMatrixSelected) (if (isAr) "إلغاء الكل" else "Clear")
                            else (if (isAr) "تحديد الكل" else "Select All"),
                            color = TaktPurpleGlow,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    IconButton(onClick = {
                        onDeleteTasks(selectedIds)
                        selectedIds = emptySet()
                    }) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete selected", tint = Color(0xFFEF4444))
                    }
                }
            } else {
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
                                text = { Text(if (isAr) "تحديد الكل" else "Select All") },
                                onClick = {
                                    selectedIds = visibleMatrixIds
                                    showMenu = false
                                }
                            )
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
                                                val isOverdue = TaktDates.isTaskOverdue(t, todayIso)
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
        val qTasks = tasks.filter { !it.wontDo && it.quadrant == q && (showCompleted || !TaktDates.isTaskDoneOnDate(it, todayIso)) }
        val next7Iso = TaktDates.offsetFromTodayIso(7)
        val next7SetM = (1..7).map { TaktDates.offsetFromTodayIso(it) }.toSet()
        val sections = remember(qTasks, todayIso, next7Iso) {
            val overdue = qTasks.filter { TaktDates.isTaskOverdue(it, todayIso) }
            val today = qTasks.filter { !TaktDates.isTaskDoneOnDate(it, todayIso) && !TaktDates.isTaskOverdue(it, todayIso) && TaktDates.taskOccursOnDate(it, todayIso) }
            val next7 = qTasks.filter { !TaktDates.isTaskDoneOnDate(it, todayIso) && !TaktDates.isTaskOverdue(it, todayIso) && !TaktDates.taskOccursOnDate(it, todayIso) && next7SetM.any { d -> TaktDates.taskOccursOnDate(it, d) } }
            val later = qTasks.filter { !TaktDates.isTaskDoneOnDate(it, todayIso) && it.dueDateIso > next7Iso && !TaktDates.taskOccursOnDate(it, todayIso) && next7SetM.none { d -> TaktDates.taskOccursOnDate(it, d) } }
            val noDate = qTasks.filter { !TaktDates.isTaskDoneOnDate(it, todayIso) && it.dueDateIso.isBlank() }
            val done = qTasks.filter { TaktDates.isTaskDoneOnDate(it, todayIso) }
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
private val FOCUS_EMOJI_OPTIONS = listOf("🍅", "🎯", "📚", "💻", "✍️", "🧠", "⚡", "🏋️", "🎨", "🔬", "📖", "🎧")
private val FOCUS_COLOR_OPTIONS = listOf("#7C3AED", "#6366F1", "#EC4899", "#10B981", "#F59E0B", "#EF4444", "#06B6D4", "#8B5CF6")

private fun formatFocusMinutesCompact(totalMinutes: Int): String {
    val safe = totalMinutes.coerceAtLeast(0)
    val h = safe / 60
    val m = safe % 60
    return when {
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> "${h}h"
        else -> "${m}m"
    }
}

private fun formatFocusTimeOfDay(minutesFromMidnight: Int, is24h: Boolean): String {
    val norm = ((minutesFromMidnight % 1440) + 1440) % 1440
    val h = norm / 60
    val m = norm % 60
    return if (is24h) {
        String.format("%02d:%02d", h, m)
    } else {
        val amPm = if (h < 12) "am" else "pm"
        val h12 = when {
            h == 0 -> 12
            h > 12 -> h - 12
            else -> h
        }
        String.format("%d:%02d%s", h12, m, amPm)
    }
}

@Composable
private fun FocusPresetAvatar(
    icon: String,
    monogramLetter: String,
    monogramColorHex: String,
    sizeDp: Int = 40
) {
    val bgColor = remember(monogramColorHex) {
        runCatching { parseHexColor(monogramColorHex) }.getOrDefault(TaktPurple)
    }
    if (monogramLetter.isNotBlank()) {
        Box(
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
                .background(bgColor),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = monogramLetter.trim().take(1).uppercase(),
                color = Color.White,
                fontSize = (sizeDp * 0.44f).sp,
                fontWeight = FontWeight.Bold
            )
        }
    } else {
        Box(
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
                .background(bgColor.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = icon.ifBlank { "🎯" },
                fontSize = (sizeDp * 0.48f).sp
            )
        }
    }
}

@Composable
fun FocusScreen(
    tasks: List<TaskItem>,
    habits: List<HabitItem>,
    timers: List<FocusTimerPreset>,
    focusSessions: List<FocusSessionRecord> = emptyList(),
    focusMinutesToday: Int,
    settings: TaktSettings,
    linkedTaskInitial: TaskItem?,
    onClearLinkedInitial: () -> Unit,
    onAddTimer: (FocusTimerPreset) -> Unit,
    onUpdateTimer: (FocusTimerPreset) -> Unit = {},
    onDeleteTimer: (String) -> Unit = {},
    onAddFocusSession: (FocusSessionRecord) -> Unit = {},
    onUpdateFocusSession: (FocusSessionRecord) -> Unit = {},
    onDeleteFocusSession: (String) -> Unit = {},
    onUpdateSettings: (TaktSettings) -> Unit = {},
    onSessionFinished: (Int, String?, String) -> Unit
) {
    val ctx = LocalContext.current
    val isAr = settings.language == "ar"
    val is24h = is24HourEffective(ctx, settings.timeFormat)
    val todayIso = TaktDates.todayIso()

    var selectedMinutes by remember { mutableIntStateOf(settings.pomoDurationMinutes) }
    var remainingSeconds by remember { mutableIntStateOf(settings.pomoDurationMinutes * 60) }
    var isRunning by remember { mutableStateOf(false) }
    var isFullScreen by remember { mutableStateOf(false) }
    var focusNote by remember { mutableStateOf("") }
    var activeTimerId by remember { mutableStateOf<String?>(null) }
    var activeTaskId by remember { mutableStateOf<String?>(null) }
    var activeHabitId by remember { mutableStateOf<String?>(null) }
    var activeLabel by remember { mutableStateOf(if (isAr) "التركيز" else "Focus") }

    var showOverflowMenu by remember { mutableStateOf(false) }
    var showAddTimer by remember { mutableStateOf(false) }
    var editingTimer by remember { mutableStateOf<FocusTimerPreset?>(null) }
    var detailsTimer by remember { mutableStateOf<FocusTimerPreset?>(null) }
    var showAllStats by remember { mutableStateOf(false) }
    var showAddRecord by remember { mutableStateOf(false) }
    var editingRecord by remember { mutableStateOf<FocusSessionRecord?>(null) }
    var showFocusSettings by remember { mutableStateOf(false) }

    LaunchedEffect(linkedTaskInitial?.id) {
        if (linkedTaskInitial != null) {
            activeTimerId = null
            activeTaskId = linkedTaskInitial.id
            activeHabitId = null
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
            if (activeTimerId != null || activeHabitId != null) {
                val cal = Calendar.getInstance()
                val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
                val startMin = (nowMin - selectedMinutes).coerceIn(0, 1439)
                onAddFocusSession(
                    FocusSessionRecord(
                        timerId = activeTimerId,
                        label = activeLabel,
                        dateIso = todayIso,
                        startMinutes = startMin,
                        durationMinutes = selectedMinutes,
                        pomoCount = 1,
                        note = focusNote.trim(),
                        linkedTaskId = activeTaskId,
                        linkedHabitId = activeHabitId
                    )
                )
                if (activeTaskId != null) {
                    // also credit task focusedMinutes via existing callback only if needed
                }
            } else {
                onSessionFinished(selectedMinutes, activeTaskId, focusNote.trim())
            }
            focusNote = ""
            remainingSeconds = selectedMinutes * 60
        }
    }

    val mins = remainingSeconds / 60
    val secs = remainingSeconds % 60
    val timeStr = String.format("%02d:%02d", mins, secs)

    // Minimal Digital Full-Screen Clock ONLY
    if (isFullScreen) {
        BackHandler(enabled = true) { isFullScreen = false }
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

    // Full-screen Focus Details / Statistics View
    val activeDetailsPreset = detailsTimer
    if (activeDetailsPreset != null || showAllStats) {
        BackHandler(enabled = true) {
            detailsTimer = null
            showAllStats = false
        }
        val currentPreset = activeDetailsPreset?.let { dp -> timers.find { it.id == dp.id } ?: dp }
        val filteredSessions = if (currentPreset != null) {
            focusSessions.filter {
                it.timerId == currentPreset.id ||
                    (it.timerId == null && it.label.equals(currentPreset.name, ignoreCase = true))
            }
        } else {
            focusSessions
        }
        FocusDetailsFullScreen(
            preset = currentPreset,
            sessions = filteredSessions,
            tasks = tasks,
            habits = habits,
            isAr = isAr,
            is24h = is24h,
            onBack = {
                detailsTimer = null
                showAllStats = false
            },
            onAddRecord = {
                editingRecord = null
                showAddRecord = true
            },
            onEditRecord = { rec ->
                editingRecord = rec
                showAddRecord = true
            },
            onDeleteRecord = onDeleteFocusSession,
            onEditTimer = {
                if (currentPreset != null) editingTimer = currentPreset
            },
            onDeleteTimer = {
                if (currentPreset != null) {
                    onDeleteTimer(currentPreset.id)
                    detailsTimer = null
                }
            }
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (isAr) "التركيز (Pomo)" else "Focus • Pomo", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { showAddTimer = true }) {
                    Icon(Icons.Default.Add, contentDescription = "Add Timer", tint = TaktPurple)
                }
                IconButton(onClick = { isFullScreen = true }) {
                    Icon(Icons.Default.Fullscreen, contentDescription = "Minimal Digital Full-Screen")
                }
                Box {
                    IconButton(onClick = { showOverflowMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "More")
                    }
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (isAr) "إضافة سجل يدوي" else "Add Record") },
                            leadingIcon = { Icon(Icons.Default.AddCircleOutline, null) },
                            onClick = {
                                showOverflowMenu = false
                                editingRecord = null
                                showAddRecord = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isAr) "إحصائيات التركيز" else "Focus Statistics") },
                            leadingIcon = { Icon(Icons.Default.BarChart, null) },
                            onClick = {
                                showOverflowMenu = false
                                showAllStats = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isAr) "إعدادات التركيز" else "Focus Settings") },
                            leadingIcon = { Icon(Icons.Default.Settings, null) },
                            onClick = {
                                showOverflowMenu = false
                                showFocusSettings = true
                            }
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Text(
                activeLabel,
                color = TaktPurpleGlow,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(14.dp))

            // Countdown circle
            Box(
                modifier = Modifier
                    .size(216.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(6.dp, TaktPurple, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(timeStr, fontSize = 50.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(16.dp))

            // Duration quick selector (protected from IME compression by verticalScroll + imePadding)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(15, 25, 45, 60).forEach { m ->
                    FilterChip(
                        selected = selectedMinutes == m && !isRunning,
                        onClick = {
                            if (!isRunning) {
                                selectedMinutes = m
                                remainingSeconds = m * 60
                            }
                        },
                        label = { Text("${m}m", maxLines = 1) }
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
                    modifier = Modifier.height(48.dp).width(146.dp)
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
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(12.dp))

            // Compact Today summary card (tap opens full statistics)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showAllStats = true }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.BarChart, contentDescription = null, tint = TaktPurple, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (isAr) "تركيز اليوم: ${formatFocusMinutesCompact(focusMinutesToday)}" else "Today's Focus: ${formatFocusMinutesCompact(focusMinutesToday)}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (isAr) "${focusSessions.size} جلسة" else "${focusSessions.size} records",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
            }

            // Cleaner Presets List
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (isAr) "مؤقتاتي" else "Focus Timers",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { showAddTimer = true }) {
                    Text(if (isAr) "+ إضافة" else "+ Add", fontSize = 13.sp, color = TaktPurple)
                }
            }

            if (timers.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isAr) "لا توجد مؤقتات مخصصة بعد. اضغط + لإضافة مؤقت بأيقونة أو حرف مميز." else "No custom timers yet. Tap + to create a Pomo timer with your own icon or monogram.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    timers.forEach { preset ->
                        val todayPresetMin = focusSessions
                            .filter {
                                it.dateIso == todayIso &&
                                    (it.timerId == preset.id || (it.timerId == null && it.label.equals(preset.name, ignoreCase = true)))
                            }
                            .sumOf { it.durationMinutes }
                        val isActive = activeTimerId == preset.id
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = if (isActive) 1.5.dp else 0.dp,
                                    color = if (isActive) TaktPurple else Color.Transparent,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { detailsTimer = preset }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FocusPresetAvatar(
                                    icon = preset.icon,
                                    monogramLetter = preset.monogramLetter,
                                    monogramColorHex = preset.monogramColorHex,
                                    sizeDp = 40
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        preset.name,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        if (isAr) {
                                            "${preset.durationMinutes}د • اليوم ${formatFocusMinutesCompact(todayPresetMin)}"
                                        } else {
                                            "${preset.durationMinutes}m • Today ${formatFocusMinutesCompact(todayPresetMin)}"
                                        },
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        isRunning = true
                                        activeTimerId = preset.id
                                        activeLabel = preset.name
                                        activeTaskId = preset.linkedTaskId
                                        activeHabitId = preset.linkedHabitId
                                        selectedMinutes = preset.durationMinutes
                                        remainingSeconds = preset.durationMinutes * 60
                                        if (settings.autoFullScreenFocus) isFullScreen = true
                                    }
                                ) {
                                    Icon(
                                        Icons.Default.PlayArrow,
                                        contentDescription = "Start",
                                        tint = TaktPurple
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    // Add or Edit Timer Dialog
    if (showAddTimer || editingTimer != null) {
        val currentEdit = editingTimer
        FocusTimerEditorDialog(
            initial = currentEdit,
            tasks = tasks,
            habits = habits,
            isAr = isAr,
            onDismiss = {
                showAddTimer = false
                editingTimer = null
            },
            onSave = { preset ->
                if (currentEdit == null) onAddTimer(preset) else onUpdateTimer(preset)
                showAddTimer = false
                editingTimer = null
            }
        )
    }

    // Add or Edit Focus Record Dialog
    if (showAddRecord) {
        FocusRecordEditorDialog(
            initial = editingRecord,
            defaultTimerId = detailsTimer?.id ?: activeTimerId,
            defaultLabel = detailsTimer?.name ?: activeLabel,
            tasks = tasks,
            habits = habits,
            isAr = isAr,
            is24h = is24h,
            onDismiss = {
                showAddRecord = false
                editingRecord = null
            },
            onSave = { rec ->
                if (editingRecord == null) onAddFocusSession(rec) else onUpdateFocusSession(rec)
                showAddRecord = false
                editingRecord = null
            }
        )
    }

    // Pomo-only Focus Settings Dialog
    if (showFocusSettings) {
        FocusSettingsDialog(
            settings = settings,
            isAr = isAr,
            onDismiss = { showFocusSettings = false },
            onSave = { updated ->
                onUpdateSettings(updated)
                if (!isRunning) {
                    selectedMinutes = updated.pomoDurationMinutes
                    remainingSeconds = updated.pomoDurationMinutes * 60
                }
                showFocusSettings = false
            }
        )
    }
}

@Composable
private fun FocusDetailsFullScreen(
    preset: FocusTimerPreset?,
    sessions: List<FocusSessionRecord>,
    tasks: List<TaskItem>,
    habits: List<HabitItem>,
    isAr: Boolean,
    is24h: Boolean,
    onBack: () -> Unit,
    onAddRecord: () -> Unit,
    onEditRecord: (FocusSessionRecord) -> Unit,
    onDeleteRecord: (String) -> Unit,
    onEditTimer: () -> Unit,
    onDeleteTimer: () -> Unit
) {
    val todayIso = TaktDates.todayIso()
    var chartTab by remember { mutableStateOf("Week") }
    var showMenu by remember { mutableStateOf(false) }

    val totalMin = remember(sessions) { sessions.sumOf { it.durationMinutes } }
    val todayMin = remember(sessions, todayIso) { sessions.filter { it.dateIso == todayIso }.sumOf { it.durationMinutes } }
    val focusedDays = remember(sessions) { sessions.map { it.dateIso }.distinct().size }

    val chartData = remember(sessions, chartTab, todayIso) {
        val cal = Calendar.getInstance()
        when (chartTab) {
            "Week" -> {
                val labels = if (isAr) listOf("ح", "ن", "ث", "ر", "خ", "ج", "س") else listOf("S", "M", "T", "W", "T", "F", "S")
                val weekDates = TaktDates.weekDaysIso(0, Calendar.SUNDAY)
                weekDates.mapIndexed { idx, iso ->
                    val m = sessions.filter { it.dateIso == iso }.sumOf { it.durationMinutes }
                    labels.getOrElse(idx) { "" } to m
                }
            }
            "Month" -> {
                val monthPrefix = todayIso.take(7)
                (0..3).map { w ->
                    val startD = w * 7 + 1
                    val endD = if (w == 3) 31 else (w + 1) * 7
                    val m = sessions.filter {
                        if (!it.dateIso.startsWith(monthPrefix)) false
                        else {
                            val d = it.dateIso.takeLast(2).toIntOrNull() ?: 0
                            d in startD..endD
                        }
                    }.sumOf { it.durationMinutes }
                    "W${w + 1}" to m
                }
            }
            else -> {
                val yearPrefix = cal.get(Calendar.YEAR).toString()
                val mLabels = listOf("J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D")
                (1..12).map { month ->
                    val pref = "$yearPrefix-${String.format("%02d", month)}"
                    val m = sessions.filter { it.dateIso.startsWith(pref) }.sumOf { it.durationMinutes }
                    mLabels[month - 1] to m
                }
            }
        }
    }
    val maxChartVal = remember(chartData) { max(30, chartData.maxOfOrNull { it.second } ?: 0) }
    val sortedSessions = remember(sessions) {
        sessions.sortedWith(compareByDescending<FocusSessionRecord> { it.dateIso }.thenByDescending { it.startMinutes })
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            if (preset != null) {
                FocusPresetAvatar(
                    icon = preset.icon,
                    monogramLetter = preset.monogramLetter,
                    monogramColorHex = preset.monogramColorHex,
                    sizeDp = 34
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    preset.name,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            } else {
                Text(
                    if (isAr) "إحصائيات التركيز" else "Focus Statistics",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
            }
            IconButton(onClick = onAddRecord) {
                Icon(Icons.Default.Add, contentDescription = "Add Record", tint = TaktPurple)
            }
            if (preset != null) {
                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "More")
                    }
                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(if (isAr) "تعديل المؤقت" else "Edit Timer") },
                            onClick = { showMenu = false; onEditTimer() }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isAr) "حذف المؤقت" else "Delete Timer", color = Color(0xFFEF4444)) },
                            onClick = { showMenu = false; onDeleteTimer() }
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Top 3 Summary KPIs
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FocusStatMiniCard(
                label = if (isAr) "أيام التركيز" else "Focused Days",
                value = focusedDays.toString(),
                modifier = Modifier.weight(1f)
            )
            FocusStatMiniCard(
                label = if (isAr) "تركيز اليوم" else "Today's Focus",
                value = formatFocusMinutesCompact(todayMin),
                modifier = Modifier.weight(1f)
            )
            FocusStatMiniCard(
                label = if (isAr) "الإجمالي" else "Total Focus",
                value = formatFocusMinutesCompact(totalMin),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(16.dp))

        // Bar chart card with Week / Month / Year tabs
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Week" to (if (isAr) "أسبوع" else "Week"), "Month" to (if (isAr) "شهر" else "Month"), "Year" to (if (isAr) "سنة" else "Year")).forEach { (key, label) ->
                        FilterChip(
                            selected = chartTab == key,
                            onClick = { chartTab = key },
                            label = { Text(label, fontSize = 12.sp) }
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(128.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.Bottom
                ) {
                    chartData.forEach { (label, value) ->
                        val ratio = (value.toFloat() / maxChartVal.toFloat()).coerceIn(0f, 1f)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        ) {
                            if (value > 0) {
                                Text(
                                    "${value}m",
                                    fontSize = 9.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                                Spacer(Modifier.height(2.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .width(if (chartTab == "Year") 10.dp else 18.dp)
                                    .height((ratio * 84f).coerceAtLeast(if (value > 0) 6f else 2f).dp)
                                    .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                                    .background(if (value > 0) TaktPurple else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f))
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                label,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // Recorded sessions list
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (isAr) "سجل الجلسات" else "Focus Records",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onAddRecord) {
                Text(if (isAr) "+ إضافة سجل" else "+ Add Record", color = TaktPurple, fontSize = 13.sp)
            }
        }

        if (sortedSessions.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (isAr) "لا توجد جلسات مسجلة بعد." else "No focus records yet.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(20.dp)
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                sortedSessions.forEach { rec ->
                    var recMenu by remember { mutableStateOf(false) }
                    val endMin = rec.startMinutes + rec.durationMinutes
                    val rangeStr = "${formatFocusTimeOfDay(rec.startMinutes, is24h)} - ${formatFocusTimeOfDay(endMin, is24h)} • ${formatFocusMinutesCompact(rec.durationMinutes)}"
                    val linkedName = rec.linkedTaskId?.let { id -> tasks.find { it.id == id }?.title }
                        ?: rec.linkedHabitId?.let { id -> habits.find { it.id == id }?.name }
                        ?: rec.label
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(linkedName, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${TaktDates.friendlyDateLabel(rec.dateIso, isAr)} • $rangeStr",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (rec.note.isNotBlank()) {
                                    Text(rec.note, fontSize = 12.sp, color = TaktPurpleGlow, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Box {
                                IconButton(onClick = { recMenu = true }) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "Options", modifier = Modifier.size(18.dp))
                                }
                                DropdownMenu(expanded = recMenu, onDismissRequest = { recMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text(if (isAr) "تعديل" else "Edit") },
                                        onClick = { recMenu = false; onEditRecord(rec) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (isAr) "حذف" else "Delete", color = Color(0xFFEF4444)) },
                                        onClick = { recMenu = false; onDeleteRecord(rec.id) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun FocusStatMiniCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TaktPurple, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun FocusTimerEditorDialog(
    initial: FocusTimerPreset?,
    tasks: List<TaskItem>,
    habits: List<HabitItem>,
    isAr: Boolean,
    onDismiss: () -> Unit,
    onSave: (FocusTimerPreset) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var minsInput by remember { mutableStateOf((initial?.durationMinutes ?: 25).toString()) }
    var icon by remember { mutableStateOf(initial?.icon ?: "🎯") }
    var useMonogram by remember { mutableStateOf(initial?.monogramLetter?.isNotBlank() == true) }
    var monogramLetter by remember { mutableStateOf(initial?.monogramLetter ?: "") }
    var colorHex by remember { mutableStateOf(initial?.monogramColorHex ?: "#7C3AED") }
    var pickedTaskId by remember { mutableStateOf(initial?.linkedTaskId) }
    var pickedHabitId by remember { mutableStateOf(initial?.linkedHabitId) }
    var showLinkPicker by remember { mutableStateOf(false) }

    val linkedDisplay = pickedTaskId?.let { id -> tasks.find { it.id == id }?.title }
        ?: pickedHabitId?.let { id -> habits.find { it.id == id }?.name }
        ?: (if (isAr) "اختيار مهمة أو عادة" else "Link Task / Habit")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initial == null) (if (isAr) "إضافة مؤقت Pomo" else "Add Pomo Timer")
                else (if (isAr) "تعديل المؤقت" else "Edit Pomo Timer")
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Preview
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FocusPresetAvatar(
                        icon = icon,
                        monogramLetter = if (useMonogram) (monogramLetter.ifBlank { name.take(1) }) else "",
                        monogramColorHex = colorHex,
                        sizeDp = 44
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(if (isAr) "الاسم" else "Name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Icon mode toggle
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !useMonogram,
                        onClick = { useMonogram = false },
                        label = { Text(if (isAr) "أيقونة" else "Emoji") }
                    )
                    FilterChip(
                        selected = useMonogram,
                        onClick = {
                            useMonogram = true
                            if (monogramLetter.isBlank() && name.isNotBlank()) monogramLetter = name.take(1).uppercase()
                        },
                        label = { Text(if (isAr) "حرف ملوّن" else "Monogram") }
                    )
                }

                if (!useMonogram) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FOCUS_EMOJI_OPTIONS.forEach { e ->
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(if (icon == e) TaktPurple.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable { icon = e },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(e, fontSize = 18.sp)
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = monogramLetter,
                        onValueChange = { monogramLetter = it.take(1).uppercase() },
                        label = { Text(if (isAr) "الحرف" else "Letter") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FOCUS_COLOR_OPTIONS.forEach { hex ->
                            val c = remember(hex) { runCatching { parseHexColor(hex) }.getOrDefault(TaktPurple) }
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .border(
                                        width = if (colorHex == hex) 2.5.dp else 0.dp,
                                        color = if (colorHex == hex) Color.White else Color.Transparent,
                                        shape = CircleShape
                                    )
                                    .clickable { colorHex = hex }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = minsInput,
                    onValueChange = { minsInput = it.filter(Char::isDigit) },
                    label = { Text(if (isAr) "الدقائق" else "Minutes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Searchable Task / Habit Link Picker Button
                OutlinedButton(
                    onClick = { showLinkPicker = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Search, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(linkedDisplay, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = TaktPurple),
                onClick = {
                    val m = minsInput.toIntOrNull()?.coerceIn(1, 180) ?: 25
                    val finalName = name.trim().ifBlank { return@Button }
                    val finalMono = if (useMonogram) monogramLetter.ifBlank { finalName.take(1).uppercase() } else ""
                    onSave(
                        FocusTimerPreset(
                            id = initial?.id ?: java.util.UUID.randomUUID().toString(),
                            name = finalName,
                            icon = icon,
                            monogramLetter = finalMono,
                            monogramColorHex = colorHex,
                            durationMinutes = m,
                            linkedTaskId = pickedTaskId,
                            linkedHabitId = pickedHabitId
                        )
                    )
                }
            ) { Text(if (initial == null) (if (isAr) "إضافة" else "Add") else (if (isAr) "حفظ" else "Save")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isAr) "إلغاء" else "Cancel") }
        }
    )

    if (showLinkPicker) {
        FocusLinkPickerDialog(
            tasks = tasks,
            habits = habits,
            isAr = isAr,
            onDismiss = { showLinkPicker = false },
            onSelectTask = { t ->
                pickedTaskId = t.id
                pickedHabitId = null
                if (name.isBlank()) name = t.title
                showLinkPicker = false
            },
            onSelectHabit = { h ->
                pickedHabitId = h.id
                pickedTaskId = null
                if (name.isBlank()) name = h.name
                showLinkPicker = false
            },
            onClear = {
                pickedTaskId = null
                pickedHabitId = null
                showLinkPicker = false
            }
        )
    }
}

@Composable
private fun FocusLinkPickerDialog(
    tasks: List<TaskItem>,
    habits: List<HabitItem>,
    isAr: Boolean,
    onDismiss: () -> Unit,
    onSelectTask: (TaskItem) -> Unit,
    onSelectHabit: (HabitItem) -> Unit,
    onClear: () -> Unit
) {
    var tab by remember { mutableStateOf("Task") }
    var query by remember { mutableStateOf("") }

    val filteredTasks = remember(tasks, query) {
        val q = query.trim().lowercase()
        tasks.filter { !it.completed && (q.isEmpty() || it.title.lowercase().contains(q)) }
    }
    val filteredHabits = remember(habits, query) {
        val q = query.trim().lowercase()
        habits.filter { q.isEmpty() || it.name.lowercase().contains(q) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isAr) "ربط بمهمة أو عادة" else "Link Task / Habit") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(if (isAr) "بحث..." else "Search...") },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = tab == "Task",
                        onClick = { tab = "Task" },
                        label = { Text(if (isAr) "مهام (${filteredTasks.size})" else "Task (${filteredTasks.size})") }
                    )
                    FilterChip(
                        selected = tab == "Habit",
                        onClick = { tab = "Habit" },
                        label = { Text(if (isAr) "عادات (${filteredHabits.size})" else "Habit (${filteredHabits.size})") }
                    )
                }
                LazyColumn(modifier = Modifier.heightIn(max = 260.dp)) {
                    if (tab == "Task") {
                        items(filteredTasks, key = { it.id }) { t ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectTask(t) }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.CheckCircleOutline, null, tint = TaktPurple, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(t.title, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    } else {
                        items(filteredHabits, key = { it.id }) { h ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectHabit(h) }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(h.icon.ifBlank { "✨" }, fontSize = 16.sp)
                                Spacer(Modifier.width(10.dp))
                                Text(h.name, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onClear) { Text(if (isAr) "بدون ربط" else "Clear") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isAr) "إلغاء" else "Cancel") }
        }
    )
}

@Composable
private fun FocusRecordEditorDialog(
    initial: FocusSessionRecord?,
    defaultTimerId: String?,
    defaultLabel: String,
    tasks: List<TaskItem>,
    habits: List<HabitItem>,
    isAr: Boolean,
    is24h: Boolean,
    onDismiss: () -> Unit,
    onSave: (FocusSessionRecord) -> Unit
) {
    val ctx = LocalContext.current
    val nowCal = remember { Calendar.getInstance() }
    val defaultEnd = nowCal.get(Calendar.HOUR_OF_DAY) * 60 + nowCal.get(Calendar.MINUTE)
    val defaultStart = (defaultEnd - 25).coerceAtLeast(0)

    var startMin by remember { mutableIntStateOf(initial?.startMinutes ?: defaultStart) }
    var endMin by remember { mutableIntStateOf(initial?.let { it.startMinutes + it.durationMinutes } ?: defaultEnd) }
    var pomoCount by remember { mutableIntStateOf(initial?.pomoCount ?: 1) }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var pickedTaskId by remember { mutableStateOf(initial?.linkedTaskId) }
    var pickedHabitId by remember { mutableStateOf(initial?.linkedHabitId) }
    var showLinkPicker by remember { mutableStateOf(false) }

    val linkedLabel = pickedTaskId?.let { id -> tasks.find { it.id == id }?.title }
        ?: pickedHabitId?.let { id -> habits.find { it.id == id }?.name }
        ?: (initial?.label ?: defaultLabel)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initial == null) (if (isAr) "إضافة سجل تركيز" else "Add Focus Record")
                else (if (isAr) "تعديل سجل التركيز" else "Edit Focus Record")
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { showLinkPicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Search, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(linkedLabel, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                }

                // Start from
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .clickable {
                            TimePickerDialog(
                                ctx,
                                { _, h, m ->
                                    startMin = h * 60 + m
                                    if (endMin <= startMin) endMin = (startMin + 25).coerceAtMost(1439)
                                },
                                startMin / 60,
                                startMin % 60,
                                is24h
                            ).show()
                        }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (isAr) "البداية" else "Start from", modifier = Modifier.weight(1f), fontSize = 14.sp)
                    Text(formatFocusTimeOfDay(startMin, is24h), color = TaktPurple, fontWeight = FontWeight.SemiBold)
                }

                // End at
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .clickable {
                            TimePickerDialog(
                                ctx,
                                { _, h, m ->
                                    val picked = h * 60 + m
                                    endMin = if (picked > startMin) picked else (startMin + 25).coerceAtMost(1439)
                                },
                                endMin / 60,
                                endMin % 60,
                                is24h
                            ).show()
                        }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (isAr) "النهاية" else "End at", modifier = Modifier.weight(1f), fontSize = 14.sp)
                    Text(formatFocusTimeOfDay(endMin, is24h), color = TaktPurple, fontWeight = FontWeight.SemiBold)
                }

                // Pomo count stepper
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (isAr) "عدد البومودورو" else "Pomo", modifier = Modifier.weight(1f), fontSize = 14.sp)
                    IconButton(onClick = { pomoCount = (pomoCount - 1).coerceAtLeast(1) }) {
                        Icon(Icons.Default.Remove, null)
                    }
                    Text("$pomoCount", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = { pomoCount = (pomoCount + 1).coerceAtMost(20) }) {
                        Icon(Icons.Default.Add, null)
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(if (isAr) "ملاحظة التركيز" else "Focus Note") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = TaktPurple),
                onClick = {
                    val duration = (endMin - startMin).coerceIn(1, 1440)
                    onSave(
                        FocusSessionRecord(
                            id = initial?.id ?: java.util.UUID.randomUUID().toString(),
                            timerId = initial?.timerId ?: defaultTimerId,
                            label = linkedLabel,
                            dateIso = initial?.dateIso ?: TaktDates.todayIso(),
                            startMinutes = startMin,
                            durationMinutes = duration,
                            pomoCount = pomoCount,
                            note = note.trim(),
                            linkedTaskId = pickedTaskId,
                            linkedHabitId = pickedHabitId
                        )
                    )
                }
            ) { Text(if (isAr) "حفظ" else "Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isAr) "إلغاء" else "Cancel") }
        }
    )

    if (showLinkPicker) {
        FocusLinkPickerDialog(
            tasks = tasks,
            habits = habits,
            isAr = isAr,
            onDismiss = { showLinkPicker = false },
            onSelectTask = { t -> pickedTaskId = t.id; pickedHabitId = null; showLinkPicker = false },
            onSelectHabit = { h -> pickedHabitId = h.id; pickedTaskId = null; showLinkPicker = false },
            onClear = { pickedTaskId = null; pickedHabitId = null; showLinkPicker = false }
        )
    }
}

@Composable
private fun FocusSettingsDialog(
    settings: TaktSettings,
    isAr: Boolean,
    onDismiss: () -> Unit,
    onSave: (TaktSettings) -> Unit
) {
    var pomoMin by remember { mutableIntStateOf(settings.pomoDurationMinutes) }
    var shortBreak by remember { mutableIntStateOf(settings.shortBreakMinutes) }
    var longBreak by remember { mutableIntStateOf(settings.longBreakMinutes) }
    var perLong by remember { mutableIntStateOf(settings.pomosPerLongBreak) }
    var autoStart by remember { mutableStateOf(settings.autoStartPomo) }
    var antiBurn by remember { mutableStateOf(settings.antiBurnInFocus) }
    var autoFull by remember { mutableStateOf(settings.autoFullScreenFocus) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isAr) "إعدادات التركيز (Pomo)" else "Focus Settings (Pomo)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FocusStepperRow(
                    label = if (isAr) "مدة Pomo" else "Pomo Duration",
                    valueText = "${pomoMin}m",
                    onMinus = { pomoMin = (pomoMin - 5).coerceAtLeast(5) },
                    onPlus = { pomoMin = (pomoMin + 5).coerceAtMost(180) }
                )
                FocusStepperRow(
                    label = if (isAr) "استراحة قصيرة" else "Short Break",
                    valueText = "${shortBreak}m",
                    onMinus = { shortBreak = (shortBreak - 1).coerceAtLeast(1) },
                    onPlus = { shortBreak = (shortBreak + 1).coerceAtMost(30) }
                )
                FocusStepperRow(
                    label = if (isAr) "استراحة طويلة" else "Long Break",
                    valueText = "${longBreak}m",
                    onMinus = { longBreak = (longBreak - 5).coerceAtLeast(5) },
                    onPlus = { longBreak = (longBreak + 5).coerceAtMost(60) }
                )
                FocusStepperRow(
                    label = if (isAr) "Pomos قبل الطويلة" else "Pomos per long break",
                    valueText = "$perLong",
                    onMinus = { perLong = (perLong - 1).coerceAtLeast(2) },
                    onPlus = { perLong = (perLong + 1).coerceAtMost(10) }
                )
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (isAr) "بدء تلقائي" else "Auto Start", modifier = Modifier.weight(1f), fontSize = 14.sp)
                    Switch(checked = autoStart, onCheckedChange = { autoStart = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (isAr) "حماية الشاشة (OLED)" else "Anti Burn-in", modifier = Modifier.weight(1f), fontSize = 14.sp)
                    Switch(checked = antiBurn, onCheckedChange = { antiBurn = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (isAr) "ملء الشاشة تلقائياً" else "Auto Full-Screen", modifier = Modifier.weight(1f), fontSize = 14.sp)
                    Switch(checked = autoFull, onCheckedChange = { autoFull = it })
                }
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = TaktPurple),
                onClick = {
                    onSave(
                        settings.copy(
                            pomoDurationMinutes = pomoMin,
                            shortBreakMinutes = shortBreak,
                            longBreakMinutes = longBreak,
                            pomosPerLongBreak = perLong,
                            autoStartPomo = autoStart,
                            antiBurnInFocus = antiBurn,
                            autoFullScreenFocus = autoFull
                        )
                    )
                }
            ) { Text(if (isAr) "حفظ" else "Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isAr) "إلغاء" else "Cancel") }
        }
    )
}

@Composable
private fun FocusStepperRow(
    label: String,
    valueText: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), fontSize = 14.sp)
        IconButton(onClick = onMinus) { Icon(Icons.Default.Remove, null, modifier = Modifier.size(18.dp)) }
        Text(valueText, fontWeight = FontWeight.SemiBold, modifier = Modifier.widthIn(min = 38.dp), textAlign = TextAlign.Center)
        IconButton(onClick = onPlus) { Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp)) }
    }
}
