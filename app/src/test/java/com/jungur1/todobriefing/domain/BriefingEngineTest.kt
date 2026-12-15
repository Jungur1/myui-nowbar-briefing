package com.jungur1.todobriefing.domain

import com.jungur1.todobriefing.model.BriefingSettings
import com.jungur1.todobriefing.model.BriefingTodo
import com.jungur1.todobriefing.model.CalendarEvent
import com.jungur1.todobriefing.model.ChipFormat
import com.jungur1.todobriefing.model.DisplayWindowPolicy
import com.jungur1.todobriefing.model.HomeSection
import com.jungur1.todobriefing.model.TimeOfDaySlot
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BriefingEngineTest {

    @Test
    fun todoCompletionPercent_calculatesByTodoCompletionNotTime() {
        assertEquals(0, BriefingEngine.calculateTodoCompletionPercent(emptyList()))

        val todos = listOf(
            BriefingTodo("1", "A", isDone = true),
            BriefingTodo("2", "B", isDone = false),
            BriefingTodo("3", "C", isDone = false)
        )
        assertEquals(33, BriefingEngine.calculateTodoCompletionPercent(todos))

        val twoDone = todos.mapIndexed { i, t -> if (i < 2) t.copy(isDone = true) else t }
        assertEquals(67, BriefingEngine.calculateTodoCompletionPercent(twoDone))

        val allDone = todos.map { it.copy(isDone = true) }
        assertEquals(100, BriefingEngine.calculateTodoCompletionPercent(allDone))
    }

    @Test
    fun milestonePoints_scalesWithTodoCountUpToFive() {
        assertEquals(emptyList<Int>(), BriefingEngine.buildMilestonePoints(emptyList()))
        val twoTodos = listOf(BriefingTodo("1", "A"), BriefingTodo("2", "B"))
        assertEquals(listOf(50, 100), BriefingEngine.buildMilestonePoints(twoTodos))

        val sevenTodos = (1..7).map { BriefingTodo("$it", "Task $it") }
        assertEquals(listOf(20, 40, 60, 80, 100), BriefingEngine.buildMilestonePoints(sevenTodos))
    }

    @Test
    fun chipText_autoGeneratesAndEnforcesSevenCharLimit() {
        val todos = listOf(
            BriefingTodo("1", "A", isDone = false),
            BriefingTodo("2", "B", isDone = true)
        )
        val defaultSettings = BriefingSettings(chipFormat = ChipFormat.REMAINING_TODOS)
        assertEquals("할일 1", BriefingEngine.buildChipText(todos, emptyList(), defaultSettings, 0L))

        val allDone = todos.map { it.copy(isDone = true) }
        assertEquals("오늘 완료", BriefingEngine.buildChipText(allDone, emptyList(), defaultSettings, 0L))

        val pctSettings = BriefingSettings(chipFormat = ChipFormat.COMPLETION_PERCENT)
        assertEquals("50%", BriefingEngine.buildChipText(todos, emptyList(), pctSettings, 0L))

        val longManual = BriefingSettings(
            useManualOverride = true,
            manualChipText = "아주긴상태바칩텍스트입니다"
        )
        val truncated = BriefingEngine.buildChipText(todos, emptyList(), longManual, 0L)
        assertTrue(truncated.length <= BriefingEngine.MAX_CHIP_LENGTH)
        assertTrue(truncated.endsWith("…"))
    }

    @Test
    fun keyThreeLines_prioritizesUpcomingEventAndPriorityTodos() {
        val now = 1_000_000L
        val events = listOf(
            CalendarEvent(1L, "팀 미팅", now + 3_600_000L, now + 7_200_000L)
        )
        val todos = listOf(
            BriefingTodo("1", "일반 작업", isDone = false, isPriority = false, createdAt = 1L),
            BriefingTodo("2", "핵심 보고서", isDone = false, isPriority = true, createdAt = 2L),
            BriefingTodo("3", "완료된 작업", isDone = true, isPriority = true, createdAt = 0L)
        )
        val lines = BriefingEngine.buildKeyThreeLines(todos, events, now)
        assertEquals(3, lines.size)
        assertTrue(lines[0].contains("팀 미팅"))
        assertTrue(lines[1].contains("핵심 보고서"))
        assertTrue(lines[2].contains("일반 작업"))
    }

    @Test
    fun rolloverIfNeeded_carriesIncompleteTodosToNewDate() {
        val todos = listOf(
            BriefingTodo("1", "어제 완료", isDone = true),
            BriefingTodo("2", "미완료 이월", isDone = false)
        )
        val (sameDate, sameList) = BriefingEngine.rolloverIfNeeded("2026-12-15", "2026-12-15", todos)
        assertEquals("2026-12-15", sameDate)
        assertEquals(2, sameList.size)

        val (newDate, rolledList) = BriefingEngine.rolloverIfNeeded("2026-12-15", "2026-12-16", todos)
        assertEquals("2026-12-16", newDate)
        assertEquals(1, rolledList.size)
        assertEquals("미완료 이월", rolledList.first().title)
    }

    @Test
    fun timeOfDayAndDisplayWindow_workAsExpected() {
        assertEquals(TimeOfDaySlot.MORNING, BriefingEngine.resolveTimeOfDaySlot(8))
        assertEquals(TimeOfDaySlot.AFTERNOON, BriefingEngine.resolveTimeOfDaySlot(14))
        assertEquals(TimeOfDaySlot.EVENING, BriefingEngine.resolveTimeOfDaySlot(19))
        assertEquals(TimeOfDaySlot.NIGHT, BriefingEngine.resolveTimeOfDaySlot(23))
        assertEquals(TimeOfDaySlot.NIGHT, BriefingEngine.resolveTimeOfDaySlot(2))

        assertTrue(BriefingEngine.isWithinDisplayWindow(2, DisplayWindowPolicy.ALWAYS))
        assertFalse(BriefingEngine.isWithinDisplayWindow(2, DisplayWindowPolicy.ACTIVE_HOURS))
        assertTrue(BriefingEngine.isWithinDisplayWindow(10, DisplayWindowPolicy.ACTIVE_HOURS))
    }

    @Test
    fun compareSemVer_handlesTagPrefixesAndMultiDigitParts() {
        assertTrue(BriefingEngine.compareSemVer("v0.3.0", "0.2.0") > 0)
        assertTrue(BriefingEngine.compareSemVer("v0.10.0", "0.2.9") > 0)
        assertEquals(0, BriefingEngine.compareSemVer("v0.2.0", "0.2.0"))
        assertTrue(BriefingEngine.compareSemVer("0.1.9", "0.2.0") < 0)
    }

    @Test
    fun parseBulkTodos_stripsCommonBulletsAndDeduplicates() {
        val raw = """
            - 첫 번째 할 일
            • 두 번째 할 일
            1. 세 번째 할 일
            - 첫 번째 할 일
        """.trimIndent()
        assertEquals(
            listOf("첫 번째 할 일", "두 번째 할 일", "세 번째 할 일"),
            BriefingEngine.parseBulkTodos(raw)
        )
    }

    @Test
    fun timeBasedBriefingMessage_adaptsToMorningBusyAndEveningCompletion() {
        val busyMorningTodos = (1..6).map {
            BriefingTodo("$it", "할 일 $it", isDone = false, isPriority = it <= 2)
        }
        val morningCopy = BriefingEngine.buildTimeBasedBriefingMessage(
            slot = TimeOfDaySlot.MORNING,
            todos = busyMorningTodos
        )
        assertTrue(morningCopy.headline.contains("6개"))
        assertEquals("바쁜 아침", morningCopy.toneLabel)

        val highCompletionTodos = listOf(
            BriefingTodo("1", "A", isDone = true),
            BriefingTodo("2", "B", isDone = true),
            BriefingTodo("3", "C", isDone = true),
            BriefingTodo("4", "D", isDone = false)
        )
        val eveningEncourage = BriefingEngine.buildTimeBasedBriefingMessage(
            slot = TimeOfDaySlot.EVENING,
            todos = highCompletionTodos
        )
        assertEquals("격려", eveningEncourage.toneLabel)
        assertTrue(eveningEncourage.headline.contains("3/4"))

        val lowCompletionTodos = listOf(
            BriefingTodo("1", "A", isDone = true),
            BriefingTodo("2", "B", isDone = false),
            BriefingTodo("3", "C", isDone = false),
            BriefingTodo("4", "D", isDone = false)
        )
        val eveningNudge = BriefingEngine.buildTimeBasedBriefingMessage(
            slot = TimeOfDaySlot.EVENING,
            todos = lowCompletionTodos
        )
        assertEquals("재촉", eveningNudge.toneLabel)
        assertTrue(eveningNudge.headline.contains("3개"))
    }

    @Test
    fun morningAlarmMillisAndFormatting_scheduleNextOccurrence() {
        val baseCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 16, 7, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val sameDayTrigger = BriefingEngine.computeNextMorningAlarmMillis(7, 30, baseCal.timeInMillis)
        val sameDayCal = Calendar.getInstance().apply { timeInMillis = sameDayTrigger }
        assertEquals(16, sameDayCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(7, sameDayCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, sameDayCal.get(Calendar.MINUTE))

        val nextDayTrigger = BriefingEngine.computeNextMorningAlarmMillis(6, 45, baseCal.timeInMillis)
        val nextDayCal = Calendar.getInstance().apply { timeInMillis = nextDayTrigger }
        assertEquals(17, nextDayCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(6, nextDayCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(45, nextDayCal.get(Calendar.MINUTE))

        assertEquals("오전 07:30", BriefingEngine.formatAlarmTimeKorean(7, 30))
        assertEquals("오후 01:05", BriefingEngine.formatAlarmTimeKorean(13, 5))
    }

    @Test
    fun homeSectionNormalizeOrder_preservesCustomOrderAndAddsMissing() {
        val custom = listOf(HomeSection.TOMORROW_EVENTS, HomeSection.TODOS)
        val normalized = HomeSection.normalizeOrder(custom)
        assertEquals(
            listOf(
                HomeSection.TOMORROW_EVENTS,
                HomeSection.TODOS,
                HomeSection.WEATHER,
                HomeSection.TODAY_EVENTS
            ),
            normalized
        )
    }
}
