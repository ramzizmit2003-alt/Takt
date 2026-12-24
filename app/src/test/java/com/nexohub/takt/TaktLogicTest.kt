package com.nexohub.takt

import com.nexohub.takt.data.*
import org.junit.Assert.assertEquals
import org.junit.Test

class TaktLogicTest {
    @Test
    fun resizeDuration_quarterHourStepsAndBounds() {
        assertEquals(75, TaktLogic.resizeDurationQuarterHour(60, 1))
        assertEquals(45, TaktLogic.resizeDurationQuarterHour(60, -1))
        assertEquals(15, TaktLogic.resizeDurationQuarterHour(15, -2))
    }

    @Test
    fun applyQuadrantTarget_updatesPriorityAndDate() {
        val t = TaskItem("1", "Test")
        val moved = TaktLogic.applyQuadrantTarget(t, MatrixQuadrant.Q1_DO_FIRST, "2026-12-24", "2026-12-27")
        assertEquals(TaskPriority.HIGH, moved.priority)
        assertEquals("2026-12-24", moved.dueDateIso)
    }

    @Test
    fun toggleHabitDate_tracksStreakAndDates() {
        val h = HabitItem("h1", "Read", streakDays = 0)
        val done = TaktLogic.toggleHabitDate(h, "2026-12-24")
        assertEquals(1, done.streakDays)
        assertEquals(listOf("2026-12-24"), done.completedDates)
        val undone = TaktLogic.toggleHabitDate(done, "2026-12-24")
        assertEquals(0, undone.streakDays)
        assertEquals(emptyList<String>(), undone.completedDates)
    }

    @Test
    fun formatMinutes_supports12hAnd24h() {
        assertEquals("16:30", TaktLogic.formatMinutes(16 * 60 + 30, true))
        assertEquals("4:30 PM", TaktLogic.formatMinutes(16 * 60 + 30, false))
    }
}
