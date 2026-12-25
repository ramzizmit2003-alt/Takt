package com.nexohub.takt.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nexohub.takt.data.ReminderOption
import com.nexohub.takt.data.RepeatRule
import com.nexohub.takt.data.TaktDates
import com.nexohub.takt.ui.theme.TaktPurple
import com.nexohub.takt.ui.theme.TaktPurpleGlow
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Formats an ISO date as "Fri, 25 Dec" (Gregorian only, Calendar API 24+).
 */
internal fun formatShortDayMonth(iso: String): String {
    val c = TaktDates.fromIso(iso) ?: return iso
    val dow = c.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.SHORT, Locale.US) ?: ""
    val dom = c.get(Calendar.DAY_OF_MONTH)
    val mon = c.getDisplayName(Calendar.MONTH, Calendar.SHORT, Locale.US) ?: ""
    return "$dow, $dom $mon"
}

internal fun formatDurationLabel(durationMin: Int): String {
    val h = durationMin / 60
    val m = durationMin % 60
    return when {
        h > 0 && m > 0 -> "$h hr${if (h > 1) "s" else ""}, $m mins"
        h > 0 -> "$h hour${if (h > 1) "s" else ""}"
        else -> "$m mins"
    }
}

internal fun formatRangeDays(startIso: String, endIso: String): Int {
    val s = TaktDates.fromIso(startIso) ?: return 1
    val e = TaktDates.fromIso(endIso) ?: return 1
    val diffMs = e.timeInMillis - s.timeInMillis
    val days = (diffMs / (1000L * 60L * 60L * 24L)).toInt() + 1
    return days.coerceAtLeast(1)
}

internal fun formatCompactTime(totalMinutes: Int, is24h: Boolean): String {
    val wrapped = ((totalMinutes % 1440) + 1440) % 1440
    val h24 = wrapped / 60
    val m = wrapped % 60
    if (is24h) return String.format(Locale.US, "%02d:%02d", h24, m)
    val ampm = if (h24 < 12) "am" else "pm"
    val h12 = when {
        h24 == 0 -> 12
        h24 > 12 -> h24 - 12
        else -> h24
    }
    return String.format(Locale.US, "%d:%02d%s", h12, m, ampm)
}

