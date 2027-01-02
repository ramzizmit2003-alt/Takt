package com.nexohub.takt.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class TaktRepository(private val context: Context) {
    private val prefs = context.getSharedPreferences("takt_prefs_v2", Context.MODE_PRIVATE)

    fun loadState(): TaktState {
        val raw = prefs.getString("state_json", null) ?: return TaktState()
        val parsed = runCatching { parseState(JSONObject(raw)) }.getOrDefault(TaktState())
        val healed = parsed.tasks.map { t ->
            if (t.repeatRule != RepeatRule.NONE && t.completed) t.copy(completed = false) else t
        }
        val hasUpperHealth = parsed.lists.any { it.equals("Health", ignoreCase = true) && it != "Health" }
        val hasHealthTasks = healed.any { it.listName == "Health" }
        val cleanedLists = if (hasUpperHealth && !hasHealthTasks) parsed.lists.filterNot { it == "Health" } else parsed.lists
        val cleanedMetas = if (hasUpperHealth && !hasHealthTasks) parsed.listMetas.filterNot { it.name == "Health" } else parsed.listMetas
        return if (healed != parsed.tasks || cleanedLists != parsed.lists || cleanedMetas != parsed.listMetas) {
            parsed.copy(tasks = healed, lists = cleanedLists, listMetas = cleanedMetas)
        } else parsed
    }

    fun saveState(state: TaktState) {
        val json = serializeState(state).toString()
        prefs.edit().putString("state_json", json).apply()
    }

    fun clearState() {
        prefs.edit().remove("state_json").apply()
    }

    fun exportJson(state: TaktState): String = serializeState(state).toString(2)

    data class MergeImportResult(
        val state: TaktState,
        val addedTasks: Int,
        val addedHabits: Int,
        val addedLists: Int,
        val addedTags: Int
    )

    fun mergeStates(local: TaktState, incoming: TaktState): MergeImportResult {
        val taskMap = linkedMapOf<String, TaskItem>()
        local.tasks.forEach { taskMap[it.id] = it }
        var addedTasks = 0
        incoming.tasks.forEach { inc ->
            val existing = taskMap[inc.id]
            if (existing == null) {
                taskMap[inc.id] = inc
                addedTasks++
            } else {
                val keepExistingSubs = inc.subtasks.isEmpty() && existing.subtasks.isNotEmpty()
                val keepExistingDesc = inc.description.isBlank() && existing.description.isNotBlank()
                taskMap[inc.id] = inc.copy(
                    description = if (keepExistingDesc) existing.description else inc.description,
                    isChecklistMode = if (keepExistingSubs) existing.isChecklistMode else (inc.isChecklistMode || existing.isChecklistMode),
                    subtasks = if (keepExistingSubs) existing.subtasks else inc.subtasks,
                    tags = (existing.tags + inc.tags).distinct(),
                    completedDates = (existing.completedDates + inc.completedDates).distinct(),
                    excludedDates = (existing.excludedDates + inc.excludedDates).distinct(),
                    subtaskDoneDates = (existing.subtaskDoneDates.keys + inc.subtaskDoneDates.keys).associateWith { sid ->
                        ((existing.subtaskDoneDates[sid] ?: emptyList()) + (inc.subtaskDoneDates[sid] ?: emptyList())).distinct()
                    },
                    completed = existing.completed || inc.completed,
                    focusedMinutes = maxOf(existing.focusedMinutes, inc.focusedMinutes)
                )
            }
        }

        val mergedLists = (local.lists + incoming.lists).distinct()
        val addedLists = mergedLists.size - local.lists.distinct().size

        val listMetaMap = linkedMapOf<String, ListMeta>()
        local.listMetas.forEach { listMetaMap[it.name] = it }
        incoming.listMetas.forEach { if (!listMetaMap.containsKey(it.name)) listMetaMap[it.name] = it }

        val folderMap = linkedMapOf<String, FolderMeta>()
        local.folders.forEach { folderMap[it.name] = it }
        incoming.folders.forEach { if (!folderMap.containsKey(it.name)) folderMap[it.name] = it }

        val mergedTags = (local.tags + incoming.tags).distinct()
        val addedTags = mergedTags.size - local.tags.distinct().size

        val tagMetaMap = linkedMapOf<String, TagMeta>()
        local.tagMetas.forEach { tagMetaMap[it.name] = it }
        incoming.tagMetas.forEach { if (!tagMetaMap.containsKey(it.name)) tagMetaMap[it.name] = it }

        val filterMap = linkedMapOf<String, FilterMeta>()
        local.filters.forEach { filterMap[it.id] = it }
        incoming.filters.forEach { if (!filterMap.containsKey(it.id)) filterMap[it.id] = it }

        val habitMap = linkedMapOf<String, HabitItem>()
        local.habits.forEach { habitMap[it.id] = it }
        var addedHabits = 0
        incoming.habits.forEach { inc ->
            val existing = habitMap[inc.id]
            if (existing == null) {
                habitMap[inc.id] = inc
                addedHabits++
            } else {
                val logMap = linkedMapOf<String, HabitLogEntry>()
                existing.logs.forEach { logMap[it.dateIso] = it }
                inc.logs.forEach { if (!logMap.containsKey(it.dateIso)) logMap[it.dateIso] = it }
                habitMap[inc.id] = existing.copy(
                    completedDates = (existing.completedDates + inc.completedDates).distinct(),
                    logs = logMap.values.toList()
                )
            }
        }

        val timerMap = linkedMapOf<String, FocusTimerPreset>()
        local.focusTimers.forEach { timerMap[it.id] = it }
        incoming.focusTimers.forEach { if (!timerMap.containsKey(it.id)) timerMap[it.id] = it }

        val sessionMap = linkedMapOf<String, FocusSessionRecord>()
        local.focusSessions.forEach { sessionMap[it.id] = it }
        incoming.focusSessions.forEach { if (!sessionMap.containsKey(it.id)) sessionMap[it.id] = it }

        val merged = local.copy(
            tasks = taskMap.values.toList(),
            lists = mergedLists,
            listMetas = listMetaMap.values.toList(),
            folders = folderMap.values.toList(),
            tags = mergedTags,
            tagMetas = tagMetaMap.values.toList(),
            filters = filterMap.values.toList(),
            habits = habitMap.values.toList(),
            focusTimers = timerMap.values.toList(),
            focusSessions = sessionMap.values.toList(),
            focusMinutesToday = maxOf(local.focusMinutesToday, incoming.focusMinutesToday),
            user = if (local.user.signedIn) local.user else incoming.user
        )
        return MergeImportResult(merged, addedTasks, addedHabits, addedLists, addedTags)
    }

    fun importJsonMerged(local: TaktState, raw: String): MergeImportResult? {
        return runCatching {
            val parsed = parseState(JSONObject(raw))
            val res = mergeStates(local, parsed)
            saveState(res.state)
            res
        }.getOrNull()
    }

    fun importJson(raw: String): TaktState? = importJsonMerged(loadState(), raw)?.state

    fun exportHabitLogsCsv(state: TaktState): File {
        val sb = StringBuilder()
        sb.append("Date,Habit,Mood(1-5),Note,Completed\n")
        state.habits.forEach { h ->
            val doneSet = h.completedDates.toSet()
            h.logs.forEach { log ->
                val safeHabit = h.name.replace("\"", "\"\"")
                val safeNote = log.note.replace("\"", "\"\"").replace("\n", " ")
                sb.append("${log.dateIso},\"$safeHabit\",${log.mood},\"$safeNote\",${doneSet.contains(log.dateIso)}\n")
            }
        }
        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val file = File(dir, "Takt-HabitLogs-${TaktDates.todayIso()}.csv")
        file.writeText(sb.toString())
        return file
    }

    fun saveWidgetConfig(widgetId: Int, theme: String, opacityPercent: Int, habitId: String) {
        prefs.edit()
            .putString("w_theme_$widgetId", theme)
            .putInt("w_opacity_$widgetId", opacityPercent.coerceIn(0, 100))
            .putString("w_habit_$widgetId", habitId)
            .apply()
    }

    fun getWidgetTheme(widgetId: Int): String = prefs.getString("w_theme_$widgetId", "Dark") ?: "Dark"
    fun getWidgetOpacity(widgetId: Int): Int = prefs.getInt("w_opacity_$widgetId", 90)
    fun getWidgetHabitId(widgetId: Int): String = prefs.getString("w_habit_$widgetId", "") ?: ""

    fun getWidgetWeekOffset(widgetId: Int): Int = prefs.getInt("w_week_$widgetId", 0)
    fun setWidgetWeekOffset(widgetId: Int, offset: Int) {
        prefs.edit().putInt("w_week_$widgetId", offset).apply()
    }

    private fun serializeState(state: TaktState): JSONObject {
        val root = JSONObject()
        val tasksArr = JSONArray()
        state.tasks.forEach { t ->
            val o = JSONObject()
            o.put("id", t.id)
            o.put("title", t.title)
            o.put("description", t.description)
            o.put("isChecklistMode", t.isChecklistMode)
            o.put("listName", t.listName)
            o.put("priority", t.priority.name)
            o.put("quadrant", t.quadrant.name)
            o.put("completed", t.completed)
            o.put("wontDo", t.wontDo)
            o.put("pinned", t.pinned)
            o.put("dueDateIso", t.dueDateIso)
            o.put("endDateIso", t.endDateIso)
            o.put("isAllDay", t.isAllDay)
            if (t.startMinutes != null) o.put("startMinutes", t.startMinutes)
            o.put("durationMinutes", t.durationMinutes)
            o.put("reminder", t.reminder.name)
            o.put("constantReminder", t.constantReminder)
            o.put("repeatRule", t.repeatRule.name)
            o.put("repeatInterval", t.repeatInterval)
            o.put("repeatUnit", t.repeatUnit)
            o.put("repeatType", t.repeatType)
            o.put("repeatMonthMode", t.repeatMonthMode)
            o.put("repeatMonthDays", JSONArray(t.repeatMonthDays))
            o.put("skipWeekends", t.skipWeekends)
            o.put("repeatDays", JSONArray(t.repeatDays))
            o.put("repeatEndIso", t.repeatEndIso)
            o.put("repeatEndCount", t.repeatEndCount)
            o.put("excludedDates", JSONArray(t.excludedDates))
            o.put("completedDates", JSONArray(t.completedDates))
            if (t.subtaskDoneDates.isNotEmpty()) {
                val sddObj = JSONObject()
                t.subtaskDoneDates.forEach { (sid, dates) ->
                    if (dates.isNotEmpty()) sddObj.put(sid, JSONArray(dates.distinct()))
                }
                o.put("subtaskDoneDates", sddObj)
            }
            o.put("tags", JSONArray(t.tags))
            o.put("focusedMinutes", t.focusedMinutes)
            if (t.parentTaskId != null) o.put("parentTaskId", t.parentTaskId)
            val subArr = JSONArray()
            t.subtasks.forEach { s ->
                val so = JSONObject()
                so.put("id", s.id)
                so.put("title", s.title)
                so.put("completed", s.completed)
                subArr.put(so)
            }
            o.put("subtasks", subArr)
            tasksArr.put(o)
        }
        root.put("tasks", tasksArr)
        root.put("lists", JSONArray(state.lists))
        root.put("tags", JSONArray(state.tags))
        root.put("focusMinutesToday", state.focusMinutesToday)

        val listMetasArr = JSONArray()
        state.listMetas.forEach { m ->
            listMetasArr.put(JSONObject().apply {
                put("name", m.name)
                put("icon", m.icon)
                put("colorHex", m.colorHex)
                put("folderName", m.folderName)
                put("pinned", m.pinned)
                put("viewType", m.viewType)
            })
        }
        root.put("listMetas", listMetasArr)

        val foldersArr = JSONArray()
        state.folders.forEach { f ->
            foldersArr.put(JSONObject().apply {
                put("name", f.name)
                put("pinned", f.pinned)
                put("collapsed", f.collapsed)
            })
        }
        root.put("folders", foldersArr)

        val tagMetasArr = JSONArray()
        state.tagMetas.forEach { tm ->
            tagMetasArr.put(JSONObject().apply {
                put("name", tm.name)
                put("colorHex", tm.colorHex)
                put("pinned", tm.pinned)
                put("parentTag", tm.parentTag)
            })
        }
        root.put("tagMetas", tagMetasArr)

        val filtersArr = JSONArray()
        state.filters.forEach { fl ->
            filtersArr.put(JSONObject().apply {
                put("id", fl.id)
                put("name", fl.name)
                put("listName", fl.listName)
                put("tagName", fl.tagName)
                if (fl.priority != null) put("priority", fl.priority.name)
                put("keyword", fl.keyword)
                put("dateFilter", fl.dateFilter)
            })
        }
        root.put("filters", filtersArr)

        val habitsArr = JSONArray()
        state.habits.forEach { h ->
            val o = JSONObject()
            o.put("id", h.id)
            o.put("name", h.name)
            o.put("icon", h.icon)
            o.put("customImageUri", h.customImageUri)
            o.put("monogramLetter", h.monogramLetter)
            o.put("monogramColorHex", h.monogramColorHex)
            o.put("section", h.section.name)
            o.put("customSectionName", h.customSectionName)
            o.put("frequency", h.frequency.name)
            o.put("weeklyDays", JSONArray(h.weeklyDays))
            o.put("weeklyTargetDays", h.weeklyTargetDays)
            o.put("intervalDays", h.intervalDays)
            o.put("goalAchieveAll", h.goalAchieveAll)
            o.put("goalUnit", h.goalUnit)
            o.put("goalTarget", h.goalTarget)
            o.put("goalCheckMode", h.goalCheckMode)
            o.put("goalRecordStep", h.goalRecordStep)
            o.put("startDateIso", h.startDateIso)
            o.put("goalDays", h.goalDays)
            o.put("reminders", JSONArray(h.reminders))
            o.put("quote", h.quote)
            o.put("autoPopupLog", h.autoPopupLog)
            o.put("completedDates", JSONArray(h.completedDates))
            o.put("skippedDates", JSONArray(h.skippedDates))
            val logsArr = JSONArray()
            h.logs.forEach { log ->
                logsArr.put(JSONObject().apply {
                    put("dateIso", log.dateIso)
                    put("mood", log.mood)
                    put("note", log.note)
                })
            }
            o.put("logs", logsArr)
            habitsArr.put(o)
        }
        root.put("habits", habitsArr)

        val timersArr = JSONArray()
        state.focusTimers.forEach { ft ->
            timersArr.put(JSONObject().apply {
                put("id", ft.id)
                put("name", ft.name)
                put("icon", ft.icon)
                put("monogramLetter", ft.monogramLetter)
                put("monogramColorHex", ft.monogramColorHex)
                put("durationMinutes", ft.durationMinutes)
                if (ft.linkedTaskId != null) put("linkedTaskId", ft.linkedTaskId)
                if (ft.linkedHabitId != null) put("linkedHabitId", ft.linkedHabitId)
            })
        }
        root.put("focusTimers", timersArr)

        val sessionsArr = JSONArray()
        state.focusSessions.forEach { fs ->
            sessionsArr.put(JSONObject().apply {
                put("id", fs.id)
                if (fs.timerId != null) put("timerId", fs.timerId)
                put("label", fs.label)
                put("dateIso", fs.dateIso)
                put("startMinutes", fs.startMinutes)
                put("durationMinutes", fs.durationMinutes)
                put("pomoCount", fs.pomoCount)
                put("note", fs.note)
                if (fs.linkedTaskId != null) put("linkedTaskId", fs.linkedTaskId)
                if (fs.linkedHabitId != null) put("linkedHabitId", fs.linkedHabitId)
            })
        }
        root.put("focusSessions", sessionsArr)

        val s = state.settings
        root.put("settings", JSONObject().apply {
            put("language", s.language)
            put("themeMode", s.themeMode.name)
            put("soundTone", s.soundTone.name)
            put("timeFormat", s.timeFormat.name)
            put("startDayOfWeek", s.startDayOfWeek)
            put("showWeekNumbers", s.showWeekNumbers)
            put("countdownMode", s.countdownMode)
            put("fontSizeScale", s.fontSizeScale.toDouble())
            put("showSidebarCount", s.showSidebarCount)
            put("hideNote", s.hideNote)
            put("strikethroughCompleted", s.strikethroughCompleted)
            put("maxTabs", s.maxTabs)
            put("visibleTabs", JSONArray(s.visibleTabs.map { it.name }))
            put("tabOrder", JSONArray(s.tabOrder.map { it.name }))
            put("dailyNotificationEnabled", s.dailyNotificationEnabled)
            put("dailyNotificationTime", s.dailyNotificationTime)
            put("reminderStickStatusBar", s.reminderStickStatusBar)
            put("constantReminderEnabled", s.constantReminderEnabled)
            put("appHaptics", s.appHaptics)
            put("pomoDurationMinutes", s.pomoDurationMinutes)
            put("shortBreakMinutes", s.shortBreakMinutes)
            put("longBreakMinutes", s.longBreakMinutes)
            put("pomosPerLongBreak", s.pomosPerLongBreak)
            put("autoStartPomo", s.autoStartPomo)
            put("autoFullScreenFocus", s.autoFullScreenFocus)
            put("antiBurnInFocus", s.antiBurnInFocus)
            put("autoWeeklyHabitCsv", s.autoWeeklyHabitCsv)
            put("swipeLeftAction", s.swipeLeftAction)
            put("swipeRightAction", s.swipeRightAction)
            put("customRingtoneUri", s.customRingtoneUri)
            put("customRingtoneName", s.customRingtoneName)
            put("supabaseUrl", s.supabaseUrl)
            put("supabaseAnonKey", s.supabaseAnonKey)
        })

        root.put("user", JSONObject().apply {
            put("signedIn", state.user.signedIn)
            put("displayName", state.user.displayName)
            put("email", state.user.email)
            put("photoUrl", state.user.photoUrl)
        })
        return root
    }

    private fun parseState(root: JSONObject): TaktState {
        val tasks = mutableListOf<TaskItem>()
        val ta = root.optJSONArray("tasks") ?: JSONArray()
        for (i in 0 until ta.length()) {
            val o = ta.optJSONObject(i) ?: continue
            val subs = mutableListOf<SubtaskItem>()
            val sa = o.optJSONArray("subtasks") ?: JSONArray()
            for (j in 0 until sa.length()) {
                val so = sa.optJSONObject(j) ?: continue
                subs.add(SubtaskItem(so.optString("id"), so.optString("title"), so.optBoolean("completed", false)))
            }
            val startMin = if (o.has("startMinutes") && !o.isNull("startMinutes")) o.optInt("startMinutes") else null
            tasks.add(
                TaskItem(
                    id = o.optString("id"),
                    title = o.optString("title"),
                    description = o.optString("description", ""),
                    isChecklistMode = o.optBoolean("isChecklistMode", false),
                    listName = o.optString("listName", "Inbox"),
                    priority = safeEnum(o.optString("priority"), TaskPriority.NONE),
                    quadrant = safeEnum(o.optString("quadrant"), Quadrant.DO_FIRST),
                    completed = o.optBoolean("completed", false),
                    wontDo = o.optBoolean("wontDo", false),
                    pinned = o.optBoolean("pinned", false),
                    dueDateIso = o.optString("dueDateIso", ""),
                    endDateIso = o.optString("endDateIso", ""),
                    isAllDay = o.optBoolean("isAllDay", startMin == null),
                    startMinutes = startMin,
                    durationMinutes = o.optInt("durationMinutes", 60).coerceAtLeast(15),
                    reminder = safeEnum(o.optString("reminder"), ReminderOption.ON_TIME),
                    constantReminder = o.optBoolean("constantReminder", false),
                    repeatRule = safeEnum(o.optString("repeatRule"), RepeatRule.NONE),
                    repeatInterval = o.optInt("repeatInterval", 1).coerceAtLeast(1),
                    repeatUnit = o.optString("repeatUnit", "WEEK"),
                    repeatType = o.optString("repeatType", "DUE"),
                    repeatMonthMode = o.optString("repeatMonthMode", "EACH"),
                    repeatMonthDays = readIntList(o.optJSONArray("repeatMonthDays")),
                    skipWeekends = o.optBoolean("skipWeekends", false),
                    repeatDays = readIntList(o.optJSONArray("repeatDays")),
                    repeatEndIso = o.optString("repeatEndIso", ""),
                    repeatEndCount = o.optInt("repeatEndCount", 0),
                    excludedDates = readStringList(o.optJSONArray("excludedDates")),
                    completedDates = readStringList(o.optJSONArray("completedDates")),
                    subtaskDoneDates = o.optJSONObject("subtaskDoneDates")?.let { sddObj ->
                        val map = linkedMapOf<String, List<String>>()
                        val keys = sddObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            map[k] = readStringList(sddObj.optJSONArray(k))
                        }
                        map
                    } ?: emptyMap(),
                    tags = readStringList(o.optJSONArray("tags")),
                    subtasks = subs,
                    focusedMinutes = o.optInt("focusedMinutes", 0),
                    parentTaskId = if (o.has("parentTaskId") && !o.isNull("parentTaskId")) o.optString("parentTaskId") else null
                )
            )
        }

        val lists = readStringList(root.optJSONArray("lists")).ifEmpty {
            listOf("Inbox", "Work", "Personal", "Learning", "Health")
        }
        val tags = readStringList(root.optJSONArray("tags"))

        val listMetas = mutableListOf<ListMeta>()
        val lma = root.optJSONArray("listMetas") ?: JSONArray()
        for (i in 0 until lma.length()) {
            val o = lma.optJSONObject(i) ?: continue
            listMetas.add(ListMeta(o.optString("name"), o.optString("icon", "📋"), o.optString("colorHex", "#7C3AED"), o.optString("folderName", ""), o.optBoolean("pinned", false), o.optString("viewType", "List").ifBlank { "List" }))
        }

        val folders = mutableListOf<FolderMeta>()
        val fa = root.optJSONArray("folders") ?: JSONArray()
        for (i in 0 until fa.length()) {
            val o = fa.optJSONObject(i) ?: continue
            folders.add(FolderMeta(o.optString("name"), o.optBoolean("pinned", false), o.optBoolean("collapsed", false)))
        }

        val tagMetas = mutableListOf<TagMeta>()
        val tma = root.optJSONArray("tagMetas") ?: JSONArray()
        for (i in 0 until tma.length()) {
            val o = tma.optJSONObject(i) ?: continue
            tagMetas.add(TagMeta(o.optString("name"), o.optString("colorHex", "#A78BFA"), o.optBoolean("pinned", false), o.optString("parentTag", "")))
        }

        val filters = mutableListOf<FilterMeta>()
        val fla = root.optJSONArray("filters") ?: JSONArray()
        for (i in 0 until fla.length()) {
            val o = fla.optJSONObject(i) ?: continue
            val prStr = o.optString("priority", "")
            val pr = if (prStr.isNotBlank()) runCatching { TaskPriority.valueOf(prStr) }.getOrNull() else null
            filters.add(FilterMeta(o.optString("id"), o.optString("name"), o.optString("listName", ""), o.optString("tagName", ""), pr, o.optString("keyword", ""), o.optString("dateFilter", "")))
        }

        val habits = mutableListOf<HabitItem>()
        val ha = root.optJSONArray("habits") ?: JSONArray()
        for (i in 0 until ha.length()) {
            val o = ha.optJSONObject(i) ?: continue
            val logs = mutableListOf<HabitLogEntry>()
            val la = o.optJSONArray("logs") ?: JSONArray()
            for (j in 0 until la.length()) {
                val lo = la.optJSONObject(j) ?: continue
                logs.add(HabitLogEntry(lo.optString("dateIso"), lo.optInt("mood", 3), lo.optString("note", "")))
            }
            habits.add(
                HabitItem(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    icon = o.optString("icon", "⭐"),
                    customImageUri = o.optString("customImageUri", ""),
                    monogramLetter = o.optString("monogramLetter", ""),
                    monogramColorHex = o.optString("monogramColorHex", "#7C3AED"),
                    section = safeEnum(o.optString("section"), HabitSection.OTHERS),
                    customSectionName = o.optString("customSectionName", ""),
                    frequency = safeEnum(o.optString("frequency"), HabitFrequency.DAILY),
                    weeklyDays = readIntList(o.optJSONArray("weeklyDays")).ifEmpty { listOf(1, 2, 3, 4, 5, 6, 7) },
                    weeklyTargetDays = o.optInt("weeklyTargetDays", 3).coerceIn(1, 6),
                    intervalDays = o.optInt("intervalDays", 2).coerceAtLeast(1),
                    goalAchieveAll = o.optBoolean("goalAchieveAll", true),
                    goalUnit = o.optString("goalUnit", "Count"),
                    goalTarget = o.optInt("goalTarget", 1).coerceAtLeast(1),
                    goalCheckMode = o.optString("goalCheckMode", "Auto"),
                    goalRecordStep = o.optInt("goalRecordStep", 1).coerceAtLeast(1),
                    startDateIso = o.optString("startDateIso", ""),
                    goalDays = o.optInt("goalDays", 0),
                    reminders = readStringList(o.optJSONArray("reminders")),
                    quote = o.optString("quote", ""),
                    autoPopupLog = o.optBoolean("autoPopupLog", true),
                    completedDates = readStringList(o.optJSONArray("completedDates")),
                    skippedDates = readStringList(o.optJSONArray("skippedDates")),
                    logs = logs
                )
            )
        }

        val timers = mutableListOf<FocusTimerPreset>()
        val fta = root.optJSONArray("focusTimers") ?: JSONArray()
        for (i in 0 until fta.length()) {
            val o = fta.optJSONObject(i) ?: continue
            timers.add(
                FocusTimerPreset(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    icon = o.optString("icon", "🍅"),
                    monogramLetter = o.optString("monogramLetter", ""),
                    monogramColorHex = o.optString("monogramColorHex", "#7C3AED").ifBlank { "#7C3AED" },
                    durationMinutes = o.optInt("durationMinutes", 25).coerceAtLeast(1),
                    linkedTaskId = if (o.has("linkedTaskId") && !o.isNull("linkedTaskId")) o.optString("linkedTaskId") else null,
                    linkedHabitId = if (o.has("linkedHabitId") && !o.isNull("linkedHabitId")) o.optString("linkedHabitId") else null
                )
            )
        }

        val focusSessions = mutableListOf<FocusSessionRecord>()
        val fsa = root.optJSONArray("focusSessions") ?: JSONArray()
        for (i in 0 until fsa.length()) {
            val o = fsa.optJSONObject(i) ?: continue
            focusSessions.add(
                FocusSessionRecord(
                    id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                    timerId = if (o.has("timerId") && !o.isNull("timerId")) o.optString("timerId") else null,
                    label = o.optString("label", "Focus").ifBlank { "Focus" },
                    dateIso = o.optString("dateIso", TaktDates.todayIso()).ifBlank { TaktDates.todayIso() },
                    startMinutes = o.optInt("startMinutes", 9 * 60).coerceIn(0, 1439),
                    durationMinutes = o.optInt("durationMinutes", 25).coerceIn(1, 1440),
                    pomoCount = o.optInt("pomoCount", 1).coerceIn(1, 50),
                    note = o.optString("note", ""),
                    linkedTaskId = if (o.has("linkedTaskId") && !o.isNull("linkedTaskId")) o.optString("linkedTaskId") else null,
                    linkedHabitId = if (o.has("linkedHabitId") && !o.isNull("linkedHabitId")) o.optString("linkedHabitId") else null
                )
            )
        }

        val so = root.optJSONObject("settings") ?: JSONObject()
        val visRaw = readStringList(so.optJSONArray("visibleTabs"))
            .mapNotNull { runCatching { AppTab.valueOf(it) }.getOrNull() }
            .ifEmpty { AppTab.values().toList() }
        val ordRaw = readStringList(so.optJSONArray("tabOrder"))
            .mapNotNull { runCatching { AppTab.valueOf(it) }.getOrNull() }
            .distinct()
            .let { existing -> existing + AppTab.values().filterNot { it in existing } }

        val settings = TaktSettings(
            language = so.optString("language", "en").ifBlank { "en" },
            themeMode = safeEnum(so.optString("themeMode"), ThemeMode.SYSTEM),
            soundTone = safeEnum(so.optString("soundTone"), SoundTone.PURPLE_CHIME),
            timeFormat = safeEnum(so.optString("timeFormat"), TimeFormatMode.SYSTEM),
            startDayOfWeek = so.optInt("startDayOfWeek", java.util.Calendar.SUNDAY),
            showWeekNumbers = so.optBoolean("showWeekNumbers", true),
            countdownMode = so.optBoolean("countdownMode", false),
            fontSizeScale = so.optDouble("fontSizeScale", 1.0).toFloat().coerceIn(0.85f, 1.3f),
            showSidebarCount = so.optBoolean("showSidebarCount", true),
            hideNote = so.optBoolean("hideNote", false),
            strikethroughCompleted = so.optBoolean("strikethroughCompleted", true),
            maxTabs = so.optInt("maxTabs", 5).coerceIn(4, 5),
            visibleTabs = visRaw,
            tabOrder = ordRaw,
            dailyNotificationEnabled = so.optBoolean("dailyNotificationEnabled", false),
            dailyNotificationTime = so.optString("dailyNotificationTime", "09:00"),
            reminderStickStatusBar = so.optBoolean("reminderStickStatusBar", false),
            constantReminderEnabled = so.optBoolean("constantReminderEnabled", false),
            appHaptics = so.optBoolean("appHaptics", true),
            pomoDurationMinutes = so.optInt("pomoDurationMinutes", 25).coerceIn(1, 180),
            shortBreakMinutes = so.optInt("shortBreakMinutes", 5).coerceIn(1, 60),
            longBreakMinutes = so.optInt("longBreakMinutes", 15).coerceIn(1, 60),
            pomosPerLongBreak = so.optInt("pomosPerLongBreak", 4).coerceIn(1, 10),
            autoStartPomo = so.optBoolean("autoStartPomo", false),
            autoFullScreenFocus = so.optBoolean("autoFullScreenFocus", false),
            antiBurnInFocus = so.optBoolean("antiBurnInFocus", true),
            autoWeeklyHabitCsv = so.optBoolean("autoWeeklyHabitCsv", true),
            swipeLeftAction = so.optString("swipeLeftAction", "Delete"),
            swipeRightAction = so.optString("swipeRightAction", "Complete"),
            customRingtoneUri = so.optString("customRingtoneUri", ""),
            customRingtoneName = so.optString("customRingtoneName", ""),
            supabaseUrl = so.optString("supabaseUrl", ""),
            supabaseAnonKey = so.optString("supabaseAnonKey", "")
        )

        val uo = root.optJSONObject("user") ?: JSONObject()
        val user = UserProfile(
            signedIn = uo.optBoolean("signedIn", false),
            displayName = uo.optString("displayName", ""),
            email = uo.optString("email", ""),
            photoUrl = uo.optString("photoUrl", "")
        )

        return TaktState(
            tasks = tasks,
            lists = lists,
            listMetas = listMetas.ifEmpty {
                listOf(
                    ListMeta(name = "Inbox", icon = "📥", colorHex = "#7C3AED"),
                    ListMeta(name = "Work", icon = "💼", colorHex = "#6366F1"),
                    ListMeta(name = "Personal", icon = "🏠", colorHex = "#EC4899"),
                    ListMeta(name = "Learning", icon = "📚", colorHex = "#F59E0B"),
                    ListMeta(name = "Health", icon = "💪", colorHex = "#10B981")
                )
            },
            folders = folders,
            tags = tags,
            tagMetas = tagMetas,
            filters = filters,
            habits = habits,
            focusTimers = timers,
            focusSessions = focusSessions,
            focusMinutesToday = root.optInt("focusMinutesToday", 0),
            settings = settings,
            user = user
        )
    }

    private fun readStringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val out = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val v = arr.optString(i)
            if (v.isNotBlank()) out.add(v)
        }
        return out
    }

    private fun readIntList(arr: JSONArray?): List<Int> {
        if (arr == null) return emptyList()
        val out = mutableListOf<Int>()
        for (i in 0 until arr.length()) out.add(arr.optInt(i))
        return out
    }

    private inline fun <reified T : Enum<T>> safeEnum(name: String, fallback: T): T {
        return runCatching { enumValueOf<T>(name) }.getOrDefault(fallback)
    }
}
