package com.nexohub.takt.ui

import android.content.Intent
import android.net.Uri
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexohub.takt.data.*
import com.nexohub.takt.ui.theme.*
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaktApp(repository: TaktRepository) {
    var state by remember { mutableStateOf(repository.loadState()) }
    var activeTabId by remember { mutableStateOf("tasks") }
    var showSettings by remember { mutableStateOf(false) }

    fun update(newState: AppState) {
        state = newState
        repository.saveState(newState)
    }

    val isEn = state.language == "en"
    val layoutDir = if (isEn) LayoutDirection.Ltr else LayoutDirection.Rtl
    val activeTabs = remember(state.visibleTabs) {
        NavTab.entries.filter { it.locked || state.visibleTabs.contains(it.id) }
    }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
        TaktTheme(darkTheme = state.darkTheme) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(ElectricViolet),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                                Column {
                                    Text("Takt", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                                    Text("Nexo Hub", fontSize = 10.sp, color = ElectricViolet, fontWeight = FontWeight.Bold)
                                }
                            }
                        },
                        actions = {
                            IconButton(onClick = { update(state.copy(darkTheme = !state.darkTheme)) }) {
                                Icon(
                                    imageVector = if (state.darkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                    contentDescription = "Theme"
                                )
                            }
                            IconButton(onClick = { showSettings = true }) {
                                Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    )
                },
                bottomBar = {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        activeTabs.forEach { tab ->
                            val icon = when (tab) {
                                NavTab.TASKS -> Icons.Rounded.CheckBox
                                NavTab.MATRIX -> Icons.Rounded.GridView
                                NavTab.CALENDAR -> Icons.Rounded.CalendarViewWeek
                                NavTab.FOCUS -> Icons.Rounded.Timer
                                NavTab.HABITS -> Icons.Rounded.LocalFireDepartment
                            }
                            NavigationBarItem(
                                selected = activeTabId == tab.id,
                                onClick = { activeTabId = tab.id },
                                icon = { Icon(icon, contentDescription = tab.labelEn) },
                                label = { Text(if (isEn) tab.labelEn else tab.labelAr, maxLines = 1, fontSize = 11.sp) }
                            )
                        }
                    }
                }
            ) { padding ->
                Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                    when (activeTabId) {
                        "tasks" -> TasksScreen(state, isEn, onUpdate = ::update)
                        "matrix" -> MatrixScreen(state, isEn, onUpdate = ::update)
                        "calendar" -> WeeklyCalendarScreen(state, isEn, onUpdate = ::update)
                        "focus" -> FocusScreen(isEn)
                        "habits" -> HabitsScreen(state, isEn, onUpdate = ::update)
                    }
                }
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

private fun todayIso(): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    return fmt.format(Date())
}

private fun tomorrowIso(): String {
    val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
}

