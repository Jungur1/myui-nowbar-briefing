package com.jungur1.todobriefing.model

import kotlin.math.roundToInt

data class Step(val label:String, val checked:Boolean=false)

data class TaskDetails(
    val weekdays:Set<Int> = emptySet(), val monthDay:Int = 0, val skip:String = "",
    val steps:List<Step> = emptyList(), val status:String = "",
    val elapsed:Long = 0, val started:Long = 0, val emoji:String = "",
    val completedDates: Set<String> = emptySet(),
    val skippedDates: Set<String> = emptySet(),
    val rule: com.jungur1.todobriefing.domain.Series? = null
) {
    fun duration(now:Long) = elapsed + if(started > 0) (now-started).coerceAtLeast(0) else 0L
    fun matches(day:String):Boolean {
        if (day == skip || day in skippedDates) return false
        rule?.let { return it.matches(java.time.LocalDate.parse(day)) }
        if (weekdays.isEmpty() && monthDay == 0) return true
        val d = java.time.LocalDate.parse(day)
        return (weekdays.isEmpty() || d.dayOfWeek.value in weekdays) &&
            (monthDay == 0 || monthDay == d.dayOfMonth)
    }
}

data class BriefingTodo(
    val id: String,
    val title: String,
    val isDone: Boolean = false,
    val isPriority: Boolean = false,
    val due: String? = null,
    val isDailyRoutine: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    /** 할 일을 하는 날(YYYY-MM-DD). 전용 투두 서버와 맞출 때 쓴다. 옛 데이터는 null. */
    val date: String? = null,
    val listName: String? = null,
    val listColor: Int? = null,
    val reminder: List<String> = emptyList(),
    val memo:String? = null,
    val hasServerDetails:Boolean = false,
    val details:TaskDetails = TaskDetails()
)

data class DailyCompletionRecord(
    val date: String,
    val totalCount: Int,
    val completedCount: Int
) {
    val completionPercent: Int
        get() = if (totalCount <= 0) 0 else ((completedCount.toDouble() / totalCount.toDouble()) * 100.0)
            .roundToInt()
            .coerceIn(0, 100)
}

data class WeeklyCompletionDay(
    val date: String,
    val dayOfWeekLabel: String,
    val totalCount: Int,
    val completedCount: Int,
    val completionPercent: Int,
    val isToday: Boolean
)

data class CalendarEvent(
    val id: Long,
    val title: String,
    val startMillis: Long,
    val endMillis: Long,
    val isAllDay: Boolean = false,
    val location: String? = null
)

enum class ChipFormat(val label: String, val example: String) {
    REMAINING_TODOS("남은 할 일", "할일 3"),
    COMPLETION_PERCENT("완료율", "67%"),
    NEXT_EVENT_TIME("다음 일정", "16:00"),
    MANUAL("수동 입력", "직접 작성")
}

enum class DisplayWindowPolicy(val label: String, val description: String) {
    ALWAYS("항상 표시", "24시간 Now Bar 알림 유지"),
    ACTIVE_HOURS("활동 시간만", "07:00~23:00 사이에만 표시")
}

enum class TimeOfDaySlot(val label: String, val greeting: String) {
    DAWN("새벽", "고요한 새벽이에요"),
    MORNING("오전", "좋은 아침이에요"),
    LUNCH("점심", "잠시 쉬어가는 점심이에요"),
    AFTERNOON("오후", "집중하기 좋은 오후예요"),
    EVENING("저녁", "하루를 정리하는 저녁이에요"),
    NIGHT("밤", "편안하게 마무리할 시간이에요")
}

enum class BriefingSyncSourceMode(val label: String, val description: String) {
    NONE("기기 내 전용", "외부 연동 없이 기기 캘린더와 할 일만 사용"),
    HTTPS_API("HTTPS API", "myui-status 등 개인 HTTPS 브리핑 피드 연동"),
    DOCUMENT_FILE("Drive · 파일", "Google Drive 또는 로컬 .json/.md 파일 연동")
}

enum class HomeSection(val label: String, val description: String) {
    TODOS("오늘 할 일", "할 일 체크리스트와 완료 진행"),
    WEATHER("오늘 날씨", "현재 기온과 최저·최고 기온"),
    TODAY_EVENTS("오늘 일정", "캘린더와 연동된 오늘 일정"),
    TOMORROW_EVENTS("내일 일정", "다음날 예정된 일정 미리보기"),
    WEEKLY("주간 기록", "최근 7일 완료 기록과 연속 일수");

    companion object {
        val defaultOrder: List<HomeSection> = listOf(
            TODOS,
            WEEKLY,
            WEATHER,
            TODAY_EVENTS,
            TOMORROW_EVENTS
        )

        fun normalizeOrder(raw: List<HomeSection>): List<HomeSection> {
            val distinct = raw.distinct().toMutableList()
            if (distinct.isNotEmpty() && WEEKLY !in distinct) distinct.add(1, WEEKLY)
            for (section in defaultOrder) {
                if (section !in distinct) {
                    distinct += section
                }
            }
            return distinct
        }
    }
}

