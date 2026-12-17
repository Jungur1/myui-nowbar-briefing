package com.jungur1.todobriefing.domain

import com.jungur1.todobriefing.model.*
import org.junit.Assert.*
import org.junit.Test
import androidx.compose.ui.graphics.luminance
import com.jungur1.todobriefing.ui.theme.styled
import java.time.LocalDate

class PlannerPlusTest {
    private val start = LocalDate.parse("2028-02-01")
    @Test fun serverParity() {
        val expected = listOf(
            Triple(Cadence.INTERVAL,emptySet<Int>(),listOf(1,11,21)),
            Triple(Cadence.WEEKLY,setOf(1),listOf(7,14,21,28)),
            Triple(Cadence.BIWEEKLY,setOf(1,2),listOf(1,14,15,28,29)),
            Triple(Cadence.MONTHLY,setOf(1,29,31),listOf(1,29)),
            Triple(Cadence.YEARLY,emptySet(),listOf(1)))
        for ((kind,days,result) in expected) {
            val series=Series(start,start.plusDays(28),kind,10,days)
            assertEquals(result,series.dates().map{it.dayOfMonth})
            assertFalse(TaskDetails(rule=series,skip=start.toString()).matches(start.toString()))
            assertFalse(series.matches(start.plusDays(29)))
        }
    }
    @Test fun noClamping() {
        val day=Milestone("test",start.minusDays(1),Anniversary.MONTH)
        assertEquals("2028-03-31",day.occurrence(start).toString())
        assertEquals("D-Day",day.badge(start.minusDays(1)))
    }
    @Test fun statsDoNotDuplicateToday() {
        val t=BriefingTodo("1","sample",isDone=true)
        assertEquals(100, periodSummary(listOf(DailyCompletionRecord(start.toString(),5,0)),start,listOf(t),start).completionPercent)
        assertFalse(t.canReschedule())
        assertFalse(t.copy(isDone=false,isDailyRoutine=true).canReschedule())
        assertFalse(t.forDate("2028-02-03","2",0).isDone)
    }
    @Test fun allThemesHaveReadableText() {
        for(theme in VisualTheme.entries) for(dark in listOf(false,true)) for(slot in TimeOfDaySlot.entries){
            val p=com.jungur1.todobriefing.ui.theme.TimePalettes.forSlot(slot,dark).styled(theme)
            val a=p.textPrimary.luminance()+.05f
            val b=p.solidFallbackFill.luminance()+.05f
            assertTrue(maxOf(a,b)/minOf(a,b)>=4.5f)
        }
    }
}
