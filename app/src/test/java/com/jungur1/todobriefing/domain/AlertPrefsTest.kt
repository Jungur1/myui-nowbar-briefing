package com.jungur1.todobriefing.model

import com.jungur1.todobriefing.domain.BriefingEngine
import java.time.ZonedDateTime
import org.junit.Assert.*
import org.junit.Test

class AlertPrefsTest {
    @Test fun skipDisabledDayAndUseOverride() {
        val now=ZonedDateTime.parse("2026-12-18T23:55:00+09:00[Asia/Seoul]")
        val p=AlertPrefs(times=mapOf(6 to -1,7 to 600))
        assertEquals(now.plusDays(2).withHour(10).withMinute(0).toInstant().toEpochMilli(),p.next(now,450))
        assertNull(AlertPrefs(times=(1..7).associateWith { -1 }).next(now,450))
        assertEquals(p,AlertPrefs.decode(p.encode()))
    }
    @Test fun quietTimeAcrossMidnight() {
        val p=AlertPrefs(quietStart=22)
        assertTrue(p.quiet(22))
        assertTrue(p.quiet(6))
        assertFalse(p.quiet(7))
        assertFalse(p.quiet(21))
        assertFalse(AlertPrefs().quiet(23))
    }
    @Test fun customOrderAndPrivateCopy() {
        val s=BriefingSettings(hideDetailsOnLockscreen=true,alerts=AlertPrefs(privacy=3,parts=listOf("진행률","다음 할 일")))
        val payload=BriefingEngine.buildNotificationPayload(listOf(BriefingTodo("1","운동")),emptyList(),s,0,8)
        assertEquals("0% · 운동",payload.body)
        assertEquals("투두브리핑",payload.publicSummaryBody)
    }
}
