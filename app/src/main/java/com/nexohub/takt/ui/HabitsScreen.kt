package com.nexohub.takt.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nexohub.takt.data.*
import com.nexohub.takt.ui.theme.TaktPurple
import com.nexohub.takt.ui.theme.TaktPurpleGlow

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HabitsScreen(
    habits: List<HabitItem>,
    settings: TaktSettings,
    onToggleHabitDate: (String, String) -> Unit,
    onSkipHabitDate: (String, String) -> Unit,
    onAddHabitLog: (String, HabitLogEntry) -> Unit,
    onSaveHabit: (HabitItem) -> Unit,
    onDeleteHabit: (String) -> Unit,
    onExportCsvNow: () -> Unit,
    onToggleAutoCsv: (Boolean) -> Unit
) {
    val isAr = settings.language == "ar"
    val todayIso = TaktDates.todayIso()
    var weekOffset by remember { mutableIntStateOf(0) }
    var selectedDateIso by remember { mutableStateOf(todayIso) }
    var showGallery by remember { mutableStateOf(false) }
    var editingHabit by remember { mutableStateOf<HabitItem?>(null) }
    var logPopupHabit by remember { mutableStateOf<HabitItem?>(null) }
    var detailsHabit by remember { mutableStateOf<HabitItem?>(null) }
    var showSettingsMenu by remember { mutableStateOf(false) }
    var collapsedSections by remember { mutableStateOf(setOf<HabitSection>()) }

    val weekDays = remember(weekOffset, settings.startDayOfWeek) {
        TaktDates.weekDaysIso(weekOffset, settings.startDayOfWeek)
    }

    val swipeWeekModifier = Modifier.pointerInput(Unit) {
        var totalDrag = 0f
        detectHorizontalDragGestures(
            onDragStart = { totalDrag = 0f },
            onHorizontalDrag = { _, dragAmount -> totalDrag += dragAmount },
            onDragEnd = {
                if (totalDrag > 90f) {
                    weekOffset--
                } else if (totalDrag < -90f) {
                    weekOffset++
                }
                totalDrag = 0f
            },
            onDragCancel = { totalDrag = 0f }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Minimal header (no < > arrows, no top small + icon)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (isAr) "العادات" else "Habit",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    TaktDates.monthShortLabel(weekOffset, settings.startDayOfWeek),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (weekOffset != 0 || selectedDateIso != todayIso) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(TaktPurple.copy(alpha = 0.2f))
                            .noRippleClickable {
                                weekOffset = 0
                                selectedDateIso = todayIso
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            if (isAr) "اليوم" else "Today",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TaktPurpleGlow
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                Box {
                    IconButton(onClick = { showSettingsMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Habit Settings")
                    }
                    DropdownMenu(expanded = showSettingsMenu, onDismissRequest = { showSettingsMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(if (isAr) "تصدير سجل العادات (CSV)" else "Export Habit Log (CSV)") },
                            leadingIcon = { Icon(Icons.Default.FileDownload, null) },
                            onClick = {
                                onExportCsvNow()
                                showSettingsMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(if (isAr) "تصدير أسبوعي تلقائي" else "Auto Weekly CSV")
                                    Spacer(Modifier.width(8.dp))
                                    Checkbox(checked = settings.autoWeeklyHabitCsv, onCheckedChange = null)
                                }
                            },
                            onClick = {
                                onToggleAutoCsv(!settings.autoWeeklyHabitCsv)
                                showSettingsMenu = false
                            }
                        )
                    }
                }
            }

            // Swipeable 7-day strip (no rectangular ripple)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(swipeWeekModifier)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                weekDays.forEach { iso ->
                    val isSelected = iso == selectedDateIso
                    val isToday = iso == todayIso
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                when {
                                    isSelected -> TaktPurple
                                    isToday -> TaktPurple.copy(alpha = 0.2f)
                                    else -> Color.Transparent
                                }
                            )
                            .noRippleClickable { selectedDateIso = iso }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            TaktDates.shortDayName(iso).take(1),
                            fontSize = 11.sp,
                            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "${TaktDates.dayNumber(iso)}",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Main list body (also supports horizontal swipe to change weeks)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .then(swipeWeekModifier)
            ) {
                if (habits.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("✨", fontSize = 40.sp)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                if (isAr) "لا توجد عادات بعد" else "No habits yet",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = { showGallery = true },
                                colors = ButtonDefaults.buttonColors(containerColor = TaktPurple),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(if (isAr) "إضافة عادة" else "Add Habit")
                            }
                        }
                    }
                } else {
                    val orderedSections = listOf(
                        HabitSection.MORNING,
                        HabitSection.AFTERNOON,
                        HabitSection.NIGHT,
                        HabitSection.OTHERS
                    )
                    val grouped = remember(habits) {
                        orderedSections.mapNotNull { sec ->
                            val items = habits.filter { it.section == sec }
                            if (items.isNotEmpty()) sec to items else null
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 92.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        grouped.forEach { (sec, list) ->
                            val isCollapsed = sec in collapsedSections
                            item(key = "hsec_${sec.name}") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .noRippleClickable {
                                            collapsedSections = if (isCollapsed) collapsedSections - sec else collapsedSections + sec
                                        }
                                        .padding(horizontal = 4.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        if (isAr) sec.labelAr else sec.labelEn,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "${list.size}",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                    )
                                    Spacer(Modifier.weight(1f))
                                    Icon(
                                        if (isCollapsed) Icons.Default.ChevronRight else Icons.Default.ExpandMore,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            if (!isCollapsed) {
                                items(list, key = { it.id }) { habit ->
                                    val doneToday = selectedDateIso in habit.completedDates
                                    val skippedToday = selectedDateIso in habit.skippedDates
                                    val totalDays = habit.completedDates.distinct().size
                                    val monoColor = parseHexColor(habit.monogramColorHex)
                                    val progressLabel = if (habit.goalDays > 0) {
                                        "$totalDays/${habit.goalDays}"
                                    } else {
                                        if (isAr) "$totalDays يوم" else "$totalDays Total Days"
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { detailsHabit = habit }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            // Circular colored icon / check toggle
                                            Box(
                                                modifier = Modifier
                                                    .size(38.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        when {
                                                            doneToday -> TaktPurple
                                                            skippedToday -> Color(0xFF64748B)
                                                            habit.monogramLetter.isNotBlank() -> monoColor
                                                            else -> monoColor.copy(alpha = 0.22f)
                                                        }
                                                    )
                                                    .clickable {
                                                        onToggleHabitDate(habit.id, selectedDateIso)
                                                        if (!doneToday && habit.autoPopupLog) {
                                                            logPopupHabit = habit
                                                        }
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                when {
                                                    doneToday -> Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(20.dp))
                                                    skippedToday -> Text("–", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                                    habit.customImageUri.isNotBlank() -> Icon(Icons.Default.Image, null, tint = TaktPurpleGlow, modifier = Modifier.size(18.dp))
                                                    habit.monogramLetter.isNotBlank() -> Text(habit.monogramLetter.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                                    else -> Text(habit.icon, fontSize = 19.sp)
                                                }
                                            }

                                            Spacer(Modifier.width(12.dp))

                                            Text(
                                                habit.name,
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 15.sp,
                                                color = if (doneToday) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )

                                            Spacer(Modifier.width(10.dp))

                                            Text(
                                                progressLabel,
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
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

        // Circular + FAB (matching Tasks & Calendar)
        FloatingActionButton(
            onClick = { showGallery = true },
            shape = CircleShape,
            containerColor = TaktPurple,
            contentColor = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        ) {
            Icon(Icons.Default.Add, contentDescription = if (isAr) "إضافة عادة" else "Add Habit")
        }
    }

    if (showGallery) {
        HabitGalleryFullScreen(
            isAr = isAr,
            onCreateCustom = {
                showGallery = false
                editingHabit = HabitItem(name = "")
            },
            onPickPreset = { preset ->
                showGallery = false
                editingHabit = HabitItem(
                    name = if (isAr) preset.nameAr else preset.nameEn,
                    icon = preset.icon,
                    section = preset.section,
                    quote = preset.quote
                )
            },
            onDismiss = { showGallery = false }
        )
    }

    editingHabit?.let { draft ->
        HabitCreatorWizardDialog(
            initial = draft,
            isAr = isAr,
            onSave = {
                onSaveHabit(it)
                editingHabit = null
            },
            onDelete = {
                onDeleteHabit(draft.id)
                editingHabit = null
            },
            onDismiss = { editingHabit = null }
        )
    }

    logPopupHabit?.let { h ->
        HabitLogMoodDialog(
            habit = h,
            dateIso = selectedDateIso,
            isAr = isAr,
            onSave = { mood, note ->
                onAddHabitLog(h.id, HabitLogEntry(dateIso = selectedDateIso, mood = mood, note = note))
                logPopupHabit = null
            },
            onDismiss = { logPopupHabit = null }
        )
    }

    detailsHabit?.let { h ->
        val fresh = habits.firstOrNull { it.id == h.id } ?: h
        HabitDetailsDialog(
            habit = fresh,
            selectedDateIso = selectedDateIso,
            isAr = isAr,
            onToggleSkip = { onSkipHabitDate(fresh.id, selectedDateIso) },
            onEdit = {
                detailsHabit = null
                editingHabit = fresh
            },
            onDismiss = { detailsHabit = null }
        )
    }
}

@Composable
private fun HabitLogMoodDialog(
    habit: HabitItem,
    dateIso: String,
    isAr: Boolean,
    onSave: (Int, String) -> Unit,
    onDismiss: () -> Unit
) {
    val moods = listOf("😣", "😕", "😐", "🙂", "😄")
    var selectedMood by remember { mutableIntStateOf(4) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isAr) "سجل العادة: ${habit.name}" else "Habit Log: ${habit.name}", fontSize = 17.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(dateIso, fontSize = 12.sp, color = TaktPurpleGlow)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    moods.forEachIndexed { idx, emoji ->
                        val active = selectedMood == idx + 1
                        Text(
                            emoji,
                            fontSize = if (active) 32.sp else 24.sp,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) TaktPurple.copy(alpha = 0.25f) else Color.Transparent)
                                .clickable { selectedMood = idx + 1 }
                                .padding(6.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    placeholder = { Text(if (isAr) "بم تفكر اليوم؟" else "What do you have in mind?") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(selectedMood, note.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = TaktPurple)
            ) { Text(if (isAr) "حفظ" else "SAVE") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isAr) "إلغاء" else "CANCEL") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HabitDetailsDialog(
    habit: HabitItem,
    selectedDateIso: String,
    isAr: Boolean,
    onToggleSkip: () -> Unit,
    onEdit: () -> Unit,
    onDismiss: () -> Unit
) {
    val last30 = (29 downTo 0).map { TaktDates.offsetFromTodayIso(-it) }
    val skippedToday = selectedDateIso in habit.skippedDates
    val streak = TaktDates.computeStreak(habit.completedDates, habit.skippedDates)
    val totalDays = habit.completedDates.distinct().size

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(habit.monogramLetter.ifBlank { habit.icon }, fontSize = 22.sp)
                Text(habit.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (habit.quote.isNotBlank()) {
                    Text(
                        habit.quote,
                        fontSize = 13.sp,
                        color = TaktPurpleGlow
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("$streak", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TaktPurpleGlow)
                            Text(if (isAr) "السلسلة الحالية" else "Current Streak", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("$totalDays", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TaktPurpleGlow)
                            Text(if (isAr) "إجمالي الأيام" else "Total Days", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                OutlinedButton(
                    onClick = onToggleSkip,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        when {
                            skippedToday && isAr -> "إلغاء التخطي لهذا اليوم"
                            skippedToday -> "Undo Skip for $selectedDateIso"
                            isAr -> "تخطي هذا اليوم"
                            else -> "Skip $selectedDateIso"
                        }
                    )
                }
                Text(
                    if (isAr) "آخر 30 يوماً" else "Last 30 days",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    last30.forEach { iso ->
                        val color = when {
                            iso in habit.completedDates -> TaktPurple
                            iso in habit.skippedDates -> Color(0xFF64748B)
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(color)
                        )
                    }
                }
                if (habit.logs.isNotEmpty()) {
                    HorizontalDivider()
                    Text(if (isAr) "آخر الملاحظات:" else "Recent logs:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    habit.logs.takeLast(3).reversed().forEach { log ->
                        Text("${log.dateIso}: ${log.note.ifBlank { "Mood ${log.mood}/5" }}", fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onEdit) { Text(if (isAr) "تعديل" else "Edit") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isAr) "إغلاق" else "Close") }
        }
    )
}

@Composable
private fun HabitGalleryFullScreen(
    isAr: Boolean,
    onCreateCustom: () -> Unit,
    onPickPreset: (HabitPreset) -> Unit,
    onDismiss: () -> Unit
) {
    var cat by remember { mutableStateOf("Suggested") }
    val presets = if (cat == "Suggested") TaktHabitCatalog.presets else TaktHabitCatalog.presets.filter { it.category == cat }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Top bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        if (isAr) "معرض العادات" else "Gallery",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Category borderless pill tabs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TaktHabitCatalog.categories.forEach { c ->
                        val active = cat == c
                        val label = when (c) {
                            "Suggested" -> if (isAr) "مقترحة" else "Suggested"
                            "Health" -> if (isAr) "الصحة" else "Health"
                            "Sports" -> if (isAr) "الرياضة" else "Sports"
                            "Mindset" -> if (isAr) "التركيز" else "Mindset"
                            else -> c
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (active) TaktPurple.copy(alpha = 0.22f) else Color.Transparent)
                                .noRippleClickable { cat = c }
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(
                                label,
                                fontSize = 13.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) TaktPurpleGlow else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Roomy preset list
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(presets, key = { it.nameEn }) { p ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPickPreset(p) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(TaktPurple.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(p.icon, fontSize = 22.sp)
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        if (isAr) p.nameAr else p.nameEn,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.sp
                                    )
                                    if (p.quote.isNotBlank()) {
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            p.quote,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(TaktPurple.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Add, null, tint = TaktPurpleGlow, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                // Pinned bottom button: Create a new habit
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Button(
                        onClick = onCreateCustom,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(containerColor = TaktPurple)
                    ) {
                        Icon(Icons.Default.Add, null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (isAr) "إنشاء عادة جديدة" else "Create a new habit",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HabitCreatorWizardDialog(
    initial: HabitItem,
    isAr: Boolean,
    onSave: (HabitItem) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var step by remember { mutableIntStateOf(0) } // 0 = Identity, 1 = Schedule & Goal
    var name by remember { mutableStateOf(initial.name) }
    var icon by remember { mutableStateOf(initial.icon) }
    var customUri by remember { mutableStateOf(initial.customImageUri) }
    var monogram by remember { mutableStateOf(initial.monogramLetter) }
    var monoColor by remember { mutableStateOf(initial.monogramColorHex) }
    var quote by remember { mutableStateOf(initial.quote) }
    var frequency by remember { mutableStateOf(initial.frequency) }
    var goalUnit by remember { mutableStateOf(initial.goalUnit) }
    var goalTarget by remember { mutableIntStateOf(initial.goalTarget) }
    var goalDays by remember { mutableIntStateOf(initial.goalDays) }
    var autoPopup by remember { mutableStateOf(initial.autoPopupLog) }
    var section by remember { mutableStateOf(initial.section) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            customUri = uri.toString()
            monogram = ""
        }
    }

    val isEditingExisting = initial.name.isNotBlank()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                // Top bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { if (step == 1) step = 0 else onDismiss() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        when {
                            isEditingExisting && isAr -> "تعديل العادة"
                            isEditingExisting -> "Edit Habit"
                            isAr -> "عادة جديدة"
                            else -> "New Habit"
                        },
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "${step + 1}/2",
                        fontSize = 12.sp,
                        color = TaktPurpleGlow,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(end = 6.dp)
                    )
                    if (isEditingExisting) {
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = Color(0xFFEF4444))
                        }
                    }
                }

                // Step content with horizontal slide
                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        val dir = if (targetState > initialState) 1 else -1
                        (slideInHorizontally(tween(220)) { w -> dir * w / 3 } + fadeIn(tween(180))) togetherWith
                            (slideOutHorizontally(tween(220)) { w -> -dir * w / 3 } + fadeOut(tween(140)))
                    },
                    modifier = Modifier.weight(1f),
                    label = "habitWizardStep"
                ) { currentStep ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        if (currentStep == 0) {
                            // Live Preview Circle + Name
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(CircleShape)
                                        .background(parseHexColor(monoColor)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    when {
                                        customUri.isNotBlank() -> Icon(Icons.Default.Image, null, tint = Color.White, modifier = Modifier.size(34.dp))
                                        monogram.isNotBlank() -> Text(monogram.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 32.sp)
                                        else -> Text(icon, fontSize = 34.sp)
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = name,
                                onValueChange = { name = it },
                                label = { Text(if (isAr) "اسم العادة" else "Name") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            // Icon picker
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    if (isAr) "الأيقونة (أو + صورة من الهاتف)" else "Icon (or + from device)",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(TaktPurple)
                                            .clickable { imagePicker.launch("image/*") },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = "Pick Image", tint = Color.White, modifier = Modifier.size(20.dp))
                                    }
                                    TaktHabitCatalog.emojis.take(19).forEach { em ->
                                        val isPicked = icon == em && monogram.isBlank() && customUri.isBlank()
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(if (isPicked) TaktPurple.copy(alpha = 0.28f) else MaterialTheme.colorScheme.surface)
                                                .border(if (isPicked) 2.dp else 0.dp, TaktPurple, CircleShape)
                                                .clickable {
                                                    icon = em
                                                    monogram = ""
                                                    customUri = ""
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(em, fontSize = 20.sp)
                                        }
                                    }
                                }
                            }

                            // Monogram letter + Color dots
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                OutlinedTextField(
                                    value = monogram,
                                    onValueChange = { monogram = it.take(1) },
                                    label = { Text(if (isAr) "حرف (A)" else "Letter (A)") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.width(120.dp)
                                )
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TaktHabitCatalog.monogramColors.forEach { hex ->
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(parseHexColor(hex))
                                                .border(if (monoColor == hex) 2.dp else 0.dp, Color.White, CircleShape)
                                                .clickable { monoColor = hex }
                                        )
                                    }
                                }
                            }

                            // Quote with refresh
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = quote,
                                    onValueChange = { quote = it },
                                    label = { Text(if (isAr) "اقتباس تحفيزي" else "Quote") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { quote = TaktHabitCatalog.quotes.random() }) {
                                    Icon(Icons.Default.Refresh, contentDescription = "Random Quote", tint = TaktPurpleGlow)
                                }
                            }
                        } else {
                            // Step 2: Frequency, Goal, Goal Days, Section, Auto Pop-up
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    if (isAr) "التكرار" else "Frequency",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    HabitFrequency.values().forEach { f ->
                                        val active = frequency == f
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(if (active) TaktPurple else MaterialTheme.colorScheme.surface)
                                                .noRippleClickable { frequency = f }
                                                .padding(horizontal = 16.dp, vertical = 9.dp)
                                        ) {
                                            Text(
                                                if (isAr) f.labelAr else f.labelEn,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = if (active) Color.White else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }

                            // Goal target & unit
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    if (isAr) "الهدف اليومي" else "Goal",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        IconButton(onClick = { if (goalTarget > 1) goalTarget-- }) {
                                            Icon(Icons.Default.Remove, null)
                                        }
                                        Text("$goalTarget", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                        IconButton(onClick = { goalTarget++ }) {
                                            Icon(Icons.Default.Add, null)
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            TaktHabitCatalog.goalUnits.forEach { u ->
                                                val active = goalUnit == u
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(50))
                                                        .background(if (active) TaktPurple.copy(alpha = 0.25f) else Color.Transparent)
                                                        .noRippleClickable { goalUnit = u }
                                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                                ) {
                                                    Text(
                                                        u,
                                                        fontSize = 12.sp,
                                                        color = if (active) TaktPurpleGlow else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Goal Days
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    if (isAr) "مدة الهدف (أيام)" else "Goal Days",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(0 to "Forever", 7 to "7d", 21 to "21d", 30 to "30d", 100 to "100d").forEach { (d, lbl) ->
                                        val active = goalDays == d
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(if (active) TaktPurple else MaterialTheme.colorScheme.surface)
                                                .noRippleClickable { goalDays = d }
                                                .padding(horizontal = 14.dp, vertical = 8.dp)
                                        ) {
                                            Text(
                                                lbl,
                                                fontSize = 12.sp,
                                                color = if (active) Color.White else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }

                            // Section
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    if (isAr) "القسم" else "Section",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    HabitSection.values().forEach { sec ->
                                        val active = section == sec
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(if (active) TaktPurple else MaterialTheme.colorScheme.surface)
                                                .noRippleClickable { section = sec }
                                                .padding(horizontal = 14.dp, vertical = 8.dp)
                                        ) {
                                            Text(
                                                if (isAr) sec.labelAr else sec.labelEn,
                                                fontSize = 12.sp,
                                                color = if (active) Color.White else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }

                            // Auto popup
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        if (isAr) "إظهار نافذة المزاج تلقائياً" else "Auto pop-up of habit log",
                                        modifier = Modifier.weight(1f),
                                        fontSize = 14.sp
                                    )
                                    Switch(checked = autoPopup, onCheckedChange = { autoPopup = it })
                                }
                            }
                        }
                    }
                }

                // Bottom action button: Next / Save
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    if (step == 0) {
                        Button(
                            onClick = { step = 1 },
                            enabled = name.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = TaktPurple)
                        ) {
                            Text(
                                if (isAr) "التالي" else "Next",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else {
                        Button(
                            onClick = {
                                if (name.isNotBlank()) {
                                    onSave(
                                        initial.copy(
                                            name = name.trim(),
                                            icon = icon,
                                            customImageUri = customUri,
                                            monogramLetter = monogram.trim(),
                                            monogramColorHex = monoColor,
                                            quote = quote.trim(),
                                            frequency = frequency,
                                            goalUnit = goalUnit,
                                            goalTarget = goalTarget,
                                            goalDays = goalDays,
                                            section = section,
                                            autoPopupLog = autoPopup
                                        )
                                    )
                                }
                            },
                            enabled = name.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = TaktPurple)
                        ) {
                            Text(
                                if (isAr) "حفظ" else "Save",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}
