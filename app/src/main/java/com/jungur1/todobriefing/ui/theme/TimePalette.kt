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
        val base = when (slot) {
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
        if (forceDark == null || forceDark == base.isDark) return base
        // 다크 강제: 밤 팔레트, 라이트 강제: 낮 팔레트로 전환
        return (if (forceDark) forSlot(TimeOfDaySlot.NIGHT) else forSlot(TimeOfDaySlot.AFTERNOON)).copy(slot = slot)
    }
}
