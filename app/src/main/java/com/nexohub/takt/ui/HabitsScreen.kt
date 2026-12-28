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
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nexohub.takt.data.*
import com.nexohub.takt.ui.theme.TaktPurple
import com.nexohub.takt.ui.theme.TaktPurpleGlow
import java.util.Calendar
import java.util.Locale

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
    var achievedHabit by remember { mutableStateOf<HabitItem?>(null) }
    var detailsHabit by remember { mutableStateOf<HabitItem?>(null) }
    var showSettingsMenu by remember { mutableStateOf(false) }
    var collapsedSections by remember { mutableStateOf(setOf<String>()) }

    val weekDays = remember(weekOffset, settings.startDayOfWeek) {
        TaktDates.weekDaysIso(weekOffset, settings.startDayOfWeek)
    }

    val existingCustomSections = remember(habits) {
        habits.mapNotNull { it.customSectionName.trim().takeIf { s -> s.isNotEmpty() } }.distinct()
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

            // Main list body (supports horizontal swipe to switch weeks)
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
                    val orderedDefaults = listOf(
                        HabitSection.MORNING,
                        HabitSection.AFTERNOON,
                        HabitSection.NIGHT,
                        HabitSection.OTHERS
                    )
                    val dayHabits = remember(habits, selectedDateIso) {
                        habits.filter { TaktDates.habitOccursOnDate(it, selectedDateIso) }
                    }
                    val grouped = remember(dayHabits, isAr) {
                        buildList<Pair<String, List<HabitItem>>> {
                            orderedDefaults.forEach { sec ->
                                val items = dayHabits.filter { it.customSectionName.isBlank() && it.section == sec }
                                if (items.isNotEmpty()) add((if (isAr) sec.labelAr else sec.labelEn) to items)
                            }
                            dayHabits
                                .filter { it.customSectionName.isNotBlank() }
                                .groupBy { it.customSectionName.trim() }
                                .forEach { (name, items) -> add(name to items) }
                        }
                    }

                    if (dayHabits.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                if (isAr) "لا توجد عادات مجدولة لهذا اليوم" else "No habits scheduled for this day",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 14.sp
                            )
                        }
                    } else LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 92.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        grouped.forEach { (secLabel, list) ->
                            val isCollapsed = secLabel in collapsedSections
                            item(key = "hsec_$secLabel") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .noRippleClickable {
                                            collapsedSections = if (isCollapsed) collapsedSections - secLabel else collapsedSections + secLabel
                                        }
                                        .padding(horizontal = 4.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        secLabel,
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
                                                        if (!doneToday) {
                                                            if (habit.autoPopupLog) {
                                                                logPopupHabit = habit
                                                            } else {
                                                                achievedHabit = habit.copy(
                                                                    completedDates = (habit.completedDates + selectedDateIso).distinct()
                                                                )
                                                            }
                                                        }
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                when {
                                                    doneToday -> Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(20.dp))
                                                    skippedToday -> Text("–", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                                    habit.customImageUri.isNotBlank() -> HabitAvatarImage(habit.customImageUri, Modifier.fillMaxSize())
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

                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(
                                                        if (skippedToday) Color(0xFF64748B).copy(alpha = 0.35f)
                                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                                    )
                                                    .clickable {
                                                        val nextSkipped = if (skippedToday) {
                                                            habit.skippedDates - selectedDateIso
                                                        } else {
                                                            (habit.skippedDates + selectedDateIso).distinct()
                                                        }
                                                        val nextCompleted = if (!skippedToday) {
                                                            habit.completedDates - selectedDateIso
                                                        } else habit.completedDates
                                                        onSaveHabit(habit.copy(skippedDates = nextSkipped, completedDates = nextCompleted))
                                                    }
                                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                Text(
                                                    if (skippedToday) (if (isAr) "متخطى" else "Skipped")
                                                    else (if (isAr) "تخطي" else "Skip"),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = if (skippedToday) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }

                                            Spacer(Modifier.width(8.dp))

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
            customSectionsPool = existingCustomSections,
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

    achievedHabit?.let { h ->
        HabitAchievedDialog(
            habit = h,
            isAr = isAr,
            onAddLog = {
                achievedHabit = null
                logPopupHabit = h
            },
            onDismiss = { achievedHabit = null }
        )
    }

    detailsHabit?.let { h ->
        val fresh = habits.firstOrNull { it.id == h.id } ?: h
        HabitDetailsFullScreen(
            habit = fresh,
            selectedDateIso = selectedDateIso,
            isAr = isAr,
            onToggleDate = { iso -> onToggleHabitDate(fresh.id, iso) },
            onToggleSkip = { onSkipHabitDate(fresh.id, selectedDateIso) },
            onOpenAddLog = { logPopupHabit = fresh },
            onEdit = {
                detailsHabit = null
                editingHabit = fresh
            },
            onDelete = {
                detailsHabit = null
                onDeleteHabit(fresh.id)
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

private fun formatReminder12h(hhMm: String): String {
    val parts = hhMm.trim().split(":")
    if (parts.size != 2) return hhMm
    val h24 = parts[0].toIntOrNull() ?: return hhMm
    val m = parts[1].toIntOrNull() ?: return hhMm
    val suffix = if (h24 >= 12) "pm" else "am"
    val h12 = when {
        h24 == 0 -> 12
        h24 > 12 -> h24 - 12
        else -> h24
    }
    return String.format(Locale.US, "%d:%02d%s", h12, m, suffix)
}

private fun computeBestStreak(completedDates: List<String>, skippedDates: List<String>): Int {
    val completed = completedDates.toSet()
    val skipped = skippedDates.toSet()
    val all = (completed + skipped).sorted()
    if (all.isEmpty()) return 0
    var best = 0
    var current = 0
    var prevCal: Calendar? = null
    for (iso in all) {
        val cal = TaktDates.fromIso(iso) ?: continue
        val isGap = if (prevCal == null) {
            false
        } else {
            val expected = (prevCal.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }
            TaktDates.toIso(expected) != iso
        }
        if (isGap) {
            current = if (iso in completed) 1 else 0
        } else if (iso in completed) {
            current += 1
        }
        if (current > best) best = current
        prevCal = cal
    }
    return best
}

@Composable
private fun HabitAchievedDialog(
    habit: HabitItem,
    isAr: Boolean,
    onAddLog: () -> Unit,
    onDismiss: () -> Unit
) {
    val totalCheckins = habit.completedDates.distinct().size
    val streak = TaktDates.computeStreakForHabit(habit)
    val bestStreak = computeBestStreak(habit.completedDates, habit.skippedDates).coerceAtLeast(streak)
    val accent = parseHexColor(habit.monogramColorHex)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    if (isAr) "تم الإنجاز!" else "Achieved",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = TaktPurpleGlow
                )
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.2f))
                        .border(2.dp, accent, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (habit.monogramLetter.isNotBlank()) {
                        Text(habit.monogramLetter.take(1).uppercase(), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = accent)
                    } else {
                        Text(habit.icon, fontSize = 32.sp)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    habit.name,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                if (habit.quote.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        habit.quote,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(Modifier.height(18.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("$totalCheckins", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TaktPurpleGlow)
                            Text(if (isAr) "الإجمالي" else "Total", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("$bestStreak", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TaktPurpleGlow)
                            Text(if (isAr) "أفضل سلسلة" else "Best Streak", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("$streak", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TaktPurpleGlow)
                            Text(if (isAr) "السلسلة" else "Streak", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onAddLog,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isAr) "ملاحظة" else "Add Log")
                    }
                    Button(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(containerColor = TaktPurple),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isAr) "تم" else "Done")
                    }
                }
            }
        }
    }
}

@Composable
private fun HabitDetailsFullScreen(
    habit: HabitItem,
    selectedDateIso: String,
    isAr: Boolean,
    onToggleDate: (String) -> Unit,
    onToggleSkip: () -> Unit,
    onOpenAddLog: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var monthOffset by remember { mutableIntStateOf(0) }
    var showOverflow by remember { mutableStateOf(false) }
    var showBestStreak by remember { mutableStateOf(false) }

    val monthCal = remember(monthOffset) {
        TaktDates.todayCalendar().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, monthOffset)
        }
    }
    val monthName = remember(monthCal) {
        monthCal.getDisplayName(Calendar.MONTH, Calendar.LONG, Locale.US) ?: ""
    }
    val monthPrefix = remember(monthCal) {
        String.format(Locale.US, "%04d-%02d", monthCal.get(Calendar.YEAR), monthCal.get(Calendar.MONTH) + 1)
    }
    val daysInMonth = monthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val firstDowOffset = monthCal.get(Calendar.DAY_OF_WEEK) - 1

    val todayIso = TaktDates.todayIso()
    val completedSet = habit.completedDates.toSet()
    val skippedSet = habit.skippedDates.toSet()
    val totalCheckins = completedSet.size
    val monthlyCheckins = completedSet.count { it.startsWith(monthPrefix) }
    val todayDayOfMonth = remember(monthPrefix, todayIso) {
        if (todayIso.startsWith(monthPrefix)) {
            todayIso.takeLast(2).toIntOrNull()?.coerceAtLeast(1) ?: daysInMonth
        } else daysInMonth
    }
    val monthlyRate = if (todayDayOfMonth > 0) ((monthlyCheckins * 100f) / todayDayOfMonth).toInt().coerceIn(0, 100) else 0
    val streak = TaktDates.computeStreakForHabit(habit)
    val bestStreak = computeBestStreak(habit.completedDates, habit.skippedDates).coerceAtLeast(streak)
    val monthLogs = habit.logs.filter { it.dateIso.startsWith(monthPrefix) }.sortedByDescending { it.dateIso }
    val skippedSelected = selectedDateIso in skippedSet
    val moodEmojis = listOf("😣", "😕", "😐", "🙂", "😄")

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
                // Top Bar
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
                        habit.name,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit")
                    }
                    Box {
                        IconButton(onClick = { showOverflow = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More")
                        }
                        DropdownMenu(expanded = showOverflow, onDismissRequest = { showOverflow = false }) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        when {
                                            skippedSelected && isAr -> "إلغاء التخطي"
                                            skippedSelected -> "Undo Skip"
                                            isAr -> "تخطي اليوم"
                                            else -> "Skip Day"
                                        }
                                    )
                                },
                                leadingIcon = { Icon(Icons.Default.FastForward, null) },
                                onClick = {
                                    showOverflow = false
                                    onToggleSkip()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isAr) "إضافة ملاحظة مزاج" else "Add Habit Log") },
                                leadingIcon = { Icon(Icons.Default.Mood, null) },
                                onClick = {
                                    showOverflow = false
                                    onOpenAddLog()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isAr) "حذف العادة" else "Delete Habit", color = Color(0xFFEF4444)) },
                                leadingIcon = { Icon(Icons.Default.DeleteOutline, null, tint = Color(0xFFEF4444)) },
                                onClick = {
                                    showOverflow = false
                                    onDelete()
                                }
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Goal Progress Header Card (when goalDays > 0)
                    if (habit.goalDays > 0) {
                        val remaining = (habit.goalDays - totalCheckins).coerceAtLeast(0)
                        val progress = (totalCheckins.toFloat() / habit.goalDays.toFloat()).coerceIn(0f, 1f)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            "$totalCheckins/${habit.goalDays}",
                                            fontSize = 22.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            if (isAr) "متبقي $remaining يوم" else "$remaining days left",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(bottom = 2.dp)
                                        )
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    LinearProgressIndicator(
                                        progress = { progress },
                                        color = TaktPurple,
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(50))
                                    )
                                }
                                Spacer(Modifier.width(14.dp))
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(if (remaining == 0) TaktPurple else MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.Star,
                                        contentDescription = null,
                                        tint = if (remaining == 0) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Interactive Monthly Calendar Card
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { monthOffset-- }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.ChevronLeft, null)
                                }
                                Text(
                                    monthName,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { monthOffset++ }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.ChevronRight, null)
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth()) {
                                listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach { d ->
                                    Text(
                                        d,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            val totalCells = firstDowOffset + daysInMonth
                            val rows = (totalCells + 6) / 7
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                for (r in 0 until rows) {
                                    Row(modifier = Modifier.fillMaxWidth()) {
                                        for (c in 0 until 7) {
                                            val cell = r * 7 + c
                                            val day = cell - firstDowOffset + 1
                                            if (day in 1..daysInMonth) {
                                                val dc = (monthCal.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, day) }
                                                val iso = TaktDates.toIso(dc)
                                                val done = iso in completedSet
                                                val skipped = iso in skippedSet
                                                val isToday = iso == todayIso
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .aspectRatio(1f)
                                                        .padding(3.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            when {
                                                                done -> TaktPurple
                                                                skipped -> Color(0xFF64748B)
                                                                isToday -> TaktPurple.copy(alpha = 0.22f)
                                                                else -> Color.Transparent
                                                            }
                                                        )
                                                        .noRippleClickable { onToggleDate(iso) },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        "$day",
                                                        fontSize = 13.sp,
                                                        fontWeight = if (done || isToday) FontWeight.Bold else FontWeight.Normal,
                                                        color = when {
                                                            done || skipped -> Color.White
                                                            isToday -> TaktPurpleGlow
                                                            else -> MaterialTheme.colorScheme.onSurface
                                                        }
                                                    )
                                                }
                                            } else {
                                                Spacer(Modifier.weight(1f).aspectRatio(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 2x2 Check-ins Statistics Card
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                if (isAr) "إحصائيات الإنجاز" else "Check-ins Statistics",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                HabitStatTile(
                                    label = if (isAr) "هذا الشهر" else "Monthly check-ins",
                                    value = if (isAr) "$monthlyCheckins يوم" else "$monthlyCheckins Day${if (monthlyCheckins == 1) "" else "s"}",
                                    icon = Icons.Default.CheckCircle,
                                    modifier = Modifier.weight(1f)
                                )
                                HabitStatTile(
                                    label = if (isAr) "الإجمالي" else "Total check-ins",
                                    value = if (isAr) "$totalCheckins يوم" else "$totalCheckins Day${if (totalCheckins == 1) "" else "s"}",
                                    icon = Icons.Default.DoneAll,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                HabitStatTile(
                                    label = if (isAr) "نسبة الشهر" else "Monthly rate",
                                    value = "$monthlyRate %",
                                    icon = Icons.Default.PieChart,
                                    modifier = Modifier.weight(1f)
                                )
                                HabitStatTile(
                                    label = if (showBestStreak) {
                                        if (isAr) "أفضل سلسلة ⇄" else "Best Streak ⇄"
                                    } else {
                                        if (isAr) "السلسلة ⇄" else "Streak ⇄"
                                    },
                                    value = if (showBestStreak) {
                                        if (isAr) "$bestStreak يوم" else "$bestStreak Day${if (bestStreak == 1) "" else "s"}"
                                    } else {
                                        if (isAr) "$streak يوم" else "$streak Day${if (streak == 1) "" else "s"}"
                                    },
                                    icon = Icons.Default.LocalFireDepartment,
                                    modifier = Modifier
                                        .weight(1f)
                                        .noRippleClickable { showBestStreak = !showBestStreak }
                                )
                            }
                        }
                    }

                    // Reminders / Quote subtle info if present
                    if (habit.quote.isNotBlank() || habit.reminders.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (habit.quote.isNotBlank()) {
                                    Text(habit.quote, fontSize = 13.sp, color = TaktPurpleGlow)
                                }
                                if (habit.reminders.isNotEmpty()) {
                                    Text(
                                        (if (isAr) "التذكيرات: " else "Reminders: ") +
                                            habit.reminders.joinToString(", ") { formatReminder12h(it) },
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Habit Log on <Month>
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    if (isAr) "سجل العادة — $monthName" else "Habit Log on $monthName",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    if (isAr) "+ إضافة" else "+ Add",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TaktPurpleGlow,
                                    modifier = Modifier.noRippleClickable { onOpenAddLog() }
                                )
                            }
                            if (monthLogs.isEmpty()) {
                                Text(
                                    if (isAr) "لا توجد ملاحظات مسجلة لهذا الشهر بعد" else "No check-in thoughts to share this month yet",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            } else {
                                monthLogs.forEach { log ->
                                    val moodChar = moodEmojis.getOrElse((log.mood - 1).coerceIn(0, 4)) { "🙂" }
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(
                                                "${TaktDates.friendlyDateLabel(log.dateIso, isAr, false)} ${TaktDates.shortDayName(log.dateIso)}",
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(moodChar, fontSize = 16.sp)
                                        }
                                        if (log.note.isNotBlank()) {
                                            Text(log.note, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                                        }
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun HabitStatTile(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icon, contentDescription = null, tint = TaktPurpleGlow, modifier = Modifier.size(15.dp))
                Text(
                    label,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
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

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun HabitCreatorWizardDialog(
    initial: HabitItem,
    customSectionsPool: List<String>,
    isAr: Boolean,
    onSave: (HabitItem) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var step by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf(initial.name) }
    var icon by remember { mutableStateOf(initial.icon) }
    var customUri by remember { mutableStateOf(initial.customImageUri) }
    var monogram by remember { mutableStateOf(initial.monogramLetter) }
    var monoColor by remember { mutableStateOf(initial.monogramColorHex) }
    var quote by remember { mutableStateOf(initial.quote) }

    // Step 2 state
    var frequency by remember { mutableStateOf(initial.frequency) }
    var weeklyDays by remember { mutableStateOf(initial.weeklyDays.ifEmpty { listOf(1, 2, 3, 4, 5, 6, 7) }) }
    var weeklyTargetDays by remember { mutableIntStateOf(initial.weeklyTargetDays.coerceIn(1, 6)) }
    var intervalDays by remember { mutableIntStateOf(initial.intervalDays.coerceIn(2, 30)) }

    var goalAchieveAll by remember { mutableStateOf(initial.goalAchieveAll) }
    var goalUnit by remember { mutableStateOf(initial.goalUnit) }
    var goalTarget by remember { mutableIntStateOf(initial.goalTarget.coerceAtLeast(1)) }
    var goalCheckMode by remember { mutableStateOf(initial.goalCheckMode.ifBlank { "Auto" }) }
    var goalRecordStep by remember { mutableIntStateOf(initial.goalRecordStep.coerceAtLeast(1)) }

    var startDateIso by remember { mutableStateOf(initial.startDateIso.ifBlank { TaktDates.todayIso() }) }
    var goalDays by remember { mutableIntStateOf(initial.goalDays) }
    var section by remember { mutableStateOf(initial.section) }
    var customSectionName by remember { mutableStateOf(initial.customSectionName) }
    var customSections by remember {
        mutableStateOf(
            (customSectionsPool + listOfNotNull(initial.customSectionName.takeIf { it.isNotBlank() })).distinct()
        )
    }
    var reminders by remember { mutableStateOf(initial.reminders) }
    var autoPopup by remember { mutableStateOf(initial.autoPopupLog) }

    // Sub-dialogs
    var showGoalDialog by remember { mutableStateOf(false) }
    var showStartDateDialog by remember { mutableStateOf(false) }
    var showGoalDaysDialog by remember { mutableStateOf(false) }
    var showAddSectionDialog by remember { mutableStateOf(false) }
    var showReminderPicker by remember { mutableStateOf(false) }

    val ctx = LocalContext.current
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            val savedPath = saveHabitImageLocally(ctx, uri)
            customUri = savedPath ?: uri.toString()
            monogram = ""
        }
    }

    val isEditingExisting = initial.name.isNotBlank()

    Dialog(
        onDismissRequest = { if (step == 1) step = 0 else onDismiss() },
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

                // Step content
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
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (currentStep == 0) {
                            // STEP 1: Identity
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
                                        customUri.isNotBlank() -> HabitAvatarImage(customUri, Modifier.fillMaxSize())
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
                            // STEP 2: Full TickTick-style Frequency / Goal / Start Date / Goal Days / Section / Reminder / Auto Pop-up

                            // 1. Frequency Card
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        if (isAr) "التكرار" else "Frequency",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                        HabitFrequency.values().forEach { f ->
                                            val active = frequency == f
                                            Text(
                                                text = if (isAr) f.labelAr else f.labelEn.uppercase(),
                                                fontSize = 13.sp,
                                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                                color = if (active) TaktPurpleGlow else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.noRippleClickable { frequency = f }
                                            )
                                        }
                                    }

                                    when (frequency) {
                                        HabitFrequency.DAILY -> {
                                            val dayLetters = listOf(1 to "S", 2 to "M", 3 to "T", 4 to "W", 5 to "T", 6 to "F", 7 to "S")
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                dayLetters.forEach { (idx, letter) ->
                                                    val active = idx in weeklyDays
                                                    Box(
                                                        modifier = Modifier
                                                            .size(36.dp)
                                                            .clip(CircleShape)
                                                            .background(
                                                                if (active) TaktPurple else MaterialTheme.colorScheme.surfaceVariant
                                                            )
                                                            .noRippleClickable {
                                                                weeklyDays = if (active && weeklyDays.size > 1) {
                                                                    weeklyDays - idx
                                                                } else if (!active) {
                                                                    (weeklyDays + idx).sorted()
                                                                } else weeklyDays
                                                            },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            letter,
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        HabitFrequency.WEEKLY -> {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 4.dp),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                HabitNumberWheelStepper(
                                                    value = weeklyTargetDays,
                                                    range = 1..6,
                                                    onValueChange = { weeklyTargetDays = it }
                                                )
                                                Spacer(Modifier.width(14.dp))
                                                Text(
                                                    if (isAr) "أيام بالأسبوع" else "days per week",
                                                    fontSize = 14.sp,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                        HabitFrequency.INTERVAL -> {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 4.dp),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    if (isAr) "كل" else "Every",
                                                    fontSize = 14.sp,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Spacer(Modifier.width(14.dp))
                                                HabitNumberWheelStepper(
                                                    value = intervalDays,
                                                    range = 2..30,
                                                    onValueChange = { intervalDays = it }
                                                )
                                                Spacer(Modifier.width(14.dp))
                                                Text(
                                                    if (isAr) "أيام" else "days",
                                                    fontSize = 14.sp,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 2. Goal / Start Date / Goal Days Grouped Card
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column {
                                    val goalSummary = if (goalAchieveAll) {
                                        if (isAr) "تحقيقها بالكامل" else "Achieve it all"
                                    } else {
                                        "$goalTarget $goalUnit"
                                    }
                                    HabitSettingRow(
                                        label = if (isAr) "الهدف" else "Goal",
                                        value = goalSummary,
                                        onClick = { showGoalDialog = true }
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))
                                    HabitSettingRow(
                                        label = if (isAr) "تاريخ البداية" else "Start Date",
                                        value = TaktDates.friendlyDateLabel(startDateIso, isAr, false),
                                        onClick = { showStartDateDialog = true }
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))
                                    val daysSummary = when (goalDays) {
                                        0 -> if (isAr) "دائماً" else "Forever"
                                        else -> if (isAr) "$goalDays يوم" else "$goalDays Days"
                                    }
                                    HabitSettingRow(
                                        label = if (isAr) "مدة الهدف" else "Goal Days",
                                        value = daysSummary,
                                        onClick = { showGoalDaysDialog = true }
                                    )
                                }
                            }

                            // 3. Section Card (FlowRow so labels are NEVER clipped + '+' button)
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            if (isAr) "القسم" else "Section",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(TaktPurple.copy(alpha = 0.18f))
                                                .noRippleClickable { showAddSectionDialog = true },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = "Add Section", tint = TaktPurpleGlow, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        HabitSection.values().forEach { sec ->
                                            val active = customSectionName.isBlank() && section == sec
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(
                                                        if (active) TaktPurple
                                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                                    )
                                                    .noRippleClickable {
                                                        section = sec
                                                        customSectionName = ""
                                                    }
                                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                                            ) {
                                                Text(
                                                    if (isAr) sec.labelAr else sec.labelEn,
                                                    fontSize = 13.sp,
                                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                                    color = if (active) Color.White else MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                        customSections.forEach { cs ->
                                            val active = customSectionName == cs
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(
                                                        if (active) TaktPurple
                                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                                    )
                                                    .noRippleClickable { customSectionName = cs }
                                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                                            ) {
                                                Text(
                                                    cs,
                                                    fontSize = 13.sp,
                                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                                    color = if (active) Color.White else MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 4. Reminder Card (multiple time pills + '+ Add')
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        if (isAr) "التذكير" else "Reminder",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        reminders.sorted().forEach { timeStr ->
                                            Row(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(formatReminder12h(timeStr), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                                Icon(
                                                    Icons.Default.Close,
                                                    contentDescription = "Remove",
                                                    modifier = Modifier
                                                        .size(14.dp)
                                                        .noRippleClickable { reminders = reminders - timeStr },
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .noRippleClickable { showReminderPicker = true }
                                                .padding(horizontal = 6.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Default.Add, null, tint = TaktPurpleGlow, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                if (isAr) "إضافة" else "Add",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = TaktPurpleGlow
                                            )
                                        }
                                    }
                                }
                            }

                            // 5. Auto Pop-up Card
                            Surface(
                                shape = RoundedCornerShape(16.dp),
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

                // Bottom pinned Next / Save button
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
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
                                            weeklyDays = weeklyDays,
                                            weeklyTargetDays = weeklyTargetDays,
                                            intervalDays = intervalDays,
                                            goalAchieveAll = goalAchieveAll,
                                            goalUnit = goalUnit,
                                            goalTarget = goalTarget,
                                            goalCheckMode = goalCheckMode,
                                            goalRecordStep = goalRecordStep,
                                            startDateIso = startDateIso,
                                            goalDays = goalDays,
                                            section = section,
                                            customSectionName = customSectionName.trim(),
                                            reminders = reminders.sorted(),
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

    if (showGoalDialog) {
        HabitGoalDialog(
            initialAchieveAll = goalAchieveAll,
            initialTarget = goalTarget,
            initialUnit = goalUnit,
            initialCheckMode = goalCheckMode,
            initialRecordStep = goalRecordStep,
            isAr = isAr,
            onConfirm = { achieveAll, target, unit, mode, rec ->
                goalAchieveAll = achieveAll
                goalTarget = target
                goalUnit = unit
                goalCheckMode = mode
                goalRecordStep = rec
                showGoalDialog = false
            },
            onDismiss = { showGoalDialog = false }
        )
    }

    if (showStartDateDialog) {
        HabitStartDateDialog(
            initialIso = startDateIso,
            isAr = isAr,
            onConfirm = { iso ->
                startDateIso = iso
                showStartDateDialog = false
            },
            onDismiss = { showStartDateDialog = false }
        )
    }

    if (showGoalDaysDialog) {
        HabitGoalDaysDialog(
            initialDays = goalDays,
            isAr = isAr,
            onConfirm = { days ->
                goalDays = days
                showGoalDaysDialog = false
            },
            onDismiss = { showGoalDaysDialog = false }
        )
    }

    if (showAddSectionDialog) {
        var newSec by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddSectionDialog = false },
            title = { Text(if (isAr) "قسم جديد" else "New Section") },
            text = {
                OutlinedTextField(
                    value = newSec,
                    onValueChange = { newSec = it },
                    placeholder = { Text(if (isAr) "مثال: العمل" else "e.g. Work") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = newSec.trim()
                        if (trimmed.isNotEmpty()) {
                            customSections = (customSections + trimmed).distinct()
                            customSectionName = trimmed
                        }
                        showAddSectionDialog = false
                    }
                ) { Text(if (isAr) "إضافة" else "ADD", color = TaktPurpleGlow) }
            },
            dismissButton = {
                TextButton(onClick = { showAddSectionDialog = false }) { Text(if (isAr) "إلغاء" else "CANCEL") }
            }
        )
    }

    if (showReminderPicker) {
        val tpState = rememberTimePickerState(initialHour = 14, initialMinute = 0, is24Hour = false)
        AlertDialog(
            onDismissRequest = { showReminderPicker = false },
            title = { Text(if (isAr) "الوقت" else "Time") },
            text = {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimePicker(state = tpState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val formatted = String.format(Locale.US, "%02d:%02d", tpState.hour, tpState.minute)
                        if (formatted !in reminders) reminders = (reminders + formatted).sorted()
                        showReminderPicker = false
                    }
                ) { Text(if (isAr) "موافق" else "OK", color = TaktPurpleGlow) }
            },
            dismissButton = {
                TextButton(onClick = { showReminderPicker = false }) { Text(if (isAr) "إلغاء" else "CANCEL") }
            }
        )
    }
}

@Composable
private fun HabitSettingRow(
    label: String,
    value: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(value, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(4.dp))
        Icon(
            Icons.Default.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun HabitNumberWheelStepper(
    value: Int,
    range: IntRange,
    onValueChange: (Int) -> Unit
) {
    val prev = if (value - 1 >= range.first) value - 1 else null
    val next = if (value + 1 <= range.last) value + 1 else null
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            prev?.toString() ?: " ",
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier
                .width(44.dp)
                .noRippleClickable { if (prev != null) onValueChange(prev) }
                .padding(vertical = 2.dp),
            textAlign = TextAlign.Center
        )
        Box(
            modifier = Modifier
                .width(48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(TaktPurple.copy(alpha = 0.22f))
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "$value",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = TaktPurpleGlow
            )
        }
        Text(
            next?.toString() ?: " ",
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier
                .width(44.dp)
                .noRippleClickable { if (next != null) onValueChange(next) }
                .padding(vertical = 2.dp),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun HabitGoalDialog(
    initialAchieveAll: Boolean,
    initialTarget: Int,
    initialUnit: String,
    initialCheckMode: String,
    initialRecordStep: Int,
    isAr: Boolean,
    onConfirm: (Boolean, Int, String, String, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var achieveAll by remember { mutableStateOf(initialAchieveAll) }
    var targetText by remember { mutableStateOf(initialTarget.toString()) }
    var unit by remember { mutableStateOf(initialUnit) }
    var customUnitText by remember { mutableStateOf("") }
    var showCustomUnit by remember { mutableStateOf(false) }
    var unitMenuExpanded by remember { mutableStateOf(false) }
    var checkMode by remember { mutableStateOf(initialCheckMode) }
    var modeMenuExpanded by remember { mutableStateOf(false) }
    var recordText by remember { mutableStateOf(initialRecordStep.toString()) }

    val units = TaktHabitCatalog.goalUnits + "Custom Unit"
    val modes = listOf("Auto", "Manual", "Complete")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isAr) "الهدف" else "Goal") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .noRippleClickable { achieveAll = true },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = achieveAll, onClick = { achieveAll = true })
                    Text(if (isAr) "تحقيقها بالكامل" else "Achieve it all", fontSize = 14.sp)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .noRippleClickable { achieveAll = false },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = !achieveAll, onClick = { achieveAll = false })
                    Text(if (isAr) "الوصول لكمية معينة" else "Reach a certain amount", fontSize = 14.sp)
                }

                if (!achieveAll) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(if (isAr) "يومياً" else "Daily", fontSize = 13.sp, modifier = Modifier.width(64.dp))
                        OutlinedTextField(
                            value = targetText,
                            onValueChange = { targetText = it.filter { c -> c.isDigit() }.take(5) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.width(74.dp)
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            OutlinedButton(
                                onClick = { unitMenuExpanded = true },
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(unit, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f), fontSize = 12.sp)
                                Icon(Icons.Default.ArrowDropDown, null, modifier = Modifier.size(16.dp))
                            }
                            DropdownMenu(expanded = unitMenuExpanded, onDismissRequest = { unitMenuExpanded = false }) {
                                units.forEach { u ->
                                    DropdownMenuItem(
                                        text = { Text(u) },
                                        onClick = {
                                            unitMenuExpanded = false
                                            if (u == "Custom Unit") {
                                                showCustomUnit = true
                                            } else {
                                                showCustomUnit = false
                                                unit = u
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                    if (showCustomUnit) {
                        OutlinedTextField(
                            value = customUnitText,
                            onValueChange = { customUnitText = it; if (it.isNotBlank()) unit = it.trim() },
                            placeholder = { Text(if (isAr) "اكتب الوحدة..." else "Enter custom unit...") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(if (isAr) "عند التحقق" else "Check", fontSize = 13.sp, modifier = Modifier.width(64.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            OutlinedButton(
                                onClick = { modeMenuExpanded = true },
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(checkMode, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f), fontSize = 12.sp)
                                Icon(Icons.Default.ArrowDropDown, null, modifier = Modifier.size(16.dp))
                            }
                            DropdownMenu(expanded = modeMenuExpanded, onDismissRequest = { modeMenuExpanded = false }) {
                                modes.forEach { m ->
                                    DropdownMenuItem(
                                        text = { Text(m) },
                                        onClick = {
                                            checkMode = m
                                            modeMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(if (isAr) "تسجيل" else "Record", fontSize = 13.sp, modifier = Modifier.width(64.dp))
                        OutlinedTextField(
                            value = recordText,
                            onValueChange = { recordText = it.filter { c -> c.isDigit() }.take(5) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.width(90.dp)
                        )
                        Text(unit, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val t = targetText.toIntOrNull()?.coerceAtLeast(1) ?: 1
                    val r = recordText.toIntOrNull()?.coerceAtLeast(1) ?: 1
                    onConfirm(achieveAll, t, unit.ifBlank { "Count" }, checkMode, r)
                }
            ) { Text(if (isAr) "موافق" else "OK", color = TaktPurpleGlow) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isAr) "إلغاء" else "CANCEL") }
        }
    )
}

@Composable
private fun HabitGoalDaysDialog(
    initialDays: Int,
    isAr: Boolean,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(0, 7, 21, 30, 100, 365)
    var isCustom by remember { mutableStateOf(initialDays !in options) }
    var selected by remember { mutableIntStateOf(if (initialDays in options) initialDays else -1) }
    var customText by remember { mutableStateOf(if (initialDays !in options && initialDays > 0) initialDays.toString() else "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isAr) "مدة الهدف" else "Goal Days") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                options.forEach { d ->
                    val label = if (d == 0) (if (isAr) "دائماً" else "Forever") else (if (isAr) "$d يوم" else "$d Days")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .noRippleClickable { isCustom = false; selected = d },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = !isCustom && selected == d, onClick = { isCustom = false; selected = d })
                        Text(label, fontSize = 14.sp)
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .noRippleClickable { isCustom = true },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = isCustom, onClick = { isCustom = true })
                    Text(if (isAr) "مخصص" else "Custom", fontSize = 14.sp)
                    if (isCustom) {
                        Spacer(Modifier.width(10.dp))
                        OutlinedTextField(
                            value = customText,
                            onValueChange = { customText = it.filter { c -> c.isDigit() }.take(3) },
                            placeholder = { Text("1~999", fontSize = 12.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.width(90.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val result = if (isCustom) {
                        customText.toIntOrNull()?.coerceIn(1, 999) ?: 30
                    } else selected.coerceAtLeast(0)
                    onConfirm(result)
                }
            ) { Text(if (isAr) "موافق" else "OK", color = TaktPurpleGlow) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isAr) "إلغاء" else "CANCEL") }
        }
    )
}

@Composable
private fun HabitStartDateDialog(
    initialIso: String,
    isAr: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var monthOffset by remember { mutableIntStateOf(0) }
    var pickedIso by remember { mutableStateOf(initialIso.ifBlank { TaktDates.todayIso() }) }

    val monthCal = remember(monthOffset) {
        TaktDates.todayCalendar().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, monthOffset)
        }
    }
    val monthTitle = remember(monthCal) {
        val name = monthCal.getDisplayName(Calendar.MONTH, Calendar.LONG, Locale.US) ?: ""
        "$name ${monthCal.get(Calendar.YEAR)}"
    }
    val daysInMonth = monthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val firstDowOffset = monthCal.get(Calendar.DAY_OF_WEEK) - 1 // Sunday = 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isAr) "تاريخ البداية" else "Date") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(monthTitle, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    IconButton(onClick = { monthOffset-- }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.ChevronLeft, null)
                    }
                    IconButton(onClick = { monthOffset++ }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.ChevronRight, null)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("S", "M", "T", "W", "T", "F", "S").forEach {
                        Text(
                            it,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                val totalCells = firstDowOffset + daysInMonth
                val rows = (totalCells + 6) / 7
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (r in 0 until rows) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            for (c in 0 until 7) {
                                val cell = r * 7 + c
                                val day = cell - firstDowOffset + 1
                                if (day in 1..daysInMonth) {
                                    val dc = (monthCal.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, day) }
                                    val iso = TaktDates.toIso(dc)
                                    val active = iso == pickedIso
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .padding(2.dp)
                                            .clip(CircleShape)
                                            .background(if (active) TaktPurple else Color.Transparent)
                                            .noRippleClickable { pickedIso = iso },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            "$day",
                                            fontSize = 13.sp,
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                            color = if (active) Color.White else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                } else {
                                    Spacer(Modifier.weight(1f).aspectRatio(1f))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(pickedIso) }) {
                Text(if (isAr) "تأكيد" else "CONFIRM", color = TaktPurpleGlow)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isAr) "إلغاء" else "CANCEL")
            }
        }
    )
}


private fun saveHabitImageLocally(context: android.content.Context, sourceUri: Uri): String? {
    return runCatching {
        val rawBytes = context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
            ?: return@runCatching null
        val decoded = android.graphics.BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
            ?: return@runCatching null
        val maxDim = 256
        val scale = minOf(
            maxDim.toFloat() / decoded.width.coerceAtLeast(1),
            maxDim.toFloat() / decoded.height.coerceAtLeast(1),
            1f
        )
        val w = (decoded.width * scale).toInt().coerceAtLeast(1)
        val h = (decoded.height * scale).toInt().coerceAtLeast(1)
        val resized = if (w != decoded.width || h != decoded.height) {
            android.graphics.Bitmap.createScaledBitmap(decoded, w, h, true)
        } else decoded
        val dir = java.io.File(context.filesDir, "habit_icons").apply { mkdirs() }
        val dest = java.io.File(dir, "habit_${java.util.UUID.randomUUID()}.jpg")
        java.io.FileOutputStream(dest).use { out ->
            resized.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out)
        }
        dest.absolutePath
    }.getOrNull()
}

@Composable
internal fun HabitAvatarImage(imagePathOrUri: String, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val bitmapState = androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(
        initialValue = null,
        key1 = imagePathOrUri
    ) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val bmp = if (imagePathOrUri.startsWith("content://") || imagePathOrUri.startsWith("file://")) {
                    val uri = Uri.parse(imagePathOrUri)
                    ctx.contentResolver.openInputStream(uri)?.use { stream ->
                        android.graphics.BitmapFactory.decodeStream(stream)
                    }
                } else {
                    val f = java.io.File(imagePathOrUri)
                    if (f.exists()) android.graphics.BitmapFactory.decodeFile(f.absolutePath) else null
                }
                bmp?.asImageBitmap()
            }.getOrNull()
        }
    }
    val bmp = bitmapState.value
    if (bmp != null) {
        androidx.compose.foundation.Image(
            bitmap = bmp,
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = modifier.clip(CircleShape)
        )
    } else {
        Icon(Icons.Default.Image, null, tint = TaktPurpleGlow, modifier = Modifier.size(18.dp))
    }
}
