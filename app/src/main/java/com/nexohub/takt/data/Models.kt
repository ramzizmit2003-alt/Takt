package com.nexohub.takt.data

import java.util.Calendar
import java.util.Locale
import java.util.UUID

enum class TaskPriority(val level: Int, val labelEn: String, val labelAr: String) {
    NONE(0, "No Priority", "بدون أولوية"),
    LOW(1, "Low", "منخفضة"),
    MEDIUM(2, "Medium", "متوسطة"),
    HIGH(3, "High", "عالية")
}

enum class RepeatRule(val labelEn: String, val labelAr: String) {
    NONE("No repeat", "بدون تكرار"),
    DAILY("Daily", "يومي"),
    WEEKDAYS("Weekdays (Sun-Thu)", "أيام العمل (أحد-خميس)"),
    WEEKLY("Weekly", "أسبوعي"),
    MONTHLY("Monthly", "شهري"),
    YEARLY("Yearly", "سنوي"),
    CUSTOM("Custom", "مخصص")
}

enum class ReminderOption(val labelEn: String, val labelAr: String) {
    NONE("None", "بدون"),
    ON_TIME("On time", "في الوقت"),
    FIVE_MIN("5 min early", "قبل 5 د"),
    THIRTY_MIN("30 min early", "قبل 30 د"),
    ONE_HOUR("1 hour early", "قبل ساعة"),
    ONE_DAY("1 day early", "قبل يوم"),
    AT_END("At the end", "عند الانتهاء")
}

enum class Quadrant(val roman: String, val labelEn: String, val labelAr: String) {
    DO_FIRST("I", "Urgent & Important", "عاجل ومهم"),
    SCHEDULE("II", "Not Urgent & Important", "مهم غير عاجل"),
    DELEGATE("III", "Urgent & Unimportant", "عاجل غير مهم"),
    ELIMINATE("IV", "Not Urgent & Unimportant", "غير عاجل وغير مهم")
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
    WEEK("week", "Calendar", "التقويم"),
    HABITS("habits", "Habits", "العادات"),
    MATRIX("matrix", "Matrix", "المصفوفة"),
    FOCUS("focus", "Focus", "التركيز")
}

enum class ThemeMode(val labelEn: String, val labelAr: String) {
    SYSTEM("System", "النظام"),
    LIGHT("Light", "فاتح"),
    DARK("Dark Purple", "داكن بنفسجي"),
    AMOLED("Pure Black (AMOLED)", "أسود نقي (AMOLED)")
}

enum class SoundTone(val labelEn: String, val labelAr: String) {
    SILENT("Silent", "صامت"),
    SOFT_CLICK("Soft Click", "نقرة ناعمة"),
    PURPLE_CHIME("Purple Chime", "نغمة Takt"),
    CLASSIC_BEEP("Classic Beep", "تنبيه كلاسيكي")
}

enum class TimeFormatMode(val labelEn: String, val labelAr: String) {
    SYSTEM("System Default", "افتراضي الهاتف"),
    H12("12 Hour", "12 ساعة"),
    H24("24 Hour", "24 ساعة")
}

enum class CalendarViewMode(val labelEn: String, val labelAr: String) {
    DAY("Day", "يوم"),
    THREE_DAY("3 Day", "3 أيام"),
    WEEK("Week", "أسبوع")
}

enum class SmartListType(val labelEn: String, val labelAr: String) {
    TODAY("Today", "اليوم"),
    TOMORROW("Tomorrow", "غداً"),
    NEXT_7_DAYS("Next 7 Days", "آخر 7 أيام"),
    ALL("All", "الكل"),
    WONT_DO("Won't Do", "لن أفعله"),
    COMPLETED("Completed", "المكتملة")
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
    val wontDo: Boolean = false,
    val pinned: Boolean = false,
    val dueDateIso: String = "",
    val endDateIso: String = "",
    val isAllDay: Boolean = true,
    val startMinutes: Int? = null,
    val durationMinutes: Int = 60,
    val reminder: ReminderOption = ReminderOption.ON_TIME,
    val constantReminder: Boolean = false,
    val repeatRule: RepeatRule = RepeatRule.NONE,
    val repeatInterval: Int = 1,
    val repeatUnit: String = "WEEK",
    val repeatType: String = "DUE",
    val repeatDays: List<Int> = emptyList(),
    val repeatMonthMode: String = "EACH",
    val repeatMonthDays: List<Int> = emptyList(),
    val skipWeekends: Boolean = false,
    val repeatEndIso: String = "",
    val repeatEndCount: Int = 0,
    val excludedDates: List<String> = emptyList(),
    val completedDates: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val subtasks: List<SubtaskItem> = emptyList(),
    val subtaskDoneDates: Map<String, List<String>> = emptyMap(),
    val focusedMinutes: Int = 0,
    val parentTaskId: String? = null
)

