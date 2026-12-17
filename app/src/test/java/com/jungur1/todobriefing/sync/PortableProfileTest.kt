package com.jungur1.todobriefing.sync

import com.jungur1.todobriefing.model.*
import org.junit.Test
import org.junit.Assert.*

class PortableProfileTest {
    @Test fun whitelistAndRoundTrip() {
        val s=BriefingSettings(visualTheme=VisualTheme.GLASS,manualBody="비공개",todoServerUrl="https://private.invalid",
            personal=PersonalStyle(photo="content://private",scale=110),planner=PlannerPrefs(templates=listOf("비공개")))
        val text=PortableProfile.from(s).encode()
        assertFalse(text.contains("비공개"))
        assertFalse(text.contains("private"))
        val target=BriefingSettings(offline=true,morningAlarmEnabled=true,allowSwipe=false)
        assertEquals(target.copy(visualTheme=VisualTheme.GLASS,personal=PersonalStyle(scale=110)),
            PortableProfile.decode(text).applyTo(target))
    }
    @Test fun rejectIncompleteUnknownOrUnsafeValues() {
        val valid=PortableProfile.from(BriefingSettings()).encode()
        for (input in listOf("{}", "null", valid.dropLast(1)+",\"token\":\"no\"}",valid.replace("\"scale\":100","\"scale\":999"))) {
            assertTrue(runCatching { PortableProfile.decode(input) }.isFailure)
        }
    }
}
