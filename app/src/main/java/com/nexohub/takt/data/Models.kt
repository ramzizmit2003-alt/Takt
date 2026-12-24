package com.nexohub.takt.data

enum class TaskPriority(val labelEn: String, val labelAr: String) {
    NONE("None", "بدون"),
    LOW("Low", "منخفضة"),
    MEDIUM("Medium", "متوسطة"),
    HIGH("High", "عالية")
}

enum class RepeatRule(val labelEn: String, val labelAr: String) {
    NONE("No repeat", "لا يتكرر"),
    DAILY("Daily", "يومياً"),
    WEEKLY("Weekly", "أسبوعياً"),
    MONTHLY("Monthly", "شهرياً")
}

enum class NavTab(val id: String, val labelEn: String, val labelAr: String, val locked: Boolean = false) {
    TASKS("tasks", "Tasks", "المهام", locked = true),
    MATRIX("matrix", "Matrix", "المصفوفة"),
    CALENDAR("calendar", "Week", "التقويم"),
    FOCUS("focus", "Focus", "التركيز"),
    HABITS("habits", "Habits", "العادات")
}

data class TaskItem(
    val id: String,
    val title: String,
    val priority: TaskPriority = TaskPriority.NONE,
    val dueDateIso: String = "",
    val repeatRule: RepeatRule = RepeatRule.NONE,
    val completed: Boolean = false,
    val emberNoteId: String? = null
)

data class HabitItem(
    val id: String,
    val title: String,
    val emoji: String = "⭐",
    val streakDays: Int = 0,
    val doneToday: Boolean = false
)

data class TimeBlock(
    val id: String,
    val dayIndex: Int, // 0 = Sun ... 6 = Sat
    val startHour: Int,
    val endHour: Int,
    val title: String
)

data class SupabaseConfig(
    val projectUrl: String = "",
    val anonKey: String = "",
    val googleEmail: String = "",
    val lastSyncLabel: String = ""
)

data class AppState(
    val language: String = "ar",
    val darkTheme: Boolean = false,
    val visibleTabs: List<String> = NavTab.entries.map { it.id },
    val tasks: List<TaskItem> = emptyList(),
    val habits: List<HabitItem> = emptyList(),
    val blocks: List<TimeBlock> = emptyList(),
    val supabase: SupabaseConfig = SupabaseConfig()
)

enum class MatrixQuadrant { Q1_DO_FIRST, Q2_SCHEDULE, Q3_DELEGATE, Q4_ELIMINATE }

object TaktLogic {
    fun classifyQuadrant(task: TaskItem, todayIso: String, tomorrowIso: String): MatrixQuadrant {
        val urgent = task.dueDateIso.isNotBlank() && task.dueDateIso <= tomorrowIso
        val important = task.priority == TaskPriority.HIGH || task.priority == TaskPriority.MEDIUM
        return when {
            urgent && important -> MatrixQuadrant.Q1_DO_FIRST
            !urgent && important -> MatrixQuadrant.Q2_SCHEDULE
            urgent && !important -> MatrixQuadrant.Q3_DELEGATE
            else -> MatrixQuadrant.Q4_ELIMINATE
        }
    }

    fun toggleHabitToday(habit: HabitItem): HabitItem {
        return if (!habit.doneToday) {
            habit.copy(doneToday = true, streakDays = habit.streakDays + 1)
        } else {
            habit.copy(doneToday = false, streakDays = (habit.streakDays - 1).coerceAtLeast(0))
        }
    }

    fun completionPercent(tasks: List<TaskItem>): Int {
        if (tasks.isEmpty()) return 0
        val done = tasks.count { it.completed }
        return ((done * 100.0) / tasks.size).toInt()
    }
}
