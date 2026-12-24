package com.nexohub.takt.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexohub.takt.data.HabitFrequency
import com.nexohub.takt.data.HabitItem
import com.nexohub.takt.data.HabitPreset
import com.nexohub.takt.data.HabitSection
import com.nexohub.takt.data.TaktDates
import com.nexohub.takt.data.TaktHabitCatalog
import com.nexohub.takt.ui.theme.ElectricViolet
import com.nexohub.takt.ui.theme.LavenderAccent

@Composable
fun HabitsScreen(
    habits: List<HabitItem>,
    isAr: Boolean,
    onToggleHabitDate: (String, String) -> Unit,
    onDeleteHabit: (String) -> Unit
) {
    var weekOffset by remember { mutableIntStateOf(0) }
    var selectedDateIso by remember { mutableStateOf(TaktDates.todayIso()) }
    var dragAccum by remember { mutableFloatStateOf(0f) }
    val expandedSections = remember {
        mutableStateMapOf(
            HabitSection.MORNING to true,
            HabitSection.AFTERNOON to true,
            HabitSection.NIGHT to true,
            HabitSection.OTHERS to true
        )
    }

    val weekDays = remember(weekOffset) { TaktDates.weekDaysIso(weekOffset) }
    val todayIso = TaktDates.todayIso()

    Column(modifier = Modifier.fillMaxSize()) {
        // Swipeable 7-day Week Strip (Sunday start, today purple)
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .pointerInput(weekOffset) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { _, dragAmount -> dragAccum += dragAmount },
                        onDragEnd = {
                            if (dragAccum > 60f) weekOffset--
                            else if (dragAccum < -60f) weekOffset++
                            dragAccum = 0f
                        }
                    )
                }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { weekOffset-- }, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.Outlined.ChevronLeft, contentDescription = "Prev week", modifier = Modifier.size(16.dp))
                }
                weekDays.forEach { iso ->
                    val isToday = iso == todayIso
                    val isSelected = iso == selectedDateIso
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                when {
                                    isToday -> ElectricViolet
                                    isSelected -> ElectricViolet.copy(alpha = 0.22f)
                                    else -> Color.Transparent
                                }
                            )
                            .clickable { selectedDateIso = iso }
                            .padding(vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = TaktDates.shortDayName(iso),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isToday) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                        Text(
                            text = TaktDates.dayNumber(iso).toString(),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isToday) Color.White else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                IconButton(onClick = { weekOffset++ }, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.Outlined.ChevronRight, contentDescription = "Next week", modifier = Modifier.size(16.dp))
                }
            }
        }

        if (habits.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isAr) "اضغط + لإضافة أول عادة" else "Tap + to add your first habit",
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f),
                    fontSize = 14.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HabitSection.values().forEach { section ->
                    val items = habits.filter { it.section == section }
                    if (items.isNotEmpty()) {
                        item(key = "header_${section.name}") {
                            val isExp = expandedSections[section] ?: true
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { expandedSections[section] = !isExp }
                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isAr) section.labelAr else section.labelEn,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f),
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = items.size.toString(),
                                    fontSize = 12.sp,
                                    color = LavenderAccent,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = if (isExp) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                    contentDescription = "Toggle section",
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
                                )
                            }
                        }
                        if (expandedSections[section] == true) {
                            items.forEach { habit ->
                                item(key = habit.id) {
                                    val doneToday = selectedDateIso in habit.completedDates
                                    val streak = TaktDates.computeStreak(habit.completedDates)
                                    CompactHabitCard(
                                        habit = habit,
                                        done = doneToday,
                                        streak = streak,
                                        onToggle = { onToggleHabitDate(habit.id, selectedDateIso) },
                                        onDelete = { onDeleteHabit(habit.id) }
                                    )
                                }
                            }
                        }
                    }
                }
                item { Spacer(modifier = Modifier.height(80.dp)) }
            }
        }
    }
}

