package com.jungur1.todobriefing.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.jungur1.todobriefing.model.*
import com.google.gson.Gson

internal data class StyleSnapshot(
    val theme: VisualTheme = VisualTheme.HORIZON,
    val mode: ThemeMode = ThemeMode.SYSTEM,
    val style: PersonalStyle = PersonalStyle(),
    val compact: Boolean = false,
    val weather: Boolean = true,
    val today: Boolean = true,
    val tomorrow: Boolean = true,
    val solid: Boolean = false,
    val scene: Boolean = true
) {
    constructor(s: BriefingSettings): this(s.visualTheme,s.themeMode,s.personal,s.compactTodoLayout,
        s.showWeather,s.showTodayEvents,s.showTomorrowEvents,s.reduceTransparency,s.weatherScene)
    fun applyTo(s: BriefingSettings) = s.copy(visualTheme=theme,themeMode=mode,personal=style,compactTodoLayout=compact,
        showWeather=weather,showTodayEvents=today,showTomorrowEvents=tomorrow,reduceTransparency=solid,weatherScene=scene)
    fun changes(old: StyleSnapshot) = listOfNotNull(
        if (theme != old.theme) "테마 → ${theme.label}" else null,
        if (mode != old.mode) "밝기 → ${mode.label}" else null,
        if (style != old.style) "색상·카드·글자·배경·자동 전환 설정 교체" else null,
        if (compact != old.compact) "컴팩트 보기" to compact else null,
        if (weather != old.weather) "날씨 카드" to weather else null,
        if (today != old.today) "오늘 일정" to today else null,
        if (tomorrow != old.tomorrow) "내일 일정" to tomorrow else null,
        if (solid != old.solid) "투명도 줄이기" to solid else null,
        if (scene != old.scene) "날씨 효과" to scene else null
    ).map { if (it is Pair<*,*>) it.first.toString() + if (it.second == true) " 켜기" else " 끄기" else it.toString() }
}

@Composable
internal fun StylePresets(s: BriefingSettings, update: ((BriefingSettings) -> BriefingSettings) -> Unit) {
    val prefs = LocalContext.current.getSharedPreferences("style_presets",0)
    val gson = remember { Gson() }
    var revision by remember { mutableIntStateOf(0) }
    val current = StyleSnapshot(s)
    val saved = remember(revision) {
        listOf("내 테마 1","내 테마 2","내 테마 3","직전 설정").mapNotNull { name ->
            runCatching { gson.fromJson(prefs.getString(name,null),StyleSnapshot::class.java)?.let { name to it } }.getOrNull()
        }.toMap()
    }
    fun save(name: String) {
        prefs.edit().putString(name,gson.toJson(current)).apply()
        revision++
    }
    val presets = mapOf(
        "기본형" to StyleSnapshot(),
        "미니멀형" to StyleSnapshot(VisualTheme.CLEAN,compact=true,weather=false,tomorrow=false),
        "업무형" to StyleSnapshot(VisualTheme.GLASS,compact=true,weather=false),
        "기록형" to StyleSnapshot(VisualTheme.PASTEL,style=PersonalStyle(gap=16),tomorrow=false),
        "감성형" to StyleSnapshot(style=PersonalStyle(radius=32,accent="C54767",night="glass")),
        "절전형" to StyleSnapshot(VisualTheme.OLED,ThemeMode.DARK,PersonalStyle(motion=0),solid=true,scene=false)
    ) + saved
    var chosen by remember { mutableStateOf("") }
    var replacing by remember { mutableStateOf("") }
    Text("배경 사진 연결과 홈 카드 표시 옵션도 함께 저장합니다. 절전형은 화면 효과만 줄입니다.")
    OptionPicker("현재 테마 저장", (1..3).map { "내 테마 $it" }, -1, fallback = "저장 위치 선택") { index ->
        val name = "내 테마 ${index + 1}"
        if (name in saved) replacing = name else save(name)
    }
    if (replacing.isNotEmpty()) AlertDialog(onDismissRequest={ replacing="" }, title={ Text("$replacing 덮어쓰기") },
        confirmButton={ TextButton({ save(replacing); replacing="" }) { Text("저장") } },
        dismissButton={ TextButton({ replacing="" }) { Text("취소") } })
    presets.forEach { (name, snapshot) ->
        TextButton({ chosen=name }, Modifier.fillMaxWidth(),enabled=snapshot!=current) {
            Text(name + if (snapshot==current) " · 적용 중" else " · 변경 내용 보기")
        }
    }
    presets[chosen]?.let { target ->
        AlertDialog(onDismissRequest={ chosen="" }, title={ Text(chosen) },
            text={ Text(target.changes(current).joinToString("\n")) },
            confirmButton={ TextButton({ save("직전 설정"); update { target.applyTo(it) }; chosen="" }) { Text("적용") } },
            dismissButton={ TextButton({ chosen="" }) { Text("취소") } })
    }
}