enum class WeatherRegion(val label: String, val latitude: Double, val longitude: Double) {
    SEOUL("서울", 37.5665, 126.9780),
    SUWON("수원·경기", 37.2636, 127.0286),
    INCHEON("인천", 37.4563, 126.7052),
    BUSAN("부산", 35.1796, 129.0756),
    DAEGU("대구", 35.8714, 128.6014),
    DAEJEON("대전", 36.3504, 127.3845),
    GWANGJU("광주", 35.1595, 126.8526)
}

data class WeatherInfo(
    val locationName: String = "서울",
    val conditionText: String = "",
    val currentTempC: Int? = null,
    val minTempC: Int? = null,
    val maxTempC: Int? = null,
    val detail: String = "",
    val updatedAtMillis: Long = 0L,
    val sourceLabel: String = "",
    /** 오늘 최대 강수 확률(%) — 모르면 null */
    val precipitationProbability: Int? = null,
    /** 예보 기준 비·눈 여부(오늘 하루 예보 코드 등) — 모르면 null */
    val rainExpected: Boolean? = null
) {
    fun hasData(): Boolean = conditionText.isNotBlank() || currentTempC != null

    /**
     * 오늘 비(또는 눈) 예보가 있는지 판단한다.
     * - 예보 플래그가 true 이거나
     * - 최대 강수 확률이 [RAIN_PROBABILITY_THRESHOLD]% 이상이거나
     * - 날씨 문구에 비·소나기·눈·뇌우 등의 표현이 있으면 비 예보로 본다.
     */
    fun isRainExpected(): Boolean {
        if (rainExpected == true) return true
        val prob = precipitationProbability
        if (prob != null && prob >= RAIN_PROBABILITY_THRESHOLD) return true
        val text = conditionText.lowercase()
        return RAIN_KEYWORDS.any { text.contains(it) }
    }

    fun isSnowExpected(): Boolean {
        val text = conditionText.lowercase()
        return SNOW_KEYWORDS.any { text.contains(it) }
    }

    companion object {
        const val RAIN_PROBABILITY_THRESHOLD = 50
        private val RAIN_KEYWORDS = listOf(
            "비", "소나기", "이슬비", "뇌우", "천둥", "눈", "진눈깨비",
            "rain", "shower", "drizzle", "thunder", "snow", "sleet"
        )
        private val SNOW_KEYWORDS = listOf("눈", "진눈깨비", "snow", "sleet")
    }

    fun formatCompactSummary(): String {
        val parts = mutableListOf<String>()
        if (locationName.isNotBlank()) parts += locationName
        if (conditionText.isNotBlank()) parts += conditionText
        if (currentTempC != null) parts += "${currentTempC}°"
        if (minTempC != null && maxTempC != null) {
            parts += "(${minTempC}°/${maxTempC}°)"
        }
        return parts.joinToString(" ")
    }
}

data class TimeBriefingCopy(
    val headline: String,
    val subtext: String,
    val toneLabel: String,
    /** 비 예보 시 우산 안내 한 줄 (없으면 null) */
    val umbrellaLine: String? = null
)

enum class ThemeMode(val label: String) {
    SYSTEM("시스템"),
    LIGHT("라이트"),
    DARK("다크")
}

/** 브리핑 동기화 실패 종류. TRANSIENT만 자동 재시도하고, 나머지는 사용자가 고쳐야 하거나 다음 갱신을 기다린다. */
enum class BriefingSyncErrorKind {
    /** 오프라인·시간 초과·서버 5xx 등 잠시 뒤 다시 하면 풀릴 수 있는 오류 */
    TRANSIENT,
    /** 401/403, Cloudflare 로그인 리다이렉트 등 토큰을 고쳐야 하는 오류 */
    AUTH,
    /** URL·파일 미설정, 404, 파일 접근 권한 상실 등 연동 설정을 고쳐야 하는 오류 */
    CONFIG,
    /** 받은 브리핑의 형식이 깨진 오류 */
    FORMAT;

    val needsUserAction: Boolean get() = this == AUTH || this == CONFIG
}

/** 기기 캘린더 조회 결과. 빈 목록이 "일정 없음"인지 "못 읽음"인지 구분한다. */
enum class CalendarLoadStatus { OK, NO_PERMISSION, FAILED }

data class CalendarLoad(
    val events: List<CalendarEvent>,
    val status: CalendarLoadStatus
)

enum class BriefingAuthMode(val label: String) {
    NONE("인증 없음"),
    BEARER_TOKEN("Bearer 토큰"),
    CF_ACCESS_SERVICE_TOKEN("CF Access 토큰")
}

