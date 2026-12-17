package com.jungur1.todobriefing.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.jungur1.todobriefing.model.*

internal fun TimeGlassPalette.personalize(style: PersonalStyle, oled: Boolean): TimeGlassPalette {
    val hills = if (style.backdrop == "hills") TimePalettes.forSlot(slot,isDark).styled(VisualTheme.HORIZON).appearance else appearance
    val backdrop = when (style.backdrop) {
        "plain", "gradient" -> Backdrop.PLAIN
        "hills" -> Backdrop.HILLS
        "photo" -> Backdrop.PLAIN
        else -> appearance.backdrop
    }
    val plain = style.backdrop == "plain"
    val gradient = style.backdrop == "gradient"
    val black = oled && style.backdrop.isEmpty()
    val raw = style.accent.takeIf { it.matches(Regex("[0-9a-fA-F]{6}")) }?.let { Color(0xff000000L + it.toLong(16)) }
    var ink = raw ?: accent
    if (raw != null) {
        val bg = solidFallbackFill.luminance()
        repeat(12) {
            val fg = ink.luminance()
            if ((maxOf(fg,bg)+.05f)/(minOf(fg,bg)+.05f)<4.5f)
                ink = lerp(ink, if (bg < .18f) Color.White else Color.Black, .12f)
        }
    }
    val alpha = style.alpha.takeIf { it in 55..100 }?.div(100f)
    val radius = style.radius.takeIf { it in 0..36 }?.dp
    return copy(
        bgTop = when { black -> Color.Black; plain -> bgMid; gradient -> lerp(bgMid, ink, .32f); else -> bgTop },
        bgMid = if (black) Color.Black else bgMid,
        bgBottom = when { black -> Color.Black; plain -> bgMid; gradient -> lerp(bgMid,ink,.06f); else -> bgBottom },
        accent = ink, accentSoft = if (raw == null) accentSoft else ink.copy(alpha=.14f),
        glassFill = if (alpha == null) glassFill else solidFallbackFill.copy(alpha=alpha),
        appearance = appearance.copy(backdrop = backdrop, sky = hills.sky, ridge = hills.ridge, sun = hills.sun,
            cardRadius = radius ?: appearance.cardRadius, taskRadius = radius ?: appearance.taskRadius,
            gap = style.gap.takeIf { it in 4..24 }?.dp ?: appearance.gap, taskOpacity = alpha ?: appearance.taskOpacity,
            personal = style)
    )
}
