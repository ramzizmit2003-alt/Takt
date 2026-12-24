package com.nexohub.takt.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class TaktRepository(context: Context) {
    private val prefs = context.getSharedPreferences("takt_prefs_v2", Context.MODE_PRIVATE)

    fun loadState(): TaktState {
        val raw = prefs.getString("state_json", null) ?: return TaktState()
        return runCatching { parseState(JSONObject(raw)) }.getOrDefault(TaktState())
    }

    fun saveState(state: TaktState) {
        val json = serializeState(state).toString()
        prefs.edit().putString("state_json", json).apply()
    }

    private fun serializeState(state: TaktState): JSONObject {
        val root = JSONObject()
        val tasksArr = JSONArray()
        state.tasks.forEach { t ->
            val obj = JSONObject()
            obj.put("id", t.id)
            obj.put("title", t.title)
            obj.put("description", t.description)
            obj.put("isChecklistMode", t.isChecklistMode)
            obj.put("listName", t.listName)
            obj.put("priority", t.priority.name)
            obj.put("quadrant", t.quadrant.name)
            obj.put("completed", t.completed)
            obj.put("dueDateIso", t.dueDateIso)
            if (t.startMinutes != null) obj.put("startMinutes", t.startMinutes)
            obj.put("durationMinutes", t.durationMinutes)
            obj.put("repeatRule", t.repeatRule.name)
            obj.put("repeatDays", JSONArray(t.repeatDays))
            obj.put("tags", JSONArray(t.tags))
            if (t.parentTaskId != null) obj.put("parentTaskId", t.parentTaskId)
            val subArr = JSONArray()
            t.subtasks.forEach { s ->
                val so = JSONObject()
                so.put("id", s.id)
                so.put("title", s.title)
                so.put("completed", s.completed)
                subArr.put(so)
            }
            obj.put("subtasks", subArr)
            tasksArr.put(obj)
        }
        root.put("tasks", tasksArr)
        root.put("lists", JSONArray(state.lists))
        root.put("tags", JSONArray(state.tags))

        val habitsArr = JSONArray()
        state.habits.forEach { h ->
            val obj = JSONObject()
            obj.put("id", h.id)
            obj.put("name", h.name)
            obj.put("icon", h.icon)
            obj.put("section", h.section.name)
            obj.put("frequency", h.frequency.name)
            obj.put("weeklyDays", JSONArray(h.weeklyDays))
            obj.put("intervalDays", h.intervalDays)
            obj.put("goalDays", h.goalDays)
            obj.put("reminders", JSONArray(h.reminders))
            obj.put("quote", h.quote)
            obj.put("completedDates", JSONArray(h.completedDates))
            habitsArr.put(obj)
        }
        root.put("habits", habitsArr)

        val settingsObj = JSONObject()
        settingsObj.put("language", state.settings.language)
        settingsObj.put("themeMode", state.settings.themeMode.name)
        settingsObj.put("soundTone", state.settings.soundTone.name)
        settingsObj.put("visibleTabs", JSONArray(state.settings.visibleTabs.map { it.name }))
        settingsObj.put("tabOrder", JSONArray(state.settings.tabOrder.map { it.name }))
        settingsObj.put("supabaseUrl", state.settings.supabaseUrl)
        settingsObj.put("supabaseAnonKey", state.settings.supabaseAnonKey)
        root.put("settings", settingsObj)

        val userObj = JSONObject()
        userObj.put("signedIn", state.user.signedIn)
        userObj.put("displayName", state.user.displayName)
        userObj.put("email", state.user.email)
        userObj.put("photoUrl", state.user.photoUrl)
        root.put("user", userObj)

        return root
    }

    private fun parseState(root: JSONObject): TaktState {
        val tasks = mutableListOf<TaskItem>()
        val tasksArr = root.optJSONArray("tasks") ?: JSONArray()
        for (i in 0 until tasksArr.length()) {
            val o = tasksArr.optJSONObject(i) ?: continue
            val subs = mutableListOf<SubtaskItem>()
            val sa = o.optJSONArray("subtasks") ?: JSONArray()
            for (j in 0 until sa.length()) {
                val so = sa.optJSONObject(j) ?: continue
                subs.add(
                    SubtaskItem(
                        id = so.optString("id"),
                        title = so.optString("title"),
                        completed = so.optBoolean("completed", false)
                    )
                )
            }
            val startMin = if (o.has("startMinutes") && !o.isNull("startMinutes")) {
                o.optInt("startMinutes")
            } else null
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
                    dueDateIso = o.optString("dueDateIso", ""),
                    startMinutes = startMin,
                    durationMinutes = o.optInt("durationMinutes", 60).coerceAtLeast(15),
                    repeatRule = safeEnum(o.optString("repeatRule"), RepeatRule.NONE),
                    repeatDays = readIntList(o.optJSONArray("repeatDays")),
                    tags = readStringList(o.optJSONArray("tags")),
                    subtasks = subs,
                    parentTaskId = if (o.has("parentTaskId") && !o.isNull("parentTaskId")) o.optString("parentTaskId") else null
                )
            )
        }

        val lists = readStringList(root.optJSONArray("lists")).ifEmpty {
            listOf("Inbox", "Work", "Personal", "Learning", "Health")
        }
        val tags = readStringList(root.optJSONArray("tags"))

        val habits = mutableListOf<HabitItem>()
        val ha = root.optJSONArray("habits") ?: JSONArray()
        for (i in 0 until ha.length()) {
            val o = ha.optJSONObject(i) ?: continue
            habits.add(
                HabitItem(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    icon = o.optString("icon", "⭐"),
                    section = safeEnum(o.optString("section"), HabitSection.OTHERS),
                    frequency = safeEnum(o.optString("frequency"), HabitFrequency.DAILY),
                    weeklyDays = readIntList(o.optJSONArray("weeklyDays")).ifEmpty { listOf(1, 2, 3, 4, 5, 6, 7) },
                    intervalDays = o.optInt("intervalDays", 2).coerceAtLeast(1),
                    goalDays = o.optInt("goalDays", 0),
                    reminders = readStringList(o.optJSONArray("reminders")),
                    quote = o.optString("quote", ""),
                    completedDates = readStringList(o.optJSONArray("completedDates"))
                )
            )
        }

        val so = root.optJSONObject("settings") ?: JSONObject()
        val visRaw = readStringList(so.optJSONArray("visibleTabs"))
            .mapNotNull { name -> runCatching { AppTab.valueOf(name) }.getOrNull() }
            .ifEmpty { AppTab.values().toList() }
        val ordRaw = readStringList(so.optJSONArray("tabOrder"))
            .mapNotNull { name -> runCatching { AppTab.valueOf(name) }.getOrNull() }
            .distinct()
            .let { existing -> existing + AppTab.values().filterNot { it in existing } }

        val settings = TaktSettings(
            language = so.optString("language", "en").ifBlank { "en" },
            themeMode = safeEnum(so.optString("themeMode"), ThemeMode.SYSTEM),
            soundTone = safeEnum(so.optString("soundTone"), SoundTone.PURPLE_CHIME),
            visibleTabs = visRaw,
            tabOrder = ordRaw,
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
            tags = tags,
            habits = habits,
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
        for (i in 0 until arr.length()) {
            out.add(arr.optInt(i))
        }
        return out
    }

    private inline fun <reified T : Enum<T>> safeEnum(name: String, fallback: T): T {
        return runCatching { enumValueOf<T>(name) }.getOrDefault(fallback)
    }
}
