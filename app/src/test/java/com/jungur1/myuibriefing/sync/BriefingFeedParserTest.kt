package com.jungur1.myuibriefing.sync

import com.jungur1.myuibriefing.domain.BriefingEngine
import com.jungur1.myuibriefing.model.BriefingTodo
import com.jungur1.myuibriefing.model.CalendarEvent
import com.jungur1.myuibriefing.model.SyncedBriefingTodo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BriefingFeedParserTest {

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
            SyncedBriefingTodo(id = "t1", title = "보고서 제출", isPriority = true, isDone = false),
            SyncedBriefingTodo(id = null, title = "개인 일정 확인", isPriority = false, isDone = false),
            SyncedBriefingTodo(id = "t2", title = "새로 동기화된 할 일", isPriority = true, isDone = false)
        )

        val merged = BriefingEngine.mergeTodos(existing, incoming, nowMillis = 1000L)
        assertEquals(3, merged.size)
        // 기존 완료 상태(isDone = true)는 유지되면서 priority만 보강됨
        assertTrue(merged[0].isDone)
        assertTrue(merged[0].isPriority)
        assertEquals("새로 동기화된 할 일", merged[2].title)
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
}
