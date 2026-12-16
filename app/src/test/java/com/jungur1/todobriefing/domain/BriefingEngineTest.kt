package com.jungur1.todobriefing.domain

import com.jungur1.todobriefing.model.BriefingSettings
import com.jungur1.todobriefing.model.BriefingSyncErrorKind
import com.jungur1.todobriefing.model.BriefingSyncSourceMode
import com.jungur1.todobriefing.model.CalendarLoadStatus
import com.jungur1.todobriefing.model.BriefingTodo
import com.jungur1.todobriefing.model.CalendarEvent
import com.jungur1.todobriefing.model.ChipFormat
import com.jungur1.todobriefing.model.DailyCompletionRecord
import com.jungur1.todobriefing.model.DisplayWindowPolicy
import com.jungur1.todobriefing.model.HomeSection
import com.jungur1.todobriefing.model.TimeOfDaySlot
import com.jungur1.todobriefing.model.WeatherInfo
import com.jungur1.todobriefing.ui.theme.TimePalettes
import androidx.compose.ui.graphics.luminance
import com.jungur1.todobriefing.ui.choiceTextColor
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BriefingEngineTest {
    @Test
    fun orderEventsForDisplay_upcomingFirstThenPassedFromEarliest() {
        val h = 60L * 60_000L
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 16, 15, 0, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val morning = CalendarEvent(1L, "아침 수업", now - 6 * h, now - 5 * h)
        val lunch = CalendarEvent(2L, "점심 약속", now - 3 * h, now - 2 * h)
        val ongoing = CalendarEvent(3L, "실험실 미팅", now - h, now + h)
        val evening = CalendarEvent(4L, "저녁 스터디", now + 3 * h, now + 4 * h)
        val late = CalendarEvent(5L, "회의", now + 2 * h, now + 3 * h)
        val allDay = CalendarEvent(6L, "기념일", now - 15 * h, now + 9 * h, isAllDay = true)
        val ordered = BriefingEngine.orderEventsForDisplay(
            listOf(allDay, morning, lunch, ongoing, late, evening), now
        )
        assertEquals(listOf(3L, 5L, 4L, 6L, 1L, 2L), ordered.map { it.id })
    }

    @Test
    fun focusLines_keepSpecificLineAndSkipCountsAndHeader() {
        val h = 60L * 60_000L
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 16, 15, 0, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val todos = listOf(
            BriefingTodo("1", "기획안 제출", isPriority = true, due = "15:20", createdAt = 1),
            BriefingTodo("2", "메일 답장", createdAt = 2),
            BriefingTodo("3", "끝난 일", isDone = true, createdAt = 3)
        )
        val meeting = CalendarEvent(1L, "실험실 미팅", now - h, now + h)
        val lines = BriefingEngine.buildFocusLines(todos, listOf(meeting), now, listOf("기획안 제출"), "다음 일정 · 16:00 세미나")
        assertEquals(listOf("마감 임박 · 기획안 제출", "진행 중 · 실험실 미팅", "메일 답장"), lines)
        assertTrue(lines.none { "남은" in it || "다음 일정" in it })

        val single = BriefingEngine.buildFocusLines(listOf(BriefingTodo("2", "메일 답장")), emptyList(), now)
        assertEquals(listOf("메일 답장"), single)
        assertTrue(BriefingEngine.buildFocusLines(listOf(BriefingTodo("3", "끝", isDone = true)), emptyList(), now).isEmpty())
        assertTrue(BriefingEngine.buildFocusLines(emptyList(), emptyList(), now, listOf("다음 일정 · 16:00 세미나"), "다음 일정 · 16:00 세미나").isEmpty())
    }

    @Test
    fun liveWindowsRespectBoundariesAndMergeOverlaps() {
        val m = 60_000L
        val event = CalendarEvent(1L, "회의", 30*m, 60*m)
        assertTrue(BriefingSettings().eventOnly)
        assertTrue(BriefingEngine.liveWindows(listOf(event.copy(isAllDay = true))).isEmpty())
        val window = BriefingEngine.liveWindows(listOf(event)).single()
        assertFalse(15*m - 1 in window)
        assertTrue(15*m in window)
        assertTrue(65*m - 1 in window)
        assertFalse(65*m in window)
        val other = event.copy(startMillis = 70*m, endMillis = 80*m)
        assertEquals(15*m until 85*m, BriefingEngine.liveWindows(listOf(other, event)).single())
    }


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
    fun todayOnlyIncludesActiveRoutinesAndCountsAllToday() {
        val today = "2026-12-16"
        val task = BriefingTodo("1", "today", isDone = true, date = today)
        val old = task.copy(id = "2", date = "2026-12-15", isDone = false)
        val routine = old.copy(id = "3", isDailyRoutine = true)
        val future = routine.copy(id = "4", date = "2026-12-17")
        val visible = BriefingEngine.todosForDay(listOf(old, task, routine, future), today)
        assertEquals(listOf(task, routine), visible)
        assertEquals(50, BriefingEngine.calculateTodoCompletionPercent(visible))
        assertEquals(0, BriefingEngine.calculateTodoCompletionPercent(emptyList()))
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
        assertEquals(TimeOfDaySlot.DAWN, BriefingEngine.resolveTimeOfDaySlot(0))
        assertEquals(TimeOfDaySlot.DAWN, BriefingEngine.resolveTimeOfDaySlot(4))
        assertEquals(TimeOfDaySlot.MORNING, BriefingEngine.resolveTimeOfDaySlot(5))
        assertEquals(TimeOfDaySlot.MORNING, BriefingEngine.resolveTimeOfDaySlot(10))
        assertEquals(TimeOfDaySlot.LUNCH, BriefingEngine.resolveTimeOfDaySlot(11))
        assertEquals(TimeOfDaySlot.LUNCH, BriefingEngine.resolveTimeOfDaySlot(13))
        assertEquals(TimeOfDaySlot.AFTERNOON, BriefingEngine.resolveTimeOfDaySlot(14))
        assertEquals(TimeOfDaySlot.AFTERNOON, BriefingEngine.resolveTimeOfDaySlot(16))
        assertEquals(TimeOfDaySlot.EVENING, BriefingEngine.resolveTimeOfDaySlot(17))
        assertEquals(TimeOfDaySlot.EVENING, BriefingEngine.resolveTimeOfDaySlot(20))
        assertEquals(TimeOfDaySlot.NIGHT, BriefingEngine.resolveTimeOfDaySlot(21))
        assertEquals(TimeOfDaySlot.NIGHT, BriefingEngine.resolveTimeOfDaySlot(23))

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
    fun timeBasedBriefingMessage_usesTimeSlotCopyWithoutDeadlineNudges() {
        val pushyWords = listOf("재촉", "마감", "꼭", "속도", "지금 바로", "10분만", "쳐내")
        val todoSets = listOf(
            emptyList(),
            (1..6).map { BriefingTodo("$it", "할 일 $it", isDone = false, isPriority = it <= 3) },
            listOf(
                BriefingTodo("1", "A", isDone = true),
                BriefingTodo("2", "B", isDone = false),
                BriefingTodo("3", "C", isDone = false),
                BriefingTodo("4", "D", isDone = false)
            ),
            listOf(BriefingTodo("1", "A", isDone = true))
        )
        for (slot in TimeOfDaySlot.entries) {
            for (todos in todoSets) {
                val copy = BriefingEngine.buildTimeBasedBriefingMessage(slot = slot, todos = todos)
                assertEquals(slot.greeting, copy.headline)
                assertEquals("${slot.label} 브리핑", copy.toneLabel)
                val all = copy.headline + copy.subtext + copy.toneLabel
                pushyWords.forEach { word ->
                    assertFalse("'$word' 문구가 남아 있음: $all", all.contains(word))
                }
            }
        }

        val evening = BriefingEngine.buildTimeBasedBriefingMessage(
            slot = TimeOfDaySlot.EVENING,
            todos = todoSets[2]
        )
        assertTrue(evening.subtext.contains("1/4"))
        assertTrue(evening.subtext.contains("남은 3개"))
        assertNull(evening.umbrellaLine)

        val sunny = WeatherInfo(conditionText = "맑음", currentTempC = 18)
        assertEquals("맑은 새벽", BriefingEngine.buildTimeBasedBriefingMessage(TimeOfDaySlot.DAWN, emptyList(), weather = sunny).headline)
        assertEquals("맑은 점심", BriefingEngine.buildTimeBasedBriefingMessage(TimeOfDaySlot.LUNCH, emptyList(), weather = sunny).headline)
    }

    @Test
    fun umbrellaReminder_appearsOnlyWhenRainIsForecast() {
        val sunny = WeatherInfo(conditionText = "맑음", currentTempC = 3, precipitationProbability = 10, rainExpected = false)
        assertNull(BriefingEngine.buildUmbrellaReminder(sunny))
        assertNull(BriefingEngine.buildUmbrellaReminder(null))

        val rainyByFlag = WeatherInfo(conditionText = "흐림", currentTempC = 8, precipitationProbability = 70, rainExpected = true)
        val line = BriefingEngine.buildUmbrellaReminder(rainyByFlag)
        assertNotNull(line)
        assertTrue(line!!.contains("우산"))
        assertTrue(line.contains("70%"))

        val rainyByProbability = WeatherInfo(conditionText = "구름 조금", currentTempC = 8, precipitationProbability = 60)
        assertNotNull(BriefingEngine.buildUmbrellaReminder(rainyByProbability))

        val rainyByText = WeatherInfo(conditionText = "흐리고 오후에 비", currentTempC = 8)
        assertNotNull(BriefingEngine.buildUmbrellaReminder(rainyByText))

        val snowy = WeatherInfo(conditionText = "눈", currentTempC = -1)
        assertTrue(BriefingEngine.buildUmbrellaReminder(snowy)!!.contains("눈 예보"))

        val morning = BriefingEngine.buildTimeBasedBriefingMessage(
            slot = TimeOfDaySlot.MORNING,
            todos = emptyList(),
            weather = rainyByFlag
        )
        assertEquals(line, morning.umbrellaLine)
        // 우산 안내는 헤드라인 아래 보조 문장 한 줄에만 한 번 나온다.
        val firstLine = morning.subtext.lines().first()
        assertEquals(line, firstLine)
        assertEquals(1, Regex("우산").findAll(morning.subtext).count())
    }

    @Test
    fun koreanLineBreak_joinsHangulInsideWordsOnly() {
        val wrapped = KoreanLineBreak.keepWords("우산 챙기세요 (70%)")
        val wj = KoreanLineBreak.WORD_JOINER
        assertEquals("우${wj}산 챙${wj}기${wj}세${wj}요 (70%)", wrapped)
        assertEquals("우산 챙기세요 (70%)", KoreanLineBreak.strip(wrapped))
        assertEquals("abc def", KoreanLineBreak.keepWords("abc def"))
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
                HomeSection.WEEKLY,
                HomeSection.TODOS,
                HomeSection.WEATHER,
                HomeSection.TODAY_EVENTS
            ),
            normalized
        )
    }

    @Test
    fun rolloverIfNeeded_resetsDailyRoutinesAndCarriesIncomplete() {
        val todos = listOf(
            BriefingTodo("1", "영양제 먹기", isDone = true, isDailyRoutine = true),
            BriefingTodo("2", "어제 완료 일반", isDone = true, isDailyRoutine = false),
            BriefingTodo("3", "미완료 일반", isDone = false, isDailyRoutine = false)
        )
        val (newDate, rolled) = BriefingEngine.rolloverIfNeeded("2026-12-15", "2026-12-16", todos)
        assertEquals("2026-12-16", newDate)
        assertEquals(2, rolled.size)
        val routine = rolled.first { it.id == "1" }
        assertTrue(routine.isDailyRoutine)
        assertFalse(routine.isDone)
        assertTrue(rolled.any { it.id == "3" && !it.isDone })
    }

    @Test
    fun timedDue_parsesAndReflectsImminentDeadlineInChipText() {
        val nowCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 16, 17, 35, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val now = nowCal.timeInMillis
        val settings = BriefingSettings(chipFormat = ChipFormat.REMAINING_TODOS)

        val imminentTodos = listOf(
            BriefingTodo("1", "과제 제출", isDone = false, due = "18:00")
        )
        assertEquals("마감 25분", BriefingEngine.buildChipText(imminentTodos, emptyList(), settings, now))

        val overdueTodos = listOf(
            BriefingTodo("2", "메일 회신", isDone = false, due = "오후 5시")
        )
        assertEquals("마감 지남", BriefingEngine.buildChipText(overdueTodos, emptyList(), settings, now))

        val farTodos = listOf(
            BriefingTodo("3", "밤 독서", isDone = false, due = "22:00")
        )
        assertEquals("할일 1", BriefingEngine.buildChipText(farTodos, emptyList(), settings, now))

        val doneImminent = listOf(
            BriefingTodo("1", "과제 제출", isDone = true, due = "18:00")
        )
        assertEquals("오늘 완료", BriefingEngine.buildChipText(doneImminent, emptyList(), settings, now))
    }

    @Test
    fun dayCloseHistoryAndStreak_trackSevenDaysCorrectly() {
        val todos = listOf(BriefingTodo("1", "운동", isDone = true))
        assertTrue(BriefingEngine.shouldShowDayCloseCard(23, "2026-12-16", "", todos))
        assertFalse(BriefingEngine.shouldShowDayCloseCard(14, "2026-12-16", "", todos))
        assertFalse(BriefingEngine.shouldShowDayCloseCard(23, "2026-12-16", "2026-12-16", todos))

        var history = emptyList<DailyCompletionRecord>()
        for (day in 9..16) {
            history = BriefingEngine.upsertCompletionRecord(
                history = history,
                date = "2026-12-%02d".format(day),
                totalCount = 4,
                completedCount = 3
            )
        }
        assertEquals(7, history.size)
        assertEquals("2026-12-10", history.first().date)
        assertEquals("2026-12-16", history.last().date)

        val streak = BriefingEngine.calculateStreakDays(
            history = listOf(
                DailyCompletionRecord("2026-12-14", 3, 2),
                DailyCompletionRecord("2026-12-15", 3, 3)
            ),
            todayDate = "2026-12-16",
            todayTodos = todos
        )
        assertEquals(3, streak)

        val bars = BriefingEngine.buildWeeklyCompletionBars(
            history = listOf(DailyCompletionRecord("2026-12-15", 4, 2)),
            todayDate = "2026-12-16",
            todayTodos = todos
        )
        assertEquals(7, bars.size)
        assertTrue(bars.last().isToday)
        assertEquals(100, bars.last().completionPercent)
        assertEquals(50, bars[5].completionPercent)
    }

    @Test
    fun parseSharedCaptureText_splitsSingleAndBulk() {
        val (isBulkSingle, singleText) = BriefingEngine.parseSharedCaptureText(null, "우유 사기")
        assertFalse(isBulkSingle)
        assertEquals("우유 사기", singleText)

        val (isBulkMulti, multiText) = BriefingEngine.parseSharedCaptureText(
            null,
            "- 보고서 초안\n- 메일 확인\n- 자료 업로드"
        )
        assertTrue(isBulkMulti)
        assertEquals(3, multiText.lines().size)
    }

    @Test
    fun timePalettes_separateAllSixSlotsInDarkAndLightMode() {
        assertEquals(6, TimeOfDaySlot.entries.size)

        val darkPalettes = TimeOfDaySlot.entries.map { TimePalettes.forSlot(it, forceDark = true) }
        assertTrue(darkPalettes.all { it.isDark })
        assertEquals(6, darkPalettes.map { it.bgTop }.distinct().size)
        assertEquals(6, darkPalettes.map { it.accent }.distinct().size)

        val lightPalettes = TimeOfDaySlot.entries.map { TimePalettes.forSlot(it, forceDark = false) }
        assertTrue(lightPalettes.none { it.isDark })
        assertEquals(6, lightPalettes.map { it.bgTop }.distinct().size)
        assertEquals(6, lightPalettes.map { it.accent }.distinct().size)

        assertTrue(TimePalettes.forSlot(TimeOfDaySlot.DAWN).isDark)
        assertFalse(TimePalettes.forSlot(TimeOfDaySlot.LUNCH).isDark)

        val morningLight = TimePalettes.forSlot(TimeOfDaySlot.MORNING, forceDark = false)
        assertTrue(morningLight.bgTop.blue > morningLight.bgTop.red)
        assertTrue(morningLight.accent.blue > morningLight.accent.red)

        val morningDark = TimePalettes.forSlot(TimeOfDaySlot.MORNING, forceDark = true)
        assertTrue(morningDark.bgTop.blue > morningDark.bgTop.red)
        assertTrue(morningDark.accent.blue > morningDark.accent.red)

        // 시안: 새벽 인디고 · 점심 틸 · 저녁 바이올렛 · 밤 라이트블루 accent
        for (dark in listOf(false, true)) {
            val dawn = TimePalettes.forSlot(TimeOfDaySlot.DAWN, forceDark = dark).accent
            assertTrue(dawn.blue > dawn.green && dawn.red > dawn.green * 0.5f)
            val lunch = TimePalettes.forSlot(TimeOfDaySlot.LUNCH, forceDark = dark).accent
            assertTrue(lunch.green > lunch.red && lunch.green > lunch.blue * 0.9f)
            val evening = TimePalettes.forSlot(TimeOfDaySlot.EVENING, forceDark = dark).accent
            assertTrue(evening.blue > evening.green && evening.red > evening.green)
            val night = TimePalettes.forSlot(TimeOfDaySlot.NIGHT, forceDark = dark).accent
            assertTrue(night.blue > night.red && night.blue > night.green)
        }
        val nightDarkBg = TimePalettes.forSlot(TimeOfDaySlot.NIGHT, forceDark = true).bgTop
        assertTrue(nightDarkBg.red < 0.1f && nightDarkBg.blue < 0.2f)
    }

    @Test
    fun dayCloseChoicesMeetContrastTarget() {
        for (slot in TimeOfDaySlot.values()) {
            for (dark in listOf(false, true)) {
                val palette = TimePalettes.forSlot(slot, forceDark = dark)
                for (fill in listOf(palette.accent, palette.danger)) {
                    val a = fill.luminance() + 0.05f
                    val b = choiceTextColor(fill).luminance() + 0.05f
                    assertTrue(maxOf(a, b) / minOf(a, b) >= 4.5f)
                }
            }
        }
    }

    @Test
    fun weeklyPositionSurvivesNormalization() {
        val order = HomeSection.defaultOrder.reversed()
        assertEquals(order, HomeSection.normalizeOrder(order))
        assertEquals(HomeSection.WEEKLY, HomeSection.normalizeOrder(emptyList())[1])
    }

    @Test
    fun dueBadgeShowsRemainingMinutesWhenSoon() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 16, 17, 37, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val due = now + 23 * 60_000L
        assertEquals("23분 남음", BriefingEngine.formatDueBadge("18:00", due, now, isDone = false))
        assertEquals("마감 지남 · 18:00", BriefingEngine.formatDueBadge("18:00", now - 1, now, isDone = false))
        assertEquals("마감 18:00", BriefingEngine.formatDueBadge("18:00", now + 3 * 3_600_000L, now, isDone = false))
        assertEquals("마감 18:00", BriefingEngine.formatDueBadge("18:00", due, now, isDone = true))
        assertEquals("곧 마감", BriefingEngine.formatDueBadge("18:00", now + 30_000L, now, isDone = false))
    }

    @Test
    fun millisUntilNextMinuteAlignsToBoundary() {
        assertEquals(60_000L, BriefingEngine.millisUntilNextMinute(120_000L))
        assertEquals(1_000L, BriefingEngine.millisUntilNextMinute(179_000L))
    }

    @Test
    fun freshnessLabelFlagsOldOrStaleBriefing() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 16, 15, 0, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val h = 3_600_000L
        assertEquals("", BriefingEngine.buildBriefingFreshnessLabel("2026-12-16", now - h, now))
        assertEquals("4시간 전", BriefingEngine.buildBriefingFreshnessLabel("2026-12-16", now - 4 * h, now))
        assertEquals("어제 브리핑", BriefingEngine.buildBriefingFreshnessLabel("2026-12-15", now - h, now))
        assertEquals("12/13 브리핑", BriefingEngine.buildBriefingFreshnessLabel("2026-12-13", now - h, now))
        assertEquals("", BriefingEngine.buildBriefingFreshnessLabel("", 0L, now))
    }

    @Test
    fun weatherNarrativeSkipsRainAndEmptyFacts() {
        assertNull(BriefingEngine.buildWeatherNarrative(null))
        assertNull(BriefingEngine.buildWeatherNarrative(WeatherInfo(conditionText = "비", currentTempC = 5)))
        assertNull(BriefingEngine.buildWeatherNarrative(WeatherInfo(conditionText = "맑음", currentTempC = 5, minTempC = 2, maxTempC = 8)))
        assertEquals(
            "일교차가 12°로 커요 · 겉옷을 챙기세요",
            BriefingEngine.buildWeatherNarrative(WeatherInfo(conditionText = "맑음", currentTempC = 5, minTempC = 1, maxTempC = 13))
        )
        assertEquals(
            "하루 종일 영하예요 · 최고 -2°, 따뜻하게 입으세요",
            BriefingEngine.buildWeatherNarrative(WeatherInfo(conditionText = "맑음", currentTempC = -5, minTempC = -9, maxTempC = -2))
        )
    }

    @Test
    fun syncErrorLabelKeepsLastSuccessTimeAndHidesWhenOk() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 16, 16, 30, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val success = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 16, 14, 20, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val https = BriefingSyncSourceMode.HTTPS_API
        // 성공 상태이거나 연동을 안 쓰면 아무것도 띄우지 않는다.
        assertNull(BriefingEngine.buildSyncErrorLabel(https, null, success, now))
        assertNull(BriefingEngine.buildSyncErrorLabel(BriefingSyncSourceMode.NONE, BriefingSyncErrorKind.AUTH, success, now))
        // 실패는 "최근 갱신"이 아니라 마지막 성공 시각과 함께.
        assertEquals(
            "브리핑 연결 실패 · 마지막 성공 14:20",
            BriefingEngine.buildSyncErrorLabel(https, BriefingSyncErrorKind.TRANSIENT, success, now)
        )
        assertEquals(
            "브리핑 연결 실패 · 아직 받은 브리핑 없음",
            BriefingEngine.buildSyncErrorLabel(https, BriefingSyncErrorKind.TRANSIENT, 0L, now)
        )
        assertEquals(
            "브리핑 형식 오류 · 마지막 성공 12/15 14:20",
            BriefingEngine.buildSyncErrorLabel(https, BriefingSyncErrorKind.FORMAT, success - 24 * 3_600_000L, now)
        )
        assertTrue(BriefingEngine.buildSyncErrorLabel(https, BriefingSyncErrorKind.AUTH, success, now)!!.contains("토큰"))
        assertTrue(BriefingSyncErrorKind.AUTH.needsUserAction)
        assertTrue(BriefingSyncErrorKind.CONFIG.needsUserAction)
        assertFalse(BriefingSyncErrorKind.TRANSIENT.needsUserAction)
    }

    @Test
    fun todayEventsNarrativeSeparatesEmptyFromUnreadable() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 16, 16, 30, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val h = 3_600_000L
        val upcoming = CalendarEvent(1L, "스터디", now + h, now + 2 * h)
        val passed = CalendarEvent(2L, "수업", now - 3 * h, now - 2 * h)
        assertEquals("오늘 남은 일정은 없습니다.", BriefingEngine.buildTodayEventsNarrative(emptyList(), CalendarLoadStatus.OK, now))
        assertEquals(
            "캘린더를 읽지 못해 일정을 확인하지 못했어요.",
            BriefingEngine.buildTodayEventsNarrative(emptyList(), CalendarLoadStatus.FAILED, now)
        )
        assertEquals(
            "캘린더가 연동되지 않아 일정을 확인하지 못했어요.",
            BriefingEngine.buildTodayEventsNarrative(emptyList(), CalendarLoadStatus.NO_PERMISSION, now)
        )
        assertEquals("오늘 일정이 1개 남았습니다.", BriefingEngine.buildTodayEventsNarrative(listOf(upcoming, passed), CalendarLoadStatus.FAILED, now))
        assertEquals(
            "오늘 남은 일정은 없습니다 · 기기 캘린더는 읽지 못했어요.",
            BriefingEngine.buildTodayEventsNarrative(listOf(passed), CalendarLoadStatus.FAILED, now)
        )
    }
}
