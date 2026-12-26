package com.nexohub.takt.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import com.nexohub.takt.data.*
import com.nexohub.takt.ui.theme.TaktPurple
import com.nexohub.takt.ui.theme.TaktPurpleGlow

@Composable
fun SettingsDialog(
    state: TaktState,
    onUpdateSettings: (TaktSettings) -> Unit,
    onUpdateUser: (UserProfile) -> Unit,
    onExportJson: () -> Unit,
    onImportJson: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val s = state.settings
    val ctx = LocalContext.current
    val isAr = s.language == "ar"
    var section by remember { mutableIntStateOf(0) } // 0=Main, 1=TabBar, 2=Display, 3=DateTime, 4=Alerts, 5=Profile
    var showImportDialog by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    var showSignOutConfirm by remember { mutableStateOf(false) }

    ModalBottomSheetCompat(onDismiss = { if (section != 0) section = 0 else onDismiss() }) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { if (section == 0) onDismiss() else section = 0 }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
                }
                Text(
                    when (section) {
                        1 -> if (isAr) "شريط التبويبات" else "Tab Bar"
                        2 -> if (isAr) "العرض" else "Display"
                        3 -> if (isAr) "التاريخ والوقت" else "Date & Time"
                        4 -> if (isAr) "الأصوات والتنبيهات" else "Sounds & Notifications"
                        5 -> if (isAr) "الحساب والإحصائيات" else "Profile & Stats"
                        else -> if (isAr) "الإعدادات" else "Settings"
                    },
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (section) {
                    0 -> {
                        // Profile Card (No XP / Badges)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth().clickable { section = 5 }
                        ) {
                            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier.size(44.dp).clip(CircleShape).background(TaktPurple),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        (state.user.displayName.firstOrNull() ?: 'T').uppercase(),
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        state.user.displayName.ifBlank { if (isAr) "مستخدم Takt" else "Takt User" },
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        state.user.email.ifBlank { if (isAr) "وضع محلي (بدون حساب)" else "Local mode" },
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(Icons.Default.ChevronRight, null)
                            }
                        }

                        // Theme Mode (includes Pure Black AMOLED)
                        Text(if (isAr) "المظهر" else "Theme", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.AMOLED).forEach { m ->
                                FilterChip(
                                    selected = s.themeMode == m,
                                    onClick = { onUpdateSettings(s.copy(themeMode = m)) },
                                    label = { Text(if (m == ThemeMode.AMOLED) "AMOLED" else if (isAr) m.labelAr else m.labelEn, fontSize = 10.sp) }
                                )
                            }
                        }

                        SettingsRow(Icons.Default.ViewCarousel, if (isAr) "شريط التبويبات" else "Tab Bar") { section = 1 }
                        SettingsRow(Icons.Default.TextFields, if (isAr) "العرض والخط" else "Display") { section = 2 }
                        SettingsRow(Icons.Default.Schedule, if (isAr) "التاريخ والوقت (ميلادي فقط)" else "Date & Time") { section = 3 }
                        SettingsRow(Icons.Default.Notifications, if (isAr) "الأصوات والتنبيهات" else "Sounds & Notifications") { section = 4 }

                        // Language
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (isAr) "اللغة" else "Language", modifier = Modifier.weight(1f))
                            FilterChip(selected = s.language == "en", onClick = { onUpdateSettings(s.copy(language = "en")) }, label = { Text("EN") })
                            Spacer(Modifier.width(6.dp))
                            FilterChip(selected = s.language == "ar", onClick = { onUpdateSettings(s.copy(language = "ar")) }, label = { Text("AR") })
                        }

                        HorizontalDivider()
                        // Backup / Restore JSON (shareable to Google Drive)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(onClick = onExportJson, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.UploadFile, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isAr) "نسخ احتياطي" else "Backup JSON", fontSize = 12.sp)
                            }
                            OutlinedButton(onClick = { showImportDialog = true }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.Download, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isAr) "استعادة" else "Restore JSON", fontSize = 12.sp)
                            }
                        }

                        if (state.user.signedIn) {
                            TextButton(
                                onClick = { showSignOutConfirm = true },
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            ) {
                                Text(if (isAr) "تسجيل الخروج" else "Sign Out", color = Color(0xFFEF4444))
                            }
                        }
                    }

                    1 -> {
                        Text(if (isAr) "الحد الأقصى للتبويبات" else "Max number of tabs", fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(4, 5).forEach { mx ->
                                FilterChip(
                                    selected = s.maxTabs == mx,
                                    onClick = { onUpdateSettings(s.copy(maxTabs = mx)) },
                                    label = { Text("$mx") }
                                )
                            }
                        }
                        s.tabOrder.forEachIndexed { idx, tab ->
                            val vis = tab in s.visibleTabs
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = vis,
                                    onCheckedChange = { checked ->
                                        val next = if (checked) (s.visibleTabs + tab).distinct()
                                        else if (s.visibleTabs.size > 1) s.visibleTabs - tab else s.visibleTabs
                                        onUpdateSettings(s.copy(visibleTabs = next))
                                    }
                                )
                                Text(if (isAr) tab.labelAr else tab.labelEn, modifier = Modifier.weight(1f))
                                IconButton(onClick = {
                                    if (idx > 0) {
                                        val ml = s.tabOrder.toMutableList()
                                        val tmp = ml[idx - 1]; ml[idx - 1] = ml[idx]; ml[idx] = tmp
                                        onUpdateSettings(s.copy(tabOrder = ml))
                                    }
                                }) { Icon(Icons.Default.ArrowUpward, null, modifier = Modifier.size(18.dp)) }
                                IconButton(onClick = {
                                    if (idx < s.tabOrder.lastIndex) {
                                        val ml = s.tabOrder.toMutableList()
                                        val tmp = ml[idx + 1]; ml[idx + 1] = ml[idx]; ml[idx] = tmp
                                        onUpdateSettings(s.copy(tabOrder = ml))
                                    }
                                }) { Icon(Icons.Default.ArrowDownward, null, modifier = Modifier.size(18.dp)) }
                            }
                        }
                    }

                    2 -> {
                        Text("${if (isAr) "حجم الخط" else "Font Size"}: ${(s.fontSizeScale * 100).toInt()}%", fontWeight = FontWeight.SemiBold)
                        Slider(
                            value = s.fontSizeScale,
                            onValueChange = { onUpdateSettings(s.copy(fontSizeScale = it)) },
                            valueRange = 0.85f..1.3f,
                            colors = SliderDefaults.colors(thumbColor = TaktPurple, activeTrackColor = TaktPurple)
                        )
                        ToggleRow(if (isAr) "إظهار الأعداد في القائمة الجانبية" else "Sidebar Count", s.showSidebarCount) {
                            onUpdateSettings(s.copy(showSidebarCount = it))
                        }
                        ToggleRow(if (isAr) "إخفاء الملاحظات السريعة" else "Hide Note", s.hideNote) {
                            onUpdateSettings(s.copy(hideNote = it))
                        }
                        ToggleRow(if (isAr) "خط على المهام المكتملة (Strikethrough)" else "Strikethrough Completed Tasks", s.strikethroughCompleted) {
                            onUpdateSettings(s.copy(strikethroughCompleted = it))
                        }
                    }

                    3 -> {
                        Text(if (isAr) "صيغة الوقت" else "Time Format", fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TimeFormatMode.values().forEach { tf ->
                                FilterChip(
                                    selected = s.timeFormat == tf,
                                    onClick = { onUpdateSettings(s.copy(timeFormat = tf)) },
                                    label = { Text(if (isAr) tf.labelAr else tf.labelEn, fontSize = 11.sp) }
                                )
                            }
                        }
                        ToggleRow(if (isAr) "إظهار رقم الأسبوع (W)" else "Show Week Numbers (W)", s.showWeekNumbers) {
                            onUpdateSettings(s.copy(showWeekNumbers = it))
                        }
                        ToggleRow(if (isAr) "وضع العد التنازلي" else "Countdown Mode", s.countdownMode) {
                            onUpdateSettings(s.copy(countdownMode = it))
                        }
                        Text(
                            if (isAr) "التقويم المعتمد: الميلادي فقط." else "Calendar: Gregorian only.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    4 -> {
                        ToggleRow(if (isAr) "الإشعار اليومي (${s.dailyNotificationTime})" else "Daily Notification (${s.dailyNotificationTime})", s.dailyNotificationEnabled) {
                            onUpdateSettings(s.copy(dailyNotificationEnabled = it))
                        }
                        ToggleRow(if (isAr) "تثبيت التذكير في شريط الحالة" else "Reminder Stick on Status Bar", s.reminderStickStatusBar) {
                            onUpdateSettings(s.copy(reminderStickStatusBar = it))
                        }
                        ToggleRow(if (isAr) "تذكير مستمر (كل 5 د)" else "Constant Reminder", s.constantReminderEnabled) {
                            onUpdateSettings(s.copy(constantReminderEnabled = it))
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                        Text(
                            if (isAr) "هل التذكيرات لا تعمل؟" else "Reminders Not Working?",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TaktPurpleGlow,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                        SettingsRow(Icons.Default.BatterySaver, if (isAr) "تجاهل تحسين البطارية" else "Ignore Battery Optimization") {
                            runCatching {
                                ctx.startActivity(
                                    android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }
                        SettingsRow(Icons.Default.SettingsApplications, if (isAr) "إعدادات التطبيق والتشغيل التلقائي" else "App & Autostart Settings") {
                            runCatching {
                                ctx.startActivity(
                                    android.content.Intent(
                                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        android.net.Uri.parse("package:${ctx.packageName}")
                                    ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }
                        SettingsRow(Icons.Default.DoNotDisturbOff, if (isAr) "إيقاف وضع عدم الإزعاج" else "Do Not Disturb Settings") {
                            runCatching {
                                ctx.startActivity(
                                    android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }
                        ToggleRow(if (isAr) "اهتزاز لمسي (Haptics)" else "App Haptics", s.appHaptics) {
                            onUpdateSettings(s.copy(appHaptics = it))
                        }
                        Text(if (isAr) "نغمة التنبيه" else "Sound Tone", fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SoundTone.values().forEach { tone ->
                                FilterChip(
                                    selected = s.soundTone == tone,
                                    onClick = {
                                        onUpdateSettings(s.copy(soundTone = tone))
                                        playSoundTone(tone, gentle = true)
                                    },
                                    label = { Text(if (isAr) tone.labelAr else tone.labelEn, fontSize = 10.sp) }
                                )
                            }
                        }
                    }

                    5 -> {
                        // Clean 3 practical stats (NO badges/level/XP)
                        val doneCount = state.tasks.count { it.completed }
                        val habitDoneWeek = state.habits.sumOf { h ->
                            TaktDates.weekDaysIso(0, s.startDayOfWeek).count { it in h.completedDates }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatCard(if (isAr) "مهام مكتملة" else "Completed", "$doneCount", Modifier.weight(1f))
                            StatCard(if (isAr) "تركيز اليوم" else "Focus Today", "${state.focusMinutesToday}m", Modifier.weight(1f))
                            StatCard(if (isAr) "عادات الأسبوع" else "Habits (Wk)", "$habitDoneWeek", Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        var nameInput by remember { mutableStateOf(state.user.displayName) }
                        var emailInput by remember { mutableStateOf(state.user.email) }
                        OutlinedTextField(value = nameInput, onValueChange = { nameInput = it }, label = { Text(if (isAr) "الاسم" else "Nickname") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = emailInput, onValueChange = { emailInput = it }, label = { Text(if (isAr) "البريد الإلكتروني" else "Email") }, modifier = Modifier.fillMaxWidth())
                        Button(
                            onClick = {
                                onUpdateUser(UserProfile(signedIn = emailInput.isNotBlank(), displayName = nameInput.trim(), email = emailInput.trim()))
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = TaktPurple),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (isAr) "حفظ الحساب" else "Save Profile") }
                    }
                }
            }
        }
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text(if (isAr) "استعادة نسخة JSON" else "Restore JSON Backup") },
            text = {
                OutlinedTextField(
                    value = importText,
                    onValueChange = { importText = it },
                    placeholder = { Text("Paste JSON here...") },
                    modifier = Modifier.fillMaxWidth().height(160.dp)
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (importText.isNotBlank()) onImportJson(importText)
                    showImportDialog = false
                }) { Text(if (isAr) "استعادة" else "Restore") }
            },
            dismissButton = { TextButton(onClick = { showImportDialog = false }) { Text(if (isAr) "إلغاء" else "Cancel") } }
        )
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            title = { Text(if (isAr) "تسجيل الخروج" else "Sign Out") },
            text = { Text(if (isAr) "هل أنت متأكد من تسجيل الخروج؟" else "Are you sure you want to sign out?") },
            confirmButton = {
                Button(onClick = {
                    onUpdateUser(UserProfile())
                    showSignOutConfirm = false
                }) { Text(if (isAr) "تأكيد" else "Confirm") }
            },
            dismissButton = { TextButton(onClick = { showSignOutConfirm = false }) { Text(if (isAr) "إلغاء" else "Cancel") } }
        )
    }
}

@Composable
private fun ModalBottomSheetCompat(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        content()
    }
}

@Composable
private fun SettingsRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth().clickable { onClick() }
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = TaktPurpleGlow)
            Spacer(Modifier.width(12.dp))
            Text(label, modifier = Modifier.weight(1f), fontSize = 15.sp)
            Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f), fontSize = 14.sp)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, modifier = modifier) {
        Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TaktPurpleGlow)
            Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun highlightSearchText(text: String, query: String): androidx.compose.ui.text.AnnotatedString {
    if (query.isBlank()) return buildAnnotatedString { append(text) }
    val lowerText = text.lowercase()
    val lowerQ = query.lowercase()
    return buildAnnotatedString {
        append(text)
        var start = 0
        while (start < lowerText.length) {
            val idx = lowerText.indexOf(lowerQ, start)
            if (idx < 0) break
            addStyle(
                SpanStyle(
                    color = TaktPurpleGlow,
                    fontWeight = FontWeight.Bold,
                    background = TaktPurple.copy(alpha = 0.24f)
                ),
                idx,
                idx + lowerQ.length
            )
            start = idx + lowerQ.length
        }
    }
}

