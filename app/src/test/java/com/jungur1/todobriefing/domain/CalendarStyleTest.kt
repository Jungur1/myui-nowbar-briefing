package com.jungur1.todobriefing.ui

import com.jungur1.todobriefing.model.*
import org.junit.Assert.*
import org.junit.Test

class CalendarStyleTest {
    @Test fun oldPreferencesAndDefaultsSurvive() {
        val plan=PlannerPrefs.decode("""{"monday":true,"week":true,"percent":true}""")
        assertTrue(plan.monday && plan.week && plan.percent)
        val c=plan.calendar
        assertEquals("✓",c.label(-1,3,0,true))
        assertEquals("66%",c.label(-1,3,1,true))
        assertEquals("2",c.label(0,3,2,false))
        assertEquals("3",c.label(1,3,0,true))
        assertNull(c.label(-1,0,0,false))
    }
    @Test fun hidingCheckNeverFalselyMarksIncompleteDays() {
        val c=CalendarStyle(done="hide",open="count",future="color")
        assertNull(c.label(-1,4,0,false))
        assertEquals("2",c.label(-1,4,2,true))
        assertEquals("✓",c.label(0,4,0,false))
        assertEquals("",c.label(2,4,3,false))
        assertEquals("100%",c.copy(done="percent").label(-1,3,0,false))
        assertEquals("4",c.copy(done="count").label(-1,4,0,false))
        assertNull(c.copy(open="hide").label(-1,4,2,false))
        assertNull(c.copy(future="hide").label(1,2,2,false))
    }
    @Test fun resetOnlyCalendar() {
        val a=PlannerPrefs(calendar=CalendarStyle(mark="dot",note="hide"),monday=true,templates=listOf("유지"),carry=true)
        assertEquals(a,PlannerPrefs.decode(a.encode()))
        val s=BriefingSettings(planner=a)
        assertEquals(a.copy(calendar=CalendarStyle(),monday=false),SettingPage.CALENDAR.defaults(s).planner)
        assertEquals(a.calendar,SettingPage.PLAN.defaults(s).planner.calendar)
    }
}
