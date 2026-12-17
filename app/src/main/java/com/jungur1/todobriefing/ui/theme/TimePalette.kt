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
    val danger: Color,
    val appearance: Appearance = classic
)

object TimePalettes {

    // Preserve the original six base palettes for existing callers.
    fun forSlot(slot: TimeOfDaySlot, forceDark: Boolean? = null): TimeGlassPalette {
        val useDark = forceDark ?: (
            slot == TimeOfDaySlot.DAWN ||
                slot == TimeOfDaySlot.EVENING ||
                slot == TimeOfDaySlot.NIGHT
            )
        return if (useDark) darkPaletteFor(slot) else lightPaletteFor(slot)
    }

    private fun lightPaletteFor(slot: TimeOfDaySlot): TimeGlassPalette = when (slot) {
        // 새벽 0-5시: 딥 네이비, 인디고 accent
        TimeOfDaySlot.DAWN -> TimeGlassPalette(
            slot = slot,
            isDark = false,
            bgTop = Color(0xFFEEF0FB),
            bgMid = Color(0xFFE4E7F7),
            bgBottom = Color(0xFFD6DBF0),
            orbPrimary = Color(0x486366F1),
            orbSecondary = Color(0x441E3A8A),
            glassFill = Color(0xCCFFFFFF),
            solidFallbackFill = Color(0xFFF7F8FD),
            glassBorderStart = Color(0xE6FFFFFF),
            glassBorderEnd = Color(0x44FFFFFF),
            textPrimary = Color(0xFF0F172A),
            textSecondary = Color(0xFF475569),
            accent = Color(0xFF4F46E5),
            accentSoft = Color(0x224F46E5),
            success = Color(0xFF059669),
            warning = Color(0xFFD97706),
            danger = Color(0xFFDC2626)
        )
        // 아침 5-11시: 맑은 하늘 파랑, 블루 accent
        TimeOfDaySlot.MORNING -> TimeGlassPalette(
            slot = slot,
            isDark = false,
            bgTop = Color(0xFFE6F1FF),
            bgMid = Color(0xFFDCEBFE),
            bgBottom = Color(0xFFCBE0FC),
            orbPrimary = Color(0x5260A5FA),
            orbSecondary = Color(0x4493C5FD),
            glassFill = Color(0xCCFFFFFF),
            solidFallbackFill = Color(0xFFF8FBFF),
            glassBorderStart = Color(0xE6FFFFFF),
            glassBorderEnd = Color(0x44FFFFFF),
            textPrimary = Color(0xFF0F172A),
            textSecondary = Color(0xFF475569),
            accent = Color(0xFF2563EB),
            accentSoft = Color(0x222563EB),
            success = Color(0xFF059669),
            warning = Color(0xFFD97706),
            danger = Color(0xFFDC2626)
        )
        // 점심 11-14시: 민트·청록, 틸 accent
        TimeOfDaySlot.LUNCH -> TimeGlassPalette(
            slot = slot,
            isDark = false,
            bgTop = Color(0xFFE6FAF4),
            bgMid = Color(0xFFD5F5EC),
            bgBottom = Color(0xFFC3EDE2),
            orbPrimary = Color(0x5234D399),
            orbSecondary = Color(0x442DD4BF),
            glassFill = Color(0xCCFFFFFF),
            solidFallbackFill = Color(0xFFF5FDFA),
            glassBorderStart = Color(0xE6FFFFFF),
            glassBorderEnd = Color(0x44FFFFFF),
            textPrimary = Color(0xFF042F2E),
            textSecondary = Color(0xFF365F59),
            accent = Color(0xFF0D9488),
            accentSoft = Color(0x240D9488),
            success = Color(0xFF059669),
            warning = Color(0xFFD97706),
            danger = Color(0xFFDC2626)
        )
        // 낮 14-17시: 연한 스카이, 스카이 accent
        TimeOfDaySlot.AFTERNOON -> TimeGlassPalette(
            slot = slot,
            isDark = false,
            bgTop = Color(0xFFE8F6FD),
            bgMid = Color(0xFFF0F9FF),
            bgBottom = Color(0xFFD6EEFB),
            orbPrimary = Color(0x5038BDF8),
            orbSecondary = Color(0x407DD3FC),
            glassFill = Color(0xCCFFFFFF),
            solidFallbackFill = Color(0xFFFAFDFF),
            glassBorderStart = Color(0xE6FFFFFF),
            glassBorderEnd = Color(0x44FFFFFF),
            textPrimary = Color(0xFF0B192C),
            textSecondary = Color(0xFF334155),
            accent = Color(0xFF0284C7),
            accentSoft = Color(0x220284C7),
            success = Color(0xFF059669),
            warning = Color(0xFFD97706),
            danger = Color(0xFFDC2626)
        )
        // 저녁 17-21시: 라벤더·보라, 바이올렛 accent
        TimeOfDaySlot.EVENING -> TimeGlassPalette(
            slot = slot,
            isDark = false,
            bgTop = Color(0xFFF3EEFF),
            bgMid = Color(0xFFEDE5FF),
            bgBottom = Color(0xFFE0D7FB),
            orbPrimary = Color(0x50A78BFA),
            orbSecondary = Color(0x44C4B5FD),
            glassFill = Color(0xCCFFFFFF),
            solidFallbackFill = Color(0xFFFBF9FF),
            glassBorderStart = Color(0xE6FFFFFF),
            glassBorderEnd = Color(0x44FFFFFF),
            textPrimary = Color(0xFF2E1065),
            textSecondary = Color(0xFF5B4B8A),
            accent = Color(0xFF7C3AED),
            accentSoft = Color(0x247C3AED),
            success = Color(0xFF059669),
            warning = Color(0xFFD97706),
            danger = Color(0xFFDC2626)
        )
        // 밤 21-24시: 다크 슬레이트, 라이트블루 accent
        TimeOfDaySlot.NIGHT -> TimeGlassPalette(
            slot = slot,
            isDark = false,
            bgTop = Color(0xFFE2E8F0),
            bgMid = Color(0xFFEBEFF5),
            bgBottom = Color(0xFFCBD5E1),
            orbPrimary = Color(0x4493C5FD),
            orbSecondary = Color(0x3C64748B),
            glassFill = Color(0xCCFFFFFF),
            solidFallbackFill = Color(0xFFF8FAFC),
            glassBorderStart = Color(0xE6FFFFFF),
            glassBorderEnd = Color(0x44FFFFFF),
            textPrimary = Color(0xFF0F172A),
            textSecondary = Color(0xFF334155),
            accent = Color(0xFF3B82F6),
            accentSoft = Color(0x223B82F6),
            success = Color(0xFF059669),
            warning = Color(0xFFD97706),
            danger = Color(0xFFDC2626)
        )
    }

