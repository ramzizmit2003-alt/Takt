package com.nexohub.takt.ui

import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.text.format.DateFormat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexohub.takt.R
import com.nexohub.takt.data.*
import com.nexohub.takt.ui.theme.*
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*

private val HABIT_EMOJI_GALLERY = listOf(
    "💧","📖","🏃","🧘","💪","🛌","🥗","✍️","🎯","🧠",
    "🎧","☀️","🌙","🚶","🏋️","🚴","🧹","💰","📵","☕",
    "🌿","🎸","🗣️","💻","📝","🙏","❤️","🔥","⏰","⭐",
    "🎨","💊","🦷","🚿","🐾","🧩"
)

private fun isoToday(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

private fun isoOffset(days: Int): String {
    val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, days) }
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
}

private fun weekSundayStart(weekOffset: Int): Calendar {
    return Calendar.getInstance().apply {
        firstDayOfWeek = Calendar.SUNDAY
        set(Calendar.DAY_OF_WEEK, Calendar.SUNDAY)
        add(Calendar.WEEK_OF_YEAR, weekOffset)
    }
}

private fun playChime(enabled: Boolean) {
    if (!enabled) return
    runCatching {
        ToneGenerator(AudioManager.STREAM_NOTIFICATION, 60).startTone(ToneGenerator.TONE_PROP_ACK, 120)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaktApp(repository: TaktRepository) {
    var state by remember { mutableStateOf(repository.loadState()) }
    var activeTabId by remember { mutableStateOf("tasks") }
    var showSettings by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<TaskItem?>(null) }
    var showTaskEditor by remember { mutableStateOf(false) }
    var showHabitEditor by remember { mutableStateOf(false) }
    var showMatrixQuickAdd by remember { mutableStateOf(false) }
    var showArrangeSheet by remember { mutableStateOf(false) }
    var focusTaskLabel by remember { mutableStateOf("") }

    val context = LocalContext.current
    val use24 = remember { DateFormat.is24HourFormat(context) }

    fun update(next: AppState) {
        state = next
        repository.saveState(next)
    }

    val isEn = state.language == "en"
    val layoutDir = if (isEn) LayoutDirection.Ltr else LayoutDirection.Rtl
    val configuredTabs = remember(state.visibleTabs) {
        NavTab.entries.filter { it.locked || state.visibleTabs.contains(it.id) }
    }
    val maxDirect = 5
    val barTabs = configuredTabs.take(maxDirect)
    val overflowTabs = configuredTabs.drop(maxDirect)

    CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
        TaktTheme(themeMode = state.themeMode) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = {
                            Image(
                                painter = painterResource(id = R.drawable.takt_logo),
                                contentDescription = "Takt",
                                modifier = Modifier.size(34.dp).clip(RoundedCornerShape(10.dp))
                            )
                        },
                        actions = {
                            if (activeTabId == "calendar") {
                                IconButton(onClick = { showArrangeSheet = true }) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "Arrange Tasks")
                                }
                            }
                            IconButton(onClick = {
                                val nextTheme = when (state.themeMode) {
                                    ThemeMode.SYSTEM -> ThemeMode.DARK
                                    ThemeMode.DARK -> ThemeMode.LIGHT
                                    ThemeMode.LIGHT -> ThemeMode.SYSTEM
                                }
                                update(state.copy(themeMode = nextTheme))
                            }) {
                                Icon(
                                    imageVector = when (state.themeMode) {
                                        ThemeMode.DARK -> Icons.Rounded.DarkMode
                                        ThemeMode.LIGHT -> Icons.Rounded.LightMode
                                        ThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
                                    },
                                    contentDescription = "Theme"
                                )
                            }
                            IconButton(onClick = { showSettings = true }) {
                                Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
                    )
                },
                floatingActionButton = {
                    when (activeTabId) {
                        "tasks" -> FloatingActionButton(
                            onClick = { editingTask = null; showTaskEditor = true },
                            containerColor = ElectricViolet,
                            contentColor = Color.White,
                            shape = CircleShape
                        ) { Icon(Icons.Rounded.Add, contentDescription = "Add task") }
                        "habits" -> FloatingActionButton(
                            onClick = { showHabitEditor = true },
                            containerColor = ElectricViolet,
                            contentColor = Color.White,
                            shape = CircleShape
                        ) { Icon(Icons.Rounded.Add, contentDescription = "Add habit") }
                        "matrix" -> FloatingActionButton(
                            onClick = { showMatrixQuickAdd = true },
                            containerColor = ElectricViolet,
                            contentColor = Color.White,
                            shape = CircleShape
                        ) { Icon(Icons.Rounded.Add, contentDescription = "Quick matrix task") }
                    }
                },
                bottomBar = {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        val todayNum = Calendar.getInstance().get(Calendar.DAY_OF_MONTH)
                        barTabs.forEach { tab ->
                            NavigationBarItem(
                                selected = activeTabId == tab.id,
                                onClick = { activeTabId = tab.id },
                                icon = {
                                    if (tab == NavTab.CALENDAR) {
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .border(1.8.dp, if (activeTabId == tab.id) ElectricViolet else MaterialTheme.colorScheme.onSurfaceVariant, RoundedCornerShape(5.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("$todayNum", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                                        }
                                    } else {
                                        val icon = when (tab) {
                                            NavTab.TASKS -> Icons.Rounded.CheckBox
                                            NavTab.MATRIX -> Icons.Rounded.GridView
                                            NavTab.FOCUS -> Icons.Rounded.Timer
                                            NavTab.HABITS -> Icons.Rounded.LocalFireDepartment
                                            else -> Icons.Rounded.CheckBox
                                        }
                                        Icon(icon, contentDescription = tab.labelEn)
                                    }
                                },
                                label = { Text(if (isEn) tab.labelEn else tab.labelAr, maxLines = 1, fontSize = 11.sp) }
                            )
                        }
                        if (overflowTabs.isNotEmpty()) {
                            NavigationBarItem(
                                selected = overflowTabs.any { it.id == activeTabId },
                                onClick = { showOverflowMenu = true },
                                icon = {
                                    Box {
                                        Icon(Icons.Rounded.MoreHoriz, contentDescription = "More")
                                        DropdownMenu(expanded = showOverflowMenu, onDismissRequest = { showOverflowMenu = false }) {
                                            overflowTabs.forEach { tab ->
                                                DropdownMenuItem(
                                                    text = { Text(if (isEn) tab.labelEn else tab.labelAr) },
                                                    onClick = { activeTabId = tab.id; showOverflowMenu = false }
                                                )
                                            }
                                        }
                                    }
                                },
                                label = { Text(if (isEn) "More" else "المزيد", fontSize = 11.sp) }
                            )
                        }
                    }
                }
            ) { padding ->
                Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                    when (activeTabId) {
                        "tasks" -> TasksScreen(
                            state = state,
                            isEn = isEn,
                            use24 = use24,
                            onUpdate = ::update,
                            onOpenTask = { t -> editingTask = t; showTaskEditor = true }
                        )
                        "matrix" -> MatrixScreen(
                            state = state,
                            isEn = isEn,
                            onUpdate = ::update
                        )
                        "calendar" -> WeeklyCalendarScreen(
                            state = state,
                            isEn = isEn,
                            use24 = use24,
                            onUpdate = ::update,
                            onLongPressEmpty = { dateIso, hour ->
                                editingTask = TaskItem(
                                    id = UUID.randomUUID().toString(),
                                    title = "",
                                    dueDateIso = dateIso,
                                    startMinutes = hour * 60,
                                    durationMinutes = 60
                                )
                                showTaskEditor = true
                            }
                        )
                        "focus" -> FocusScreen(isEn = isEn, taskLabel = focusTaskLabel, soundEnabled = state.soundEnabled)
                        "habits" -> HabitsScreen(state = state, isEn = isEn, onUpdate = ::update)
                    }
                }
            }

            if (showTaskEditor) {
                TaskEditorSheet(
                    existing = editingTask,
                    state = state,
                    isEn = isEn,
                    use24 = use24,
                    onSave = { task, newTagList ->
                        val exists = state.tasks.any { it.id == task.id }
                        val nextTasks = if (exists) state.tasks.map { if (it.id == task.id) task else it } else listOf(task) + state.tasks
                        val nextTags = (state.allTags + newTagList).distinct()
                        update(state.copy(tasks = nextTasks, allTags = nextTags))
                        showTaskEditor = false
                    },
                    onDuplicate = { task ->
                        val copy = task.copy(id = UUID.randomUUID().toString(), title = "${task.title} (copy)")
                        update(state.copy(tasks = listOf(copy) + state.tasks))
                        showTaskEditor = false
                    },
                    onDelete = { id ->
                        update(state.copy(tasks = state.tasks.filterNot { it.id == id }))
                        showTaskEditor = false
                    },
                    onStartFocus = { task ->
                        focusTaskLabel = task.title
                        activeTabId = "focus"
                        showTaskEditor = false
                    },
                    onAddList = { name ->
                        if (name.isNotBlank() && !state.lists.contains(name)) {
                            update(state.copy(lists = state.lists + name))
                        }
                    },
                    onDismiss = { showTaskEditor = false }
                )
            }

            if (showHabitEditor) {
                HabitEditorDialog(
                    isEn = isEn,
                    onSave = { h ->
                        update(state.copy(habits = state.habits + h))
                        showHabitEditor = false
                    },
                    onDismiss = { showHabitEditor = false }
                )
            }

            if (showMatrixQuickAdd) {
                MatrixQuickAddDialog(
                    isEn = isEn,
                    onSave = { title, priority ->
                        val item = TaskItem(
                            id = UUID.randomUUID().toString(),
                            title = title,
                            priority = priority,
                            dueDateIso = if (priority == TaskPriority.HIGH || priority == TaskPriority.LOW) isoToday() else if (priority == TaskPriority.MEDIUM) isoOffset(3) else ""
                        )
                        update(state.copy(tasks = listOf(item) + state.tasks))
                        showMatrixQuickAdd = false
                    },
                    onDismiss = { showMatrixQuickAdd = false }
                )
            }

            if (showArrangeSheet) {
                ArrangeTasksDialog(
                    state = state,
                    isEn = isEn,
                    onSchedule = { task ->
                        val scheduled = task.copy(dueDateIso = isoToday(), startMinutes = 10 * 60, durationMinutes = 60)
                        update(state.copy(tasks = state.tasks.map { if (it.id == task.id) scheduled else it }))
                    },
                    onDismiss = { showArrangeSheet = false }
                )
            }

            if (showSettings) {
                SettingsDialog(
                    state = state,
                    isEn = isEn,
                    onUpdate = ::update,
                    onDismiss = { showSettings = false }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TasksScreen(
    state: AppState,
    isEn: Boolean,
    use24: Boolean,
    onUpdate: (AppState) -> Unit,
    onOpenTask: (TaskItem) -> Unit
) {
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    val active = state.tasks.filter { !it.completed }
    val completed = state.tasks.filter { it.completed }
    var showCompleted by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp)) {
        if (state.tasks.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    if (isEn) "Tap + to add your first task" else "اضغط + لإضافة أول مهمة",
                    color = Color.Gray,
                    fontSize = 13.sp
                )
            }
        } else {
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(active, key = { it.id }) { task ->
                    val isSelected = selectedIds.contains(task.id)
                    CompactTaskRow(
                        task = task,
                        use24 = use24,
                        isSelected = isSelected,
                        onToggle = {
                            playChime(state.soundEnabled && !task.completed)
                            val nextSubs = if (!task.completed) task.subtasks.map { it.copy(done = true) } else task.subtasks
                            onUpdate(state.copy(tasks = state.tasks.map { if (it.id == task.id) it.copy(completed = !it.completed, subtasks = nextSubs) else it }))
                        },
                        onClick = {
                            if (selectedIds.isNotEmpty()) {
                                selectedIds = if (isSelected) selectedIds - task.id else selectedIds + task.id
                            } else {
                                onOpenTask(task)
                            }
                        },
                        onLongClick = {
                            selectedIds = if (isSelected) selectedIds - task.id else selectedIds + task.id
                        }
                    )
                }

                if (completed.isNotEmpty()) {
                    item {
                        TextButton(onClick = { showCompleted = !showCompleted }) {
                            Text(
                                (if (isEn) "Completed (${completed.size})" else "مكتملة (${completed.size})") + (if (showCompleted) " ▲" else " ▼"),
                                fontSize = 12.sp,
                                color = Color.Gray
                            )
                        }
                    }
                    if (showCompleted) {
                        items(completed, key = { it.id }) { task ->
                            CompactTaskRow(
                                task = task,
                                use24 = use24,
                                isSelected = false,
                                onToggle = {
                                    onUpdate(state.copy(tasks = state.tasks.map { if (it.id == task.id) it.copy(completed = false) else it }))
                                },
                                onClick = { onOpenTask(task) },
                                onLongClick = {}
                            )
                        }
                    }
                }
            }
        }

        // Long-press multi-select action bar
        if (selectedIds.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).border(1.dp, ElectricViolet.copy(0.4f), RoundedCornerShape(16.dp))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${selectedIds.size} selected", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = {
                            val copies = state.tasks.filter { selectedIds.contains(it.id) }
                                .map { it.copy(id = UUID.randomUUID().toString(), title = "${it.title} (copy)") }
                            onUpdate(state.copy(tasks = copies + state.tasks))
                            selectedIds = emptySet()
                        }) { Text(if (isEn) "Duplicate" else "نسخ", fontSize = 12.sp) }
                        TextButton(onClick = {
                            onUpdate(state.copy(tasks = state.tasks.filterNot { selectedIds.contains(it.id) }))
                            selectedIds = emptySet()
                        }) { Text(if (isEn) "Delete" else "حذف", color = Color(0xFFEF4444), fontSize = 12.sp) }
                        TextButton(onClick = { selectedIds = emptySet() }) { Text("✕", fontSize = 12.sp) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CompactTaskRow(
    task: TaskItem,
    use24: Boolean,
    isSelected: Boolean,
    onToggle: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val pColor = Color(task.priority.hex)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) ElectricViolet.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, if (isSelected) ElectricViolet else pColor.copy(alpha = 0.22f), RoundedCornerShape(12.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (task.completed) pColor else Color.Transparent)
                    .border(2.dp, pColor, RoundedCornerShape(6.dp))
                    .clickable(onClick = onToggle),
                contentAlignment = Alignment.Center
            ) {
                if (task.completed) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None
                )
                if (task.tags.isNotEmpty() || task.subtasks.isNotEmpty()) {
                    Text(
                        text = buildString {
                            if (task.subtasks.isNotEmpty()) append("${task.subtasks.count { it.done }}/${task.subtasks.size}  ")
                            append(task.tags.joinToString(" ") { "#$it" })
                        },
                        fontSize = 10.sp,
                        color = LavenderAccent,
                        maxLines = 1
                    )
                }
            }
            if (task.startMinutes != null) {
                Text(
                    text = TaktLogic.formatMinutes(task.startMinutes, use24),
                    fontSize = 11.sp,
                    color = Color.Gray,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun MatrixScreen(state: AppState, isEn: Boolean, onUpdate: (AppState) -> Unit) {
    val today = remember { isoToday() }
    val tomorrow = remember { isoOffset(1) }
    val later = remember { isoOffset(3) }
    val active = state.tasks.filter { !it.completed }
    val completed = state.tasks.filter { it.completed }
    var showCompleted by remember { mutableStateOf(false) }
    var moveTargetTask by remember { mutableStateOf<TaskItem?>(null) }

    val quads = listOf(
        Triple(MatrixQuadrant.Q1_DO_FIRST, if (isEn) "Do First" else "عاجل ومهم", Color(0xFFEF4444)),
        Triple(MatrixQuadrant.Q2_SCHEDULE, if (isEn) "Schedule" else "مهم وغير عاجل", AmberWarn),
        Triple(MatrixQuadrant.Q3_DELEGATE, if (isEn) "Delegate" else "عاجل وغير مهم", SkyInfo),
        Triple(MatrixQuadrant.Q4_ELIMINATE, if (isEn) "Eliminate" else "غير عاجل وغير مهم", Color(0xFF64748B))
    )

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(if (isEn) "Eisenhower Matrix" else "مصفوفة أيزنهاور", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
        Text(if (isEn) "Tap any task to move it between quadrants" else "اضغط على أي مهمة لنقلها بين الخانات", fontSize = 11.sp, color = Color.Gray)

        quads.chunked(2).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (qKey, title, color) ->
                    val items = active.filter { TaktLogic.classifyQuadrant(it, today, tomorrow) == qKey }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = color.copy(alpha = 0.09f),
                        modifier = Modifier.weight(1f).heightIn(min = 160.dp).border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
                                Text("$title (${items.size})", fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (items.isEmpty()) {
                                Text(if (isEn) "Empty" else "فارغ", fontSize = 11.sp, color = Color.Gray)
                            } else {
                                items.forEach { t ->
                                    Text(
                                        "• ${t.title}",
                                        fontSize = 12.sp,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { moveTargetTask = t }
                                            .padding(vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (completed.isNotEmpty()) {
            TextButton(onClick = { showCompleted = !showCompleted }) {
                Text(
                    (if (isEn) "Completed (${completed.size})" else "مكتملة (${completed.size})") + (if (showCompleted) " ▲" else " ▼"),
                    fontSize = 12.sp,
                    color = Color.Gray
                )
            }
            if (showCompleted) {
                completed.forEach { t ->
                    Text("✓ ${t.title}", fontSize = 12.sp, color = Color.Gray, textDecoration = TextDecoration.LineThrough, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
    }

    moveTargetTask?.let { task ->
        AlertDialog(
            onDismissRequest = { moveTargetTask = null },
            title = { Text(task.title, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (isEn) "Move to quadrant:" else "نقل إلى خانة:", fontSize = 12.sp, color = Color.Gray)
                    quads.forEach { (qKey, title, color) ->
                        OutlinedButton(
                            onClick = {
                                val updated = TaktLogic.applyQuadrantTarget(task, qKey, today, later)
                                onUpdate(state.copy(tasks = state.tasks.map { if (it.id == task.id) updated else it }))
                                moveTargetTask = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
                            Spacer(Modifier.width(8.dp))
                            Text(title)
                        }
                    }
                    TextButton(
                        onClick = {
                            onUpdate(state.copy(tasks = state.tasks.map { if (it.id == task.id) it.copy(completed = true) else it }))
                            moveTargetTask = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (isEn) "Mark Completed" else "وضع كمكتملة", color = EmeraldOk) }
                }
            },
            confirmButton = { TextButton(onClick = { moveTargetTask = null }) { Text(if (isEn) "Close" else "إغلاق") } }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WeeklyCalendarScreen(
    state: AppState,
    isEn: Boolean,
    use24: Boolean,
    onUpdate: (AppState) -> Unit,
    onLongPressEmpty: (String, Int) -> Unit
) {
    var weekOffset by remember { mutableIntStateOf(0) }
    var hourHeightDp by remember { mutableFloatStateOf(44f) }
    var resizeTask by remember { mutableStateOf<TaskItem?>(null) }

    val startCal = remember(weekOffset) { weekSundayStart(weekOffset) }
    val weekNum = startCal.get(Calendar.WEEK_OF_YEAR)
    val monthLabel = remember(weekOffset) { SimpleDateFormat("MMM yyyy", Locale.US).format(startCal.time) }
    val days = remember(weekOffset) {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val c = startCal.clone() as Calendar
        val labels = if (isEn) listOf("Sun","Mon","Tue","Wed","Thu","Fri","Sat") else listOf("أحد","إثن","ثلا","أرب","خمي","جمع","سبت")
        List(7) { idx ->
            val iso = fmt.format(c.time)
            val num = c.get(Calendar.DAY_OF_MONTH)
            c.add(Calendar.DAY_OF_MONTH, 1)
            Triple(labels[idx], num, iso)
        }
    }
    val today = remember { isoToday() }
    val hours = (6..23).toList()

    Column(modifier = Modifier.fillMaxSize()) {
        // Header with week number, month, nav, zoom
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("W$weekNum", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = ElectricViolet)
                Text(monthLabel, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { weekOffset-- }, modifier = Modifier.size(30.dp)) { Icon(Icons.Rounded.ChevronLeft, null) }
                IconButton(onClick = { weekOffset++ }, modifier = Modifier.size(30.dp)) { Icon(Icons.Rounded.ChevronRight, null) }
                IconButton(onClick = { hourHeightDp = (hourHeightDp - 8f).coerceAtLeast(30f) }, modifier = Modifier.size(30.dp)) { Icon(Icons.Rounded.Remove, null) }
                IconButton(onClick = { hourHeightDp = (hourHeightDp + 8f).coerceAtMost(84f) }, modifier = Modifier.size(30.dp)) { Icon(Icons.Rounded.Add, null) }
            }
        }

        // Day headers across full width (all 7 days visible!)
        Row(modifier = Modifier.fillMaxWidth().padding(start = 34.dp, end = 2.dp)) {
            days.forEach { (lbl, num, iso) ->
                val isToday = iso == today
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(lbl, fontSize = 10.sp, color = if (isToday) ElectricViolet else Color.Gray, fontWeight = FontWeight.Bold)
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(if (isToday) ElectricViolet else Color.Transparent),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("$num", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (isToday) Color.White else MaterialTheme.colorScheme.onBackground)
                    }
                }
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.16f))

        // Scrollable 7-day grid with thin white/subtle horizontal lines
        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            hours.forEach { h ->
                Row(
                    modifier = Modifier.fillMaxWidth().height(hourHeightDp.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = if (use24) "%02d".format(h) else "${if (h == 0) 12 else if (h > 12) h - 12 else h}${if (h < 12) "a" else "p"}",
                        fontSize = 9.sp,
                        color = Color.Gray,
                        modifier = Modifier.width(34.dp).padding(start = 4.dp, top = 2.dp)
                    )
                    days.forEach { (_, _, iso) ->
                        val block = state.tasks.firstOrNull { !it.completed && it.dueDateIso == iso && it.startMinutes != null && h == (it.startMinutes / 60) }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .border(0.4.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = 0.14f))
                                .background(if (block != null) Color(block.priority.hex).copy(alpha = 0.85f) else Color.Transparent)
                                .combinedClickable(
                                    onClick = { if (block != null) resizeTask = block },
                                    onLongClick = { if (block != null) resizeTask = block else onLongPressEmpty(iso, h) }
                                ),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (block != null) {
                                Text(
                                    "${block.title}\n${block.durationMinutes}m",
                                    fontSize = 8.sp,
                                    lineHeight = 10.sp,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    resizeTask?.let { task ->
        AlertDialog(
            onDismissRequest = { resizeTask = null },
            title = { Text(task.title, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (isEn) "Duration: ${task.durationMinutes} min (±15m)" else "المدة: ${task.durationMinutes} دقيقة (±15 د)")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            val updated = task.copy(durationMinutes = TaktLogic.resizeDurationQuarterHour(task.durationMinutes, -1))
                            onUpdate(state.copy(tasks = state.tasks.map { if (it.id == task.id) updated else it }))
                            resizeTask = updated
                        }) { Text("-15m") }
                        Button(
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                            onClick = {
                                val updated = task.copy(durationMinutes = TaktLogic.resizeDurationQuarterHour(task.durationMinutes, 1))
                                onUpdate(state.copy(tasks = state.tasks.map { if (it.id == task.id) updated else it }))
                                resizeTask = updated
                            }
                        ) { Text("+15m") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { resizeTask = null }) { Text(if (isEn) "Done" else "تم") } }
        )
    }
}

@Composable
private fun HabitsScreen(state: AppState, isEn: Boolean, onUpdate: (AppState) -> Unit) {
    var weekOffset by remember { mutableIntStateOf(0) }
    var selectedDateIso by remember { mutableStateOf(isoToday()) }
    val startCal = remember(weekOffset) { weekSundayStart(weekOffset) }
    val days = remember(weekOffset) {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val c = startCal.clone() as Calendar
        val labels = if (isEn) listOf("Sun","Mon","Tue","Wed","Thu","Fri","Sat") else listOf("أحد","إثن","ثلا","أرب","خمي","جمع","سبت")
        List(7) { idx ->
            val iso = fmt.format(c.time)
            val num = c.get(Calendar.DAY_OF_MONTH)
            c.add(Calendar.DAY_OF_MONTH, 1)
            Triple(labels[idx], num, iso)
        }
    }
    val today = remember { isoToday() }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Week Strip (Sun-Sat) with previous week navigation
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { weekOffset-- }, modifier = Modifier.size(28.dp)) { Icon(Icons.Rounded.ChevronLeft, null) }
            Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceEvenly) {
                days.forEach { (lbl, num, iso) ->
                    val isToday = iso == today
                    val isSel = iso == selectedDateIso
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(when { isToday -> ElectricViolet; isSel -> ElectricViolet.copy(0.25f); else -> Color.Transparent })
                            .clickable { selectedDateIso = iso }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(lbl, fontSize = 10.sp, color = if (isToday) Color.White else Color.Gray, fontWeight = FontWeight.Bold)
                        Text("$num", fontSize = 12.sp, color = if (isToday) Color.White else MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
            IconButton(onClick = { weekOffset++ }, modifier = Modifier.size(28.dp)) { Icon(Icons.Rounded.ChevronRight, null) }
        }

        if (state.habits.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(if (isEn) "Tap + to create a habit" else "اضغط + لإضافة عادة جديدة", color = Color.Gray, fontSize = 13.sp)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(state.habits, key = { it.id }) { habit ->
                    val doneOnSelected = habit.completedDates.contains(selectedDateIso)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                // Tap icon circle to check/uncheck!
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(if (doneOnSelected) EmeraldOk.copy(0.25f) else ElectricViolet.copy(0.15f))
                                        .border(2.dp, if (doneOnSelected) EmeraldOk else Color.Transparent, CircleShape)
                                        .clickable {
                                            playChime(state.soundEnabled && !doneOnSelected)
                                            onUpdate(state.copy(habits = state.habits.map { if (it.id == habit.id) TaktLogic.toggleHabitDate(it, selectedDateIso) else it }))
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(if (doneOnSelected) "✓" else habit.emoji, fontSize = 17.sp)
                                }
                                Column {
                                    Text(habit.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    Text(habit.section, fontSize = 10.sp, color = Color.Gray)
                                }
                            }
                            // Right side: big streak number + small "streak" label
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${habit.streakDays}", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = ElectricViolet)
                                Text("streak", fontSize = 9.sp, color = Color.Gray)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FocusScreen(isEn: Boolean, taskLabel: String, soundEnabled: Boolean) {
    var focusMode by remember { mutableStateOf(true) }
    var secondsLeft by remember { mutableIntStateOf(25 * 60) }
    var running by remember { mutableStateOf(false) }

    LaunchedEffect(running) {
        while (running && secondsLeft > 0) {
            delay(1000L)
            secondsLeft--
        }
        if (secondsLeft == 0 && running) {
            running = false
            playChime(soundEnabled)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (taskLabel.isNotBlank()) {
            Text(taskLabel, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = LavenderAccent, modifier = Modifier.padding(bottom = 12.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = focusMode, onClick = { focusMode = true; running = false; secondsLeft = 25 * 60 }, label = { Text(if (isEn) "Focus (25m)" else "تركيز (25 د)") })
            FilterChip(selected = !focusMode, onClick = { focusMode = false; running = false; secondsLeft = 5 * 60 }, label = { Text(if (isEn) "Break (5m)" else "استراحة (5 د)") })
        }
        Spacer(Modifier.height(28.dp))
        Box(
            modifier = Modifier.size(216.dp).clip(CircleShape).border(10.dp, if (focusMode) ElectricViolet else EmeraldOk, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text("%02d:%02d".format(secondsLeft / 60, secondsLeft % 60), fontSize = 46.sp, fontWeight = FontWeight.ExtraBold)
        }
        Spacer(Modifier.height(28.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = { running = !running },
                colors = ButtonDefaults.buttonColors(containerColor = if (focusMode) ElectricViolet else EmeraldOk),
                shape = RoundedCornerShape(14.dp)
            ) { Text(if (running) (if (isEn) "Pause" else "إيقاف") else (if (isEn) "Start" else "ابدأ")) }
            OutlinedButton(
                onClick = { running = false; secondsLeft = if (focusMode) 25 * 60 else 5 * 60 },
                shape = RoundedCornerShape(14.dp)
            ) { Text(if (isEn) "Reset" else "إعادة") }
        }
    }
}

@Composable
private fun TaskEditorSheet(
    existing: TaskItem?,
    state: AppState,
    isEn: Boolean,
    use24: Boolean,
    onSave: (TaskItem, List<String>) -> Unit,
    onDuplicate: (TaskItem) -> Unit,
    onDelete: (String) -> Unit,
    onStartFocus: (TaskItem) -> Unit,
    onAddList: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var desc by remember { mutableStateOf(existing?.description ?: "") }
    var undoStack by remember { mutableStateOf(listOf<String>()) }
    var redoStack by remember { mutableStateOf(listOf<String>()) }
    var checklistMode by remember { mutableStateOf(existing?.isChecklistMode ?: false) }
    var subtasks by remember { mutableStateOf(existing?.subtasks ?: emptyList()) }
    var newSubtask by remember { mutableStateOf("") }
    var listName by remember { mutableStateOf(existing?.listName ?: "Inbox") }
    var priority by remember { mutableStateOf(existing?.priority ?: TaskPriority.NONE) }
    var dueDate by remember { mutableStateOf(existing?.dueDateIso ?: isoToday()) }
    var startMin by remember { mutableStateOf(existing?.startMinutes) }
    var duration by remember { mutableIntStateOf(existing?.durationMinutes ?: 60) }
    var repeat by remember { mutableStateOf(existing?.repeatRule ?: RepeatRule.NONE) }
    var tags by remember { mutableStateOf(existing?.tags ?: emptyList()) }
    var tagInput by remember { mutableStateOf("") }
    var listSearch by remember { mutableStateOf("") }
    var showMovePicker by remember { mutableStateOf(false) }

    val buildItem = {
        TaskItem(
            id = existing?.id ?: UUID.randomUUID().toString(),
            title = title.trim().ifBlank { if (isEn) "Untitled task" else "مهمة بدون عنوان" },
            description = desc,
            isChecklistMode = checklistMode,
            subtasks = subtasks,
            listName = listName,
            tags = tags,
            priority = priority,
            dueDateIso = dueDate,
            startMinutes = startMin,
            durationMinutes = duration,
            repeatRule = repeat,
            completed = existing?.completed ?: false
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { showMovePicker = true }) { Text("📁 $listName", fontSize = 12.sp) }
                Row {
                    IconButton(onClick = {
                        if (undoStack.isNotEmpty()) {
                            redoStack = redoStack + desc
                            desc = undoStack.last()
                            undoStack = undoStack.dropLast(1)
                        }
                    }, modifier = Modifier.size(30.dp)) { Icon(Icons.Rounded.Undo, null) }
                    IconButton(onClick = {
                        if (redoStack.isNotEmpty()) {
                            undoStack = undoStack + desc
                            desc = redoStack.last()
                            redoStack = redoStack.dropLast(1)
                        }
                    }, modifier = Modifier.size(30.dp)) { Icon(Icons.Rounded.Redo, null) }
                }
            }
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(if (isEn) "Task name" else "اسم المهمة") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Priority chips
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TaskPriority.entries.forEach { p ->
                        FilterChip(
                            selected = priority == p,
                            onClick = { priority = p },
                            label = { Text(if (isEn) p.labelEn.substringBefore(" ") else p.labelAr, fontSize = 10.sp) }
                        )
                    }
                }

                // Date quick buttons + repeat
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = dueDate == isoToday(), onClick = { dueDate = isoToday() }, label = { Text(if (isEn) "Today" else "اليوم", fontSize = 10.sp) })
                    FilterChip(selected = dueDate == isoOffset(1), onClick = { dueDate = isoOffset(1) }, label = { Text(if (isEn) "Tomorrow" else "غداً", fontSize = 10.sp) })
                    FilterChip(selected = dueDate.isBlank(), onClick = { dueDate = ""; startMin = null }, label = { Text(if (isEn) "No date" else "بدون", fontSize = 10.sp) })
                    FilterChip(
                        selected = startMin != null,
                        onClick = { startMin = if (startMin == null) 16 * 60 else null },
                        label = { Text(startMin?.let { TaktLogic.formatMinutes(it, use24) } ?: if (isEn) "Time" else "وقت", fontSize = 10.sp) }
                    )
                }

                // Repeat selector
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RepeatRule.entries.forEach { r ->
                        FilterChip(selected = repeat == r, onClick = { repeat = r }, label = { Text(if (isEn) r.labelEn else r.labelAr, fontSize = 10.sp) })
                    }
                }

                // Toggle Description / Subtasks Checklist
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !checklistMode, onClick = { checklistMode = false }, label = { Text(if (isEn) "Note" else "نص", fontSize = 11.sp) })
                    FilterChip(selected = checklistMode, onClick = { checklistMode = true }, label = { Text(if (isEn) "Checklist" else "مهام فرعية", fontSize = 11.sp) })
                }

                OutlinedTextField(
                    value = desc,
                    onValueChange = { undoStack = (undoStack + desc).takeLast(15); redoStack = emptyList(); desc = it },
                    label = { Text(if (isEn) "Description" else "التفاصيل") },
                    modifier = Modifier.fillMaxWidth()
                )

                if (checklistMode || subtasks.isNotEmpty()) {
                    subtasks.forEach { st ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = st.done,
                                onCheckedChange = { c -> subtasks = subtasks.map { if (it.id == st.id) it.copy(done = c) else it } }
                            )
                            Text(st.title, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = newSubtask, onValueChange = { newSubtask = it }, placeholder = { Text(if (isEn) "Add subtask" else "إضافة مهمة فرعية") }, modifier = Modifier.weight(1f), singleLine = true)
                        IconButton(onClick = {
                            if (newSubtask.isNotBlank()) {
                                subtasks = subtasks + SubtaskItem(UUID.randomUUID().toString(), newSubtask.trim())
                                newSubtask = ""
                            }
                        }) { Icon(Icons.Rounded.Add, null) }
                    }
                }

                // Tags with dynamic Create "new tag"
                OutlinedTextField(
                    value = tagInput,
                    onValueChange = { tagInput = it },
                    label = { Text(if (isEn) "Input a tag" else "إضافة وسم") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (tagInput.isNotBlank() && !tags.contains(tagInput.trim())) {
                    TextButton(onClick = { tags = tags + tagInput.trim(); tagInput = "" }) {
                        Text("+ Create \"${tagInput.trim()}\"", fontSize = 12.sp, color = ElectricViolet)
                    }
                }
                if (tags.isNotEmpty()) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        tags.forEach { tg ->
                            AssistChip(onClick = { tags = tags - tg }, label = { Text("#$tg ✕", fontSize = 10.sp) })
                        }
                    }
                }

                if (existing != null) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        IconButton(onClick = { onStartFocus(buildItem()) }) { Icon(Icons.Rounded.Timer, contentDescription = "Focus") }
                        IconButton(onClick = { onDuplicate(buildItem()) }) { Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate") }
                        IconButton(onClick = { onDelete(existing.id) }) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = Color(0xFFEF4444)) }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                onClick = { onSave(buildItem(), tags) }
            ) { Text(if (isEn) "Save" else "حفظ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (isEn) "Cancel" else "إلغاء") } }
    )

    if (showMovePicker) {
        AlertDialog(
            onDismissRequest = { showMovePicker = false },
            title = { Text(if (isEn) "Move to list" else "نقل إلى قائمة") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = listSearch, onValueChange = { listSearch = it }, placeholder = { Text(if (isEn) "Search or create..." else "بحث أو إنشاء...") }, singleLine = true)
                    state.lists.filter { it.contains(listSearch, ignoreCase = true) }.forEach { l ->
                        TextButton(onClick = { listName = l; showMovePicker = false }, modifier = Modifier.fillMaxWidth()) { Text(l) }
                    }
                    if (listSearch.isNotBlank() && state.lists.none { it.equals(listSearch.trim(), true) }) {
                        TextButton(onClick = { onAddList(listSearch.trim()); listName = listSearch.trim(); listSearch = ""; showMovePicker = false }) {
                            Text("+ Create \"${listSearch.trim()}\"", color = ElectricViolet)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showMovePicker = false }) { Text(if (isEn) "Close" else "إغلاق") } }
        )
    }
}

@Composable
private fun HabitEditorDialog(isEn: Boolean, onSave: (HabitItem) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf("💧") }
    var section by remember { mutableStateOf("Morning") }
    var frequency by remember { mutableStateOf("Daily") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEn) "New Habit" else "عادة جديدة", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(if (isEn) "Habit name" else "اسم العادة") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text(if (isEn) "Choose icon" else "اختر أيقونة", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                LazyVerticalGrid(columns = GridCells.Fixed(6), modifier = Modifier.height(150.dp)) {
                    items(HABIT_EMOJI_GALLERY) { em ->
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .padding(2.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (emoji == em) ElectricViolet.copy(0.28f) else Color.Transparent)
                                .clickable { emoji = em },
                            contentAlignment = Alignment.Center
                        ) { Text(em, fontSize = 18.sp) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Morning", "Afternoon", "Night", "Others").forEach { s ->
                        FilterChip(selected = section == s, onClick = { section = s }, label = { Text(s, fontSize = 10.sp) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Daily", "Weekly", "Interval").forEach { f ->
                        FilterChip(selected = frequency == f, onClick = { frequency = f }, label = { Text(f, fontSize = 10.sp) })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                onClick = {
                    val t = name.trim()
                    if (t.isNotEmpty()) onSave(HabitItem(UUID.randomUUID().toString(), t, emoji, section, frequency))
                }
            ) { Text(if (isEn) "Save" else "حفظ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (isEn) "Cancel" else "إلغاء") } }
    )
}

@Composable
private fun MatrixQuickAddDialog(isEn: Boolean, onSave: (String, TaskPriority) -> Unit, onDismiss: () -> Unit) {
    var title by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf(TaskPriority.HIGH) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEn) "Quick Matrix Task" else "مهمة سريعة للمصفوفة") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text(if (isEn) "Task name" else "اسم المهمة") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TaskPriority.entries.forEach { p ->
                        FilterChip(selected = priority == p, onClick = { priority = p }, label = { Text(if (isEn) p.labelEn.substringBefore(" ") else p.labelAr, fontSize = 10.sp) })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                onClick = { if (title.isNotBlank()) onSave(title.trim(), priority) }
            ) { Text(if (isEn) "Add" else "إضافة") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (isEn) "Cancel" else "إلغاء") } }
    )
}

@Composable
private fun ArrangeTasksDialog(state: AppState, isEn: Boolean, onSchedule: (TaskItem) -> Unit, onDismiss: () -> Unit) {
    val unscheduled = state.tasks.filter { !it.completed && it.startMinutes == null }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEn) "Arrange Tasks" else "ترتيب وجدولة المهام", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (unscheduled.isEmpty()) {
                    Text(if (isEn) "All tasks are scheduled!" else "كل المهام مجدولة في التقويم!", fontSize = 12.sp, color = Color.Gray)
                } else {
                    unscheduled.forEach { t ->
                        Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(t.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Text("${t.listName} • ${t.priority.labelEn}", fontSize = 10.sp, color = Color.Gray)
                                }
                                Button(
                                    onClick = { onSchedule(t) },
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) { Text(if (isEn) "Schedule" else "جدولة", fontSize = 11.sp) }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(if (isEn) "Close" else "إغلاق") } }
    )
}

@Composable
private fun SettingsDialog(state: AppState, isEn: Boolean, onUpdate: (AppState) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var url by remember { mutableStateOf(state.supabase.projectUrl) }
    var key by remember { mutableStateOf(state.supabase.anonKey) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEn) "Settings · Nexo Hub" else "الإعدادات · Nexo Hub", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Google Account Card
                Text(if (isEn) "Google Account" else "حساب Google", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Surface(shape = RoundedCornerShape(12.dp), color = ElectricViolet.copy(0.08f), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (state.supabase.isSignedIn) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(modifier = Modifier.size(36.dp).clip(CircleShape).background(ElectricViolet), contentAlignment = Alignment.Center) {
                                    Text((state.supabase.googleName.ifBlank { state.supabase.googleEmail.ifBlank { "G" } }).take(1).uppercase(), color = Color.White, fontWeight = FontWeight.ExtraBold)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(state.supabase.googleName.ifBlank { "Google User" }, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text(state.supabase.googleEmail, fontSize = 11.sp, color = Color.Gray)
                                }
                            }
                            OutlinedButton(
                                onClick = { onUpdate(state.copy(supabase = state.supabase.copy(isSignedIn = false, googleEmail = "", googleName = ""))) },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(if (isEn) "Log out" else "تسجيل الخروج", color = Color(0xFFEF4444), fontSize = 12.sp) }
                        } else {
                            OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Supabase Project URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = key, onValueChange = { key = it }, label = { Text("Anon Public Key") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Button(
                                onClick = {
                                    val trimmed = url.trim().trimEnd('/')
                                    onUpdate(state.copy(supabase = state.supabase.copy(projectUrl = trimmed, anonKey = key.trim())))
                                    if (trimmed.startsWith("https://")) {
                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("$trimmed/auth/v1/authorize?provider=google"))) }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(if (isEn) "Sign in with Google" else "تسجيل الدخول بحساب Google", fontSize = 12.sp) }
                        }
                    }
                }

                HorizontalDivider()

                // Language (Default English)
                Text(if (isEn) "Language" else "اللغة", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = isEn, onClick = { onUpdate(state.copy(language = "en")) }, label = { Text("English") })
                    FilterChip(selected = !isEn, onClick = { onUpdate(state.copy(language = "ar")) }, label = { Text("العربية") })
                }

                // Theme Mode (System Default)
                Text(if (isEn) "Theme" else "المظهر", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ThemeMode.entries.forEach { m ->
                        FilterChip(selected = state.themeMode == m, onClick = { onUpdate(state.copy(themeMode = m)) }, label = { Text(if (isEn) m.labelEn else m.labelAr, fontSize = 11.sp) })
                    }
                }

                // Sound Toggle
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (isEn) "Completion & Timer Sounds" else "أصوات الإنجاز والمؤقت", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Switch(checked = state.soundEnabled, onCheckedChange = {
                        onUpdate(state.copy(soundEnabled = it))
                        if (it) playChime(true)
                    })
                }

                HorizontalDivider()

                // Custom Tab Bar
                Text(if (isEn) "Custom Tab Bar" else "تخصيص شريط التنقل", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                NavTab.entries.forEach { tab ->
                    val checked = tab.locked || state.visibleTabs.contains(tab.id)
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (isEn) tab.labelEn else tab.labelAr, fontSize = 12.sp)
                        Checkbox(
                            checked = checked,
                            enabled = !tab.locked,
                            onCheckedChange = { c ->
                                val next = state.visibleTabs.toMutableSet()
                                if (c) next.add(tab.id) else next.remove(tab.id)
                                next.add("tasks")
                                onUpdate(state.copy(visibleTabs = next.toList()))
                            }
                        )
                    }
                }

                Text(
                    if (isEn) "Tip: Long-press your home screen → Widgets → Takt Week & Progress." else "معلومة: اضغط مطولاً على الشاشة الرئيسية ← Widgets ← Takt لإضافة ويدجت الأسبوع والتقدم.",
                    fontSize = 11.sp,
                    color = Color.Gray
                )
            }
        },
        confirmButton = {
            Button(colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet), onClick = onDismiss) {
                Text(if (isEn) "Done" else "تم")
            }
        }
    )
}