@Composable
fun GlobalSearchDialog(
    state: TaktState,
    onPickTask: (TaskItem) -> Unit,
    onPickList: (String) -> Unit,
    onPickTag: (String) -> Unit,
    onSaveAsFilter: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val isAr = state.settings.language == "ar"
    var query by remember { mutableStateOf("") }
    val q = query.trim()

    val matchedTasks = remember(state.tasks, q) {
        if (q.isBlank()) emptyList()
        else state.tasks.filter {
            it.title.contains(q, ignoreCase = true) || it.description.contains(q, ignoreCase = true)
        }
    }
    val matchedLists = remember(state.lists, q) {
        if (q.isBlank()) emptyList()
        else state.lists.filter { it.contains(q, ignoreCase = true) }
    }
    val matchedTags = remember(state.tags, q) {
        if (q.isBlank()) emptyList()
        else state.tags.filter { it.contains(q, ignoreCase = true) }
    }
    val totalCount = matchedTasks.size + matchedLists.size + matchedTags.size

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
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text(if (isAr) "ابحث في المهام، القوائم، الوسوم..." else "Search tasks, tags, lists...") },
                        leadingIcon = { Icon(Icons.Default.Search, null, tint = TaktPurpleGlow) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Default.Close, null, modifier = Modifier.size(18.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onDismiss) {
                        Text(if (isAr) "إلغاء" else "Cancel", color = TaktPurpleGlow)
                    }
                }

                Spacer(Modifier.height(10.dp))

                if (q.isBlank()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f), modifier = Modifier.size(48.dp))
                            Spacer(Modifier.height(10.dp))
                            Text(
                                if (isAr) "عمّ تبحث؟" else "What do you want to search?",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 16.sp
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                if (isAr) "اكتب كلمة للبحث في المهام والقوائم والوسوم" else "Type a keyword to search tasks, lists, and tags",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (isAr) "$totalCount نتيجة" else "$totalCount search results",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        if (onSaveAsFilter != null && q.isNotBlank()) {
                            TextButton(onClick = { onSaveAsFilter(q); onDismiss() }) {
                                Text(if (isAr) "حفظ كفلتر" else "Save as filter", color = TaktPurple, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (matchedTasks.isNotEmpty()) {
                            item {
                                Text(if (isAr) "المهام" else "Tasks", fontSize = 12.sp, color = TaktPurpleGlow, fontWeight = FontWeight.Bold)
                            }
                            items(matchedTasks, key = { it.id }) { t ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.fillMaxWidth().clickable { onPickTask(t); onDismiss() }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = highlightSearchText(t.title, q),
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (t.description.isNotBlank()) {
                                                Text(
                                                    text = highlightSearchText(t.description, q),
                                                    fontSize = 12.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Text(t.listName, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                        if (matchedLists.isNotEmpty()) {
                            item {
                                Text(if (isAr) "القوائم" else "Lists", fontSize = 12.sp, color = TaktPurpleGlow, fontWeight = FontWeight.Bold)
                            }
                            items(matchedLists) { ln ->
                                val meta = state.listMetas.find { it.name == ln }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.fillMaxWidth().clickable { onPickList(ln); onDismiss() }
                                ) {
                                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(meta?.icon ?: "📋", fontSize = 16.sp)
                                        Spacer(Modifier.width(10.dp))
                                        Text(highlightSearchText(ln, q), fontSize = 14.sp)
                                    }
                                }
                            }
                        }
                        if (matchedTags.isNotEmpty()) {
                            item {
                                Text(if (isAr) "الوسوم" else "Tags", fontSize = 12.sp, color = TaktPurpleGlow, fontWeight = FontWeight.Bold)
                            }
                            items(matchedTags) { tg ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.fillMaxWidth().clickable { onPickTag(tg); onDismiss() }
                                ) {
                                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("#", color = TaktPurpleGlow, fontWeight = FontWeight.Bold)
                                        Spacer(Modifier.width(8.dp))
                                        Text(highlightSearchText(tg, q), fontSize = 14.sp)
                                    }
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
fun MoveToListDialog(
    lists: List<String>,
    isAr: Boolean,
    onAddList: (String) -> Unit,
    onSelectList: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    var newList by remember { mutableStateOf("") }
    val filtered = lists.filter { it.contains(search, ignoreCase = true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isAr) "نقل إلى قائمة" else "Move to List") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text(if (isAr) "بحث..." else "Search lists...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                filtered.forEach { ln ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onSelectList(ln) }.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.List, null, tint = TaktPurpleGlow, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(ln)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newList,
                        onValueChange = { newList = it },
                        placeholder = { Text(if (isAr) "+ قائمة جديدة" else "+ Add List") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        if (newList.isNotBlank()) {
                            onAddList(newList.trim())
                            onSelectList(newList.trim())
                        }
                    }) { Icon(Icons.Default.AddCircle, null, tint = TaktPurple) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(if (isAr) "إغلاق" else "Close") } }
    )
}