    private fun darkPaletteFor(slot: TimeOfDaySlot): TimeGlassPalette = when (slot) {
        // 새벽 0-5시: 딥 네이비, 인디고 accent
        TimeOfDaySlot.DAWN -> TimeGlassPalette(
            slot = slot,
            isDark = true,
            bgTop = Color(0xFF0B1230),
            bgMid = Color(0xFF111A3E),
            bgBottom = Color(0xFF070C22),
            orbPrimary = Color(0x556366F1),
            orbSecondary = Color(0x3D3730A3),
            glassFill = Color(0x30FFFFFF),
            solidFallbackFill = Color(0xFF151E44),
            glassBorderStart = Color(0x59C7D2FE),
            glassBorderEnd = Color(0x18FFFFFF),
            textPrimary = Color(0xFFEEF2FF),
            textSecondary = Color(0xFFA5B0D6),
            accent = Color(0xFF818CF8),
            accentSoft = Color(0x33818CF8),
            success = Color(0xFF34D399),
            warning = Color(0xFFFBBF24),
            danger = Color(0xFFF87171)
        )
        // 아침 5-11시: 맑은 하늘 파랑, 블루 accent
        TimeOfDaySlot.MORNING -> TimeGlassPalette(
            slot = slot,
            isDark = true,
            bgTop = Color(0xFF0F1E3D),
            bgMid = Color(0xFF14274D),
            bgBottom = Color(0xFF0B1630),
            orbPrimary = Color(0x5260A5FA),
            orbSecondary = Color(0x4493C5FD),
            glassFill = Color(0x38FFFFFF),
            solidFallbackFill = Color(0xFF182A4D),
            glassBorderStart = Color(0x66BFDBFE),
            glassBorderEnd = Color(0x18FFFFFF),
            textPrimary = Color(0xFFF1F5F9),
            textSecondary = Color(0xFFCBD5E1),
            accent = Color(0xFF60A5FA),
            accentSoft = Color(0x3360A5FA),
            success = Color(0xFF34D399),
            warning = Color(0xFFFBBF24),
            danger = Color(0xFFF87171)
        )
        // 점심 11-14시: 민트·청록, 틸 accent
        TimeOfDaySlot.LUNCH -> TimeGlassPalette(
            slot = slot,
            isDark = true,
            bgTop = Color(0xFF0A2421),
            bgMid = Color(0xFF0E2C28),
            bgBottom = Color(0xFF071815),
            orbPrimary = Color(0x5234D399),
            orbSecondary = Color(0x442DD4BF),
            glassFill = Color(0x36FFFFFF),
            solidFallbackFill = Color(0xFF12302C),
            glassBorderStart = Color(0x6699F6E4),
            glassBorderEnd = Color(0x18FFFFFF),
            textPrimary = Color(0xFFF0FDFA),
            textSecondary = Color(0xFFA7D7CF),
            accent = Color(0xFF2DD4BF),
            accentSoft = Color(0x332DD4BF),
            success = Color(0xFF34D399),
            warning = Color(0xFFFBBF24),
            danger = Color(0xFFF87171)
        )
        // 낮 14-17시: 연한 스카이, 스카이 accent
        TimeOfDaySlot.AFTERNOON -> TimeGlassPalette(
            slot = slot,
            isDark = true,
            bgTop = Color(0xFF0C2233),
            bgMid = Color(0xFF0F2A3F),
            bgBottom = Color(0xFF081826),
            orbPrimary = Color(0x5938BDF8),
            orbSecondary = Color(0x407DD3FC),
            glassFill = Color(0x36FFFFFF),
            solidFallbackFill = Color(0xFF142E44),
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
        // 저녁 17-21시: 라벤더·보라, 바이올렛 accent
        TimeOfDaySlot.EVENING -> TimeGlassPalette(
            slot = slot,
            isDark = true,
            bgTop = Color(0xFF1E1538),
            bgMid = Color(0xFF251A45),
            bgBottom = Color(0xFF140E28),
            orbPrimary = Color(0x5CA78BFA),
            orbSecondary = Color(0x448B5CF6),
            glassFill = Color(0x3AFFFFFF),
            solidFallbackFill = Color(0xFF2A2050),
            glassBorderStart = Color(0x66DDD6FE),
            glassBorderEnd = Color(0x18FFFFFF),
            textPrimary = Color(0xFFF5F3FF),
            textSecondary = Color(0xFFC9BFE8),
            accent = Color(0xFFA78BFA),
            accentSoft = Color(0x33A78BFA),
            success = Color(0xFF34D399),
            warning = Color(0xFFFBBF24),
            danger = Color(0xFFF87171)
        )
        // 밤 21-24시: 다크 슬레이트, 라이트블루 accent
        TimeOfDaySlot.NIGHT -> TimeGlassPalette(
            slot = slot,
            isDark = true,
            bgTop = Color(0xFF0F172A),
            bgMid = Color(0xFF1E293B),
            bgBottom = Color(0xFF0B1120),
            orbPrimary = Color(0x4093C5FD),
            orbSecondary = Color(0x33475569),
            glassFill = Color(0x2EFFFFFF),
            solidFallbackFill = Color(0xFF1A2436),
            glassBorderStart = Color(0x59BFDBFE),
            glassBorderEnd = Color(0x18FFFFFF),
            textPrimary = Color(0xFFF1F5F9),
            textSecondary = Color(0xFF94A3B8),
            accent = Color(0xFF93C5FD),
            accentSoft = Color(0x3393C5FD),
            success = Color(0xFF34D399),
            warning = Color(0xFFFBBF24),
            danger = Color(0xFFF87171)
        )
    }
}