data class HabitLogEntry(
    val dateIso: String,
    val mood: Int = 3, // 1..5
    val note: String = ""
)

data class HabitItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val icon: String = "⭐",
    val customImageUri: String = "",
    val monogramLetter: String = "",
    val monogramColorHex: String = "#7C3AED",
    val section: HabitSection = HabitSection.OTHERS,
    val customSectionName: String = "",
    val frequency: HabitFrequency = HabitFrequency.DAILY,
    val weeklyDays: List<Int> = listOf(1, 2, 3, 4, 5, 6, 7),
    val weeklyTargetDays: Int = 3,
    val intervalDays: Int = 2,
    val goalAchieveAll: Boolean = true,
    val goalUnit: String = "Count",
    val goalTarget: Int = 1,
    val goalCheckMode: String = "Auto",
    val goalRecordStep: Int = 1,
    val startDateIso: String = "",
    val goalDays: Int = 0, // 0 = Forever
    val reminders: List<String> = emptyList(),
    val quote: String = "",
    val autoPopupLog: Boolean = true,
    val completedDates: List<String> = emptyList(),
    val skippedDates: List<String> = emptyList(),
    val logs: List<HabitLogEntry> = emptyList()
)

data class HabitPreset(
    val nameEn: String,
    val nameAr: String,
    val icon: String,
    val category: String,
    val section: HabitSection,
    val quote: String = ""
)

data class FocusTimerPreset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val icon: String = "🍅",
    val monogramLetter: String = "",
    val monogramColorHex: String = "#7C3AED",
    val durationMinutes: Int = 25,
    val linkedTaskId: String? = null,
    val linkedHabitId: String? = null
)

data class FocusSessionRecord(
    val id: String = UUID.randomUUID().toString(),
    val timerId: String? = null,
    val label: String = "Focus",
    val dateIso: String = TaktDates.todayIso(),
    val startMinutes: Int = 9 * 60,
    val durationMinutes: Int = 25,
    val pomoCount: Int = 1,
    val note: String = "",
    val linkedTaskId: String? = null,
    val linkedHabitId: String? = null
)

data class ListMeta(
    val name: String,
    val icon: String = "📋",
    val colorHex: String = "#7C3AED",
    val folderName: String = "",
    val pinned: Boolean = false,
    val viewType: String = "List"
)

data class FolderMeta(
    val name: String,
    val pinned: Boolean = false,
    val collapsed: Boolean = false
)

data class TagMeta(
    val name: String,
    val colorHex: String = "#A78BFA",
    val pinned: Boolean = false,
    val parentTag: String = ""
)

