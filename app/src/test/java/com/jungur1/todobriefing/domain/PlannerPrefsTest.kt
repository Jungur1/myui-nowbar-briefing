package com.jungur1.todobriefing.model

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class PlannerPrefsTest {
    private val today=LocalDate.parse("2026-12-31")
    @Test fun quickDateAndTimePreview() {
        assertEquals(QuickTask("회의 준비","2027-01-01","09:30",true),parseQuick("! 내일 9:30 회의 준비",today))
        assertEquals("25:80 확인",parseQuick("25:80 확인",today).title)
        assertEquals("내일",parseQuick("내일",today).title)
        assertEquals("2027-01-02",parseQuick("모레 확인",today).date)
    }
    @Test fun rolloverOnlyMovesEligibleYesterday() {
        val row=BriefingTodo("1","회의",date="2026-12-30")
        val fixed=listOf(row.copy(isDone=true),row.copy(isDailyRoutine=true),row.copy(due="12:00"),
            row.copy(date="backlog"),row.copy(date="2026-12-29"),row.copy(reminder=listOf("12:00")))
        assertEquals(fixed,PlannerPrefs(carry=true).carryTo(today,fixed))
        assertEquals(listOf(row),PlannerPrefs().carryTo(today,listOf(row)))
        assertEquals(today.toString(),PlannerPrefs(carry=true).carryTo(today,listOf(row)).single().date)
    }
    @Test fun localPreferencesRoundTrip() {
        val p=PlannerPrefs(hidden=setOf("업무"),icons=mapOf("집" to "🏠"),templates=listOf("책 읽기"),colors=mapOf("일" to 2))
        assertEquals(p,PlannerPrefs.decode(p.encode()))
        assertEquals(PlannerPrefs(),PlannerPrefs.decode(null))
    }
}
