package com.nexohub.takt

import com.nexohub.takt.data.*
import org.junit.Assert.assertEquals
import org.junit.Test

class TaktLogicTest {
    @Test
    fun classifyQuadrant_urgentImportant_returnsDoFirst() {
        val t = TaskItem("1", "Ship APK", priority = TaskPriority.HIGH, dueDateIso = "2026-12-24")
        assertEquals(MatrixQuadrant.Q1_DO_FIRST, TaktLogic.classifyQuadrant(t, "2026-12-24", "2026-12-25"))
    }

    @Test
    fun classifyQuadrant_importantNotUrgent_returnsSchedule() {
        val t = TaskItem("2", "Plan Folio", priority = TaskPriority.MEDIUM, dueDateIso = "2026-12-30")
        assertEquals(MatrixQuadrant.Q2_SCHEDULE, TaktLogic.classifyQuadrant(t, "2026-12-24", "2026-12-25"))
    }

    @Test
    fun toggleHabitToday_incrementsAndRevertsStreak() {
        val h = HabitItem("h1", "Read", streakDays = 3, doneToday = false)
        val done = TaktLogic.toggleHabitToday(h)
        assertEquals(true, done.doneToday)
        assertEquals(4, done.streakDays)
        val reverted = TaktLogic.toggleHabitToday(done)
        assertEquals(false, reverted.doneToday)
        assertEquals(3, reverted.streakDays)
    }

    @Test
    fun completionPercent_handlesEmptyAndMixed() {
        assertEquals(0, TaktLogic.completionPercent(emptyList()))
        val list = listOf(
            TaskItem("1", "A", completed = true),
            TaskItem("2", "B", completed = false)
        )
        assertEquals(50, TaktLogic.completionPercent(list))
    }
}
