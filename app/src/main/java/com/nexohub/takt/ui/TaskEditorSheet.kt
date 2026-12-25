package com.nexohub.takt.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexohub.takt.data.*
import com.nexohub.takt.ui.theme.TaktPurple
import com.nexohub.takt.ui.theme.TaktPurpleGlow
import java.util.Calendar
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskEditorSheet(
    initial: TaskItem,
    allLists: List<String>,
    allTags: List<String>,
    settings: TaktSettings,
    isNew: Boolean,
    onAddList: (String) -> Unit,
    onAddTag: (String) -> Unit,
    onSave: (TaskItem) -> Unit,
    onDelete: (TaskItem) -> Unit,
    onDuplicate: (TaskItem) -> Unit,
    onStartFocus: (TaskItem) -> Unit,
    onMoveTo: (TaskItem) -> Unit,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    val isAr = settings.language == "ar"
    val is24h = is24HourEffective(ctx, settings.timeFormat)

    var task by remember(initial.id) { mutableStateOf(initial) }
    var undoStack by remember { mutableStateOf(listOf<String>()) }
    var redoStack by remember { mutableStateOf(listOf<String>()) }

    var showOverflow by remember { mutableStateOf(false) }
    var showListMenu by remember { mutableStateOf(false) }
    var showFlagMenu by remember { mutableStateOf(false) }
    var showDateSheet by remember { mutableStateOf(false) }
    var showTagBar by remember { mutableStateOf(false) }
    var showRichBar by remember { mutableStateOf(false) }
    var tagInput by remember { mutableStateOf("") }
    var newSubtask by remember { mutableStateOf("") }

    fun updateTask(next: TaskItem) {
        task = next
        if (!isNew && next.title.isNotBlank()) onSave(next) // Auto-save for existing tasks
    }

    ModalBottomSheet(
        onDismissRequest = {
            if (task.title.isNotBlank()) onSave(task)
            onDismiss()
        },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Top bar: <- | Inbox v | ...
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    if (task.title.isNotBlank()) onSave(task)
                    onDismiss()
                }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }

                Box {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showListMenu = true }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(task.listName, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                    }
                    DropdownMenu(expanded = showListMenu, onDismissRequest = { showListMenu = false }) {
                        allLists.forEach { ln ->
                            DropdownMenuItem(
                                text = { Text(ln) },
                                onClick = {
                                    updateTask(task.copy(listName = ln))
                                    showListMenu = false
                                }
                            )
                        }
                    }
                }

                Spacer(Modifier.weight(1f))

                IconButton(onClick = { showTagBar = !showTagBar }) {
                    Icon(Icons.Default.Tag, contentDescription = "Tags", tint = if (showTagBar) TaktPurple else MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Box {
                    IconButton(onClick = { showOverflow = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "More")
                    }
                    DropdownMenu(expanded = showOverflow, onDismissRequest = { showOverflow = false }) {
                        // Top 3 quick actions row (Pin, Share, Won't Do, Delete)
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            IconButton(onClick = {
                                updateTask(task.copy(pinned = !task.pinned))
                                showOverflow = false
                            }) {
                                Icon(
                                    Icons.Default.PushPin,
                                    contentDescription = "Pin",
                                    tint = if (task.pinned) TaktPurple else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = {
                                sharePlainText(ctx, task.title, "${task.title}\n${task.description}".trim())
                                showOverflow = false
                            }) {
                                Icon(Icons.Default.Share, contentDescription = "Share")
                            }
                            IconButton(onClick = {
                                updateTask(task.copy(wontDo = !task.wontDo, completed = false))
                                showOverflow = false
                            }) {
                                Icon(Icons.Default.Block, contentDescription = "Won't Do")
                            }
                            IconButton(onClick = {
                                onDelete(task)
                                showOverflow = false
                                onDismiss()
                            }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = Color(0xFFEF4444))
                            }
                        }
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(if (isAr) "بدء التركيز (Pomo)" else "Start Focus (Pomo)") },
                            leadingIcon = { Icon(Icons.Default.Timer, null, tint = TaktPurple) },
                            onClick = {
                                if (task.title.isNotBlank()) onSave(task)
                                showOverflow = false
                                onStartFocus(task)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isAr) "نقل إلى..." else "Move to...") },
                            leadingIcon = { Icon(Icons.Default.DriveFileMove, null) },
                            onClick = {
                                showOverflow = false
                                onMoveTo(task)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isAr) "تحويل لقائمة مهام" else "Toggle Checklist Mode") },
                            leadingIcon = { Icon(Icons.Default.CheckBox, null) },
                            onClick = {
                                val nextChecklist = !task.isChecklistMode
                                if (nextChecklist && task.subtasks.isEmpty() && task.description.isNotBlank()) {
                                    val lines = task.description.lines().filter { it.isNotBlank() }
                                        .map { SubtaskItem(title = it.trim()) }
                                    updateTask(task.copy(isChecklistMode = true, subtasks = lines))
                                } else if (!nextChecklist && task.subtasks.isNotEmpty()) {
                                    val merged = task.subtasks.joinToString("\n") { it.title }
                                    updateTask(task.copy(isChecklistMode = false, description = merged))
                                } else {
                                    updateTask(task.copy(isChecklistMode = nextChecklist))
                                }
                                showOverflow = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isAr) "تكرار المهمة" else "Duplicate") },
                            leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                            onClick = {
                                showOverflow = false
                                onDuplicate(task)
                                onDismiss()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isAr) "حفظ وجديدة" else "Save & New") },
                            leadingIcon = { Icon(Icons.Default.AddCircleOutline, null) },
                            onClick = {
                                if (task.title.isNotBlank()) onSave(task)
                                task = TaskItem(title = "", listName = task.listName, dueDateIso = task.dueDateIso)
                                showOverflow = false
                            }
                        )
                    }
                }
            }

            // Meta row: [☐] Today, 25 Dec, 3:30am - 5:45am  ↻ Daily    ⚑ Flag
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val pColor = priorityColor(task.priority)
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (task.completed) TaktPurple else Color.Transparent)
                        .border(2.dp, if (task.completed) TaktPurple else pColor, RoundedCornerShape(6.dp))
                        .clickable { updateTask(task.copy(completed = !task.completed)) },
                    contentAlignment = Alignment.Center
                ) {
                    if (task.completed) Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(14.dp))
                }

                Spacer(Modifier.width(12.dp))

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showDateSheet = true }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val dateLabel = buildString {
                        append(TaktDates.friendlyDateLabel(task.dueDateIso, isAr, settings.countdownMode))
                        if (!task.isAllDay && task.startMinutes != null) {
                            append(", ")
                            append(TaktDates.formatMinutes(task.startMinutes!!, is24h))
                            append(" - ")
                            append(TaktDates.formatMinutes(task.startMinutes!! + task.durationMinutes, is24h))
                        }
                    }
                    Text(
                        dateLabel,
                        color = if (task.dueDateIso.isNotBlank()) TaktPurpleGlow else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    if (task.repeatRule != RepeatRule.NONE) {
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Default.Repeat, null, tint = TaktPurpleGlow, modifier = Modifier.size(14.dp))
                        Text(
                            if (isAr) task.repeatRule.labelAr else task.repeatRule.labelEn,
                            color = TaktPurpleGlow,
                            fontSize = 12.sp
                        )
                    }
                }

                Spacer(Modifier.weight(1f))

                Box {
                    IconButton(onClick = { showFlagMenu = true }) {
                        Icon(Icons.Default.Flag, contentDescription = "Priority", tint = pColor)
                    }
                    DropdownMenu(expanded = showFlagMenu, onDismissRequest = { showFlagMenu = false }) {
                        TaskPriority.values().forEach { pr ->
                            DropdownMenuItem(
                                text = { Text(if (isAr) pr.labelAr else pr.labelEn) },
                                leadingIcon = { Icon(Icons.Default.Flag, null, tint = priorityColor(pr)) },
                                onClick = {
                                    updateTask(
                                        task.copy(
                                            priority = pr,
                                            quadrant = TaktPrioritySync.priorityToQuadrant(pr)
                                        )
                                    )
                                    showFlagMenu = false
                                }
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

            // Scrollable Borderless Editor Body
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                BasicTextField(
                    value = task.title,
                    onValueChange = { updateTask(task.copy(title = it)) },
                    textStyle = TextStyle(
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = (22f * settings.fontSizeScale).sp,
                        fontWeight = FontWeight.Bold
                    ),
                    cursorBrush = SolidColor(TaktPurple),
                    decorationBox = { inner ->
                        if (task.title.isEmpty()) {
                            Text(
                                if (isAr) "عنوان المهمة..." else "What needs to be done?",
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                fontSize = (22f * settings.fontSizeScale).sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        inner()
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(10.dp))

                // Tags chips
                if (task.tags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        task.tags.forEach { tg ->
                            AssistChip(
                                onClick = { updateTask(task.copy(tags = task.tags - tg)) },
                                label = { Text("#$tg", fontSize = 12.sp) },
                                trailingIcon = { Icon(Icons.Default.Close, null, modifier = Modifier.size(14.dp)) }
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }

                // Focus time badge if any
                if (task.focusedMinutes > 0) {
                    Text(
                        "🍅 ${task.focusedMinutes}m focused",
                        color = TaktPurpleGlow,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }

                if (!task.isChecklistMode) {
                    BasicTextField(
                        value = task.description,
                        onValueChange = { next ->
                            undoStack = (undoStack + task.description).takeLast(15)
                            redoStack = emptyList()
                            updateTask(task.copy(description = next))
                        },
                        textStyle = TextStyle(
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.88f),
                            fontSize = (15f * settings.fontSizeScale).sp,
                            lineHeight = (22f * settings.fontSizeScale).sp
                        ),
                        cursorBrush = SolidColor(TaktPurple),
                        decorationBox = { inner ->
                            if (task.description.isEmpty()) {
                                Text(
                                    if (isAr) "أضف وصفاً..." else "Description...",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                    fontSize = 15.sp
                                )
                            }
                            inner()
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp)
                    )
                } else {
                    // Interactive Checklist Mode
                    task.subtasks.forEach { st ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = st.completed,
                                onCheckedChange = { checked ->
                                    val next = task.subtasks.map {
                                        if (it.id == st.id) it.copy(completed = checked) else it
                                    }
                                    updateTask(task.copy(subtasks = next))
                                }
                            )
                            Text(
                                st.title,
                                modifier = Modifier.weight(1f),
                                textDecoration = if (st.completed) TextDecoration.LineThrough else TextDecoration.None
                            )
                            IconButton(onClick = {
                                updateTask(task.copy(subtasks = task.subtasks.filterNot { it.id == st.id }))
                            }) {
                                Icon(Icons.Default.Close, null, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = newSubtask,
                            onValueChange = { newSubtask = it },
                            placeholder = { Text(if (isAr) "خطوة جديدة..." else "Add checklist item...") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = {
                            if (newSubtask.isNotBlank()) {
                                updateTask(task.copy(subtasks = task.subtasks + SubtaskItem(title = newSubtask.trim())))
                                newSubtask = ""
                            }
                        }) {
                            Icon(Icons.Default.Add, null, tint = TaktPurple)
                        }
                    }
                }
            }

            // Inline tag picker above toolbar
            if (showTagBar) {
                Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        val suggestions = allTags.filter { it.contains(tagInput, ignoreCase = true) && it !in task.tags }
                        if (suggestions.isNotEmpty()) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                suggestions.forEach { sg ->
                                    SuggestionChip(
                                        onClick = {
                                            updateTask(task.copy(tags = (task.tags + sg).distinct()))
                                            tagInput = ""
                                        },
                                        label = { Text("#$sg") }
                                    )
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = tagInput,
                                onValueChange = { tagInput = it },
                                placeholder = { Text(if (isAr) "أدخل وسماً..." else "Input a tag...") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(6.dp))
                            IconButton(onClick = {
                                val clean = tagInput.trim().removePrefix("#")
                                if (clean.isNotBlank()) {
                                    onAddTag(clean)
                                    updateTask(task.copy(tags = (task.tags + clean).distinct()))
                                    tagInput = ""
                                }
                            }) {
                                Icon(Icons.Default.AddCircle, null, tint = TaktPurple)
                            }
                        }
                    }
                }
            }

            // Simplified Rich Text Toolbar (B, Highlight, Checkbox, Bullet, Numbered, Timestamp, Undo/Redo)
            if (showRichBar) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { updateTask(task.copy(description = task.description + "**bold**")) }) {
                        Text("B", fontWeight = FontWeight.ExtraBold)
                    }
                    TextButton(onClick = { updateTask(task.copy(description = task.description + "==highlight==")) }) {
                        Text("H", color = Color(0xFFF59E0B), fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = { updateTask(task.copy(isChecklistMode = !task.isChecklistMode)) }) {
                        Icon(Icons.Default.CheckBox, contentDescription = "Checklist", modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = { updateTask(task.copy(description = task.description + "\n• ")) }) {
                        Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = "Bullet", modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = { updateTask(task.copy(description = task.description + "\n1. ")) }) {
                        Icon(Icons.Default.FormatListNumbered, contentDescription = "Numbered", modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = { updateTask(task.copy(description = task.description + " [${TaktDates.nowTimestampLabel()}] ")) }) {
                        Icon(Icons.Default.Schedule, contentDescription = "Timestamp", modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = {
                        if (undoStack.isNotEmpty()) {
                            val prev = undoStack.last()
                            redoStack = redoStack + task.description
                            undoStack = undoStack.dropLast(1)
                            updateTask(task.copy(description = prev))
                        }
                    }) {
                        Icon(Icons.Default.Undo, contentDescription = "Undo", modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = {
                        if (redoStack.isNotEmpty()) {
                            val next = redoStack.last()
                            undoStack = undoStack + task.description
                            redoStack = redoStack.dropLast(1)
                            updateTask(task.copy(description = next))
                        }
                    }) {
                        Icon(Icons.Default.Redo, contentDescription = "Redo", modifier = Modifier.size(20.dp))
                    }
                }
            }

            // Bottom micro toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { showRichBar = !showRichBar }) {
                    Text("A", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = if (showRichBar) TaktPurple else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { updateTask(task.copy(isChecklistMode = !task.isChecklistMode)) }) {
                    Icon(Icons.Default.CheckBox, contentDescription = "Checklist")
                }
                IconButton(onClick = { showDateSheet = true }) {
                    Icon(Icons.Default.CalendarToday, contentDescription = "Date")
                }
                Spacer(Modifier.weight(1f))
                if (isNew) {
                    Button(
                        onClick = {
                            if (task.title.isNotBlank()) onSave(task)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TaktPurple)
                    ) {
                        Text(if (isAr) "إضافة" else "Add")
                    }
                }
            }
        }
    }

    if (showDateSheet) {
        DateDurationSheet(
            task = task,
            settings = settings,
            is24h = is24h,
            onApply = { updated ->
                updateTask(updated)
                showDateSheet = false
            },
            onDismiss = { showDateSheet = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DateDurationSheet(
    task: TaskItem,
    settings: TaktSettings,
    is24h: Boolean,
    onApply: (TaskItem) -> Unit,
    onDismiss: () -> Unit
) {
    val isAr = settings.language == "ar"
    var tab by remember { mutableIntStateOf(0) } // 0=Date, 1=Duration
    var dateIso by remember { mutableStateOf(task.dueDateIso.ifBlank { TaktDates.todayIso() }) }
    var isAllDay by remember { mutableStateOf(task.isAllDay) }
    var startMin by remember { mutableIntStateOf(task.startMinutes ?: 9 * 60) }
    var durMin by remember { mutableIntStateOf(task.durationMinutes.coerceIn(15, 360)) }
    var reminder by remember { mutableStateOf(task.reminder) }
    var constantRem by remember { mutableStateOf(task.constantReminder) }
    var repeatRule by remember { mutableStateOf(task.repeatRule) }
    var repeatInterval by remember { mutableIntStateOf(task.repeatInterval.coerceAtLeast(1)) }
    var repeatDays by remember { mutableStateOf(task.repeatDays.toSet()) }
    var repeatEndCount by remember { mutableIntStateOf(task.repeatEndCount) }
    var repeatEndIso by remember { mutableStateOf(task.repeatEndIso) }

    var monthOffset by remember { mutableIntStateOf(0) }
    var showReminderMenu by remember { mutableStateOf(false) }
    var showRepeatMenu by remember { mutableStateOf(false) }
    var showCustomRepeatDialog by remember { mutableStateOf(false) }
    var showRepeatEndsDialog by remember { mutableStateOf(false) }

    // Month calendar grid helper (Gregorian ONLY, Calendar API 24+)
    val monthCal = remember(monthOffset) {
        TaktDates.todayCalendar().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, monthOffset)
        }
    }
    val monthTitle = remember(monthCal) {
        val mName = monthCal.getDisplayName(Calendar.MONTH, Calendar.LONG, Locale.US) ?: "Month"
        "$mName ${monthCal.get(Calendar.YEAR)}"
    }
    val daysInMonth = monthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val firstDayOfWeekIdx = (monthCal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY + 7) % 7
    val todayIso = TaktDates.todayIso()

    val repeatSummary: String = remember(repeatRule, repeatInterval, repeatDays, isAr) {
        when (repeatRule) {
            RepeatRule.CUSTOM -> {
                when {
                    repeatDays == setOf(1, 7) -> "Every Weekend"
                    repeatDays == setOf(2, 3, 4, 5, 6) -> "Every Weekday"
                    repeatDays.isNotEmpty() -> {
                        val names = listOf(1 to "Sun", 2 to "Mon", 3 to "Tue", 4 to "Wed", 5 to "Thu", 6 to "Fri", 7 to "Sat")
                        "Every " + names.filter { it.first in repeatDays }.joinToString(", ") { it.second }
                    }
                    else -> "Every $repeatInterval day(s)"
                }
            }
            else -> if (isAr) repeatRule.labelAr else repeatRule.labelEn
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(if (isAr) "التاريخ" else "Date") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(if (isAr) "المدة" else "Duration") })
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (tab == 0) {
                    // 4 quick icon shortcut pills
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        val nextMonCal = TaktDates.todayCalendar().apply {
                            val diff = ((Calendar.MONDAY - get(Calendar.DAY_OF_WEEK) + 7) % 7).let { if (it == 0) 7 else it }
                            add(Calendar.DAY_OF_MONTH, diff)
                        }
                        val nextMonIso = TaktDates.toIso(nextMonCal)
                        val shortcuts = listOf(
                            Triple(TaktDates.todayIso(), "Today", Icons.Default.Today),
                            Triple(TaktDates.offsetFromTodayIso(1), "Tomorrow", Icons.Default.WbSunny),
                            Triple(nextMonIso, "Next Mon", Icons.Default.Event),
                            Triple(TaktDates.todayIso(), "Evening", Icons.Default.NightsStay)
                        )
                        shortcuts.forEach { (iso, lbl, ico) ->
                            val isEvening = lbl == "Evening"
                            val selected = dateIso == iso && (!isEvening || (!isAllDay && startMin == 18 * 60))
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) TaktPurple.copy(alpha = 0.22f) else Color.Transparent)
                                    .clickable {
                                        dateIso = iso
                                        if (isEvening) {
                                            isAllDay = false
                                            startMin = 18 * 60
                                        }
                                    }
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(ico, null, tint = if (selected) TaktPurpleGlow else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.height(2.dp))
                                Text(lbl, fontSize = 10.sp, color = if (selected) TaktPurpleGlow else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }

                    // Month header with < > arrows
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(monthTitle, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        IconButton(modifier = Modifier.size(30.dp), onClick = { monthOffset-- }) {
                            Icon(Icons.Default.ChevronLeft, null)
                        }
                        IconButton(modifier = Modifier.size(30.dp), onClick = { monthOffset++ }) {
                            Icon(Icons.Default.ChevronRight, null)
                        }
                    }

                    // Weekday headers
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        listOf("S", "M", "T", "W", "T", "F", "S").forEach { d ->
                            Text(d, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        }
                    }

                    // Full month grid with optional week numbers
                    val totalCells = firstDayOfWeekIdx + daysInMonth
                    val numRows = (totalCells + 6) / 7
                    for (r in 0 until numRows) {
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            for (c in 0 until 7) {
                                val cellIdx = r * 7 + c
                                val dayNum = cellIdx - firstDayOfWeekIdx + 1
                                if (dayNum in 1..daysInMonth) {
                                    val cellCal = (monthCal.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, dayNum) }
                                    val cellIso = TaktDates.toIso(cellCal)
                                    val sel = cellIso == dateIso
                                    val isToday = cellIso == todayIso
                                    val wkNum = cellCal.get(Calendar.WEEK_OF_YEAR)
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(CircleShape)
                                            .background(if (sel) TaktPurple else Color.Transparent)
                                            .clickable { dateIso = cellIso }
                                            .padding(vertical = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            "$dayNum",
                                            fontSize = 12.sp,
                                            fontWeight = if (sel || isToday) FontWeight.Bold else FontWeight.Normal,
                                            color = when {
                                                sel -> Color.White
                                                isToday -> TaktPurpleGlow
                                                else -> MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                        if (settings.showWeekNumbers && c == 0) {
                                            Text("W$wkNum", fontSize = 7.sp, color = if (sel) Color.White.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                } else {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    Divider(color = MaterialTheme.colorScheme.surfaceVariant)

                    // Time row with quick clear ×
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable {
                            isAllDay = !isAllDay
                            if (!isAllDay && startMin == 0) startMin = 9 * 60
                        }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Schedule, null, tint = if (!isAllDay) TaktPurpleGlow else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(if (isAr) "الوقت" else "Time", modifier = Modifier.weight(1f), fontSize = 13.sp)
                        Text(if (isAllDay) "None" else TaktDates.formatMinutes(startMin, is24h), fontSize = 13.sp, color = if (isAllDay) MaterialTheme.colorScheme.onSurfaceVariant else TaktPurpleGlow)
                        if (!isAllDay) {
                            IconButton(modifier = Modifier.size(26.dp), onClick = { isAllDay = true }) {
                                Icon(Icons.Default.Close, null, modifier = Modifier.size(14.dp))
                            }
                        }
                    }

                    // Reminder row with dropdown & clear ×
                    Box {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { showReminderMenu = true }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.NotificationsNone, null, tint = if (reminder != ReminderOption.NONE) TaktPurpleGlow else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(if (isAr) "التذكير" else "Reminder", modifier = Modifier.weight(1f), fontSize = 13.sp)
                            Text(if (isAr) reminder.labelAr else reminder.labelEn, fontSize = 13.sp, color = if (reminder != ReminderOption.NONE) TaktPurpleGlow else MaterialTheme.colorScheme.onSurfaceVariant)
                            if (reminder != ReminderOption.NONE) {
                                IconButton(modifier = Modifier.size(26.dp), onClick = { reminder = ReminderOption.NONE }) {
                                    Icon(Icons.Default.Close, null, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                        DropdownMenu(expanded = showReminderMenu, onDismissRequest = { showReminderMenu = false }) {
                            ReminderOption.values().forEach { opt ->
                                DropdownMenuItem(
                                    text = { Text(if (isAr) opt.labelAr else opt.labelEn) },
                                    onClick = { reminder = opt; showReminderMenu = false }
                                )
                            }
                        }
                    }

                    // Repeat row with dropdown & clear ×
                    Box {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { showRepeatMenu = true }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Repeat, null, tint = if (repeatRule != RepeatRule.NONE) TaktPurpleGlow else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(if (isAr) "التكرار" else "Repeat", modifier = Modifier.weight(1f), fontSize = 13.sp)
                            Text(repeatSummary, fontSize = 12.sp, color = if (repeatRule != RepeatRule.NONE) TaktPurpleGlow else MaterialTheme.colorScheme.onSurfaceVariant)
                            if (repeatRule != RepeatRule.NONE) {
                                IconButton(modifier = Modifier.size(26.dp), onClick = { repeatRule = RepeatRule.NONE; repeatDays = emptySet() }) {
                                    Icon(Icons.Default.Close, null, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                        DropdownMenu(expanded = showRepeatMenu, onDismissRequest = { showRepeatMenu = false }) {
                            RepeatRule.values().forEach { rr ->
                                DropdownMenuItem(
                                    text = { Text(if (isAr) rr.labelAr else rr.labelEn) },
                                    onClick = {
                                        repeatRule = rr
                                        showRepeatMenu = false
                                        if (rr == RepeatRule.CUSTOM) showCustomRepeatDialog = true
                                    }
                                )
                            }
                        }
                    }
                } else {
                    // Upgraded Duration Tab
                    val endMin = (startMin + durMin) % 1440
                    val durLabel = if (durMin >= 60) {
                        val h = durMin / 60; val m = durMin % 60
                        if (m == 0) "${h} hr" else "${h} hr ${m}m"
                    } else "${durMin}m"

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text(if (isAr) "التاريخ" else "Date", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(TaktDates.friendlyDateLabel(dateIso, isAr, settings.countdownMode), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(if (isAr) "الوقت والمدة" else "Time", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                if (isAllDay) "All day" else "${TaktDates.formatMinutes(startMin, is24h)} - ${TaktDates.formatMinutes(endMin, is24h)}",
                                fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TaktPurpleGlow
                            )
                            if (!isAllDay) Text("Duration: $durLabel", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (isAr) "طوال اليوم" else "All day", modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Switch(checked = isAllDay, onCheckedChange = { isAllDay = it })
                    }

                    if (!isAllDay) {
                        // Visual interactive timeline bar preview + sliders
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = TaktPurple.copy(alpha = 0.25f),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    "${TaktDates.formatMinutes(startMin, is24h)} → ${TaktDates.formatMinutes(endMin, is24h)} ($durLabel)",
                                    fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White
                                )
                                Text("Start Time", fontSize = 10.sp, color = Color(0xFFC4B5FD))
                                Slider(
                                    value = startMin.toFloat(),
                                    onValueChange = { startMin = ((it.toInt() / 15) * 15).coerceIn(0, 1425) },
                                    valueRange = 0f..1425f,
                                    colors = SliderDefaults.colors(thumbColor = TaktPurpleGlow, activeTrackColor = TaktPurple)
                                )
                                Text("Duration", fontSize = 10.sp, color = Color(0xFFC4B5FD))
                                Slider(
                                    value = durMin.toFloat(),
                                    onValueChange = { durMin = ((it.toInt() / 15) * 15).coerceIn(15, 360) },
                                    valueRange = 15f..360f,
                                    colors = SliderDefaults.colors(thumbColor = TaktPurpleGlow, activeTrackColor = TaktPurple)
                                )
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(15, 30, 45, 60, 90, 120, 180).forEach { m ->
                                FilterChip(
                                    selected = durMin == m,
                                    onClick = { durMin = m },
                                    label = { Text(if (m >= 60) "${m / 60}h${if (m % 60 > 0) "${m % 60}" else ""}" else "${m}m", fontSize = 11.sp) }
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (isAr) "تذكير مستمر (كل 5 د)" else "Constant Reminder", modifier = Modifier.weight(1f), fontSize = 13.sp)
                        Switch(checked = constantRem, onCheckedChange = { constantRem = it })
                    }

                    if (repeatRule != RepeatRule.NONE) {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { showRepeatEndsDialog = true }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (isAr) "نهاية التكرار" else "Repeat Ends", modifier = Modifier.weight(1f), fontSize = 13.sp)
                            val endsText = when {
                                repeatEndCount > 0 -> "After $repeatEndCount times"
                                repeatEndIso.isNotBlank() -> repeatEndIso
                                else -> "Endlessly"
                            }
                            Text(endsText, fontSize = 12.sp, color = TaktPurpleGlow)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onApply(
                        task.copy(
                            dueDateIso = dateIso,
                            isAllDay = isAllDay,
                            startMinutes = if (isAllDay) null else startMin,
                            durationMinutes = durMin,
                            reminder = reminder,
                            constantReminder = constantRem,
                            repeatRule = repeatRule,
                            repeatInterval = repeatInterval,
                            repeatDays = repeatDays.sorted(),
                            repeatEndIso = repeatEndIso,
                            repeatEndCount = repeatEndCount
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = TaktPurple)
            ) { Text(if (isAr) "تطبيق" else "Apply") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isAr) "إلغاء" else "Cancel") }
        }
    )

    if (showCustomRepeatDialog) {
        AlertDialog(
            onDismissRequest = { showCustomRepeatDialog = false },
            title = { Text("Custom Repeat", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Every")
                        IconButton(onClick = { if (repeatInterval > 1) repeatInterval-- }) { Icon(Icons.Default.Remove, null) }
                        Text("$repeatInterval", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        IconButton(onClick = { repeatInterval++ }) { Icon(Icons.Default.Add, null) }
                        Text("week / day(s)")
                    }
                    Text(repeatSummary, color = TaktPurpleGlow, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(1 to "Sun", 2 to "Mon", 3 to "Tue", 4 to "Wed", 5 to "Thu", 6 to "Fri", 7 to "Sat").forEach { (id, lbl) ->
                            val picked = id in repeatDays
                            FilterChip(
                                selected = picked,
                                onClick = { repeatDays = if (picked) repeatDays - id else repeatDays + id },
                                label = { Text(lbl, fontSize = 11.sp) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showCustomRepeatDialog = false }, colors = ButtonDefaults.buttonColors(containerColor = TaktPurple)) { Text("Done") }
            }
        )
    }

    if (showRepeatEndsDialog) {
        AlertDialog(
            onDismissRequest = { showRepeatEndsDialog = false },
            title = { Text("Repeat Ends") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = repeatEndCount == 0 && repeatEndIso.isBlank(),
                        onClick = { repeatEndCount = 0; repeatEndIso = "" },
                        label = { Text("Endlessly") }
                    )
                    FilterChip(
                        selected = repeatEndCount == 10,
                        onClick = { repeatEndCount = 10; repeatEndIso = "" },
                        label = { Text("After 10 occurrences") }
                    )
                    FilterChip(
                        selected = repeatEndCount == 30,
                        onClick = { repeatEndCount = 30; repeatEndIso = "" },
                        label = { Text("After 30 occurrences") }
                    )
                    FilterChip(
                        selected = repeatEndIso.isNotBlank(),
                        onClick = { repeatEndIso = TaktDates.offsetFromTodayIso(90); repeatEndCount = 0 },
                        label = { Text("End in 90 days (${TaktDates.offsetFromTodayIso(90)})") }
                    )
                }
            },
            confirmButton = {
                Button(onClick = { showRepeatEndsDialog = false }, colors = ButtonDefaults.buttonColors(containerColor = TaktPurple)) { Text("OK") }
            }
        )
    }
}
