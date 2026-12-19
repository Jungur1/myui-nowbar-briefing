package com.jungur1.todobriefing.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jungur1.todobriefing.model.*
import com.jungur1.todobriefing.ui.theme.TimeGlassPalette
import com.jungur1.todobriefing.domain.TodoCalendarDay
import java.time.LocalDate

@Composable
internal fun CalendarOptions(group: SettingGroup, s: BriefingSettings, p: TimeGlassPalette, update: ((BriefingSettings)->BriefingSettings)->Unit) {
    val a = s.planner
    val c = a.calendar
    fun edit(f:(PlannerPrefs)->PlannerPrefs) = update { it.copy(planner=f(it.planner)) }
    fun change(f:(CalendarStyle)->CalendarStyle) = edit { it.copy(calendar=f(it.calendar)) }
    val today = LocalDate.now()
    val colors = mapOf("업무" to listTints[0], "생활" to listTints[4])
    Text("미리보기", color=p.accent)
    Row(Modifier.fillMaxWidth()) {
        listOf(0,2,1,3).forEachIndexed { i, left ->
            val day = TodoCalendarDay(today.plusDays(i-2L),today,left,mapOf("업무" to 2,"생활" to 1))
            Column(Modifier.weight(1f),horizontalAlignment=androidx.compose.ui.Alignment.CenterHorizontally) {
                Text(listOf("완료","미완료","오늘","예정")[i],style=MaterialTheme.typography.labelSmall)
                DayCell(a,day,false,i==1,p,colors,Modifier.width(44.dp)) {}
            }
        }
    }
    when (group) {
        SettingGroup.DATES -> {
            StyleOptions("주 시작 요일",a.monday,listOf(false to "일요일",true to "월요일")) { v -> edit { it.copy(monday=v) } }
            StyleOptions("달력 보기",a.week,listOf(false to "월간",true to "주간")) { v -> edit { it.copy(week=v) } }
            StyleOptions("오늘 강조",c.today,listOf("border" to "테두리","fill" to "배경","line" to "밑줄")) { v -> change { it.copy(today=v) } }
            StyleOptions("날짜 간격",c.height,listOf(44 to "좁게",52 to "기본",64 to "넓게")) { v -> change { it.copy(height=v) } }
        }
        SettingGroup.MARKS -> {
            val common=listOf("percent" to "완료율","count" to "개수","color" to "색상만","hide" to "숨김")
            StyleOptions("지난날 · 모두 완료",c.done,listOf("check" to "체크") + common) { v -> change { it.copy(done=v) } }
            StyleOptions("지난날 · 미완료",c.open,listOf("auto" to "오늘과 동일") + common) { v -> change { it.copy(open=v) } }
            Text("개수는 모두 끝낸 날에는 완료한 수, 그 외에는 남은 수입니다.",style=MaterialTheme.typography.bodySmall,color=p.textSecondary)
            StyleOptions("오늘 · 진행 중",a.percent,listOf(false to "남은 개수",true to "완료율")) { v -> edit { it.copy(percent=v) } }
            StyleOptions("미래 날짜",c.future,listOf("count" to "예정 개수","color" to "색상만","hide" to "숨김")) { v -> change { it.copy(future=v) } }
            StyleOptions("일기 표시",c.note,listOf("dot" to "점","book" to "📖","hide" to "숨김")) { v -> change { it.copy(note=v) } }
        }
        else -> {
            StyleOptions("목록 색상",c.mark,listOf("bar" to "막대","dot" to "점","ring" to "원형")) { v -> change { it.copy(mark=v) } }
            val shades=listOf("default" to "기본","red" to "빨강","blue" to "파랑","accent" to "강조색")
            StyleOptions("토요일",c.sat,shades) { v -> change { it.copy(sat=v) } }
            StyleOptions("일요일",c.sun,shades) { v -> change { it.copy(sun=v) } }
            if (s.categoryOrder.isNotEmpty()) {
                MultipleOptions("달력에서 제외할 목록",s.categoryOrder,a.hidden,p) { name -> edit { it.copy(hidden=if(name in it.hidden) it.hidden-name else it.hidden+name) } }
            }
        }
    }
}
