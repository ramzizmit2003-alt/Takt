package com.nexohub.takt

import com.nexohub.takt.data.Quadrant
import com.nexohub.takt.data.TaktDates
import com.nexohub.takt.data.TaktPrioritySync
import com.nexohub.takt.data.TaktQuickParse
import com.nexohub.takt.data.TaskPriority
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TaktLogicTest {

    @Test
    fun testQuickParseTomorrowTimeAndTag() {
        val parsed = TaktQuickParse.parse("gym tomorrow 6pm #health")
        assertEquals("gym", parsed.cleanTitle)
        assertEquals(TaktDates.offsetFromTodayIso(1), parsed.dueDateIso)
        assertEquals(18 * 60, parsed.startMinutes)
        assertEquals("health", parsed.tag)
    }

    @Test
    fun testPriorityQuadrantSync() {
        assertEquals(Quadrant.DO_FIRST, TaktPrioritySync.priorityToQuadrant(TaskPriority.HIGH))
        assertEquals(TaskPriority.MEDIUM, TaktPrioritySync.quadrantToPriority(Quadrant.SCHEDULE))
    }

    @Test
    fun testStreakWithSkipPreservesStreak() {
        val today = TaktDates.todayIso()
        val yesterday = TaktDates.offsetFromTodayIso(-1)
        val twoDaysAgo = TaktDates.offsetFromTodayIso(-2)
        val streak = TaktDates.computeStreak(
            completedDates = listOf(today, twoDaysAgo),
            skippedDates = listOf(yesterday)
        )
        assertEquals(2, streak)
    }

    @Test
    fun testWeekDaysCountIsSeven() {
        val days = TaktDates.weekDaysIso(0)
        assertEquals(7, days.size)
        assertNotNull(TaktDates.fromIso(days.first()))
        assertTrue(TaktDates.weekNumber(0) >= 1)
    }
}
