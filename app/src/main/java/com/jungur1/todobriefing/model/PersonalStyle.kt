package com.jungur1.todobriefing.model

import com.google.gson.Gson

data class PersonalStyle(
    val effectEnabled: Boolean = true, val accent: String = "", val alpha: Int = 0, val radius: Int = -1, val shadow: Int = -1,
    val scale: Int = 100, val bold: Boolean = false, val gap: Int = 0,
    val backdrop: String = "", val photo: String = "", val weather: String = "",
    val intensity: Int = 18, val motion: Int = 100, val autoDark: Boolean = false,
    val nightStart: Int = 20, val dayStart: Int = 7,
    val night: String = "", val weekend: String = ""
) {
    fun isNight(hour: Int) = if (nightStart > dayStart) hour >= nightStart || hour < dayStart
        else hour in nightStart until dayStart

    fun resolve(base: VisualTheme, hour: Int, weekendDay: Boolean): VisualTheme = when {
        isNight(hour) && night.isNotEmpty() -> VisualTheme.restore(night)
        weekendDay && weekend.isNotEmpty() -> VisualTheme.restore(weekend)
        else -> base
    }

    fun duration(ms: Int) = ms * motion.coerceIn(0, 200) / 100
    fun encode(): String = Gson().toJson(this)

    companion object {
        fun decode(value: String?): PersonalStyle = runCatching {
            Gson().fromJson(value, PersonalStyle::class.java)?.copy()
        }.getOrNull() ?: PersonalStyle()
    }
}
