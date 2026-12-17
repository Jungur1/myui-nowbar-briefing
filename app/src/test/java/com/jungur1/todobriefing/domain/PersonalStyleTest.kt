package com.jungur1.todobriefing.ui

import com.jungur1.todobriefing.model.*
import com.jungur1.todobriefing.ui.theme.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Test

class PersonalStyleTest {
    @Test fun nightOverridesWeekendAtBothEndsOfDay() {
        val a=PersonalStyle(night="oled",weekend="clean")
        for (hour in 0..23) {
            val night=hour<7 || hour>=20
            assertEquals(if(night) VisualTheme.OLED else VisualTheme.CLEAN,a.resolve(VisualTheme.PASTEL,hour,true))
            assertEquals(if(night) VisualTheme.OLED else VisualTheme.PASTEL,a.resolve(VisualTheme.PASTEL,hour,false))
        }
    }
    @Test fun missingAndMalformedRestoreSafeDefaults() {
        assertEquals(PersonalStyle(),PersonalStyle.decode(null))
        assertEquals(PersonalStyle(),PersonalStyle.decode("{"))
        val a=PersonalStyle(scale=120,motion=0,night="glass",backdrop="hills")
        assertEquals(a,PersonalStyle.decode(a.encode()))
        assertEquals(0,a.duration(450))
    }
    @Test fun styleSnapshotCannotChangeSyncOrAlarms() {
        val original=BriefingSettings(todoServerEnabled=true,morningAlarmEnabled=true,manualTitle="유지")
        val preview=StyleSnapshot(theme=VisualTheme.PASTEL,compact=true)
        val changed=preview.applyTo(original)
        assertEquals(original.copy(visualTheme=VisualTheme.PASTEL,compactTodoLayout=true),changed)
        assertEquals(original,StyleSnapshot(original).applyTo(changed))
        assertEquals(2,preview.changes(StyleSnapshot(original)).size)
    }
    @Test fun shapeSpacingAndBlackBackground() {
        val base=TimePalettes.forSlot(TimeOfDaySlot.MORNING,false).styled(VisualTheme.OLED)
        val p=base.personalize(PersonalStyle(radius=12,gap=4,alpha=80),true)
        assertEquals(Color.Black,p.bgTop)
        assertEquals(12.dp,p.appearance.taskRadius)
        assertEquals(4.dp,p.appearance.gap)
        assertEquals(.8f,p.glassFill.alpha,.005f)
    }
}
