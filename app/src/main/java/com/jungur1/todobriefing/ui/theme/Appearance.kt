package com.jungur1.todobriefing.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jungur1.todobriefing.model.TimeOfDaySlot
import com.jungur1.todobriefing.model.VisualTheme

enum class Backdrop { HILLS, ORBS }
enum class ProgressShape { RING, LINE }

data class Appearance(
    val backdrop: Backdrop,
    val progress: ProgressShape,
    val cardRadius: Dp,
    val taskRadius: Dp,
    val gap: Dp,
    val taskOpacity: Float?,
    val sky: Color,
    val ridge: Color,
    val sun: Color
)

internal val classic = Appearance(Backdrop.ORBS, ProgressShape.LINE, 24.dp, 20.dp, 14.dp,
    null, Color.Transparent, Color.Transparent, Color.Transparent)

private data class Landscape(val sky: Long, val ridge: Long, val sun: Long, val light: Long, val dark: Long)

private fun landscape(slot: TimeOfDaySlot) = when (slot) {
    TimeOfDaySlot.DAWN -> Landscape(0xFFA7ADEA, 0xFF6268AA, 0xFFFFF0CB, 0xFF474694, 0xFFC3C5FF)
    TimeOfDaySlot.MORNING -> Landscape(0xFF92DCD2, 0xFF388F85, 0xFFFFE392, 0xFF08645B, 0xFF82E3D4)
    TimeOfDaySlot.LUNCH -> Landscape(0xFF98DBFF, 0xFF3D86B6, 0xFFFFE693, 0xFF005E91, 0xFF8AD7FF)
    TimeOfDaySlot.AFTERNOON -> Landscape(0xFFC7B9FA, 0xFF8870B9, 0xFFFFDCAC, 0xFF613CA0, 0xFFD4C2FF)
    TimeOfDaySlot.EVENING -> Landscape(0xFFFFB0A0, 0xFF9B617F, 0xFFFFDCA4, 0xFF903948, 0xFFFFBC96)
    TimeOfDaySlot.NIGHT -> Landscape(0xFF7293CD, 0xFF475684, 0xFFE7F1FF, 0xFF29548A, 0xFFA9D1FF)
}

// Resolve all visual choices here. Screens never switch on persisted theme IDs.
internal fun TimeGlassPalette.styled(theme: VisualTheme): TimeGlassPalette = when (theme) {
    VisualTheme.CLASSIC -> this
    VisualTheme.HORIZON -> {
        val scene = landscape(slot)
        val highlight = Color(if (isDark) scene.dark else scene.light)
        val surface = if (isDark) Color(0xFF222D45) else Color(0xFFFFFEFC)
        copy(
            appearance = Appearance(Backdrop.HILLS, ProgressShape.RING, 28.dp, 22.dp, 8.dp,
                .96f, Color(scene.sky), Color(scene.ridge), Color(scene.sun)),
            accent = highlight, accentSoft = highlight.copy(alpha = if (isDark) .18f else .11f),
            bgTop = androidx.compose.ui.graphics.lerp(bgTop, Color(scene.sky), if (isDark) .06f else .12f),
            bgMid = if (isDark) Color(0xFF161F34) else Color(0xFFF1F4F7),
            bgBottom = if (isDark) Color(0xFF101828) else Color(0xFFE9EFF4),
            solidFallbackFill = surface, glassFill = surface.copy(alpha = if (isDark) .84f else .76f),
            textPrimary = if (isDark) Color(0xFFF9F8FD) else Color(0xFF162039),
            textSecondary = if (isDark) Color(0xFFD2DCEF) else Color(0xFF41516A),
            glassBorderStart = Color.White.copy(alpha = if (isDark) .25f else .95f),
            glassBorderEnd = highlight.copy(alpha = .09f)
        )
    }
}
