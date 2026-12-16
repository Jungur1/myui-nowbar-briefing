package com.jungur1.todobriefing.sync

import com.jungur1.todobriefing.domain.BriefingEngine
import com.jungur1.todobriefing.model.BriefingTodo
import com.jungur1.todobriefing.model.CalendarEvent
import com.jungur1.todobriefing.model.SyncedBriefingTodo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BriefingFeedParserTest {

    @Test
    fun parseJson_supportsTodoBriefingSchemaV100() {
        val json = """
            {
              "schemaVersion": "1.0.0",
              "date": "2026-12-16",
              "updated": "2026-12-16 07:30",
              "source": "뮤이 아침 브리핑",
              "title": "오늘 투두브리핑",
              "chip": "할일 3",
              "lines": [
                "오전 10시 실험실 미팅 자료 점검",
                "저녁 6시 과제 보고서 PDF 제출",
                "오늘 핵심 우선순위 2건 집중"
              ],
              "todos": [
                { "id": "todo-1", "text": "발표 슬라이드 최종 확인", "done": false, "due": "10:00", "priority": "high" },
                { "id": "todo-2", "text": "과제 보고서 PDF 제출", "done": true, "due": "18:00", "priority": "normal" },
                { "text": "내일 준비물 점검", "done": false, "due": null, "priority": "low" }
              ],
              "events": [
                { "title": "실험실 미팅", "startTime": "10:00", "endTime": "11:00", "location": "공학관 301호" }
              ]
            }
        """.trimIndent()

        val parsed = BriefingFeedParser.parse(json).getOrThrow()
        assertEquals("2026-12-16", parsed.date)
        assertEquals("2026-12-16 07:30", parsed.generatedAt)
        assertEquals("뮤이 아침 브리핑", parsed.sourceLabel)
        assertEquals("오늘 투두브리핑", parsed.title)
        assertEquals("할일 3", parsed.chipText)
        assertEquals(3, parsed.summaryLines.size)
        assertEquals(3, parsed.todos.size)

        assertEquals("todo-1", parsed.todos[0].id)
        assertEquals("발표 슬라이드 최종 확인", parsed.todos[0].title)
        assertFalse(parsed.todos[0].isDone)
        assertEquals("10:00", parsed.todos[0].due)
        assertTrue(parsed.todos[0].isPriority)

        assertTrue(parsed.todos[1].isDone)
        assertEquals("18:00", parsed.todos[1].due)
        assertFalse(parsed.todos[1].isPriority)

        assertNull(parsed.todos[2].due)
        assertFalse(parsed.todos[2].isPriority)

        assertEquals(1, parsed.events.size)
        assertEquals("실험실 미팅", parsed.events[0].title)
    }

    @Test
    fun parseJson_supportsCompactVaultBriefingFormatWithoutEvents() {
        val json = """
            {
              "date": "2026-12-16",
              "title": "오늘 투두브리핑",
              "chip": "할일 3",
              "lines": ["핵심 1", "핵심 2", "핵심 3"],
              "todos": [
                {"text": "신청서 제출", "done": false},
                {"text": "메일 확인", "done": false},
                {"text": "기말 응시", "done": false}
              ],
              "updated": "2026-12-16 00:13"
            }
        """.trimIndent()

        val parsed = BriefingFeedParser.parse(json).getOrThrow()
        assertEquals("오늘 투두브리핑", parsed.title)
        assertEquals("할일 3", parsed.chipText)
        assertEquals("2026-12-16 00:13", parsed.generatedAt)
        assertEquals(3, parsed.summaryLines.size)
        assertEquals(3, parsed.todos.size)
        assertEquals("신청서 제출", parsed.todos[0].title)
        assertTrue(parsed.events.isEmpty())
    }

    @Test
    fun parseJson_supportsStandardSchemaV1() {
        val json = """
            {
              "schemaVersion": 1,
              "date": "2026-12-16",
              "generatedAt": "2026-12-16T07:30:00+09:00",
              "source": "뮤이 아침 브리핑",
              "summaryLines": [
                "오전 10시 실험실 미팅 자료 점검",
                "저녁 6시 과제 마감 전 제출",
                "밤샘 정리 완료: 3건 대기"
              ],
              "todos": [
                { "id": "t1", "title": "실험실 발표 슬라이드 최종 확인", "priority": true },
                { "title": "과제 보고서 PDF 제출", "priority": false }
              ],
              "events": [
                { "title": "실험실 미팅", "startTime": "10:00", "endTime": "11:00", "location": "공학관 301호" },
                { "title": "프로젝트 데드라인", "allDay": true }
              ]
            }
        """.trimIndent()

        val result = BriefingFeedParser.parse(json)
        assertTrue(result.isSuccess)
        val parsed = result.getOrThrow()
        assertEquals("2026-12-16", parsed.date)
        assertEquals("뮤이 아침 브리핑", parsed.sourceLabel)
        assertEquals(3, parsed.summaryLines.size)
        assertEquals(2, parsed.todos.size)
        assertTrue(parsed.todos[0].isPriority)
        assertEquals("t1", parsed.todos[0].id)
        assertEquals(2, parsed.events.size)
        assertFalse(parsed.events[0].isAllDay)
        assertEquals("공학관 301호", parsed.events[0].location)
        assertTrue(parsed.events[1].isAllDay)
    }

    @Test
    fun parseJson_supportsWrappedMyuiStatusSnapshot() {
        val json = """
            {
              "updatedAt": "2026-12-16T07:31:00+09:00",
              "briefing": {
                "date": "2026-12-16",
                "summaryLines": ["핵심 1", "핵심 2"],
                "todos": ["할 일 A"],
                "events": ["14:00~15:30 스터디 모임"]
              }
            }
        """.trimIndent()

        val parsed = BriefingFeedParser.parse(json).getOrThrow()
        assertEquals(2, parsed.summaryLines.size)
        assertEquals(1, parsed.todos.size)
        assertEquals("할 일 A", parsed.todos[0].title)
        assertEquals(1, parsed.events.size)
        assertEquals("스터디 모임", parsed.events[0].title)
    }

    @Test
    fun parseMarkdown_extractsSummaryTodosEventsAndStripsWikilinks() {
        val md = """
            ---
            date: 2026-12-16
            ---
            # 아침 브리핑

            ## 핵심 3줄
            - [[프로젝트 노트|프로젝트]] 최종 점검 완료
            - 오후 2시 팀 회의 준비 필요
            - 제출 마감 18:00 준수

            ## 오늘 일정
            - 14:00~15:00 팀 회의
            - 종일 기말 프로젝트 마감

            ## 할 일
            - [ ] ⭐ 발표 자료 PDF 변환
            - [x] 어제 회의록 공유
            - [ ] 이메일 회신
        """.trimIndent()

        val parsed = BriefingFeedParser.parse(md).getOrThrow()
        assertEquals("2026-12-16", parsed.date)
        assertEquals(3, parsed.summaryLines.size)
        assertEquals("프로젝트 최종 점검 완료", parsed.summaryLines[0])
        assertEquals(2, parsed.events.size)
        assertEquals("팀 회의", parsed.events[0].title)
        assertTrue(parsed.events[1].isAllDay)
        assertEquals(3, parsed.todos.size)
        assertTrue(parsed.todos[0].isPriority)
        assertEquals("발표 자료 PDF 변환", parsed.todos[0].title)
        assertTrue(parsed.todos[1].isDone)
    }

    @Test
    fun mergeTodos_preservesExistingCompletionAndDeduplicates() {
        val existing = listOf(
            BriefingTodo(id = "t1", title = "보고서 제출", isDone = true, isPriority = false),
            BriefingTodo(id = "local-1", title = "개인 일정 확인", isDone = false, isPriority = false)
        )
        val incoming = listOf(
            SyncedBriefingTodo(id = "t1", title = "보고서 제출", isPriority = true, isDone = false, due = "18:00"),
            SyncedBriefingTodo(id = null, title = "개인 일정 확인", isPriority = false, isDone = false),
            SyncedBriefingTodo(id = "t2", title = "새로 동기화된 할 일", isPriority = true, isDone = false, due = "20:00")
        )

        val merged = BriefingEngine.mergeTodos(existing, incoming, nowMillis = 1000L)
        assertEquals(3, merged.size)
        // 기존 완료 상태(isDone = true)는 유지되면서 priority와 due만 보강됨
        assertTrue(merged[0].isDone)
        assertTrue(merged[0].isPriority)
        assertEquals("18:00", merged[0].due)
        assertEquals("새로 동기화된 할 일", merged[2].title)
        assertEquals("20:00", merged[2].due)
    }

    @Test
    fun mergeTodos_skipsTombstonedItemsByIdOrTitle() {
        val existing = listOf(
            BriefingTodo(id = "local-1", title = "남은 할 일", isDone = false, isPriority = false)
        )
        val incoming = listOf(
            SyncedBriefingTodo(id = "t1", title = "지운 연동 할 일"),
            SyncedBriefingTodo(id = null, title = "  제목으로   지운 할 일 "),
            SyncedBriefingTodo(id = "t3", title = "새 할 일")
        )
        val tombstones = (
            BriefingEngine.todoTombstoneKeys("t1", "지운 연동 할 일") +
                BriefingEngine.todoTombstoneKeys("other-id", "제목으로 지운 할 일")
            ).toSet()

        val merged = BriefingEngine.mergeTodos(existing, incoming, nowMillis = 1000L, tombstones = tombstones)
        assertEquals(listOf("남은 할 일", "새 할 일"), merged.map { it.title })
    }

    @Test
    fun mergeTodos_withoutTombstonesStillResurrectsDeletedItem() {
        // 툼스톤이 없으면(이전 동작) 지운 연동 할 일이 다시 생긴다 — 회귀 기준선
        val incoming = listOf(SyncedBriefingTodo(id = "t1", title = "지운 연동 할 일"))
        val merged = BriefingEngine.mergeTodos(emptyList(), incoming, nowMillis = 1000L)
        assertEquals(1, merged.size)
    }

    @Test
    fun completeActionLabel_usesTodoTitleAndTruncates() {
        assertEquals("보고서 제출 완료", BriefingEngine.buildCompleteActionLabel("보고서 제출"))
        val long = BriefingEngine.buildCompleteActionLabel("전자기학 과제 3번 문제 풀이 정리하기")
        assertTrue(long.endsWith("… 완료"))
        assertTrue(long.length <= 12 + "… 완료".length)
    }

    @Test
    fun mergeEvents_deduplicatesByTitleAndStartMinute() {
        val t1400 = 1_700_000_000_000L
        val calEvents = listOf(
            CalendarEvent(1L, "팀 회의", t1400, t1400 + 3_600_000L, isAllDay = false)
        )
        val syncedEvents = listOf(
            CalendarEvent(-1001L, "팀 회의", t1400 + 10_000L, t1400 + 3_600_000L, isAllDay = false),
            CalendarEvent(-1002L, "저녁 스터디", t1400 + 7_200_000L, t1400 + 10_800_000L, isAllDay = false)
        )

        val merged = BriefingEngine.mergeEvents(calEvents, syncedEvents)
        assertEquals(2, merged.size)
        assertEquals("팀 회의", merged[0].title)
        assertEquals("저녁 스터디", merged[1].title)
    }

    @Test
    fun parseJson_extractsWeatherAndTomorrowEvents() {
        val json = """
            {
              "schemaVersion": "1.0.0",
              "date": "2026-12-16",
              "todos": [{ "text": "발표 준비", "done": false }],
              "weather": {
                "location": "서울",
                "condition": "맑음",
                "tempC": 3,
                "minTempC": -2,
                "maxTempC": 7,
                "detail": "아침에 쌀쌀해요"
              },
              "tomorrowEvents": [
                { "title": "알고리즘 기말고사", "startTime": "09:00", "endTime": "10:30" }
              ]
            }
        """.trimIndent()

        val parsed = BriefingFeedParser.parse(json).getOrThrow()
        assertEquals("서울", parsed.weather?.locationName)
        assertEquals("맑음", parsed.weather?.conditionText)
        assertEquals(3, parsed.weather?.currentTempC)
        assertEquals(-2, parsed.weather?.minTempC)
        assertEquals(7, parsed.weather?.maxTempC)
        assertEquals(1, parsed.tomorrowEvents.size)
        assertEquals("알고리즘 기말고사", parsed.tomorrowEvents[0].title)
    }

    @Test
    fun parseJson_readsRainForecastFieldsForUmbrellaReminder() {
        val json = """
            {
              "schemaVersion": "1.0.0",
              "date": "2026-12-16",
              "todos": [{ "text": "발표 준비", "done": false }],
              "weather": {
                "location": "서울",
                "condition": "흐림",
                "tempC": 6,
                "pop": "70%",
                "umbrella": true
              }
            }
        """.trimIndent()

        val weather = BriefingFeedParser.parse(json).getOrThrow().weather
        assertEquals(70, weather?.precipitationProbability)
        assertEquals(true, weather?.rainExpected)
        assertEquals(true, weather?.isRainExpected())
    }
}
