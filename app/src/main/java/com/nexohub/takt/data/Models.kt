package com.nexohub.takt.data

import java.util.Calendar
import java.util.Locale
import java.util.UUID

enum class TaskPriority(val level: Int, val labelEn: String, val labelAr: String) {
    NONE(0, "No Priority", "بدون أولوية"),
    LOW(1, "Low Priority", "أولوية منخفضة"),
    MEDIUM(2, "Medium Priority", "أولوية متوسطة"),
    HIGH(3, "High Priority", "أولوية عالية")
}

enum class RepeatRule(val labelEn: String, val labelAr: String) {
    NONE("No repeat", "بدون تكرار"),
    DAILY("Daily", "يومي"),
    WEEKDAYS("Weekdays (Sun-Thu)", "أيام العمل (أحد-خميس)"),
    WEEKLY("Weekly (custom)", "أسبوعي (مخصص)"),
    YEARLY("Yearly", "سنوي")
}

enum class Quadrant(val labelEn: String, val labelAr: String) {
    DO_FIRST("Do First", "افعل أولاً"),
    SCHEDULE("Schedule", "جدولة"),
    DELEGATE("Delegate", "تفويض"),
    ELIMINATE("Eliminate", "إزالة")
}

enum class HabitSection(val labelEn: String, val labelAr: String) {
    MORNING("Morning", "الصباح"),
    AFTERNOON("Afternoon", "الظهيرة"),
    NIGHT("Night", "المساء"),
    OTHERS("Others", "أخرى")
}

enum class HabitFrequency(val labelEn: String, val labelAr: String) {
    DAILY("Daily", "يومي"),
    WEEKLY("Weekly", "أسبوعي"),
    INTERVAL("Interval", "كل فترة")
}

enum class AppTab(val route: String, val labelEn: String, val labelAr: String) {
    TASKS("tasks", "Tasks", "المهام"),
    MATRIX("matrix", "Matrix", "المصفوفة"),
    WEEK("week", "Week", "الأسبوع"),
    FOCUS("focus", "Focus", "التركيز"),
    HABITS("habits", "Habits", "العادات")
}

enum class ThemeMode(val labelEn: String, val labelAr: String) {
    SYSTEM("System", "النظام"),
    LIGHT("Light", "فاتح"),
    DARK("Dark", "داكن")
}

enum class SoundTone(val labelEn: String, val labelAr: String) {
    SILENT("Silent", "صامت"),
    SOFT_CLICK("Soft Click", "نقرة ناعمة"),
    PURPLE_CHIME("Purple Chime", "نغمة Takt"),
    CLASSIC_BEEP("Classic Beep", "تنبيه كلاسيكي")
}

data class SubtaskItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val completed: Boolean = false
)

data class TaskItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val description: String = "",
    val isChecklistMode: Boolean = false,
    val listName: String = "Inbox",
    val priority: TaskPriority = TaskPriority.NONE,
    val quadrant: Quadrant = Quadrant.DO_FIRST,
    val completed: Boolean = false,
    val dueDateIso: String = "",
    val startMinutes: Int? = null,
    val durationMinutes: Int = 60,
    val repeatRule: RepeatRule = RepeatRule.NONE,
    val repeatDays: List<Int> = emptyList(),
    val tags: List<String> = emptyList(),
    val subtasks: List<SubtaskItem> = emptyList(),
    val parentTaskId: String? = null
)

data class HabitItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val icon: String = "⭐",
    val section: HabitSection = HabitSection.OTHERS,
    val frequency: HabitFrequency = HabitFrequency.DAILY,
    val weeklyDays: List<Int> = listOf(1, 2, 3, 4, 5, 6, 7),
    val intervalDays: Int = 2,
    val goalDays: Int = 0, // 0 = Forever
    val reminders: List<String> = emptyList(),
    val quote: String = "",
    val completedDates: List<String> = emptyList()
)

