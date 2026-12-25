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
    var durMin by remember { mutableIntStateOf(task.durationMinutes) }
    var reminder by remember { mutableStateOf(task.reminder) }
    var constantRem by remember { mutableStateOf(task.constantReminder) }
    var repeatRule by remember { mutableStateOf(task.repeatRule) }
    var repeatInterval by remember { mutableIntStateOf(task.repeatInterval) }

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
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (tab == 0) {
                    // Quick date chips
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            0 to (if (isAr) "اليوم" else "Today"),
                            1 to (if (isAr) "غداً" else "Tomorrow"),
                            7 to (if (isAr) "+7 أيام" else "+7d")
                        ).forEach { (off, label) ->
                            val target = TaktDates.offsetFromTodayIso(off)
                            FilterChip(
                                selected = dateIso == target,
                                onClick = { dateIso = target },
                                label = { Text(label) }
                            )
                        }
                    }

                    // 7-day strip preview with week number
                    if (settings.showWeekNumbers) {
                        Text(
                            "W${TaktDates.weekNumber(0, settings.startDayOfWeek)} • ${TaktDates.monthShortLabel(0, settings.startDayOfWeek)}",
                            fontSize = 12.sp,
                            color = TaktPurpleGlow
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TaktDates.weekDaysIso(0, settings.startDayOfWeek).forEach { iso ->
                            val sel = dateIso == iso
                            Column(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (sel) TaktPurple else Color.Transparent)
                                    .clickable { dateIso = iso }
                                    .padding(horizontal = 7.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(TaktDates.shortDayName(iso).take(1), fontSize = 10.sp, color = if (sel) Color.White else MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("${TaktDates.dayNumber(iso)}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (sel) Color.White else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }

                    // Reminder
                    Text(if (isAr) "التذكير" else "Reminder", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ReminderOption.values().forEach { opt ->
                            FilterChip(
                                selected = reminder == opt,
                                onClick = { reminder = opt },
                                label = { Text(if (isAr) opt.labelAr else opt.labelEn, fontSize = 11.sp) }
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (isAr) "تذكير مستمر (كل 5 د)" else "Constant Reminder", modifier = Modifier.weight(1f), fontSize = 13.sp)
                        Switch(checked = constantRem, onCheckedChange = { constantRem = it })
                    }

                    // Repeat
                    Text(if (isAr) "التكرار" else "Repeat", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RepeatRule.values().forEach { rr ->
                            FilterChip(
                                selected = repeatRule == rr,
                                onClick = { repeatRule = rr },
                                label = { Text(if (isAr) rr.labelAr else rr.labelEn, fontSize = 11.sp) }
                            )
                        }
                    }
                    if (repeatRule == RepeatRule.CUSTOM) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Every", fontSize = 13.sp)
                            IconButton(onClick = { if (repeatInterval > 1) repeatInterval-- }) { Icon(Icons.Default.Remove, null) }
                            Text("$repeatInterval", fontWeight = FontWeight.Bold)
                            IconButton(onClick = { repeatInterval++ }) { Icon(Icons.Default.Add, null) }
                            Text("day(s)", fontSize = 13.sp)
                        }
                    }
                } else {
                    // Simplified Duration Tab
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (isAr) "طوال اليوم" else "All day", modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        Switch(checked = isAllDay, onCheckedChange = { isAllDay = it })
                    }
                    if (!isAllDay) {
                        Text("${if (isAr) "البداية" else "Start"}: ${TaktDates.formatMinutes(startMin, is24h)}", fontWeight = FontWeight.Medium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { startMin = (startMin - 30 + 1440) % 1440 }) { Text("-30m") }
                            OutlinedButton(onClick = { startMin = (startMin + 30) % 1440 }) { Text("+30m") }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("${if (isAr) "المدة" else "Duration"}: ${durMin}m", fontWeight = FontWeight.Medium)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(15, 30, 45, 60, 90, 120).forEach { m ->
                                FilterChip(
                                    selected = durMin == m,
                                    onClick = { durMin = m },
                                    label = { Text("${m}m", fontSize = 11.sp) }
                                )
                            }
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
                            repeatInterval = repeatInterval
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
}
