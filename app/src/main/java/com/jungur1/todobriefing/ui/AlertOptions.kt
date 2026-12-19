package com.jungur1.todobriefing.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.jungur1.todobriefing.model.*
import com.jungur1.todobriefing.domain.BriefingEngine
import com.jungur1.todobriefing.ui.theme.TimeGlassPalette

@Composable
internal fun AlertOptions(page:SettingPage,s:BriefingSettings,p:TimeGlassPalette,update:((BriefingSettings)->BriefingSettings)->Unit) {
    val a=s.alerts
    fun edit(f:(AlertPrefs)->AlertPrefs) = update { it.copy(alerts=f(it.alerts)) }
    val ctx=LocalContext.current
    when(page) {
        SettingPage.ALARM -> {
            if(s.morningAlarmEnabled) {
                var day by remember { mutableIntStateOf(1) }
                val days="월화수목금토일".map { it.toString() }
                StyleOptions("요일별 예외",day,days.mapIndexed { i,d -> i+1 to d }) { day=it }
                val time=a.times[day] ?: (s.morningAlarmHour*60+s.morningAlarmMinute)
                val label=if(time<0) "끔" else "%02d:%02d".format(time/60,time%60)
                val selected=day
                TextButton({
                    android.app.TimePickerDialog(ctx,{_,h,m->edit { it.copy(times=it.times+(selected to h*60+m)) }},
                        if(time>=0) time/60 else 7,if(time>=0) time%60 else 0,true).show()
                }) { Text("${days[day-1]}요일 $label · 시간 변경") }
                Row {
                    TextButton({edit { it.copy(times=it.times-day) }}) { Text("기본 시간 사용") }
                    TextButton({edit { it.copy(times=it.times+(day to -1)) }}) { Text("이 요일 끄기") }
                }
            }
            StyleOptions("조용한 시간 · 아침 알람 무음, 저녁 알림 생략",a.quietStart,
                listOf(-1 to "끔",21 to "21~07시",22 to "22~07시",23 to "23~07시")) { v -> edit { it.copy(quietStart=v) } }
            StyleOptions("미완료 알림 · 선택 시각부터 23시 전 첫 갱신",a.evening,
                listOf(-1 to "끔",18 to "18시",19 to "19시",20 to "20시",21 to "21시")) { v -> edit { it.copy(evening=v) } }
        }
        SettingPage.BAR -> {
            val labels=listOf("남은 개수","진행률","다음 할 일","다음 일정")
            Text("본문 · 선택 순서대로 표시합니다. 모두 해제하면 자동입니다.")
            MultipleOptions("본문 구성",labels,a.parts,p) { part -> edit { it.copy(parts=if(part in it.parts) it.parts-part else it.parts+part) } }
            if (a.parts.isNotEmpty()) Text(a.parts.joinToString(" → "))
            StyleOptions("잠금화면",if(s.hideDetailsOnLockscreen) a.privacy.coerceAtLeast(1) else 0,
                listOf(0 to "기본",1 to "요약",2 to "개수만",3 to "앱 이름만")) { v ->
                update { it.copy(hideDetailsOnLockscreen=v!=0,alerts=it.alerts.copy(privacy=v)) }
            }
            val now=System.currentTimeMillis()
            val payload=BriefingEngine.buildNotificationPayload(listOf(BriefingTodo("preview","산책하기"),
                BriefingTodo("done","책 읽기",true)),emptyList(),s,now,java.time.LocalTime.now().hour)
            Surface(Modifier.fillMaxWidth(),shape=MaterialTheme.shapes.large,color=p.accentSoft) {
                Column(Modifier.padding(14.dp)) {
                    Text("예시 · "+payload.chipText,color=p.accent)
                    Text(payload.title,color=p.textPrimary)
                    Text(payload.body,color=p.textSecondary)
                    if(s.hideDetailsOnLockscreen) Text("잠금화면 · "+payload.publicSummaryBody,color=p.textSecondary)
                }
            }
        }
        SettingPage.WIDGET -> {
            StyleOptions("위젯 배경",a.widgetTheme,listOf("" to "네이비","oled" to "검정","forest" to "숲","plum" to "자두")) { v -> edit { it.copy(widgetTheme=v) } }
            StyleOptions("불투명도",a.opacity,listOf(60,80,100).map{it to "$it%"}) { v -> edit { it.copy(opacity=v) } }
            StyleOptions("글자 크기",a.scale,listOf(90,100,110,120).map{it to "$it%"}) { v -> edit { it.copy(scale=v) } }
            ToggleRow("가까운 디데이","홈 위젯에 표시합니다.",s.widgetMilestone,p) { v -> update { it.copy(widgetMilestone=v) } }
        }
        else -> Unit
    }
}
