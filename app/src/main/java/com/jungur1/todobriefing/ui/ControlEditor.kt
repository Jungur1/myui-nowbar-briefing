package com.jungur1.todobriefing.ui

import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import com.jungur1.todobriefing.model.*
import com.jungur1.todobriefing.ui.theme.TimeGlassPalette
import kotlin.math.abs

@Composable
internal fun ControlEditor(s: BriefingSettings, p: TimeGlassPalette, group: SettingGroup,
    update: ((BriefingSettings) -> BriefingSettings) -> Unit) {
    val c = s.controls
    fun edit(f: (Controls) -> Controls) = update { it.copy(controls=f(it.controls)) }
    val actions = RowAction.entries.map { it to it.label }
    when (group) {
        SettingGroup.TABS -> {
            val tabs = DayTab.entries.sortedBy { c.tabs.indexOf(it.name).let { i -> if(i<0) 99 else i } }
            if (s.bottomTabs) {
                Text("하단 탭 · 손잡이를 끌어 이동")
                DragRows(tabs.filter { it.name in c.tabs },p,{it.title}) { rows -> edit { it.copy(tabs=rows.map { t -> t.name }) } }
                tabs.filter { it!=DayTab.HOME }.forEach { tab ->
                    ToggleRow(tab.title+" 탭","하단 바로가기",tab.name in c.tabs,p) { v ->
                        edit { it.copy(tabs=if(v) it.tabs+tab.name else it.tabs-tab.name, start=if(!v && it.start==tab.name) "HOME" else it.start) }
                    }
                }
                StyleOptions("시작 화면",c.start,tabs.filter { it.name in c.tabs }.map { it.name to it.title }) { v -> edit { it.copy(start=v) } }
            }
        }
        SettingGroup.CARDS -> {
            StyleOptions("홈의 할 일 수",c.limit,listOf(3,5,8,12).map { it to "${it}개" }) { v -> edit { it.copy(limit=v) } }
            ToggleRow("완료 항목 자동 접기","홈에서 숨기고 달력에는 표시합니다.",c.done,p) { v -> edit { it.copy(done=v) } }
            listOf(HomeSection.TODOS,HomeSection.WEEKLY).forEach { card ->
                ToggleRow(card.label,card.description,card.name !in c.hidden,p) { v ->
                    edit { it.copy(hidden=if(v) it.hidden-card.name else it.hidden+card.name) }
                }
            }
            if (s.categoryOrder.isNotEmpty()) {
                MultipleOptions("달력에서 기본으로 접을 목록", s.categoryOrder, c.folded, p) { name ->
                    edit { it.copy(folded=if(name in it.folded) it.folded-name else it.folded+name) }
                }
            }
        }
        SettingGroup.ORDER -> {
            Text("홈 카드 순서 · 손잡이를 끌어 이동")
            DragRows(HomeSection.normalizeOrder(s.homeSectionOrder),p,{it.label}) { list -> update { it.copy(homeSectionOrder=list) } }
            Text("미리보기",color=p.accent)
            HomeSection.normalizeOrder(s.homeSectionOrder).filter {
                when(it) {
                    HomeSection.WEATHER -> s.showWeather
                    HomeSection.TODAY_EVENTS -> s.showTodayEvents
                    HomeSection.TOMORROW_EVENTS -> s.showTomorrowEvents
                    else -> it.name !in c.hidden
                }
            }.forEach { card ->
                Surface(Modifier.fillMaxWidth().padding(vertical=3.dp),color=p.accentSoft,shape=MaterialTheme.shapes.medium) {
                    Text(card.label + if(card==HomeSection.TODOS) " · 최대 ${c.limit}개" else "",Modifier.padding(12.dp),color=p.textPrimary)
                }
            }
        }
        SettingGroup.SLIDE -> {
            if (s.allowSwipe) {
                Text("짧게 밀면 버튼이 열립니다. 길게 밀기는 손을 놓을 때 실행됩니다.")
                StyleOptions("왼쪽 버튼",c.action(true,false,s.swipeTomorrow),actions) { v -> edit { it.copy(left=v) } }
                StyleOptions("오른쪽 버튼",c.right,actions) { v -> edit { it.copy(right=v) } }
                ToggleRow("길게 밀어 바로 실행","끄면 버튼만 열립니다.",s.swipeCommit,p) { v -> update { it.copy(swipeCommit=v) } }
                if (s.swipeCommit) {
                    val long = listOf(null to "버튼과 동일") + actions
                    StyleOptions("왼쪽 길게",c.farLeft,long) { v -> edit { it.copy(farLeft=v) } }
                    StyleOptions("오른쪽 길게",c.farRight,long) { v -> edit { it.copy(farRight=v) } }
                    StyleOptions("실행 거리",c.distance,listOf(48,62,80).map { it to "$it%" }) { v -> edit { it.copy(distance=v) } }
                }
                StyleOptions("진동 피드백",c.feedback,listOf(0 to "끔",1 to "가볍게",2 to "강하게")) { v -> edit { it.copy(feedback=v) } }
                StyleOptions("버튼 색상 · 삭제는 빨강",c.color,listOf(-1 to "기본",0 to "파랑",1 to "민트",3 to "보라")) { v -> edit { it.copy(color=v) } }
                ToggleRow("동작 아이콘","버튼의 문구와 함께 표시합니다.",c.icons,p) { v -> edit { it.copy(icons=v) } }
                var width by remember { mutableIntStateOf(1) }
                var delta by remember { mutableFloatStateOf(0f) }
                var message by remember { mutableStateOf("여기를 좌우로 밀어 연습하세요") }
                Surface(Modifier.fillMaxWidth().onSizeChanged { width=it.width }.draggable(
                    state=rememberDraggableState { dx ->
                        delta+=dx
                        val far=s.swipeCommit && abs(delta)>=width*c.distance/100f
                        message=(if(far) "실행" else "버튼")+" · "+c.action(delta<0,far,s.swipeTomorrow).label
                    },orientation=Orientation.Horizontal,onDragStarted={ delta=0f }),color=p.accentSoft,shape=MaterialTheme.shapes.medium) {
                    Text(message,Modifier.padding(20.dp),color=p.textPrimary)
                }
            }
        }
        SettingGroup.TAP -> {
            StyleOptions("한 번 누르기", c.tap, actions.filter { it.first != RowAction.DELETE }) { v -> edit { it.copy(tap=v) } }
            StyleOptions("길게 누르기",c.hold,actions) { v -> edit { it.copy(hold=v) } }
            StyleOptions("두 번 탭",c.double,actions) { v -> edit { it.copy(double=v) } }
            StyleOptions("삭제·이동 되돌리기",c.undo,listOf(4,6,10,15).map { it to "${it}초" }) { v -> edit { it.copy(undo=v) } }
        }
        SettingGroup.HAND -> {
            ToggleRow("왼손 모드","하단 추가 버튼을 왼쪽으로 옮깁니다.",c.leftHand,p) { v -> edit { it.copy(leftHand=v) } }
            ToggleRow("날짜 밀기","달력 상단을 좌우로 밀어 날짜를 바꿉니다.",c.dateSwipe,p) { v -> edit { it.copy(dateSwipe=v) } }
            ToggleRow("당겨서 새로고침","목록 맨 위에서 아래로 당깁니다.",c.pull,p) { v -> edit { it.copy(pull=v) } }
                }
        else -> Unit
    }
}
