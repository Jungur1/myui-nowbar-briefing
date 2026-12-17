package com.jungur1.todobriefing.model

/** Stored IDs are independent of presentation labels and of light/dark mode. */
enum class VisualTheme(val key: String, val label: String) {
    HORIZON("horizon", "하루 풍경"),
    GLASS("glass", "A · 유리"),
    CLEAN("clean", "B · 심플"),
    PASTEL("pastel", "C · 파스텔"),
    OLED("oled", "E · OLED"),
    CLASSIC("classic", "기존 글래스");

    companion object {
        fun restore(key: String?) = entries.firstOrNull { it.key == key } ?: HORIZON
    }
}
