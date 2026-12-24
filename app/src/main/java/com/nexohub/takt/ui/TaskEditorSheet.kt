package com.nexohub.takt.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Redo
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexohub.takt.data.RepeatRule
import com.nexohub.takt.data.SubtaskItem
import com.nexohub.takt.data.TaktDates
import com.nexohub.takt.data.TaskItem
import com.nexohub.takt.data.TaskPriority
import com.nexohub.takt.ui.theme.ElectricViolet
import com.nexohub.takt.ui.theme.LavenderAccent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskEditorSheet(
    initialTask: TaskItem,
    isNewTask: Boolean,
    isAr: Boolean,
    is24Hour: Boolean,
    availableLists: List<String>,
    availableTags: List<String>,
    allTasks: List<TaskItem>,
    onCreateList: (String) -> Unit,
    onCreateTag: (String) -> Unit,
    onSave: (TaskItem) -> Unit,
    onDuplicate: (TaskItem) -> Unit,
    onDelete: (String) -> Unit,
    onStartFocus: (TaskItem) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf(initialTask.title) }
    var description by remember { mutableStateOf(initialTask.description) }
    var isChecklistMode by remember { mutableStateOf(initialTask.isChecklistMode) }
    var listName by remember { mutableStateOf(initialTask.listName) }
    var priority by remember { mutableStateOf(initialTask.priority) }
    var dueDateIso by remember { mutableStateOf(initialTask.dueDateIso) }
    var startMinutes by remember { mutableStateOf(initialTask.startMinutes) }
    var durationMinutes by remember { mutableIntStateOf(initialTask.durationMinutes.coerceAtLeast(15)) }
    var repeatRule by remember { mutableStateOf(initialTask.repeatRule) }
    val repeatDays = remember { mutableStateListOf<Int>().apply { addAll(initialTask.repeatDays) } }
    val selectedTags = remember { mutableStateListOf<String>().apply { addAll(initialTask.tags) } }
    val subtasks = remember { mutableStateListOf<SubtaskItem>().apply { addAll(initialTask.subtasks) } }
    var parentTaskId by remember { mutableStateOf(initialTask.parentTaskId) }
    var newSubtaskText by remember { mutableStateOf("") }

    // Undo / Redo for title + description
    val undoStack = remember { mutableStateListOf<Pair<String, String>>() }
    val redoStack = remember { mutableStateListOf<Pair<String, String>>() }

    var showMoveToDialog by remember { mutableStateOf(false) }
    var showDateDialog by remember { mutableStateOf(false) }
    var showTagDialog by remember { mutableStateOf(false) }
    var showPriorityMenu by remember { mutableStateOf(false) }
    var showParentPicker by remember { mutableStateOf(false) }

    fun snapshotForUndo() {
        undoStack.add(title to description)
        if (undoStack.size > 30) undoStack.removeAt(0)
        redoStack.clear()
    }

    fun buildCurrentTask(): TaskItem {
        val cleanTitle = title.trim().ifBlank { if (isAr) "مهمة جديدة" else "Untitled task" }
        return initialTask.copy(
            title = cleanTitle,
            description = description,
            isChecklistMode = isChecklistMode,
            listName = listName,
            priority = priority,
            dueDateIso = dueDateIso,
            startMinutes = startMinutes,
            durationMinutes = durationMinutes.coerceAtLeast(15),
            repeatRule = repeatRule,
            repeatDays = repeatDays.toList(),
            tags = selectedTags.toList(),
            subtasks = subtasks.toList(),
            parentTaskId = parentTaskId
        )
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // Top bar: List selector, Undo/Redo, Save
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ElectricViolet.copy(alpha = 0.14f),
                    modifier = Modifier.clickable { showMoveToDialog = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Folder,
                            contentDescription = "List",
                            tint = LavenderAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = listName,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    enabled = undoStack.isNotEmpty(),
                    onClick = {
                        if (undoStack.isNotEmpty()) {
                            redoStack.add(title to description)
                            val prev = undoStack.removeAt(undoStack.lastIndex)
                            title = prev.first
                            description = prev.second
                        }
                    }
                ) {
                    Icon(Icons.Outlined.Undo, contentDescription = "Undo", modifier = Modifier.size(20.dp))
                }
                IconButton(
                    enabled = redoStack.isNotEmpty(),
                    onClick = {
                        if (redoStack.isNotEmpty()) {
                            undoStack.add(title to description)
                            val next = redoStack.removeAt(redoStack.lastIndex)
                            title = next.first
                            description = next.second
                        }
                    }
                ) {
                    Icon(Icons.Outlined.Redo, contentDescription = "Redo", modifier = Modifier.size(20.dp))
                }
                Surface(
                    shape = CircleShape,
                    color = ElectricViolet,
                    modifier = Modifier
                        .size(36.dp)
                        .clickable { onSave(buildCurrentTask()) }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Outlined.Check,
                            contentDescription = "Save",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Date / Time / Repeat & Priority row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { showDateDialog = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.Event,
                            contentDescription = "Date",
                            tint = LavenderAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        val dateText = TaktDates.friendlyDateLabel(dueDateIso, isAr)
                        val timePart = startMinutes?.let {
                            " · " + TaktDates.formatMinutes(it, is24Hour) + " (${durationMinutes}m)"
                        } ?: ""
                        val repeatPart = if (repeatRule != RepeatRule.NONE) " ↻" else ""
                        Text(
                            text = "$dateText$timePart$repeatPart",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Box {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = priorityColor(priority).copy(alpha = 0.16f),
                        modifier = Modifier.clickable { showPriorityMenu = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Outlined.Flag,
                                contentDescription = "Priority",
                                tint = priorityColor(priority),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isAr) priority.labelAr.split(" ").first() else priority.labelEn.split(" ").first(),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = priorityColor(priority)
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = showPriorityMenu,
                        onDismissRequest = { showPriorityMenu = false }
                    ) {
                        TaskPriority.values().reversed().forEach { p ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (isAr) p.labelAr else p.labelEn,
                                        color = priorityColor(p),
                                        fontWeight = if (p == priority) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    priority = p
                                    showPriorityMenu = false
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Title input
            OutlinedTextField(
                value = title,
                onValueChange = {
                    snapshotForUndo()
                    title = it
                },
                label = { Text(if (isAr) "اسم المهمة" else "Task title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Description / Text Note input + Mode Toggle (Note vs Subtasks Checklist)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !isChecklistMode,
                    onClick = { isChecklistMode = false },
                    label = { Text(if (isAr) "نص" else "Note", fontSize = 12.sp) },
                    leadingIcon = { Icon(Icons.Outlined.Description, null, modifier = Modifier.size(16.dp)) }
                )
                FilterChip(
                    selected = isChecklistMode,
                    onClick = { isChecklistMode = true },
                    label = { Text(if (isAr) "مهام فرعية" else "Checklist", fontSize = 12.sp) },
                    leadingIcon = { Icon(Icons.Outlined.CheckBox, null, modifier = Modifier.size(16.dp)) }
                )
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = { showParentPicker = true }) {
                    Icon(Icons.Outlined.Link, null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    val pLabel = parentTaskId?.let { pid ->
                        allTasks.firstOrNull { it.id == pid }?.title?.take(10)
                    } ?: (if (isAr) "ربط أصل" else "Link parent")
                    Text(pLabel, fontSize = 11.sp)
                }
            }

            OutlinedTextField(
                value = description,
                onValueChange = {
                    snapshotForUndo()
                    description = it
                },
                label = { Text(if (isAr) "الوصف / ملاحظات" else "Description / notes") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Subtasks section (always accessible in checklist mode or when subtasks exist)
            if (isChecklistMode || subtasks.isNotEmpty()) {
                Text(
                    text = if (isAr) "المهام الفرعية (${subtasks.count { it.completed }}/${subtasks.size})"
                    else "Subtasks (${subtasks.count { it.completed }}/${subtasks.size})",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = LavenderAccent
                )
                Spacer(modifier = Modifier.height(4.dp))
                subtasks.forEachIndexed { idx, sub ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = sub.completed,
                            onCheckedChange = { checked ->
                                subtasks[idx] = sub.copy(completed = checked)
                            }
                        )
                        Text(
                            text = sub.title,
                            fontSize = 13.sp,
                            textDecoration = if (sub.completed) TextDecoration.LineThrough else TextDecoration.None,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { subtasks.removeAt(idx) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = "Remove", modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newSubtaskText,
                        onValueChange = { newSubtaskText = it },
                        placeholder = { Text(if (isAr) "أضف مهمة فرعية..." else "Add subtask...", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    IconButton(
                        onClick = {
                            if (newSubtaskText.isNotBlank()) {
                                subtasks.add(SubtaskItem(title = newSubtaskText.trim()))
                                newSubtaskText = ""
                            }
                        }
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = "Add subtask", tint = ElectricViolet)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Tags row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ElectricViolet.copy(alpha = 0.14f),
                    modifier = Modifier.clickable { showTagDialog = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Sell, null, tint = LavenderAccent, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isAr) "إضافة وسم" else "Add tag", fontSize = 12.sp, color = LavenderAccent)
                    }
                }
                selectedTags.forEach { tag ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, LavenderAccent.copy(alpha = 0.4f)),
                        modifier = Modifier.clickable { selectedTags.remove(tag) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("#$tag", fontSize = 12.sp)
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(Icons.Outlined.Close, null, modifier = Modifier.size(12.dp))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            Spacer(modifier = Modifier.height(6.dp))

            // Bottom quick actions: Start pomo, Duplicate, Delete, Close
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { onStartFocus(buildCurrentTask()) }) {
                    Icon(Icons.Outlined.Timer, null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isAr) "تركيز" else "Pomo", fontSize = 12.sp)
                }
                if (!isNewTask) {
                    TextButton(onClick = { onDuplicate(buildCurrentTask()) }) {
                        Icon(Icons.Outlined.ContentCopy, null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isAr) "نسخ" else "Duplicate", fontSize = 12.sp)
                    }
                    TextButton(onClick = { onDelete(initialTask.id) }) {
                        Icon(Icons.Outlined.Delete, null, tint = Color(0xFFEF4444), modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isAr) "حذف" else "Delete", fontSize = 12.sp, color = Color(0xFFEF4444))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(if (isAr) "إغلاق" else "Close", fontSize = 12.sp)
                }
            }
            Spacer(modifier = Modifier.height(18.dp))
        }
    }

    if (showMoveToDialog) {
        MoveToListDialog(
            lists = availableLists,
            currentList = listName,
            isAr = isAr,
            onSelect = { chosen ->
                listName = chosen
                showMoveToDialog = false
            },
            onCreateList = { created ->
                onCreateList(created)
                listName = created
                showMoveToDialog = false
            },
            onDismiss = { showMoveToDialog = false }
        )
    }

    if (showDateDialog) {
        DateTimeRepeatDialog(
            dueDateIso = dueDateIso,
            startMinutes = startMinutes,
            durationMinutes = durationMinutes,
            repeatRule = repeatRule,
            repeatDays = repeatDays.toList(),
            isAr = isAr,
            is24Hour = is24Hour,
            onApply = { d, s, dur, rep, rDays ->
                dueDateIso = d
                startMinutes = s
                durationMinutes = dur
                repeatRule = rep
                repeatDays.clear()
                repeatDays.addAll(rDays)
                showDateDialog = false
            },
            onDismiss = { showDateDialog = false }
        )
    }

    if (showTagDialog) {
        AddTagDialog(
            allTags = availableTags,
            initialSelected = selectedTags.toList(),
            isAr = isAr,
            onCreateTag = onCreateTag,
            onConfirm = { chosen ->
                selectedTags.clear()
                selectedTags.addAll(chosen)
                showTagDialog = false
            },
            onDismiss = { showTagDialog = false }
        )
    }

    if (showParentPicker) {
        AlertDialog(
            onDismissRequest = { showParentPicker = false },
            title = { Text(if (isAr) "ربط بمهمة أصل" else "Link parent task") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    TextButton(onClick = { parentTaskId = null; showParentPicker = false }) {
                        Text(if (isAr) "بدون ربط" else "None")
                    }
                    allTasks.filter { it.id != initialTask.id }.forEach { candidate ->
                        TextButton(onClick = { parentTaskId = candidate.id; showParentPicker = false }) {
                            Text(candidate.title)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showParentPicker = false }) {
                    Text(if (isAr) "إغلاق" else "Close")
                }
            }
        )
    }
}

@Composable
fun MoveToListDialog(
    lists: List<String>,
    currentList: String,
    isAr: Boolean,
    onSelect: (String) -> Unit,
    onCreateList: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = lists.filter { it.contains(query, ignoreCase = true) }
    val canCreate = query.trim().isNotBlank() && lists.none { it.equals(query.trim(), ignoreCase = true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isAr) "نقل إلى قائمة" else "Move to") },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(if (isAr) "بحث أو إنشاء قائمة..." else "Search or create list...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (canCreate) {
                    TextButton(onClick = { onCreateList(query.trim()) }) {
                        Text("+ Create \"${query.trim()}\"", color = LavenderAccent, fontWeight = FontWeight.Bold)
                    }
                }
                filtered.forEach { l ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(l) }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Folder, null, tint = LavenderAccent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = l,
                            fontWeight = if (l == currentList) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.weight(1f)
                        )
                        if (l == currentList) {
                            Icon(Icons.Outlined.Check, null, tint = ElectricViolet, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isAr) "إلغاء" else "Cancel")
            }
        }
    )
}

