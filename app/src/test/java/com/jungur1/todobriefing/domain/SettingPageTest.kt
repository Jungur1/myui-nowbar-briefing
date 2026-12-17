package com.jungur1.todobriefing.ui

import com.jungur1.todobriefing.model.*
import org.junit.Assert.*
import org.junit.Test

class SettingPageTest {
    @Test fun searchSupportsAliasesAndMultipleTerms() {
        assertTrue(SettingPage.BAR.matches("나우바   잠금"))
        assertTrue(SettingPage.BAR.matches("now bar"))
        assertTrue(SettingPage.STYLE.matches("oled"))
        assertTrue(SettingPage.SWIPE.matches("이월 제스처"))
        assertFalse(SettingPage.ALARM.matches("알림 스와이프"))
        SettingPage.entries.forEach { assertTrue(it.matches(it.title)) }
    }

    @Test fun resetOnlyChangesSelectedOptions() {
        val s = BriefingSettings(allowSwipe=false, showWeather=false, showSeries=false,
            visualTheme=VisualTheme.PASTEL, morningAlarmEnabled=true, eventOnly=false)
        assertEquals(s.copy(allowSwipe=true), SettingPage.SWIPE.defaults(s))
        assertEquals(s.copy(showWeather=true), SettingPage.HOME.defaults(s))
        assertEquals(s.copy(showSeries=true), SettingPage.PLAN.defaults(s))
        assertEquals(s.copy(morningAlarmEnabled=false), SettingPage.ALARM.defaults(s))
        assertEquals(s.copy(eventOnly=true), SettingPage.BAR.defaults(s))
        assertEquals(s.copy(visualTheme=VisualTheme.HORIZON), SettingPage.STYLE.defaults(s))
    }

    @Test fun resetPreservesPrivateAndSyncedData() {
        val s = BriefingSettings(todoServerEnabled=true, todoServerUrl="https://test.invalid",
            hideDetailsOnLockscreen=true, manualTitle="보존", syncDocumentName="브리핑")
        SettingPage.entries.forEach { assertEquals(s, it.defaults(s)) }
    }
}