data class FilterMeta(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val listName: String = "",
    val tagName: String = "",
    val priority: TaskPriority? = null,
    val keyword: String = "",
    val dateFilter: String = ""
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
    val timeFormat: TimeFormatMode = TimeFormatMode.SYSTEM,
    val startDayOfWeek: Int = Calendar.SUNDAY,
    val showWeekNumbers: Boolean = true,
    val countdownMode: Boolean = false,
    val fontSizeScale: Float = 1.0f,
    val showSidebarCount: Boolean = true,
    val hideNote: Boolean = false,
    val strikethroughCompleted: Boolean = true,
    val maxTabs: Int = 5,
    val visibleTabs: List<AppTab> = AppTab.values().toList(),
    val tabOrder: List<AppTab> = AppTab.values().toList(),
    val dailyNotificationEnabled: Boolean = false,
    val dailyNotificationTime: String = "09:00",
    val reminderStickStatusBar: Boolean = false,
    val constantReminderEnabled: Boolean = false,
    val appHaptics: Boolean = true,
    val pomoDurationMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val pomosPerLongBreak: Int = 4,
    val autoStartPomo: Boolean = false,
    val autoFullScreenFocus: Boolean = false,
    val antiBurnInFocus: Boolean = true,
    val autoWeeklyHabitCsv: Boolean = true,
    val swipeLeftAction: String = "Delete",
    val swipeRightAction: String = "Complete",
    val customRingtoneUri: String = "",
    val customRingtoneName: String = "",
    val supabaseUrl: String = "",
    val supabaseAnonKey: String = ""
)

data class TaktState(
    val tasks: List<TaskItem> = emptyList(),
    val lists: List<String> = listOf("Inbox", "Work", "Personal", "Learning", "Health"),
    val listMetas: List<ListMeta> = listOf(
        ListMeta(name = "Inbox", icon = "📥", colorHex = "#7C3AED"),
        ListMeta(name = "Work", icon = "💼", colorHex = "#6366F1"),
        ListMeta(name = "Personal", icon = "🏠", colorHex = "#EC4899"),
        ListMeta(name = "Learning", icon = "📚", colorHex = "#F59E0B"),
        ListMeta(name = "Health", icon = "💪", colorHex = "#10B981")
    ),
    val folders: List<FolderMeta> = emptyList(),
    val tags: List<String> = emptyList(),
    val tagMetas: List<TagMeta> = emptyList(),
    val filters: List<FilterMeta> = emptyList(),
    val habits: List<HabitItem> = emptyList(),
    val focusTimers: List<FocusTimerPreset> = emptyList(),
    val focusSessions: List<FocusSessionRecord> = emptyList(),
    val focusMinutesToday: Int = 0,
    val settings: TaktSettings = TaktSettings(),
    val user: UserProfile = UserProfile()
)

data class QuickParseResult(
    val cleanTitle: String,
    val dueDateIso: String? = null,
    val startMinutes: Int? = null,
    val tag: String? = null
)

object TaktQuickParse {
    fun parse(raw: String): QuickParseResult {
        var text = raw.trim()
        var dateIso: String? = null
        var startMin: Int? = null
        var foundTag: String? = null

        val lower = text.lowercase(Locale.US)
        if (lower.contains("tomorrow") || text.contains("غدا") || text.contains("غداً")) {
            dateIso = TaktDates.offsetFromTodayIso(1)
            text = text.replace(Regex("(?i)\\btomorrow\\b"), "").replace("غداً", "").replace("غدا", "")
        } else if (lower.contains("today") || text.contains("اليوم")) {
            dateIso = TaktDates.todayIso()
            text = text.replace(Regex("(?i)\\btoday\\b"), "").replace("اليوم", "")
        }

        val timeRegex = Regex("(?i)\\b(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?\\b")
        val match = timeRegex.find(text)
        if (match != null && (match.groupValues[3].isNotEmpty() || match.groupValues[2].isNotEmpty())) {
            var h = match.groupValues[1].toIntOrNull() ?: 0
            val m = match.groupValues[2].toIntOrNull() ?: 0
            val ampm = match.groupValues[3].lowercase(Locale.US)
            if (ampm == "pm" && h < 12) h += 12
            if (ampm == "am" && h == 12) h = 0
            if (h in 0..23 && m in 0..59) {
                startMin = h * 60 + m
                text = text.removeRange(match.range)
            }
        }

        val tagRegex = Regex("#([\\p{L}\\p{N}_-]+)")
        val tagMatch = tagRegex.find(text)
        if (tagMatch != null) {
            foundTag = tagMatch.groupValues[1]
            text = text.removeRange(tagMatch.range)
        }

        return QuickParseResult(
            cleanTitle = text.replace(Regex("\\s+"), " ").trim(),
            dueDateIso = dateIso,
            startMinutes = startMin,
            tag = foundTag
        )
    }
}

