package com.jungur1.todobriefing.domain

import com.jungur1.todobriefing.model.*
import com.jungur1.todobriefing.ui.theme.*
import org.junit.Assert.*
import org.junit.Test
import androidx.compose.ui.graphics.luminance
import com.jungur1.todobriefing.ui.choiceTextColor

class AppearanceTest {
    @Test fun oldAndUnknownPreferencesAreSafe() {
        assertEquals(VisualTheme.HORIZON, VisualTheme.restore(null))
        assertEquals(VisualTheme.HORIZON, VisualTheme.restore("future"))
        VisualTheme.entries.forEach { assertEquals(it, VisualTheme.restore(it.key)) }
    }

    @Test fun brightnessIsIndependentOfStyle() {
        for (dark in listOf(true, false)) {
            val scenes = TimeOfDaySlot.entries.map { slot ->
                val current = TimePalettes.forSlot(slot, dark).styled(BriefingSettings().visualTheme)
                val legacy = TimePalettes.forSlot(slot, dark).styled(VisualTheme.CLASSIC)
                assertEquals(dark, current.isDark)
                assertEquals(dark, legacy.isDark)
                assertEquals(Backdrop.HILLS, current.appearance.backdrop)
                assertEquals(Backdrop.ORBS, legacy.appearance.backdrop)
                assertEquals(ProgressShape.RING, current.appearance.progress)
                assertEquals(ProgressShape.LINE, legacy.appearance.progress)
                assertEquals(1f, current.solidFallbackFill.alpha, .001f)
                for (palette in listOf(current, legacy)) {
                    for (fill in listOf(palette.success, palette.danger, palette.accent)) {
                        val a = fill.luminance() + .05f
                        val b = choiceTextColor(fill).luminance() + .05f
                        assertTrue(maxOf(a, b) / minOf(a, b) >= 4.5f)
                    }
                }
                current.bgTop
            }
            assertEquals(TimeOfDaySlot.entries.size, scenes.distinct().size)
        }
    }
}
