package com.nexohub.takt.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class TaktRepository(private val context: Context) {
    private val prefs = context.getSharedPreferences("takt_nexo_hub_v2", Context.MODE_PRIVATE)
    private val key = "state_json"

    fun loadState(): AppState {
        val raw = prefs.getString(key, null) ?: return AppState()
        return runCatching {
            val o = JSONObject(raw)
            val tabs = jsonToStrings(o.optJSONArray("visibleTabs")).ifEmpty { NavTab.entries.map { it.id } }
            val lists = jsonToStrings(o.optJSONArray("lists")).ifEmpty { listOf("Inbox", "Work", "Learning", "Health", "Routines") }
            val allTags = jsonToStrings(o.optJSONArray("allTags"))
            val tasksArr = o.optJSONArray("tasks") ?: JSONArray()
            val tasks = buildList {
                for (i in 0 until tasksArr.length()) {
                    val t = tasksArr.getJSONObject(i)
                    val subsArr = t.optJSONArray("subtasks") ?: JSONArray()
                    val subs = buildList {
                        for (j in 0 until subsArr.length()) {
                            val st = subsArr.getJSONObject(j)
                            add(SubtaskItem(st.getString("id"), st.getString("title"), st.optBoolean("done", false)))
                        }
                    }
                    add(
                        TaskItem(
                            id = t.getString("id"),
                            title = t.getString("title"),
                            description = t.optString("description", ""),
                            isChecklistMode = t.optBoolean("isChecklistMode", false),
                            subtasks = subs,
                            listName = t.optString("listName", "Inbox"),
                            tags = jsonToStrings(t.optJSONArray("tags")),
                            priority = runCatching { TaskPriority.valueOf(t.optString("priority", "NONE")) }.getOrDefault(TaskPriority.NONE),
                            dueDateIso = t.optString("dueDateIso", ""),
                            startMinutes = if (t.has("startMinutes") && !t.isNull("startMinutes")) t.optInt("startMinutes") else null,
                            durationMinutes = t.optInt("durationMinutes", 60),
                            repeatRule = runCatching { RepeatRule.valueOf(t.optString("repeatRule", "NONE")) }.getOrDefault(RepeatRule.NONE),
                            completed = t.optBoolean("completed", false)
                        )
                    )
                }
            }
            val habitsArr = o.optJSONArray("habits") ?: JSONArray()
            val habits = buildList {
                for (i in 0 until habitsArr.length()) {
                    val h = habitsArr.getJSONObject(i)
                    add(
                        HabitItem(
                            id = h.getString("id"),
                            title = h.getString("title"),
                            emoji = h.optString("emoji", "💧"),
                            section = h.optString("section", "Others"),
                            frequency = h.optString("frequency", "Daily"),
                            reminderTime = h.optString("reminderTime", ""),
                            streakDays = h.optInt("streakDays", 0),
                            completedDates = jsonToStrings(h.optJSONArray("completedDates"))
                        )
                    )
                }
            }
            val sObj = o.optJSONObject("supabase")
            val supa = if (sObj != null) {
                SupabaseConfig(
                    projectUrl = sObj.optString("projectUrl", ""),
                    anonKey = sObj.optString("anonKey", ""),
                    googleName = sObj.optString("googleName", ""),
                    googleEmail = sObj.optString("googleEmail", ""),
                    googleAvatarUrl = sObj.optString("googleAvatarUrl", ""),
                    isSignedIn = sObj.optBoolean("isSignedIn", false)
                )
            } else SupabaseConfig()

            AppState(
                language = if (o.optString("language", "en") == "ar") "ar" else "en",
                themeMode = runCatching { ThemeMode.valueOf(o.optString("themeMode", "SYSTEM")) }.getOrDefault(ThemeMode.SYSTEM),
                soundEnabled = o.optBoolean("soundEnabled", true),
                visibleTabs = if (tabs.contains("tasks")) tabs else listOf("tasks") + tabs,
                lists = lists,
                allTags = allTags,
                tasks = tasks,
                habits = habits,
                supabase = supa
            )
        }.getOrDefault(AppState())
    }

    fun saveState(state: AppState) {
        val o = JSONObject().apply {
            put("language", state.language)
            put("themeMode", state.themeMode.name)
            put("soundEnabled", state.soundEnabled)
            put("visibleTabs", JSONArray(state.visibleTabs))
            put("lists", JSONArray(state.lists))
            put("allTags", JSONArray(state.allTags))
            put("tasks", JSONArray().apply {
                state.tasks.forEach { t ->
                    put(JSONObject().apply {
                        put("id", t.id)
                        put("title", t.title)
                        put("description", t.description)
                        put("isChecklistMode", t.isChecklistMode)
                        put("subtasks", JSONArray().apply {
                            t.subtasks.forEach { st ->
                                put(JSONObject().apply {
                                    put("id", st.id); put("title", st.title); put("done", st.done)
                                })
                            }
                        })
                        put("listName", t.listName)
                        put("tags", JSONArray(t.tags))
                        put("priority", t.priority.name)
                        put("dueDateIso", t.dueDateIso)
                        if (t.startMinutes != null) put("startMinutes", t.startMinutes) else put("startMinutes", JSONObject.NULL)
                        put("durationMinutes", t.durationMinutes)
                        put("repeatRule", t.repeatRule.name)
                        put("completed", t.completed)
                    })
                }
            })
            put("habits", JSONArray().apply {
                state.habits.forEach { h ->
                    put(JSONObject().apply {
                        put("id", h.id); put("title", h.title); put("emoji", h.emoji)
                        put("section", h.section); put("frequency", h.frequency)
                        put("reminderTime", h.reminderTime); put("streakDays", h.streakDays)
                        put("completedDates", JSONArray(h.completedDates))
                    })
                }
            })
            put("supabase", JSONObject().apply {
                put("projectUrl", state.supabase.projectUrl)
                put("anonKey", state.supabase.anonKey)
                put("googleName", state.supabase.googleName)
                put("googleEmail", state.supabase.googleEmail)
                put("googleAvatarUrl", state.supabase.googleAvatarUrl)
                put("isSignedIn", state.supabase.isSignedIn)
            })
        }
        prefs.edit().putString(key, o.toString()).apply()
        runCatching { com.nexohub.takt.widget.TaktWidgetProvider.refreshAll(context) }
    }

    private fun jsonToStrings(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) add(arr.getString(i))
        }
    }
}
