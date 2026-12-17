package com.jungur1.todobriefing.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jungur1.todobriefing.model.*
import com.jungur1.todobriefing.ui.theme.TimeGlassPalette

@Composable
internal fun PlannerOptions(s:BriefingSettings, p:TimeGlassPalette, trash:List<BriefingTodo>,
    restore:(BriefingTodo)->Unit, update:((BriefingSettings)->BriefingSettings)->Unit) {
    val a=s.planner
    fun edit(f:(PlannerPrefs)->PlannerPrefs) = update { it.copy(planner=f(it.planner)) }
    var group by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("할 일") }
    val groups=listOf("할 일","목록","달력","리포트","휴지통")
    Choices(groups,{it==group}) { group=it }
    when(group) {
        "할 일" -> {
            StyleOptions("기본 정렬",a.sort,listOf("" to "기존·수동","due" to "마감순","recent" to "최신순","name" to "제목순","star" to "중요순")) { v -> edit { it.copy(sort=v) } }
            ToggleRow("미완료 자동 이월","전날 미완료 일반 할 일만 이동합니다. 반복·알림·마감과 실행 중인 항목은 제외합니다.",a.carry,p) { v -> edit { it.copy(carry=v) } }
            if (a.carry) StyleOptions("하루 시작 · 이월 시각 이후 첫 갱신",a.start,listOf(0,3,5,7,9).map { it to "${it}시" }) { v -> edit { it.copy(start=v) } }
            ToggleRow("완료 진동","할 일을 체크할 때 진동합니다.",a.haptic,p) { v -> edit { it.copy(haptic=v) } }
            ToggleRow("하위 항목 펼치기","할 일 아래에 체크리스트를 표시합니다.",a.steps,p) { v -> edit { it.copy(steps=v) } }
            ToggleRow("빠른 입력","한 건 추가에서 ‘! 내일 9:30 회의’처럼 입력합니다. 날짜는 선택한 날 기준입니다.",a.quick,p) { v -> edit { it.copy(quick=v) } }
            var template by remember { mutableStateOf("") }
            OutlinedTextField(template,{ template=it.take(120) },label={Text("자주 쓰는 할 일")},singleLine=true)
            TextButton({ val v=template.trim();edit { it.copy(templates=(it.templates+v).distinct()) };template="" },
                enabled=template.isNotBlank() && a.templates.size<12) { Text("템플릿 추가") }
            a.templates.forEach { name -> TextButton({ edit { it.copy(templates=it.templates-name) } }) { Text("삭제 · $name") } }
        }
        "목록" -> {
            StyleOptions("새 할 일의 기본 목록",a.defaultList,listOf("" to "지정 안 함")+s.categoryOrder.map { it to it }) { v -> edit { it.copy(defaultList=v) } }
            Text("브리핑의 편집에서 목록 순서를 바꿀 수 있습니다. 아이콘과 색상은 이 기기의 달력 목록에 적용합니다.")
            var selected by remember { mutableStateOf(s.categoryOrder.firstOrNull().orEmpty()) }
            Choices(s.categoryOrder,{ it==selected }) { selected=it }
            if (selected.isNotBlank()) {
                val key=selected
                StyleOptions("목록 아이콘",a.icons[key].orEmpty(),listOf("" to "기본","⭐" to "⭐","📚" to "📚","🏠" to "🏠","💼" to "💼","🌿" to "🌿","❤️" to "❤️")) { v -> edit { it.copy(icons=it.icons+(key to v)) } }
                StyleOptions("목록 색",a.colors[key] ?: -1,listOf(-1 to "기본",0 to "파랑",1 to "민트",2 to "빨강",3 to "보라",4 to "주황",5 to "분홍")) { v -> edit { it.copy(colors=it.colors+(key to v)) } }
            }
        }
        "달력" -> {
            ToggleRow("월요일부터 시작","끄면 일요일부터 표시합니다.",a.monday,p) { v -> edit { it.copy(monday=v) } }
            ToggleRow("주간 보기","선택한 주의 날짜를 표시합니다.",a.week,p) { v -> edit { it.copy(week=v) } }
            ToggleRow("완료율 표시","남은 개수 대신 완료율을 표시합니다.",a.percent,p) { v -> edit { it.copy(percent=v) } }
            Text("달력 집계와 목록에서 제외할 카테고리")
            Choices(s.categoryOrder,{it in a.hidden}) { name -> edit { it.copy(hidden=if(name in it.hidden) it.hidden-name else it.hidden+name) } }
        }
        "리포트" -> {
            StyleOptions("기록 탭 집계",a.stats,listOf("" to "전체","task" to "일반 할 일","routine" to "반복만")) { v -> edit { it.copy(stats=v) } }
            ToggleRow("주간","이번 주 완료율",a.showWeek,p) { v -> edit { it.copy(showWeek=v) } }
            ToggleRow("월간","이번 달 완료율",a.showMonth,p) { v -> edit { it.copy(showMonth=v) } }
            ToggleRow("달성 기록","최근 28일과 연속 달성일",a.grass,p) { v -> edit { it.copy(grass=v) } }
        }
        else -> {
            ToggleRow("삭제한 할 일 보관","켠 뒤 앱에서 삭제한 최근 30건을 이 기기에 보관합니다. 꺼도 이미 보관한 항목은 유지됩니다.",a.trash,p) { v -> edit { it.copy(trash=v) } }
            if (trash.isEmpty()) Text("보관한 할 일이 없습니다.")
            trash.forEach { t ->
                Row(Modifier.fillMaxWidth(),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                    Text(t.title,Modifier.weight(1f))
                    TextButton({ restore(t) }) { Text("복원") }
                }
            }
        }
    }
    HorizontalDivider(Modifier.padding(vertical=10.dp))
}
