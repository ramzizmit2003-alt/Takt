package com.nexohub.takt.ui

import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexohub.takt.data.AppTab
import com.nexohub.takt.data.Quadrant
import com.nexohub.takt.data.SoundTone
import com.nexohub.takt.data.TaktDates
import com.nexohub.takt.data.TaktRepository
import com.nexohub.takt.data.TaktState
import com.nexohub.takt.data.TaskItem
import com.nexohub.takt.data.TaskPriority
import com.nexohub.takt.data.ThemeMode
import com.nexohub.takt.data.UserProfile
import com.nexohub.takt.ui.theme.AmberWarn
import com.nexohub.takt.ui.theme.ElectricViolet
import com.nexohub.takt.ui.theme.EmeraldOk
import com.nexohub.takt.ui.theme.LavenderAccent
import com.nexohub.takt.ui.theme.SkyInfo
import com.nexohub.takt.widget.TaktWidgetProvider
import kotlinx.coroutines.delay
import java.util.Locale
import java.util.UUID

@Composable
fun TaktApp(
    repository: TaktRepository,
    openQuickAddOnLaunch: Boolean = false,
    onQuickAddConsumed: () -> Unit = {},
    onThemeModeChanged: (ThemeMode) -> Unit = {}
) {
    val context = LocalContext.current
    val is24Hour = remember(context) { DateFormat.is24HourFormat(context) }

    var state by remember { mutableStateOf(repository.loadState()) }
    val isAr = state.settings.language == "ar"

    val orderedVisibleTabs = remember(state.settings.tabOrder, state.settings.visibleTabs) {
        val visible = state.settings.visibleTabs.toSet()
        state.settings.tabOrder.filter { it in visible }.ifEmpty { listOf(AppTab.TASKS) }
    }
    var activeTab by remember { mutableStateOf(orderedVisibleTabs.first()) }
    if (activeTab !in orderedVisibleTabs) {
        activeTab = orderedVisibleTabs.first()
    }

    var editingTask by remember { mutableStateOf<TaskItem?>(null) }
    var editingIsNew by remember { mutableStateOf(false) }
    var showHabitGallery by remember { mutableStateOf(false) }
    var showMatrixQuickAdd by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var focusedTaskTitle by remember { mutableStateOf<String?>(null) }
    var showMoreTabsMenu by remember { mutableStateOf(false) }

    // Multi-select state for Tasks screen (long-press)
    val selectedTaskIds = remember { mutableStateListOf<String>() }
    var showBulkMoveDialog by remember { mutableStateOf(false) }

    fun updateState(transform: (TaktState) -> TaktState) {
        val next = transform(state)
        state = next
        repository.saveState(next)
        TaktWidgetProvider.refreshAll(context)
    }

    // Handle widget "+" quick-add deep link
    LaunchedEffect(openQuickAddOnLaunch) {
        if (openQuickAddOnLaunch) {
            activeTab = AppTab.TASKS
            editingIsNew = true
            editingTask = TaskItem(title = "", dueDateIso = TaktDates.todayIso())
            onQuickAddConsumed()
        }
    }

    val directBarTabs = orderedVisibleTabs.take(if (orderedVisibleTabs.size > 5) 4 else orderedVisibleTabs.size)
    val overflowTabs = if (orderedVisibleTabs.size > 5) orderedVisibleTabs.drop(4) else emptyList()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TaktTopBar(
                themeMode = state.settings.themeMode,
                onCycleTheme = {
                    val nextMode = when (state.settings.themeMode) {
                        ThemeMode.SYSTEM -> ThemeMode.LIGHT
                        ThemeMode.LIGHT -> ThemeMode.DARK
                        ThemeMode.DARK -> ThemeMode.SYSTEM
                    }
                    updateState { it.copy(settings = it.settings.copy(themeMode = nextMode)) }
                    onThemeModeChanged(nextMode)
                },
                onOpenSettings = { showSettings = true }
            )
        },
        floatingActionButton = {
            if (selectedTaskIds.isEmpty() && activeTab != AppTab.FOCUS && activeTab != AppTab.WEEK) {
                FloatingActionButton(
                    onClick = {
                        when (activeTab) {
                            AppTab.TASKS -> {
                                editingIsNew = true
                                editingTask = TaskItem(title = "", dueDateIso = TaktDates.todayIso())
                            }
                            AppTab.HABITS -> showHabitGallery = true
                            AppTab.MATRIX -> showMatrixQuickAdd = true
                            else -> Unit
                        }
                    },
                    containerColor = ElectricViolet,
                    contentColor = Color.White,
                    shape = CircleShape
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "Add")
                }
            }
        },
        bottomBar = {
            if (selectedTaskIds.isNotEmpty() && activeTab == AppTab.TASKS) {
                // Multi-select bottom action bar (Move, Duplicate, Delete, Clear)
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 6.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${selectedTaskIds.size}",
                            fontWeight = FontWeight.Bold,
                            color = LavenderAccent
                        )
                        TextButton(onClick = { showBulkMoveDialog = true }) {
                            Icon(Icons.Outlined.DriveFileMove, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isAr) "نقل" else "Move", fontSize = 12.sp)
                        }
                        TextButton(onClick = {
                            val ids = selectedTaskIds.toSet()
                            val clones = state.tasks.filter { it.id in ids }.map {
                                it.copy(id = UUID.randomUUID().toString(), completed = false)
                            }
                            updateState { it.copy(tasks = it.tasks + clones) }
                            selectedTaskIds.clear()
                        }) {
                            Icon(Icons.Outlined.ContentCopy, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isAr) "نسخ" else "Copy", fontSize = 12.sp)
                        }
                        TextButton(onClick = {
                            val ids = selectedTaskIds.toSet()
                            updateState { it.copy(tasks = it.tasks.filterNot { t -> t.id in ids }) }
                            selectedTaskIds.clear()
                        }) {
                            Icon(Icons.Outlined.Delete, null, tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isAr) "حذف" else "Delete", color = Color(0xFFEF4444), fontSize = 12.sp)
                        }
                        IconButton(onClick = { selectedTaskIds.clear() }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Clear")
                        }
                    }
                }
            } else {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    directBarTabs.forEach { tab ->
                        val selected = activeTab == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { activeTab = tab },
                            icon = {
                                val tint = if (selected) ElectricViolet else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                                when (tab) {
                                    AppTab.TASKS -> Icon(Icons.Outlined.CheckBox, contentDescription = tab.labelEn, tint = tint)
                                    AppTab.MATRIX -> Icon(Icons.Outlined.GridView, contentDescription = tab.labelEn, tint = tint)
                                    AppTab.WEEK -> DynamicCalendarIcon(dayNumber = TaktDates.dayOfMonthToday(), tint = tint)
                                    AppTab.FOCUS -> Icon(Icons.Outlined.Timer, contentDescription = tab.labelEn, tint = tint)
                                    AppTab.HABITS -> Icon(Icons.Outlined.LocalFireDepartment, contentDescription = tab.labelEn, tint = tint)
                                }
                            },
                            label = {
                                Text(
                                    text = if (isAr) tab.labelAr else tab.labelEn,
                                    fontSize = 11.sp,
                                    maxLines = 1
                                )
                            }
                        )
                    }
                    if (overflowTabs.isNotEmpty()) {
                        NavigationBarItem(
                            selected = activeTab in overflowTabs,
                            onClick = { showMoreTabsMenu = true },
                            icon = {
                                Box {
                                    Icon(Icons.Outlined.MoreHoriz, contentDescription = "More")
                                    DropdownMenu(
                                        expanded = showMoreTabsMenu,
                                        onDismissRequest = { showMoreTabsMenu = false }
                                    ) {
                                        overflowTabs.forEach { tab ->
                                            DropdownMenuItem(
                                                text = { Text(if (isAr) tab.labelAr else tab.labelEn) },
                                                onClick = {
                                                    activeTab = tab
                                                    showMoreTabsMenu = false
                                                }
                                            )
                                        }
                                    }
                                }
                            },
                            label = { Text(if (isAr) "المزيد" else "More", fontSize = 11.sp) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (activeTab) {
                AppTab.TASKS -> TasksScreen(
                    tasks = state.tasks,
                    isAr = isAr,
                    is24Hour = is24Hour,
                    selectedIds = selectedTaskIds.toSet(),
                    onToggleComplete = { taskId ->
                        playSoundTone(state.settings.soundTone)
                        updateState { s ->
                            s.copy(
                                tasks = s.tasks.map { t ->
                                    if (t.id == taskId) {
                                        val nextDone = !t.completed
                                        t.copy(
                                            completed = nextDone,
                                            subtasks = t.subtasks.map { sub -> sub.copy(completed = nextDone) }
                                        )
                                    } else t
                                }
                            )
                        }
                    },
                    onTapTask = { task ->
                        if (selectedTaskIds.isNotEmpty()) {
                            if (task.id in selectedTaskIds) selectedTaskIds.remove(task.id)
                            else selectedTaskIds.add(task.id)
                        } else {
                            editingIsNew = false
                            editingTask = task
                        }
                    },
                    onLongPressTask = { task ->
                        if (task.id !in selectedTaskIds) selectedTaskIds.add(task.id)
                    }
                )

                AppTab.MATRIX -> MatrixScreen(
                    tasks = state.tasks,
                    isAr = isAr,
                    onMoveQuadrant = { taskId, q ->
                        updateState { s ->
                            s.copy(tasks = s.tasks.map { if (it.id == taskId) it.copy(quadrant = q) else it })
                        }
                    },
                    onToggleComplete = { taskId ->
                        playSoundTone(state.settings.soundTone)
                        updateState { s ->
                            s.copy(tasks = s.tasks.map { if (it.id == taskId) it.copy(completed = !it.completed) else it })
                        }
                    },
                    onEditTask = { task ->
                        editingIsNew = false
                        editingTask = task
                    }
                )

                AppTab.WEEK -> WeekCalendarScreen(
                    tasks = state.tasks,
                    availableLists = state.lists,
                    availableTags = state.tags,
                    isAr = isAr,
                    is24Hour = is24Hour,
                    onCreateAtSlot = { dateIso, startMin ->
                        editingIsNew = true
                        editingTask = TaskItem(
                            title = "",
                            dueDateIso = dateIso,
                            startMinutes = startMin,
                            durationMinutes = 60
                        )
                    },
                    onEditTask = { task ->
                        editingIsNew = false
                        editingTask = task
                    },
                    onUpdateTaskSchedule = { id, dIso, sMin, dur ->
                        updateState { s ->
                            s.copy(
                                tasks = s.tasks.map { t ->
                                    if (t.id == id) t.copy(dueDateIso = dIso, startMinutes = sMin, durationMinutes = dur)
                                    else t
                                }
                            )
                        }
                    }
                )

                AppTab.FOCUS -> FocusScreen(
                    linkedTaskTitle = focusedTaskTitle,
                    soundTone = state.settings.soundTone,
                    isAr = isAr
                )

                AppTab.HABITS -> HabitsScreen(
                    habits = state.habits,
                    isAr = isAr,
                    onToggleHabitDate = { habitId, dateIso ->
                        playSoundTone(state.settings.soundTone)
                        updateState { s ->
                            s.copy(
                                habits = s.habits.map { h ->
                                    if (h.id == habitId) {
                                        val nextDates = if (dateIso in h.completedDates) {
                                            h.completedDates - dateIso
                                        } else {
                                            h.completedDates + dateIso
                                        }
                                        h.copy(completedDates = nextDates)
                                    } else h
                                }
                            )
                        }
                    },
                    onDeleteHabit = { habitId ->
                        updateState { s -> s.copy(habits = s.habits.filterNot { it.id == habitId }) }
                    }
                )
            }
        }
    }

    // Full TaskEditorSheet (Page 1)
    editingTask?.let { target ->
        TaskEditorSheet(
            initialTask = target,
            isNewTask = editingIsNew,
            isAr = isAr,
            is24Hour = is24Hour,
            availableLists = state.lists,
            availableTags = state.tags,
            allTasks = state.tasks,
            onCreateList = { newList ->
                if (newList !in state.lists) {
                    updateState { it.copy(lists = it.lists + newList) }
                }
            },
            onCreateTag = { newTag ->
                if (newTag !in state.tags) {
                    updateState { it.copy(tags = it.tags + newTag) }
                }
            },
            onSave = { saved ->
                updateState { s ->
                    val nextTasks = if (editingIsNew || s.tasks.none { it.id == saved.id }) {
                        s.tasks + saved
                    } else {
                        s.tasks.map { if (it.id == saved.id) saved else it }
                    }
                    s.copy(tasks = nextTasks)
                }
                editingTask = null
            },
            onDuplicate = { original ->
                val copy = original.copy(id = UUID.randomUUID().toString(), completed = false)
                updateState { s -> s.copy(tasks = s.tasks + copy) }
                editingTask = null
            },
            onDelete = { taskId ->
                updateState { s -> s.copy(tasks = s.tasks.filterNot { it.id == taskId }) }
                editingTask = null
            },
            onStartFocus = { task ->
                focusedTaskTitle = task.title
                editingTask = null
                activeTab = AppTab.FOCUS
            },
            onDismiss = { editingTask = null }
        )
    }

    // Bulk move dialog for multi-selected tasks
    if (showBulkMoveDialog) {
        MoveToListDialog(
            lists = state.lists,
            currentList = "Inbox",
            isAr = isAr,
            onSelect = { dest ->
                val ids = selectedTaskIds.toSet()
                updateState { s ->
                    s.copy(tasks = s.tasks.map { if (it.id in ids) it.copy(listName = dest) else it })
                }
                selectedTaskIds.clear()
                showBulkMoveDialog = false
            },
            onCreateList = { created ->
                val ids = selectedTaskIds.toSet()
                updateState { s ->
                    s.copy(
                        lists = if (created in s.lists) s.lists else s.lists + created,
                        tasks = s.tasks.map { if (it.id in ids) it.copy(listName = created) else it }
                    )
                }
                selectedTaskIds.clear()
                showBulkMoveDialog = false
            },
            onDismiss = { showBulkMoveDialog = false }
        )
    }

    // 2-step Habit Gallery Dialog (Page 3)
    if (showHabitGallery) {
        HabitGalleryDialog(
            isAr = isAr,
            onCreateHabit = { habit ->
                updateState { s -> s.copy(habits = s.habits + habit) }
                showHabitGallery = false
            },
            onDismiss = { showHabitGallery = false }
        )
    }

    // Minimalist Matrix Quick-Add Dialog (Page 4: Title + Priority/Importance ONLY)
    if (showMatrixQuickAdd) {
        MatrixQuickAddDialog(
            isAr = isAr,
            onAdd = { title, priority, quadrant ->
                val task = TaskItem(
                    title = title,
                    priority = priority,
                    quadrant = quadrant
                )
                updateState { s -> s.copy(tasks = s.tasks + task) }
                showMatrixQuickAdd = false
            },
            onDismiss = { showMatrixQuickAdd = false }
        )
    }

    // Settings Sheet (Page 6)
    if (showSettings) {
        SettingsSheet(
            state = state,
            isAr = isAr,
            onUpdateSettings = { newSettings ->
                updateState { it.copy(settings = newSettings) }
                onThemeModeChanged(newSettings.themeMode)
            },
            onUpdateUser = { newUser ->
                updateState { it.copy(user = newUser) }
            },
            onDismiss = { showSettings = false }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TasksScreen(
    tasks: List<TaskItem>,
    isAr: Boolean,
    is24Hour: Boolean,
    selectedIds: Set<String>,
    onToggleComplete: (String) -> Unit,
    onTapTask: (TaskItem) -> Unit,
    onLongPressTask: (TaskItem) -> Unit
) {
    val active = tasks.filter { !it.completed }
    val done = tasks.filter { it.completed }
    var showCompleted by remember { mutableStateOf(false) }

    if (tasks.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = if (isAr) "اضغط + لإضافة مهمة" else "Tap + to add a task",
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f),
                fontSize = 14.sp
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        items(active, key = { it.id }) { task ->
            CompactTaskRow(
                task = task,
                is24Hour = is24Hour,
                selected = task.id in selectedIds,
                onToggle = { onToggleComplete(task.id) },
                onTap = { onTapTask(task) },
                onLongPress = { onLongPressTask(task) }
            )
        }
        if (done.isNotEmpty()) {
            item(key = "completed_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showCompleted = !showCompleted }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isAr) "المكتملة (${done.size})" else "Completed (${done.size})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = if (showCompleted) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = "Toggle completed",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                    )
                }
            }
            if (showCompleted) {
                items(done, key = { it.id }) { task ->
                    CompactTaskRow(
                        task = task,
                        is24Hour = is24Hour,
                        selected = task.id in selectedIds,
                        onToggle = { onToggleComplete(task.id) },
                        onTap = { onTapTask(task) },
                        onLongPress = { onLongPressTask(task) }
                    )
                }
            }
        }
        item { Spacer(modifier = Modifier.height(84.dp)) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CompactTaskRow(
    task: TaskItem,
    is24Hour: Boolean,
    selected: Boolean,
    onToggle: () -> Unit,
    onTap: () -> Unit,
    onLongPress: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) ElectricViolet.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface,
        border = if (selected) BorderStroke(1.5.dp, ElectricViolet) else null,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onTap,
                onLongClick = onLongPress
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PriorityCheckbox(
                checked = task.completed,
                priority = task.priority,
                onToggle = onToggle
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = task.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None,
                color = if (task.completed) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            // Scheduled time on the RIGHT (no creation date, no trash icon!)
            if (task.startMinutes != null) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = TaktDates.formatMinutes(task.startMinutes, is24Hour),
                    fontSize = 11.sp,
                    color = LavenderAccent,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun MatrixScreen(
    tasks: List<TaskItem>,
    isAr: Boolean,
    onMoveQuadrant: (String, Quadrant) -> Unit,
    onToggleComplete: (String) -> Unit,
    onEditTask: (TaskItem) -> Unit
) {
    var movingTask by remember { mutableStateOf<TaskItem?>(null) }
    var showCompleted by remember { mutableStateOf(false) }

    val activeTasks = tasks.filter { !it.completed }
    val completedTasks = tasks.filter { it.completed }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = if (isAr) "مصفوفة أيزنهاور" else "Eisenhower Matrix",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuadrantCard(
                quadrant = Quadrant.DO_FIRST,
                accent = Color(0xFFEF4444),
                tasks = activeTasks.filter { it.quadrant == Quadrant.DO_FIRST },
                isAr = isAr,
                onTapTask = { movingTask = it },
                modifier = Modifier.weight(1f)
            )
            QuadrantCard(
                quadrant = Quadrant.SCHEDULE,
                accent = AmberWarn,
                tasks = activeTasks.filter { it.quadrant == Quadrant.SCHEDULE },
                isAr = isAr,
                onTapTask = { movingTask = it },
                modifier = Modifier.weight(1f)
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuadrantCard(
                quadrant = Quadrant.DELEGATE,
                accent = SkyInfo,
                tasks = activeTasks.filter { it.quadrant == Quadrant.DELEGATE },
                isAr = isAr,
                onTapTask = { movingTask = it },
                modifier = Modifier.weight(1f)
            )
            QuadrantCard(
                quadrant = Quadrant.ELIMINATE,
                accent = Color(0xFF94A3B8),
                tasks = activeTasks.filter { it.quadrant == Quadrant.ELIMINATE },
                isAr = isAr,
                onTapTask = { movingTask = it },
                modifier = Modifier.weight(1f)
            )
        }

        // Hidden completed section
        if (completedTasks.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showCompleted = !showCompleted }
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (isAr) "المكتملة (${completedTasks.size})" else "Completed (${completedTasks.size})",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            if (showCompleted) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (showCompleted) {
                        Spacer(modifier = Modifier.height(6.dp))
                        completedTasks.forEach { t ->
                            Text(
                                text = "✓ ${t.title}",
                                fontSize = 12.sp,
                                textDecoration = TextDecoration.LineThrough,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleComplete(t.id) }
                                    .padding(vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(80.dp))
    }

    // Quadrant move picker dialog
    movingTask?.let { task ->
        AlertDialog(
            onDismissRequest = { movingTask = null },
            title = { Text(task.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (isAr) "انقل إلى مربع:" else "Move to quadrant:", fontSize = 12.sp)
                    Quadrant.values().forEach { q ->
                        OutlinedButton(
                            onClick = {
                                onMoveQuadrant(task.id, q)
                                movingTask = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (isAr) q.labelAr else q.labelEn)
                        }
                    }
                    TextButton(onClick = {
                        onToggleComplete(task.id)
                        movingTask = null
                    }) {
                        Text(if (isAr) "تحديد كمكتملة" else "Mark completed", color = EmeraldOk)
                    }
                    TextButton(onClick = {
                        val t = task
                        movingTask = null
                        onEditTask(t)
                    }) {
                        Text(if (isAr) "تعديل كامل" else "Open editor")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { movingTask = null }) { Text(if (isAr) "إغلاق" else "Close") }
            }
        )
    }
}

@Composable
private fun QuadrantCard(
    quadrant: Quadrant,
    accent: Color,
    tasks: List<TaskItem>,
    isAr: Boolean,
    onTapTask: (TaskItem) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.38f)),
        modifier = modifier.height(185.dp)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(accent, CircleShape)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isAr) quadrant.labelAr else quadrant.labelEn,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            if (tasks.isEmpty()) {
                Text(
                    text = if (isAr) "فارغ" else "Empty",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                )
            } else {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    tasks.forEach { t ->
                        Text(
                            text = "• ${t.title}",
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onTapTask(t) }
                                .padding(vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MatrixQuickAddDialog(
    isAr: Boolean,
    onAdd: (String, TaskPriority, Quadrant) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf(TaskPriority.HIGH) }

    val mappedQuadrant = when (priority) {
        TaskPriority.HIGH -> Quadrant.DO_FIRST
        TaskPriority.MEDIUM -> Quadrant.SCHEDULE
        TaskPriority.LOW -> Quadrant.DELEGATE
        TaskPriority.NONE -> Quadrant.ELIMINATE
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isAr) "إضافة سريعة" else "Quick Add") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(if (isAr) "اسم المهمة" else "Task title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(if (isAr) "الأهمية" else "Importance", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TaskPriority.values().reversed().forEach { p ->
                        FilterChip(
                            selected = priority == p,
                            onClick = { priority = p },
                            label = {
                                Text(
                                    text = if (isAr) p.labelAr.split(" ").first() else p.name,
                                    fontSize = 10.sp
                                )
                            }
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isAr) "إلغاء" else "Cancel") }
        },
        confirmButton = {
            TextButton(
                enabled = title.trim().isNotBlank(),
                onClick = { onAdd(title.trim(), priority, mappedQuadrant) }
            ) {
                Text(if (isAr) "إضافة" else "Add", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun FocusScreen(
    linkedTaskTitle: String?,
    soundTone: SoundTone,
    isAr: Boolean
) {
    var isBreak by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    val totalSeconds = if (isBreak) 5 * 60 else 25 * 60
    var remainingSeconds by remember { mutableIntStateOf(totalSeconds) }

    LaunchedEffect(running, isBreak) {
        while (running && remainingSeconds > 0) {
            delay(1000L)
            remainingSeconds--
        }
        if (running && remainingSeconds == 0) {
            running = false
            playSoundTone(soundTone)
        }
    }

    val progress = remainingSeconds.toFloat() / totalSeconds.toFloat()
    val mm = remainingSeconds / 60
    val ss = remainingSeconds % 60
    val timeText = String.format(Locale.US, "%02d:%02d", mm, ss)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (!linkedTaskTitle.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ElectricViolet.copy(alpha = 0.16f)
            ) {
                Text(
                    text = linkedTaskTitle,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = LavenderAccent,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !isBreak,
                onClick = {
                    isBreak = false
                    running = false
                    remainingSeconds = 25 * 60
                },
                label = { Text(if (isAr) "تركيز (25 د)" else "Focus (25m)") }
            )
            FilterChip(
                selected = isBreak,
                onClick = {
                    isBreak = true
                    running = false
                    remainingSeconds = 5 * 60
                },
                label = { Text(if (isAr) "استراحة (5 د)" else "Break (5m)") }
            )
        }
        Spacer(modifier = Modifier.height(28.dp))
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(210.dp)) {
            val trackColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.12f)
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawArc(
                    color = trackColor,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    color = ElectricViolet,
                    startAngle = -90f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    style = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round)
                )
            }
            Text(
                text = timeText,
                fontSize = 42.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        Spacer(modifier = Modifier.height(28.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = { running = !running },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
            ) {
                Text(
                    if (running) (if (isAr) "إيقاف" else "Pause")
                    else (if (isAr) "ابدأ" else "Start")
                )
            }
            OutlinedButton(onClick = {
                running = false
                remainingSeconds = totalSeconds
            }) {
                Text(if (isAr) "إعادة" else "Reset")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsSheet(
    state: TaktState,
    isAr: Boolean,
    onUpdateSettings: (com.nexohub.takt.data.TaktSettings) -> Unit,
    onUpdateUser: (UserProfile) -> Unit,
    onDismiss: () -> Unit
) {
    var supabaseUrl by remember { mutableStateOf(state.settings.supabaseUrl) }
    var supabaseKey by remember { mutableStateOf(state.settings.supabaseAnonKey) }
    var emailInput by remember { mutableStateOf(state.user.email) }
    var nameInput by remember { mutableStateOf(state.user.displayName) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isAr) "الإعدادات" else "Settings",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )

            // Google Account / Supabase card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (isAr) "حساب Google والمزامنة (Supabase)" else "Google Account & Supabase Sync",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    if (state.user.signedIn) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(ElectricViolet),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = state.user.displayName.take(1).uppercase(Locale.US).ifBlank { "G" },
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(state.user.displayName.ifBlank { "Google User" }, fontWeight = FontWeight.Bold)
                                Text(
                                    state.user.email,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
                                )
                            }
                            OutlinedButton(onClick = { onUpdateUser(UserProfile()) }) {
                                Text(if (isAr) "خروج" else "Log out", fontSize = 12.sp)
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it },
                            label = { Text(if (isAr) "الاسم" else "Display name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = emailInput,
                            onValueChange = { emailInput = it },
                            label = { Text(if (isAr) "بريد Google" else "Google email") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = supabaseUrl,
                            onValueChange = { supabaseUrl = it },
                            label = { Text("Supabase Project URL") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = supabaseKey,
                            onValueChange = { supabaseKey = it },
                            label = { Text("Supabase Anon Key") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                onUpdateSettings(
                                    state.settings.copy(
                                        supabaseUrl = supabaseUrl.trim(),
                                        supabaseAnonKey = supabaseKey.trim()
                                    )
                                )
                                onUpdateUser(
                                    UserProfile(
                                        signedIn = true,
                                        displayName = nameInput.trim().ifBlank { "Google User" },
                                        email = emailInput.trim()
                                    )
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (isAr) "تسجيل الدخول بـ Google" else "Sign in with Google")
                        }
                    }
                }
            }

            // Language switcher (Default English)
            Text(if (isAr) "اللغة" else "Language", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.settings.language == "en",
                    onClick = { onUpdateSettings(state.settings.copy(language = "en")) },
                    label = { Text("English") }
                )
                FilterChip(
                    selected = state.settings.language == "ar",
                    onClick = { onUpdateSettings(state.settings.copy(language = "ar")) },
                    label = { Text("العربية") }
                )
            }

            // Theme Mode (Default System)
            Text(if (isAr) "المظهر" else "Theme", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.values().forEach { mode ->
                    FilterChip(
                        selected = state.settings.themeMode == mode,
                        onClick = { onUpdateSettings(state.settings.copy(themeMode = mode)) },
                        label = { Text(if (isAr) mode.labelAr else mode.labelEn) }
                    )
                }
            }

            // Sound Tone Picker with live preview
            Text(if (isAr) "نغمة التنبيه" else "Sound Tone", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SoundTone.values().forEach { tone ->
                    FilterChip(
                        selected = state.settings.soundTone == tone,
                        onClick = {
                            playSoundTone(tone)
                            onUpdateSettings(state.settings.copy(soundTone = tone))
                        },
                        label = { Text(if (isAr) tone.labelAr else tone.labelEn, fontSize = 10.sp) }
                    )
                }
            }

            HorizontalDivider()

            // Custom Tab Bar (Show/Hide checkboxes + Reorder up/down)
            Text(if (isAr) "تخصيص شريط التبويب" else "Customize Tab Bar", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            state.settings.tabOrder.forEachIndexed { idx, tab ->
                val isVisible = tab in state.settings.visibleTabs
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = isVisible,
                        onCheckedChange = { checked ->
                            val nextVis = if (checked) {
                                (state.settings.visibleTabs + tab).distinct()
                            } else {
                                state.settings.visibleTabs.filterNot { it == tab }.ifEmpty { listOf(tab) }
                            }
                            onUpdateSettings(state.settings.copy(visibleTabs = nextVis))
                        }
                    )
                    Text(
                        text = if (isAr) tab.labelAr else tab.labelEn,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        enabled = idx > 0,
                        onClick = {
                            val list = state.settings.tabOrder.toMutableList()
                            val tmp = list[idx - 1]
                            list[idx - 1] = list[idx]
                            list[idx] = tmp
                            onUpdateSettings(state.settings.copy(tabOrder = list))
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Outlined.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(16.dp))
                    }
                    IconButton(
                        enabled = idx < state.settings.tabOrder.lastIndex,
                        onClick = {
                            val list = state.settings.tabOrder.toMutableList()
                            val tmp = list[idx + 1]
                            list[idx + 1] = list[idx]
                            list[idx] = tmp
                            onUpdateSettings(state.settings.copy(tabOrder = list))
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Outlined.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(16.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