data class HabitPreset(
    val nameEn: String,
    val nameAr: String,
    val icon: String,
    val category: String,
    val section: HabitSection,
    val quote: String = ""
)

data class UserProfile(
    val signedIn: Boolean = false,
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String = ""
)

data class TaktSettings(
    val language: String = "en",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val soundTone: SoundTone = SoundTone.PURPLE_CHIME,
    val visibleTabs: List<AppTab> = AppTab.values().toList(),
    val tabOrder: List<AppTab> = AppTab.values().toList(),
    val supabaseUrl: String = "",
    val supabaseAnonKey: String = ""
)

data class TaktState(
    val tasks: List<TaskItem> = emptyList(),
    val lists: List<String> = listOf("Inbox", "Work", "Personal", "Learning", "Health"),
    val tags: List<String> = emptyList(),
    val habits: List<HabitItem> = emptyList(),
    val settings: TaktSettings = TaktSettings(),
    val user: UserProfile = UserProfile()
)

object TaktDates {
    fun todayCalendar(): Calendar {
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    fun toIso(cal: Calendar): String {
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
    }

    fun fromIso(iso: String): Calendar? {
        val parts = iso.split("-")
        if (parts.size != 3) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        return todayCalendar().apply {
            set(Calendar.YEAR, y)
            set(Calendar.MONTH, m - 1)
            set(Calendar.DAY_OF_MONTH, d)
        }
    }

    fun todayIso(): String = toIso(todayCalendar())

    fun offsetFromTodayIso(daysOffset: Int): String {
        val c = todayCalendar()
        c.add(Calendar.DAY_OF_MONTH, daysOffset)
        return toIso(c)
    }

    fun dayOfMonthToday(): Int = todayCalendar().get(Calendar.DAY_OF_MONTH)

    fun startOfWeekSunday(offsetWeeks: Int = 0): Calendar {
        val c = todayCalendar()
        val dow = c.get(Calendar.DAY_OF_WEEK) // Sun = 1 .. Sat = 7
        c.add(Calendar.DAY_OF_MONTH, -(dow - Calendar.SUNDAY))
        c.add(Calendar.DAY_OF_MONTH, offsetWeeks * 7)
        return c
    }

    fun weekDaysIso(offsetWeeks: Int = 0): List<String> {
        val start = startOfWeekSunday(offsetWeeks)
        return (0..6).map { i ->
            val d = (start.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, i) }
            toIso(d)
        }
    }

    fun weekNumber(offsetWeeks: Int = 0): Int {
        val c = startOfWeekSunday(offsetWeeks)
        c.firstDayOfWeek = Calendar.SUNDAY
        c.minimalDaysInFirstWeek = 1
        return c.get(Calendar.WEEK_OF_YEAR)
    }

    fun monthShortLabel(offsetWeeks: Int = 0): String {
        val c = startOfWeekSunday(offsetWeeks)
        c.add(Calendar.DAY_OF_MONTH, 3)
        return c.getDisplayName(Calendar.MONTH, Calendar.SHORT, Locale.US) ?: "Dec"
    }

