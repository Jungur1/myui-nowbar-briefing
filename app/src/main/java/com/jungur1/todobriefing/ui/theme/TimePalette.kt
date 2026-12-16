package com.jungur1.todobriefing.ui.theme

import androidx.compose.ui.graphics.Color
import com.jungur1.todobriefing.model.TimeOfDaySlot

data class TimeGlassPalette(
    val slot: TimeOfDaySlot,
    val isDark: Boolean,
    val bgTop: Color,
    val bgMid: Color,
    val bgBottom: Color,
    val orbPrimary: Color,
    val orbSecondary: Color,
    val glassFill: Color,
    val solidFallbackFill: Color,
    val glassBorderStart: Color,
    val glassBorderEnd: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val accentSoft: Color,
    val success: Color,
    val warning: Color,
    val danger: Color
)

object TimePalettes {

    fun forSlot(slot: TimeOfDaySlot, forceDark: Boolean? = null): TimeGlassPalette {
        val useDark = forceDark ?: (slot == TimeOfDaySlot.EVENING || slot == TimeOfDaySlot.NIGHT)
        return if (useDark) darkPaletteFor(slot) else lightPaletteFor(slot)
    }

    private fun lightPaletteFor(slot: TimeOfDaySlot): TimeGlassPalette = when (slot) {
        TimeOfDaySlot.MORNING -> TimeGlassPalette(
            slot = slot,
            isDark = false,
            bgTop = Color(0xFFFFF4E0),
            bgMid = Color(0xFFE6F2FF),
            bgBottom = Color(0xFFD8E8FF),
            orbPrimary = Color(0x66F59E0B),
            orbSecondary = Color(0x5538BDF8),
            glassFill = Color(0xCCFFFFFF),
            solidFallbackFill = Color(0xFFFDFEFF),
            glassBorderStart = Color(0xE6FFFFFF),
            glassBorderEnd = Color(0x40FFFFFF),
            textPrimary = Color(0xFF0F172A),
            textSecondary = Color(0xFF475569),
            accent = Color(0xFFD97706),
            accentSoft = Color(0x24F59E0B),
            success = Color(0xFF059669),
            warning = Color(0xFFD97706),
            danger = Color(0xFFDC2626)
        )
        TimeOfDaySlot.AFTERNOON -> TimeGlassPalette(
            slot = slot,
            isDark = false,
            bgTop = Color(0xFFDCEEFF),
            bgMid = Color(0xFFEAF6FF),
            bgBottom = Color(0xFFCDE5FF),
            orbPrimary = Color(0x550EA5E9),
            orbSecondary = Color(0x443B82F6),
            glassFill = Color(0xCCFFFFFF),
            solidFallbackFill = Color(0xFFFAFDFF),
            glassBorderStart = Color(0xEBFFFFFF),
            glassBorderEnd = Color(0x48FFFFFF),
            textPrimary = Color(0xFF0B192C),
            textSecondary = Color(0xFF334155),
            accent = Color(0xFF0284C7),
            accentSoft = Color(0x220284C7),
            success = Color(0xFF059669),
            warning = Color(0xFFD97706),
            danger = Color(0xFFDC2626)
        )
        TimeOfDaySlot.EVENING -> TimeGlassPalette(
            slot = slot,
            isDark = false,
            bgTop = Color(0xFFFCE7F3),
            bgMid = Color(0xFFF3E8FF),
            bgBottom = Color(0xFFE0E7FF),
            orbPrimary = Color(0x55EC4899),
            orbSecondary = Color(0x448B5CF6),
            glassFill = Color(0xCCFFFFFF),
            solidFallbackFill = Color(0xFFFDFBFF),
            glassBorderStart = Color(0xEBFFFFFF),
            glassBorderEnd = Color(0x48FFFFFF),
            textPrimary = Color(0xFF1E1B4B),
            textSecondary = Color(0xFF4C1D95),
            accent = Color(0xFFDB2777),
            accentSoft = Color(0x24DB2777),
            success = Color(0xFF059669),
            warning = Color(0xFFD97706),
            danger = Color(0xFFDC2626)
        )
        TimeOfDaySlot.NIGHT -> TimeGlassPalette(
            slot = slot,
            isDark = false,
            bgTop = Color(0xFFE2E8F0),
            bgMid = Color(0xFFE0E7FF),
            bgBottom = Color(0xFFCBD5E1),
            orbPrimary = Color(0x446366F1),
            orbSecondary = Color(0x4438BDF8),
            glassFill = Color(0xCCFFFFFF),
            solidFallbackFill = Color(0xFFF8FAFC),
            glassBorderStart = Color(0xEBFFFFFF),
            glassBorderEnd = Color(0x48FFFFFF),
            textPrimary = Color(0xFF0F172A),
            textSecondary = Color(0xFF334155),
            accent = Color(0xFF4F46E5),
            accentSoft = Color(0x224F46E5),
            success = Color(0xFF059669),
            warning = Color(0xFFD97706),
            danger = Color(0xFFDC2626)
        )
    }

