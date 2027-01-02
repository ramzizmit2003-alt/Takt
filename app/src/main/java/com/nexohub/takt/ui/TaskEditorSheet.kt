package com.nexohub.takt.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexohub.takt.data.*
import com.nexohub.takt.ui.theme.TaktPurple
import com.nexohub.takt.ui.theme.TaktPurpleGlow
import java.util.Calendar
import java.util.Locale
import java.util.UUID

private class TaktRichVisualTransformation(
    private val highlightBg: Color = Color(0x66F59E0B),
    private val highlightFg: Color = Color(0xFFFDE68A),
    private val headingColor: Color = TaktPurpleGlow,
    private val strikeColor: Color = Color(0xFF9CA3AF)
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val src = text.text
        if (src.isEmpty()) return TransformedText(text, OffsetMapping.Identity)

        val n = src.length
        val hidden = BooleanArray(n)
        val styles = mutableListOf<Triple<Int, Int, SpanStyle>>()

        fun scanPairs(delim: String, style: SpanStyle) {
            val dLen = delim.length
            var i = 0
            while (i <= n - dLen * 2) {
                if (!hidden[i] && src.startsWith(delim, i)) {
                    val close = src.indexOf(delim, i + dLen)
                    if (close != -1 && close > i + dLen) {
                        var innerOk = true
                        for (k in i until i + dLen) if (hidden[k]) innerOk = false
                        for (k in close until close + dLen) if (hidden[k]) innerOk = false
                        if (innerOk && !src.substring(i + dLen, close).contains('\n')) {
                            for (k in i until i + dLen) hidden[k] = true
                            for (k in close until close + dLen) hidden[k] = true
                            styles.add(Triple(i + dLen, close, style))
                            i = close + dLen
                            continue
                        }
                    }
                }
                i++
            }
        }

        // Longest delimiters first so ** doesn't collide with *
        scanPairs("**", SpanStyle(fontWeight = FontWeight.ExtraBold))
        scanPairs("==", SpanStyle(background = highlightBg, color = highlightFg, fontWeight = FontWeight.Medium))
        scanPairs("~~", SpanStyle(textDecoration = TextDecoration.LineThrough, color = strikeColor))
        scanPairs("*", SpanStyle(fontStyle = FontStyle.Italic))

        // Detect Markdown headings (# / ## / ###), ignoring optional leading \u200B sentinel, and hide their markers visually
        val headingRanges = mutableListOf<Triple<Int, Int, Float>>()
        run {
            var lineStart = 0
            while (lineStart < n) {
                val nl = src.indexOf('\n', lineStart)
                val lineEnd = if (nl == -1) n else nl
                val contentStart = if (lineStart < lineEnd && src[lineStart] == '\u200B') lineStart + 1 else lineStart
                val line = src.substring(contentStart, lineEnd)
                val (hPrefixLen, hSize) = when {
                    line.startsWith("### ") -> 4 to 16.5f
                    line.startsWith("## ") -> 3 to 18.5f
                    line.startsWith("# ") -> 2 to 21f
                    else -> 0 to 0f
                }
                if (hPrefixLen > 0) {
                    for (k in contentStart until (contentStart + hPrefixLen).coerceAtMost(lineEnd)) {
                        hidden[k] = true
                    }
                    headingRanges.add(Triple(contentStart + hPrefixLen, lineEnd, hSize))
                }
                if (nl == -1) break
                lineStart = nl + 1
            }
        }

        // Build transformed string & strictly monotonic total OffsetMapping
        val out = StringBuilder(n)
        val origToTrans = IntArray(n + 1)
        val transToOrig = IntArray(n + 1)
        var tLen = 0
        for (i in 0 until n) {
            origToTrans[i] = tLen
            if (!hidden[i]) {
                transToOrig[tLen] = i
                out.append(src[i])
                tLen++
            }
        }
        origToTrans[n] = tLen
        transToOrig[tLen] = n

        val builder = AnnotatedString.Builder(out.toString())
        for ((s, e, st) in styles) {
            val ts = origToTrans[s.coerceIn(0, n)]
            val te = origToTrans[e.coerceIn(0, n)]
            if (ts < te) builder.addStyle(st, ts, te)
        }
        for ((hs, he, hSize) in headingRanges) {
            val ts = origToTrans[hs.coerceIn(0, n)]
            val te = origToTrans[he.coerceIn(0, n)]
            if (ts < te) {
                builder.addStyle(SpanStyle(fontSize = hSize.sp, fontWeight = FontWeight.Bold, color = headingColor), ts, te)
            }
        }

        val maxTrans = tLen
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int =
                origToTrans[offset.coerceIn(0, n)].coerceIn(0, maxTrans)
            override fun transformedToOriginal(offset: Int): Int =
                transToOrig[offset.coerceIn(0, maxTrans)].coerceIn(0, n)
        }
        return TransformedText(builder.toAnnotatedString(), mapping)
    }
}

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
    parentTaskTitle: String? = null,
    onDetachComplete: ((TaskItem, String) -> Unit)? = null,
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
    var showQuickTimeDialog by remember { mutableStateOf(false) }
    var showTagBar by remember { mutableStateOf(false) }
    var showRichBar by remember { mutableStateOf(false) }
    var tagInput by remember { mutableStateOf("") }
    var newSubtask by remember { mutableStateOf("") }
    var focusedDescLineIdx by remember { mutableStateOf<Int?>(null) }
    var pendingFocusLineIdx by remember { mutableStateOf<Int?>(null) }
    var pendingSelectionLineIdx by remember { mutableStateOf<Int?>(null) }
    var plainSelection by remember(initial.id) { mutableStateOf(TextRange(initial.description.length, initial.description.length)) }
    var activeLineSelection by remember { mutableStateOf(TextRange(1, 1)) }
    val richVisual = remember { TaktRichVisualTransformation() }

    fun updateTask(next: TaskItem) {
        val cleaned = next.copy(description = next.description.replace("\u200B", ""))
        task = cleaned
        if (!isNew && cleaned.title.isNotBlank()) onSave(cleaned) // Auto-save for existing tasks
    }

    var didFinishAction by remember { mutableStateOf(false) }
    val latestTask by rememberUpdatedState(task)
    fun saveClean(t: TaskItem) {
        if (t.title.isNotBlank()) {
            onSave(t.copy(description = t.description.replace("\u200B", "")))
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            if (!didFinishAction && latestTask.title.isNotBlank()) {
                saveClean(latestTask)
            }
        }
    }

    fun wrapWithFormat(delim: String, placeholder: String) {
        val descLines = task.description.split("\n")
        val hasInline = descLines.any {
            val tr = it.trimStart()
            tr.startsWith("- [ ] ") || tr.startsWith("- [x] ") || tr.startsWith("- [X] ") || tr == "- [ ]" || tr == "- [x]" ||
                tr.startsWith("# ") || tr.startsWith("## ") || tr.startsWith("### ")
        }
        undoStack = (undoStack + task.description).takeLast(50)
        redoStack = emptyList()
        if (!hasInline) {
            val s = plainSelection.min.coerceIn(0, task.description.length)
            val e = plainSelection.max.coerceIn(0, task.description.length)
            if (e > s) {
                val inner = task.description.substring(s, e)
                val replaced = if (inner.startsWith(delim) && inner.endsWith(delim) && inner.length > delim.length * 2) {
                    inner.removePrefix(delim).removeSuffix(delim)
                } else {
                    "$delim$inner$delim"
                }
                val next = task.description.substring(0, s) + replaced + task.description.substring(e)
                plainSelection = TextRange(s, s + replaced.length)
                updateTask(task.copy(description = next))
            } else {
                val needSpace = s > 0 && task.description[s - 1] != ' ' && task.description[s - 1] != '\n'
                val lead = if (needSpace) " " else ""
                val ins = "$lead$delim$placeholder$delim"
                val next = task.description.substring(0, s) + ins + task.description.substring(s)
                val selStart = s + lead.length + delim.length
                plainSelection = TextRange(selStart, selStart + placeholder.length)
                updateTask(task.copy(description = next))
            }
        } else {
            val mut = descLines.toMutableList()
            val idx = focusedDescLineIdx?.takeIf { it in mut.indices } ?: mut.lastIndex
            val raw = mut[idx]
            val tr = raw.trimStart()
            val isUn = tr.startsWith("- [ ] ") || tr == "- [ ]"
            val isCh = tr.startsWith("- [x] ") || tr.startsWith("- [X] ") || tr == "- [x]" || tr == "- [X]"
            val prefix = when {
                isCh -> if (tr.startsWith("- [X]")) "- [X] " else "- [x] "
                isUn -> "- [ ] "
                else -> ""
            }
            val body = if (prefix.isNotEmpty()) tr.drop(5).removePrefix(" ") else raw
            val adjS = (activeLineSelection.min - 1).coerceIn(0, body.length)
            val adjE = (activeLineSelection.max - 1).coerceIn(0, body.length)
            val nextBody: String
            val newSelInBody: TextRange
            if (adjE > adjS) {
                val inner = body.substring(adjS, adjE)
                val wrapped = if (inner.startsWith(delim) && inner.endsWith(delim) && inner.length > delim.length * 2) {
                    inner.removePrefix(delim).removeSuffix(delim)
                } else {
                    "$delim$inner$delim"
                }
                nextBody = body.substring(0, adjS) + wrapped + body.substring(adjE)
                newSelInBody = TextRange(adjS, adjS + wrapped.length)
            } else {
                val lead = if (body.isNotEmpty() && !body.endsWith(" ")) " " else ""
                nextBody = body + lead + "$delim$placeholder$delim"
                val selStart = body.length + lead.length + delim.length
                newSelInBody = TextRange(selStart, selStart + placeholder.length)
            }
            mut[idx] = prefix + nextBody
            activeLineSelection = TextRange(newSelInBody.start + 1, newSelInBody.end + 1)
            pendingSelectionLineIdx = idx
            pendingFocusLineIdx = idx
            updateTask(task.copy(description = mut.joinToString("\n")))
        }
    }

    fun toggleChecklistWithConversion() {
        val nextChecklist = !task.isChecklistMode
        if (nextChecklist) {
            val parsedLines = task.description.lines().mapNotNull { raw ->
                val tr = raw.trim()
                when {
                    tr.isEmpty() -> null
                    tr.startsWith("- [x] ") || tr.startsWith("- [X] ") -> tr.drop(6).trim().takeIf { it.isNotEmpty() }?.let { it to true }
                    tr.startsWith("- [ ] ") -> tr.drop(6).trim().takeIf { it.isNotEmpty() }?.let { it to false }
                    tr == "- [x]" || tr == "- [X]" || tr == "- [ ]" -> null
                    tr.startsWith("• ") -> tr.drop(2).trim().takeIf { it.isNotEmpty() }?.let { it to false }
                    tr.startsWith("- ") -> tr.drop(2).trim().takeIf { it.isNotEmpty() }?.let { it to false }
                    else -> tr to false
                }
            }
            val existingTitles = task.subtasks.map { it.title.trim() }.toSet()
            val newItems = parsedLines
                .filter { (title, _) -> title !in existingTitles }
                .map { (title, done) -> SubtaskItem(title = title, completed = done) }
            val mergedSubs = when {
                task.subtasks.isEmpty() && newItems.isNotEmpty() -> newItems
                newItems.isNotEmpty() -> task.subtasks + newItems
                else -> task.subtasks
            }
            updateTask(
                task.copy(
                    isChecklistMode = true,
                    subtasks = mergedSubs,
                    description = if (newItems.isNotEmpty()) "" else task.description
                )
            )
        } else {
            val merged = task.subtasks
                .map { it.title.trim() }
                .filter { it.isNotBlank() }
                .joinToString("\n")
            updateTask(
                task.copy(
                    isChecklistMode = false,
                    description = if (merged.isNotBlank()) merged else task.description
                )
            )
        }
    }

    BackHandler {
        didFinishAction = true
        saveClean(task)
        onDismiss()
    }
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
                                didFinishAction = true; onDelete(task)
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
                                toggleChecklistWithConversion()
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
                val todayIsoHeader = TaktDates.todayIso()
                val isHeaderDone = TaktDates.isTaskDoneOnDate(task, todayIsoHeader)
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isHeaderDone) TaktPurple else Color.Transparent)
                        .border(2.dp, if (isHeaderDone) TaktPurple else pColor, RoundedCornerShape(6.dp))
                        .clickable {
                            if (!isHeaderDone && task.repeatRule != RepeatRule.NONE && onDetachComplete != null) {
                                didFinishAction = true
                                onDetachComplete(task, todayIsoHeader)
                                onDismiss()
                            } else {
                                updateTask(TaktDates.toggleTaskCompletion(task, todayIsoHeader, forceDone = !isHeaderDone))
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (isHeaderDone) Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(14.dp))
                }

                Spacer(Modifier.width(12.dp))

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showDateSheet = true }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val displayIsoHeader = TaktDates.effectiveDueDateIso(task, todayIsoHeader)
                    val dateLabel = buildString {
                        append(TaktDates.friendlyDateLabel(displayIsoHeader, isAr, settings.countdownMode))
                        if (!task.isAllDay && task.startMinutes != null) {
                            append(", ")
                            val sm = task.startMinutes ?: 0
                            append(TaktDates.formatMinutes(sm, is24h))
                            append(" - ")
                            append(TaktDates.formatMinutes(sm + task.durationMinutes, is24h))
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

                // Linked Parent Task badge with Unlink action
                if (task.parentTaskId != null && !parentTaskTitle.isNullOrBlank()) {
                    AssistChip(
                        onClick = { updateTask(task.copy(parentTaskId = null)) },
                        leadingIcon = { Icon(Icons.Default.AccountTree, null, tint = TaktPurpleGlow, modifier = Modifier.size(14.dp)) },
                        label = {
                            Text(
                                (if (isAr) "مرتبطة بـ: " else "Parent: ") + parentTaskTitle,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        },
                        trailingIcon = { Icon(Icons.Default.Close, contentDescription = "Unlink", modifier = Modifier.size(14.dp)) }
                    )
                    Spacer(Modifier.height(8.dp))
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

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
                    modifier = Modifier.padding(vertical = 8.dp)
                )

                run {
                    val descLines = task.description.split("\n")
                    val hasInlineChecks = descLines.any {
                        val tr = it.trimStart()
                        tr.startsWith("- [ ] ") || tr.startsWith("- [x] ") || tr.startsWith("- [X] ") || tr == "- [ ]" || tr == "- [x]" ||
                            tr.startsWith("# ") || tr.startsWith("## ") || tr.startsWith("### ")
                    }
                    if (!hasInlineChecks) {
                        var plainTfv by remember(task.id) {
                            mutableStateOf(TextFieldValue(task.description, TextRange(task.description.length)))
                        }
                        if (plainTfv.text != task.description) {
                            val s = plainSelection.start.coerceIn(0, task.description.length)
                            val e = plainSelection.end.coerceIn(0, task.description.length)
                            plainTfv = TextFieldValue(task.description, TextRange(s, e))
                        }
                        BasicTextField(
                            value = plainTfv,
                            onValueChange = { incoming ->
                                val prevText = task.description
                                val cur = incoming.selection.start
                                val insertedNewline = incoming.text.length == prevText.length + 1 &&
                                    cur > 0 && cur <= incoming.text.length &&
                                    incoming.text[cur - 1] == '\n'
                                if (insertedNewline) {
                                    val nlPos = cur - 1
                                    val lineStart = prevText.lastIndexOf('\n', (nlPos - 1).coerceAtLeast(0)).let { if (it == -1) 0 else it + 1 }
                                    val lineBefore = if (nlPos >= lineStart && lineStart <= incoming.text.length) incoming.text.substring(lineStart, nlPos) else ""
                                    val numMatch = Regex("^(\\d{1,3})\\.\\s*(.*)$").find(lineBefore)
                                    val isBullet = lineBefore.startsWith("• ")
                                    val bulletContent = if (isBullet) lineBefore.removePrefix("• ") else ""
                                    if (numMatch != null) {
                                        val num = numMatch.groupValues[1].toIntOrNull() ?: 1
                                        val content = numMatch.groupValues[2]
                                        undoStack = (undoStack + prevText).takeLast(50)
                                        redoStack = emptyList()
                                        if (content.isBlank()) {
                                            // Empty numbered line -> exit list cleanly
                                            val next = incoming.text.substring(0, lineStart) + incoming.text.substring(cur)
                                            val nextCur = lineStart.coerceIn(0, next.length)
                                            plainSelection = TextRange(nextCur, nextCur)
                                            plainTfv = TextFieldValue(next, plainSelection)
                                            updateTask(task.copy(description = next))
                                        } else {
                                            val marker = "${num + 1}. "
                                            val next = incoming.text.substring(0, cur) + marker + incoming.text.substring(cur)
                                            val nextCur = cur + marker.length
                                            plainSelection = TextRange(nextCur, nextCur)
                                            plainTfv = TextFieldValue(next, plainSelection)
                                            updateTask(task.copy(description = next))
                                        }
                                        return@BasicTextField
                                    } else if (isBullet) {
                                        undoStack = (undoStack + prevText).takeLast(50)
                                        redoStack = emptyList()
                                        if (bulletContent.isBlank()) {
                                            val next = incoming.text.substring(0, lineStart) + incoming.text.substring(cur)
                                            val nextCur = lineStart.coerceIn(0, next.length)
                                            plainSelection = TextRange(nextCur, nextCur)
                                            plainTfv = TextFieldValue(next, plainSelection)
                                            updateTask(task.copy(description = next))
                                        } else {
                                            val marker = "• "
                                            val next = incoming.text.substring(0, cur) + marker + incoming.text.substring(cur)
                                            val nextCur = cur + marker.length
                                            plainSelection = TextRange(nextCur, nextCur)
                                            plainTfv = TextFieldValue(next, plainSelection)
                                            updateTask(task.copy(description = next))
                                        }
                                        return@BasicTextField
                                    }
                                }
                                plainSelection = incoming.selection
                                plainTfv = incoming
                                if (incoming.text != prevText) {
                                    if (undoStack.isEmpty() || incoming.text.endsWith(" ") || incoming.text.endsWith("\n") || kotlin.math.abs(incoming.text.length - prevText.length) > 1) {
                                        undoStack = (undoStack + prevText).takeLast(50)
                                        redoStack = emptyList()
                                    }
                                    updateTask(task.copy(description = incoming.text))
                                }
                            },
                            visualTransformation = richVisual,
                            textStyle = TextStyle(
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.88f),
                                fontSize = (15f * settings.fontSizeScale).sp,
                                lineHeight = (22f * settings.fontSizeScale).sp,
                                textDirection = TextDirection.Content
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
                            modifier = Modifier.fillMaxWidth().heightIn(min = if (task.isChecklistMode) 36.dp else 120.dp)
                        )
                    } else {
                        // Single unified TickTick-style editor: inline checkboxes behave purely as text (never complete parent task) and Backspace removes checkbox & blank lines!
                        val sentinel = "\u200B"
                        Column(
                            modifier = Modifier.fillMaxWidth().heightIn(min = if (task.isChecklistMode) 36.dp else 120.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            descLines.forEachIndexed { idx, rawLine ->
                                val tr = rawLine.trimStart()
                                val isUnchecked = tr.startsWith("- [ ] ") || tr == "- [ ]"
                                val isChecked = tr.startsWith("- [x] ") || tr.startsWith("- [X] ") || tr == "- [x]" || tr == "- [X]"
                                val isCheckLine = isUnchecked || isChecked
                                val lineText = if (isCheckLine) tr.drop(5).removePrefix(" ") else rawLine
                                val rowFocus = remember(idx) { androidx.compose.ui.focus.FocusRequester() }
                                LaunchedEffect(pendingFocusLineIdx) {
                                    if (pendingFocusLineIdx == idx) {
                                        runCatching { rowFocus.requestFocus() }
                                        pendingFocusLineIdx = null
                                    }
                                }

                                val handleBackspaceAtStart: () -> Unit = {
                                    val mut = descLines.toMutableList()
                                    if (isCheckLine) {
                                        // 1st Backspace removes the checkbox, keeping any text on the line
                                        mut[idx] = lineText
                                        pendingFocusLineIdx = idx
                                        undoStack = (undoStack + task.description).takeLast(15)
                                        redoStack = emptyList()
                                        updateTask(task.copy(description = mut.joinToString("\n")))
                                    } else if (mut.size > 1) {
                                        if (idx > 0) {
                                            // Backspace on blank/start of plain line removes the line & merges into previous
                                            val prev = mut[idx - 1]
                                            mut[idx - 1] = if (lineText.isEmpty()) prev else prev + lineText
                                            mut.removeAt(idx)
                                            pendingFocusLineIdx = idx - 1
                                        } else {
                                            mut.removeAt(0)
                                            pendingFocusLineIdx = 0
                                        }
                                        undoStack = (undoStack + task.description).takeLast(15)
                                        redoStack = emptyList()
                                        updateTask(task.copy(description = mut.joinToString("\n")))
                                    }
                                }

                                val displayText = sentinel + lineText
                                var tfv by remember(idx, isCheckLine) {
                                    mutableStateOf(TextFieldValue(displayText, TextRange(displayText.length)))
                                }
                                if (tfv.text != displayText) {
                                    val baseSel = if (pendingSelectionLineIdx == idx) {
                                        pendingSelectionLineIdx = null
                                        activeLineSelection
                                    } else {
                                        tfv.selection
                                    }
                                    val s = baseSel.start.coerceIn(1, displayText.length)
                                    val e = baseSel.end.coerceIn(1, displayText.length)
                                    tfv = TextFieldValue(displayText, TextRange(s, e))
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (isCheckLine) {
                                        Box(
                                            modifier = Modifier
                                                .size(18.dp)
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(if (isChecked) TaktPurple else Color.Transparent)
                                                .border(
                                                    width = 1.6.dp,
                                                    color = if (isChecked) TaktPurple else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                                    shape = RoundedCornerShape(5.dp)
                                                )
                                                .clickable {
                                                    val mut = descLines.toMutableList()
                                                    mut[idx] = (if (!isChecked) "- [x] " else "- [ ] ") + lineText
                                                    undoStack = (undoStack + task.description).takeLast(50)
                                                    redoStack = emptyList()
                                                    updateTask(task.copy(description = mut.joinToString("\n")))
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (isChecked) {
                                                Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                                            }
                                        }
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    BasicTextField(
                                        value = tfv,
                                        visualTransformation = richVisual,
                                        onValueChange = { incoming ->
                                            activeLineSelection = incoming.selection
                                            val raw = incoming.text
                                            // Soft keyboard Backspace at start deleted the invisible sentinel!
                                            if (!raw.startsWith(sentinel)) {
                                                handleBackspaceAtStart()
                                                return@BasicTextField
                                            }
                                            val typed = raw.removePrefix(sentinel)
                                            if (typed.contains("\n")) {
                                                val before = typed.substringBefore("\n")
                                                val after = typed.substringAfter("\n")
                                                val mut = descLines.toMutableList()
                                                if (isCheckLine && before.isBlank() && after.isBlank()) {
                                                    mut[idx] = ""
                                                    pendingFocusLineIdx = idx
                                                } else {
                                                    val numMatch = Regex("^(\\d{1,3})\\.\\s*(.*)$").find(before)
                                                    val isBullet = !isCheckLine && before.startsWith("• ")
                                                    val isEmptyNum = !isCheckLine && numMatch != null && numMatch.groupValues[2].isBlank()
                                                    val isEmptyBullet = isBullet && before.removePrefix("• ").isBlank()
                                                    if (isEmptyNum || isEmptyBullet) {
                                                        mut[idx] = after
                                                        pendingFocusLineIdx = idx
                                                    } else {
                                                        val newLine = when {
                                                            isCheckLine -> "- [ ] $after"
                                                            isBullet -> "• $after"
                                                            numMatch != null -> "${(numMatch.groupValues[1].toIntOrNull() ?: 1) + 1}. $after"
                                                            else -> after
                                                        }
                                                        mut[idx] = if (isCheckLine) (if (isChecked) "- [x] " else "- [ ] ") + before else before
                                                        mut.add(idx + 1, newLine)
                                                        pendingFocusLineIdx = idx + 1
                                                    }
                                                }
                                                undoStack = (undoStack + task.description).takeLast(50)
                                                redoStack = emptyList()
                                                updateTask(task.copy(description = mut.joinToString("\n")))
                                            } else {
                                                tfv = incoming
                                                val mut = descLines.toMutableList()
                                                val newVal = if (isCheckLine) (if (isChecked) "- [x] " else "- [ ] ") + typed else typed
                                                mut[idx] = newVal
                                                if (undoStack.isEmpty() || typed.endsWith(" ") || kotlin.math.abs(typed.length - lineText.length) > 1) {
                                                    undoStack = (undoStack + task.description).takeLast(50)
                                                    redoStack = emptyList()
                                                }
                                                updateTask(task.copy(description = mut.joinToString("\n")))
                                            }
                                        },
                                        textStyle = run {
                                            val hLevel = when {
                                                !isCheckLine && lineText.startsWith("### ") -> 3
                                                !isCheckLine && lineText.startsWith("## ") -> 2
                                                !isCheckLine && lineText.startsWith("# ") -> 1
                                                else -> 0
                                            }
                                            val fSize = when (hLevel) {
                                                1 -> 21f
                                                2 -> 18.5f
                                                3 -> 16.5f
                                                else -> 15f
                                            }
                                            TextStyle(
                                                color = when {
                                                    isChecked -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                                    hLevel > 0 -> TaktPurpleGlow
                                                    else -> MaterialTheme.colorScheme.onBackground.copy(alpha = 0.90f)
                                                },
                                                fontSize = (fSize * settings.fontSizeScale).sp,
                                                lineHeight = ((fSize + 7f) * settings.fontSizeScale).sp,
                                                fontWeight = if (hLevel > 0) FontWeight.Bold else FontWeight.Normal,
                                                textDecoration = if (isChecked) TextDecoration.LineThrough else TextDecoration.None,
                                                textDirection = TextDirection.Content
                                            )
                                        },
                                        cursorBrush = SolidColor(TaktPurple),
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(vertical = 4.dp)
                                            .focusRequester(rowFocus)
                                            .onPreviewKeyEvent { ev ->
                                                if (ev.type == KeyEventType.KeyDown && ev.key == Key.Backspace && tfv.selection.start <= 1 && tfv.selection.collapsed) {
                                                    handleBackspaceAtStart()
                                                    true
                                                } else false
                                            }
                                            .onFocusChanged { fs ->
                                                if (fs.isFocused) focusedDescLineIdx = idx
                                            },
                                        decorationBox = { inner ->
                                            if (lineText.isEmpty() && isCheckLine) {
                                                Text(
                                                    if (isAr) "عنصر..." else "Item...",
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                                    fontSize = 15.sp
                                                )
                                            }
                                            inner()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                if (task.isChecklistMode) {
                    Spacer(Modifier.height(6.dp))
                    // Interactive borderless Checklist Mode (Enter adds a new checkbox item)
                    var focusSubtaskId by remember { mutableStateOf<String?>(null) }
                    val addEmptyBelow: (String?) -> Unit = { afterId ->
                        val created = SubtaskItem(title = "")
                        val list = task.subtasks.toMutableList()
                        val idx = if (afterId == null) list.lastIndex else list.indexOfFirst { it.id == afterId }
                        if (idx >= 0) list.add(idx + 1, created) else list.add(created)
                        focusSubtaskId = created.id
                        updateTask(task.copy(subtasks = list))
                    }
                    task.subtasks.forEach { st ->
                        val rowFocus = remember(st.id) { androidx.compose.ui.focus.FocusRequester() }
                        LaunchedEffect(focusSubtaskId) {
                            if (focusSubtaskId == st.id) {
                                runCatching { rowFocus.requestFocus() }
                                focusSubtaskId = null
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val todayIsoSub = TaktDates.todayIso()
                            val isSubChecked = TaktDates.isSubtaskDoneOnDate(task, st, todayIsoSub)
                            Checkbox(
                                checked = isSubChecked,
                                colors = CheckboxDefaults.colors(
                                    checkedColor = TaktPurple,
                                    uncheckedColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                    checkmarkColor = Color.White
                                ),
                                modifier = Modifier.size(24.dp).scale(0.84f),
                                onCheckedChange = { checked ->
                                    if (task.repeatRule != RepeatRule.NONE) {
                                        val curMap = task.subtaskDoneDates.toMutableMap()
                                        val curDates = curMap[st.id] ?: emptyList()
                                        val updatedDates = if (checked) (curDates + todayIsoSub).distinct() else (curDates - todayIsoSub)
                                        if (updatedDates.isEmpty()) curMap.remove(st.id) else curMap[st.id] = updatedDates
                                        val realSubs = task.subtasks.filter { it.title.isNotBlank() }
                                        val allDoneToday = realSubs.isNotEmpty() && realSubs.all { sub ->
                                            todayIsoSub in (curMap[sub.id] ?: emptyList())
                                        }
                                        val nextParentDates = when {
                                            allDoneToday -> (task.completedDates + todayIsoSub).distinct()
                                            !checked -> task.completedDates - todayIsoSub
                                            else -> task.completedDates
                                        }
                                        val updatedSubTask = task.copy(
                                            completed = false,
                                            subtaskDoneDates = curMap,
                                            completedDates = nextParentDates
                                        )
                                        if (allDoneToday && onDetachComplete != null) {
                                            didFinishAction = true
                                            onDetachComplete(updatedSubTask, todayIsoSub)
                                            onDismiss()
                                        } else {
                                            updateTask(updatedSubTask)
                                        }
                                    } else {
                                        val next = task.subtasks.map {
                                            if (it.id == st.id) it.copy(completed = checked) else it
                                        }
                                        val realSubs = next.filter { it.title.isNotBlank() }
                                        val allDone = realSubs.isNotEmpty() && realSubs.all { it.completed }
                                        val nextParentDone = when {
                                            allDone -> true
                                            !checked && task.completed -> false
                                            else -> task.completed
                                        }
                                        updateTask(task.copy(subtasks = next, completed = nextParentDone))
                                    }
                                }
                            )
                            androidx.compose.foundation.text.BasicTextField(
                                value = st.title,
                                onValueChange = { txt ->
                                    if (txt.contains("\n")) {
                                        val clean = txt.replace("\n", "")
                                        val next = task.subtasks.map {
                                            if (it.id == st.id) it.copy(title = clean) else it
                                        }
                                        val created = SubtaskItem(title = "")
                                        val mut = next.toMutableList()
                                        val idx = mut.indexOfFirst { it.id == st.id }
                                        if (idx >= 0) mut.add(idx + 1, created) else mut.add(created)
                                        focusSubtaskId = created.id
                                        updateTask(task.copy(subtasks = mut))
                                    } else {
                                        val next = task.subtasks.map {
                                            if (it.id == st.id) it.copy(title = txt) else it
                                        }
                                        updateTask(task.copy(subtasks = next))
                                    }
                                },
                                textStyle = androidx.compose.ui.text.TextStyle(
                                    color = if (st.completed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                    fontSize = 15.sp,
                                    textDecoration = if (st.completed) TextDecoration.LineThrough else TextDecoration.None,
                                    textDirection = TextDirection.Content
                                ),
                                cursorBrush = androidx.compose.ui.graphics.SolidColor(TaktPurpleGlow),
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                    imeAction = androidx.compose.ui.text.input.ImeAction.Next
                                ),
                                keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                                    onNext = { addEmptyBelow(st.id) },
                                    onDone = { addEmptyBelow(st.id) }
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 8.dp)
                                    .focusRequester(rowFocus),
                                decorationBox = { inner ->
                                    if (st.title.isEmpty()) {
                                        Text(
                                            if (isAr) "عنصر جديد..." else "Checklist item...",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                            fontSize = 15.sp
                                        )
                                    }
                                    inner()
                                }
                            )
                            IconButton(
                                onClick = {
                                    updateTask(task.copy(subtasks = task.subtasks.filterNot { it.id == st.id }))
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.Close, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    if (task.subtasks.isEmpty()) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                        Checkbox(checked = false, onCheckedChange = null, enabled = false)
                        androidx.compose.foundation.text.BasicTextField(
                            value = newSubtask,
                            onValueChange = { txt ->
                                if (txt.contains("\n")) {
                                    val clean = txt.replace("\n", "").trim()
                                    if (clean.isNotEmpty()) {
                                        val created = SubtaskItem(title = clean)
                                        val emptyNext = SubtaskItem(title = "")
                                        focusSubtaskId = emptyNext.id
                                        updateTask(task.copy(subtasks = task.subtasks + created + emptyNext))
                                        newSubtask = ""
                                    }
                                } else {
                                    newSubtask = txt
                                }
                            },
                            textStyle = androidx.compose.ui.text.TextStyle(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 15.sp
                            ),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(TaktPurpleGlow),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                imeAction = androidx.compose.ui.text.input.ImeAction.Next
                            ),
                            keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                                onNext = {
                                    if (newSubtask.isNotBlank()) {
                                        val created = SubtaskItem(title = newSubtask.trim())
                                        val emptyNext = SubtaskItem(title = "")
                                        focusSubtaskId = emptyNext.id
                                        updateTask(task.copy(subtasks = task.subtasks + created + emptyNext))
                                        newSubtask = ""
                                    } else {
                                        addEmptyBelow(null)
                                    }
                                },
                                onDone = {
                                    if (newSubtask.isNotBlank()) {
                                        val created = SubtaskItem(title = newSubtask.trim())
                                        val emptyNext = SubtaskItem(title = "")
                                        focusSubtaskId = emptyNext.id
                                        updateTask(task.copy(subtasks = task.subtasks + created + emptyNext))
                                        newSubtask = ""
                                    }
                                }
                            ),
                            modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                            decorationBox = { inner ->
                                if (newSubtask.isEmpty()) {
                                    Text(
                                        if (isAr) "إضافة عنصر..." else "Add checklist item...",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                        fontSize = 15.sp
                                    )
                                }
                                inner()
                            }
                        )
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
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = {
                        val mut = if (task.description.isEmpty()) mutableListOf("") else task.description.split("\n").toMutableList()
                        val hasInlineNow = mut.any {
                            val tr = it.trimStart()
                            tr.startsWith("- [ ] ") || tr.startsWith("- [x] ") || tr.startsWith("- [X] ") || tr == "- [ ]" || tr == "- [x]" ||
                                tr.startsWith("# ") || tr.startsWith("## ") || tr.startsWith("### ")
                        }
                        val idx = if (hasInlineNow) {
                            focusedDescLineIdx?.takeIf { it in mut.indices } ?: mut.lastIndex
                        } else {
                            val cur = plainSelection.min.coerceIn(0, task.description.length)
                            task.description.substring(0, cur).count { it == '\n' }.coerceIn(0, mut.lastIndex)
                        }
                        val line = mut[idx]
                        mut[idx] = when {
                            line.startsWith("### ") -> line.drop(4)
                            line.startsWith("## ") -> "### " + line.drop(3)
                            line.startsWith("# ") -> "## " + line.drop(2)
                            else -> "# " + line
                        }
                        undoStack = (undoStack + task.description).takeLast(50)
                        redoStack = emptyList()
                        val endOfLine = mut[idx].length
                        activeLineSelection = TextRange(endOfLine + 1, endOfLine + 1)
                        pendingSelectionLineIdx = idx
                        pendingFocusLineIdx = idx
                        val nextDesc = mut.joinToString("\n")
                        val plainCur = mut.take(idx).sumOf { it.length + 1 } + endOfLine
                        plainSelection = TextRange(plainCur.coerceIn(0, nextDesc.length), plainCur.coerceIn(0, nextDesc.length))
                        updateTask(task.copy(description = nextDesc))
                    }) {
                        Text("H1", fontWeight = FontWeight.ExtraBold, color = TaktPurpleGlow)
                    }
                    TextButton(onClick = { wrapWithFormat("**", if (isAr) "عريض" else "bold") }) {
                        Text("B", fontWeight = FontWeight.ExtraBold)
                    }
                    TextButton(onClick = { wrapWithFormat("*", if (isAr) "مائل" else "italic") }) {
                        Text("I", fontStyle = FontStyle.Italic, fontWeight = FontWeight.SemiBold)
                    }
                    TextButton(onClick = { wrapWithFormat("~~", if (isAr) "مشطوب" else "strike") }) {
                        Text("S", textDecoration = TextDecoration.LineThrough)
                    }
                    TextButton(onClick = { wrapWithFormat("==", if (isAr) "مميّز" else "highlight") }) {
                        Text("HL", color = Color(0xFFF59E0B), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    IconButton(onClick = {
                        val mut = if (task.description.isEmpty()) mutableListOf() else task.description.split("\n").toMutableList()
                        val targetIdx = focusedDescLineIdx?.takeIf { it in mut.indices } ?: mut.lastIndex.takeIf { it >= 0 }
                        if (targetIdx != null) {
                            val tr = mut[targetIdx].trimStart()
                            val isUn = tr.startsWith("- [ ] ") || tr == "- [ ]"
                            val isCh = tr.startsWith("- [x] ") || tr.startsWith("- [X] ") || tr == "- [x]" || tr == "- [X]"
                            if (isUn || isCh) {
                                mut[targetIdx] = tr.drop(5).removePrefix(" ")
                            } else {
                                mut[targetIdx] = "- [ ] ${mut[targetIdx].trimStart()}"
                            }
                            pendingFocusLineIdx = targetIdx
                        } else {
                            mut.add("- [ ] ")
                            pendingFocusLineIdx = 0
                        }
                        updateTask(task.copy(description = mut.joinToString("\n")))
                    }) {
                        Icon(Icons.Default.CheckBox, contentDescription = "Inline Checklist", modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = {
                        val mut = if (task.description.isEmpty()) mutableListOf("") else task.description.split("\n").toMutableList()
                        val hasInlineNow = mut.any {
                            val tr = it.trimStart()
                            tr.startsWith("- [ ] ") || tr.startsWith("- [x] ") || tr.startsWith("- [X] ") || tr == "- [ ]" || tr == "- [x]" ||
                                tr.startsWith("# ") || tr.startsWith("## ") || tr.startsWith("### ")
                        }
                        val idx = if (hasInlineNow) {
                            focusedDescLineIdx?.takeIf { it in mut.indices } ?: mut.lastIndex
                        } else {
                            val cur = plainSelection.min.coerceIn(0, task.description.length)
                            task.description.substring(0, cur).count { it == '\n' }.coerceIn(0, mut.lastIndex)
                        }
                        mut[idx] = if (mut[idx].startsWith("• ")) mut[idx].drop(2) else "• " + mut[idx]
                        undoStack = (undoStack + task.description).takeLast(50)
                        redoStack = emptyList()
                        val endOfLine = mut[idx].length
                        activeLineSelection = TextRange(endOfLine + 1, endOfLine + 1)
                        pendingSelectionLineIdx = idx
                        pendingFocusLineIdx = idx
                        val nextDesc = mut.joinToString("\n")
                        val plainCur = mut.take(idx).sumOf { it.length + 1 } + endOfLine
                        plainSelection = TextRange(plainCur.coerceIn(0, nextDesc.length), plainCur.coerceIn(0, nextDesc.length))
                        updateTask(task.copy(description = nextDesc))
                    }) {
                        Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = "Bullet", modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = {
                        val mut = if (task.description.isEmpty()) mutableListOf("") else task.description.split("\n").toMutableList()
                        val hasInlineNow = mut.any {
                            val tr = it.trimStart()
                            tr.startsWith("- [ ] ") || tr.startsWith("- [x] ") || tr.startsWith("- [X] ") || tr == "- [ ]" || tr == "- [x]" ||
                                tr.startsWith("# ") || tr.startsWith("## ") || tr.startsWith("### ")
                        }
                        val idx = if (hasInlineNow) {
                            focusedDescLineIdx?.takeIf { it in mut.indices } ?: mut.lastIndex
                        } else {
                            val cur = plainSelection.min.coerceIn(0, task.description.length)
                            task.description.substring(0, cur).count { it == '\n' }.coerceIn(0, mut.lastIndex)
                        }
                        mut[idx] = if (Regex("^\\d{1,3}\\.\\s*").containsMatchIn(mut[idx])) mut[idx].replaceFirst(Regex("^\\d{1,3}\\.\\s*"), "") else "1. " + mut[idx]
                        undoStack = (undoStack + task.description).takeLast(50)
                        redoStack = emptyList()
                        val endOfLine = mut[idx].length
                        activeLineSelection = TextRange(endOfLine + 1, endOfLine + 1)
                        pendingSelectionLineIdx = idx
                        pendingFocusLineIdx = idx
                        val nextDesc = mut.joinToString("\n")
                        val plainCur = mut.take(idx).sumOf { it.length + 1 } + endOfLine
                        plainSelection = TextRange(plainCur.coerceIn(0, nextDesc.length), plainCur.coerceIn(0, nextDesc.length))
                        updateTask(task.copy(description = nextDesc))
                    }) {
                        Icon(Icons.Default.FormatListNumbered, contentDescription = "Numbered", modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = {
                        val mut = if (task.description.isEmpty()) mutableListOf("") else task.description.split("\n").toMutableList()
                        val idx = focusedDescLineIdx?.takeIf { it in mut.indices } ?: mut.lastIndex
                        mut[idx] = mut[idx] + " [${TaktDates.nowTimestampLabel()}]"
                        undoStack = (undoStack + task.description).takeLast(50)
                        redoStack = emptyList()
                        updateTask(task.copy(description = mut.joinToString("\n")))
                    }) {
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
                IconButton(onClick = { toggleChecklistWithConversion() }) {
                    Icon(Icons.Default.CheckBox, contentDescription = "Checklist")
                }
                IconButton(onClick = { showDateSheet = true }) {
                    Icon(Icons.Default.CalendarToday, contentDescription = "Date")
                }
                Spacer(Modifier.weight(1f))
                val canSave = task.title.isNotBlank()
                Surface(
                    shape = CircleShape,
                    color = if (canSave) TaktPurple else TaktPurple.copy(alpha = 0.35f),
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable {
                            didFinishAction = true
                            if (canSave) saveClean(task)
                            onDismiss()
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = if (isAr) "حفظ" else "Save",
                            tint = Color.White.copy(alpha = if (canSave) 1f else 0.65f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }

    if (showQuickTimeDialog) {
        InteractiveTimelineDialog(
            dateIso = TaktDates.effectiveDueDateIso(task, TaktDates.todayIso()).ifBlank { TaktDates.todayIso() },
            initialStartMin = task.startMinutes ?: 9 * 60,
            initialDurationMin = task.durationMinutes.coerceIn(15, 1440),
            is24h = is24h,
            onConfirm = { s, d ->
                updateTask(
                    task.copy(
                        dueDateIso = task.dueDateIso.ifBlank { TaktDates.todayIso() },
                        isAllDay = false,
                        startMinutes = s,
                        durationMinutes = d
                    )
                )
                showQuickTimeDialog = false
            },
            onDismiss = { showQuickTimeDialog = false }
        )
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
internal fun DateDurationSheet(
    task: TaskItem,
    settings: TaktSettings,
    is24h: Boolean,
    onApply: (TaskItem) -> Unit,
    onDismiss: () -> Unit
) {
    val isAr = settings.language == "ar"
    var tab by remember { mutableIntStateOf(0) } // 0=Date, 1=Duration
    var dateIso by remember { mutableStateOf(TaktDates.effectiveDueDateIso(task, TaktDates.todayIso()).ifBlank { TaktDates.todayIso() }) }
    var endDateIso by remember { mutableStateOf(task.endDateIso.ifBlank { dateIso }) }
    var isAllDay by remember { mutableStateOf(task.isAllDay) }
    var startMin by remember { mutableIntStateOf(task.startMinutes ?: 15 * 60) }
    var durMin by remember { mutableIntStateOf(task.durationMinutes.coerceIn(15, 1440)) }
    var reminder by remember { mutableStateOf(task.reminder) }
    var constantRem by remember { mutableStateOf(task.constantReminder) }
    var repeatRule by remember { mutableStateOf(task.repeatRule) }
    var repeatInterval by remember { mutableIntStateOf(task.repeatInterval.coerceAtLeast(1)) }
    var repeatUnit by remember { mutableStateOf(task.repeatUnit.ifBlank { "WEEK" }) }
    var repeatType by remember { mutableStateOf(task.repeatType.ifBlank { "DUE" }) }
    var repeatDays by remember { mutableStateOf(task.repeatDays.toSet()) }
    var repeatMonthMode by remember { mutableStateOf(task.repeatMonthMode.ifBlank { "EACH" }) }
    var repeatMonthDays by remember { mutableStateOf(task.repeatMonthDays.toSet()) }
    var skipWeekends by remember { mutableStateOf(task.skipWeekends) }
    var repeatEndCount by remember { mutableIntStateOf(task.repeatEndCount) }
    var repeatEndIso by remember { mutableStateOf(task.repeatEndIso) }

    var monthOffset by remember { mutableIntStateOf(0) }
    var showRangeDialog by remember { mutableStateOf(false) }
    var rangeDialogTab by remember { mutableIntStateOf(0) }
    var rangeSingleMode by remember { mutableStateOf(false) }
    var showTimelineDialog by remember { mutableStateOf(false) }
    var showReminderDialog by remember { mutableStateOf(false) }
    var showRepeatDialog by remember { mutableStateOf(false) }
    var showCustomRepeatDialog by remember { mutableStateOf(false) }
    var showRepeatEndsDialog by remember { mutableStateOf(false) }

    if (endDateIso < dateIso) endDateIso = dateIso

    // Month calendar grid helper (Gregorian ONLY, Calendar API 24+)
    val monthCal = remember(monthOffset) {
        TaktDates.todayCalendar().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, monthOffset)
        }
    }
    val monthTitle = remember(monthCal) {
        val mName = monthCal.getDisplayName(Calendar.MONTH, Calendar.LONG, Locale.US) ?: "Month"
        "$mName ${monthCal.get(Calendar.YEAR)}"
    }
    val daysInMonth = monthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val firstDayOfWeekIdx = (monthCal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY + 7) % 7
    val todayIso = TaktDates.todayIso()

    val repeatSummary: String = remember(repeatRule, repeatInterval, repeatUnit, repeatDays, repeatMonthMode, isAr) {
        when (repeatRule) {
            RepeatRule.CUSTOM -> when (repeatUnit) {
                "DAY" -> if (repeatInterval == 1) "Daily" else "Every $repeatInterval days"
                "WEEK" -> {
                    when {
                        repeatDays == setOf(1, 7) -> "Every Weekend"
                        repeatDays == setOf(2, 3, 4, 5, 6) -> "Every Weekday"
                        repeatDays.isNotEmpty() -> {
                            val names = listOf(1 to "Sun", 2 to "Mon", 3 to "Tue", 4 to "Wed", 5 to "Thu", 6 to "Fri", 7 to "Sat")
                            val s = names.filter { it.first in repeatDays }.joinToString(", ") { it.second }
                            if (repeatInterval == 1) "Weekly on $s" else "Every $repeatInterval weeks on $s"
                        }
                        else -> "Every $repeatInterval week(s)"
                    }
                }
                "MONTH" -> if (repeatMonthMode == "WORKDAY") "Monthly (Workday)" else "Monthly"
                else -> "Yearly"
            }
            RepeatRule.NONE -> if (isAr) "بدون" else "None"
            else -> if (isAr) repeatRule.labelAr else repeatRule.labelEn
        }
    }

    val applyChanges: () -> Unit = {
        onApply(
            task.copy(
                dueDateIso = dateIso,
                endDateIso = if (isAllDay && endDateIso >= dateIso) endDateIso else "",
                isAllDay = isAllDay,
                startMinutes = if (isAllDay) null else startMin,
                durationMinutes = durMin,
                reminder = reminder,
                constantReminder = constantRem,
                repeatRule = repeatRule,
                repeatInterval = repeatInterval,
                repeatUnit = repeatUnit,
                repeatType = repeatType,
                repeatDays = repeatDays.toList().sorted(),
                repeatMonthMode = repeatMonthMode,
                repeatMonthDays = repeatMonthDays.toList().sorted(),
                skipWeekends = skipWeekends,
                repeatEndCount = repeatEndCount,
                repeatEndIso = repeatEndIso
            )
        )
    }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header: X | Date | Duration | Check
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(if (isAr) "التاريخ" else "Date", if (isAr) "المدة" else "Duration").forEachIndexed { idx, label ->
                            val selected = tab == idx
                            Column(
                                modifier = Modifier
                                    .clickable { tab = idx }
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    label,
                                    color = if (selected) TaktPurpleGlow else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 15.sp
                                )
                                Spacer(Modifier.height(4.dp))
                                Box(
                                    Modifier
                                        .width(50.dp)
                                        .height(2.5.dp)
                                        .background(if (selected) TaktPurple else Color.Transparent, RoundedCornerShape(2.dp))
                                )
                            }
                        }
                    }
                    IconButton(onClick = applyChanges, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.Check, contentDescription = "Apply", tint = TaktPurpleGlow)
                    }
                }

                if (tab == 0) {
                    // --- DATE TAB ---
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        val nextMonOffset = remember {
                            val c = TaktDates.todayCalendar()
                            val dow = c.get(Calendar.DAY_OF_WEEK)
                            ((Calendar.MONDAY - dow + 7) % 7).let { if (it == 0) 7 else it }
                        }
                        val shortcuts = listOf(
                            Triple(if (isAr) "اليوم" else "Today", Icons.Default.Today) {
                                dateIso = TaktDates.todayIso(); endDateIso = dateIso; monthOffset = 0
                            },
                            Triple(if (isAr) "غداً" else "Tomorrow", Icons.Default.WbSunny) {
                                dateIso = TaktDates.offsetFromTodayIso(1); endDateIso = dateIso; monthOffset = 0
                            },
                            Triple(if (isAr) "الإثنين" else "Next Mon", Icons.Default.Event) {
                                dateIso = TaktDates.offsetFromTodayIso(nextMonOffset); endDateIso = dateIso; monthOffset = 0
                            },
                            Triple(if (isAr) "مساءً" else "Evening", Icons.Default.NightsStay) {
                                dateIso = TaktDates.todayIso(); endDateIso = dateIso; isAllDay = false; startMin = 18 * 60; durMin = 60
                            }
                        )
                        shortcuts.forEach { (label, icon, action) ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { action() }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(icon, contentDescription = label, tint = TaktPurpleGlow, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.height(2.dp))
                                Text(label, fontSize = 11.sp)
                            }
                        }
                    }

                    // Month Header + Nav
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = { monthOffset-- }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.ChevronLeft, contentDescription = "Prev")
                        }
                        Text(monthTitle, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        IconButton(onClick = { monthOffset++ }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.ChevronRight, contentDescription = "Next")
                        }
                    }

                    // Weekday headers
                    Row(modifier = Modifier.fillMaxWidth()) {
                        if (settings.showWeekNumbers) {
                            Text("W", modifier = Modifier.width(24.dp), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                        }
                        listOf("S", "M", "T", "W", "T", "F", "S").forEach { d ->
                            Text(d, modifier = Modifier.weight(1f), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                        }
                    }

                    // Calendar grid
                    val totalCells = firstDayOfWeekIdx + daysInMonth
                    val rows = (totalCells + 6) / 7
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (r in 0 until rows) {
                            val rowStartCal = (monthCal.clone() as Calendar).apply {
                                add(Calendar.DAY_OF_MONTH, (r * 7) - firstDayOfWeekIdx)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                if (settings.showWeekNumbers) {
                                    Text(
                                        "W${rowStartCal.get(Calendar.WEEK_OF_YEAR)}",
                                        modifier = Modifier.width(24.dp),
                                        fontSize = 9.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                for (c in 0 until 7) {
                                    val cellIdx = r * 7 + c
                                    val dayNum = cellIdx - firstDayOfWeekIdx + 1
                                    if (dayNum in 1..daysInMonth) {
                                        val cellCal = (monthCal.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, dayNum) }
                                        val iso = TaktDates.toIso(cellCal)
                                        val isSelected = iso == dateIso
                                        val isToday = iso == todayIso
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(34.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        isSelected -> TaktPurple
                                                        isToday -> TaktPurple.copy(alpha = 0.22f)
                                                        else -> Color.Transparent
                                                    }
                                                )
                                                .clickable {
                                                    dateIso = iso
                                                    if (endDateIso < iso) endDateIso = iso
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                dayNum.toString(),
                                                fontSize = 12.sp,
                                                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                                color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    } else {
                                        Spacer(Modifier.weight(1f).height(34.dp))
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                    // Time row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showTimelineDialog = true }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(12.dp))
                        Text(if (isAr) "الوقت" else "Time", modifier = Modifier.weight(1f), fontSize = 14.sp)
                        if (!isAllDay) {
                            Text(formatCompactTime(startMin, is24h), color = TaktPurpleGlow, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            IconButton(onClick = { isAllDay = true }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Clear", modifier = Modifier.size(16.dp))
                            }
                        } else {
                            Text(if (isAr) "بدون" else "None", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                            Icon(Icons.Default.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else {
                    // --- DURATION TAB (TickTick-parity) ---
                    // Two clickable side-by-side summary cards
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (!isAllDay) {
                            // Date card
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f))
                                    .clickable {
                                        rangeSingleMode = true
                                        rangeDialogTab = 0
                                        showRangeDialog = true
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Text(if (isAr) "التاريخ" else "Date", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(4.dp))
                                Text(formatShortDayMonth(dateIso), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TaktPurpleGlow)
                                Text(TaktDates.friendlyDateLabel(dateIso, isAr), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            // Time card (opens Interactive Vertical Timeline Dialog!)
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f))
                                    .clickable { showTimelineDialog = true }
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Text(if (isAr) "الوقت" else "Time", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "${formatCompactTime(startMin, is24h)} - ${formatCompactTime(startMin + durMin, is24h)}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = TaktPurpleGlow,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "Duration: ${formatDurationLabel(durMin)}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            // All-day ON -> Start / End multi-day cards
                            val spanDays = formatRangeDays(dateIso, endDateIso)
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f))
                                    .clickable {
                                        rangeSingleMode = false
                                        rangeDialogTab = 0
                                        showRangeDialog = true
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Text(if (isAr) "البداية" else "Start", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(4.dp))
                                Text(formatShortDayMonth(dateIso), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TaktPurpleGlow)
                                Text(TaktDates.friendlyDateLabel(dateIso, isAr), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f))
                                    .clickable {
                                        rangeSingleMode = false
                                        rangeDialogTab = 1
                                        showRangeDialog = true
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Text(if (isAr) "النهاية" else "End", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(4.dp))
                                Text(formatShortDayMonth(endDateIso), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TaktPurpleGlow)
                                Text(
                                    "Duration: $spanDays day${if (spanDays > 1) "s" else ""}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // All day toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(if (isAr) "طوال اليوم" else "All day", modifier = Modifier.weight(1f), fontSize = 15.sp)
                        Switch(checked = isAllDay, onCheckedChange = { checked ->
                            isAllDay = checked
                            if (checked && endDateIso < dateIso) endDateIso = dateIso
                        })
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                }

                // Shared Reminder Row (both Date & Duration tabs)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showReminderDialog = true }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.NotificationsNone, contentDescription = null, modifier = Modifier.size(20.dp), tint = if (reminder != ReminderOption.NONE) TaktPurpleGlow else MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(12.dp))
                    Text(if (isAr) "التذكير" else "Reminder", modifier = Modifier.weight(1f), fontSize = 14.sp)
                    if (reminder != ReminderOption.NONE) {
                        Text(
                            (if (isAr) reminder.labelAr else reminder.labelEn) + (if (constantRem) " •" else ""),
                            color = TaktPurpleGlow,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        IconButton(onClick = { reminder = ReminderOption.NONE; constantRem = false }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Clear", modifier = Modifier.size(16.dp))
                        }
                    } else {
                        Text(if (isAr) "بدون" else "None", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                        Icon(Icons.Default.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                // Shared Repeat Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showRepeatDialog = true }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Repeat, contentDescription = null, modifier = Modifier.size(20.dp), tint = if (repeatRule != RepeatRule.NONE) TaktPurpleGlow else MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(12.dp))
                    Text(if (isAr) "التكرار" else "Repeat", modifier = Modifier.weight(1f), fontSize = 14.sp)
                    if (repeatRule != RepeatRule.NONE) {
                        Text(repeatSummary, color = TaktPurpleGlow, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        IconButton(onClick = { repeatRule = RepeatRule.NONE; repeatEndCount = 0; repeatEndIso = "" }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Clear", modifier = Modifier.size(16.dp))
                        }
                    } else {
                        Text(if (isAr) "بدون" else "None", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                        Icon(Icons.Default.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                // Repeat Ends Row (only when Repeat != NONE)
                if (repeatRule != RepeatRule.NONE) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showRepeatEndsDialog = true }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.EventBusy, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(12.dp))
                        Text(if (isAr) "ينتهي التكرار" else "Repeat Ends", modifier = Modifier.weight(1f), fontSize = 14.sp)
                        val endText = when {
                            repeatEndCount > 0 -> "$repeatEndCount times"
                            repeatEndIso.isNotBlank() -> formatShortDayMonth(repeatEndIso)
                            else -> if (isAr) "بلا نهاية" else "Endlessly"
                        }
                        Text(endText, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                        Icon(Icons.Default.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                // Bottom CLEAR action
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    TextButton(onClick = {
                        onApply(
                            task.copy(
                                dueDateIso = "",
                                endDateIso = "",
                                isAllDay = true,
                                startMinutes = null,
                                reminder = ReminderOption.NONE,
                                constantReminder = false,
                                repeatRule = RepeatRule.NONE,
                                repeatEndCount = 0,
                                repeatEndIso = ""
                            )
                        )
                    }) {
                        Text(
                            if (isAr) "مسح" else "CLEAR",
                            color = Color(0xFFEF4444),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }

    // --- Child Dialogs ---
    if (showRangeDialog) {
        RangeCalendarDialog(
            initialStartIso = dateIso,
            initialEndIso = endDateIso,
            initialTab = rangeDialogTab,
            singleDateMode = rangeSingleMode,
            onConfirm = { s, e ->
                dateIso = s
                endDateIso = e
                showRangeDialog = false
            },
            onDismiss = { showRangeDialog = false }
        )
    }

    if (showTimelineDialog) {
        InteractiveTimelineDialog(
            dateIso = dateIso,
            initialStartMin = startMin,
            initialDurationMin = durMin,
            is24h = is24h,
            onConfirm = { s, d ->
                startMin = s
                durMin = d
                isAllDay = false
                showTimelineDialog = false
            },
            onDismiss = { showTimelineDialog = false }
        )
    }

    if (showReminderDialog) {
        ReminderPickerDialog(
            selected = reminder,
            constantReminder = constantRem,
            isAr = isAr,
            onConfirm = { opt, constVal ->
                reminder = opt
                constantRem = constVal
                showReminderDialog = false
            },
            onDismiss = { showReminderDialog = false }
        )
    }

    if (showRepeatDialog) {
        RepeatPickerDialog(
            selected = repeatRule,
            anchorDateIso = dateIso,
            isAr = isAr,
            onSelect = { r ->
                repeatRule = r
                showRepeatDialog = false
            },
            onCustom = {
                showRepeatDialog = false
                showCustomRepeatDialog = true
            },
            onDismiss = { showRepeatDialog = false }
        )
    }

    if (showCustomRepeatDialog) {
        CustomRepeatDialog(
            initialInterval = repeatInterval,
            initialUnit = repeatUnit,
            initialType = repeatType,
            initialDays = repeatDays,
            initialMonthMode = repeatMonthMode,
            initialMonthDays = repeatMonthDays,
            initialSkipWeekends = skipWeekends,
            anchorDateIso = dateIso,
            onApply = { iv, u, ty, d, mm, md, sw ->
                repeatRule = RepeatRule.CUSTOM
                repeatInterval = iv
                repeatUnit = u
                repeatType = ty
                repeatDays = d
                repeatMonthMode = mm
                repeatMonthDays = md
                skipWeekends = sw
                showCustomRepeatDialog = false
            },
            onDismiss = { showCustomRepeatDialog = false }
        )
    }

    if (showRepeatEndsDialog) {
        RepeatEndsDialog(
            initialEndIso = repeatEndIso,
            initialEndCount = repeatEndCount,
            onConfirm = { eIso, eCnt ->
                repeatEndIso = eIso
                repeatEndCount = eCnt
                showRepeatEndsDialog = false
            },
            onDismiss = { showRepeatEndsDialog = false }
        )
    }
}