@Composable
fun AddTagDialog(
    allTags: List<String>,
    initialSelected: List<String>,
    isAr: Boolean,
    onCreateTag: (String) -> Unit,
    onConfirm: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val selected = remember { mutableStateListOf<String>().apply { addAll(initialSelected) } }
    val combined = remember(allTags, selected.size) { (allTags + selected).distinct() }
    val filtered = combined.filter { it.contains(query, ignoreCase = true) }
    val qTrim = query.trim()
    val canCreate = qTrim.isNotBlank() && combined.none { it.equals(qTrim, ignoreCase = true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isAr) "إضافة وسم" else "Add tag") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(if (isAr) "اكتب وسماً..." else "Input a tag") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (canCreate) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onCreateTag(qTrim)
                                if (qTrim !in selected) selected.add(qTrim)
                                query = ""
                            }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Add, null, tint = LavenderAccent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Create \"$qTrim\"",
                            color = LavenderAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                filtered.forEach { tag ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (tag in selected) selected.remove(tag) else selected.add(tag)
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = tag in selected,
                            onCheckedChange = { checked ->
                                if (checked && tag !in selected) selected.add(tag)
                                if (!checked) selected.remove(tag)
                            }
                        )
                        Text("#$tag", fontSize = 14.sp)
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isAr) "إلغاء" else "Cancel")
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selected.toList()) }) {
                Text(if (isAr) "موافق" else "Ok", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
fun DateTimeRepeatDialog(
    dueDateIso: String,
    startMinutes: Int?,
    durationMinutes: Int,
    repeatRule: RepeatRule,
    repeatDays: List<Int>,
    isAr: Boolean,
    is24Hour: Boolean,
    onApply: (String, Int?, Int, RepeatRule, List<Int>) -> Unit,
    onDismiss: () -> Unit
) {
    var date by remember { mutableStateOf(dueDateIso.ifBlank { TaktDates.todayIso() }) }
    var startMin by remember { mutableStateOf(startMinutes) }
    var durMin by remember { mutableIntStateOf(durationMinutes.coerceAtLeast(15)) }
    var rule by remember { mutableStateOf(repeatRule) }
    val customDays = remember { mutableStateListOf<Int>().apply { addAll(repeatDays) } }
    val dayLetters = listOf("S", "M", "T", "W", "T", "F", "S")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isAr) "التاريخ والوقت والتكرار" else "Date, Time & Repeat") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val presets = listOf(
                        (if (isAr) "اليوم" else "Today") to TaktDates.todayIso(),
                        (if (isAr) "غداً" else "Tomorrow") to TaktDates.offsetFromTodayIso(1),
                        (if (isAr) "2 أيام" else "2 days") to TaktDates.offsetFromTodayIso(2),
                        (if (isAr) "3 أيام" else "3 days") to TaktDates.offsetFromTodayIso(3)
                    )
                    presets.forEach { (label, iso) ->
                        FilterChip(
                            selected = date == iso,
                            onClick = { date = iso },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
                    FilterChip(
                        selected = date.isBlank(),
                        onClick = { date = ""; startMin = null },
                        label = { Text(if (isAr) "مسح" else "Clear", fontSize = 11.sp) }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Schedule, null, tint = LavenderAccent, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = startMin?.let { TaktDates.formatMinutes(it, is24Hour) } ?: (if (isAr) "بدون وقت" else "No time"),
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(onClick = {
                        val base = startMin ?: 540
                        startMin = (base - 30).coerceAtLeast(0)
                    }) { Text("-30m", fontSize = 11.sp) }
                    Spacer(modifier = Modifier.width(4.dp))
                    OutlinedButton(onClick = {
                        val base = startMin ?: 510
                        startMin = (base + 30).coerceAtMost(1410)
                    }) { Text("+30m", fontSize = 11.sp) }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Timer, null, tint = LavenderAccent, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isAr) "المدة: $durMin د" else "Duration: ${durMin}m",
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(onClick = { durMin = (durMin - 15).coerceAtLeast(15) }) {
                        Text("-15m", fontSize = 11.sp)
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    OutlinedButton(onClick = { durMin = (durMin + 15).coerceAtMost(480) }) {
                        Text("+15m", fontSize = 11.sp)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Repeat, null, tint = LavenderAccent, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isAr) "التكرار" else "Repeat", fontWeight = FontWeight.SemiBold)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RepeatRule.values().forEach { r ->
                        FilterChip(
                            selected = rule == r,
                            onClick = { rule = r },
                            label = { Text(if (isAr) r.labelAr else r.labelEn, fontSize = 11.sp) }
                        )
                    }
                }
                if (rule == RepeatRule.WEEKLY) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        dayLetters.forEachIndexed { idx, letter ->
                            val dayNum = idx + 1 // Sun = 1 .. Sat = 7
                            val active = dayNum in customDays
                            Surface(
                                shape = CircleShape,
                                color = if (active) ElectricViolet else MaterialTheme.colorScheme.background,
                                modifier = Modifier
                                    .size(30.dp)
                                    .clickable {
                                        if (active) customDays.remove(dayNum) else customDays.add(dayNum)
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        letter,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (active) Color.White else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isAr) "إلغاء" else "Cancel")
            }
        },
        confirmButton = {
            TextButton(onClick = { onApply(date, startMin, durMin, rule, customDays.toList()) }) {
                Text(if (isAr) "تطبيق" else "Apply", fontWeight = FontWeight.Bold)
            }
        }
    )
}