object TaktPrioritySync {
    fun priorityToQuadrant(p: TaskPriority): Quadrant = when (p) {
        TaskPriority.HIGH -> Quadrant.DO_FIRST
        TaskPriority.MEDIUM -> Quadrant.SCHEDULE
        TaskPriority.LOW -> Quadrant.DELEGATE
        TaskPriority.NONE -> Quadrant.ELIMINATE
    }

    fun quadrantToPriority(q: Quadrant): TaskPriority = when (q) {
        Quadrant.DO_FIRST -> TaskPriority.HIGH
        Quadrant.SCHEDULE -> TaskPriority.MEDIUM
        Quadrant.DELEGATE -> TaskPriority.LOW
        Quadrant.ELIMINATE -> TaskPriority.NONE
    }
}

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

    fun nowMinutesOfDay(): Int {
        val c = Calendar.getInstance()
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
    }

    fun nowTimestampLabel(): String {
        val c = Calendar.getInstance()
        return String.format(
            Locale.US,
            "%04d-%02d-%02d %02d:%02d",
            c.get(Calendar.YEAR),
            c.get(Calendar.MONTH) + 1,
            c.get(Calendar.DAY_OF_MONTH),
            c.get(Calendar.HOUR_OF_DAY),
            c.get(Calendar.MINUTE)
        )
    }

    fun startOfWeek(offsetWeeks: Int = 0, firstDay: Int = Calendar.SUNDAY): Calendar {
        val c = todayCalendar()
        val dow = c.get(Calendar.DAY_OF_WEEK)
        var diff = dow - firstDay
        if (diff < 0) diff += 7
        c.add(Calendar.DAY_OF_MONTH, -diff)
        c.add(Calendar.DAY_OF_MONTH, offsetWeeks * 7)
        return c
    }

    fun weekDaysIso(offsetWeeks: Int = 0, firstDay: Int = Calendar.SUNDAY): List<String> {
        val start = startOfWeek(offsetWeeks, firstDay)
        return (0..6).map { i ->
            val d = (start.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, i) }
            toIso(d)
        }
    }

    fun weekNumber(offsetWeeks: Int = 0, firstDay: Int = Calendar.SUNDAY): Int {
        val c = startOfWeek(offsetWeeks, firstDay)
        c.firstDayOfWeek = firstDay
        c.minimalDaysInFirstWeek = 1
        return c.get(Calendar.WEEK_OF_YEAR)
    }

    fun monthShortLabel(offsetWeeks: Int = 0, firstDay: Int = Calendar.SUNDAY): String {
        val c = startOfWeek(offsetWeeks, firstDay)
        c.add(Calendar.DAY_OF_MONTH, 3)
        return c.getDisplayName(Calendar.MONTH, Calendar.SHORT, Locale.US) ?: "Dec"
    }

    fun shortDayName(iso: String): String {
        val c = fromIso(iso) ?: return ""
        return c.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.SHORT, Locale.US) ?: ""
    }

    fun dayNumber(iso: String): Int = fromIso(iso)?.get(Calendar.DAY_OF_MONTH) ?: 0

    fun taskOccursOnDate(task: TaskItem, dateIso: String): Boolean {
        if (task.dueDateIso.isBlank() || dateIso.isBlank()) return false
        if (dateIso in task.excludedDates) return false
        if (dateIso == task.dueDateIso) return true
        if (task.repeatRule == RepeatRule.NONE) return false
        if (dateIso < task.dueDateIso) return false
        if (task.repeatEndIso.isNotBlank() && dateIso > task.repeatEndIso) return false
        val startCal = fromIso(task.dueDateIso) ?: return false
        val targetCal = fromIso(dateIso) ?: return false
        val diffDays = kotlin.math.round((targetCal.timeInMillis - startCal.timeInMillis) / 86_400_000.0).toInt()
        if (diffDays < 0) return false
        val matchesRule: (Calendar) -> Boolean = { cal ->
            val dow = cal.get(Calendar.DAY_OF_WEEK)
            val dDays = kotlin.math.round((cal.timeInMillis - startCal.timeInMillis) / 86_400_000.0).toInt()
            val weekend = dow == Calendar.FRIDAY || dow == Calendar.SATURDAY
            if (task.skipWeekends && weekend) {
                false
            } else {
                when (task.repeatRule) {
                    RepeatRule.DAILY -> true
                    RepeatRule.WEEKDAYS -> !weekend
                    RepeatRule.WEEKLY -> startCal.get(Calendar.DAY_OF_WEEK) == dow
                    RepeatRule.MONTHLY -> startCal.get(Calendar.DAY_OF_MONTH) == cal.get(Calendar.DAY_OF_MONTH)
                    RepeatRule.YEARLY -> startCal.get(Calendar.MONTH) == cal.get(Calendar.MONTH) &&
                        startCal.get(Calendar.DAY_OF_MONTH) == cal.get(Calendar.DAY_OF_MONTH)
                    RepeatRule.CUSTOM -> {
                        val interval = task.repeatInterval.coerceAtLeast(1)
                        when (task.repeatUnit) {
                            "DAY" -> dDays % interval == 0
                            "WEEK" -> {
                                val weeksDiff = dDays / 7
                                val dayMatch = if (task.repeatDays.isEmpty()) {
                                    startCal.get(Calendar.DAY_OF_WEEK) == dow
                                } else {
                                    dow in task.repeatDays
                                }
                                weeksDiff % interval == 0 && dayMatch
                            }
                            "MONTH" -> {
                                val mDiff = (cal.get(Calendar.YEAR) - startCal.get(Calendar.YEAR)) * 12 +
                                    (cal.get(Calendar.MONTH) - startCal.get(Calendar.MONTH))
                                val dMatch = if (task.repeatMonthDays.isEmpty()) {
                                    if (task.repeatMonthMode == "WORKDAY") {
                                        !weekend && cal.get(Calendar.DAY_OF_MONTH) == startCal.get(Calendar.DAY_OF_MONTH).coerceAtMost(cal.getActualMaximum(Calendar.DAY_OF_MONTH))
                                    } else {
                                        startCal.get(Calendar.DAY_OF_MONTH) == cal.get(Calendar.DAY_OF_MONTH)
                                    }
                                } else {
                                    cal.get(Calendar.DAY_OF_MONTH) in task.repeatMonthDays
                                }
                                mDiff >= 0 && mDiff % interval == 0 && dMatch
                            }
                            "YEAR" -> {
                                val yDiff = cal.get(Calendar.YEAR) - startCal.get(Calendar.YEAR)
                                yDiff >= 0 && yDiff % interval == 0 &&
                                    startCal.get(Calendar.MONTH) == cal.get(Calendar.MONTH) &&
                                    startCal.get(Calendar.DAY_OF_MONTH) == cal.get(Calendar.DAY_OF_MONTH)
                            }
                            else -> dDays % interval == 0
                        }
                    }
                    RepeatRule.NONE -> false
                }
            }
        }
        if (!matchesRule(targetCal)) return false
        // Enforce repeatEndCount if configured (bounded scan up to 400 days to stay fast)
        if (task.repeatEndCount > 0 && diffDays > 0) {
            var count = 1 // origin dateIso counts as #1
            val probe = fromIso(task.dueDateIso) ?: return true
            val limit = diffDays.coerceAtMost(400)
            for (step in 1..limit) {
                probe.add(Calendar.DAY_OF_YEAR, 1)
                if (matchesRule(probe)) {
                    count++
                    if (count > task.repeatEndCount) return false
                }
            }
        }
        return true
    }

    fun daysUntil(iso: String): Int? {
        val target = fromIso(iso) ?: return null
        val diffMs = target.timeInMillis - todayCalendar().timeInMillis
        return kotlin.math.round(diffMs / 86_400_000.0).toInt()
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

    fun habitOccursOnDate(habit: HabitItem, dateIso: String): Boolean {
        if (dateIso.isBlank()) return true
        val targetCal = (fromIso(dateIso) ?: return true).apply {
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayMs = 24L * 60L * 60L * 1000L

        if (habit.startDateIso.isNotBlank()) {
            if (dateIso < habit.startDateIso) return false
            if (habit.goalDays > 0) {
                val startCal = fromIso(habit.startDateIso)?.apply {
                    set(Calendar.HOUR_OF_DAY, 12)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                if (startCal != null) {
                    val diffDays = Math.round((targetCal.timeInMillis - startCal.timeInMillis) / dayMs.toFloat())
                    if (diffDays < 0 || diffDays >= habit.goalDays) return false
                }
            }
        }

        return when (habit.frequency) {
            HabitFrequency.DAILY -> true
            HabitFrequency.WEEKLY -> {
                if (habit.weeklyDays.isEmpty()) true
                else targetCal.get(Calendar.DAY_OF_WEEK) in habit.weeklyDays
            }
            HabitFrequency.INTERVAL -> {
                val step = habit.intervalDays.coerceAtLeast(1)
                val baseIso = habit.startDateIso.ifBlank { dateIso }
                val startCal = fromIso(baseIso)?.apply {
                    set(Calendar.HOUR_OF_DAY, 12)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                } ?: return true
                val diffDays = Math.round((targetCal.timeInMillis - startCal.timeInMillis) / dayMs.toFloat())
                diffDays >= 0 && diffDays % step == 0
            }
        }
    }

    fun isTaskDoneOnDate(task: TaskItem, dateIso: String): Boolean =
        if (task.repeatRule == RepeatRule.NONE) task.completed
        else dateIso in task.completedDates

    fun isSubtaskDoneOnDate(task: TaskItem, subtask: SubtaskItem, dateIso: String): Boolean =
        if (task.repeatRule == RepeatRule.NONE) subtask.completed
        else dateIso in (task.subtaskDoneDates[subtask.id] ?: emptyList())

    fun isTaskOverdue(task: TaskItem, todayIso: String): Boolean =
        !task.wontDo &&
            task.dueDateIso.isNotBlank() &&
            !isTaskDoneOnDate(task, todayIso) &&
            task.repeatRule == RepeatRule.NONE &&
            task.dueDateIso < todayIso

    fun isTaskDueToday(task: TaskItem, todayIso: String): Boolean =
        !task.wontDo &&
            task.dueDateIso.isNotBlank() &&
            (isTaskOverdue(task, todayIso) || taskOccursOnDate(task, todayIso))

    fun effectiveDueDateIso(task: TaskItem, todayIso: String): String {
        if (task.dueDateIso.isBlank() || task.repeatRule == RepeatRule.NONE) return task.dueDateIso
        if (task.dueDateIso >= todayIso) return task.dueDateIso
        if (taskOccursOnDate(task, todayIso)) return todayIso
        val probe = fromIso(todayIso) ?: return task.dueDateIso
        for (step in 1..400) {
            probe.add(Calendar.DAY_OF_YEAR, 1)
            val cand = toIso(probe)
            if (taskOccursOnDate(task, cand)) return cand
        }
        return task.dueDateIso
    }

    fun nextOccurrenceAfter(task: TaskItem, afterIso: String): String {
        if (task.dueDateIso.isBlank() || task.repeatRule == RepeatRule.NONE) return task.dueDateIso
        val probe = fromIso(afterIso) ?: return afterIso
        for (step in 1..400) {
            probe.add(Calendar.DAY_OF_YEAR, 1)
            val cand = toIso(probe)
            if (taskOccursOnDate(task, cand)) return cand
        }
        return afterIso
    }

    fun displayTaskTrailingLabel(
        task: TaskItem,
        todayIso: String,
        isAr: Boolean,
        is24h: Boolean,
        countdownMode: Boolean = false
    ): String {
        if (!task.isAllDay && task.startMinutes != null && !isTaskOverdue(task, todayIso)) {
            return formatMinutes(task.startMinutes, is24h)
        }
        val eff = effectiveDueDateIso(task, todayIso)
        return if (eff.isNotBlank()) friendlyDateLabel(eff, isAr, countdownMode) else ""
    }

    fun toggleTaskCompletion(task: TaskItem, dateIso: String, forceDone: Boolean? = null): TaskItem {
        return if (task.repeatRule != RepeatRule.NONE) {
            val wasDone = dateIso in task.completedDates
            val nextDone = forceDone ?: !wasDone
            val nextDates = if (nextDone) (task.completedDates + dateIso).distinct() else (task.completedDates - dateIso)
            task.copy(completed = false, completedDates = nextDates)
        } else {
            val nextDone = forceDone ?: !task.completed
            task.copy(completed = nextDone)
        }
    }

    /**
     * Completes or toggles [targetId] on [dateIso].
     * For recurring tasks, marking [dateIso] DONE detaches it into a standalone completed task
     * (`repeatRule = NONE`, fresh UUID, `dueDateIso = dateIso`) and adds [dateIso] to `excludedDates`
     * on the recurring series so future occurrences stay completely separate and unchecked.
     */
    fun completeTaskListDetached(
        tasks: List<TaskItem>,
        targetId: String,
        dateIso: String,
        forceDone: Boolean? = null
    ): List<TaskItem> {
        val out = mutableListOf<TaskItem>()
        for (t in tasks) {
            if (t.id != targetId) {
                out.add(t)
                continue
            }
            if (t.repeatRule == RepeatRule.NONE) {
                val nextDone = forceDone ?: !t.completed
                out.add(t.copy(completed = nextDone))
            } else {
                val alreadyDone = dateIso in t.completedDates
                val nextDone = forceDone ?: !alreadyDone
                if (nextDone) {
                    val anySubDoneToday = t.subtasks.any { sub ->
                        dateIso in (t.subtaskDoneDates[sub.id] ?: emptyList())
                    }
                    val detached = t.copy(
                        id = UUID.randomUUID().toString(),
                        completed = true,
                        dueDateIso = dateIso,
                        endDateIso = if (t.endDateIso.isNotBlank()) dateIso else "",
                        repeatRule = RepeatRule.NONE,
                        repeatInterval = 1,
                        repeatDays = emptyList(),
                        repeatMonthDays = emptyList(),
                        repeatEndIso = "",
                        repeatEndCount = 0,
                        excludedDates = emptyList(),
                        completedDates = emptyList(),
                        subtasks = t.subtasks.map { sub ->
                            val wasDoneToday = dateIso in (t.subtaskDoneDates[sub.id] ?: emptyList())
                            sub.copy(
                                id = UUID.randomUUID().toString(),
                                completed = if (anySubDoneToday) wasDoneToday else true
                            )
                        },
                        subtaskDoneDates = emptyMap(),
                        parentTaskId = null
                    )
                    val cleanedSubDates = t.subtaskDoneDates
                        .mapValues { (_, ds) -> ds - dateIso }
                        .filterValues { it.isNotEmpty() }
                    val updatedSeries = t.copy(
                        completed = false,
                        completedDates = t.completedDates - dateIso,
                        excludedDates = (t.excludedDates + dateIso).distinct(),
                        subtasks = t.subtasks.map { it.copy(completed = false) },
                        subtaskDoneDates = cleanedSubDates
                    )
                    out.add(detached)
                    out.add(updatedSeries)
                } else {
                    val cleanedSubDates = t.subtaskDoneDates
                        .mapValues { (_, ds) -> ds - dateIso }
                        .filterValues { it.isNotEmpty() }
                    out.add(
                        t.copy(
                            completed = false,
                            completedDates = t.completedDates - dateIso,
                            subtaskDoneDates = cleanedSubDates
                        )
                    )
                }
            }
        }
        return out
    }

    fun computeStreakForHabit(habit: HabitItem): Int {
        if (habit.completedDates.isEmpty()) return 0
        val doneSet = habit.completedDates.toSet()
        val skipSet = habit.skippedDates.toSet()
        var streak = 0
        val cursor = todayCalendar()
        val todayStr = toIso(cursor)
        if (!doneSet.contains(todayStr) && !skipSet.contains(todayStr)) {
            cursor.add(Calendar.DAY_OF_MONTH, -1)
        }
        var guard = 0
        while (guard < 3650) {
            val iso = toIso(cursor)
            if (habit.startDateIso.isNotBlank() && iso < habit.startDateIso) break
            when {
                doneSet.contains(iso) -> streak++
                skipSet.contains(iso) -> { /* skip preserves streak */ }
                !habitOccursOnDate(habit, iso) -> { /* off/rest day preserves streak */ }
                else -> break
            }
            cursor.add(Calendar.DAY_OF_MONTH, -1)
            guard++
        }
        return streak
    }

    fun computeStreak(completedDates: List<String>, skippedDates: List<String> = emptyList()): Int {
        if (completedDates.isEmpty()) return 0
        val doneSet = completedDates.toSet()
        val skipSet = skippedDates.toSet()
        var streak = 0
        val cursor = todayCalendar()
        val todayStr = toIso(cursor)
        if (!doneSet.contains(todayStr) && !skipSet.contains(todayStr)) {
            cursor.add(Calendar.DAY_OF_MONTH, -1)
        }
        var guard = 0
        while (guard < 3650) {
            val iso = toIso(cursor)
            if (doneSet.contains(iso)) {
                streak++
            } else if (!skipSet.contains(iso)) {
                break
            }
            cursor.add(Calendar.DAY_OF_MONTH, -1)
            guard++
        }
        return streak
    }

    fun todayCompletionPercent(tasks: List<TaskItem>): Int {
        val today = todayIso()
        val active = tasks.filter { !it.wontDo && (it.dueDateIso.isBlank() || it.dueDateIso == today) }
        if (active.isEmpty()) return 0
        val done = active.count { it.completed }
        return ((done * 100f) / active.size).toInt().coerceIn(0, 100)
    }

    fun friendlyDateLabel(iso: String, isAr: Boolean, countdownMode: Boolean = false): String {
        if (iso.isBlank()) return if (isAr) "بدون تاريخ" else "No date"
        if (countdownMode) {
            val diff = daysUntil(iso)
            if (diff != null) {
                return when {
                    diff == 0 -> if (isAr) "اليوم" else "Today"
                    diff == 1 -> if (isAr) "متبقي يوم" else "1d left"
                    diff > 1 -> if (isAr) "متبقي $diff يوم" else "${diff}d left"
                    else -> if (isAr) "متأخر ${-diff} يوم" else "${-diff}d overdue"
                }
            }
        }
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
        "🎨", "🎵", "💻", "🧹", "💊", "☀️", "🌙", "☕",
        "📝", "❤️", "😊", "🏆", "🚀", "📖", "⏱️", "📵"
    )

    val monogramColors = listOf(
        "#7C3AED", "#A78BFA", "#4C1D95", "#2563EB", "#0D9488",
        "#16A34A", "#D97706", "#DC2626", "#DB2777", "#64748B"
    )

    val goalUnits = listOf("Count", "Cup", "Milliliter", "Minute", "Hour", "Kilometer", "Page")

    val quotes = listOf(
        "Show up every single day.",
        "Small gains compound.",
        "Consistency beats intensity.",
        "Guard your attention.",
        "One step at a time."
    )

    val categories = listOf("Suggested", "Health", "Sports", "Mindset")

    // Streamlined essential presets only (removed filler)
    val presets = listOf(
        HabitPreset("Drink Water", "شرب الماء", "💧", "Health", HabitSection.MORNING, "Hydration fuels focus."),
        HabitPreset("Read 20 min", "قراءة 20 دقيقة", "📚", "Mindset", HabitSection.NIGHT, "One chapter a day."),
        HabitPreset("Workout", "تمرين رياضي", "🏋️", "Sports", HabitSection.AFTERNOON, "Consistency beats intensity."),
        HabitPreset("Morning Walk", "المشي صباحاً", "🚶", "Sports", HabitSection.MORNING, "Clear mind, active body."),
        HabitPreset("Early to Bed", "النوم باكراً", "😴", "Health", HabitSection.NIGHT, "Protect your sleep."),
        HabitPreset("Journaling", "كتابة اليوميات", "✍️", "Suggested", HabitSection.NIGHT, "Reflect to grow.")
    )
}
