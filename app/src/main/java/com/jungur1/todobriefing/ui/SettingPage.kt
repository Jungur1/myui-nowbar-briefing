package com.jungur1.todobriefing.ui

import com.jungur1.todobriefing.model.BriefingSettings

internal enum class SettingPage(val group: String, val title: String, val hint: String, val keywords: String = "") {
    STYLE("개인화", "테마와 화면", "화면 스타일 · 밝기 · 날씨 효과", "사진 글꼴 글자 그림자 색상 모서리 프리셋 주말 자동 간격 야간 애니메이션 다크 라이트 시스템 OLED 유리 심플 글래스 하루 풍경 파스텔 투명도 고대비 배경"),
    HOME("개인화", "홈 화면과 하단 탭", "날씨와 일정 카드 · 할 일 간격", "오늘 내일 컴팩트 배치 모두보기"),
    SWIPE("개인화", "누르기와 스와이프", "탭 동작 · 카테고리 변경 · 밀기", "제스처 두번 탭 길게 누르기 진동 피드백 왼손 연습 실행 거리 감도 당겨서 새로고침 삭제 내일 이월 바로 실행"),
    CALENDAR("개인화","달력","주 시작 요일 · 지난날 체크 · 날짜 표시","캘린더 월요일 일요일 토요일 주말 완료율 개수 미래 주간 월간 일기 색상 크기 숨김 미완료 지난 날짜"),
    PLAN("개인화", "플래너와 기록", "디데이 · 반복 · 통계 · 일기 사진", "휴지통 복원 정렬 자동 이월 달력 월요일 주간 템플릿 빠른 입력 기분 기록 리포트 하위 목록 위젯 기념일 완료율 고급 스톱워치"),
    ALARM("알림", "아침 브리핑 알람", "시간 · 소리와 진동 · 알림 테스트", "저녁 미완료 요일 방해 금지 조용한 시간 정확한 권한 모닝"),
    WIDGET("알림","홈 위젯","테마 · 투명도 · 글자 크기 · 디데이"),
    BAR("알림", "Now Bar", "칩 문구 · 잠금화면 · 표시 시간", "나우바 제목 본문 개인정보 요약 일정 정책 수동 알림"),
    CLOUD("연동","동기화와 백업","상태 · 기기 간 설정 전송 · 복원","내보내기 가져오기 오프라인 주기 파일 보관 기간 연결 테스트"),
    SERVER("연동", "투두 서버", "할 일 동기화 · 연결 상태", "동기화 투두서버"),
    FEED("연동", "뮤이 브리핑", "피드 · Drive 파일 · 자동 동기화", "아침 연동 API URL 인증 토큰 CF Access 드라이브 15분"),
    REFRESH("연동", "캘린더와 갱신", "일정 권한 · 데이터 새로고침", "달력 자동 강제 실데이터"),
    UPDATE("시스템", "앱 업데이트", "새 버전 확인 · 릴리스", "다운로드 릴리스 apk"),
    PERMISSION("시스템","권한과 진단","알림 · 캘린더 · 정확한 알람 · 배터리","테스트 권한 설정"),
    LOCK("시스템","화면 잠금","앱 · 일기 · 생체 인증","지문 보안 비밀번호"),
    ADVANCED("시스템", "고급 옵션", "서버 주소 · 브리핑 API · GitHub 인증", "고급 설정 토큰 연동 끄기 초기화 비밀키 피드 인증 주소 HTTPS CF Access"),
    ABOUT("시스템", "앱 정보", "제품 소개 · 개인정보", "버전");

    fun matches(query: String): Boolean {
        val index = "$group$title$hint$keywords".lowercase().replace(" ", "")
        return query.lowercase().trim().split(Regex("\\s+")).all { it in index }
    }

    fun defaults(s: BriefingSettings): BriefingSettings {
        val d = BriefingSettings()
        return when (this) {
            STYLE -> s.copy(personal=d.personal, visualTheme=d.visualTheme, themeMode=d.themeMode,
                weatherScene=d.weatherScene, reduceTransparency=d.reduceTransparency)
            HOME -> s.copy(homeSectionOrder=d.homeSectionOrder, controls=s.controls.copy(tabs=d.controls.tabs, start="HOME",hidden=emptySet(),folded=emptySet(),limit=5,done=false), bottomTabs=d.bottomTabs, showWeather=d.showWeather, showTodayEvents=d.showTodayEvents,
                showTomorrowEvents=d.showTomorrowEvents, compactTodoLayout=d.compactTodoLayout)
            SWIPE -> s.copy(controls=d.controls.copy(tabs=s.controls.tabs,start=s.controls.start,hidden=s.controls.hidden,limit=s.controls.limit,
                done=s.controls.done,folded=s.controls.folded,taskOrder=s.controls.taskOrder), allowSwipe=d.allowSwipe, swipeTomorrow=d.swipeTomorrow, swipeCommit=d.swipeCommit)
            CALENDAR -> s.copy(planner=s.planner.copy(calendar=d.planner.calendar,monday=false,week=false,percent=false,hidden=emptySet()))
            PLAN -> s.copy(planner=d.planner.copy(templates=s.planner.templates,calendar=s.planner.calendar,monday=s.planner.monday,week=s.planner.week,percent=s.planner.percent,hidden=s.planner.hidden), showMilestones=d.showMilestones, widgetMilestone=d.widgetMilestone,
                showReports=d.showReports, showSeries=d.showSeries, showPhotos=d.showPhotos, showElapsed=d.showElapsed)
            WIDGET -> s.copy(alerts=s.alerts.copy(widgetTheme="",opacity=100,scale=100),widgetMilestone=false)
            ALARM -> s.copy(alerts=s.alerts.copy(times=emptyMap(),quietStart=-1,evening=-1),morningAlarmEnabled=d.morningAlarmEnabled, morningAlarmHour=d.morningAlarmHour,
                morningAlarmMinute=d.morningAlarmMinute, morningAlarmPlaySound=d.morningAlarmPlaySound)
            BAR -> s.copy(alerts=s.alerts.copy(parts=emptyList()),chipFormat=d.chipFormat, useManualOverride=d.useManualOverride,
                displayWindowPolicy=d.displayWindowPolicy, eventOnly=d.eventOnly)
            else -> s
        }
    }
}