@Composable
private fun CompactHabitCard(
    habit: HabitItem,
    done: Boolean,
    streak: Int,
    onToggle: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = if (done) BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.7f)) else null,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Tap the circular emoji/icon on the LEFT to check/uncheck
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (done) ElectricViolet else ElectricViolet.copy(alpha = 0.14f)
                    )
                    .clickable(onClick = onToggle),
                contentAlignment = Alignment.Center
            ) {
                if (done) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = "Checked",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Text(habit.icon, fontSize = 20.sp)
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = habit.name,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (habit.reminders.isNotEmpty()) {
                    Text(
                        text = habit.reminders.joinToString(" · "),
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                    )
                }
            }
            // Big bold streak number + small "streak" label underneath
            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier.padding(end = 6.dp)
            ) {
                Text(
                    text = streak.toString(),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (done || streak > 0) LavenderAccent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                    lineHeight = 18.sp
                )
                Text(
                    text = "streak",
                    fontSize = 9.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    textAlign = TextAlign.End
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(26.dp)) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = "Delete habit",
                    modifier = Modifier.size(15.dp),
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HabitGalleryDialog(
    isAr: Boolean,
    onCreateHabit: (HabitItem) -> Unit,
    onDismiss: () -> Unit
) {
    var step by remember { mutableIntStateOf(0) } // 0 = Suggested Gallery, 1 = Customize
    var category by remember { mutableStateOf("Suggested") }

    var name by remember { mutableStateOf("") }
    var icon by remember { mutableStateOf("⭐") }
    var section by remember { mutableStateOf(HabitSection.MORNING) }
    var frequency by remember { mutableStateOf(HabitFrequency.DAILY) }
    var goalDays by remember { mutableIntStateOf(0) } // 0 = Forever
    var quote by remember { mutableStateOf("") }
    val reminders = remember { mutableStateListOf<String>() }

    fun applyPreset(p: HabitPreset) {
        name = if (isAr) p.nameAr else p.nameEn
        icon = p.icon
        section = p.section
        quote = p.quote
        step = 1
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (step == 0) (if (isAr) "معرض العادات" else "Habit Gallery")
                else (if (isAr) "تخصيص العادة" else "Customize Habit")
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                if (step == 0) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TaktHabitCatalog.categories.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat, fontSize = 11.sp) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    val shown = TaktHabitCatalog.presets.filter {
                        category == "Suggested" || it.category == category
                    }
                    shown.forEach { preset ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.background,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clickable { applyPreset(preset) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(preset.icon, fontSize = 20.sp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        if (isAr) preset.nameAr else preset.nameEn,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        preset.category,
                                        fontSize = 10.sp,
                                        color = LavenderAccent
                                    )
                                }
                                Icon(Icons.Outlined.Add, null, tint = LavenderAccent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { step = 1 },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (isAr) "إنشاء عادة جديدة" else "Create a new habit")
                    }
                } else {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(if (isAr) "اسم العادة" else "Habit name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(if (isAr) "الأيقونة ($icon)" else "Icon ($icon)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TaktHabitCatalog.emojis.forEach { e ->
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (icon == e) ElectricViolet else MaterialTheme.colorScheme.background)
                                    .clickable { icon = e },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(e, fontSize = 17.sp)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(if (isAr) "التكرار" else "Frequency", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        HabitFrequency.values().forEach { f ->
                            FilterChip(
                                selected = frequency == f,
                                onClick = { frequency = f },
                                label = { Text(if (isAr) f.labelAr else f.labelEn, fontSize = 11.sp) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(if (isAr) "الهدف (أيام)" else "Goal Days", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(0 to "Forever", 7 to "7d", 21 to "21d", 30 to "30d", 66 to "66d").forEach { (days, lbl) ->
                            FilterChip(
                                selected = goalDays == days,
                                onClick = { goalDays = days },
                                label = { Text(lbl, fontSize = 11.sp) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(if (isAr) "الفترة" else "Section", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HabitSection.values().forEach { s ->
                            FilterChip(
                                selected = section == s,
                                onClick = { section = s },
                                label = { Text(if (isAr) s.labelAr else s.labelEn, fontSize = 11.sp) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(if (isAr) "تذكير" else "Reminders", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("09:00", "12:30", "18:00").forEach { time ->
                            FilterChip(
                                selected = time in reminders,
                                onClick = {
                                    if (time in reminders) reminders.remove(time) else reminders.add(time)
                                },
                                label = { Text(time, fontSize = 11.sp) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = quote,
                        onValueChange = { quote = it },
                        label = { Text(if (isAr) "عبارة تحفيزية (اختياري)" else "Quote (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        dismissButton = {
            if (step == 1) {
                TextButton(onClick = { step = 0 }) {
                    Text(if (isAr) "رجوع" else "Back")
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text(if (isAr) "إلغاء" else "Cancel")
                }
            }
        },
        confirmButton = {
            if (step == 1) {
                TextButton(
                    onClick = {
                        val finalName = name.trim().ifBlank { if (isAr) "عادة جديدة" else "New habit" }
                        onCreateHabit(
                            HabitItem(
                                name = finalName,
                                icon = icon,
                                section = section,
                                frequency = frequency,
                                goalDays = goalDays,
                                reminders = reminders.toList(),
                                quote = quote.trim()
                            )
                        )
                    }
                ) {
                    Text(if (isAr) "حفظ" else "Save", fontWeight = FontWeight.Bold)
                }
            }
        }
    )
}