@Composable
private fun TasksScreen(state: AppState, isEn: Boolean, onUpdate: (AppState) -> Unit) {
    var input by remember { mutableStateOf("") }
    var selectedPriority by remember { mutableStateOf(TaskPriority.MEDIUM) }
    val today = remember { todayIso() }
    val pct = TaktLogic.completionPercent(state.tasks)

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Progress Card
        Surface(shape = RoundedCornerShape(16.dp), tonalElevation = 2.dp, color = MaterialTheme.colorScheme.surface) {
            Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (isEn) "Today's Progress" else "إنجاز اليوم", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text("$pct%", fontWeight = FontWeight.ExtraBold, color = ElectricViolet, fontSize = 13.sp)
                }
                LinearProgressIndicator(
                    progress = { pct / 100f },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(8.dp)),
                    color = ElectricViolet
                )
            }
        }

        // Quick Add
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text(if (isEn) "Add a task..." else "أضف مهمة جديدة...") },
                modifier = Modifier.weight(1f),
                singleLine = true,
                shape = RoundedCornerShape(14.dp)
            )
            Button(
                onClick = {
                    val trimmed = input.trim()
                    if (trimmed.isNotEmpty()) {
                        val item = TaskItem(
                            id = UUID.randomUUID().toString(),
                            title = trimmed,
                            priority = selectedPriority,
                            dueDateIso = today
                        )
                        onUpdate(state.copy(tasks = listOf(item) + state.tasks))
                        input = ""
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                modifier = Modifier.height(52.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
            }
        }

        // Priority Chips
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TaskPriority.entries.forEach { p ->
                FilterChip(
                    selected = selectedPriority == p,
                    onClick = { selectedPriority = p },
                    label = { Text(if (isEn) p.labelEn else p.labelAr, fontSize = 11.sp) }
                )
            }
        }

        // List
        if (state.tasks.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    if (isEn) "No tasks yet. Add your first task above!" else "لا توجد مهام بعد. أضف أول مهمة من الأعلى!",
                    color = Color.Gray,
                    fontSize = 13.sp
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.tasks, key = { it.id }) { task ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth().border(1.dp, ElectricViolet.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Checkbox(
                                checked = task.completed,
                                onCheckedChange = { checked ->
                                    onUpdate(state.copy(tasks = state.tasks.map { if (it.id == task.id) it.copy(completed = checked) else it }))
                                },
                                colors = CheckboxDefaults.colors(checkedColor = ElectricViolet)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = task.title,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None
                                )
                                Text(
                                    text = "${if (isEn) task.priority.labelEn else task.priority.labelAr} • ${task.dueDateIso.ifBlank { if (isEn) "No date" else "بدون تاريخ" }}",
                                    fontSize = 11.sp,
                                    color = Color.Gray
                                )
                            }
                            IconButton(onClick = { onUpdate(state.copy(tasks = state.tasks.filterNot { it.id == task.id })) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = Color.Gray)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MatrixScreen(state: AppState, isEn: Boolean, onUpdate: (AppState) -> Unit) {
    val today = remember { todayIso() }
    val tomorrow = remember { tomorrowIso() }
    val active = remember(state.tasks) { state.tasks.filter { !it.completed } }

    val quads = listOf(
        Triple(MatrixQuadrant.Q1_DO_FIRST, if (isEn) "Do First" else "عاجل ومهم", Color(0xFFEF4444)),
        Triple(MatrixQuadrant.Q2_SCHEDULE, if (isEn) "Schedule" else "مهم وغير عاجل", AmberWarn),
        Triple(MatrixQuadrant.Q3_DELEGATE, if (isEn) "Delegate" else "عاجل وغير مهم", SkyInfo),
        Triple(MatrixQuadrant.Q4_ELIMINATE, if (isEn) "Eliminate" else "غير عاجل وغير مهم", Color(0xFF64748B))
    )

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(if (isEn) "Eisenhower Matrix" else "مصفوفة أيزنهاور", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
        quads.chunked(2).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (qKey, title, color) ->
                    val items = active.filter { TaktLogic.classifyQuadrant(it, today, tomorrow) == qKey }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = color.copy(alpha = 0.10f),
                        modifier = Modifier.weight(1f).heightIn(min = 160.dp).border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
                                Text(title, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (items.isEmpty()) {
                                Text(if (isEn) "Empty" else "فارغ", fontSize = 11.sp, color = Color.Gray)
                            } else {
                                items.forEach { t ->
                                    Text(
                                        "• ${t.title}",
                                        fontSize = 12.sp,
                                        modifier = Modifier.clickable {
                                            onUpdate(state.copy(tasks = state.tasks.map { if (it.id == t.id) it.copy(completed = true) else it }))
                                        }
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

@Composable
private fun WeeklyCalendarScreen(state: AppState, isEn: Boolean, onUpdate: (AppState) -> Unit) {
    val days = if (isEn) listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
    else listOf("أحد", "إثن", "ثلا", "أرب", "خمي", "جمع", "سبت")
    val hours = (6..23).toList()

    var addTarget by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var blockTitle by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        Text(
            if (isEn) "Weekly Time-Blocking" else "التقويم الأسبوعي (Time-Blocking)",
            fontWeight = FontWeight.ExtraBold,
            fontSize = 16.sp,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        Row(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            // Hour Labels
            Column(modifier = Modifier.width(42.dp)) {
                Spacer(modifier = Modifier.height(28.dp))
                hours.forEach { h ->
                    Box(modifier = Modifier.height(44.dp), contentAlignment = Alignment.TopCenter) {
                        Text(String.format(Locale.US, "%02d:00", h), fontSize = 9.sp, color = Color.Gray)
                    }
                }
            }
            // Days Grid
            Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                days.forEachIndexed { dayIdx, dayName ->
                    Column(modifier = Modifier.width(86.dp).padding(horizontal = 2.dp)) {
                        Box(modifier = Modifier.fillMaxWidth().height(28.dp), contentAlignment = Alignment.Center) {
                            Text(dayName, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        hours.forEach { h ->
                            val existing = state.blocks.firstOrNull { it.dayIndex == dayIdx && h >= it.startHour && h < it.endHour }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .padding(vertical = 1.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (existing != null) ElectricViolet.copy(alpha = 0.85f) else MaterialTheme.colorScheme.surface)
                                    .border(0.5.dp, Color.Gray.copy(alpha = 0.18f), RoundedCornerShape(6.dp))
                                    .clickable {
                                        if (existing != null) {
                                            onUpdate(state.copy(blocks = state.blocks.filterNot { it.id == existing.id }))
                                        } else {
                                            addTarget = dayIdx to h
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (existing != null && existing.startHour == h) {
                                    Text(existing.title, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 3.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    addTarget?.let { (d, h) ->
        AlertDialog(
            onDismissRequest = { addTarget = null },
            title = { Text(if (isEn) "Add Time Block (${days[d]} $h:00)" else "إضافة كتلة وقت (${days[d]} $h:00)") },
            text = {
                OutlinedTextField(
                    value = blockTitle,
                    onValueChange = { blockTitle = it },
                    placeholder = { Text(if (isEn) "e.g. Deep Work" else "مثال: جلسة تركيز") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                    onClick = {
                        val title = blockTitle.trim().ifBlank { if (isEn) "Focus" else "تركيز" }
                        onUpdate(state.copy(blocks = state.blocks + TimeBlock(UUID.randomUUID().toString(), d, h, (h + 1).coerceAtMost(24), title)))
                        blockTitle = ""
                        addTarget = null
                    }
                ) { Text(if (isEn) "Add" else "إضافة") }
            },
            dismissButton = { TextButton(onClick = { addTarget = null }) { Text(if (isEn) "Cancel" else "إلغاء") } }
        )
    }
}

@Composable
private fun FocusScreen(isEn: Boolean) {
    var focusMode by remember { mutableStateOf(true) }
    var secondsLeft by remember { mutableIntStateOf(25 * 60) }
    var running by remember { mutableStateOf(false) }

    LaunchedEffect(running) {
        while (running && secondsLeft > 0) {
            delay(1000L)
            secondsLeft--
        }
        if (secondsLeft == 0) running = false
    }

    val mins = secondsLeft / 60
    val secs = secondsLeft % 60

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = focusMode,
                onClick = { focusMode = true; running = false; secondsLeft = 25 * 60 },
                label = { Text(if (isEn) "Focus (25m)" else "تركيز (25 د)") }
            )
            FilterChip(
                selected = !focusMode,
                onClick = { focusMode = false; running = false; secondsLeft = 5 * 60 },
                label = { Text(if (isEn) "Break (5m)" else "استراحة (5 د)") }
            )
        }
        Spacer(modifier = Modifier.height(32.dp))
        Box(
            modifier = Modifier
                .size(220.dp)
                .clip(CircleShape)
                .border(10.dp, if (focusMode) ElectricViolet else EmeraldOk, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                String.format(Locale.US, "%02d:%02d", mins, secs),
                fontSize = 48.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
        Spacer(modifier = Modifier.height(32.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = { running = !running },
                colors = ButtonDefaults.buttonColors(containerColor = if (focusMode) ElectricViolet else EmeraldOk),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(if (running) (if (isEn) "Pause" else "إيقاف") else (if (isEn) "Start" else "ابدأ"))
            }
            OutlinedButton(
                onClick = { running = false; secondsLeft = if (focusMode) 25 * 60 else 5 * 60 },
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(if (isEn) "Reset" else "إعادة")
            }
        }
    }
}

@Composable
private fun HabitsScreen(state: AppState, isEn: Boolean, onUpdate: (AppState) -> Unit) {
    var input by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text(if (isEn) "New habit..." else "عادة جديدة...") },
                modifier = Modifier.weight(1f),
                singleLine = true,
                shape = RoundedCornerShape(14.dp)
            )
            Button(
                onClick = {
                    val t = input.trim()
                    if (t.isNotEmpty()) {
                        onUpdate(state.copy(habits = state.habits + HabitItem(UUID.randomUUID().toString(), t)))
                        input = ""
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.height(52.dp)
            ) { Icon(Icons.Rounded.Add, contentDescription = null) }
        }

        if (state.habits.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(if (isEn) "No habits yet. Start building streaks!" else "لا توجد عادات بعد. ابدأ ببناء استمراريتك!", color = Color.Gray, fontSize = 13.sp)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.habits, key = { it.id }) { habit ->
                    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${habit.emoji} ${habit.title}", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(if (isEn) "Streak: ${habit.streakDays} days" else "الاستمرارية: ${habit.streakDays} يوم", fontSize = 11.sp, color = Color.Gray)
                            }
                            Button(
                                onClick = {
                                    onUpdate(state.copy(habits = state.habits.map { if (it.id == habit.id) TaktLogic.toggleHabitToday(it) else it }))
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = if (habit.doneToday) EmeraldOk else ElectricViolet),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(if (habit.doneToday) (if (isEn) "Done ✓" else "تمت ✓") else (if (isEn) "Check" else "إنجاز"), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsDialog(
    state: AppState,
    isEn: Boolean,
    onUpdate: (AppState) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var url by remember { mutableStateOf(state.supabase.projectUrl) }
    var key by remember { mutableStateOf(state.supabase.anonKey) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEn) "Settings · Nexo Hub" else "الإعدادات · Nexo Hub", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Language Switch
                Text(if (isEn) "Language" else "اللغة / Language", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !isEn,
                        onClick = { onUpdate(state.copy(language = "ar")) },
                        label = { Text("العربية (RTL)") }
                    )
                    FilterChip(
                        selected = isEn,
                        onClick = { onUpdate(state.copy(language = "en")) },
                        label = { Text("English (LTR)") }
                    )
                }

                HorizontalDivider()

                // Customizable Bottom Tabs
                Text(if (isEn) "Bottom Navigation Tabs" else "تخصيص الشريط السفلي", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                NavTab.entries.forEach { tab ->
                    val checked = tab.locked || state.visibleTabs.contains(tab.id)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(if (isEn) tab.labelEn else tab.labelAr, fontSize = 13.sp)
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

                HorizontalDivider()

                // Supabase + Google Auth Config
                Text(if (isEn) "Supabase & Google Account (Free)" else "حساب Google و Supabase (مجاني)", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Project URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    label = { Text("Anon Public Key") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val trimmedUrl = url.trim().trimEnd('/')
                        onUpdate(state.copy(supabase = state.supabase.copy(projectUrl = trimmedUrl, anonKey = key.trim())))
                        if (trimmedUrl.startsWith("https://")) {
                            val authUrl = "$trimmedUrl/auth/v1/authorize?provider=google"
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(authUrl)))
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(if (isEn) "Save & Sign in with Google" else "حفظ وتسجيل الدخول بحساب Google", fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                onClick = {
                    onUpdate(state.copy(supabase = state.supabase.copy(projectUrl = url.trim(), anonKey = key.trim())))
                    onDismiss()
                }
            ) { Text(if (isEn) "Done" else "تم") }
        }
    )
}