@Composable
internal fun RangeCalendarDialog(
    initialStartIso: String,
    initialEndIso: String,
    initialTab: Int = 0, // 0=Start, 1=End
    singleDateMode: Boolean = false,
    onConfirm: (startIso: String, endIso: String) -> Unit,
    onDismiss: () -> Unit
) {
    var activeTab by remember { mutableIntStateOf(if (singleDateMode) 0 else initialTab) }
    var startIso by remember { mutableStateOf(initialStartIso.ifBlank { TaktDates.todayIso() }) }
    var endIso by remember { mutableStateOf(initialEndIso.ifBlank { startIso }) }
    if (endIso < startIso) endIso = startIso

    var monthOffset by remember { mutableIntStateOf(0) }
    val monthCal = remember(monthOffset) {
        (TaktDates.fromIso(if (activeTab == 0) startIso else endIso) ?: TaktDates.todayCalendar()).apply {
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, monthOffset)
        }
    }
    val monthTitle = remember(monthCal) {
        monthCal.getDisplayName(Calendar.MONTH, Calendar.LONG, Locale.US) ?: "Month"
    }
    val daysInMonth = monthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val firstDow = (monthCal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY + 7) % 7
    val todayIso = TaktDates.todayIso()

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!singleDateMode) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        listOf("Start", "End").forEachIndexed { idx, label ->
                            val selected = activeTab == idx
                            Column(
                                modifier = Modifier.clickable {
                                    activeTab = idx
                                    monthOffset = 0
                                },
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    label,
                                    color = if (selected) TaktPurpleGlow else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 15.sp
                                )
                                Spacer(Modifier.height(4.dp))
                                Box(
                                    Modifier
                                        .width(42.dp)
                                        .height(2.5.dp)
                                        .background(if (selected) TaktPurple else Color.Transparent, RoundedCornerShape(2.dp))
                                )
                            }
                        }
                    }
                }

                // Month header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        monthTitle,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row {
                        IconButton(onClick = { monthOffset-- }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.ChevronLeft, contentDescription = "Previous")
                        }
                        IconButton(onClick = { monthOffset++ }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.ChevronRight, contentDescription = "Next")
                        }
                    }
                }

                // Weekday headers
                Row(modifier = Modifier.fillMaxWidth()) {
                    listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach { d ->
                        Text(
                            d,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Calendar grid
                val totalCells = firstDow + daysInMonth
                val rows = (totalCells + 6) / 7
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (r in 0 until rows) {
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            for (c in 0 until 7) {
                                val cellIdx = r * 7 + c
                                val dayNum = cellIdx - firstDow + 1
                                if (dayNum in 1..daysInMonth) {
                                    val cellCal = (monthCal.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, dayNum) }
                                    val iso = TaktDates.toIso(cellCal)
                                    val isStart = iso == startIso
                                    val isEnd = !singleDateMode && iso == endIso
                                    val isInRange = !singleDateMode && iso > startIso && iso < endIso
                                    val isSelected = if (activeTab == 0) isStart else isEnd
                                    val isToday = iso == todayIso

                                    val bgModifier = when {
                                        isInRange -> Modifier.background(TaktPurple.copy(alpha = 0.28f))
                                        isStart && !singleDateMode && startIso != endIso -> Modifier.background(
                                            TaktPurple.copy(alpha = 0.28f),
                                            RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp)
                                        )
                                        isEnd && !singleDateMode && startIso != endIso -> Modifier.background(
                                            TaktPurple.copy(alpha = 0.28f),
                                            RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp)
                                        )
                                        else -> Modifier
                                    }

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp)
                                            .then(bgModifier)
                                            .clickable {
                                                if (singleDateMode) {
                                                    startIso = iso
                                                    endIso = iso
                                                } else if (activeTab == 0) {
                                                    startIso = iso
                                                    if (endIso < startIso) endIso = startIso
                                                } else {
                                                    if (iso < startIso) {
                                                        startIso = iso
                                                    } else {
                                                        endIso = iso
                                                    }
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        isSelected -> TaktPurple
                                                        isStart || isEnd -> Color.White.copy(alpha = 0.9f)
                                                        else -> Color.Transparent
                                                    }
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                dayNum.toString(),
                                                fontSize = 13.sp,
                                                fontWeight = if (isStart || isEnd || isToday) FontWeight.Bold else FontWeight.Normal,
                                                color = when {
                                                    isSelected -> Color.White
                                                    isStart || isEnd -> Color(0xFF1A1429)
                                                    isToday -> TaktPurpleGlow
                                                    else -> MaterialTheme.colorScheme.onSurface
                                                }
                                            )
                                        }
                                    }
                                } else {
                                    Spacer(Modifier.weight(1f).height(38.dp))
                                }
                            }
                        }
                    }
                }

                // Footer
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("CANCEL", color = TaktPurpleGlow, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.width(4.dp))
                    TextButton(onClick = { onConfirm(startIso, if (singleDateMode) startIso else endIso) }) {
                        Text("OK", color = TaktPurpleGlow, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/**
 * TickTick-style Interactive Vertical Timeline Dialog with draggable & resizable block,
 * red current-time indicator line, and ADVANCED wheel/stepper fallback.
 */
@Composable
internal fun InteractiveTimelineDialog(
    dateIso: String,
    initialStartMin: Int,
    initialDurationMin: Int,
    is24h: Boolean,
    onConfirm: (startMin: Int, durationMin: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var startMin by remember { mutableIntStateOf((initialStartMin / 15) * 15) }
    var endMin by remember { mutableIntStateOf(((initialStartMin + initialDurationMin) / 15) * 15) }
    var advancedMode by remember { mutableStateOf(false) }

    // Ensure valid range
    if (endMin < startMin + 15) endMin = (startMin + 15).coerceAtMost(1440)
    val durationMin = (endMin - startMin).coerceAtLeast(15)

    val hourHeightDp = 52.dp
    val density = LocalDensity.current
    val hourHeightPx = with(density) { hourHeightDp.toPx() }
    val pxPerMin = hourHeightPx / 60f
    val nowMin = remember { TaktDates.nowMinutesOfDay() }

    val scrollState = rememberScrollState(
        initial = with(density) { (((startMin / 60) - 2).coerceIn(0, 17) * hourHeightDp.toPx()).roundToInt() }
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    formatShortDayMonth(dateIso),
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(10.dp))

                if (!advancedMode) {
                    // Scrollable 24-hour vertical timeline
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(380.dp)
                            .verticalScroll(scrollState)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(hourHeightDp * 24)
                        ) {
                            // Hour grid lines & labels
                            for (h in 0..23) {
                                val label = if (is24h) {
                                    String.format(Locale.US, "%02d:00", h)
                                } else {
                                    when {
                                        h == 0 -> "12 am"
                                        h < 12 -> "$h am"
                                        h == 12 -> "12 pm"
                                        else -> "${h - 12} pm"
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .offset(y = hourHeightDp * h)
                                        .height(hourHeightDp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        label,
                                        modifier = Modifier.width(48.dp),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(top = 6.dp)
                                            .height(1.dp)
                                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                                    )
                                }
                            }

                            // Current time red line
                            val nowOffsetDp = hourHeightDp * (nowMin / 60f) + 6.dp
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 44.dp)
                                    .offset(y = nowOffsetDp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFFEF4444)))
                                Box(Modifier.weight(1f).height(1.5.dp).background(Color(0xFFEF4444)))
                            }

                            // Draggable / resizable task duration block
                            val blockTopDp = hourHeightDp * (startMin / 60f) + 6.dp
                            val blockHeightDp = (hourHeightDp * (durationMin / 60f)).coerceAtLeast(30.dp)
                            var dragStartAccum by remember { mutableFloatStateOf(0f) }
                            var dragEndAccum by remember { mutableFloatStateOf(0f) }
                            var dragMoveAccum by remember { mutableFloatStateOf(0f) }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 52.dp, end = 4.dp)
                                    .offset(y = blockTopDp)
                                    .height(blockHeightDp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(TaktPurple)
                                    .pointerInput(Unit) {
                                        detectDragGestures(
                                            onDragStart = { dragMoveAccum = 0f },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                dragMoveAccum += dragAmount.y
                                                val deltaMin = ((dragMoveAccum / pxPerMin) / 15f).roundToInt() * 15
                                                if (deltaMin != 0) {
                                                    val dur = endMin - startMin
                                                    val nextStart = (startMin + deltaMin).coerceIn(0, 1440 - dur)
                                                    startMin = nextStart
                                                    endMin = nextStart + dur
                                                    dragMoveAccum -= deltaMin * pxPerMin
                                                }
                                            }
                                        )
                                    }
                            ) {
                                if (durationMin <= 60) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "${formatCompactTime(startMin, is24h)} - ${formatCompactTime(endMin, is24h)}  •  ${formatDurationLabel(durationMin)}",
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                } else {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalArrangement = Arrangement.Top
                                    ) {
                                        Text(
                                            "${formatCompactTime(startMin, is24h)} - ${formatCompactTime(endMin, is24h)}",
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                            maxLines = 1
                                        )
                                        Text(
                                            formatDurationLabel(durationMin),
                                            color = Color.White.copy(alpha = 0.9f),
                                            fontSize = 11.sp,
                                            maxLines = 1
                                        )
                                    }
                                }

                                // Top resize handle (start time)
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(start = 14.dp)
                                        .size(22.dp)
                                        .pointerInput(Unit) {
                                            detectDragGestures(
                                                onDragStart = { dragStartAccum = 0f },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    dragStartAccum += dragAmount.y
                                                    val deltaMin = ((dragStartAccum / pxPerMin) / 15f).roundToInt() * 15
                                                    if (deltaMin != 0) {
                                                        startMin = (startMin + deltaMin).coerceIn(0, endMin - 15)
                                                        dragStartAccum -= deltaMin * pxPerMin
                                                    }
                                                }
                                            )
                                        },
                                    contentAlignment = Alignment.TopCenter
                                ) {
                                    Box(
                                        Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(Color.White)
                                            .border(2.dp, TaktPurple, CircleShape)
                                    )
                                }

                                // Bottom resize handle (end time / duration)
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(end = 14.dp)
                                        .size(22.dp)
                                        .pointerInput(Unit) {
                                            detectDragGestures(
                                                onDragStart = { dragEndAccum = 0f },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    dragEndAccum += dragAmount.y
                                                    val deltaMin = ((dragEndAccum / pxPerMin) / 15f).roundToInt() * 15
                                                    if (deltaMin != 0) {
                                                        endMin = (endMin + deltaMin).coerceIn(startMin + 15, 1440)
                                                        dragEndAccum -= deltaMin * pxPerMin
                                                    }
                                                }
                                            )
                                        },
                                    contentAlignment = Alignment.BottomCenter
                                ) {
                                    Box(
                                        Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(Color.White)
                                            .border(2.dp, TaktPurple, CircleShape)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // ADVANCED exact Start / End wheel-like stepper picker
                    var pickTab by remember { mutableIntStateOf(0) } // 0=Start, 1=End
                    val activeMin = if (pickTab == 0) startMin else endMin
                    val curH = (activeMin / 60).coerceIn(0, 23)
                    val curM = activeMin % 60

                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        listOf("Start", "End").forEachIndexed { idx, label ->
                            val sel = pickTab == idx
                            Column(
                                modifier = Modifier.clickable { pickTab = idx },
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    label,
                                    color = if (sel) TaktPurpleGlow else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal
                                )
                                Spacer(Modifier.height(4.dp))
                                Box(
                                    Modifier
                                        .width(42.dp)
                                        .height(2.5.dp)
                                        .background(if (sel) TaktPurple else Color.Transparent, RoundedCornerShape(2.dp))
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "${formatCompactTime(startMin, is24h)}  →  ${formatCompactTime(endMin, is24h)}  (${formatDurationLabel(durationMin)})",
                        color = TaktPurpleGlow,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TimeStepperColumn(
                            label = "Hour",
                            value = if (is24h) curH else (if (curH % 12 == 0) 12 else curH % 12),
                            maxValue = if (is24h) 23 else 12,
                            onSetDirect = { entered ->
                                val nextH = if (is24h) {
                                    entered.coerceIn(0, 23)
                                } else {
                                    val h12 = entered.coerceIn(1, 12) % 12
                                    if (curH < 12) h12 else h12 + 12
                                }
                                val next = nextH * 60 + curM
                                if (pickTab == 0) {
                                    startMin = next
                                    if (endMin <= startMin) endMin = (startMin + 1).coerceAtMost(1440)
                                } else {
                                    endMin = next.coerceAtLeast(startMin + 1)
                                }
                            },
                            onInc = {
                                val next = ((curH + 1) % 24) * 60 + curM
                                if (pickTab == 0) {
                                    startMin = next
                                    if (endMin <= startMin) endMin = (startMin + 60).coerceAtMost(1440)
                                } else {
                                    endMin = next.coerceAtLeast(startMin + 15)
                                }
                            },
                            onDec = {
                                val next = ((curH + 23) % 24) * 60 + curM
                                if (pickTab == 0) {
                                    startMin = next
                                    if (endMin <= startMin) endMin = (startMin + 60).coerceAtMost(1440)
                                } else {
                                    endMin = next.coerceAtLeast(startMin + 15)
                                }
                            }
                        )
                        Text(":", fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        TimeStepperColumn(
                            label = "Min",
                            value = curM,
                            maxValue = 59,
                            onInc = {
                                val nextM = (curM + 1) % 60
                                val next = curH * 60 + nextM
                                if (pickTab == 0) {
                                    startMin = next
                                    if (endMin <= startMin) endMin = (startMin + 1).coerceAtMost(1440)
                                } else {
                                    endMin = next.coerceAtLeast(startMin + 1)
                                }
                            },
                            onDec = {
                                val nextM = (curM + 59) % 60
                                val next = curH * 60 + nextM
                                if (pickTab == 0) {
                                    startMin = next
                                    if (endMin <= startMin) endMin = (startMin + 1).coerceAtMost(1440)
                                } else {
                                    endMin = next.coerceAtLeast(startMin + 1)
                                }
                            },
                            onSetDirect = { entered ->
                                val clamped = entered.coerceIn(0, 59)
                                val next = curH * 60 + clamped
                                if (pickTab == 0) {
                                    startMin = next
                                    if (endMin <= startMin) endMin = (startMin + 1).coerceAtMost(1440)
                                } else {
                                    endMin = next.coerceAtLeast(startMin + 1)
                                }
                            }
                        )
                        if (!is24h) {
                            OutlinedButton(onClick = {
                                val toggled = ((curH + 12) % 24) * 60 + curM
                                if (pickTab == 0) {
                                    startMin = toggled
                                    if (endMin <= startMin) endMin = (startMin + 60).coerceAtMost(1440)
                                } else {
                                    endMin = toggled.coerceAtLeast(startMin + 15)
                                }
                            }) {
                                Text(if (curH < 12) "AM" else "PM", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { advancedMode = !advancedMode }) {
                        Text(
                            if (advancedMode) "TIMELINE" else "ADVANCED",
                            color = TaktPurpleGlow,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onDismiss) {
                        Text("CANCEL", color = TaktPurpleGlow)
                    }
                    TextButton(onClick = { onConfirm(startMin, (endMin - startMin).coerceAtLeast(15)) }) {
                        Text("OK", color = TaktPurpleGlow, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeStepperColumn(
    label: String,
    value: Int,
    maxValue: Int = 59,
    onInc: () -> Unit,
    onDec: () -> Unit,
    onSetDirect: (Int) -> Unit = {}
) {
    var showEdit by remember { mutableStateOf(false) }
    var draft by remember(value) { mutableStateOf(value.toString()) }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onInc, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Default.KeyboardArrowUp, contentDescription = null)
        }
        Text(
            String.format(Locale.US, "%02d", value),
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = TaktPurpleGlow,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(TaktPurple.copy(alpha = 0.14f))
                .clickable {
                    draft = String.format(Locale.US, "%02d", value)
                    showEdit = true
                }
                .padding(horizontal = 12.dp, vertical = 4.dp)
        )
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        IconButton(onClick = onDec, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Default.KeyboardArrowDown, contentDescription = null)
        }
    }

    if (showEdit) {
        AlertDialog(
            onDismissRequest = { showEdit = false },
            title = { Text("Enter $label") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { s -> draft = s.filter { it.isDigit() }.take(2) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    placeholder = { Text("0..$maxValue") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    draft.toIntOrNull()?.let { onSetDirect(it.coerceIn(0, maxValue)) }
                    showEdit = false
                }) { Text("OK", color = TaktPurpleGlow, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showEdit = false }) { Text("CANCEL") }
            }
        )
    }
}

@Composable
internal fun ReminderPickerDialog(
    selected: ReminderOption,
    constantReminder: Boolean,
    isAr: Boolean,
    onConfirm: (ReminderOption, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var cur by remember { mutableStateOf(selected) }
    var constRem by remember { mutableStateOf(constantReminder) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (isAr) "التذكير" else "Reminder",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                ReminderOption.values().forEach { opt ->
                    val isSel = cur == opt
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { cur = opt }
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (isAr) opt.labelAr else opt.labelEn,
                            modifier = Modifier.weight(1f),
                            color = if (isSel) TaktPurpleGlow else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal
                        )
                        if (isSel) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = TaktPurpleGlow, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (isAr) "تذكير مستمر" else "Constant Reminder",
                        modifier = Modifier.weight(1f),
                        fontSize = 14.sp
                    )
                    Switch(checked = constRem, onCheckedChange = { constRem = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("CANCEL", color = TaktPurpleGlow) }
                    TextButton(onClick = { onConfirm(cur, constRem) }) {
                        Text("OK", color = TaktPurpleGlow, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun RepeatPickerDialog(
    selected: RepeatRule,
    anchorDateIso: String,
    isAr: Boolean,
    onSelect: (RepeatRule) -> Unit,
    onCustom: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = TaktDates.fromIso(anchorDateIso) ?: TaktDates.todayCalendar()
    val dow = c.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.SHORT, Locale.US) ?: "Fri"
    val dom = c.get(Calendar.DAY_OF_MONTH)
    val mon = c.getDisplayName(Calendar.MONTH, Calendar.SHORT, Locale.US) ?: "Dec"

    val options = listOf(
        RepeatRule.NONE to (if (isAr) "بدون" else "None"),
        RepeatRule.DAILY to (if (isAr) "يومياً" else "Daily"),
        RepeatRule.WEEKLY to (if (isAr) "أسبوعياً ($dow)" else "Weekly ($dow)"),
        RepeatRule.MONTHLY to (if (isAr) "شهرياً (يوم $dom)" else "Monthly (The $dom day)"),
        RepeatRule.YEARLY to (if (isAr) "سنوياً ($dom $mon)" else "Yearly (on $dom $mon)"),
        RepeatRule.WEEKDAYS to (if (isAr) "أيام العمل (إثنين - جمعة)" else "Every Weekday (Mon - Fri)"),
        RepeatRule.CUSTOM to (if (isAr) "مخصص" else "Custom")
    )

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (isAr) "التكرار" else "Repeat",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                options.forEach { (rule, label) ->
                    val isSel = selected == rule
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                if (rule == RepeatRule.CUSTOM) onCustom() else onSelect(rule)
                            }
                            .padding(horizontal = 8.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            label,
                            modifier = Modifier.weight(1f),
                            color = if (isSel) TaktPurpleGlow else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal
                        )
                        if (isSel) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = TaktPurpleGlow, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("CANCEL", color = TaktPurpleGlow) }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CustomRepeatDialog(
    initialInterval: Int,
    initialUnit: String,
    initialType: String,
    initialDays: Set<Int>,
    initialMonthMode: String,
    initialMonthDays: Set<Int>,
    initialSkipWeekends: Boolean,
    anchorDateIso: String,
    onApply: (
        interval: Int,
        unit: String,
        type: String,
        days: Set<Int>,
        monthMode: String,
        monthDays: Set<Int>,
        skipWeekends: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var interval by remember { mutableIntStateOf(initialInterval.coerceIn(1, 30)) }
    var unit by remember { mutableStateOf(initialUnit.ifBlank { "WEEK" }) } // DAY, WEEK, MONTH, YEAR
    var repeatType by remember { mutableStateOf(initialType.ifBlank { "DUE" }) } // DUE, COMPLETION, SPECIFIC
    var days by remember { mutableStateOf(initialDays.ifEmpty { setOf((TaktDates.fromIso(anchorDateIso)?.get(Calendar.DAY_OF_WEEK) ?: Calendar.FRIDAY)) }) }
    var monthMode by remember { mutableStateOf(initialMonthMode.ifBlank { "EACH" }) } // EACH, ON_THE, WORKDAY
    var monthDays by remember { mutableStateOf(initialMonthDays.ifEmpty { setOf(TaktDates.dayNumber(anchorDateIso).coerceIn(1, 31)) }) }
    var skipWeekends by remember { mutableStateOf(initialSkipWeekends) }
    var showTypeMenu by remember { mutableStateOf(false) }

    val typeLabel = when (repeatType) {
        "COMPLETION" -> "By Completion Date"
        "SPECIFIC" -> "By Specific Dates"
        else -> "By Due Dates"
    }
    val summary = when (unit) {
        "DAY" -> if (interval == 1) "Daily" else "Every $interval days"
        "WEEK" -> {
            val dNames = listOf(1 to "Sun", 2 to "Mon", 3 to "Tue", 4 to "Wed", 5 to "Thu", 6 to "Fri", 7 to "Sat")
            val chosen = dNames.filter { it.first in days }.joinToString(", ") { it.second }
            if (interval == 1) "Weekly on $chosen" else "Every $interval weeks on $chosen"
        }
        "MONTH" -> when (monthMode) {
            "WORKDAY" -> "Monthly on the First workday"
            "ON_THE" -> "Monthly on the 4th weekday"
            else -> "Monthly on the ${monthDays.sorted().joinToString(", ") { if (it == 32) "Last" else "${it}" }}"
        }
        else -> "Yearly"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(14.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header: X | Custom | Check
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Close") }
                    Text("Custom", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
                    IconButton(onClick = { onApply(interval, unit, repeatType, days, monthMode, monthDays, skipWeekends) }) {
                        Icon(Icons.Default.Check, contentDescription = "Save", tint = TaktPurpleGlow)
                    }
                }

                // Repeat Type selector
                Box {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .clickable { showTypeMenu = true }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Repeat Type", modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                        Text(typeLabel, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                    }
                    DropdownMenu(expanded = showTypeMenu, onDismissRequest = { showTypeMenu = false }) {
                        listOf(
                            "DUE" to "By Due Dates",
                            "COMPLETION" to "By Completion Date",
                            "SPECIFIC" to "By Specific Dates"
                        ).forEach { (k, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = { repeatType = k; showTypeMenu = false }
                            )
                        }
                    }
                }

                // Frequency card: Every [N] [Day/Week/Month/Year]
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Frequency", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Every", fontSize = 15.sp)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { if (interval > 1) interval-- },
                                    modifier = Modifier.size(32.dp)
                                ) { Icon(Icons.Default.Remove, contentDescription = null) }
                                Text("$interval", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TaktPurpleGlow)
                                IconButton(
                                    onClick = { if (interval < 30) interval++ },
                                    modifier = Modifier.size(32.dp)
                                ) { Icon(Icons.Default.Add, contentDescription = null) }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                listOf("DAY" to "Day", "WEEK" to "Week", "MONTH" to "Month", "YEAR" to "Year").forEach { (k, lbl) ->
                                    val sel = unit == k
                                    Text(
                                        lbl,
                                        color = if (sel) TaktPurpleGlow else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                        fontSize = 13.sp,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (sel) TaktPurple.copy(alpha = 0.2f) else Color.Transparent)
                                            .clickable { unit = k }
                                            .padding(horizontal = 10.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Text(summary, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))

                // Dynamic unit-specific section
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        when (unit) {
                            "DAY" -> {
                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text("Skip Weekends", modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                                    Switch(checked = skipWeekends, onCheckedChange = { skipWeekends = it })
                                }
                            }
                            "WEEK" -> {
                                Text("Week", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(1 to "Sun", 2 to "Mon", 3 to "Tue", 4 to "Wed", 5 to "Thu", 6 to "Fri", 7 to "Sat").forEach { (calDay, lbl) ->
                                        val sel = calDay in days
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (sel) TaktPurple else MaterialTheme.colorScheme.surface)
                                                .clickable {
                                                    days = if (sel && days.size > 1) days - calDay else days + calDay
                                                }
                                                .padding(horizontal = 14.dp, vertical = 8.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                lbl,
                                                color = if (sel) Color.White else MaterialTheme.colorScheme.onSurface,
                                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                                fontSize = 13.sp
                                            )
                                        }
                                    }
                                }
                            }
                            "MONTH" -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    listOf("EACH" to "Each", "ON_THE" to "On the...", "WORKDAY" to "Workday").forEach { (k, lbl) ->
                                        val sel = monthMode == k
                                        Column(modifier = Modifier.clickable { monthMode = k }) {
                                            Text(
                                                lbl,
                                                color = if (sel) TaktPurpleGlow else MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                                fontSize = 13.sp
                                            )
                                            Spacer(Modifier.height(3.dp))
                                            Box(
                                                Modifier
                                                    .width(36.dp)
                                                    .height(2.dp)
                                                    .background(if (sel) TaktPurple else Color.Transparent)
                                            )
                                        }
                                    }
                                }
                                if (monthMode == "EACH") {
                                    for (row in 0..4) {
                                        Row(modifier = Modifier.fillMaxWidth()) {
                                            for (col in 1..7) {
                                                val d = row * 7 + col
                                                if (d <= 31) {
                                                    val sel = d in monthDays
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(32.dp)
                                                            .clip(CircleShape)
                                                            .background(if (sel) TaktPurple else Color.Transparent)
                                                            .clickable {
                                                                monthDays = if (sel && monthDays.size > 1) monthDays - d else monthDays + d
                                                            },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            "$d",
                                                            fontSize = 12.sp,
                                                            color = if (sel) Color.White else MaterialTheme.colorScheme.onSurface,
                                                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal
                                                        )
                                                    }
                                                } else {
                                                    Spacer(Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "Last Day",
                                            color = if (32 in monthDays) TaktPurpleGlow else MaterialTheme.colorScheme.onSurface,
                                            fontWeight = if (32 in monthDays) FontWeight.Bold else FontWeight.Normal,
                                            modifier = Modifier
                                                .clickable {
                                                    monthDays = if (32 in monthDays) monthDays - 32 else monthDays + 32
                                                }
                                                .padding(vertical = 4.dp)
                                        )
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Text("Skip Weekends", modifier = Modifier.weight(1f))
                                        Switch(checked = skipWeekends, onCheckedChange = { skipWeekends = it })
                                    }
                                } else if (monthMode == "WORKDAY") {
                                    Text("First workday / Last workday", color = TaktPurpleGlow, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                } else {
                                    Text("Relative weekday occurrence (e.g., 4th Friday)", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                                }
                            }
                            else -> {
                                Text(
                                    "Repeats yearly on ${formatShortDayMonth(anchorDateIso)}",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun RepeatEndsDialog(
    initialEndIso: String,
    initialEndCount: Int,
    onConfirm: (endIso: String, endCount: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var tab by remember { mutableIntStateOf(if (initialEndCount > 0) 1 else 0) } // 0=End by date, 1=End by count
    var endIso by remember { mutableStateOf(initialEndIso.ifBlank { TaktDates.offsetFromTodayIso(30) }) }
    var endCount by remember { mutableIntStateOf(if (initialEndCount > 0) initialEndCount else 10) }

    var monthOffset by remember { mutableIntStateOf(0) }
    val monthCal = remember(monthOffset) {
        (TaktDates.fromIso(endIso) ?: TaktDates.todayCalendar()).apply {
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, monthOffset)
        }
    }
    val monthTitle = remember(monthCal) {
        val m = monthCal.getDisplayName(Calendar.MONTH, Calendar.LONG, Locale.US) ?: ""
        "$m ${monthCal.get(Calendar.YEAR)}"
    }
    val daysInMonth = monthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val firstDow = (monthCal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY + 7) % 7

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    listOf("End by date", "End by count").forEachIndexed { idx, lbl ->
                        val sel = tab == idx
                        Column(modifier = Modifier.clickable { tab = idx }) {
                            Text(
                                lbl,
                                color = if (sel) TaktPurpleGlow else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 14.sp
                            )
                            Spacer(Modifier.height(4.dp))
                            Box(
                                Modifier
                                    .width(72.dp)
                                    .height(2.5.dp)
                                    .background(if (sel) TaktPurple else Color.Transparent, RoundedCornerShape(2.dp))
                            )
                        }
                    }
                }

                if (tab == 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(monthTitle, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Row {
                            IconButton(onClick = { monthOffset-- }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.ChevronLeft, contentDescription = null)
                            }
                            IconButton(onClick = { monthOffset++ }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.ChevronRight, contentDescription = null)
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth()) {
                        listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach {
                            Text(it, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    val rows = (firstDow + daysInMonth + 6) / 7
                    for (r in 0 until rows) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            for (c in 0 until 7) {
                                val d = r * 7 + c - firstDow + 1
                                if (d in 1..daysInMonth) {
                                    val iso = TaktDates.toIso((monthCal.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, d) })
                                    val sel = iso == endIso
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(34.dp)
                                            .clip(CircleShape)
                                            .background(if (sel) TaktPurple else Color.Transparent)
                                            .clickable { endIso = iso },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            "$d",
                                            fontSize = 12.sp,
                                            color = if (sel) Color.White else MaterialTheme.colorScheme.onSurface,
                                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                } else {
                                    Spacer(Modifier.weight(1f).height(34.dp))
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        IconButton(onClick = { if (endCount > 1) endCount-- }) {
                            Icon(Icons.Default.RemoveCircleOutline, contentDescription = null)
                        }
                        Spacer(Modifier.width(12.dp))
                        Text("$endCount times", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TaktPurpleGlow)
                        Spacer(Modifier.width(12.dp))
                        IconButton(onClick = { if (endCount < 365) endCount++ }) {
                            Icon(Icons.Default.AddCircleOutline, contentDescription = null)
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { onConfirm("", 0) }) {
                        Text("ENDLESSLY", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    }
                    Row {
                        TextButton(onClick = onDismiss) { Text("CANCEL", color = TaktPurpleGlow) }
                        TextButton(onClick = {
                            if (tab == 0) onConfirm(endIso, 0) else onConfirm("", endCount)
                        }) {
                            Text("OK", color = TaktPurpleGlow, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