    private fun darkPaletteFor(slot: TimeOfDaySlot): TimeGlassPalette = when (slot) {
        TimeOfDaySlot.MORNING -> TimeGlassPalette(
            slot = slot,
            isDark = true,
            bgTop = Color(0xFF231812),
            bgMid = Color(0xFF1A1D2C),
            bgBottom = Color(0xFF111626),
            orbPrimary = Color(0x59F59E0B),
            orbSecondary = Color(0x4438BDF8),
            glassFill = Color(0x38FFFFFF),
            solidFallbackFill = Color(0xFF211E2B),
            glassBorderStart = Color(0x66FDE68A),
            glassBorderEnd = Color(0x18FFFFFF),
            textPrimary = Color(0xFFFFFBEB),
            textSecondary = Color(0xFFD6CFC7),
            accent = Color(0xFFFBBF24),
            accentSoft = Color(0x33FBBF24),
            success = Color(0xFF34D399),
            warning = Color(0xFFFBBF24),
            danger = Color(0xFFF87171)
        )
        TimeOfDaySlot.AFTERNOON -> TimeGlassPalette(
            slot = slot,
            isDark = true,
            bgTop = Color(0xFF0D2035),
            bgMid = Color(0xFF102840),
            bgBottom = Color(0xFF0A1727),
            orbPrimary = Color(0x590EA5E9),
            orbSecondary = Color(0x443B82F6),
            glassFill = Color(0x36FFFFFF),
            solidFallbackFill = Color(0xFF142A42),
            glassBorderStart = Color(0x66BAE6FD),
            glassBorderEnd = Color(0x18FFFFFF),
            textPrimary = Color(0xFFF0F9FF),
            textSecondary = Color(0xFFBAE6FD),
            accent = Color(0xFF38BDF8),
            accentSoft = Color(0x3338BDF8),
            success = Color(0xFF34D399),
            warning = Color(0xFFFBBF24),
            danger = Color(0xFFF87171)
        )
        TimeOfDaySlot.EVENING -> TimeGlassPalette(
            slot = slot,
            isDark = true,
            bgTop = Color(0xFF2B1948),
            bgMid = Color(0xFF1F1D4A),
            bgBottom = Color(0xFF121833),
            orbPrimary = Color(0x66EC4899),
            orbSecondary = Color(0x558B5CF6),
            glassFill = Color(0x40FFFFFF),
            solidFallbackFill = Color(0xFF23224A),
            glassBorderStart = Color(0x66FFFFFF),
            glassBorderEnd = Color(0x1AFFFFFF),
            textPrimary = Color(0xFFF8FAFC),
            textSecondary = Color(0xFFCBD5E1),
            accent = Color(0xFFF472B6),
            accentSoft = Color(0x33F472B6),
            success = Color(0xFF34D399),
            warning = Color(0xFFFBBF24),
            danger = Color(0xFFF87171)
        )
        TimeOfDaySlot.NIGHT -> TimeGlassPalette(
            slot = slot,
            isDark = true,
            bgTop = Color(0xFF0B1026),
            bgMid = Color(0xFF111936),
            bgBottom = Color(0xFF090D1E),
            orbPrimary = Color(0x556366F1),
            orbSecondary = Color(0x4438BDF8),
            glassFill = Color(0x33FFFFFF),
            solidFallbackFill = Color(0xFF162040),
            glassBorderStart = Color(0x59FFFFFF),
            glassBorderEnd = Color(0x14FFFFFF),
            textPrimary = Color(0xFFF1F5F9),
            textSecondary = Color(0xFF94A3B8),
            accent = Color(0xFF818CF8),
            accentSoft = Color(0x33818CF8),
            success = Color(0xFF34D399),
            warning = Color(0xFFFBBF24),
            danger = Color(0xFFF87171)
        )
    }
}
