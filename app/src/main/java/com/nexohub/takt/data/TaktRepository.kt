package com.nexohub.takt.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class TaktRepository(context: Context) {
    private val prefs = context.getSharedPreferences("takt_nexo_hub_prefs", Context.MODE_PRIVATE)
    private val stateKey = "takt_state_v1"

    fun loadState(): AppState {
        val raw = prefs.getString(stateKey, null) ?: return AppState()
        return runCatching {
            val o = JSONObject(raw)
            val tabs = buildList {
                val arr = o.optJSONArray("visibleTabs")
                if (arr != null) {
                    for (i in 0 until arr.length()) add(arr.getString(i))
                }
            }.ifEmpty { NavTab.entries.map { it.id } }

            val tasks = buildList {
                val arr = o.optJSONArray("tasks") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val t = arr.getJSONObject(i)
                    add(
                        TaskItem(
                            id = t.getString("id"),
                            title = t.getString("title"),
                            priority = runCatching { TaskPriority.valueOf(t.optString("priority", "NONE")) }.getOrDefault(TaskPriority.NONE),
                            dueDateIso = t.optString("dueDateIso", ""),
                            repeatRule = runCatching { RepeatRule.valueOf(t.optString("repeatRule", "NONE")) }.getOrDefault(RepeatRule.NONE),
                            completed = t.optBoolean("completed", false),
                            emberNoteId = t.optString("emberNoteId", "").ifBlank { null }
                        )
                    )
                }
            }

            val habits = buildList {
                val arr = o.optJSONArray("habits") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val h = arr.getJSONObject(i)
                    add(
                        HabitItem(
                            id = h.getString("id"),
                            title = h.getString("title"),
                            emoji = h.optString("emoji", "⭐"),
                            streakDays = h.optInt("streakDays", 0),
                            doneToday = h.optBoolean("doneToday", false)
                        )
                    )
                }
            }

            val blocks = buildList {
                val arr = o.optJSONArray("blocks") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val b = arr.getJSONObject(i)
                    add(
                        TimeBlock(
                            id = b.getString("id"),
                            dayIndex = b.optInt("dayIndex", 0),
                            startHour = b.optInt("startHour", 9),
                            endHour = b.optInt("endHour", 10),
                            title = b.getString("title")
                        )
                    )
                }
            }

            val sObj = o.optJSONObject("supabase")
            val supa = if (sObj != null) {
                SupabaseConfig(
                    projectUrl = sObj.optString("projectUrl", ""),
                    anonKey = sObj.optString("anonKey", ""),
                    googleEmail = sObj.optString("googleEmail", ""),
                    lastSyncLabel = sObj.optString("lastSyncLabel", "")
                )
            } else SupabaseConfig()

            AppState(
                language = if (o.optString("language", "ar") == "en") "en" else "ar",
                darkTheme = o.optBoolean("darkTheme", false),
                visibleTabs = if (tabs.contains("tasks")) tabs else listOf("tasks") + tabs,
                tasks = tasks,
                habits = habits,
                blocks = blocks,
                supabase = supa
            )
        }.getOrDefault(AppState())
    }

    fun saveState(state: AppState) {
        val o = JSONObject().apply {
            put("language", state.language)
            put("darkTheme", state.darkTheme)
            put("visibleTabs", JSONArray(state.visibleTabs))
            put("tasks", JSONArray().apply {
                state.tasks.forEach { t ->
                    put(JSONObject().apply {
                        put("id", t.id)
                        put("title", t.title)
                        put("priority", t.priority.name)
                        put("dueDateIso", t.dueDateIso)
                        put("repeatRule", t.repeatRule.name)
                        put("completed", t.completed)
                        put("emberNoteId", t.emberNoteId ?: "")
                    })
                }
            })
            put("habits", JSONArray().apply {
                state.habits.forEach { h ->
                    put(JSONObject().apply {
                        put("id", h.id)
                        put("title", h.title)
                        put("emoji", h.emoji)
                        put("streakDays", h.streakDays)
                        put("doneToday", h.doneToday)
                    })
                }
            })
            put("blocks", JSONArray().apply {
                state.blocks.forEach { b ->
                    put(JSONObject().apply {
                        put("id", b.id)
                        put("dayIndex", b.dayIndex)
                        put("startHour", b.startHour)
                        put("endHour", b.endHour)
                        put("title", b.title)
                    })
                }
            })
            put("supabase", JSONObject().apply {
                put("projectUrl", state.supabase.projectUrl)
                put("anonKey", state.supabase.anonKey)
                put("googleEmail", state.supabase.googleEmail)
                put("lastSyncLabel", state.supabase.lastSyncLabel)
            })
        }
        prefs.edit().putString(stateKey, o.toString()).apply()
    }
}
