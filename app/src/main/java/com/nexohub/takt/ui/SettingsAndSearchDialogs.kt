package com.nexohub.takt.ui

import androidx.activity.compose.BackHandler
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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.provider.OpenableColumns
import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import com.nexohub.takt.data.*
import com.nexohub.takt.ui.theme.TaktPurple
import com.nexohub.takt.data.AppUpdater
import com.nexohub.takt.ui.theme.TaktPurpleGlow

@Composable
fun SettingsDialog(
    state: TaktState,
    cloudSession: SupabaseSession = SupabaseSession(),
    cloudBusy: Boolean = false,
    cloudStatusMsg: String = "",
    cloudStatusIsError: Boolean = false,
    onUpdateSettings: (TaktSettings) -> Unit,
    onUpdateUser: (UserProfile) -> Unit,
    onExportJson: () -> Unit,
    onImportJson: (String) -> String?,
    onGoogleSignIn: () -> Unit = {},
    onGoogleSignOut: () -> Unit = {},
    onToggleAutoSync: (Boolean) -> Unit = {},
    onCloudBackupNow: () -> Unit = {},
    onCloudRestoreMerge: () -> Unit = {},
    onCheckForUpdate: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val s = state.settings
    val ctx = LocalContext.current
    val isAr = s.language == "ar"
    var section by remember { mutableIntStateOf(0) } // 0=Main, 1=TabBar, 2=Display, 3=DateTime, 4=Alerts, 5=Profile
    var showImportDialog by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    var importStatus by remember { mutableStateOf("") }
    var importIsError by remember { mutableStateOf(false) }
    var lastImportedFile by remember { mutableStateOf("") }
    var showPasteFallback by remember { mutableStateOf(false) }

    val ringtonePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri: Uri? = result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            if (uri != null) {
                val title = runCatching {
                    RingtoneManager.getRingtone(ctx, uri)?.getTitle(ctx)
                }.getOrNull() ?: "System Sound"
                onUpdateSettings(s.copy(customRingtoneUri = uri.toString(), customRingtoneName = title))
                runCatching { RingtoneManager.getRingtone(ctx, uri)?.play() }
            } else {
                onUpdateSettings(s.copy(customRingtoneUri = "", customRingtoneName = ""))
            }
        }
    }

    val jsonFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                var displayName = "backup.json"
                ctx.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0 && cursor.moveToFirst()) {
                        displayName = cursor.getString(nameIdx) ?: displayName
                    }
                }
                val content = ctx.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    ?: throw IllegalStateException("Empty file")
                if (content.isBlank() || !content.trimStart().startsWith("{")) {
                    throw IllegalArgumentException("Invalid JSON format")
                }
                lastImportedFile = displayName
                val summary = onImportJson(content)
                if (summary != null) {
                    importIsError = false
                    importStatus = "$summary ($displayName)"
                } else {
                    importIsError = true
                    importStatus = if (isAr) "فشل دمج الملف: JSON غير صالح" else "Merge failed: invalid JSON"
                }
            }.onFailure { err ->
                importIsError = true
                importStatus = if (isAr) "فشل قراءة الملف: ${err.message ?: "ملف غير صالح"}" else "Import failed: ${err.message ?: "Invalid JSON file"}"
            }
        }
    }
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
                        6 -> if (isAr) "استيراد البيانات" else "Import"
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
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .clickable { section = 6; importStatus = "" }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.UploadFile, null, tint = TaktPurple, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(if (isAr) "استيراد (Import)" else "Import", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(if (isAr) "اختر ملف JSON مباشرةً من الهاتف" else "Pick a .json file from your phone", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        // Backup / Restore JSON (shareable to Google Drive)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(onClick = onExportJson, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.UploadFile, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isAr) "نسخ احتياطي" else "Backup JSON", fontSize = 12.sp)
                            }
                            OutlinedButton(onClick = { section = 6; importStatus = "" }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.Download, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isAr) "استعادة" else "Restore JSON", fontSize = 12.sp)
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .clickable { onCheckForUpdate() }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.SystemUpdate, null, tint = TaktPurple, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(if (isAr) "التحقق من التحديثات" else "Check for Updates", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(
                                    (if (isAr) "الإصدار الحالي: " else "Current version: ") + "v${AppUpdater.currentVersionName(ctx)}",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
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

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, if (isAr) "اختر نغمة الهاتف" else "Choose Notification Sound")
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                                        if (s.customRingtoneUri.isNotBlank()) {
                                            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(s.customRingtoneUri))
                                        }
                                    }
                                    runCatching { ringtonePicker.launch(intent) }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.MusicNote, null, tint = TaktPurple, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        if (isAr) "نغمة افتراضية من الهاتف" else "Phone Default Sound",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        s.customRingtoneName.ifBlank { if (isAr) "النغمة الافتراضية للنظام" else "System Default" },
                                        fontSize = 12.sp,
                                        color = TaktPurpleGlow
                                    )
                                }
                                Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        val permCtx = androidx.compose.ui.platform.LocalContext.current
                        val canOverlay = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.M ||
                            android.provider.Settings.canDrawOverlays(permCtx)
                        val canExact = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S ||
                            (permCtx.getSystemService(android.content.Context.ALARM_SERVICE) as android.app.AlarmManager).canScheduleExactAlarms()
                        Text(
                            if (isAr) "صلاحيات التذكير والاختبار" else "Reminder Permissions & Test",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = TaktPurpleGlow
                        )
                        Spacer(Modifier.height(4.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth().clickable {
                                runCatching {
                                    permCtx.startActivity(
                                        android.content.Intent(
                                            android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            Uri.parse("package:${permCtx.packageName}")
                                        ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }
                        ) {
                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(if (isAr) "الظهور فوق التطبيقات (Appear on top)" else "Appear on top", fontWeight = FontWeight.SemiBold)
                                    Text(
                                        if (canOverlay) (if (isAr) "مفعّلة" else "Allowed") else (if (isAr) "غير مفعّلة — اضغط للتفعيل" else "Off — tap to enable"),
                                        fontSize = 12.sp,
                                        color = if (canOverlay) Color(0xFF10B981) else Color(0xFFEF4444)
                                    )
                                }
                                Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                            Spacer(Modifier.height(6.dp))
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth().clickable {
                                    runCatching {
                                        permCtx.startActivity(
                                            android.content.Intent(
                                                android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                                Uri.parse("package:${permCtx.packageName}")
                                            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                }
                            ) {
                                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(if (isAr) "المنبّهات الدقيقة (Alarms & Reminders)" else "Alarms & Reminders", fontWeight = FontWeight.SemiBold)
                                        Text(
                                            if (canExact) (if (isAr) "مفعّلة" else "Allowed") else (if (isAr) "غير مفعّلة — اضغط للتفعيل" else "Off — tap to enable"),
                                            fontSize = 12.sp,
                                            color = if (canExact) Color(0xFF10B981) else Color(0xFFEF4444)
                                        )
                                    }
                                    Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth().clickable {
                                runCatching {
                                    permCtx.startActivity(
                                        android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                            putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, permCtx.packageName)
                                            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                    )
                                }
                            }
                        ) {
                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(if (isAr) "فئات الإشعارات (Notification categories)" else "Notification Categories", fontWeight = FontWeight.SemiBold)
                                    Text(if (isAr) "فتح إعدادات قنوات Pomo و Task" else "Open Pomo & Task channel settings", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                com.nexohub.takt.widget.TaskReminderScheduler.ensureAllChannels(permCtx)
                                com.nexohub.takt.widget.TaskReminderScheduler.scheduleAt(
                                    permCtx,
                                    "takt_test_reminder_5s",
                                    if (isAr) "تجربة تذكير Takt" else "Takt Test Reminder",
                                    System.currentTimeMillis() + 5_000L
                                )
                                android.widget.Toast.makeText(
                                    permCtx,
                                    if (isAr) "سيظهر الإشعار خلال 5 ثوانٍ" else "Test reminder scheduled in 5s",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = TaktPurple),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (isAr) "اختبار الإشعار والبطاقة (بعد 5 ثوانٍ)" else "Test Reminder & Popup (5s)", color = Color.White)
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
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.CloudSync, null, tint = TaktPurple)
                                    Text(
                                        if (isAr) "النسخ السحابي (Supabase)" else "Nexo Hub Cloud (Supabase)",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp
                                    )
                                }
                                if (!cloudSession.isSignedIn) {
                                    Text(
                                        if (isAr) "سجّل الدخول بحساب Google لمزامنة مهامك وعاداتك تلقائياً واستعادتها على أي جهاز."
                                        else "Sign in with Google to auto-sync and restore your tasks & habits across devices.",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Button(
                                        onClick = onGoogleSignIn,
                                        colors = ButtonDefaults.buttonColors(containerColor = TaktPurple),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth().height(46.dp)
                                    ) {
                                        Icon(Icons.Default.AccountCircle, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(if (isAr) "تسجيل الدخول بـ Google" else "Sign in with Google", color = Color.White)
                                    }
                                } else {
                                    Text(
                                        cloudSession.email,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TaktPurpleGlow
                                    )
                                    val lastSyncLabel = if (cloudSession.lastSyncAtMs > 0L) {
                                        java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
                                            .format(java.util.Date(cloudSession.lastSyncAtMs))
                                    } else {
                                        if (isAr) "لم تتم المزامنة بعد" else "Not synced yet"
                                    }
                                    Text(
                                        (if (isAr) "آخر مزامنة: " else "Last sync: ") + lastSyncLabel,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            if (isAr) "مزامنة تلقائية عند الحفظ" else "Auto-sync on changes",
                                            fontSize = 13.sp,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Switch(
                                            checked = cloudSession.autoSync,
                                            onCheckedChange = onToggleAutoSync
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = onCloudBackupNow,
                                            enabled = !cloudBusy,
                                            colors = ButtonDefaults.buttonColors(containerColor = TaktPurple),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(if (isAr) "رفع الآن" else "Backup Now", fontSize = 12.sp, color = Color.White)
                                        }
                                        OutlinedButton(
                                            onClick = onCloudRestoreMerge,
                                            enabled = !cloudBusy,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(if (isAr) "استعادة ودمج" else "Restore Merge", fontSize = 12.sp)
                                        }
                                    }
                                    TextButton(
                                        onClick = { showSignOutConfirm = true },
                                        enabled = !cloudBusy,
                                        modifier = Modifier.align(Alignment.End)
                                    ) {
                                        Text(if (isAr) "تسجيل الخروج" else "Sign Out", color = Color(0xFFEF4444), fontSize = 12.sp)
                                    }
                                }
                                if (cloudBusy) {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = TaktPurple)
                                }
                                if (cloudStatusMsg.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (cloudStatusIsError) Color(0xFFEF4444).copy(alpha = 0.16f) else Color(0xFF10B981).copy(alpha = 0.16f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = cloudStatusMsg,
                                            color = if (cloudStatusIsError) Color(0xFFEF4444) else Color(0xFF10B981),
                                            fontSize = 12.sp,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }
                            }
                        }
                        if (!cloudSession.isSignedIn) {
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

                    6 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Default.UploadFile, null, tint = TaktPurple, modifier = Modifier.size(42.dp))
                                Text(
                                    if (isAr) "استيراد ودمج نسخة JSON" else "Import & Merge JSON Backup",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    if (isAr) "سيتم دمج كل ما في ملف النسخة الاحتياطية مع بياناتك الحالية بدون حذف أو استبدال أي شيء."
                                    else "All items from the backup file will be merged into your existing data without overwriting anything.",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = { jsonFilePicker.launch(arrayOf("application/json", "text/plain", "*/*")) },
                                    colors = ButtonDefaults.buttonColors(containerColor = TaktPurple),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Icon(Icons.Default.UploadFile, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (isAr) "اختيار ملف JSON" else "Choose JSON File")
                                }
                                if (importStatus.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (importIsError) Color(0xFFEF4444).copy(alpha = 0.16f) else Color(0xFF10B981).copy(alpha = 0.16f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = importStatus,
                                            color = if (importIsError) Color(0xFFEF4444) else Color(0xFF10B981),
                                            fontSize = 13.sp,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Optional collapsed paste fallback
                        TextButton(
                            onClick = { showPasteFallback = !showPasteFallback },
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Text(
                                if (isAr) (if (showPasteFallback) "إخفاء خيار اللصق ▴" else "أو لصق نص JSON صغير ▾")
                                else (if (showPasteFallback) "Hide paste option ▴" else "Or paste a small JSON snippet ▾"),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (showPasteFallback) {
                            OutlinedTextField(
                                value = importText,
                                onValueChange = { importText = it },
                                placeholder = { Text("Paste JSON here...") },
                                modifier = Modifier.fillMaxWidth().height(150.dp)
                            )
                            Button(
                                onClick = {
                                    val raw = importText.trim()
                                    if (raw.startsWith("{")) {
                                        val summary = onImportJson(raw)
                                        if (summary != null) {
                                            importIsError = false
                                            importStatus = summary
                                        } else {
                                            importIsError = true
                                            importStatus = if (isAr) "النص غير صالح كـ JSON" else "Invalid JSON text"
                                        }
                                        importText = ""
                                    } else {
                                        importIsError = true
                                        importStatus = if (isAr) "النص غير صالح كـ JSON" else "Invalid JSON text"
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = TaktPurple),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(if (isAr) "استيراد النص" else "Import Pasted JSON") }
                        }
                    }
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
            text = {
                Text(
                    if (isAr) {
                        "سيتم رفع آخر نسخة من بياناتك إلى السحابة قبل تسجيل الخروج، ثم مسح البيانات المحلية من هذا الجهاز لحين تسجيل الدخول مجدداً."
                    } else {
                        "Your latest data will be backed up to the cloud before signing out, then cleared locally until you sign back in."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutConfirm = false
                        if (cloudSession.isSignedIn) onGoogleSignOut() else onUpdateUser(UserProfile())
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) { Text(if (isAr) "تأكيد" else "Sign Out", color = Color.White) }
            },
            dismissButton = { TextButton(onClick = { showSignOutConfirm = false }) { Text(if (isAr) "إلغاء" else "Cancel") } }
        )
    }
}

@Composable
private fun ModalBottomSheetCompat(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    BackHandler(enabled = true) { onDismiss() }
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
