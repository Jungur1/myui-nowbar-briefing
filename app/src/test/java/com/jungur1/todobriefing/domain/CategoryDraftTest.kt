package com.jungur1.todobriefing.domain

import com.jungur1.todobriefing.model.*
import com.jungur1.todobriefing.ui.SettingPage
import org.junit.Assert.*
import org.junit.Test

class CategoryDraftTest {
    private val task = BriefingTodo("a", "운동")
    @Test fun namedListKeepsColorWithoutCloningFlags() {
        assertEquals(CategoryDraft("중요", 3), task.copy(listName="중요", listColor=3,
            isDailyRoutine=true, isPriority=true).categoryDraft())
    }
    @Test fun automaticGroupsKeepTheirMeaning() {
        assertEquals(CategoryDraft(), task.categoryDraft())
        assertEquals(CategoryDraft(priority=true), task.copy(isPriority=true).categoryDraft())
        assertEquals(CategoryDraft(daily=true), task.copy(isDailyRoutine=true, isPriority=true).categoryDraft())
    }
    @Test fun olderSettingsKeepTheirActions() {
        val old = Controls.decode("""{"hold":"STAR","double":"EDIT"}""")
        assertEquals(RowAction.CHECK, old.tap)
        assertEquals(RowAction.STAR, old.hold)
        assertEquals(RowAction.EDIT, old.double)
    }
    @Test fun categoryGesturesSurviveRestart() {
        val c = Controls(tap=RowAction.CATEGORY, hold=RowAction.CATEGORY, double=RowAction.CATEGORY)
        assertEquals(c, Controls.decode(c.encode()))
    }
    @Test fun findSettings() {
        assertTrue(SettingPage.ADVANCED.matches("github 인증"))
        assertTrue(SettingPage.SWIPE.matches("카테고리 변경"))
        assertTrue(SettingPage.SWIPE.matches("누르기"))
    }
}
