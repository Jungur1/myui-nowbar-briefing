package com.jungur1.todobriefing.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jungur1.todobriefing.model.TimeOfDaySlot
import com.jungur1.todobriefing.model.VisualTheme

enum class Backdrop { HILLS, ORBS, DOTS, PLAIN }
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
    val sun: Color,
    val personal: com.jungur1.todobriefing.model.PersonalStyle = com.jungur1.todobriefing.model.PersonalStyle()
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
    VisualTheme.GLASS -> copy(
        appearance = classic.copy(progress = ProgressShape.RING, cardRadius = 28.dp, gap = 10.dp),
        bgTop = if (isDark) Color(0xFF152546) else Color(0xFFCDEAFF),
        bgBottom = if (isDark) Color(0xFF33244F) else Color(0xFFECE2FF),
        orbPrimary = Color(0x886F9BFF), orbSecondary = Color(0x779970F2),
        glassFill = if (isDark) Color(0xAA18244C) else Color(0xBFFFFFFF),
        glassBorderStart = Color(0xCCFFFFFF)
    )
    VisualTheme.CLEAN, VisualTheme.PASTEL, VisualTheme.OLED -> {
        val oled = theme == VisualTheme.OLED
        val paper = theme == VisualTheme.PASTEL
        val dark = oled || isDark
        val bg = when {
            oled -> Color.Black
            paper -> if (dark) Color(0xFF291E27) else Color(0xFFFFF7E8)
            dark -> Color(0xFF101116)
            else -> Color(0xFFF2F3F6)
        }
        val surface = when {
            oled -> Color(0xFF080808)
            paper -> if (dark) Color(0xFF402F3A) else Color(0xFFFFFDFA)
            dark -> Color(0xFF22242B)
            else -> Color.White
        }
        val highlight = when {
            oled -> Color.White
            paper -> if (dark) Color(0xFFFFB9CB) else Color(0xFFA73956)
            dark -> Color(0xFFA4CBFF)
            else -> Color(0xFF125AB7)
        }
        val ink = if (dark) Color.White else if (paper) Color(0xFF49313A) else Color(0xFF181921)
        val radius = when { oled -> 6.dp; paper -> 15.dp; else -> 26.dp }
        copy(isDark = dark, bgTop = bg, bgMid = bg, bgBottom = bg,
            appearance = classic.copy(backdrop = if (paper) Backdrop.DOTS else Backdrop.PLAIN,
                gap = 8.dp, cardRadius = radius, taskRadius = radius, taskOpacity = 1f),
            textPrimary = ink, textSecondary = if (dark) Color(0xFFCAC9CF) else Color(0xFF565460),
            glassFill = surface, solidFallbackFill = surface, accent = highlight,
            glassBorderStart = ink.copy(alpha = .12f), glassBorderEnd = ink.copy(alpha = .10f),
            accentSoft = highlight.copy(alpha = .12f),
            success = if (dark) Color(0xFF70DEC0) else Color(0xFF08735B),
            danger = if (dark) Color(0xFFFFA3AC) else Color(0xFFB72844),
            warning = if (dark) Color(0xFFFFCD83) else Color(0xFF8D5409))
    }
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
