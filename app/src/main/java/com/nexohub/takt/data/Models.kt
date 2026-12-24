package com.nexohub.takt.data

enum class TaskPriority(val labelEn: String, val labelAr: String, val hex: Long) {
    HIGH("High Priority", "أولوية عالية", 0xFFEF4444),
    MEDIUM("Medium Priority", "أولوية متوسطة", 0xFFF59E0B),
    LOW("Low Priority", "أولوية منخفضة", 0xFF38BDF8),
    NONE("No Priority", "بدون أولوية", 0xFF64748B)
}

enum class RepeatRule(val labelEn: String, val labelAr: String) {
    NONE("No repeat", "لا يتكرر"),
    DAILY("Daily", "يومياً"),
    WEEKDAYS("Weekdays (Sun-Thu)", "أيام العمل (أحد-خميس)"),
    WEEKLY("Weekly", "أسبوعياً"),
    YEARLY("Yearly", "سنوياً")
}

enum class ThemeMode(val labelEn: String, val labelAr: String) {
    SYSTEM("System", "تلقائي"),
    LIGHT("Light", "فاتح"),
    DARK("Dark", "داكن")
}

enum class NavTab(val id: String, val labelEn: String, val labelAr: String, val locked: Boolean = false) {
    TASKS("tasks", "Tasks", "المهام", locked = true),
    MATRIX("matrix", "Matrix", "المصفوفة"),
    CALENDAR("calendar", "Week", "الأسبوع"),
    FOCUS("focus", "Focus", "التركيز"),
    HABITS("habits", "Habits", "العادات")
}

data class SubtaskItem(
    val id: String,
    val title: String,
    val done: Boolean = false
)

data class TaskItem(
    val id: String,
    val title: String,
    val description: String = "",
    val isChecklistMode: Boolean = false,
    val subtasks: List<SubtaskItem> = emptyList(),
    val listName: String = "Inbox",
    val tags: List<String> = emptyList(),
    val priority: TaskPriority = TaskPriority.NONE,
    val dueDateIso: String = "",
    val startMinutes: Int? = null,   // minutes since midnight (0..1439)
    val durationMinutes: Int = 60,
    val repeatRule: RepeatRule = RepeatRule.NONE,
    val completed: Boolean = false
)

data class HabitItem(
    val id: String,
    val title: String,
    val emoji: String = "💧",
    val section: String = "Others",
    val frequency: String = "Daily",
    val reminderTime: String = "",
    val streakDays: Int = 0,
    val completedDates: List<String> = emptyList()
)

data class SupabaseConfig(
    val projectUrl: String = "",
    val anonKey: String = "",
    val googleName: String = "",
    val googleEmail: String = "",
    val googleAvatarUrl: String = "",
    val isSignedIn: Boolean = false
)

data class AppState(
    val language: String = "en", // English is now default!
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val soundEnabled: Boolean = true,
    val visibleTabs: List<String> = NavTab.entries.map { it.id },
    val lists: List<String> = listOf("Inbox", "Work", "Learning", "Health", "Routines"),
    val allTags: List<String> = emptyList(),
    val tasks: List<TaskItem> = emptyList(),
    val habits: List<HabitItem> = emptyList(),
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

    fun applyQuadrantTarget(task: TaskItem, quadrant: MatrixQuadrant, todayIso: String, laterIso: String): TaskItem {
        return when (quadrant) {
            MatrixQuadrant.Q1_DO_FIRST -> task.copy(priority = TaskPriority.HIGH, dueDateIso = todayIso)
            MatrixQuadrant.Q2_SCHEDULE -> task.copy(priority = TaskPriority.MEDIUM, dueDateIso = laterIso)
            MatrixQuadrant.Q3_DELEGATE -> task.copy(priority = TaskPriority.LOW, dueDateIso = todayIso)
            MatrixQuadrant.Q4_ELIMINATE -> task.copy(priority = TaskPriority.NONE, dueDateIso = "")
        }
    }

    fun toggleHabitDate(habit: HabitItem, dateIso: String): HabitItem {
        val set = habit.completedDates.toMutableSet()
        val added = if (set.contains(dateIso)) { set.remove(dateIso); false } else { set.add(dateIso); true }
        val newStreak = if (added) habit.streakDays + 1 else (habit.streakDays - 1).coerceAtLeast(0)
        return habit.copy(completedDates = set.sorted(), streakDays = newStreak)
    }

    fun resizeDurationQuarterHour(currentMinutes: Int, deltaSteps: Int): Int {
        return (currentMinutes + deltaSteps * 15).coerceIn(15, 720)
    }

    fun completionPercent(tasks: List<TaskItem>): Int {
        if (tasks.isEmpty()) return 0
        return ((tasks.count { it.completed } * 100.0) / tasks.size).toInt()
    }

    fun formatMinutes(minutes: Int, use24Hour: Boolean): String {
        val h24 = (minutes / 60).coerceIn(0, 23)
        val m = (minutes % 60).coerceIn(0, 59)
        return if (use24Hour) {
            "%02d:%02d".format(h24, m)
        } else {
            val ampm = if (h24 < 12) "AM" else "PM"
            val h12 = when { h24 == 0 -> 12; h24 > 12 -> h24 - 12; else -> h24 }
            "%d:%02d %s".format(h12, m, ampm)
        }
    }
}
