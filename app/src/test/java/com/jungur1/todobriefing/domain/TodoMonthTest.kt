package com.jungur1.todobriefing.domain

import com.jungur1.todobriefing.model.BriefingTodo
import com.jungur1.todobriefing.model.TaskDetails
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class TodoMonthTest {
    private val today = LocalDate.parse("2026-12-17")
    private val task = BriefingTodo("a", "A", date = "2026-12-16", listName = "학교")
    private fun month(vararg items: BriefingTodo) =
        todoMonth(YearMonth.from(today), today, items.toList())

    @Test fun pastUsesAllCategoriesButOnlyCountsUnfinished() {
        val day = month(
            task, task.copy(id = "b", isDone = true), task.copy(id = "c", listName = "집"),
            task.copy(id = "d", date = "2026-11-16")
        )[15]
        assertTrue(day.showRing)
        assertFalse(day.showCheck)
        assertEquals(mapOf("학교" to 2, "집" to 1), day.categories)
        assertEquals(3, day.total)
        assertEquals(2, day.count)
        assertTrue(day.description.contains("학교 2개"))
        assertTrue(day.description.contains("남은 할 일 2개"))
    }

    @Test fun completedDayHasCheckWhileEmptyDayDoesNot() {
        val days = month(task.copy(isDone = true, listName = null))
        assertFalse(days[15].showRing)
        assertTrue(days[15].showCheck)
        assertTrue(days[15].description.contains("모두 완료"))
        assertFalse(days[14].showCheck)
        assertEquals(0, days[15].count)
        assertEquals(1, days[15].categories.size)
        assertFalse(days[14].showRing)
        assertEquals(0, days[14].count)
    }

    @Test fun todayCountsRemainingAndTomorrowCountsScheduled() {
        val done = task.copy(date = today.toString(), isDone = true)
        val days = month(done, done.copy(id = "b", date = "2026-12-18"))
        assertFalse(days[16].showRing)
        assertEquals(0, days[16].count)
        assertFalse(days[17].showRing)
        assertEquals(1, days[17].count)
        assertTrue(days[17].description.contains("예정 1개"))
    }

    @Test fun scheduledDatesMatchListAndDoNotIncludeBacklogOrSkippedRoutine() {
        val weekly = task.copy(isDailyRoutine = true,
            details = TaskDetails(weekdays = setOf(3, 5), skip = "2026-12-18"))
        val days = month(weekly, task.copy(id = "b", date = "backlog"))
        assertEquals(listOf(16, 23, 25, 30), days.filter { it.total > 0 }.map { it.date.dayOfMonth })
    }

    @Test fun leapDayAndYearBoundary() {
        val leap = todoMonth(YearMonth.of(2024, 2), today,
            listOf(task.copy(date = "2024-02-29")))
        assertEquals(29, leap.size)
        assertTrue(leap.last().showRing)
        val january = todoMonth(YearMonth.of(2027, 1), today,
            listOf(task.copy(date = "2027-01-01")))
        assertEquals(1, january.first().count)
        assertFalse(january.first().showRing)
    }

    @Test fun routineRolloverKeepsCompletedAndSkippedDatesSeparateFromToday() {
        val routine = task.copy(date = "2026-12-14", isDailyRoutine = true, isDone = true)
        val skip = routine.copy(id = "skip", details = TaskDetails(skip = "2026-12-16"))
        val rolled = BriefingEngine.rolloverIfNeeded("2026-12-16", today.toString(), listOf(routine, skip)).second
        val days = month(*rolled.toTypedArray())
        assertEquals(1, days[15].total)
        assertEquals(0, days[15].remaining)
        assertEquals(2, days[16].remaining)
        assertEquals(2, days[17].count)
        assertTrue(calendarTodosForDay(rolled, "2026-12-16", today.toString()).single().isDone)
        assertEquals(2, month(*rolled.map { it.copy(isDone = true) }.toTypedArray())[14].remaining)
    }
}
