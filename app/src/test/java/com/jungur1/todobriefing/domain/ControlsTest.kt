package com.jungur1.todobriefing.ui

import com.jungur1.todobriefing.model.*
import org.junit.Assert.*
import org.junit.Test

class ControlsTest {
    @Test fun legacyChoicePreserved() {
        for (far in listOf(false,true)) {
            assertEquals(RowAction.DELETE,Controls().action(true,far,false))
            assertEquals(RowAction.TOMORROW,Controls().action(true,far,true))
            assertEquals(RowAction.CHECK,Controls().action(false,far,true))
        }
    }
    @Test fun independentActionsSurviveRestore() {
        val c=Controls(left=RowAction.EDIT,right=RowAction.NONE,farLeft=RowAction.DATE,farRight=RowAction.STAR)
        val d=Controls.decode(c.encode())
        assertEquals(RowAction.EDIT,d.action(true,false,false))
        assertEquals(RowAction.NONE,d.action(false,false,true))
        assertEquals(RowAction.DATE,d.action(true,true,false))
        assertEquals(RowAction.STAR,d.action(false,true,true))
        assertEquals(Controls(),Controls.decode("broken"))
    }
    @Test fun resetDoesNotDiscardTaskOrder() {
        val c=Controls(left=RowAction.EDIT,limit=8,taskOrder=listOf("c","b"))
        val s=BriefingSettings(controls=c)
        assertEquals(c.copy(limit=5),SettingPage.HOME.defaults(s).controls)
        assertEquals(c.copy(left=null),SettingPage.SWIPE.defaults(s).controls)
    }
}
