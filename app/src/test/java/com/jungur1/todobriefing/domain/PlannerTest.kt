package com.jungur1.todobriefing.domain

import com.jungur1.todobriefing.model.*
import org.junit.Assert.*
import org.junit.Test

class PlannerTest {
    private val task=BriefingTodo("a","A",date="2026-12-01",isDailyRoutine=true,
        details=TaskDetails(weekdays=setOf(1,3,5),steps=listOf(Step("준비",true))))
    @Test fun weeklyAndSkip() {
        val tasks=listOf(task,task.copy(id="b",date="backlog"))
        assertEquals(listOf(task),BriefingEngine.todosForDay(tasks,"2026-12-16"))
        assertTrue(BriefingEngine.todosForDay(tasks,"2026-12-17").isEmpty())
        assertFalse(task.details.copy(skip="2026-12-18").matches("2026-12-18"))
        assertTrue(task.details.copy(skip="2026-12-18").matches("2026-12-21"))
        assertEquals(0,BriefingEngine.calculateTodoCompletionPercent(listOf(task)))
    }
    @Test fun monthlyAndTimer() {
        val d=TaskDetails(monthDay=31,started=100,elapsed=50)
        assertFalse(d.matches("2026-11-30"))
        assertTrue(d.matches("2026-12-31"))
        assertEquals(150L,d.duration(200))
        assertFalse(BriefingEngine.rolloverIfNeeded("2026-12-16","2026-12-17",listOf(task)).second.single().details.steps.single().checked)
    }
}