data class BriefingSettings(
    val eventOnly: Boolean = true,
    val isLiveEnabled: Boolean = true,
    val chipFormat: ChipFormat = ChipFormat.REMAINING_TODOS,
    val useManualOverride: Boolean = false,
    val manualChipText: String = "",
    val manualTitle: String = "",
    val manualBody: String = "",
    val hideDetailsOnLockscreen: Boolean = false,
    val displayWindowPolicy: DisplayWindowPolicy = DisplayWindowPolicy.ALWAYS,
    val reduceTransparency: Boolean = false,
    val githubRepo: String = DEFAULT_GITHUB_REPO,
    val dismissedDate: String = "",
    val activeDate: String = "",
    val dayClosedDate: String = "",
    val syncSourceMode: BriefingSyncSourceMode = BriefingSyncSourceMode.NONE,
    val syncFeedUrl: String = "",
    val syncAuthMode: BriefingAuthMode = BriefingAuthMode.NONE,
    val syncAutoRefresh: Boolean = true,
    val syncDocumentUri: String = "",
    val syncDocumentName: String = "",
    val lastBriefingSyncAt: Long = 0L,
    val lastBriefingSyncStatus: String = "",
    /** 마지막 동기화 시도 시각(성공·실패 모두). [lastBriefingSyncAt]은 마지막 성공 시각. */
    val lastBriefingSyncAttemptAt: Long = 0L,
    /** 마지막 시도가 실패했으면 그 종류, 성공했으면 null */
    val lastBriefingSyncErrorKind: BriefingSyncErrorKind? = null,
    val showWeather: Boolean = true,
    val showTodayEvents: Boolean = true,
    val showTomorrowEvents: Boolean = true,
    val compactTodoLayout: Boolean = false,
    val categoryOrder: List<String> = emptyList(),
    val homeSectionOrder: List<HomeSection> = HomeSection.defaultOrder,
    val weatherRegion: WeatherRegion = WeatherRegion.SEOUL,
    val morningAlarmEnabled: Boolean = false,
    val morningAlarmHour: Int = 7,
    val morningAlarmMinute: Int = 30,
    val morningAlarmPlaySound: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val bottomTabs: Boolean = true,
    val weatherScene: Boolean = true,
    val showMilestones: Boolean = true,
    val widgetMilestone: Boolean = false,
    val showReports: Boolean = true,
    val showSeries: Boolean = true,
    val showPhotos: Boolean = true,
    val showElapsed: Boolean = false,
    val allowSwipe: Boolean = true,
    val swipeTomorrow: Boolean = false,
    val swipeCommit: Boolean = true,
    val interval:Int=15, val offline:Boolean=false,
    val alerts: AlertPrefs = AlertPrefs(),
    val planner: PlannerPrefs = PlannerPrefs(),
    val controls: Controls = Controls(),
    val personal: PersonalStyle = PersonalStyle(),
    val visualTheme: VisualTheme = VisualTheme.HORIZON,
    /** 전용 투두 서버(뮤이·요이가 MCP로 같이 쓰는 할 일 저장소) 동기화 */
    val todoServerEnabled: Boolean = false,
    val todoServerUrl: String = "",
    val lastTodoServerSyncAt: Long = 0L,
    val lastTodoServerSyncStatus: String = "",
    /** 마지막 시도가 실패했는지(성공하면 false) */
    val lastTodoServerSyncFailed: Boolean = false
) {
    companion object {
        const val DEFAULT_GITHUB_REPO = "Jungur1/myui-nowbar-briefing"
    }
}

data class SyncedBriefingTodo(
    val id: String? = null,
    val title: String,
    val isPriority: Boolean = false,
    val isDone: Boolean = false,
    val due: String? = null,
    val isDailyRoutine: Boolean = false
)

data class ParsedBriefing(
    val date: String,
    val generatedAt: String,
    val sourceLabel: String,
    val summaryLines: List<String>,
    val todos: List<SyncedBriefingTodo>,
    val events: List<CalendarEvent>,
    val title: String = "",
    val chipText: String = "",
    val tomorrowEvents: List<CalendarEvent> = emptyList(),
    val weather: WeatherInfo? = null
)

data class SyncedBriefingSnapshot(
    val date: String = "",
    val sourceLabel: String = "",
    val summaryLines: List<String> = emptyList(),
    val events: List<CalendarEvent> = emptyList(),
    val title: String = "",
    val chipText: String = "",
    val tomorrowEvents: List<CalendarEvent> = emptyList(),
    val weather: WeatherInfo? = null
)

data class BriefingPayload(
    val chipText: String,
    val title: String,
    val body: String,
    val publicSummaryTitle: String,
    val publicSummaryBody: String,
    val progress: Int,
    val milestonePoints: List<Int>,
    val timeOfDaySlot: TimeOfDaySlot,
    val hideDetailsOnLockscreen: Boolean,
    val nextTodoTitle: String?,
    val nextTodoId: String? = null
)
