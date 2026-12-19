package com.jungur1.todobriefing.ui

import androidx.compose.foundation.*
import com.jungur1.todobriefing.ui.theme.TimeGlassPalette
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val LocalOptionAccent = compositionLocalOf { Color.Unspecified }

@Composable
internal fun ModeTabs(labels: List<String>, selected: Int, ink: Color = LocalContentColor.current, enabled: Boolean = true, change: (Int) -> Unit) {
    val pill = RoundedCornerShape(50)
    Row(Modifier.fillMaxWidth().selectableGroup().background(ink.copy(alpha = .07f), pill).padding(4.dp)) {
        labels.forEachIndexed { index, label ->
            val active = index == selected
            Box(Modifier.weight(1f).clip(pill)
                .background(if (active) ink.copy(alpha = .16f) else Color.Transparent)
                .selectable(active, enabled = enabled, role = Role.Tab) { change(index) }
                .heightIn(min = 48.dp).padding(6.dp), contentAlignment = Alignment.Center) {
                Text(label, textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = if (active) ink else ink.copy(alpha = .72f),
                    fontSize = 14.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}

@Composable
internal fun DetailRow(title: String, value: String, ink: Color = LocalContentColor.current,
                       accent: Color = MaterialTheme.colorScheme.primary, open: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ink.copy(alpha = .055f))
        .clickable(role = Role.Button, onClick = open).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = ink, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text(value, color = accent, fontSize = 14.sp, maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        Text("›", color = ink.copy(alpha = .55f), fontSize = 26.sp)
    }
}

@Composable
internal fun OptionPicker(title: String, labels: List<String>, index: Int,
                          ink: Color = LocalContentColor.current, accent: Color = MaterialTheme.colorScheme.primary,
                          fallback: String = "선택 안 함", choose: (Int) -> Unit) {
    var showing by remember { mutableStateOf(false) }
    DetailRow(title, labels.getOrNull(index) ?: fallback, ink, accent) { showing = true }
    if (showing) AlertDialog(
        onDismissRequest = { showing = false },
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                labels.forEachIndexed { i, label ->
                    if (i > 0) HorizontalDivider(Modifier.padding(start = 48.dp), color = LocalContentColor.current.copy(alpha = .12f))
                    Row(Modifier.fillMaxWidth().selectable(i == index, role = Role.RadioButton) {
                        showing = false
                        choose(i)
                    }.heightIn(min = 56.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(i == index, null, Modifier.padding(horizontal = 12.dp))
                        Text(label, fontSize = 16.sp, color = if (i == index) MaterialTheme.colorScheme.primary else LocalContentColor.current)
                    }
                }
            }
        },
        confirmButton = { TextButton({ showing = false }) { Text("닫기") } }
    )
}

internal enum class SettingGroup(val page: SettingPage, val title: String, val hint: String) {
    CLOCK(SettingPage.ALARM, "아침 알람", "시각 · 소리 · 권한과 테스트"),
    EXCEPTIONS(SettingPage.ALARM, "요일과 추가 알림", "요일별 예외 · 조용한 시간 · 미완료 알림"),
    CHIP(SettingPage.BAR, "칩과 문구", "자동 형식 · 직접 입력"),
    BODY(SettingPage.BAR, "알림과 잠금화면", "본문 순서 · 개인정보 · 미리보기"),
    WINDOW(SettingPage.BAR, "표시 조건", "일정 연동 · 시간대"),
    THEME(SettingPage.STYLE, "테마와 밝기", "화면 스타일 · 밝기 · 투명도"),
    COLORS(SettingPage.STYLE, "색상과 카드", "포인트 색상 · 모서리 · 그림자"),
    TYPE(SettingPage.STYLE, "글자와 간격", "글자 크기 · 카드 간격"),
    BACK(SettingPage.STYLE, "배경과 움직임", "사진 · 풍경 효과 · 애니메이션"),
    AUTO(SettingPage.STYLE, "자동 전환", "야간 시간 · 주말 테마"),
    PRESETS(SettingPage.STYLE, "내 테마와 프리셋", "저장 · 불러오기"),
    TABS(SettingPage.HOME, "하단 탭", "탭 순서 · 시작 화면"),
    CARDS(SettingPage.HOME, "홈 카드", "날씨 · 일정 · 할 일 · 완료 항목"),
    ORDER(SettingPage.HOME, "카드 순서", "드래그 정렬 · 미리보기"),
    DATES(SettingPage.CALENDAR, "달력 구성", "주 시작 요일 · 보기 · 날짜 간격"),
    MARKS(SettingPage.CALENDAR, "날짜별 표시", "과거 · 오늘 · 미래 · 일기"),
    WEEKEND(SettingPage.CALENDAR, "색상과 목록", "주말 · 목록 색 · 숨길 목록"),
    TASKS(SettingPage.PLAN, "할 일", "정렬 · 빠른 입력 · 템플릿"),
    LISTS(SettingPage.PLAN, "목록", "기본 목록 · 아이콘과 색상"),
    PLAN_CALENDAR(SettingPage.PLAN, "달력", "날짜별 표시 · 색상과 목록"),
    REPORT(SettingPage.PLAN, "리포트", "집계 기준 · 달성 기록"),
    TRASH(SettingPage.PLAN, "휴지통", "삭제한 할 일 보관과 복원"),
    EXTRAS(SettingPage.PLAN, "추가 기능", "디데이 · 반복 · 일기 사진 · 스톱워치"),
    SLIDE(SettingPage.SWIPE, "밀기 동작", "방향별 동작 · 길게 밀기 · 미리보기"),
    TAP(SettingPage.SWIPE, "누르기 동작", "한 번 · 길게 · 두 번 · 되돌리기"),
    HAND(SettingPage.SWIPE, "화면 조작", "왼손 모드 · 날짜 밀기 · 새로고침"),
    SYNC(SettingPage.CLOUD, "동기화 상태", "오프라인 모드 · 갱신 간격 · 최근 결과"),
    TRANSFER(SettingPage.CLOUD, "설정 전송과 백업", "파일 가져오기 · 내보내기 · 서버 백업"),
    SERVER(SettingPage.ADVANCED, "투두 서버", "서버 주소 · 인증 토큰"),
    API(SettingPage.ADVANCED, "브리핑 API", "피드 주소 · 인증 · 연동 데이터"),
    GITHUB(SettingPage.ADVANCED, "GitHub 인증", "앱 업데이트 조회용 토큰")
}

@Composable
internal fun GroupMenu(settings: com.jungur1.todobriefing.model.BriefingSettings, groups: List<SettingGroup>, palette: TimeGlassPalette, open: (SettingGroup) -> Unit) {
    groups.forEachIndexed { i, group ->
        if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = palette.textSecondary.copy(alpha = .18f))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button) { open(group) }
            .padding(horizontal = 16.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(group.title, color = palette.textPrimary, fontWeight = FontWeight.Medium, fontSize = 17.sp)
                val summary = when (group) {
                    SettingGroup.CLOCK -> if (settings.morningAlarmEnabled)
                        "%02d:%02d".format(settings.morningAlarmHour, settings.morningAlarmMinute) else "사용 안 함"
                    SettingGroup.THEME -> settings.visualTheme.label + " · " + settings.themeMode.label
                    SettingGroup.WINDOW -> settings.displayWindowPolicy.label
                    SettingGroup.CHIP -> if (settings.useManualOverride) "직접 입력" else settings.chipFormat.label
                    SettingGroup.SYNC -> if (settings.offline) "오프라인" else "${settings.interval}분마다 갱신"
                    SettingGroup.TAP -> "한 번 누르기 · " + settings.controls.tap.label
                    SettingGroup.SLIDE -> if (!settings.allowSwipe) "사용 안 함" else null
                    else -> null
                }
                Text(summary ?: group.hint, color = if (summary != null) palette.accent else palette.textSecondary,
                    fontSize = 14.sp, lineHeight = 20.sp)
            }
            Text("›", color = palette.textSecondary, fontSize = 26.sp)
        }
    }
}

@Composable
internal fun MultipleOptions(title: String, labels: List<String>, selected: Collection<String>,
                             palette: TimeGlassPalette, toggle: (String) -> Unit) {
    var showing by remember { mutableStateOf(false) }
    DetailRow(title, selected.filter { it in labels }.joinToString(" · ").ifEmpty { "선택 안 함" },
        palette.textPrimary, palette.accent) { showing = true }
    if (showing) AlertDialog(onDismissRequest = { showing = false }, title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                labels.forEach { name ->
                    Row(Modifier.fillMaxWidth().toggleable(name in selected, role = Role.Checkbox) { toggle(name) }
                        .heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(name in selected, null, Modifier.padding(end = 14.dp))
                        Text(name, fontSize = 16.sp)
                    }
                }
            }
        }, confirmButton = { TextButton({ showing = false }) { Text("완료") } })
}
