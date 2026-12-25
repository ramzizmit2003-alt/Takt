package com.nexohub.takt.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    var weekOffset by remember { mutableIntStateOf(0) }
    var selectedDateIso by remember { mutableStateOf(TaktDates.todayIso()) }
    var showGallery by remember { mutableStateOf(false) }
    var editingHabit by remember { mutableStateOf<HabitItem?>(null) }
    var logPopupHabit by remember { mutableStateOf<HabitItem?>(null) }
    var heatMapHabit by remember { mutableStateOf<HabitItem?>(null) }
    var showSettingsMenu by remember { mutableStateOf(false) }

    val weekDays = TaktDates.weekDaysIso(weekOffset, settings.startDayOfWeek)

    Column(modifier = Modifier.fillMaxSize()) {
        // Header + week switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(if (isAr) "العادات" else "Habits", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { weekOffset-- }) { Icon(Icons.Default.ChevronLeft, null) }
            Text(
                TaktDates.monthShortLabel(weekOffset, settings.startDayOfWeek),
                fontSize = 13.sp,
                color = TaktPurpleGlow
            )
            IconButton(onClick = { weekOffset++ }) { Icon(Icons.Default.ChevronRight, null) }
            IconButton(onClick = { showGallery = true }) {
                Icon(Icons.Default.Add, contentDescription = "Add Habit", tint = TaktPurple)
            }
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

        // Fixed full-week 7-day strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            weekDays.forEach { iso ->
                val isSelected = iso == selectedDateIso
                val isToday = iso == TaktDates.todayIso()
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
                        .clickable { selectedDateIso = iso }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        TaktDates.shortDayName(iso).take(1),
                        fontSize = 11.sp,
                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                        colors = ButtonDefaults.buttonColors(containerColor = TaktPurple)
                    ) {
                        Text(if (isAr) "إضافة عادة" else "Add Habit")
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(habits, key = { it.id }) { habit ->
                    val doneToday = selectedDateIso in habit.completedDates
                    val skippedToday = selectedDateIso in habit.skippedDates
                    val streak = TaktDates.computeStreak(habit.completedDates, habit.skippedDates)
                    val monoColor = parseHexColor(habit.monogramColorHex)

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { heatMapHabit = habit }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Left circular icon / check toggle
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            doneToday -> TaktPurple
                                            skippedToday -> Color(0xFF64748B)
                                            habit.monogramLetter.isNotBlank() -> monoColor
                                            else -> MaterialTheme.colorScheme.surfaceVariant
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
                                    doneToday -> Icon(Icons.Default.Check, null, tint = Color.White)
                                    skippedToday -> Text("–", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                                    habit.customImageUri.isNotBlank() -> Icon(Icons.Default.Image, null, tint = TaktPurpleGlow)
                                    habit.monogramLetter.isNotBlank() -> Text(habit.monogramLetter.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                                    else -> Text(habit.icon, fontSize = 22.sp)
                                }
                            }

                            Spacer(Modifier.width(14.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(habit.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                if (habit.quote.isNotBlank()) {
                                    Text(
                                        habit.quote,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "${habit.goalTarget} ${habit.goalUnit}",
                                        fontSize = 11.sp,
                                        color = TaktPurpleGlow
                                    )
                                    Text(
                                        if (skippedToday) (if (isAr) "مؤجل اليوم" else "Skipped")
                                        else (if (isAr) "تخطي" else "Skip"),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.clickable { onSkipHabitDate(habit.id, selectedDateIso) }
                                    )
                                }
                            }

                            // Right big bold streak number
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("$streak", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TaktPurpleGlow)
                                Text(if (isAr) "سلسلة" else "Streak", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showGallery) {
        HabitGalleryDialog(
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
        HabitEditorDialog(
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

    heatMapHabit?.let { h ->
        HabitMiniHeatMapDialog(
            habit = h,
            isAr = isAr,
            onEdit = {
                heatMapHabit = null
                editingHabit = h
            },
            onDismiss = { heatMapHabit = null }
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
private fun HabitMiniHeatMapDialog(
    habit: HabitItem,
    isAr: Boolean,
    onEdit: () -> Unit,
    onDismiss: () -> Unit
) {
    val last30 = (29 downTo 0).map { TaktDates.offsetFromTodayIso(-it) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${habit.monogramLetter.ifBlank { habit.icon }} ${habit.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
private fun HabitGalleryDialog(
    isAr: Boolean,
    onCreateCustom: () -> Unit,
    onPickPreset: (HabitPreset) -> Unit,
    onDismiss: () -> Unit
) {
    var cat by remember { mutableStateOf("Suggested") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isAr) "إضافة عادة" else "Add Habit") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onCreateCustom,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = TaktPurple)
                ) {
                    Icon(Icons.Default.Add, null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (isAr) "إنشاء عادة مخصصة" else "Create Custom Habit")
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TaktHabitCatalog.categories.forEach { c ->
                        FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c, fontSize = 11.sp) })
                    }
                }
                val list = if (cat == "Suggested") TaktHabitCatalog.presets else TaktHabitCatalog.presets.filter { it.category == cat }
                list.forEach { p ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { onPickPreset(p) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(p.icon, fontSize = 22.sp)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(if (isAr) p.nameAr else p.nameEn, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(p.quote, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Default.Add, null, tint = TaktPurple)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(if (isAr) "إغلاق" else "Close") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HabitEditorDialog(
    initial: HabitItem,
    isAr: Boolean,
    onSave: (HabitItem) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isAr) "تخصيص العادة" else "Customize Habit") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(if (isAr) "اسم العادة" else "Habit Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Icon Picker + custom '+' upload button from device
                Text(if (isAr) "الأيقونة (أو + صورة من الهاتف)" else "Icon (or + from device)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(TaktPurple)
                            .clickable { imagePicker.launch("image/*") },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Pick Image", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    TaktHabitCatalog.emojis.take(15).forEach { em ->
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(if (icon == em && monogram.isBlank() && customUri.isBlank()) TaktPurple.copy(alpha = 0.3f) else MaterialTheme.colorScheme.surfaceVariant)
                                .clickable {
                                    icon = em
                                    monogram = ""
                                    customUri = ""
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(em, fontSize = 18.sp)
                        }
                    }
                }

                // Monogram letter option
                OutlinedTextField(
                    value = monogram,
                    onValueChange = { monogram = it.take(1) },
                    label = { Text(if (isAr) "أو حرف واحد (A)" else "Or Monogram Letter (A)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TaktHabitCatalog.monogramColors.take(7).forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(parseHexColor(hex))
                                .border(if (monoColor == hex) 2.dp else 0.dp, Color.White, CircleShape)
                                .clickable { monoColor = hex }
                        )
                    }
                }

                // Quote with randomize button
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = quote,
                        onValueChange = { quote = it },
                        label = { Text(if (isAr) "اقتباس تحفيزي" else "Quote") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { quote = TaktHabitCatalog.quotes.random() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Random Quote", tint = TaktPurple)
                    }
                }

                // Frequency
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HabitFrequency.values().forEach { f ->
                        FilterChip(selected = frequency == f, onClick = { frequency = f }, label = { Text(if (isAr) f.labelAr else f.labelEn, fontSize = 11.sp) })
                    }
                }

                // Goal unit & target
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(onClick = { if (goalTarget > 1) goalTarget-- }) { Icon(Icons.Default.Remove, null) }
                    Text("$goalTarget", fontWeight = FontWeight.Bold)
                    IconButton(onClick = { goalTarget++ }) { Icon(Icons.Default.Add, null) }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TaktHabitCatalog.goalUnits.forEach { u ->
                            FilterChip(selected = goalUnit == u, onClick = { goalUnit = u }, label = { Text(u, fontSize = 11.sp) })
                        }
                    }
                }

                // Goal Days
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "Forever", 7 to "7d", 21 to "21d", 30 to "30d", 100 to "100d").forEach { (d, lbl) ->
                        FilterChip(selected = goalDays == d, onClick = { goalDays = d }, label = { Text(lbl, fontSize = 11.sp) })
                    }
                }

                // Section
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HabitSection.values().forEach { sec ->
                        FilterChip(selected = section == sec, onClick = { section = sec }, label = { Text(if (isAr) sec.labelAr else sec.labelEn, fontSize = 11.sp) })
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (isAr) "إظهار نافذة المزاج تلقائياً" else "Auto pop-up of habit log", modifier = Modifier.weight(1f), fontSize = 12.sp)
                    Switch(checked = autoPopup, onCheckedChange = { autoPopup = it })
                }
            }
        },
        confirmButton = {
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
                colors = ButtonDefaults.buttonColors(containerColor = TaktPurple)
            ) { Text(if (isAr) "حفظ" else "Save") }
        },
        dismissButton = {
            Row {
                if (initial.name.isNotBlank()) {
                    TextButton(onClick = onDelete) { Text(if (isAr) "حذف" else "Delete", color = Color(0xFFEF4444)) }
                }
                TextButton(onClick = onDismiss) { Text(if (isAr) "إلغاء" else "Cancel") }
            }
        }
    )
}
