package com.nexohub.takt.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.activity.compose.BackHandler
import androidx.core.content.ContextCompat
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.os.Build
import android.content.pm.PackageManager
import android.Manifest
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.sp
import com.nexohub.takt.widget.TaskReminderScheduler
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import android.content.Intent
import android.widget.Toast
import java.util.Calendar
import com.nexohub.takt.R
import com.nexohub.takt.data.*
import com.nexohub.takt.ui.theme.TaktPurple
import com.nexohub.takt.ui.theme.TaktPurpleGlow
import com.nexohub.takt.ui.theme.TaktTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TaktApp(
    repo: TaktRepository,
    supabase: SupabaseAuthAndSync? = null,
    authVersion: Int = 0,
    openQuickAddInitially: Boolean = false,
    requestedTab: AppTab? = null,
    onConsumeQuickAdd: () -> Unit = {},
    onConsumeRequestedTab: () -> Unit = {},
    onStateSaved: () -> Unit = {}
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    var state by remember { mutableStateOf(repo.loadState()) }
    val latestState by rememberUpdatedState(state)
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    var cloudSession by remember { mutableStateOf(supabase?.loadSession() ?: SupabaseSession()) }
    var syncRevision by remember { mutableIntStateOf(0) }
    var cloudBusy by remember { mutableStateOf(false) }
    var cloudStatusMsg by remember { mutableStateOf("") }
    var cloudStatusIsError by remember { mutableStateOf(false) }
    var inboxSyncRunning by remember { mutableStateOf(false) }

    suspend fun syncInboxFromSupabase(notifyOnSuccess: Boolean = false): Int {
        if (supabase == null || inboxSyncRunning) return 0
        val freshSession = supabase.loadSession()
        if (!freshSession.isSignedIn) return 0
        if (cloudSession != freshSession) {
            cloudSession = freshSession
        }
        inboxSyncRunning = true
        return try {
            when (val res = supabase.fetchPendingInboxTasks()) {
                is CloudResult.Ok -> {
                    val items = res.value
                    if (items.isEmpty()) return 0

                    val current = repo.loadState()
                    val existingIds = current.tasks.map { it.id }.toMutableSet()
                    val newTasks = mutableListOf<TaskItem>()
                    val ackIds = mutableListOf<String>()

                    for (item in items) {
                        val prefix = item.sourceApp.lowercase(java.util.Locale.US)
                            .replace(Regex("[^a-z0-9]+"), "")
                            .ifBlank { "ember" }
                        val taskId = "${prefix}_${item.id}"
                        if (taskId in existingIds) {
                            // Already imported locally earlier; safe to mark imported in Supabase
                            ackIds.add(item.id)
                            continue
                        }
                        val parsedQuadrant = runCatching { Quadrant.valueOf(item.quadrant) }
                            .getOrDefault(Quadrant.DO_FIRST)
                        val parsedPriority = runCatching { TaskPriority.valueOf(item.priority) }
                            .getOrDefault(TaskPriority.NONE)
                        val cleanTags = item.tags.map { it.trim().removePrefix("#") }
                            .filter { it.isNotBlank() }
                            .distinct()
                        newTasks.add(
                            TaskItem(
                                id = taskId,
                                title = item.title.trim(),
                                listName = "Inbox",
                                priority = parsedPriority,
                                quadrant = parsedQuadrant,
                                dueDateIso = "",
                                isAllDay = true,
                                tags = cleanTags
                            )
                        )
                        existingIds.add(taskId)
                        ackIds.add(item.id)
                    }

                    // 1) Save merged tasks locally BEFORE acknowledging in Supabase
                    if (newTasks.isNotEmpty()) {
                        val mergedTags = (current.tags + newTasks.flatMap { it.tags }).distinct()
                        val updated = current.copy(
                            tasks = newTasks + current.tasks,
                            tags = mergedTags
                        )
                        state = updated
                        repo.saveState(updated)
                        TaskReminderScheduler.rescheduleAll(ctx)
                        onStateSaved()
                        if (freshSession.autoSync) {
                            syncRevision++
                        }
                        if (notifyOnSuccess) {
                            val msg = if (updated.settings.language == "ar") {
                                "تم استيراد ${newTasks.size} مهمة جديدة من Ember"
                            } else {
                                "Imported ${newTasks.size} new task(s) from Ember"
                            }
                            cloudStatusIsError = false
                            cloudStatusMsg = msg
                            android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }

                    // 2) Mark each locally-persisted task as imported in takt_inbox
                    for (inboxId in ackIds) {
                        supabase.markInboxTaskImported(inboxId)
                    }
                    newTasks.size
                }
                is CloudResult.Err -> {
                    cloudStatusIsError = true
                    cloudStatusMsg = res.message
                    if (notifyOnSuccess) {
                        android.widget.Toast.makeText(
                            ctx,
                            "Ember sync error: ${res.message}",
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    }
                    0
                }
            }
        } finally {
            // Also check if takt_backups has a newer remote update (e.g. Ember writing directly to takt_backups)
            runCatching {
                val remoteCheck = supabase.fetchBackupUpdatedAt()
                if (remoteCheck is CloudResult.Ok) {
                    val remoteUpdatedAt = remoteCheck.value
                    val lastSeen = supabase.getLastRemoteUpdatedAt()
                    if (!remoteUpdatedAt.isNullOrBlank() && remoteUpdatedAt != lastSeen) {
                        when (val dl = supabase.downloadBackup()) {
                            is CloudResult.Ok -> {
                                val pair = dl.value
                                if (pair != null) {
                                    val latestLocal = repo.loadState()
                                    val mergedRes = repo.importJsonMerged(latestLocal, pair.first)
                                    if (mergedRes != null) {
                                        val changed = mergedRes.addedTasks > 0 || mergedRes.addedHabits > 0
                                        state = mergedRes.state
                                        repo.saveState(mergedRes.state)
                                        if (changed) {
                                            TaskReminderScheduler.rescheduleAll(ctx)
                                            onStateSaved()
                                            cloudSession = supabase.loadSession()
                                            if (notifyOnSuccess) {
                                                val msg = if (mergedRes.state.settings.language == "ar") {
                                                    "تم استيراد ${mergedRes.addedTasks} مهمة جديدة من السحابة"
                                                } else {
                                                    "Synced +${mergedRes.addedTasks} task(s) from cloud"
                                                }
                                                cloudStatusIsError = false
                                                cloudStatusMsg = msg
                                                android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                }
                            }
                            is CloudResult.Err -> {
                                cloudStatusIsError = true
                                cloudStatusMsg = dl.message
                            }
                        }
                    }
                }
            }
            inboxSyncRunning = false
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                state = repo.loadState()
                if (supabase != null && supabase.loadSession().isSignedIn) {
                    scope.launch {
                        syncInboxFromSupabase(notifyOnSuccess = true)
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(authVersion) {
        if (supabase != null) {
            val fresh = supabase.loadSession()
            cloudSession = fresh
            if (fresh.isSignedIn) {
                val updatedUser = UserProfile(
                    signedIn = true,
                    displayName = fresh.displayName,
                    email = fresh.email
                )
                if (state.user != updatedUser) {
                    state = state.copy(user = updatedUser)
                    repo.saveState(state)
                }
                if (authVersion > 0) {
                    cloudBusy = true
                    cloudStatusMsg = ""
                    when (val res = supabase.downloadBackup()) {
                        is CloudResult.Ok -> {
                            val pair = res.value
                            if (pair != null) {
                                val mergedRes = repo.importJsonMerged(state, pair.first)
                                if (mergedRes != null) {
                                    state = mergedRes.state.copy(user = updatedUser)
                                    repo.saveState(state)
                                    TaskReminderScheduler.rescheduleAll(ctx)
                                    onStateSaved()
                                    cloudSession = supabase.loadSession()
                                    cloudStatusIsError = false
                                    cloudStatusMsg = if (state.settings.language == "ar") {
                                        "تمت استعادة بيانات حسابك (+${mergedRes.addedTasks} مهمة)"
                                    } else {
                                        "Account data restored (+${mergedRes.addedTasks} tasks)"
                                    }
                                }
                            }
                        }
                        is CloudResult.Err -> {
                            cloudStatusIsError = true
                            cloudStatusMsg = res.message
                        }
                    }
                    syncInboxFromSupabase(notifyOnSuccess = true)
                    cloudBusy = false
                }
            }
        }
    }

    LaunchedEffect(syncRevision, cloudSession.isSignedIn, cloudSession.autoSync) {
        if (supabase != null && syncRevision > 0 && cloudSession.isSignedIn && cloudSession.autoSync) {
            kotlinx.coroutines.delay(3500L)
            val payload = repo.exportJson(state)
            when (val res = supabase.uploadBackup(payload)) {
                is CloudResult.Ok -> {
                    cloudSession = supabase.loadSession()
                    cloudStatusIsError = false
                    cloudStatusMsg = if (state.settings.language == "ar") "تمت المزامنة تلقائياً" else "Auto-synced"
                }
                is CloudResult.Err -> {
                    cloudStatusIsError = true
                    cloudStatusMsg = res.message
                }
            }
        }
    }
    var currentTab by remember { mutableStateOf(AppTab.TASKS) }
    LaunchedEffect(currentTab) {
        if (currentTab == AppTab.TASKS || currentTab == AppTab.MATRIX) {
            syncInboxFromSupabase(notifyOnSuccess = true)
        }
    }
    var showMoreSheet by remember { mutableStateOf(false) }
    var reminderPopupTask by remember { mutableStateOf<TaskItem?>(null) }
    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(Unit) {
        TaskReminderScheduler.ensureAllChannels(ctx)
        TaskReminderScheduler.rescheduleAll(ctx)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        val act = ctx as? android.app.Activity
        val remId = act?.intent?.getStringExtra("open_reminder_task_id")
        if (!remId.isNullOrBlank()) {
            state.tasks.find { it.id == remId }?.let { reminderPopupTask = it }
            act.intent?.removeExtra("open_reminder_task_id")
        }
    }
    var showSettings by remember { mutableStateOf(false) }
    var availableUpdate by remember { mutableStateOf<RemoteAppUpdate?>(null) }
    var updateCheckBusy by remember { mutableStateOf(false) }

    fun triggerUpdateCheck(manual: Boolean) {
        if (updateCheckBusy) return
        updateCheckBusy = true
        scope.launch {
            val res = AppUpdater.checkForUpdate(ctx)
            updateCheckBusy = false
            res.onSuccess { upd ->
                if (upd != null) {
                    availableUpdate = upd
                } else if (manual) {
                    android.widget.Toast.makeText(
                        ctx,
                        if (state.settings.language == "ar") "أنت على آخر إصدار (${AppUpdater.currentVersionName(ctx)})" else "You're up to date (v${AppUpdater.currentVersionName(ctx)})",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }.onFailure { err ->
                if (manual) {
                    android.widget.Toast.makeText(
                        ctx,
                        (if (state.settings.language == "ar") "تعذر التحقق من التحديثات: " else "Update check failed: ") + (err.message ?: ""),
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        triggerUpdateCheck(manual = false)
    }
    var showSearch by remember { mutableStateOf(false) }

    // Active Drawer Filter state
    var activeSmartList by remember { mutableStateOf<SmartListType?>(SmartListType.TODAY) }
    var activeListFilter by remember { mutableStateOf<String?>(null) }
    var activeTagFilter by remember { mutableStateOf<String?>(null) }
    var activeCustomFilter by remember { mutableStateOf<FilterMeta?>(null) }

    // Tasks UI toggles
    var showDetails by remember { mutableStateOf(false) }
    var showCompleted by remember { mutableStateOf(false) }
    var showTasksMenu by remember { mutableStateOf(false) }
    var showViewDialog by remember { mutableStateOf(false) }
    var groupByPriority by remember { mutableStateOf(true) }
    var collapsedSections by remember { mutableStateOf(setOf<String>()) }
    var todayChip by remember { mutableStateOf("") } // All, Overdue, Today, Habit
    var quickListName by remember { mutableStateOf("Inbox") }
    var showQuickListMenu by remember { mutableStateOf(false) }
    var showQuickTagMenu by remember { mutableStateOf(false) }
    var showQuickPriorityMenu by remember { mutableStateOf(false) }
    var showQuickMoreMenu by remember { mutableStateOf(false) }
    var showQuickDateSheet by remember { mutableStateOf(false) }
    var quickDraftExtra by remember { mutableStateOf(TaskItem(title = "")) }
    var showMultiDateDialog by remember { mutableStateOf(false) }
    var showMultiSectionDialog by remember { mutableStateOf(false) }
    var showMultiMoreMenu by remember { mutableStateOf(false) }
    var showMultiPriorityDialog by remember { mutableStateOf(false) }
    var showMultiTagsDialog by remember { mutableStateOf(false) }
    var showMultiLinkParentDialog by remember { mutableStateOf(false) }
    var showBulkMoveSheet by remember { mutableStateOf(false) }
    var showBulkPickDateSheet by remember { mutableStateOf(false) }
    var undoDeletedTasks by remember { mutableStateOf<List<TaskItem>>(emptyList()) }
    val quickFocusRequester = remember { FocusRequester() }
    var sortByPriority by remember { mutableStateOf(false) }

    // Quick-Add floating bar above keyboard
    var showQuickAddBar by remember { mutableStateOf(false) }
    var quickTitle by remember { mutableStateOf("") }
    var quickDesc by remember { mutableStateOf("") }
    var quickDateIso by remember { mutableStateOf(TaktDates.todayIso()) }
    var quickPriority by remember { mutableStateOf(TaskPriority.NONE) }
    var quickTag by remember { mutableStateOf("") }

    // Editor & Multi-select & Undo
    var editorTask by remember { mutableStateOf<Pair<TaskItem, Boolean>?>(null) }
    var moveTargetTask by remember { mutableStateOf<TaskItem?>(null) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var undoTaskState by remember { mutableStateOf<TaskItem?>(null) }
    var undoHabitState by remember { mutableStateOf<HabitItem?>(null) }
    var focusLinkedTask by remember { mutableStateOf<TaskItem?>(null) }

    // Add List / Folder / Filter dialogs
    var showAddListDialog by remember { mutableStateOf(false) }
    var editingListName by remember { mutableStateOf<String?>(null) }
    var showAddFilterDialog by remember { mutableStateOf(false) }
    var showAddTagDialog by remember { mutableStateOf(false) }
    var editingTagName by remember { mutableStateOf<String?>(null) }
    var showAddFolderDialog by remember { mutableStateOf(false) }
    var editingFolderName by remember { mutableStateOf<String?>(null) }
    var showDrawerAddMenu by remember { mutableStateOf(false) }
    var draggingListName by remember { mutableStateOf<String?>(null) }
    var dragAccumY by remember { mutableStateOf(0f) }

    fun persist(next: TaktState) {
        val prevTasks = state.tasks
        val prevHabits = state.habits
        state = next
        repo.saveState(next)
        if (next.tasks !== prevTasks) {
            TaskReminderScheduler.syncTasks(ctx, prevTasks, next.tasks)
        }
        if (next.habits !== prevHabits) {
            TaskReminderScheduler.syncHabits(ctx, prevHabits, next.habits)
        }
        syncRevision++
        onStateSaved()
    }

    LaunchedEffect(openQuickAddInitially) {
        if (openQuickAddInitially) {
            currentTab = AppTab.TASKS
            showQuickAddBar = true
            onConsumeQuickAdd()
        }
    }
    LaunchedEffect(requestedTab) {
        if (requestedTab != null) {
            currentTab = requestedTab
            onConsumeRequestedTab()
        }
    }

    val isAr = state.settings.language == "ar"
    val todayIso = TaktDates.todayIso()
    val tomorrowIso = TaktDates.offsetFromTodayIso(1)
    val activeDayIso = if (activeSmartList == SmartListType.TOMORROW) tomorrowIso else todayIso
    val next7Set = (0..6).map { TaktDates.offsetFromTodayIso(it) }.toSet()
    val overdueCount = state.tasks.count { TaktDates.isTaskOverdue(it, todayIso) }

    // Compute visible tabs respecting maxTabs (4 or 5) & overflow into ... More
    val orderedVisible = state.settings.tabOrder.filter { it in state.settings.visibleTabs }
    val shownTabs = orderedVisible.take(state.settings.maxTabs)
    val overflowTabs = orderedVisible.drop(state.settings.maxTabs)

    // Filter tasks for Tasks tab
    val filteredTasks = remember(state.tasks, activeSmartList, activeListFilter, activeTagFilter, activeCustomFilter, showCompleted, sortByPriority, todayIso) {
        val base = when {
            activeCustomFilter != null -> {
                val fl = activeCustomFilter ?: return@remember emptyList()
                state.tasks.filter { t ->
                    (fl.listName.isBlank() || t.listName == fl.listName) &&
                        (fl.tagName.isBlank() || fl.tagName in t.tags) &&
                        (fl.priority == null || t.priority == fl.priority) &&
                        (fl.keyword.isBlank() || t.title.contains(fl.keyword, ignoreCase = true))
                }
            }
            activeListFilter != null -> state.tasks.filter { it.listName == activeListFilter && !it.wontDo }
            activeTagFilter != null -> state.tasks.filter { activeTagFilter in it.tags && !it.wontDo }
            activeSmartList == SmartListType.TODAY -> state.tasks.filter { TaktDates.isTaskDueToday(it, todayIso) }
            activeSmartList == SmartListType.TOMORROW -> state.tasks.filter { !it.wontDo && TaktDates.taskOccursOnDate(it, tomorrowIso) }
            activeSmartList == SmartListType.NEXT_7_DAYS -> state.tasks.filter { !it.wontDo && next7Set.any { d -> TaktDates.taskOccursOnDate(it, d) } }
            activeSmartList == SmartListType.WONT_DO -> state.tasks.filter { it.wontDo }
            activeSmartList == SmartListType.COMPLETED -> state.tasks.filter { TaktDates.isTaskDoneOnDate(it, todayIso) }
            else -> state.tasks.filter { !it.wontDo }
        }
        val checkIso = if (activeSmartList == SmartListType.TOMORROW) tomorrowIso else todayIso
        val filtered = if (showCompleted || activeSmartList == SmartListType.COMPLETED) base else base.filter { !TaktDates.isTaskDoneOnDate(it, checkIso) }
        filtered.sortedWith(
            compareBy<TaskItem> { TaktDates.isTaskDoneOnDate(it, checkIso) }
                .thenByDescending { it.pinned }
                .thenByDescending { if (sortByPriority) it.priority.level else 0 }
        )
    }

    TaktTheme(state.settings.themeMode) {
        if (supabase != null && !cloudSession.isSignedIn) {
            LoginScreen(
                isAr = isAr,
                busy = cloudBusy,
                statusMsg = cloudStatusMsg,
                statusIsError = cloudStatusIsError,
                onGoogleSignIn = {
                    val launched = supabase.launchGoogleSignIn(ctx)
                    if (!launched) {
                        cloudStatusIsError = true
                        cloudStatusMsg = if (isAr) "تعذر فتح المتصفح لتسجيل الدخول" else "Could not open browser for sign-in"
                    }
                }
            )
            return@TaktTheme
        }
        BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }

    ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = (currentTab == AppTab.TASKS || drawerState.isOpen),
            drawerContent = {
                ModalDrawerSheet(modifier = Modifier.width(290.dp)) {
                    Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                        // Drawer Header: avatar, name, Search, Settings
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier.size(38.dp).clip(CircleShape).background(TaktPurple),
                                contentAlignment = Alignment.Center
                            ) {
                                Text((state.user.displayName.firstOrNull() ?: 'T').uppercase(), color = Color.White, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                state.user.displayName.ifBlank { "Takt" },
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { scope.launch { drawerState.close() }; showSearch = true }) {
                                Icon(Icons.Default.Search, contentDescription = "Search")
                            }
                            IconButton(onClick = { scope.launch { drawerState.close() }; showSettings = true }) {
                                Icon(Icons.Default.Settings, contentDescription = "Settings")
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        // Pinned Lists & Tags quick tiles
                        val pinnedLists = state.listMetas.filter { it.pinned && it.name in state.lists }
                        val pinnedTags = state.tagMetas.filter { it.pinned && it.name in state.tags }
                        if (pinnedLists.isNotEmpty() || pinnedTags.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(bottom = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pinnedLists.forEach { pm ->
                                    val c = runCatching { parseHexColor(pm.colorHex) }.getOrDefault(TaktPurple)
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .width(62.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                activeListFilter = pm.name; activeSmartList = null; activeTagFilter = null; activeCustomFilter = null
                                                currentTab = AppTab.TASKS
                                                scope.launch { drawerState.close() }
                                            }
                                            .padding(vertical = 4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(c.copy(alpha = 0.2f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(pm.icon.ifBlank { "📋" }, fontSize = 18.sp)
                                        }
                                        Spacer(Modifier.height(3.dp))
                                        Text(pm.name, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                pinnedTags.forEach { pt ->
                                    val c = runCatching { parseHexColor(pt.colorHex) }.getOrDefault(TaktPurpleGlow)
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .width(62.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                activeTagFilter = pt.name; activeSmartList = null; activeListFilter = null; activeCustomFilter = null
                                                currentTab = AppTab.TASKS
                                                scope.launch { drawerState.close() }
                                            }
                                            .padding(vertical = 4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(c.copy(alpha = 0.2f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("#", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c)
                                        }
                                        Spacer(Modifier.height(3.dp))
                                        Text(pt.name, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }

                        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            // Smart Lists with quiet red Overdue badge beside Today
                            items(
                                listOf(SmartListType.TODAY, SmartListType.TOMORROW, SmartListType.NEXT_7_DAYS, SmartListType.ALL, SmartListType.WONT_DO)
                            ) { sl ->
                                val selected = activeSmartList == sl && activeListFilter == null && activeTagFilter == null && activeCustomFilter == null
                                val count = when (sl) {
                                    SmartListType.TODAY -> state.tasks.count { !TaktDates.isTaskDoneOnDate(it, todayIso) && TaktDates.isTaskDueToday(it, todayIso) }
                                    SmartListType.TOMORROW -> state.tasks.count { !TaktDates.isTaskDoneOnDate(it, tomorrowIso) && !it.wontDo && TaktDates.taskOccursOnDate(it, tomorrowIso) }
                                    SmartListType.NEXT_7_DAYS -> state.tasks.count { !it.wontDo && next7Set.any { d -> TaktDates.taskOccursOnDate(it, d) && !TaktDates.isTaskDoneOnDate(it, d) } }
                                    SmartListType.WONT_DO -> state.tasks.count { it.wontDo }
                                    else -> state.tasks.count { !TaktDates.isTaskDoneOnDate(it, todayIso) && !it.wontDo }
                                }
                                NavigationDrawerItem(
                                    selected = selected,
                                    onClick = {
                                        activeSmartList = sl; activeListFilter = null; activeTagFilter = null; activeCustomFilter = null
                                        currentTab = AppTab.TASKS
                                        scope.launch { drawerState.close() }
                                    },
                                    label = {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                            Text(if (isAr) sl.labelAr else sl.labelEn, modifier = Modifier.weight(1f))
                                            if (sl == SmartListType.TODAY && overdueCount > 0) {
                                                Text(
                                                    "$overdueCount",
                                                    fontSize = 10.sp,
                                                    color = Color.White,
                                                    modifier = Modifier
                                                        .clip(CircleShape)
                                                        .background(Color(0xFFEF4444).copy(alpha = 0.85f))
                                                        .padding(horizontal = 6.dp, vertical = 1.dp)
                                                )
                                                Spacer(Modifier.width(6.dp))
                                            }
                                            if (state.settings.showSidebarCount && count > 0) {
                                                Text("$count", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                )
                            }

                            if (state.tags.isNotEmpty()) {
                                item {
                                    Text(if (isAr) "الوسوم" else "Tags", fontSize = 11.sp, color = TaktPurpleGlow, modifier = Modifier.padding(start = 12.dp, top = 8.dp))
                                }
                                items(state.tags) { tg ->
                                    val tMeta = state.tagMetas.find { it.name == tg }
                                    val tColor = runCatching { parseHexColor(tMeta?.colorHex ?: "#A78BFA") }.getOrDefault(TaktPurpleGlow)
                                    var tgMenu by remember { mutableStateOf(false) }
                                    NavigationDrawerItem(
                                        selected = activeTagFilter == tg,
                                        onClick = {
                                            activeTagFilter = tg; activeSmartList = null; activeListFilter = null; activeCustomFilter = null
                                            currentTab = AppTab.TASKS
                                            scope.launch { drawerState.close() }
                                        },
                                        label = {
                                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                Text("#", color = tColor, fontWeight = FontWeight.Bold)
                                                Spacer(Modifier.width(6.dp))
                                                Text(tg, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Box {
                                                    IconButton(onClick = { tgMenu = true }, modifier = Modifier.size(28.dp)) {
                                                        Icon(Icons.Default.MoreVert, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                    DropdownMenu(expanded = tgMenu, onDismissRequest = { tgMenu = false }) {
                                                        DropdownMenuItem(
                                                            text = { Text(if (isAr) "تعديل" else "Edit") },
                                                            onClick = { tgMenu = false; editingTagName = tg; showAddTagDialog = true }
                                                        )
                                                        DropdownMenuItem(
                                                            text = { Text(if (tMeta?.pinned == true) (if (isAr) "إلغاء التثبيت" else "Unpin") else (if (isAr) "تثبيت" else "Pin")) },
                                                            onClick = {
                                                                tgMenu = false
                                                                val cur = tMeta ?: TagMeta(name = tg)
                                                                val rest = state.tagMetas.filterNot { it.name == tg }
                                                                persist(state.copy(tagMetas = rest + cur.copy(pinned = !cur.pinned)))
                                                            }
                                                        )
                                                        DropdownMenuItem(
                                                            text = { Text(if (isAr) "حذف" else "Delete", color = Color(0xFFEF4444)) },
                                                            onClick = {
                                                                tgMenu = false
                                                                if (activeTagFilter == tg) { activeTagFilter = null; activeSmartList = SmartListType.TODAY }
                                                                persist(state.copy(
                                                                    tags = state.tags.filterNot { it == tg },
                                                                    tagMetas = state.tagMetas.filterNot { it.name == tg }
                                                                ))
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    )
                                }
                            }

                            if (state.filters.isNotEmpty()) {
                                item {
                                    Text(if (isAr) "الفلاتر" else "Filters", fontSize = 11.sp, color = TaktPurpleGlow, modifier = Modifier.padding(start = 12.dp, top = 8.dp))
                                }
                                items(state.filters, key = { it.id }) { fl ->
                                    NavigationDrawerItem(
                                        selected = activeCustomFilter?.id == fl.id,
                                        onClick = {
                                            activeCustomFilter = fl; activeSmartList = null; activeListFilter = null; activeTagFilter = null
                                            currentTab = AppTab.TASKS
                                            scope.launch { drawerState.close() }
                                        },
                                        label = { Text("⚡ ${fl.name}") }
                                    )
                                }
                            }

                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 10.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(if (isAr) "القوائم" else "Lists", fontSize = 11.sp, color = TaktPurpleGlow, modifier = Modifier.weight(1f))
                                    if (state.folders.isNotEmpty()) {
                                        Text(
                                            if (state.folders.all { it.collapsed }) "Expand" else "Collapse",
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.clickable {
                                                val allCol = state.folders.all { it.collapsed }
                                                persist(state.copy(folders = state.folders.map { it.copy(collapsed = !allCol) }))
                                            }
                                        )
                                    }
                                }
                            }
                            // Collapsible Folders
                            items(state.folders, key = { "folder_${it.name}" }) { folder ->
                                var fMenu by remember { mutableStateOf(false) }
                                val childLists = state.lists.filter { ln ->
                                    state.listMetas.find { it.name == ln }?.folderName == folder.name
                                }
                                Column {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                persist(state.copy(folders = state.folders.map {
                                                    if (it.name == folder.name) it.copy(collapsed = !it.collapsed) else it
                                                }))
                                            }
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            if (folder.collapsed) Icons.Default.ChevronRight else Icons.Default.ExpandMore,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Icon(Icons.Default.Folder, null, modifier = Modifier.size(16.dp), tint = TaktPurpleGlow)
                                        Spacer(Modifier.width(8.dp))
                                        Text(folder.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${childLists.size}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Box {
                                            IconButton(onClick = { fMenu = true }, modifier = Modifier.size(26.dp)) {
                                                Icon(Icons.Default.MoreVert, null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            DropdownMenu(expanded = fMenu, onDismissRequest = { fMenu = false }) {
                                                DropdownMenuItem(
                                                    text = { Text(if (isAr) "إعادة تسمية" else "Rename") },
                                                    onClick = { fMenu = false; editingFolderName = folder.name; showAddFolderDialog = true }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text(if (isAr) "حذف المجلد" else "Delete Folder", color = Color(0xFFEF4444)) },
                                                    onClick = {
                                                        fMenu = false
                                                        persist(state.copy(
                                                            folders = state.folders.filterNot { it.name == folder.name },
                                                            listMetas = state.listMetas.map { if (it.folderName == folder.name) it.copy(folderName = "") else it }
                                                        ))
                                                    }
                                                )
                                            }
                                        }
                                    }
                                    if (!folder.collapsed) {
                                        childLists.forEach { ln ->
                                            val meta = state.listMetas.find { it.name == ln }
                                            val cnt = state.tasks.count { !TaktDates.isTaskDoneOnDate(it, todayIso) && !it.wontDo && it.listName == ln }
                                            NavigationDrawerItem(
                                                selected = activeListFilter == ln,
                                                onClick = {
                                                    activeListFilter = ln; activeSmartList = null; activeTagFilter = null; activeCustomFilter = null
                                                    currentTab = AppTab.TASKS
                                                    scope.launch { drawerState.close() }
                                                },
                                                modifier = Modifier.padding(start = 18.dp),
                                                label = {
                                                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                        Text("${meta?.icon ?: "📋"}  $ln", modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                        if (state.settings.showSidebarCount && cnt > 0) {
                                                            Text("$cnt", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            // Ungrouped Lists (Long-press drag & drop to reorder!)
                            val folderNamesSet = state.folders.map { it.name }.toSet()
                            val ungroupedLists = state.lists.filter { ln ->
                                val fn = state.listMetas.find { it.name == ln }?.folderName ?: ""
                                fn.isBlank() || fn !in folderNamesSet
                            }
                            items(ungroupedLists, key = { "list_$it" }) { ln ->
                                val meta = state.listMetas.find { it.name == ln }
                                val cnt = state.tasks.count { !TaktDates.isTaskDoneOnDate(it, todayIso) && !it.wontDo && it.listName == ln }
                                var lMenu by remember { mutableStateOf(false) }
                                val isDragging = draggingListName == ln
                                NavigationDrawerItem(
                                    selected = activeListFilter == ln,
                                    onClick = {
                                        activeListFilter = ln; activeSmartList = null; activeTagFilter = null; activeCustomFilter = null
                                        currentTab = AppTab.TASKS
                                        scope.launch { drawerState.close() }
                                    },
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isDragging) TaktPurple.copy(alpha = 0.22f) else Color.Transparent)
                                        .pointerInput(ln, state.lists) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = {
                                                    draggingListName = ln
                                                    dragAccumY = 0f
                                                },
                                                onDragEnd = {
                                                    draggingListName = null
                                                    dragAccumY = 0f
                                                },
                                                onDragCancel = {
                                                    draggingListName = null
                                                    dragAccumY = 0f
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    dragAccumY += dragAmount.y
                                                    val threshold = 64f
                                                    val curIdx = state.lists.indexOf(ln)
                                                    if (curIdx >= 0 && dragAccumY > threshold && curIdx < state.lists.lastIndex) {
                                                        val mutable = state.lists.toMutableList()
                                                        mutable.removeAt(curIdx)
                                                        mutable.add(curIdx + 1, ln)
                                                        persist(state.copy(lists = mutable))
                                                        dragAccumY = 0f
                                                    } else if (curIdx > 0 && dragAccumY < -threshold) {
                                                        val mutable = state.lists.toMutableList()
                                                        mutable.removeAt(curIdx)
                                                        mutable.add(curIdx - 1, ln)
                                                        persist(state.copy(lists = mutable))
                                                        dragAccumY = 0f
                                                    }
                                                }
                                            )
                                        },
                                    label = {
                                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Text("${meta?.icon ?: "📋"}  $ln", modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            if (state.settings.showSidebarCount && cnt > 0) {
                                                Text("$cnt", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Spacer(Modifier.width(4.dp))
                                            }
                                            Box {
                                                IconButton(onClick = { lMenu = true }, modifier = Modifier.size(28.dp)) {
                                                    Icon(Icons.Default.MoreVert, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                DropdownMenu(expanded = lMenu, onDismissRequest = { lMenu = false }) {
                                                    DropdownMenuItem(
                                                        text = { Text(if (isAr) "تعديل" else "Edit") },
                                                        onClick = { lMenu = false; editingListName = ln; showAddListDialog = true }
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text(if (meta?.pinned == true) (if (isAr) "إلغاء التثبيت" else "Unpin") else (if (isAr) "تثبيت" else "Pin")) },
                                                        onClick = {
                                                            lMenu = false
                                                            val cur = meta ?: ListMeta(name = ln)
                                                            val rest = state.listMetas.filterNot { it.name == ln }
                                                            persist(state.copy(listMetas = rest + cur.copy(pinned = !cur.pinned)))
                                                        }
                                                    )
                                                    if (ln != "Inbox") {
                                                        DropdownMenuItem(
                                                            text = { Text(if (isAr) "حذف" else "Delete", color = Color(0xFFEF4444)) },
                                                            onClick = {
                                                                lMenu = false
                                                                if (activeListFilter == ln) { activeListFilter = null; activeSmartList = SmartListType.TODAY }
                                                                persist(state.copy(
                                                                    lists = state.lists.filterNot { it == ln },
                                                                    listMetas = state.listMetas.filterNot { it.name == ln }
                                                                ))
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                )
                            }
                        }

                        HorizontalDivider()
                        Box(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                            TextButton(onClick = { showDrawerAddMenu = true }) {
                                Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp), tint = TaktPurple)
                                Spacer(Modifier.width(6.dp))
                                Text(if (isAr) "إضافة" else "Add", fontWeight = FontWeight.SemiBold, color = TaktPurple)
                            }
                            DropdownMenu(expanded = showDrawerAddMenu, onDismissRequest = { showDrawerAddMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(if (isAr) "قائمة" else "List") },
                                    leadingIcon = { Icon(Icons.Default.List, null) },
                                    onClick = { showDrawerAddMenu = false; editingListName = null; showAddListDialog = true }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isAr) "فلتر" else "Filter") },
                                    leadingIcon = { Icon(Icons.Default.FilterList, null) },
                                    onClick = { showDrawerAddMenu = false; showAddFilterDialog = true }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isAr) "وسم" else "Tag") },
                                    leadingIcon = { Icon(Icons.Default.Tag, null) },
                                    onClick = { showDrawerAddMenu = false; editingTagName = null; showAddTagDialog = true }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isAr) "مجلد" else "Folder") },
                                    leadingIcon = { Icon(Icons.Default.Folder, null) },
                                    onClick = { showDrawerAddMenu = false; editingFolderName = null; showAddFolderDialog = true }
                                )
                            }
                        }
                    }
                }
            }
        ) {
            Scaffold(
                bottomBar = {
                    if (selectedIds.isNotEmpty() && currentTab == AppTab.TASKS) {
                        Surface(
                            tonalElevation = 10.dp,
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { showMultiDateDialog = true }) {
                                    Icon(Icons.Default.CalendarMonth, contentDescription = "Date")
                                }
                                IconButton(onClick = { showMultiSectionDialog = true }) {
                                    Icon(Icons.Default.GridView, contentDescription = "Matrix")
                                }
                                IconButton(onClick = { showBulkMoveSheet = true }) {
                                    Icon(Icons.Default.DriveFileMove, contentDescription = "Move to List")
                                }
                                IconButton(onClick = {
                                    val deleted = state.tasks.filter { it.id in selectedIds }
                                    undoDeletedTasks = deleted
                                    persist(state.copy(tasks = state.tasks.filterNot { it.id in selectedIds }))
                                    selectedIds = emptySet()
                                }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = Color(0xFFEF4444))
                                }
                                Box {
                                    IconButton(onClick = { showMultiMoreMenu = true }) {
                                        Icon(Icons.Default.MoreVert, contentDescription = "More")
                                    }
                                    DropdownMenu(expanded = showMultiMoreMenu, onDismissRequest = { showMultiMoreMenu = false }) {
                                        DropdownMenuItem(
                                            leadingIcon = { Icon(Icons.Default.CheckBox, null, modifier = Modifier.size(18.dp)) },
                                            text = { Text("Done") },
                                            onClick = {
                                                var nextTasks = state.tasks
                                                selectedIds.forEach { sid ->
                                                    nextTasks = TaktDates.completeTaskListDetached(nextTasks, sid, activeDayIso, forceDone = true)
                                                }
                                                persist(state.copy(tasks = nextTasks))
                                                selectedIds = emptySet(); showMultiMoreMenu = false
                                            }
                                        )
                                        DropdownMenuItem(
                                            leadingIcon = { Icon(Icons.Default.PushPin, null, modifier = Modifier.size(18.dp)) },
                                            text = { Text("Pin") },
                                            onClick = {
                                                persist(state.copy(tasks = state.tasks.map { if (it.id in selectedIds) it.copy(pinned = !it.pinned) else it }))
                                                selectedIds = emptySet(); showMultiMoreMenu = false
                                            }
                                        )
                                        DropdownMenuItem(
                                            leadingIcon = { Icon(Icons.Default.Flag, null, modifier = Modifier.size(18.dp)) },
                                            text = { Text("Set Priority") },
                                            onClick = { showMultiMoreMenu = false; showMultiPriorityDialog = true }
                                        )
                                        DropdownMenuItem(
                                            leadingIcon = { Icon(Icons.Default.Tag, null, modifier = Modifier.size(18.dp)) },
                                            text = { Text("Tags") },
                                            onClick = { showMultiMoreMenu = false; showMultiTagsDialog = true }
                                        )
                                        DropdownMenuItem(
                                            leadingIcon = { Icon(Icons.Default.AccountTree, null, modifier = Modifier.size(18.dp)) },
                                            text = { Text("Link Parent Task") },
                                            onClick = { showMultiMoreMenu = false; showMultiLinkParentDialog = true }
                                        )
                                        DropdownMenuItem(
                                            leadingIcon = { Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(18.dp)) },
                                            text = { Text("Duplicate") },
                                            onClick = {
                                                val copies = state.tasks.filter { it.id in selectedIds }.map {
                                                    it.copy(id = java.util.UUID.randomUUID().toString(), title = "${it.title} Copied", completed = false)
                                                }
                                                persist(state.copy(tasks = state.tasks + copies))
                                                Toast.makeText(ctx, "Duplicated", Toast.LENGTH_SHORT).show()
                                                selectedIds = emptySet(); showMultiMoreMenu = false
                                            }
                                        )
                                        DropdownMenuItem(
                                            leadingIcon = { Icon(Icons.Default.Share, null, modifier = Modifier.size(18.dp)) },
                                            text = { Text("Share") },
                                            onClick = {
                                                val body = state.tasks.filter { it.id in selectedIds }.joinToString("\n") { "• ${it.title}" }
                                                sharePlainText(ctx, "Takt Tasks", body)
                                                showMultiMoreMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                            shownTabs.forEach { tab ->
                                NavigationBarItem(
                                    selected = currentTab == tab,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        val icon = when (tab) {
                                            AppTab.TASKS -> Icons.Default.CheckBox
                                            AppTab.WEEK -> Icons.Default.CalendarMonth
                                            AppTab.HABITS -> Icons.Default.SelfImprovement
                                            AppTab.MATRIX -> Icons.Default.GridView
                                            AppTab.FOCUS -> Icons.Default.Timer
                                        }
                                        Icon(icon, contentDescription = tab.labelEn)
                                    },
                                    label = { Text(if (isAr) tab.labelAr else tab.labelEn, fontSize = 10.sp, maxLines = 1) }
                                )
                            }

                        }
                    }
                }
            ) { innerPadding ->
                Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    when (currentTab) {
                        AppTab.TASKS -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                // System Back exits Multi-Select instead of closing the app
                                BackHandler(enabled = selectedIds.isNotEmpty()) { selectedIds = emptySet() }

                                // Clean top bar: swaps completely to "←  N Selected" during Multi-Select (NO Search icon!)
                                if (selectedIds.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        IconButton(onClick = { selectedIds = emptySet() }) {
                                            Icon(Icons.Default.ArrowBack, contentDescription = "Exit selection")
                                        }
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            "${selectedIds.size} Selected",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 19.sp,
                                            modifier = Modifier.weight(1f)
                                        )
                                        val allFilteredIds = filteredTasks.map { it.id }.toSet()
                                        val allSelected = allFilteredIds.isNotEmpty() && allFilteredIds.all { it in selectedIds }
                                        TextButton(
                                            onClick = {
                                                selectedIds = if (allSelected) emptySet() else allFilteredIds
                                            }
                                        ) {
                                            Icon(Icons.Default.SelectAll, contentDescription = "Select All", tint = TaktPurpleGlow, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                if (allSelected) (if (isAr) "إلغاء الكل" else "Clear")
                                                else (if (isAr) "تحديد الكل" else "Select All"),
                                                color = TaktPurpleGlow,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                            Icon(Icons.Default.Menu, contentDescription = "Menu")
                                        }
                                        Image(
                                            painter = painterResource(id = R.drawable.takt_logo),
                                            contentDescription = "Takt",
                                            modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp))
                                        )
                                        Spacer(Modifier.weight(1f))
                                        Box {
                                            IconButton(onClick = { showTasksMenu = true }) {
                                                Icon(Icons.Default.MoreVert, contentDescription = "More")
                                            }
                                            DropdownMenu(expanded = showTasksMenu, onDismissRequest = { showTasksMenu = false }) {
                                                DropdownMenuItem(
                                                    text = { Text(if (showDetails) (if (isAr) "إخفاء التفاصيل" else "Hide Details") else (if (isAr) "إظهار التفاصيل" else "Show Details")) },
                                                    onClick = { showDetails = !showDetails; showTasksMenu = false }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text(if (showCompleted) (if (isAr) "إخفاء المكتملة" else "Hide Completed") else (if (isAr) "إظهار المكتملة" else "Show Completed")) },
                                                    onClick = { showCompleted = !showCompleted; if (showCompleted) collapsedSections = collapsedSections - "COMPLETED"; showTasksMenu = false }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text(if (sortByPriority) (if (isAr) "إلغاء الترتيب بالأولوية" else "Default Sort") else (if (isAr) "ترتيب حسب الأولوية" else "Sort by Priority")) },
                                                    onClick = { sortByPriority = !sortByPriority; showTasksMenu = false }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text(if (isAr) "مشاركة القائمة" else "Share List") },
                                                    onClick = {
                                                        val body = filteredTasks.joinToString("\n") { (if (TaktDates.isTaskDoneOnDate(it, if (activeSmartList == SmartListType.TOMORROW) tomorrowIso else todayIso)) "☑ " else "☐ ") + it.title }
                                                        sharePlainText(ctx, "Takt Tasks", body)
                                                        showTasksMenu = false
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text(if (isAr) "العرض" else "View") },
                                                    onClick = { showViewDialog = true; showTasksMenu = false }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text(if (isAr) "تحديد متعدد" else "Select") },
                                                    onClick = {
                                                        if (selectedIds.isEmpty() && filteredTasks.isNotEmpty()) {
                                                            selectedIds = setOf(filteredTasks.first().id)
                                                        } else selectedIds = emptySet()
                                                        showTasksMenu = false
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text(if (isAr) "تحديد الكل" else "Select All") },
                                                    onClick = {
                                                        selectedIds = filteredTasks.map { it.id }.toSet()
                                                        showTasksMenu = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }

                                // Today Filter Chips: NO "All" chip; show ONLY when >= 2 non-empty categories exist
                                if (activeSmartList == SmartListType.TODAY) {
                                    val hasOverdueCat = remember(state.tasks, todayIso) {
                                        state.tasks.any { TaktDates.isTaskOverdue(it, todayIso) }
                                    }
                                    val hasTodayCat = remember(state.tasks, todayIso) {
                                        state.tasks.any { !TaktDates.isTaskDoneOnDate(it, todayIso) && !it.wontDo && TaktDates.taskOccursOnDate(it, todayIso) }
                                    }
                                    val hasHabitCat = remember(state.habits, todayIso, showCompleted) { state.habits.any { TaktDates.habitOccursOnDate(it, todayIso) && (showCompleted || todayIso !in it.completedDates) } }
                                    val chipList = remember(hasOverdueCat, hasTodayCat, hasHabitCat) {
                                        buildList {
                                            if (hasOverdueCat) add("Overdue")
                                            if (hasTodayCat) add("Today")
                                            if (hasHabitCat) add("Habit")
                                        }
                                    }
                                    val effectiveTodayChip = remember(chipList, todayChip) {
                                        when {
                                            chipList.size < 2 -> chipList.firstOrNull().orEmpty()
                                            todayChip in chipList -> todayChip
                                            "Today" in chipList -> "Today"
                                            else -> chipList.first()
                                        }
                                    }
                                    LaunchedEffect(chipList) {
                                        if (chipList.size >= 2 && todayChip !in chipList) {
                                            todayChip = if ("Today" in chipList) "Today" else chipList.first()
                                        } else if (chipList.size < 2 && todayChip.isNotEmpty()) {
                                            todayChip = ""
                                        }
                                    }
                                    if (chipList.size >= 2) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            chipList.forEach { chip ->
                                                val isSel = effectiveTodayChip == chip
                                                val chipLabel = when (chip) {
                                                    "Overdue" -> if (isAr) "متأخرة" else "Overdue"
                                                    "Today" -> if (isAr) "اليوم" else "Today"
                                                    "Habit" -> if (isAr) "العادات" else "Habit"
                                                    else -> chip
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(50))
                                                        .background(
                                                            if (isSel) TaktPurple.copy(alpha = 0.22f)
                                                            else Color.Transparent
                                                        )
                                                        .noRippleClickable { todayChip = chip }
                                                        .padding(horizontal = 14.dp, vertical = 6.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        chipLabel,
                                                        fontSize = 13.sp,
                                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                                        color = if (isSel) TaktPurpleGlow else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Helper to render one task card
                                val renderTaskCard: @Composable (TaskItem) -> Unit = { t ->
                                    val isSel = t.id in selectedIds
                                    val pColor = priorityColor(t.priority)
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (isSel) TaktPurple.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .combinedClickable(
                                                onClick = {
                                                    if (selectedIds.isNotEmpty()) {
                                                        selectedIds = if (isSel) selectedIds - t.id else selectedIds + t.id
                                                    } else editorTask = t to false
                                                },
                                                onLongClick = {
                                                    selectedIds = if (isSel) selectedIds - t.id else selectedIds + t.id
                                                }
                                            )
                                    ) {
                                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                            val inMulti = selectedIds.isNotEmpty()
                                            val cbShape = if (inMulti) CircleShape else RoundedCornerShape(5.dp)
                                            val cbFilled = if (inMulti) isSel else TaktDates.isTaskDoneOnDate(t, activeDayIso)
                                            val cbBorder = if (cbFilled) TaktPurple else pColor
                                            Box(
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .clip(cbShape)
                                                    .background(if (cbFilled) TaktPurple else Color.Transparent)
                                                    .border(2.dp, cbBorder, cbShape)
                                                    .clickable {
                                                        if (inMulti) {
                                                            selectedIds = if (isSel) selectedIds - t.id else selectedIds + t.id
                                                        } else {
                                                            undoTaskState = t
                                                            playSoundTone(state.settings.soundTone, gentle = true)
                                                            persist(state.copy(tasks = TaktDates.completeTaskListDetached(state.tasks, t.id, activeDayIso)))
                                                        }
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (cbFilled) Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(13.dp))
                                            }
                                            Spacer(Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    if (t.pinned) {
                                                        Icon(Icons.Default.PushPin, null, tint = TaktPurpleGlow, modifier = Modifier.size(13.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                    }
                                                    Text(
                                                        t.title,
                                                        fontSize = (15f * state.settings.fontSizeScale).sp,
                                                        fontWeight = FontWeight.Medium,
                                                        textDecoration = if (TaktDates.isTaskDoneOnDate(t, activeDayIso) && state.settings.strikethroughCompleted) TextDecoration.LineThrough else TextDecoration.None,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                val rowParentTitle = t.parentTaskId?.let { pid -> state.tasks.find { it.id == pid }?.title }
                                                if (showDetails && (t.description.isNotBlank() || t.tags.isNotEmpty() || t.focusedMinutes > 0 || !rowParentTitle.isNullOrBlank())) {
                                                    if (t.description.isNotBlank() && !state.settings.hideNote) {
                                                        Text(t.description, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    }
                                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        Text(t.listName, fontSize = 10.sp, color = TaktPurpleGlow)
                                                        if (!rowParentTitle.isNullOrBlank()) Text("↳ $rowParentTitle", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                        t.tags.take(3).forEach { tg -> Text("#$tg", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                                        if (t.focusedMinutes > 0) Text("🍅${t.focusedMinutes}m", fontSize = 10.sp, color = TaktPurpleGlow)
                                                    }
                                                }
                                            }
                                            val trailLbl = TaktDates.displayTaskTrailingLabel(
                                                task = t,
                                                todayIso = todayIso,
                                                isAr = isAr,
                                                is24h = state.settings.timeFormat == TimeFormatMode.H24,
                                                countdownMode = state.settings.countdownMode
                                            )
                                            if (trailLbl.isNotBlank()) {
                                                Text(
                                                    trailLbl,
                                                    fontSize = 11.sp,
                                                    color = if (TaktDates.isTaskOverdue(t, todayIso)) Color(0xFFEF4444) else TaktPurpleGlow
                                                )
                                            }
                                        }
                                    }
                                }

                                // Collapsible sectioned Tasks List + Inline Today's Habit section
                                val activeTasks = filteredTasks.filter { !TaktDates.isTaskDoneOnDate(it, activeDayIso) }
                                val doneTasks = filteredTasks.filter { TaktDates.isTaskDoneOnDate(it, activeDayIso) }
                                val todayTabKey = if (activeSmartList == SmartListType.TODAY && todayChip.isNotBlank()) todayChip else ""
                                val sections: List<Pair<String, List<TaskItem>>> = remember(filteredTasks, activeSmartList, groupByPriority, todayTabKey, todayIso) {
                                    if (activeSmartList == SmartListType.TODAY) {
                                        val overdue = activeTasks.filter { TaktDates.isTaskOverdue(it, todayIso) }
                                        val todayOnly = activeTasks.filter { !TaktDates.isTaskOverdue(it, todayIso) }
                                        buildList {
                                            when (todayTabKey) {
                                                "Overdue" -> if (overdue.isNotEmpty()) add("OVERDUE" to overdue)
                                                "Habit" -> Unit
                                                "Today" -> {
                                                    if (todayOnly.isNotEmpty()) add("TODAY" to todayOnly)
                                                    if (doneTasks.isNotEmpty()) add("COMPLETED" to doneTasks)
                                                }
                                                else -> {
                                                    if (overdue.isNotEmpty()) add("OVERDUE" to overdue)
                                                    if (todayOnly.isNotEmpty()) add("TODAY" to todayOnly)
                                                    if (doneTasks.isNotEmpty()) add("COMPLETED" to doneTasks)
                                                }
                                            }
                                        }
                                    } else if (groupByPriority) {
                                        val high = activeTasks.filter { it.priority == TaskPriority.HIGH }
                                        val med = activeTasks.filter { it.priority == TaskPriority.MEDIUM }
                                        val low = activeTasks.filter { it.priority == TaskPriority.LOW }
                                        val none = activeTasks.filter { it.priority == TaskPriority.NONE }
                                        buildList {
                                            if (high.isNotEmpty()) add("HIGH" to high)
                                            if (med.isNotEmpty()) add("MEDIUM" to med)
                                            if (low.isNotEmpty()) add("LOW" to low)
                                            if (none.isNotEmpty()) add("NOT SECTIONED" to none)
                                            if (doneTasks.isNotEmpty()) add("COMPLETED" to doneTasks)
                                        }
                                    } else {
                                        buildList {
                                            if (activeTasks.isNotEmpty()) add("TASKS" to activeTasks)
                                            if (doneTasks.isNotEmpty()) add("COMPLETED" to doneTasks)
                                        }
                                    }
                                }

                                var isRefreshing by remember { mutableStateOf(false) }
                                var pullDistancePx by remember { mutableFloatStateOf(0f) }
                                val pullConnection = remember {
                                    object : NestedScrollConnection {
                                        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                                            if (pullDistancePx > 0f && available.y < 0f) {
                                                val consume = (-available.y).coerceAtMost(pullDistancePx)
                                                pullDistancePx -= consume
                                                return Offset(0f, -consume)
                                            }
                                            return Offset.Zero
                                        }
                                        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                                            if (source == NestedScrollSource.Drag && available.y > 0f && !isRefreshing) {
                                                pullDistancePx = (pullDistancePx + available.y * 0.5f).coerceIn(0f, 180f)
                                                return Offset(0f, available.y)
                                            }
                                            return Offset.Zero
                                        }
                                        override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                                            if (pullDistancePx >= 110f && !isRefreshing) {
                                                isRefreshing = true
                                                pullDistancePx = 0f
                                                scope.launch {
                                                    kotlinx.coroutines.delay(550)
                                                    state = repo.loadState()
                                                    onStateSaved()
                                                    isRefreshing = false
                                                }
                                            } else {
                                                pullDistancePx = 0f
                                            }
                                            return androidx.compose.ui.unit.Velocity.Zero
                                        }
                                    }
                                }
                                val todayTabOrder = listOf("Overdue", "Today", "Habit")
                                Box(modifier = Modifier.weight(1f).fillMaxWidth().nestedScroll(pullConnection)) {
                                AnimatedContent(
                                    targetState = todayTabKey,
                                    transitionSpec = {
                                        val fromIdx = todayTabOrder.indexOf(initialState).coerceAtLeast(0)
                                        val toIdx = todayTabOrder.indexOf(targetState).coerceAtLeast(0)
                                        val dir = if (toIdx >= fromIdx) 1 else -1
                                        (slideInHorizontally(animationSpec = tween(220)) { w -> dir * w / 4 } + fadeIn(tween(180))) togetherWith
                                            (slideOutHorizontally(animationSpec = tween(220)) { w -> -dir * w / 4 } + fadeOut(tween(140)))
                                    },
                                    label = "todayTabSlide"
                                ) { activeSubTab ->
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val isSingleTodayFilter = activeSmartList == SmartListType.TODAY && activeSubTab.isNotBlank()
                                    val isHabitOnlyTab = activeSmartList == SmartListType.TODAY && activeSubTab == "Habit"

                                    if (isHabitOnlyTab) {
                                        val pendingTodayHabits = state.habits.filter { TaktDates.habitOccursOnDate(it, todayIso) && (showCompleted || todayIso !in it.completedDates) }
                                        if (pendingTodayHabits.isEmpty()) {
                                            item {
                                                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                                                    Text(
                                                        if (state.habits.isEmpty()) {
                                                            if (isAr) "لا توجد عادات بعد" else "No habits yet"
                                                        } else {
                                                            if (isAr) "أكملت كل عادات اليوم 🎉" else "All habits done for today 🎉"
                                                        },
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        } else {
                                            items(pendingTodayHabits, key = { "habit_tab_${it.id}" }) { h ->
                                                val done = todayIso in h.completedDates
                                                val monoColor = parseHexColor(h.monogramColorHex)
                                                Surface(
                                                    shape = RoundedCornerShape(14.dp),
                                                    color = MaterialTheme.colorScheme.surface,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable {
                                                            undoHabitState = h
                                                            undoTaskState = null
                                                            val nextDates = if (done) h.completedDates - todayIso else (h.completedDates + todayIso).distinct()
                                                            persist(state.copy(habits = state.habits.map { if (it.id == h.id) it.copy(completedDates = nextDates) else it }))
                                                        }
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(34.dp)
                                                                .clip(CircleShape)
                                                                .background(
                                                                    when {
                                                                        done -> TaktPurple
                                                                        h.monogramLetter.isNotBlank() -> monoColor
                                                                        else -> monoColor.copy(alpha = 0.22f)
                                                                    }
                                                                ),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            when {
                                                                done -> Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                                                h.customImageUri.isNotBlank() -> HabitAvatarImage(h.customImageUri, Modifier.fillMaxSize())
                                                                h.monogramLetter.isNotBlank() -> Text(h.monogramLetter.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                                                else -> Text(h.icon, fontSize = 17.sp)
                                                            }
                                                        }
                                                        Spacer(Modifier.width(12.dp))
                                                        Text(
                                                            h.name,
                                                            fontSize = 15.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                                            textDecoration = if (done && state.settings.strikethroughCompleted) TextDecoration.LineThrough else null,
                                                            modifier = Modifier.weight(1f),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Spacer(Modifier.width(8.dp))
                                                        Column(horizontalAlignment = Alignment.End) {
                                                            Text(
                                                                if (isAr) "اليوم" else "Today",
                                                                fontSize = 11.sp,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                            Icon(
                                                                Icons.Default.Alarm,
                                                                contentDescription = null,
                                                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                                                modifier = Modifier.size(14.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        if (sections.isEmpty()) {
                                            item {
                                                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                                                    Text(
                                                        if (isAr) "لا توجد مهام هنا — اضغط + للإضافة" else "All clear — tap + to add a task",
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                        sections.forEach { (title, list) ->
                                            val hideSingleHeader = isSingleTodayFilter && (title == "TODAY" || title == "OVERDUE")
                                            val isCollapsed = !hideSingleHeader && title in collapsedSections
                                            if (!hideSingleHeader) {
                                                item(key = "sec_$title") {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .clickable {
                                                                collapsedSections = if (isCollapsed) collapsedSections - title else collapsedSections + title
                                                            }
                                                            .padding(horizontal = 4.dp, vertical = 4.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            title,
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (title == "OVERDUE" || title == "HIGH") Color(0xFFEF4444) else TaktPurpleGlow
                                                        )
                                                        Spacer(Modifier.width(6.dp))
                                                        Text("${list.size}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                        Spacer(Modifier.weight(1f))
                                                        Icon(
                                                            if (isCollapsed) Icons.Default.ChevronRight else Icons.Default.ExpandMore,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            if (!isCollapsed) {
                                                items(list, key = { it.id }) { t -> renderTaskCard(t) }
                                            }
                                        }
                                    }
                                }
                                }

                                if (isRefreshing || pullDistancePx > 12f) {
                                    Surface(
                                        shape = CircleShape,
                                        tonalElevation = 6.dp,
                                        color = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .padding(top = if (isRefreshing) 10.dp else (pullDistancePx / 12f).coerceIn(2f, 22f).dp)
                                    ) {
                                        Box(modifier = Modifier.padding(8.dp), contentAlignment = Alignment.Center) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(20.dp),
                                                strokeWidth = 2.5.dp,
                                                color = TaktPurple
                                            )
                                        }
                                    }
                                }
                                } // end Pull-to-Refresh Box

                                // Rich Floating Quick-Add Bar (TickTick-parity: auto-focus, Date|Duration, Priority menu, #/~ vertical autocomplete, ... menu)
                                if (showQuickAddBar) {
                                    BackHandler(enabled = true) { showQuickAddBar = false }
                                    LaunchedEffect(Unit) {
                                        kotlinx.coroutines.delay(80)
                                        runCatching { quickFocusRequester.requestFocus() }
                                    }
                                    val hashMatch = remember(quickTitle) { Regex("#([\\p{L}\\p{N}_-]*)$").find(quickTitle) }
                                    val tildeMatch = remember(quickTitle) { Regex("~([\\p{L}\\p{N}_-]*)$").find(quickTitle) }
                                    val tagSuggestions = remember(hashMatch, state.tags) {
                                        if (hashMatch == null) emptyList()
                                        else {
                                            val q = hashMatch.groupValues[1].lowercase()
                                            state.tags.filter { it.lowercase().contains(q) }.take(6)
                                        }
                                    }
                                    val allListsWithIcons = remember(state.lists, state.listMetas) {
                                        (listOf("Inbox") + state.lists).distinct().map { ln ->
                                            val icon = state.listMetas.firstOrNull { it.name == ln }?.icon ?: "📋"
                                            ln to icon
                                        }
                                    }
                                    val listSuggestions = remember(tildeMatch, allListsWithIcons) {
                                        if (tildeMatch == null) emptyList()
                                        else {
                                            val q = tildeMatch.groupValues[1].lowercase()
                                            allListsWithIcons.filter { it.first.lowercase().contains(q) }.take(6)
                                        }
                                    }

                                    Column(modifier = Modifier.fillMaxWidth().imePadding()) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(120.dp)
                                                .background(Color.Black.copy(alpha = 0.01f))
                                                .clickable(
                                                    indication = null,
                                                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                                                ) { showQuickAddBar = false }
                                        )
                                        // Vertical # Tag Autocomplete popup above bar
                                        if (tagSuggestions.isNotEmpty()) {
                                            Surface(
                                                tonalElevation = 8.dp,
                                                shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
                                                modifier = Modifier.padding(horizontal = 12.dp).widthIn(max = 260.dp)
                                            ) {
                                                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                                    tagSuggestions.forEach { sg ->
                                                        Row(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .clickable {
                                                                    val range = hashMatch?.range ?: return@clickable
                                                                    quickTitle = quickTitle.replaceRange(range, "#$sg ")
                                                                    quickTag = sg
                                                                }
                                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Icon(Icons.Default.Tag, null, tint = TaktPurpleGlow, modifier = Modifier.size(16.dp))
                                                            Spacer(Modifier.width(8.dp))
                                                            Text("#$sg", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        // Vertical ~ List Autocomplete popup above bar
                                        if (listSuggestions.isNotEmpty()) {
                                            Surface(
                                                tonalElevation = 8.dp,
                                                shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
                                                modifier = Modifier.padding(horizontal = 12.dp).widthIn(max = 260.dp)
                                            ) {
                                                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                                    listSuggestions.forEach { (ln, ic) ->
                                                        Row(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .clickable {
                                                                    val range = tildeMatch?.range ?: return@clickable
                                                                    quickTitle = quickTitle.replaceRange(range, "").trimEnd()
                                                                    quickListName = ln
                                                                }
                                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Text(ic, fontSize = 15.sp)
                                                            Spacer(Modifier.width(8.dp))
                                                            Text(ln, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        val quickKb = LocalSoftwareKeyboardController.current
                                        LaunchedEffect(showQuickAddBar) {
                                            if (showQuickAddBar) {
                                                delay(80)
                                                runCatching { quickFocusRequester.requestFocus() }
                                                quickKb?.show()
                                            }
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                                            color = MaterialTheme.colorScheme.surface,
                                            tonalElevation = 8.dp,
                                            modifier = Modifier.fillMaxWidth().imePadding()
                                        ) {
                                            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                                    if (quickTitle.isEmpty()) {
                                                        Text(
                                                            if (isAr) "ماذا تريد أن تفعل؟" else "What would you like to do?",
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                                            fontSize = 16.sp
                                                        )
                                                    }
                                                    BasicTextField(
                                                        value = quickTitle,
                                                        onValueChange = { quickTitle = it },
                                                        singleLine = true,
                                                        textStyle = TextStyle(
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            fontSize = 16.sp,
                                                            fontWeight = FontWeight.Medium
                                                        ),
                                                        cursorBrush = SolidColor(TaktPurpleGlow),
                                                        modifier = Modifier.fillMaxWidth().focusRequester(quickFocusRequester)
                                                    )
                                                }
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    // Date chip opens full Date | Duration sheet!
                                                    FilterChip(
                                                        selected = true,
                                                        onClick = { showQuickDateSheet = true },
                                                        label = {
                                                            Text(
                                                                TaktDates.friendlyDateLabel(quickDateIso, isAr, state.settings.countdownMode),
                                                                fontSize = 11.sp
                                                            )
                                                        }
                                                    )
                                                    // Priority Flag DropdownMenu
                                                    Box {
                                                        IconButton(modifier = Modifier.size(34.dp), onClick = { showQuickPriorityMenu = true }) {
                                                            Icon(Icons.Default.Flag, null, tint = priorityColor(quickPriority), modifier = Modifier.size(19.dp))
                                                        }
                                                        DropdownMenu(expanded = showQuickPriorityMenu, onDismissRequest = { showQuickPriorityMenu = false }) {
                                                            listOf(
                                                                TaskPriority.HIGH to "High Priority",
                                                                TaskPriority.MEDIUM to "Medium Priority",
                                                                TaskPriority.LOW to "Low Priority",
                                                                TaskPriority.NONE to "No Priority"
                                                            ).forEach { (pr, lbl) ->
                                                                DropdownMenuItem(
                                                                    leadingIcon = { Icon(Icons.Default.Flag, null, tint = priorityColor(pr), modifier = Modifier.size(18.dp)) },
                                                                    text = { Text(lbl) },
                                                                    onClick = { quickPriority = pr; showQuickPriorityMenu = false }
                                                                )
                                                            }
                                                        }
                                                    }
                                                    // # Tag button inserts '#' and opens autocomplete / menu
                                                    Box {
                                                        IconButton(modifier = Modifier.size(34.dp), onClick = {
                                                            if (state.tags.isNotEmpty() && !quickTitle.endsWith("#")) {
                                                                quickTitle = if (quickTitle.isBlank() || quickTitle.endsWith(" ")) "$quickTitle#" else "$quickTitle #"
                                                            } else {
                                                                showQuickTagMenu = true
                                                            }
                                                        }) {
                                                            Icon(Icons.Default.Tag, null, tint = if (quickTag.isNotBlank()) TaktPurpleGlow else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                                        }
                                                        DropdownMenu(expanded = showQuickTagMenu, onDismissRequest = { showQuickTagMenu = false }) {
                                                            DropdownMenuItem(text = { Text("No Tag") }, onClick = { quickTag = ""; showQuickTagMenu = false })
                                                            state.tags.forEach { tg ->
                                                                DropdownMenuItem(text = { Text("#$tg") }, onClick = { quickTag = tg; showQuickTagMenu = false })
                                                            }
                                                        }
                                                    }
                                                    // ~ List icon button
                                                    Box {
                                                        IconButton(modifier = Modifier.size(34.dp), onClick = { showQuickListMenu = true }) {
                                                            Icon(Icons.Default.DriveFileMove, null, tint = if (quickListName != "Inbox") TaktPurpleGlow else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                                        }
                                                        DropdownMenu(expanded = showQuickListMenu, onDismissRequest = { showQuickListMenu = false }) {
                                                            allListsWithIcons.forEach { (ln, ic) ->
                                                                DropdownMenuItem(
                                                                    text = { Text("$ic  $ln") },
                                                                    onClick = { quickListName = ln; showQuickListMenu = false }
                                                                )
                                                            }
                                                        }
                                                    }
                                                    // ... More Menu (Full-Screen, Template, Settings)
                                                    Box {
                                                        IconButton(modifier = Modifier.size(34.dp), onClick = { showQuickMoreMenu = true }) {
                                                            Icon(Icons.Default.MoreHoriz, contentDescription = "More", modifier = Modifier.size(19.dp))
                                                        }
                                                        DropdownMenu(expanded = showQuickMoreMenu, onDismissRequest = { showQuickMoreMenu = false }) {
                                                            DropdownMenuItem(
                                                                leadingIcon = { Icon(Icons.Default.OpenInFull, null, modifier = Modifier.size(18.dp)) },
                                                                text = { Text("Full-Screen") },
                                                                onClick = {
                                                                    showQuickMoreMenu = false
                                                                    val draft = quickDraftExtra.copy(
                                                                        title = quickTitle,
                                                                        description = quickDesc,
                                                                        listName = quickListName,
                                                                        dueDateIso = quickDateIso,
                                                                        priority = quickPriority,
                                                                        quadrant = TaktPrioritySync.priorityToQuadrant(quickPriority),
                                                                        tags = if (quickTag.isNotBlank()) listOf(quickTag) else emptyList()
                                                                    )
                                                                    showQuickAddBar = false
                                                                    editorTask = draft to true
                                                                }
                                                            )
                                                            DropdownMenuItem(
                                                                leadingIcon = { Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(18.dp)) },
                                                                text = { Text("Template") },
                                                                onClick = {
                                                                    showQuickMoreMenu = false
                                                                    quickTitle = if (quickTitle.isBlank()) "Daily Review" else quickTitle
                                                                }
                                                            )
                                                            DropdownMenuItem(
                                                                leadingIcon = { Icon(Icons.Default.Settings, null, modifier = Modifier.size(18.dp)) },
                                                                text = { Text("Settings") },
                                                                onClick = {
                                                                    showQuickMoreMenu = false
                                                                    showQuickAddBar = false
                                                                    showSettings = true
                                                                }
                                                            )
                                                        }
                                                    }
                                                    Spacer(Modifier.weight(1f))
                                                    // Dynamic Send button (muted when blank, bright purple when typing)
                                                    val canSend = quickTitle.isNotBlank()
                                                    IconButton(
                                                        enabled = canSend,
                                                        onClick = {
                                                            val parsed = TaktQuickParse.parse(quickTitle)
                                                            val finalTags = listOfNotNull(parsed.tag, quickTag.ifBlank { null }).distinct()
                                                            val item = quickDraftExtra.copy(
                                                                id = java.util.UUID.randomUUID().toString(),
                                                                title = parsed.cleanTitle.ifBlank { quickTitle.trim() },
                                                                description = quickDesc.trim(),
                                                                listName = activeListFilter ?: quickListName,
                                                                dueDateIso = parsed.dueDateIso ?: quickDateIso,
                                                                isAllDay = if (parsed.startMinutes != null) false else quickDraftExtra.isAllDay,
                                                                startMinutes = parsed.startMinutes ?: quickDraftExtra.startMinutes,
                                                                priority = quickPriority,
                                                                quadrant = TaktPrioritySync.priorityToQuadrant(quickPriority),
                                                                tags = finalTags
                                                            )
                                                            val mergedTags = (state.tags + finalTags).distinct()
                                                            persist(state.copy(tasks = state.tasks + item, tags = mergedTags))
                                                            quickTitle = ""; quickDesc = ""; quickTag = ""
                                                            quickDraftExtra = TaskItem(title = "")
                                                            showQuickAddBar = false
                                                        }
                                                    ) {
                                                        Icon(
                                                            Icons.Default.Send,
                                                            contentDescription = "Add",
                                                            tint = if (canSend) TaktPurple else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Circular Undo button bottom-left (restores completed OR deleted tasks)
                            if ((undoTaskState != null || undoDeletedTasks.isNotEmpty() || undoHabitState != null) && !showQuickAddBar && selectedIds.isEmpty()) {
                                SmallFloatingActionButton(
                                    onClick = {
                                        if (undoDeletedTasks.isNotEmpty()) {
                                            persist(state.copy(tasks = state.tasks + undoDeletedTasks))
                                            undoDeletedTasks = emptyList()
                                        } else if (undoHabitState != null) {
                                            val prevH = undoHabitState
                                            if (prevH != null) {
                                                persist(state.copy(habits = state.habits.map { if (it.id == prevH.id) prevH else it }))
                                                undoHabitState = null
                                            }
                                        } else {
                                            val prev = undoTaskState
                                            if (prev != null) {
                                                persist(state.copy(tasks = state.tasks.map { if (it.id == prev.id) prev else it }))
                                                undoTaskState = null
                                            }
                                        }
                                    },
                                    containerColor = TaktPurple,
                                    contentColor = Color.White,
                                    modifier = Modifier.align(Alignment.BottomStart).padding(16.dp)
                                ) { Icon(Icons.Default.Undo, contentDescription = "Undo") }
                            }

                            if (!showQuickAddBar && selectedIds.isEmpty()) {
                                FloatingActionButton(
                                    onClick = { quickDateIso = if (activeSmartList == SmartListType.TOMORROW) tomorrowIso else todayIso; showQuickAddBar = true },
                                    shape = CircleShape,
                                    containerColor = TaktPurple,
                                    contentColor = Color.White,
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
                                ) { Icon(Icons.Default.Add, contentDescription = "Quick Add") }
                            }
                        }

                        AppTab.WEEK -> WeekCalendarScreen(
                            tasks = state.tasks,
                            settings = state.settings,
                            lists = state.lists,
                            listMetas = state.listMetas,
                            folders = state.folders,
                            onCreateTaskAt = { iso, startMin ->
                                editorTask = TaskItem(title = "", dueDateIso = iso, isAllDay = false, startMinutes = startMin, durationMinutes = 60) to true
                            },
                            onCreateTaskWithRange = { iso, startMin, durMin ->
                                editorTask = TaskItem(title = "", dueDateIso = iso, isAllDay = false, startMinutes = startMin, durationMinutes = durMin) to true
                            },
                            onUpdateTask = { upd ->
                                val exists = state.tasks.any { it.id == upd.id }
                                val nextTasks = if (exists) state.tasks.map { if (it.id == upd.id) upd else it } else state.tasks + upd
                                persist(state.copy(tasks = nextTasks))
                            },
                            onToggleTaskDetached = { target, occIso ->
                                persist(state.copy(tasks = TaktDates.completeTaskListDetached(state.tasks, target.id, occIso)))
                            },
                            onDeleteTask = { del -> persist(state.copy(tasks = state.tasks.filterNot { it.id == del.id })) },
                            onDuplicateTask = { src ->
                                persist(state.copy(tasks = state.tasks + src.copy(id = java.util.UUID.randomUUID().toString())))
                            },
                            onEditTask = { t -> editorTask = t to false }
                        )

                        AppTab.HABITS -> HabitsScreen(
                            habits = state.habits,
                            settings = state.settings,
                            onToggleHabitDate = { hid, iso ->
                                persist(state.copy(habits = state.habits.map { h ->
                                    if (h.id == hid) {
                                        val next = if (iso in h.completedDates) h.completedDates - iso else h.completedDates + iso
                                        h.copy(completedDates = next)
                                    } else h
                                }))
                            },
                            onSkipHabitDate = { hid, iso ->
                                persist(state.copy(habits = state.habits.map { h ->
                                    if (h.id == hid) {
                                        val next = if (iso in h.skippedDates) h.skippedDates - iso else h.skippedDates + iso
                                        h.copy(skippedDates = next)
                                    } else h
                                }))
                            },
                            onAddHabitLog = { hid, entry ->
                                persist(state.copy(habits = state.habits.map { h ->
                                    if (h.id == hid) h.copy(logs = h.logs + entry) else h
                                }))
                            },
                            onSaveHabit = { saved ->
                                val exists = state.habits.any { it.id == saved.id }
                                val next = if (exists) state.habits.map { if (it.id == saved.id) saved else it } else state.habits + saved
                                persist(state.copy(habits = next))
                            },
                            onDeleteHabit = { hid -> persist(state.copy(habits = state.habits.filterNot { it.id == hid })) },
                            onExportCsvNow = {
                                val file = repo.exportHabitLogsCsv(state)
                                shareTextFile(ctx, file, "text/csv", "Takt Habit Logs CSV")
                            },
                            onToggleAutoCsv = { enabled ->
                                persist(state.copy(settings = state.settings.copy(autoWeeklyHabitCsv = enabled)))
                                HabitCsvWorker.schedule(ctx, enabled)
                            }
                        )

                        AppTab.MATRIX -> MatrixScreen(
                            tasks = state.tasks,
                            settings = state.settings,
                            onToggleTask = { t ->
                                persist(state.copy(tasks = TaktDates.completeTaskListDetached(state.tasks, t.id, todayIso)))
                            },
                            onMoveToQuadrant = { t, q ->
                                val syncedPrio = TaktPrioritySync.quadrantToPriority(q)
                                persist(state.copy(tasks = state.tasks.map { if (it.id == t.id) it.copy(quadrant = q, priority = syncedPrio) else it }))
                            },
                            onQuickAddInQuadrant = { title, q ->
                                val t = TaskItem(
                                    title = title,
                                    quadrant = q,
                                    priority = TaktPrioritySync.quadrantToPriority(q),
                                    dueDateIso = "",
                                    isAllDay = true
                                )
                                persist(state.copy(tasks = state.tasks + t))
                            },
                            onEditTask = { t -> editorTask = t to false },
                            onDeleteTasks = { delIds ->
                                persist(state.copy(tasks = state.tasks.filterNot { it.id in delIds }))
                            }
                        )

                        AppTab.FOCUS -> FocusScreen(
                            tasks = state.tasks,
                            habits = state.habits,
                            timers = state.focusTimers,
                            focusSessions = state.focusSessions,
                            focusMinutesToday = state.focusMinutesToday,
                            settings = state.settings,
                            linkedTaskInitial = focusLinkedTask,
                            onClearLinkedInitial = { focusLinkedTask = null },
                            onAddTimer = { preset -> persist(state.copy(focusTimers = state.focusTimers + preset)) },
                            onUpdateTimer = { preset ->
                                persist(state.copy(focusTimers = state.focusTimers.map { if (it.id == preset.id) preset else it }))
                            },
                            onDeleteTimer = { timerId ->
                                persist(state.copy(focusTimers = state.focusTimers.filterNot { it.id == timerId }))
                            },
                            onAddFocusSession = { rec ->
                                val updTasks = if (rec.linkedTaskId != null) {
                                    state.tasks.map { if (it.id == rec.linkedTaskId) it.copy(focusedMinutes = it.focusedMinutes + rec.durationMinutes) else it }
                                } else state.tasks
                                val addToday = if (rec.dateIso == TaktDates.todayIso()) rec.durationMinutes else 0
                                persist(state.copy(
                                    tasks = updTasks,
                                    focusSessions = state.focusSessions + rec,
                                    focusMinutesToday = state.focusMinutesToday + addToday
                                ))
                            },
                            onUpdateFocusSession = { rec ->
                                val old = state.focusSessions.find { it.id == rec.id }
                                val oldToday = if (old?.dateIso == TaktDates.todayIso()) old.durationMinutes else 0
                                val newToday = if (rec.dateIso == TaktDates.todayIso()) rec.durationMinutes else 0
                                val deltaToday = (newToday - oldToday)
                                persist(state.copy(
                                    focusSessions = state.focusSessions.map { if (it.id == rec.id) rec else it },
                                    focusMinutesToday = (state.focusMinutesToday + deltaToday).coerceAtLeast(0)
                                ))
                            },
                            onDeleteFocusSession = { recId ->
                                val old = state.focusSessions.find { it.id == recId }
                                val subToday = if (old?.dateIso == TaktDates.todayIso()) old.durationMinutes else 0
                                persist(state.copy(
                                    focusSessions = state.focusSessions.filterNot { it.id == recId },
                                    focusMinutesToday = (state.focusMinutesToday - subToday).coerceAtLeast(0)
                                ))
                            },
                            onUpdateSettings = { s -> persist(state.copy(settings = s)) },
                            onSessionFinished = { mins, taskId, note ->
                                val cal = java.util.Calendar.getInstance()
                                val nowMin = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
                                val startMin = (nowMin - mins).coerceIn(0, 1439)
                                val matchedTask = taskId?.let { id -> state.tasks.find { it.id == id } }
                                val rec = FocusSessionRecord(
                                    label = matchedTask?.title ?: "Focus",
                                    dateIso = TaktDates.todayIso(),
                                    startMinutes = startMin,
                                    durationMinutes = mins,
                                    pomoCount = 1,
                                    note = note,
                                    linkedTaskId = taskId
                                )
                                val updTasks = if (taskId != null) {
                                    state.tasks.map { if (it.id == taskId) it.copy(focusedMinutes = it.focusedMinutes + mins) else it }
                                } else state.tasks
                                persist(state.copy(
                                    tasks = updTasks,
                                    focusSessions = state.focusSessions + rec,
                                    focusMinutesToday = state.focusMinutesToday + mins
                                ))
                            }
                        )
                    }
                }
            }
        }

        // More Bottom Sheet (clean: NO Edit button, NO Global Search row)
        if (showMoreSheet) {
            ModalBottomSheet(onDismissRequest = { showMoreSheet = false }) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (isAr) "المزيد" else "More",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.fillMaxWidth()
                    )
                    overflowTabs.forEach { tab ->
                        ListItem(
                            headlineContent = { Text(if (isAr) tab.labelAr else tab.labelEn) },
                            modifier = Modifier.clickable { currentTab = tab; showMoreSheet = false }
                        )
                    }
                    ListItem(
                        headlineContent = { Text(if (isAr) "الإعدادات" else "Settings") },
                        leadingContent = { Icon(Icons.Default.Settings, null) },
                        modifier = Modifier.clickable { showMoreSheet = false; showSettings = true }
                    )
                    Spacer(Modifier.height(14.dp))
                }
            }
        }

        // Full-Screen Borderless Task Editor (always hydrate latest task state by id to prevent stale edits)
        editorTask?.let { (draft, isNew) ->
            val freshDraft = if (!isNew) state.tasks.find { it.id == draft.id } ?: draft else draft
            val parentTitle = freshDraft.parentTaskId?.let { pid -> state.tasks.find { it.id == pid }?.title }
            TaskEditorSheet(
                initial = freshDraft,
                allLists = state.lists,
                allTags = state.tags,
                settings = state.settings,
                isNew = isNew,
                onAddList = { ln -> if (ln !in state.lists) persist(state.copy(lists = state.lists + ln)) },
                onAddTag = { tg -> if (tg !in state.tags) persist(state.copy(tags = state.tags + tg)) },
                onSave = { saved ->
                    val cur = latestState
                    val clean = saved.copy(description = saved.description.replace("\u200B", ""))
                    val exists = cur.tasks.any { it.id == clean.id }
                    val next = if (exists) cur.tasks.map { if (it.id == clean.id) clean else it } else cur.tasks + clean
                    persist(cur.copy(tasks = next, tags = (cur.tags + clean.tags).distinct()))
                },
                onDelete = { del -> persist(state.copy(tasks = state.tasks.filterNot { it.id == del.id })) },
                onDuplicate = { src -> persist(state.copy(tasks = state.tasks + src.copy(id = java.util.UUID.randomUUID().toString()))) },
                onStartFocus = { t -> focusLinkedTask = t; currentTab = AppTab.FOCUS },
                onMoveTo = { t -> moveTargetTask = t },
                parentTaskTitle = parentTitle,
                onDetachComplete = { target, dateIso ->
                    val replaced = state.tasks.map { if (it.id == target.id) target else it }
                    persist(state.copy(tasks = TaktDates.completeTaskListDetached(replaced, target.id, dateIso, forceDone = true)))
                },
                onDismiss = { editorTask = null }
            )
        }

        moveTargetTask?.let { t ->
            MoveToListDialog(
                lists = state.lists,
                isAr = isAr,
                onAddList = { ln -> if (ln !in state.lists) persist(state.copy(lists = state.lists + ln)) },
                onSelectList = { target ->
                    persist(state.copy(tasks = state.tasks.map { if (it.id == t.id) it.copy(listName = target) else it }))
                    moveTargetTask = null
                },
                onDismiss = { moveTargetTask = null }
            )
        }

        if (showSettings) {
            SettingsDialog(
                state = state,
                cloudSession = cloudSession,
                cloudBusy = cloudBusy,
                cloudStatusMsg = cloudStatusMsg,
                cloudStatusIsError = cloudStatusIsError,
                onUpdateSettings = { persist(state.copy(settings = it)) },
                onUpdateUser = { persist(state.copy(user = it)) },
                onExportJson = { sharePlainText(ctx, "Takt Backup JSON", repo.exportJson(state)) },
                onImportJson = { raw ->
                    val mergedRes = repo.importJsonMerged(state, raw)
                    if (mergedRes != null) {
                        state = mergedRes.state
                        syncRevision++
                        onStateSaved()
                        if (isAr) {
                            "تم الدمج بنجاح (+${mergedRes.addedTasks} مهمة، +${mergedRes.addedHabits} عادة، +${mergedRes.addedLists} قائمة، +${mergedRes.addedTags} وسم)"
                        } else {
                            "Merged (+${mergedRes.addedTasks} tasks, +${mergedRes.addedHabits} habits, +${mergedRes.addedLists} lists, +${mergedRes.addedTags} tags)"
                        }
                    } else null
                },
                onGoogleSignIn = {
                    if (supabase != null) {
                        val launched = supabase.launchGoogleSignIn(ctx)
                        if (!launched) {
                            cloudStatusIsError = true
                            cloudStatusMsg = if (isAr) "تعذر فتح المتصفح لتسجيل الدخول" else "Could not open browser for sign-in"
                        }
                    }
                },
                onGoogleSignOut = {
                    if (supabase != null) {
                        scope.launch {
                            cloudBusy = true
                            runCatching {
                                supabase.uploadBackup(repo.exportJson(state))
                            }
                            val prevTasks = state.tasks
                            val prevHabits = state.habits
                            TaskReminderScheduler.syncTasks(ctx, prevTasks, emptyList())
                            TaskReminderScheduler.syncHabits(ctx, prevHabits, emptyList())
                            supabase.signOut()
                            cloudSession = supabase.loadSession()
                            val keepLang = state.settings.language
                            val keepTheme = state.settings.themeMode
                            repo.clearState()
                            state = TaktState(settings = TaktSettings(language = keepLang, themeMode = keepTheme))
                            showSettings = false
                            onStateSaved()
                            cloudBusy = false
                            cloudStatusIsError = false
                            cloudStatusMsg = ""
                        }
                    }
                },
                onToggleAutoSync = { enabled ->
                    if (supabase != null) {
                        supabase.setAutoSync(enabled)
                        cloudSession = supabase.loadSession()
                    }
                },
                onCloudBackupNow = {
                    if (supabase != null && cloudSession.isSignedIn) {
                        scope.launch {
                            cloudBusy = true
                            cloudStatusMsg = ""
                            val importedCount = syncInboxFromSupabase(notifyOnSuccess = false)
                            val payload = repo.exportJson(latestState)
                            when (val res = supabase.uploadBackup(payload)) {
                                is CloudResult.Ok -> {
                                    cloudSession = supabase.loadSession()
                                    cloudStatusIsError = false
                                    cloudStatusMsg = if (isAr) {
                                        if (importedCount > 0) "تم استيراد $importedCount مهمة وحفظ النسخة في السحابة" else "تم حفظ النسخة في السحابة بنجاح"
                                    } else {
                                        if (importedCount > 0) "Imported $importedCount task(s) & backed up" else "Cloud backup saved"
                                    }
                                }
                                is CloudResult.Err -> {
                                    cloudStatusIsError = true
                                    cloudStatusMsg = res.message
                                }
                            }
                            cloudBusy = false
                        }
                    }
                },
                onCloudRestoreMerge = {
                    if (supabase != null && cloudSession.isSignedIn) {
                        scope.launch {
                            cloudBusy = true
                            cloudStatusMsg = ""
                            when (val res = supabase.downloadBackup()) {
                                is CloudResult.Ok -> {
                                    val pair = res.value
                                    if (pair == null) {
                                        cloudStatusIsError = false
                                        cloudStatusMsg = if (isAr) "لا توجد نسخة محفوظة في السحابة بعد" else "No cloud backup found yet"
                                    } else {
                                        val mergedRes = repo.importJsonMerged(state, pair.first)
                                        if (mergedRes != null) {
                                            state = mergedRes.state
                                            onStateSaved()
                                            cloudSession = supabase.loadSession()
                                            cloudStatusIsError = false
                                            cloudStatusMsg = if (isAr) {
                                                "تمت الاستعادة والدمج (+${mergedRes.addedTasks} مهمة، +${mergedRes.addedHabits} عادة)"
                                            } else {
                                                "Restored & merged (+${mergedRes.addedTasks} tasks, +${mergedRes.addedHabits} habits)"
                                            }
                                        } else {
                                            cloudStatusIsError = true
                                            cloudStatusMsg = if (isAr) "بيانات النسخة السحابية غير صالحة" else "Invalid cloud backup JSON"
                                        }
                                    }
                                }
                                is CloudResult.Err -> {
                                    cloudStatusIsError = true
                                    cloudStatusMsg = res.message
                                }
                            }
                            syncInboxFromSupabase(notifyOnSuccess = true)
                            cloudBusy = false
                        }
                    }
                },
                onCheckForUpdate = { triggerUpdateCheck(manual = true) },
                onDismiss = { showSettings = false }
            )
        }

        availableUpdate?.let { upd ->
            AppUpdateDialog(
                update = upd,
                isAr = isAr,
                onDismiss = { availableUpdate = null }
            )
        }

        if (showSearch) {
            GlobalSearchDialog(
                state = state,
                onPickTask = { editorTask = it to false },
                onPickList = { activeListFilter = it; activeSmartList = null; currentTab = AppTab.TASKS },
                onPickTag = { activeTagFilter = it; activeSmartList = null; currentTab = AppTab.TASKS },
                onSaveAsFilter = { kw ->
                    persist(state.copy(filters = state.filters + FilterMeta(name = kw, keyword = kw)))
                },
                onDismiss = { showSearch = false }
            )
        }

        if (showAddListDialog) {
            val editMeta = editingListName?.let { nm -> state.listMetas.find { it.name == nm } }
            var ln by remember(editingListName) { mutableStateOf(editingListName ?: "") }
            var icon by remember(editingListName) { mutableStateOf(editMeta?.icon ?: "📋") }
            var colorHex by remember(editingListName) { mutableStateOf(editMeta?.colorHex ?: "#7C3AED") }
            var viewType by remember(editingListName) { mutableStateOf(editMeta?.viewType ?: "List") }
            var folderName by remember(editingListName) { mutableStateOf(editMeta?.folderName ?: "") }
            var showMore by remember { mutableStateOf(false) }
            val listColors = listOf("#7C3AED", "#6366F1", "#EC4899", "#10B981", "#F59E0B", "#EF4444", "#06B6D4", "#8B5CF6")

            Dialog(
                onDismissRequest = { showAddListDialog = false; editingListName = null },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .imePadding()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { showAddListDialog = false; editingListName = null }) {
                                Icon(Icons.Default.Close, null)
                            }
                            Text(
                                if (editingListName == null) (if (isAr) "إضافة قائمة" else "Add List") else (if (isAr) "تعديل القائمة" else "Edit List"),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                val trimmed = ln.trim()
                                if (trimmed.isNotBlank()) {
                                    val newMeta = ListMeta(
                                        name = trimmed,
                                        icon = icon,
                                        colorHex = colorHex,
                                        folderName = folderName.trim(),
                                        pinned = editMeta?.pinned ?: false,
                                        viewType = viewType
                                    )
                                    if (editingListName == null) {
                                        if (trimmed !in state.lists) {
                                            persist(state.copy(lists = state.lists + trimmed, listMetas = state.listMetas + newMeta))
                                        }
                                    } else {
                                        val oldName = editingListName ?: trimmed
                                        val updLists = state.lists.map { if (it == oldName) trimmed else it }
                                        val updMetas = state.listMetas.filterNot { it.name == oldName || it.name == trimmed } + newMeta
                                        val updTasks = state.tasks.map { if (it.listName == oldName) it.copy(listName = trimmed) else it }
                                        persist(state.copy(lists = updLists, listMetas = updMetas, tasks = updTasks))
                                    }
                                    showAddListDialog = false
                                    editingListName = null
                                }
                            }) {
                                Icon(Icons.Default.Check, null, tint = TaktPurple)
                            }
                        }

                        var showEmojiPickerModal by remember { mutableStateOf(false) }
                        if (showEmojiPickerModal) {
                            TaktEmojiPickerDialog(
                                isAr = isAr,
                                defaultEmoji = "📋",
                                onPick = { icon = it },
                                onDismiss = { showEmojiPickerModal = false }
                            )
                        }

                        // Name + directly clickable Icon square (opens full Emoji Picker!)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(
                                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
                                    .background(runCatching { parseHexColor(colorHex) }.getOrDefault(TaktPurple).copy(alpha = 0.22f))
                                    .border(1.dp, TaktPurpleGlow.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                    .clickable { showEmojiPickerModal = true },
                                contentAlignment = Alignment.Center
                            ) { Text(icon, fontSize = 22.sp) }
                            OutlinedTextField(
                                value = ln,
                                onValueChange = { ln = it },
                                placeholder = { Text(if (isAr) "اسم القائمة" else "List name") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // List Color
                        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(if (isAr) "لون القائمة" else "List Color", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    listColors.forEach { hx ->
                                        val c = runCatching { parseHexColor(hx) }.getOrDefault(TaktPurple)
                                        Box(
                                            modifier = Modifier.size(28.dp).clip(CircleShape).background(c)
                                                .border(if (colorHex == hx) 2.5.dp else 0.dp, if (colorHex == hx) Color.White else Color.Transparent, CircleShape)
                                                .clickable { colorHex = hx }
                                        )
                                    }
                                }
                            }
                        }

                        // View Type
                        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(if (isAr) "نمط العرض" else "View Type", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("List", "Kanban", "Timeline").forEach { vt ->
                                        val sel = viewType == vt
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (sel) TaktPurple.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                            modifier = Modifier.weight(1f)
                                                .border(if (sel) 1.5.dp else 0.dp, if (sel) TaktPurple else Color.Transparent, RoundedCornerShape(12.dp))
                                                .clickable { viewType = vt }
                                        ) {
                                            Text(
                                                vt,
                                                fontSize = 13.sp,
                                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                                color = if (sel) TaktPurpleGlow else MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(vertical = 12.dp).wrapContentWidth(Alignment.CenterHorizontally)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Collapsible More section
                        TextButton(onClick = { showMore = !showMore }) {
                            Text(if (isAr) (if (showMore) "أقل ▴" else "المزيد ▾") else (if (showMore) "Less ▴" else "More ▾"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (showMore) {
                            var folderExpanded by remember { mutableStateOf(false) }
                            Box(modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = { folderExpanded = true },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Default.Folder, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        folderName.ifBlank { if (isAr) "بدون مجلد" else "No Folder" },
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(Icons.Default.ExpandMore, null)
                                }
                                DropdownMenu(expanded = folderExpanded, onDismissRequest = { folderExpanded = false }) {
                                    DropdownMenuItem(
                                        text = { Text(if (isAr) "بدون مجلد" else "None") },
                                        onClick = { folderName = ""; folderExpanded = false }
                                    )
                                    state.folders.forEach { fl ->
                                        DropdownMenuItem(
                                            text = { Text(fl.name) },
                                            onClick = { folderName = fl.name; folderExpanded = false }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showViewDialog) {
            AlertDialog(
                onDismissRequest = { showViewDialog = false },
                title = { Text(if (isAr) "خيارات العرض" else "View Options", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (isAr) "إظهار التفاصيل" else "Show Details", modifier = Modifier.weight(1f))
                            Switch(checked = showDetails, onCheckedChange = { showDetails = it })
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (isAr) "إظهار المكتملة" else "Show Completed", modifier = Modifier.weight(1f))
                            Switch(checked = showCompleted, onCheckedChange = { showCompleted = it; if (it) collapsedSections = collapsedSections - "COMPLETED" })
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (activeSmartList == SmartListType.TODAY) {
                                    if (isAr) "تجميع حسب الأولوية (للقوائم الأخرى)" else "Group by Priority (other lists)"
                                } else {
                                    if (isAr) "تجميع حسب الأولوية" else "Group by Priority"
                                },
                                color = if (activeSmartList == SmartListType.TODAY) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(checked = groupByPriority, onCheckedChange = { groupByPriority = it }, enabled = activeSmartList != SmartListType.TODAY)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (isAr) "ترتيب حسب الأولوية" else "Sort by Priority", modifier = Modifier.weight(1f))
                            Switch(checked = sortByPriority, onCheckedChange = { sortByPriority = it })
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = { showViewDialog = false }, colors = ButtonDefaults.buttonColors(containerColor = TaktPurple)) { Text(if (isAr) "تم" else "Done") }
                }
            )
        }

        if (showAddFilterDialog) {
            var fn by remember { mutableStateOf("") }
            var kw by remember { mutableStateOf("") }
            var fList by remember { mutableStateOf("") }
            var fTag by remember { mutableStateOf("") }
            var fDate by remember { mutableStateOf("") }
            var fPriority by remember { mutableStateOf<TaskPriority?>(null) }
            val previewCount = remember(state.tasks, kw, fList, fTag, fDate, fPriority, todayIso) {
                state.tasks.count { t ->
                    !TaktDates.isTaskDoneOnDate(t, todayIso) && !t.wontDo &&
                        (fList.isBlank() || t.listName == fList) &&
                        (fTag.isBlank() || fTag in t.tags) &&
                        (fPriority == null || t.priority == fPriority) &&
                        (kw.isBlank() || t.title.contains(kw, ignoreCase = true) || t.description.contains(kw, ignoreCase = true)) &&
                        when (fDate) {
                            "Today" -> TaktDates.taskOccursOnDate(t, todayIso)
                            "Overdue" -> TaktDates.isTaskOverdue(t, todayIso)
                            "Next7" -> next7Set.any { d -> TaktDates.taskOccursOnDate(t, d) }
                            "NoDate" -> t.dueDateIso.isBlank()
                            else -> true
                        }
                }
            }

            Dialog(
                onDismissRequest = { showAddFilterDialog = false },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .imePadding()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { showAddFilterDialog = false }) { Icon(Icons.Default.Close, null) }
                            Text(if (isAr) "إضافة فلتر" else "Add Filter", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            TextButton(onClick = {
                                if (fn.isNotBlank()) {
                                    persist(state.copy(
                                        filters = state.filters + FilterMeta(
                                            name = fn.trim(),
                                            listName = fList,
                                            tagName = fTag,
                                            priority = fPriority,
                                            keyword = kw.trim(),
                                            dateFilter = fDate
                                        )
                                    ))
                                    showAddFilterDialog = false
                                }
                            }) { Icon(Icons.Default.Check, null, tint = TaktPurple) }
                        }

                        OutlinedTextField(value = fn, onValueChange = { fn = it }, label = { Text(if (isAr) "اسم الفلتر" else "Filter Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = kw, onValueChange = { kw = it }, label = { Text(if (isAr) "تتضمن كلمة" else "Include keyword") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                        Text(if (isAr) "القائمة" else "List", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(selected = fList.isBlank(), onClick = { fList = "" }, label = { Text(if (isAr) "الكل" else "All") })
                            state.lists.forEach { ln ->
                                FilterChip(selected = fList == ln, onClick = { fList = ln }, label = { Text(ln) })
                            }
                        }

                        if (state.tags.isNotEmpty()) {
                            Text(if (isAr) "الوسم" else "Tag", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(selected = fTag.isBlank(), onClick = { fTag = "" }, label = { Text(if (isAr) "الكل" else "All") })
                                state.tags.forEach { tg ->
                                    FilterChip(selected = fTag == tg, onClick = { fTag = tg }, label = { Text("#$tg") })
                                }
                            }
                        }

                        Text(if (isAr) "التاريخ" else "Date", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("" to "All", "Today" to "Today", "Next7" to "Next 7 Days", "Overdue" to "Overdue", "NoDate" to "No Date").forEach { (k, lbl) ->
                                FilterChip(selected = fDate == k, onClick = { fDate = k }, label = { Text(lbl) })
                            }
                        }

                        Text(if (isAr) "الأولوية" else "Priority", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(selected = fPriority == null, onClick = { fPriority = null }, label = { Text(if (isAr) "الكل" else "All") })
                            TaskPriority.values().forEach { pr ->
                                FilterChip(selected = fPriority == pr, onClick = { fPriority = pr }, label = { Text(pr.labelEn) })
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Surface(shape = RoundedCornerShape(14.dp), color = TaktPurple.copy(alpha = 0.14f), modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = if (isAr) "معاينة: $previewCount مهمة مطابقة" else "Preview: $previewCount matching tasks",
                                color = TaktPurpleGlow,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
            }
        }

        // Full-screen Add / Edit Tag Dialog (with duplicate validation & Parent Tag)
        if (showAddFolderDialog) {
            var fn by remember(editingFolderName) { mutableStateOf(editingFolderName ?: "") }
            AlertDialog(
                onDismissRequest = { showAddFolderDialog = false; editingFolderName = null },
                title = {
                    Text(if (editingFolderName == null) (if (isAr) "إضافة مجلد" else "Add Folder") else (if (isAr) "إعادة تسمية المجلد" else "Rename Folder"))
                },
                text = {
                    OutlinedTextField(
                        value = fn,
                        onValueChange = { fn = it },
                        label = { Text(if (isAr) "اسم المجلد" else "Folder name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = TaktPurple),
                        onClick = {
                            val trimmed = fn.trim()
                            if (trimmed.isNotBlank()) {
                                if (editingFolderName == null) {
                                    if (state.folders.none { it.name.equals(trimmed, ignoreCase = true) }) {
                                        persist(state.copy(folders = state.folders + FolderMeta(name = trimmed)))
                                    }
                                } else {
                                    val old = editingFolderName ?: trimmed
                                    persist(state.copy(
                                        folders = state.folders.map { if (it.name == old) it.copy(name = trimmed) else it },
                                        listMetas = state.listMetas.map { if (it.folderName == old) it.copy(folderName = trimmed) else it }
                                    ))
                                }
                            }
                            showAddFolderDialog = false
                            editingFolderName = null
                        }
                    ) { Text(if (editingFolderName == null) (if (isAr) "إضافة" else "Add") else (if (isAr) "حفظ" else "Save")) }
                },
                dismissButton = {
                    TextButton(onClick = { showAddFolderDialog = false; editingFolderName = null }) {
                        Text(if (isAr) "إلغاء" else "Cancel")
                    }
                }
            )
        }

        // TickTick-style Bottom-Anchored Reminder Card (in-place Snooze grid + Purple Complete)
        reminderPopupTask?.let { rTask ->
            var showSnoozeGrid by remember(rTask.id) { mutableStateOf(false) }
            val is24hRem = is24HourEffective(ctx, state.settings.timeFormat)
            val timeRangeStr = rTask.startMinutes?.let { sm ->
                val endM = (sm + rTask.durationMinutes) % 1440
                "${TaktDates.formatMinutes(sm, is24hRem)} - ${TaktDates.formatMinutes(endM, is24hRem)}"
            } ?: ""
            val dateStr = if (rTask.dueDateIso.isNotBlank()) TaktDates.friendlyDateLabel(TaktDates.effectiveDueDateIso(rTask, todayIso), isAr) else ""

            Dialog(
                onDismissRequest = { reminderPopupTask = null },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable { reminderPopupTask = null }
                        .padding(horizontal = 12.dp, vertical = 18.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = Color(0xFF1C1728),
                        tonalElevation = 8.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = false) {}
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            if (!showSnoozeGrid) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        listOf(dateStr, timeRangeStr).filter { it.isNotBlank() }.joinToString(", "),
                                        color = TaktPurpleGlow,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(rTask.listName, color = Color.LightGray, fontSize = 12.sp)
                                    Spacer(Modifier.width(8.dp))
                                    IconButton(
                                        onClick = {
                                            focusLinkedTask = rTask
                                            currentTab = AppTab.FOCUS
                                            reminderPopupTask = null
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) { Icon(Icons.Default.Timer, null, tint = Color.LightGray, modifier = Modifier.size(18.dp)) }
                                    IconButton(
                                        onClick = { reminderPopupTask = null },
                                        modifier = Modifier.size(28.dp)
                                    ) { Icon(Icons.Default.Close, null, tint = Color.LightGray, modifier = Modifier.size(18.dp)) }
                                }
                                Text(rTask.title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = { showSnoozeGrid = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2D2640)),
                                        modifier = Modifier.weight(1f).height(46.dp),
                                        shape = RoundedCornerShape(14.dp)
                                    ) { Text(if (isAr) "تأجيل" else "Snooze", color = Color.White) }
                                    Button(
                                        onClick = {
                                            persist(state.copy(tasks = TaktDates.completeTaskListDetached(state.tasks, rTask.id, todayIso, forceDone = true)))
                                            reminderPopupTask = null
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = TaktPurple),
                                        modifier = Modifier.weight(1f).height(46.dp),
                                        shape = RoundedCornerShape(14.dp)
                                    ) { Text(if (isAr) "إتمام" else "Complete", color = Color.White) }
                                }
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { showSnoozeGrid = false }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Default.ArrowBack, null, tint = Color.White)
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (isAr) "تأجيل التذكير" else "Snooze", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                }
                                val snoozeOpts = listOf(
                                    "15m" to 15L,
                                    "30m" to 30L,
                                    "1h" to 60L,
                                    "3h" to 180L,
                                    "Tomorrow" to 1440L,
                                    "Next 2d" to 2880L
                                )
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    snoozeOpts.take(3).forEach { (lbl, mins) ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = Color(0xFF2D2640),
                                            modifier = Modifier.weight(1f).clickable {
                                                TaskReminderScheduler.scheduleAt(ctx, rTask.id, rTask.title, System.currentTimeMillis() + mins * 60_000L)
                                                reminderPopupTask = null
                                            }
                                        ) {
                                            Text(lbl, color = TaktPurpleGlow, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 12.dp).wrapContentWidth(Alignment.CenterHorizontally))
                                        }
                                    }
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    snoozeOpts.drop(3).forEach { (lbl, mins) ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = Color(0xFF2D2640),
                                            modifier = Modifier.weight(1f).clickable {
                                                TaskReminderScheduler.scheduleAt(ctx, rTask.id, rTask.title, System.currentTimeMillis() + mins * 60_000L)
                                                reminderPopupTask = null
                                            }
                                        ) {
                                            Text(lbl, color = TaktPurpleGlow, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 12.dp).wrapContentWidth(Alignment.CenterHorizontally))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showAddTagDialog) {
            val editMeta = editingTagName?.let { nm -> state.tagMetas.find { it.name == nm } }
            var tagName by remember(editingTagName) { mutableStateOf(editingTagName ?: "") }
            var tagColor by remember(editingTagName) { mutableStateOf(editMeta?.colorHex ?: "#A78BFA") }
            var parentTag by remember(editingTagName) { mutableStateOf(editMeta?.parentTag ?: "") }
            val trimmedTag = tagName.trim()
            val isDuplicate = trimmedTag.isNotBlank() && trimmedTag != editingTagName && state.tags.any { it.equals(trimmedTag, ignoreCase = true) }
            val tagColors = listOf("#A78BFA", "#7C3AED", "#EC4899", "#10B981", "#F59E0B", "#EF4444", "#06B6D4", "#6366F1")

            Dialog(
                onDismissRequest = { showAddTagDialog = false; editingTagName = null },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .imePadding()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { showAddTagDialog = false; editingTagName = null }) { Icon(Icons.Default.Close, null) }
                            Text(
                                if (editingTagName == null) (if (isAr) "إضافة وسم" else "Add Tag") else (if (isAr) "تعديل الوسم" else "Edit Tag"),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                enabled = trimmedTag.isNotBlank() && !isDuplicate,
                                onClick = {
                                    val meta = TagMeta(name = trimmedTag, colorHex = tagColor, pinned = editMeta?.pinned ?: false, parentTag = parentTag)
                                    if (editingTagName == null) {
                                        persist(state.copy(tags = state.tags + trimmedTag, tagMetas = state.tagMetas + meta))
                                    } else {
                                        val old = editingTagName ?: trimmedTag
                                        persist(state.copy(
                                            tags = state.tags.map { if (it == old) trimmedTag else it },
                                            tagMetas = state.tagMetas.filterNot { it.name == old || it.name == trimmedTag } + meta,
                                            tasks = state.tasks.map { t -> t.copy(tags = t.tags.map { if (it == old) trimmedTag else it }) }
                                        ))
                                    }
                                    showAddTagDialog = false
                                    editingTagName = null
                                }
                            ) { Icon(Icons.Default.Check, null, tint = if (trimmedTag.isNotBlank() && !isDuplicate) TaktPurple else Color.Gray) }
                        }

                        OutlinedTextField(
                            value = tagName,
                            onValueChange = { tagName = it },
                            label = { Text(if (isAr) "اسم الوسم" else "Tag name") },
                            isError = isDuplicate,
                            supportingText = {
                                if (isDuplicate) Text(if (isAr) "هذا الوسم موجود مسبقاً" else "This tag name already exists")
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(if (isAr) "اللون" else "Color", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    tagColors.forEach { hx ->
                                        val c = runCatching { parseHexColor(hx) }.getOrDefault(TaktPurpleGlow)
                                        Box(
                                            modifier = Modifier.size(28.dp).clip(CircleShape).background(c)
                                                .border(if (tagColor == hx) 2.5.dp else 0.dp, if (tagColor == hx) Color.White else Color.Transparent, CircleShape)
                                                .clickable { tagColor = hx }
                                        )
                                    }
                                }
                            }
                        }

                        val parentCandidates = state.tags.filter { it != editingTagName && it != trimmedTag }
                        if (parentCandidates.isNotEmpty()) {
                            Text(if (isAr) "الوسم الأب" else "Parent Tag", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(selected = parentTag.isBlank(), onClick = { parentTag = "" }, label = { Text(if (isAr) "بدون" else "None") })
                                parentCandidates.forEach { pt ->
                                    FilterChip(selected = parentTag == pt, onClick = { parentTag = pt }, label = { Text("#$pt") })
                                }
                            }
                        }
                    }
                }
            }
        }

    // --- Quick-Add Date | Duration Sheet ---
    if (showQuickDateSheet) {
        val is24h = state.settings.timeFormat == TimeFormatMode.H24 ||
            (state.settings.timeFormat == TimeFormatMode.SYSTEM && android.text.format.DateFormat.is24HourFormat(ctx))
        DateDurationSheet(
            task = quickDraftExtra.copy(dueDateIso = quickDateIso),
            settings = state.settings,
            is24h = is24h,
            onApply = { updated ->
                quickDateIso = updated.dueDateIso.ifBlank { todayIso }
                quickDraftExtra = updated
                showQuickDateSheet = false
            },
            onDismiss = { showQuickDateSheet = false }
        )
    }

    // --- Multi-Select Date Shortcut Dialog ---
    if (showMultiDateDialog) {
        val nextMonIso = remember {
            val c = TaktDates.todayCalendar()
            val dow = c.get(Calendar.DAY_OF_WEEK)
            val delta = ((Calendar.MONDAY - dow + 7) % 7).let { if (it == 0) 7 else it }
            TaktDates.offsetFromTodayIso(delta)
        }
        val anyRecurring = remember(selectedIds, state.tasks) {
            state.tasks.any { it.id in selectedIds && it.repeatRule != RepeatRule.NONE }
        }
        AlertDialog(
            onDismissRequest = { showMultiDateDialog = false },
            title = { Text(if (isAr) "تاريخ سريع" else "Quick Dates") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        listOf(
                            Triple("Today", Icons.Default.Today, todayIso),
                            Triple("Tomorrow", Icons.Default.WbSunny, tomorrowIso),
                            Triple("Next Mon", Icons.Default.DateRange, nextMonIso)
                        ).forEach { (lbl, icon, targetIso) ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        persist(state.copy(tasks = state.tasks.map { if (it.id in selectedIds) it.copy(dueDateIso = targetIso) else it }))
                                        selectedIds = emptySet()
                                        showMultiDateDialog = false
                                    }
                                    .padding(vertical = 8.dp)
                            ) {
                                Icon(icon, null, tint = TaktPurpleGlow, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.height(4.dp))
                                Text(lbl, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    showMultiDateDialog = false
                                    showBulkPickDateSheet = true
                                }
                                .padding(vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.CalendarMonth, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.height(4.dp))
                            Text("Pick Date", fontSize = 11.sp)
                        }
                        if (anyRecurring) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        persist(state.copy(tasks = state.tasks.map { t ->
                                            if (t.id in selectedIds && t.repeatRule != RepeatRule.NONE) {
                                                val base = TaktDates.fromIso(t.dueDateIso) ?: TaktDates.todayCalendar()
                                                base.add(Calendar.DAY_OF_MONTH, 1)
                                                t.copy(dueDateIso = TaktDates.toIso(base))
                                            } else t
                                        }))
                                        selectedIds = emptySet()
                                        showMultiDateDialog = false
                                    }
                                    .padding(vertical = 8.dp)
                            ) {
                                Icon(Icons.Default.SkipNext, null, tint = TaktPurpleGlow, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.height(4.dp))
                                Text("Skip Next", fontSize = 11.sp)
                            }
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    persist(state.copy(tasks = state.tasks.map { if (it.id in selectedIds) it.copy(dueDateIso = "", startMinutes = null, isAllDay = true) else it }))
                                    selectedIds = emptySet()
                                    showMultiDateDialog = false
                                }
                                .padding(vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.EventBusy, null, tint = Color(0xFFEF4444), modifier = Modifier.size(22.dp))
                            Spacer(Modifier.height(4.dp))
                            Text("Clear", fontSize = 11.sp, color = Color(0xFFEF4444))
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                        AssistChip(
                            onClick = {
                                persist(state.copy(tasks = state.tasks.map { t ->
                                    if (t.id in selectedIds && t.startMinutes != null) {
                                        t.copy(startMinutes = (t.startMinutes + 60).coerceAtMost(1425))
                                    } else t
                                }))
                                selectedIds = emptySet()
                                showMultiDateDialog = false
                            },
                            label = { Text("+1h", fontSize = 11.sp) }
                        )
                        AssistChip(
                            onClick = {
                                persist(state.copy(tasks = state.tasks.map { t ->
                                    if (t.id in selectedIds) {
                                        val c = TaktDates.fromIso(t.dueDateIso) ?: TaktDates.todayCalendar()
                                        c.add(Calendar.DAY_OF_MONTH, 1)
                                        t.copy(dueDateIso = TaktDates.toIso(c))
                                    } else t
                                }))
                                selectedIds = emptySet()
                                showMultiDateDialog = false
                            },
                            label = { Text("+1d", fontSize = 11.sp) }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMultiDateDialog = false }) { Text("CLOSE") }
            }
        )
    }

    if (showBulkPickDateSheet) {
        val sampleTask = remember(selectedIds, state.tasks) {
            state.tasks.firstOrNull { it.id in selectedIds } ?: TaskItem(title = "", dueDateIso = todayIso)
        }
        DateDurationSheet(
            task = sampleTask,
            settings = state.settings,
            is24h = is24HourEffective(ctx, state.settings.timeFormat),
            onApply = { upd ->
                persist(state.copy(tasks = state.tasks.map {
                    if (it.id in selectedIds) it.copy(
                        dueDateIso = upd.dueDateIso,
                        endDateIso = upd.endDateIso,
                        isAllDay = upd.isAllDay,
                        startMinutes = upd.startMinutes,
                        durationMinutes = upd.durationMinutes,
                        reminder = upd.reminder,
                        repeatRule = upd.repeatRule
                    ) else it
                }))
                selectedIds = emptySet()
                showBulkPickDateSheet = false
            },
            onDismiss = { showBulkPickDateSheet = false }
        )
    }

    // --- Link Parent Task Dialog ---
    if (showMultiLinkParentDialog) {
        val candidates = remember(state.tasks, selectedIds) {
            state.tasks.filter { it.id !in selectedIds && !it.completed && !it.wontDo }
        }
        AlertDialog(
            onDismissRequest = { showMultiLinkParentDialog = false },
            title = { Text(if (isAr) "ربط بمهمة رئيسية" else "Link Parent Task") },
            text = {
                Column(modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    if (candidates.isEmpty()) {
                        Text(if (isAr) "لا توجد مهام أخرى متاحة للربط" else "No other active tasks available.", fontSize = 13.sp)
                    } else {
                        candidates.forEach { pt ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        persist(state.copy(tasks = state.tasks.map {
                                            if (it.id in selectedIds) it.copy(parentTaskId = pt.id) else it
                                        }))
                                        selectedIds = emptySet()
                                        showMultiLinkParentDialog = false
                                    }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.AccountTree, null, tint = TaktPurpleGlow, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(pt.title, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMultiLinkParentDialog = false }) { Text("CANCEL") }
            }
        )
    }

    // --- Upgraded Multi-Select "Move to" Sheet (Search + Collapsible Folders + Checkmark + Add List) ---
    if (showBulkMoveSheet) {
        var moveQuery by remember { mutableStateOf("") }
        var newListText by remember { mutableStateOf("") }
        var addingList by remember { mutableStateOf(false) }
        var expandedFolders by remember { mutableStateOf(state.folders.map { it.name }.toSet()) }
        val currentListName = remember(selectedIds, state.tasks) {
            state.tasks.firstOrNull { it.id in selectedIds }?.listName ?: ""
        }
        val allListNames = remember(state.lists, state.tasks) {
            (listOf("Inbox") + state.lists + state.tasks.map { it.listName }).distinct()
        }
        val q = moveQuery.trim().lowercase()
        val matchedLists = remember(allListNames, q) {
            if (q.isEmpty()) allListNames else allListNames.filter { it.lowercase().contains(q) }
        }
        AlertDialog(
            onDismissRequest = { showBulkMoveSheet = false },
            title = { Text(if (isAr) "نقل إلى" else "Move to") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 380.dp)) {
                    OutlinedTextField(
                        value = moveQuery,
                        onValueChange = { moveQuery = it },
                        placeholder = { Text(if (isAr) "بحث..." else "Search") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Default.Search, null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Column(modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                        val folderNamesWithLists = state.folders.map { it.name }.toSet()
                        val groupedListNames = state.listMetas.filter { it.folderName.isNotBlank() && it.folderName in folderNamesWithLists }.map { it.name }.toSet()
                        state.folders.forEach { folder ->
                            val kids = matchedLists.filter { ln -> state.listMetas.firstOrNull { it.name == ln }?.folderName == folder.name }
                            if (kids.isNotEmpty()) {
                                val isExp = folder.name in expandedFolders
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            expandedFolders = if (isExp) expandedFolders - folder.name else expandedFolders + folder.name
                                        }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Folder, null, tint = TaktPurpleGlow, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(folder.name, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                    Icon(if (isExp) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, modifier = Modifier.size(18.dp))
                                }
                                if (isExp) {
                                    kids.forEach { ln ->
                                        val ic = state.listMetas.firstOrNull { it.name == ln }?.icon ?: "📋"
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    persist(state.copy(tasks = state.tasks.map { if (it.id in selectedIds) it.copy(listName = ln) else it }))
                                                    selectedIds = emptySet()
                                                    showBulkMoveSheet = false
                                                }
                                                .padding(start = 24.dp, top = 7.dp, bottom = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("$ic  $ln", modifier = Modifier.weight(1f))
                                            if (ln == currentListName) {
                                                Icon(Icons.Default.Check, null, tint = TaktPurpleGlow, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        matchedLists.filter { it !in groupedListNames }.forEach { ln ->
                            val ic = state.listMetas.firstOrNull { it.name == ln }?.icon ?: if (ln == "Inbox") "📥" else "📋"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        persist(state.copy(tasks = state.tasks.map { if (it.id in selectedIds) it.copy(listName = ln) else it }))
                                        selectedIds = emptySet()
                                        showBulkMoveSheet = false
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("$ic  $ln", modifier = Modifier.weight(1f))
                                if (ln == currentListName) {
                                    Icon(Icons.Default.Check, null, tint = TaktPurpleGlow, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    if (addingList) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = newListText,
                                onValueChange = { newListText = it },
                                placeholder = { Text("List name") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                val nm = newListText.trim()
                                if (nm.isNotEmpty() && nm !in state.lists) {
                                    persist(state.copy(lists = state.lists + nm))
                                    newListText = ""
                                    addingList = false
                                }
                            }) { Text("ADD", color = TaktPurpleGlow, fontWeight = FontWeight.Bold) }
                        }
                    } else {
                        TextButton(onClick = { addingList = true }) {
                            Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp), tint = TaktPurpleGlow)
                            Spacer(Modifier.width(4.dp))
                            Text(if (isAr) "إضافة قائمة" else "Add List", color = TaktPurpleGlow, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBulkMoveSheet = false }) { Text("CLOSE") }
            }
        )
    }

    // --- Multi-Select Move to Section Dialog ---
    if (showMultiSectionDialog) {
        AlertDialog(
            onDismissRequest = { showMultiSectionDialog = false },
            title = { Text("Move to Another Section") },
            text = {
                Column {
                    listOf("Overdue" to TaktDates.offsetFromTodayIso(-1), "Today" to todayIso).forEach { (lbl, iso) ->
                        TextButton(
                            onClick = {
                                persist(state.copy(tasks = state.tasks.map { if (it.id in selectedIds) it.copy(dueDateIso = iso) else it }))
                                selectedIds = emptySet()
                                showMultiSectionDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(lbl, modifier = Modifier.fillMaxWidth()) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showMultiSectionDialog = false }) { Text("CANCEL") } }
        )
    }

    // --- Multi-Select Priority Dialog ---
    if (showMultiPriorityDialog) {
        AlertDialog(
            onDismissRequest = { showMultiPriorityDialog = false },
            title = { Text("Priority") },
            text = {
                Column {
                    listOf(
                        TaskPriority.HIGH to "High Priority",
                        TaskPriority.MEDIUM to "Medium Priority",
                        TaskPriority.LOW to "Low Priority",
                        TaskPriority.NONE to "No Priority"
                    ).forEach { (pr, lbl) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    persist(state.copy(tasks = state.tasks.map {
                                        if (it.id in selectedIds) it.copy(priority = pr, quadrant = TaktPrioritySync.priorityToQuadrant(pr)) else it
                                    }))
                                    selectedIds = emptySet()
                                    showMultiPriorityDialog = false
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Flag, null, tint = priorityColor(pr))
                            Spacer(Modifier.width(12.dp))
                            Text(lbl)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showMultiPriorityDialog = false }) { Text("CANCEL") } }
        )
    }

    // --- Multi-Select Tags Dialog ---
    if (showMultiTagsDialog) {
        var newTagInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showMultiTagsDialog = false },
            title = { Text("Add Tag") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newTagInput,
                        onValueChange = { newTagInput = it },
                        placeholder = { Text("Input a tag") },
                        singleLine = true
                    )
                    state.tags.forEach { tg ->
                        TextButton(
                            onClick = {
                                persist(state.copy(tasks = state.tasks.map {
                                    if (it.id in selectedIds) it.copy(tags = (it.tags + tg).distinct()) else it
                                }))
                                selectedIds = emptySet()
                                showMultiTagsDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("#$tg", modifier = Modifier.fillMaxWidth()) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val tg = newTagInput.trim().removePrefix("#")
                    if (tg.isNotBlank()) {
                        persist(state.copy(
                            tasks = state.tasks.map { if (it.id in selectedIds) it.copy(tags = (it.tags + tg).distinct()) else it },
                            tags = (state.tags + tg).distinct()
                        ))
                    }
                    selectedIds = emptySet()
                    showMultiTagsDialog = false
                }) { Text("OK", color = TaktPurpleGlow, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showMultiTagsDialog = false }) { Text("CANCEL") } }
        )
    }
    }
}
