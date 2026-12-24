package com.nexohub.takt

import com.nexohub.takt.data.TaktDates
import com.nexohub.takt.data.TaskItem
import com.nexohub.takt.data.TaskPriority
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TaktLogicTest {

    @Test
    fun completionPercentCalculatesAccurately() {
        assertEquals(0, TaktDates.todayCompletionPercent(emptyList()))
        val tasks = listOf(
            TaskItem(title = "A", completed = true, priority = TaskPriority.HIGH),
            TaskItem(title = "B", completed = false, priority = TaskPriority.LOW),
            TaskItem(title = "C", completed = true, priority = TaskPriority.NONE),
            TaskItem(title = "D", completed = false, priority = TaskPriority.MEDIUM)
        )
        assertEquals(50, TaktDates.todayCompletionPercent(tasks))
    }

    @Test
    fun weekStartsOnSundayWithSevenDays() {
        val days = TaktDates.weekDaysIso(0)
        assertEquals(7, days.size)
        assertEquals("Sun", TaktDates.shortDayName(days.first()))
        assertEquals("Sat", TaktDates.shortDayName(days.last()))
    }

    @Test
    fun formatMinutesRespects12hAnd24h() {
        assertEquals("14:30", TaktDates.formatMinutes(14 * 60 + 30, is24Hour = true))
        assertEquals("2:30 PM", TaktDates.formatMinutes(14 * 60 + 30, is24Hour = false))
        assertEquals("9 AM", TaktDates.formatMinutes(9 * 60, is24Hour = false))
    }

    @Test
    fun computeStreakCountsConsecutiveDays() {
        val today = TaktDates.todayIso()
        val yesterday = TaktDates.offsetFromTodayIso(-1)
        val twoDaysAgo = TaktDates.offsetFromTodayIso(-2)
        assertEquals(3, TaktDates.computeStreak(listOf(today, yesterday, twoDaysAgo)))
        assertEquals(0, TaktDates.computeStreak(emptyList()))
    }

    @Test
    fun habitCatalogContainsRichEmojiSet() {
        assertTrue(com.nexohub.takt.data.TaktHabitCatalog.emojis.size >= 40)
        assertTrue(com.nexohub.takt.data.TaktHabitCatalog.presets.size >= 10)
    }
}