    fun shortDayName(iso: String): String {
        val c = fromIso(iso) ?: return ""
        return c.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.SHORT, Locale.US) ?: ""
    }

    fun dayNumber(iso: String): Int {
        return fromIso(iso)?.get(Calendar.DAY_OF_MONTH) ?: 0
    }

    fun formatMinutes(totalMinutes: Int, is24Hour: Boolean): String {
        val wrapped = ((totalMinutes % 1440) + 1440) % 1440
        val h = wrapped / 60
        val m = wrapped % 60
        return if (is24Hour) {
            String.format(Locale.US, "%02d:%02d", h, m)
        } else {
            val amPm = if (h < 12) "AM" else "PM"
            val h12 = when {
                h == 0 -> 12
                h > 12 -> h - 12
                else -> h
            }
            if (m == 0) "$h12 $amPm" else String.format(Locale.US, "%d:%02d %s", h12, m, amPm)
        }
    }

    fun computeStreak(completedDates: List<String>): Int {
        if (completedDates.isEmpty()) return 0
        val set = completedDates.toSet()
        var streak = 0
        val cursor = todayCalendar()
        if (!set.contains(toIso(cursor))) {
            cursor.add(Calendar.DAY_OF_MONTH, -1)
        }
        while (set.contains(toIso(cursor))) {
            streak++
            cursor.add(Calendar.DAY_OF_MONTH, -1)
        }
        return streak
    }

    fun todayCompletionPercent(tasks: List<TaskItem>): Int {
        if (tasks.isEmpty()) return 0
        val done = tasks.count { it.completed }
        return ((done * 100f) / tasks.size).toInt().coerceIn(0, 100)
    }

    fun friendlyDateLabel(iso: String, isAr: Boolean): String {
        if (iso.isBlank()) return if (isAr) "بدون تاريخ" else "No date"
        val today = todayIso()
        val tomorrow = offsetFromTodayIso(1)
        if (iso == today) return if (isAr) "اليوم" else "Today"
        if (iso == tomorrow) return if (isAr) "غداً" else "Tomorrow"
        val c = fromIso(iso) ?: return iso
        val mon = c.getDisplayName(Calendar.MONTH, Calendar.SHORT, Locale.US) ?: ""
        return "${c.get(Calendar.DAY_OF_MONTH)} $mon"
    }
}

object TaktHabitCatalog {
    val emojis = listOf(
        "💧", "🏃", "📚", "🧘", "🏋️", "🥗", "😴", "🧠",
        "✍️", "🎯", "🔥", "⭐", "🌿", "🚶", "🚴", "🏊",
        "🎨", "🎵", "🎸", "🎧", "💻", "📱", "🧹", "🛒",
        "💊", "☀️", "🌙", "☕", "🍵", "🍎", "🥦", "💰",
        "📝", "🗣️", "🤝", "🙏", "❤️", "😊", "🏆", "🚀",
        "📖", "🕌", "⏱️", "📵", "🌱", "🎮", "🧩", "📸"
    )

    val categories = listOf("Suggested", "Health", "Sports", "Mindset")

    val presets = listOf(
        HabitPreset("Daily Check-in", "تسجيل اليوم", "✅", "Suggested", HabitSection.MORNING, "Show up every single day."),
        HabitPreset("Drink Water", "شرب الماء", "💧", "Health", HabitSection.MORNING, "Hydration fuels focus."),
        HabitPreset("Eat Breakfast", "وجبة الفطور", "🥗", "Health", HabitSection.MORNING, "Start strong."),
        HabitPreset("Read 20 min", "قراءة 20 دقيقة", "📚", "Mindset", HabitSection.NIGHT, "One chapter a day."),
        HabitPreset("Morning Walk", "المشي صباحاً", "🚶", "Sports", HabitSection.MORNING, "Clear mind, active body."),
        HabitPreset("Workout", "تمرين رياضي", "🏋️", "Sports", HabitSection.AFTERNOON, "Consistency beats intensity."),
        HabitPreset("Meditate", "تأمل وهدوء", "🧘", "Mindset", HabitSection.NIGHT, "Breathe and reset."),
        HabitPreset("Early to Bed", "النوم باكراً", "😴", "Health", HabitSection.NIGHT, "Protect your sleep."),
        HabitPreset("Learn New Words", "تعلم كلمات جديدة", "🧠", "Mindset", HabitSection.AFTERNOON, "Small gains compound."),
        HabitPreset("No Doomscrolling", "تجنب التصفح العشوائي", "📵", "Mindset", HabitSection.OTHERS, "Guard your attention."),
        HabitPreset("Running", "الجري", "🏃", "Sports", HabitSection.MORNING, "Chase momentum."),
        HabitPreset("Journaling", "كتابة اليوميات", "✍️", "Suggested", HabitSection.NIGHT, "Reflect to grow.")
    )
}
