package com.jungur1.todobriefing.domain

import com.jungur1.todobriefing.model.BriefingPayload
import com.jungur1.todobriefing.model.BriefingSettings
import com.jungur1.todobriefing.model.BriefingSyncErrorKind
import com.jungur1.todobriefing.model.BriefingSyncSourceMode
import com.jungur1.todobriefing.model.BriefingTodo
import com.jungur1.todobriefing.model.CalendarEvent
import com.jungur1.todobriefing.model.CalendarLoadStatus
import com.jungur1.todobriefing.model.ChipFormat
import com.jungur1.todobriefing.model.DailyCompletionRecord
import com.jungur1.todobriefing.model.DisplayWindowPolicy
import com.jungur1.todobriefing.model.SyncedBriefingTodo
import com.jungur1.todobriefing.model.TimeBriefingCopy
import com.jungur1.todobriefing.model.TimeOfDaySlot
import com.jungur1.todobriefing.model.WeatherInfo
import com.jungur1.todobriefing.model.WeeklyCompletionDay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

object BriefingEngine {

    const val MAX_CHIP_LENGTH = 7
    const val DUE_SOON_WINDOW_MINUTES = 60
    const val MAX_HISTORY_DAYS = 7

    private val TIME_HM_REGEX = Regex("(?<!\\d)(\\d{1,2}):(\\d{2})(?!\\d)")
    private val DATE_YMD_REGEX = Regex("(\\d{4})-(\\d{2})-(\\d{2})")
    private val KOREAN_MERIDIEM_TIME_REGEX = Regex("(오전|오후)\\s*(\\d{1,2})(?::(\\d{2})|시(?:\\s*(\\d{1,2})분)?)")

    /**
     * 진행률은 시간 기준이 아닌 할 일 완료율(%)로 자동 계산한다.
     */
    fun todosForDay(items: List<BriefingTodo>, day: String) = items.filter {
        val date = it.date ?: java.time.Instant.ofEpochMilli(it.createdAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()
        if (date == "backlog") false else if (it.isDailyRoutine)
            date <= day && it.details.matches(day) else date == day
    }

    fun calculateTodoCompletionPercent(todos: List<BriefingTodo>): Int {
        if (todos.isEmpty()) return 0
        val completed = todos.count { it.isDone }
        return ((completed.toDouble() / todos.size.toDouble()) * 100.0)
            .roundToInt()
            .coerceIn(0, 100)
    }

    /**
     * 할 일 개수에 맞춘 ProgressStyle 마일스톤 포인트(1..100 사이, 최대 5개).
     */
    fun buildMilestonePoints(todos: List<BriefingTodo>): List<Int> {
        val count = todos.size
        if (count <= 0) return emptyList()
        val steps = count.coerceAtMost(5)
        return (1..steps).map { idx ->
            ((idx * 100.0) / steps).roundToInt().coerceIn(1, 100)
        }.distinct()
    }

    fun resolveTimeOfDaySlot(hourOfDay: Int): TimeOfDaySlot {
        return when (hourOfDay) {
            in 0..4 -> TimeOfDaySlot.DAWN
            in 5..10 -> TimeOfDaySlot.MORNING
            in 11..13 -> TimeOfDaySlot.LUNCH
            in 14..16 -> TimeOfDaySlot.AFTERNOON
            in 17..20 -> TimeOfDaySlot.EVENING
            else -> TimeOfDaySlot.NIGHT
        }
    }

    /**
     * 시간대별 브리핑 문구를 만든다.
     * - 제목(headline)은 시간대 인사만 쓰고, 마감·처리량을 재촉하는 문구는 넣지 않는다.
     * - 보조 문구(subtext)는 할 일·일정 현황을 담담하게 알려 준다.
     * - 비 예보가 있으면 [TimeBriefingCopy.umbrellaLine]에 우산 안내를 넣는다.
     */
    /** 날짜 기준으로 문구를 골라 한 주 동안 같은 멘트가 겹치지 않게 한다. */
    fun pickDailyPhrase(phrases: List<String>, nowMillis: Long = System.currentTimeMillis()): String {
        if (phrases.isEmpty()) return ""
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val seed = cal.get(Calendar.DAY_OF_YEAR) + cal.get(Calendar.YEAR) * 366
        return phrases[seed % phrases.size]
    }

    fun buildTimeBasedBriefingMessage(
        slot: TimeOfDaySlot,
        todos: List<BriefingTodo>,
        events: List<CalendarEvent> = emptyList(),
        tomorrowEvents: List<CalendarEvent> = emptyList(),
        weather: WeatherInfo? = null
    ): TimeBriefingCopy {
        val total = todos.size
        val completed = todos.count { it.isDone }
        val remaining = total - completed
        val lookAhead = slot == TimeOfDaySlot.EVENING || slot == TimeOfDaySlot.NIGHT

        val parts = mutableListOf<String>()
        when {
            total == 0 -> parts += "등록된 할 일 없음"
            remaining == 0 -> parts += "할 일 ${total}개 모두 완료"
            else -> parts += "할 일 $completed/$total 완료 · 남은 ${remaining}개"
        }
        if (lookAhead) {
            if (tomorrowEvents.isNotEmpty()) parts += "내일 일정 ${tomorrowEvents.size}건"
        } else if (events.isNotEmpty()) {
            parts += "오늘 일정 ${events.size}건"
        }

        // 나우 브리핑식 큰 제목: 날씨 상태 + 시간대, 보조 문장은 핵심 행동 한 줄.
        val slotWord = when (slot) {
            TimeOfDaySlot.DAWN -> "새벽"
            TimeOfDaySlot.MORNING -> "아침"
            TimeOfDaySlot.LUNCH -> "점심"
            TimeOfDaySlot.AFTERNOON -> "낮"
            TimeOfDaySlot.EVENING -> "저녁"
            TimeOfDaySlot.NIGHT -> "밤"
        }
        val headline = when {
            weather?.isSnowExpected() == true -> "눈 오는 $slotWord"
            weather?.isRainExpected() == true -> "비 오는 $slotWord"
            weather != null && weather.conditionText.contains("맑") -> "맑은 $slotWord"
            weather != null && weather.conditionText.contains("흐림") -> "흐린 $slotWord"
            else -> slot.greeting
        }
        val subline = when {
            // 우산 안내는 헤드라인 아래 이 한 줄에만 둔다(별도 카드·날씨 문구에서 중복 제거).
            weather?.isRainExpected() == true || weather?.isSnowExpected() == true -> buildUmbrellaReminder(weather) ?: pickDailyPhrase(
                listOf(
                    "잊지 말고 우산을 챙기세요.",
                    "나갈 때 우산 하나면 마음이 편해요.",
                    "젖지 않게 우산부터 챙겨요.",
                    "오늘은 우산이 필수예요.",
                    "비 맞지 않게 미리 준비해요.",
                    "우산 챙기는 거, 지금이 딱 좋아요.",
                    "하늘이 심술궂으니 우산을 들어요."
                )
            )
            remaining > 0 -> pickDailyPhrase(
                listOf(
                    "오늘 할 일이 ${remaining}개 남았습니다.",
                    "남은 할 일 ${remaining}개, 하나씩 가볼까요.",
                    "오늘 몫은 ${remaining}개예요.",
                    "${remaining}개만 하면 오늘은 끝이에요.",
                    "차근차근 ${remaining}개를 비워봐요.",
                    "오늘의 체크리스트, ${remaining}개 남았어요.",
                    "남은 ${remaining}개가 오늘을 기다려요."
                )
            )
            total > 0 -> pickDailyPhrase(
                listOf(
                    "오늘 할 일을 모두 마쳤습니다.",
                    "전부 끝냈어요. 수고했어요.",
                    "오늘 몫은 완벽하게 비웠어요.",
                    "체크리스트가 깨끗해요.",
                    "다 했으니 이제 쉬어도 돼요.",
                    "오늘도 해냈네요.",
                    "남은 건 휴식뿐이에요."
                )
            )
            else -> parts.joinToString(" · ")
        }
        return TimeBriefingCopy(
            headline = headline,
            subtext = subline + "\n" + parts.joinToString(" · "),
            toneLabel = "${slot.label} 브리핑",
            umbrellaLine = buildUmbrellaReminder(weather)
        )
    }

    /**
     * 오늘 비(또는 눈) 예보가 있으면 우산을 챙기라는 한 줄 안내를 만든다. 없으면 null.
     */
    fun buildUmbrellaReminder(weather: WeatherInfo?): String? {
        if (weather == null || !weather.isRainExpected()) return null
        val kind = if (weather.isSnowExpected()) "눈" else "비"
        val prob = weather.precipitationProbability
        val probText = if (prob != null && prob > 0) " (강수 확률 ${prob}%)" else ""
        return "오늘 $kind 예보가 있어요. 나갈 때 우산 챙기세요$probText"
    }

    /**
     * 설정된 아침 브리핑 알람 시각(hour:minute)의 다음 실행 시각(millis)을 계산한다.
     */
    fun computeNextMorningAlarmMillis(
        hour: Int,
        minute: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, safeHour)
            set(Calendar.MINUTE, safeMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= nowMillis + 1_000L) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    fun formatAlarmTimeKorean(hour: Int, minute: Int): String {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        val period = if (safeHour < 12) "오전" else "오후"
        val displayHour = when {
            safeHour == 0 -> 12
            safeHour > 12 -> safeHour - 12
            else -> safeHour
        }
        return String.format(Locale.KOREA, "%s %02d:%02d", period, displayHour, safeMinute)
    }

    fun isWithinDisplayWindow(hourOfDay: Int, policy: DisplayWindowPolicy): Boolean {
        return when (policy) {
            DisplayWindowPolicy.ALWAYS -> true
            DisplayWindowPolicy.ACTIVE_HOURS -> hourOfDay in 7..22
        }
    }

    // Merge touching windows so the system timeout never splits consecutive events.
    fun liveWindows(events: List<CalendarEvent>): List<LongRange> {
        val windows = mutableListOf<LongRange>()
        for (event in events.filterNot { it.isAllDay }.sortedBy { it.startMillis }) {
            val start = event.startMillis - 15 * 60_000L
            val end = maxOf(event.startMillis, event.endMillis) + 5 * 60_000L
            val last = windows.lastOrNull()
            if (last != null && start <= last.last + 1) {
                windows[windows.lastIndex] = last.first..maxOf(last.last, end - 1)
            } else {
                windows.add(start until end)
            }
        }
        return windows
    }

    fun findNextUpcomingEvent(events: List<CalendarEvent>, nowMillis: Long): CalendarEvent? {
        return events
            .filter { !it.isAllDay && it.endMillis > nowMillis }
            .minByOrNull { it.startMillis }
            ?: events.firstOrNull { it.isAllDay }
    }

    /**
     * 오늘 일정 표시 순서: 남은 일정(진행 중 포함)을 빠른 순서대로 먼저, 종일 일정은 그 뒤,
     * 이미 끝난 일정은 맨 아래에 그날 가장 이른 것부터 둔다.
     */
    fun orderEventsForDisplay(events: List<CalendarEvent>, nowMillis: Long): List<CalendarEvent> {
        return events.sortedWith(
            compareBy<CalendarEvent> { !it.isAllDay && it.endMillis <= nowMillis }
                .thenBy { it.isAllDay }
                .thenBy { it.startMillis }
        )
    }

    /**
     * 기기 캘린더 일정과 뮤이 브리핑 동기화 일정을 중복 없이 병합한다.
     */
    fun mergeEvents(
        calendarEvents: List<CalendarEvent>,
        syncedEvents: List<CalendarEvent>
    ): List<CalendarEvent> {
        if (syncedEvents.isEmpty()) return calendarEvents
        if (calendarEvents.isEmpty()) return syncedEvents
        val seen = HashSet<String>()
        val merged = mutableListOf<CalendarEvent>()
        for (event in calendarEvents + syncedEvents) {
            val timeBucket = if (event.isAllDay) 0L else event.startMillis / 60_000L
            val key = "${event.title.trim().lowercase()}_${event.isAllDay}_$timeBucket"
            if (seen.add(key)) {
                merged += event
            }
        }
        return merged.sortedWith(compareBy<CalendarEvent> { it.isAllDay }.thenBy { it.startMillis })
    }

    /** 삭제 툼스톤 키: id 기준 키와 제목 기준 키(피드에 id가 없는 항목 대비)를 함께 쓴다. */
    fun todoTombstoneKeys(id: String?, title: String): List<String> {
        val keys = mutableListOf<String>()
        if (!id.isNullOrBlank()) keys += "id:$id"
        val normalized = normalizeTodoTitle(title)
        if (normalized.isNotEmpty()) keys += "title:$normalized"
        return keys
    }

    fun isTombstoned(id: String?, title: String, tombstones: Set<String>): Boolean {
        if (tombstones.isEmpty()) return false
        return todoTombstoneKeys(id, title).any { it in tombstones }
    }

    private fun normalizeTodoTitle(title: String): String =
        title.trim().lowercase().replace(Regex("\\s+"), " ")

    /** 알림 버튼 문구용: 제목이 길면 잘라서 "○○ 완료"가 한 줄에 들어가게 한다. */
    fun buildCompleteActionLabel(title: String, maxTitleLen: Int = 12): String {
        val clean = title.trim().replace(Regex("\\s+"), " ")
        val short = if (clean.length > maxTitleLen) clean.take(maxTitleLen).trimEnd() + "…" else clean
        return "$short 완료"
    }

    /**
     * 뮤이 브리핑에서 받은 할 일을 기존 할 일 목록과 병합한다.
     * 사용자가 이미 완료 체크한 항목(isDone = true)은 덮어쓰지 않고 보존한다.
     */
    fun mergeTodos(
        existing: List<BriefingTodo>,
        incoming: List<SyncedBriefingTodo>,
        nowMillis: Long = System.currentTimeMillis(),
        tombstones: Set<String> = emptySet()
    ): List<BriefingTodo> {
        if (incoming.isEmpty()) return existing
        val result = existing.toMutableList()
        var offset = 0L
        for (item in incoming) {
            val cleanTitle = item.title.trim()
            if (cleanTitle.isEmpty()) continue
            // 사용자가 앱에서 지운 할 일(툼스톤)은 다음 동기화 때 되살리지 않는다.
            if (isTombstoned(item.id, cleanTitle, tombstones)) continue
            val matchIndex = result.indexOfFirst { cur ->
                (!item.id.isNullOrBlank() && cur.id == item.id) ||
                    (cur.date == null || cur.date == formatTodayDateKey(nowMillis) || cur.isDailyRoutine) &&
                    cur.title.trim().equals(cleanTitle, ignoreCase = true)
            }
            if (matchIndex >= 0) {
                val cur = result[matchIndex]
                result[matchIndex] = cur.copy(
                    isDone = cur.isDone || item.isDone,
                    isPriority = cur.isPriority || item.isPriority,
                    due = item.due ?: cur.due,
                    isDailyRoutine = cur.isDailyRoutine || item.isDailyRoutine
                )
            } else {
                result += BriefingTodo(
                    id = item.id?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString(),
                    title = cleanTitle,
                    isDone = item.isDone,
                    isPriority = item.isPriority,
                    due = item.due,
                    isDailyRoutine = item.isDailyRoutine,
                    createdAt = nowMillis + offset,
                    date = formatTodayDateKey(nowMillis)
                )
                offset++
            }
        }
        return result
    }

    /**
     * 메인 데일리 브리핑 카드용 '핵심 3줄'을 생성한다.
     * - 뮤이 브리핑 핵심 3줄이 연동되어 있으면 우선 반영하고, 3줄 미만이면 일정·핵심 할 일로 보완한다.
     * - 연동 데이터가 없으면 다음 일정 + 미완료 핵심(별표) 할 일 우선으로 자동 구성한다.
     */
    fun buildKeyThreeLines(
        todos: List<BriefingTodo>,
        events: List<CalendarEvent>,
        nowMillis: Long,
        syncedSummaryLines: List<String> = emptyList()
    ): List<String> {
        val lines = mutableListOf<String>()

        for (raw in syncedSummaryLines) {
            if (lines.size >= 3) break
            val clean = raw.trim()
            if (clean.isNotEmpty() && lines.none { it.equals(clean, ignoreCase = true) }) {
                lines += clean
            }
        }
        if (lines.size >= 3) return lines.take(3)

        val nextEvent = findNextUpcomingEvent(events, nowMillis)
        if (nextEvent != null) {
            val prefix = if (nextEvent.isAllDay) {
                "종일"
            } else if (nextEvent.startMillis <= nowMillis) {
                "진행 중"
            } else {
                formatTimeHm(nextEvent.startMillis)
            }
            lines += "다음 일정 · $prefix ${nextEvent.title}"
        } else if (events.isNotEmpty()) {
            lines += "오늘 예정된 일정 ${events.size}건이 모두 지났어요"
        }

        val incomplete = todos.filter { !it.isDone }
            .sortedWith(compareByDescending<BriefingTodo> { it.isPriority }.thenBy { it.createdAt })

        if (todos.isEmpty()) {
            lines += "오늘 할 일을 추가하면 완료율이 Now Bar에 반영돼요"
        } else if (incomplete.isEmpty()) {
            lines += "오늘 할 일 ${todos.size}건을 모두 완료했어요"
        } else {
            val completedCount = todos.size - incomplete.size
            val percent = calculateTodoCompletionPercent(todos)
            if (lines.isEmpty()) {
                lines += "할 일 $completedCount/${todos.size} 완료 ($percent%)"
            }
            for (todo in incomplete) {
                if (lines.size >= 3) break
                val tag = if (todo.isPriority) "핵심" else "할 일"
                val candidate = "$tag · ${todo.title}"
                if (lines.none { it.equals(candidate, ignoreCase = true) }) {
                    lines += candidate
                }
            }
        }

        if (lines.size < 3 && todos.isNotEmpty()) {
            val completedCount = todos.count { it.isDone }
            val remaining = todos.size - completedCount
            val summary = if (remaining == 0) {
                "진행률 100% · 멋진 하루를 보냈어요"
            } else {
                "남은 할 일 ${remaining}개 · 체크하면 진행률이 올라가요"
            }
            if (lines.none { it == summary }) {
                lines += summary
            }
        }

        return lines.take(3)
    }

    /**
     * 히어로 카드의 "지금 할 일" 줄(최대 3줄, 접으면 첫 줄만).
     * 우선순위: 마감 지남/임박 > 진행 중 일정 > 뮤이 핵심 줄 > 별표 할 일 > 나머지 할 일.
     * 남은 개수·진행률·다음 일정은 히어로 상태 줄과 헤더가 이미 말하므로 넣지 않는다.
     * 같은 제목은 앞선(더 구체적인) 줄 하나만 남긴다.
     */
    fun buildFocusLines(
        todos: List<BriefingTodo>,
        events: List<CalendarEvent>,
        nowMillis: Long,
        syncedSummaryLines: List<String> = emptyList(),
        headerHint: String = ""
    ): List<String> {
        val incomplete = todos.filter { !it.isDone }
            .sortedWith(compareByDescending<BriefingTodo> { it.isPriority }.thenBy { it.createdAt })
        val candidates = buildList {
            findImminentDueTodo(todos, nowMillis)?.let { (task, at) ->
                add((if (at < nowMillis) "마감 지남" else "마감 임박") + " · " + task.title)
            }
            events.firstOrNull { !it.isAllDay && it.startMillis <= nowMillis && nowMillis < it.endMillis }
                ?.let { add("진행 중 · " + it.title) }
            addAll(syncedSummaryLines)
            incomplete.forEach { add(it.title) }
        }
        val prefixes = listOf("마감 지남 · ", "마감 임박 · ", "진행 중 · ")
        fun core(line: String) = prefixes.firstOrNull { line.startsWith(it) }
            ?.let { line.removePrefix(it) } ?: line
        val hint = headerHint.trim()
        val seen = mutableSetOf<String>()
        val lines = mutableListOf<String>()
        for (raw in candidates) {
            if (lines.size >= 3) break
            val clean = raw.trim()
            if (clean.isEmpty() || clean == hint) continue
            if (seen.add(core(clean).lowercase())) lines += clean
        }
        return lines
    }

    /**
     * 시간형 마감 문자열("18:00", "오후 6시 30분", "2026-12-16 14:30" 등)을 epoch millis로 변환한다.
     * 시각 정보가 없으면 null을 반환한다.
     */
    fun parseDueTimeMillis(due: String?, nowMillis: Long): Long? {
        val raw = due?.trim().orEmpty()
        if (raw.isEmpty()) return null

        var hour: Int? = null
        var minute: Int? = null

        val krMatch = KOREAN_MERIDIEM_TIME_REGEX.find(raw)
        if (krMatch != null) {
            val period = krMatch.groupValues[1]
            val h = krMatch.groupValues[2].toIntOrNull()
            val m = krMatch.groupValues[3].toIntOrNull()
                ?: krMatch.groupValues[4].toIntOrNull()
                ?: 0
            if (h != null && h in 1..12 && m in 0..59) {
                hour = when {
                    period == "오전" && h == 12 -> 0
                    period == "오후" && h != 12 -> h + 12
                    else -> h
                }
                minute = m
            }
        } else {
            val hmMatch = TIME_HM_REGEX.find(raw)
            if (hmMatch != null) {
                val h = hmMatch.groupValues[1].toIntOrNull()
                val m = hmMatch.groupValues[2].toIntOrNull()
                if (h != null && m != null && h in 0..23 && m in 0..59) {
                    hour = h
                    minute = m
                }
            }
        }

        if (hour == null || minute == null) return null

        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            val dateMatch = DATE_YMD_REGEX.find(raw)
            if (dateMatch != null) {
                val y = dateMatch.groupValues[1].toIntOrNull()
                val mo = dateMatch.groupValues[2].toIntOrNull()
                val d = dateMatch.groupValues[3].toIntOrNull()
                if (y != null && mo != null && d != null) {
                    set(Calendar.YEAR, y)
                    set(Calendar.MONTH, mo - 1)
                    set(Calendar.DAY_OF_MONTH, d)
                }
            }
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    /**
     * 마감 시각이 임박(기본 60분 이내)했거나 오늘 마감 시각이 지난 미완료 할 일 중 가장 급한 1건을 반환한다.
     */
    fun findImminentDueTodo(
        todos: List<BriefingTodo>,
        nowMillis: Long,
        windowMinutes: Int = DUE_SOON_WINDOW_MINUTES
    ): Pair<BriefingTodo, Long>? {
        val windowMs = windowMinutes * 60_000L
        val maxOverdueMs = 12 * 60 * 60_000L
        return todos
            .asSequence()
            .filter { !it.isDone && !it.due.isNullOrBlank() }
            .mapNotNull { todo ->
                val dueMs = parseDueTimeMillis(todo.due, nowMillis) ?: return@mapNotNull null
                val diff = dueMs - nowMillis
                if (diff <= windowMs && diff >= -maxOverdueMs) todo to dueMs else null
            }
            .minByOrNull { it.second }
    }

    /**
     * 임박한 마감 할 일에 대한 칩 문구(7자 이내)를 생성한다.
     */
    fun buildImminentDueChipText(dueMillis: Long, nowMillis: Long): String {
        val diffMs = dueMillis - nowMillis
        if (diffMs < 0L) return "마감 지남"
        val remainingMin = ((diffMs + 59_999L) / 60_000L).toInt()
        return if (remainingMin <= 1) "곧 마감" else "마감 ${remainingMin}분"
    }

    /**
     * 상태바 칩 짧은 텍스트를 자동 생성하고 7자 이내로 안전하게 축약한다.
     * 시간형 마감이 임박(60분 이내)하거나 지난 미완료 할 일이 있으면 칩 문구에 우선 반영한다.
     */
    fun buildChipText(
        todos: List<BriefingTodo>,
        events: List<CalendarEvent>,
        settings: BriefingSettings,
        nowMillis: Long,
        syncedChipText: String = ""
    ): String {
        val raw = if (settings.useManualOverride && settings.manualChipText.isNotBlank()) {
            settings.manualChipText.trim()
        } else {
            val imminent = if (settings.chipFormat != ChipFormat.MANUAL && nowMillis > 0L) {
                findImminentDueTodo(todos, nowMillis)
            } else {
                null
            }
            if (imminent != null) {
                buildImminentDueChipText(imminent.second, nowMillis)
            } else {
                when (settings.chipFormat) {
                    ChipFormat.REMAINING_TODOS -> {
                        val remaining = todos.count { !it.isDone }
                        when {
                            todos.isEmpty() -> syncedChipText.trim().ifEmpty { "브리핑" }
                            remaining == 0 -> "오늘 완료"
                            else -> "할일 $remaining"
                        }
                    }
                    ChipFormat.COMPLETION_PERCENT -> {
                        val pct = calculateTodoCompletionPercent(todos)
                        if (todos.isNotEmpty() && pct == 100) "완료!" else "$pct%"
                    }
                    ChipFormat.NEXT_EVENT_TIME -> {
                        val next = findNextUpcomingEvent(events, nowMillis)
                        when {
                            next == null -> {
                                val remaining = todos.count { !it.isDone }
                                if (remaining == 0 && todos.isNotEmpty()) "오늘 완료" else "할일 $remaining"
                            }
                            next.isAllDay -> "종일 일정"
                            else -> formatTimeHm(next.startMillis)
                        }
                    }
                    ChipFormat.MANUAL -> {
                        settings.manualChipText.trim().ifEmpty {
                            val remaining = todos.count { !it.isDone }
                            if (remaining == 0 && todos.isNotEmpty()) "오늘 완료" else "할일 $remaining"
                        }
                    }
                }
            }
        }
        return truncateChip(raw)
    }

    fun truncateChip(text: String, maxLen: Int = MAX_CHIP_LENGTH): String {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return "브리핑"
        if (trimmed.length <= maxLen) return trimmed
        return trimmed.take(maxLen - 1) + "…"
    }

    fun buildNotificationPayload(
        todos: List<BriefingTodo>,
        events: List<CalendarEvent>,
        settings: BriefingSettings,
        nowMillis: Long,
        hourOfDay: Int,
        syncedSummaryLines: List<String> = emptyList(),
        syncedTitle: String = "",
        syncedChipText: String = ""
    ): BriefingPayload {
        val slot = resolveTimeOfDaySlot(hourOfDay)
        val progress = calculateTodoCompletionPercent(todos)
        val remainingCount = todos.count { !it.isDone }
        val completedCount = todos.size - remainingCount
        val chip = buildChipText(todos, events, settings, nowMillis, syncedChipText)
        val nextEvent = findNextUpcomingEvent(events, nowMillis)
        val imminentDue = if (nowMillis > 0L) findImminentDueTodo(todos, nowMillis) else null
        val nextTodo = imminentDue?.first ?: todos
            .filter { !it.isDone }
            .sortedWith(compareByDescending<BriefingTodo> { it.isPriority }.thenBy { it.createdAt })
            .firstOrNull()

        val baseTitle = syncedTitle.trim().ifEmpty { "오늘 브리핑" }
        val autoTitle = when {
            todos.isEmpty() -> "$baseTitle"
            remainingCount == 0 -> "오늘 할 일 완료 · 100%"
            else -> "$completedCount/${todos.size} 완료"
        }

        // ProgressStyle 알림은 본문이 1줄로 보일 수 있으므로 핵심 1줄 요약으로 압축한다.
        val autoBody = when {
            imminentDue != null -> {
                val dueLabel = imminentDue.first.due?.trim().orEmpty()
                val statusTag = if (imminentDue.second < nowMillis) "마감 지남" else "마감 임박"
                "$statusTag $dueLabel · ${imminentDue.first.title}"
            }
            nextEvent != null && nextTodo != null -> {
                val timeTag = if (nextEvent.isAllDay) "종일" else formatTimeHm(nextEvent.startMillis)
                "다음 $timeTag ${nextEvent.title}\n할 일: ${nextTodo.title}"
            }
            nextTodo != null -> "다음 할 일: ${nextTodo.title}"
            nextEvent != null -> {
                val timeTag = if (nextEvent.isAllDay) "종일" else formatTimeHm(nextEvent.startMillis)
                "다음 일정: $timeTag ${nextEvent.title}"
            }
            todos.isNotEmpty() -> "모든 할 일을 마쳤어요. 오늘도 수고하셨습니다!"
            syncedSummaryLines.isNotEmpty() -> syncedSummaryLines.first()
            else -> "앱에서 오늘 할 일을 추가해 보세요."
        }

        val finalTitle = if (settings.useManualOverride && settings.manualTitle.isNotBlank()) {
            settings.manualTitle.trim()
        } else {
            autoTitle
        }
        val finalBody = if (settings.useManualOverride && settings.manualBody.isNotBlank()) {
            settings.manualBody.trim()
        } else {
            autoBody
        }

        val orderedBody = settings.alerts.parts.mapNotNull {
            when(it) {
                "남은 개수" -> "남은 할 일 ${remainingCount}개"
                "진행률" -> "$progress%"
                "다음 할 일" -> nextTodo?.title
                "다음 일정" -> nextEvent?.title
                else -> null
            }
        }.joinToString(" · ")
        val publicTitle = if(settings.alerts.privacy==3) "투두브리핑" else "오늘 브리핑"
        val publicBody = buildString {
            append(if (remainingCount == 0 && todos.isNotEmpty()) "오늘 할 일 완료" else "남은 할 일 ${remainingCount}개")
            append(" · 진행률 ")
            append(progress)
            append("%")
            if (nextEvent != null && !nextEvent.isAllDay) {
                append(" · 다음 ")
                append(formatTimeHm(nextEvent.startMillis))
            }
        }

        return BriefingPayload(
            chipText = chip,
            title = finalTitle,
            body = if (settings.useManualOverride || orderedBody.isBlank()) finalBody else orderedBody,
            publicSummaryTitle = publicTitle,
            publicSummaryBody = when(settings.alerts.privacy) {
                3 -> "투두브리핑"
                2 -> "남은 할 일 ${remainingCount}개"
                else -> publicBody
            },
            progress = progress,
            milestonePoints = buildMilestonePoints(todos),
            timeOfDaySlot = slot,
            hideDetailsOnLockscreen = settings.hideDetailsOnLockscreen,
            nextTodoTitle = nextTodo?.title,
            nextTodoId = nextTodo?.id
        )
    }

    /**
     * 날짜가 바뀌면:
     * - 매일 루틴(isDailyRoutine = true)은 완료 여부와 상관없이 유지하고 미완료(isDone = false)로 초기화한다.
     * - 일반 할 일은 완료된 어제 항목을 정리하고 미완료 항목만 오늘로 이월한다.
     */
    fun rolloverIfNeeded(
        activeDate: String,
        todayDate: String,
        todos: List<BriefingTodo>
    ): Pair<String, List<BriefingTodo>> {
        if (activeDate.isBlank() || activeDate == todayDate) {
            return todayDate to todos
        }
        val carriedOver = todos.mapNotNull { todo ->
            when {
                (todo.date ?: "") >= todayDate -> todo
                todo.isDailyRoutine -> with(todo.details) {
                    // 오늘의 체크를 초기화하기 전에 달력에서 쓸 지난 회차를 보존한다.
                    val completed = todo.isDone && todosForDay(listOf(todo), activeDate).isNotEmpty()
                    todo.copy(isDone = false, details = copy(
                        steps = steps.map { it.copy(checked = false) },
                        status = "",
                        completedDates = if (completed) completedDates + activeDate else completedDates,
                        skippedDates = if (skip.isNotBlank() && skip < todayDate) skippedDates + skip else skippedDates,
                        skip = skip.takeIf { it >= todayDate }.orEmpty()
                    ))
                }
                !todo.isDone -> todo
                else -> null
            }
        }
        return todayDate to carriedOver
    }

    /**
     * 하루 마감 카드 노출 여부 (22:00~02:59, 오늘 할 일이 있고 아직 마감하지 않았을 때).
     */
    fun shouldShowDayCloseCard(
        hourOfDay: Int,
        todayDate: String,
        dayClosedDate: String,
        todos: List<BriefingTodo>
    ): Boolean {
        if (todos.isEmpty()) return false
        if (dayClosedDate == todayDate) return false
        return hourOfDay >= 22 || hourOfDay < 3
    }

    /**
     * 일별 완료 기록을 갱신하고 최신 [maxDays](기본 7)일치만 유지한다.
     */
    fun upsertCompletionRecord(
        history: List<DailyCompletionRecord>,
        date: String,
        totalCount: Int,
        completedCount: Int,
        maxDays: Int = MAX_HISTORY_DAYS
    ): List<DailyCompletionRecord> {
        if (date.isBlank()) return history.takeLast(maxDays)
        val filtered = history.filterNot { it.date == date }.toMutableList()
        if (totalCount > 0 || completedCount > 0) {
            filtered += DailyCompletionRecord(
                date = date,
                totalCount = totalCount.coerceAtLeast(0),
                completedCount = completedCount.coerceIn(0, totalCount.coerceAtLeast(0))
            )
        }
        return filtered
            .sortedBy { it.date }
            .takeLast(maxDays)
    }

    /**
     * 완료 기록(7일 보관)과 오늘 실시간 할 일을 합산해 연속 달성 일수(1개 이상 완료한 연속 날짜 수)를 계산한다.
     */
    fun calculateStreakDays(
        history: List<DailyCompletionRecord>,
        todayDate: String,
        todayTodos: List<BriefingTodo>
    ): Int {
        val byDate = history.associateBy { it.date }.toMutableMap()
        if (todayDate.isNotBlank() && todayTodos.isNotEmpty()) {
            byDate[todayDate] = DailyCompletionRecord(
                date = todayDate,
                totalCount = todayTodos.size,
                completedCount = todayTodos.count { it.isDone }
            )
        }
        val baseCal = parseDateKeyToCalendar(todayDate) ?: return 0
        val todayDone = (byDate[todayDate]?.completedCount ?: 0) > 0
        if (!todayDone) {
            baseCal.add(Calendar.DAY_OF_YEAR, -1)
        }
        var streak = 0
        for (i in 0 until MAX_HISTORY_DAYS) {
            val key = formatTodayDateKey(baseCal.timeInMillis)
            val rec = byDate[key]
            if (rec != null && rec.completedCount > 0) {
                streak++
                baseCal.add(Calendar.DAY_OF_YEAR, -1)
            } else {
                break
            }
        }
        return streak
    }

    /**
     * 오늘 포함 최근 7일 주간 완료 막대 데이터를 생성한다.
     */
    fun buildWeeklyCompletionBars(
        history: List<DailyCompletionRecord>,
        todayDate: String,
        todayTodos: List<BriefingTodo>
    ): List<WeeklyCompletionDay> {
        val byDate = history.associateBy { it.date }.toMutableMap()
        if (todayDate.isNotBlank()) {
            byDate[todayDate] = DailyCompletionRecord(
                date = todayDate,
                totalCount = todayTodos.size,
                completedCount = todayTodos.count { it.isDone }
            )
        }
        val todayCal = parseDateKeyToCalendar(todayDate) ?: Calendar.getInstance()
        val dowLabels = arrayOf("", "일", "월", "화", "수", "목", "금", "토")
        return (MAX_HISTORY_DAYS - 1 downTo 0).map { daysAgo ->
            val cal = (todayCal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, -daysAgo)
            }
            val dateKey = formatTodayDateKey(cal.timeInMillis)
            val rec = byDate[dateKey]
            WeeklyCompletionDay(
                date = dateKey,
                dayOfWeekLabel = dowLabels.getOrElse(cal.get(Calendar.DAY_OF_WEEK)) { "" },
                totalCount = rec?.totalCount ?: 0,
                completedCount = rec?.completedCount ?: 0,
                completionPercent = rec?.completionPercent ?: 0,
                isToday = daysAgo == 0
            )
        }
    }

    /**
     * Android 공유 시트(ACTION_SEND) 텍스트를 단일 할 일 또는 여러 줄 할 일로 정리한다.
     * Pair(isBulk, cleanedText) 반환.
     */
    fun parseSharedCaptureText(subject: String?, text: String?): Pair<Boolean, String> {
        val cleanText = text?.trim().orEmpty()
        val cleanSubject = subject?.trim().orEmpty()
        val combined = when {
            cleanText.isNotEmpty() -> cleanText
            cleanSubject.isNotEmpty() -> cleanSubject
            else -> ""
        }
        if (combined.isEmpty()) return false to ""
        val lines = parseBulkTodos(combined)
        return if (lines.size >= 2) {
            true to lines.joinToString("\n")
        } else {
            val single = lines.firstOrNull() ?: combined.lines().firstOrNull()?.trim().orEmpty()
            val withSubject = if (cleanSubject.isNotEmpty() && !single.contains(cleanSubject) && single.startsWith("http")) {
                "$cleanSubject — $single"
            } else {
                single
            }
            false to withSubject
        }
    }

    private fun parseDateKeyToCalendar(dateKey: String): Calendar? {
        val parts = dateKey.trim().split("-")
        if (parts.size != 3) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, y)
            set(Calendar.MONTH, m - 1)
            set(Calendar.DAY_OF_MONTH, d)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    /**
     * 붙여넣은 브리핑 텍스트에서 할 일 목록을 추출한다.
     */
    fun parseBulkTodos(rawText: String): List<String> {
        return rawText.lines()
            .map { line ->
                line.trim()
                    .replace(Regex("^([-*•·]|\\[[ xX]?\\]|\\d+[.)])\\s*"), "")
                    .trim()
            }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    /**
     * GitHub 릴리스 태그(예: v0.3.0)와 현재 버전(예: 0.2.0)을 비교한다.
     * 반환값 > 0 이면 latest가 더 최신 버전.
     */
    fun compareSemVer(latest: String, current: String): Int {
        fun parseParts(version: String): List<Int> {
            val cleaned = version.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore("-")
                .substringBefore("+")
            return cleaned.split(".")
                .map { it.toIntOrNull() ?: 0 }
        }
        val a = parseParts(latest)
        val b = parseParts(current)
        val maxLen = maxOf(a.size, b.size)
        for (i in 0 until maxLen) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        return 0
    }

    fun formatTimeHm(millis: Long): String {
        return SimpleDateFormat("HH:mm", Locale.KOREA).format(Date(millis))
    }

    fun formatTodayDateKey(millis: Long = System.currentTimeMillis()): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))
    }

    /** 다음 분 경계까지 남은 밀리초. 화면 1분 틱을 분이 바뀌는 순간에 맞추려고 쓴다. */
    fun millisUntilNextMinute(nowMillis: Long): Long {
        val rem = 60_000L - (nowMillis % 60_000L)
        return if (rem <= 0L) 60_000L else rem
    }

    /**
     * 할 일 마감 배지 문구. Now Bar 칩의 `마감 N분`과 같은 결로 남은 시간을 말한다.
     * - 지남: "마감 지남 · 18:00"
     * - 임박(1시간 이내): "23분 남음", 1분 미만이면 "곧 마감"
     * - 그 밖: "마감 18:00"
     */
    fun formatDueBadge(due: String, dueMillis: Long?, nowMillis: Long, isDone: Boolean): String {
        if (isDone || dueMillis == null) return "마감 $due"
        val diff = dueMillis - nowMillis
        return when {
            diff < 0 -> "마감 지남 · $due"
            diff <= DUE_SOON_WINDOW_MINUTES * 60_000L -> {
                val minutes = (diff / 60_000L).toInt()
                if (minutes <= 0) "곧 마감" else "${minutes}분 남음"
            }
            else -> "마감 $due"
        }
    }

    /**
     * 뮤이 브리핑 신선도. 오늘 것이고 최근에 받았으면 빈 문자열.
     * - 브리핑 날짜가 어제: "어제 브리핑", 그 이전: "M/d 브리핑"
     * - 오늘 브리핑이지만 마지막으로 받은 지 [STALE_SYNC_HOURS]시간 이상: "N시간 전"
     */
    fun buildBriefingFreshnessLabel(
        snapshotDate: String,
        lastSyncAtMillis: Long,
        nowMillis: Long
    ): String {
        val today = formatTodayDateKey(nowMillis)
        if (snapshotDate.isNotBlank() && snapshotDate != today) {
            val parsed = runCatching {
                SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }.parse(snapshotDate)
            }.getOrNull() ?: return ""
            val yesterday = formatTodayDateKey(
                Calendar.getInstance().apply {
                    timeInMillis = nowMillis
                    add(Calendar.DAY_OF_YEAR, -1)
                }.timeInMillis
            )
            if (snapshotDate > today) return ""
            return if (snapshotDate == yesterday) "어제 브리핑"
            else SimpleDateFormat("M/d", Locale.KOREA).format(parsed) + " 브리핑"
        }
        if (lastSyncAtMillis <= 0L) return ""
        val hours = ((nowMillis - lastSyncAtMillis) / 3_600_000L).toInt()
        return if (hours >= STALE_SYNC_HOURS) "${hours}시간 전" else ""
    }

    const val STALE_SYNC_HOURS = 3

    /**
     * 뮤이 브리핑 동기화가 마지막에 실패했으면 홈 화면에 띄울 한 줄, 아니면 null.
     * 실패는 "최근 갱신"처럼 보이지 않게 마지막 성공 시각을 함께 보여준다.
     */
    fun buildSyncErrorLabel(
        syncSourceMode: BriefingSyncSourceMode,
        errorKind: BriefingSyncErrorKind?,
        lastSuccessAtMillis: Long,
        nowMillis: Long
    ): String? {
        if (syncSourceMode == BriefingSyncSourceMode.NONE || errorKind == null) return null
        val lastSuccess = if (lastSuccessAtMillis <= 0L) {
            "아직 받은 브리핑 없음"
        } else {
            val sameDay = formatTodayDateKey(lastSuccessAtMillis) == formatTodayDateKey(nowMillis)
            val pattern = if (sameDay) "HH:mm" else "M/d HH:mm"
            "마지막 성공 " + SimpleDateFormat(pattern, Locale.KOREA).format(Date(lastSuccessAtMillis))
        }
        return when (errorKind) {
            BriefingSyncErrorKind.TRANSIENT -> "브리핑 연결 실패 · $lastSuccess"
            BriefingSyncErrorKind.AUTH -> "브리핑 인증 오류 · 설정에서 토큰을 확인하세요"
            BriefingSyncErrorKind.CONFIG -> "브리핑 연동 설정 확인 필요 · 설정을 눌러 고치세요"
            BriefingSyncErrorKind.FORMAT -> "브리핑 형식 오류 · $lastSuccess"
        }
    }

    /** 오늘 일정 섹션 위 한 줄. 캘린더를 못 읽었으면 "일정 없음"이라고 말하지 않는다. */
    fun buildTodayEventsNarrative(
        events: List<CalendarEvent>,
        calendarStatus: CalendarLoadStatus,
        nowMillis: Long
    ): String {
        val upcoming = events.count { it.isAllDay || it.endMillis > nowMillis }
        if (upcoming > 0) return "오늘 일정이 ${upcoming}개 남았습니다."
        return when (calendarStatus) {
            CalendarLoadStatus.OK -> "오늘 남은 일정은 없습니다."
            CalendarLoadStatus.NO_PERMISSION ->
                if (events.isEmpty()) "캘린더가 연동되지 않아 일정을 확인하지 못했어요."
                else "오늘 남은 일정은 없습니다 · 기기 캘린더는 미연동이에요."
            CalendarLoadStatus.FAILED ->
                if (events.isEmpty()) "캘린더를 읽지 못해 일정을 확인하지 못했어요."
                else "오늘 남은 일정은 없습니다 · 기기 캘린더는 읽지 못했어요."
        }
    }

    /**
     * 날씨 섹션 위 한 줄. 쓸모 있는 말이 없으면 null(줄을 숨긴다).
     * 비·눈은 헤더 우산 안내가 이미 말하므로 여기서 되풀이하지 않는다.
     */
    fun buildWeatherNarrative(weather: WeatherInfo?): String? {
        if (weather == null || !weather.hasData()) return null
        if (weather.isRainExpected() || weather.isSnowExpected()) return null
        val min = weather.minTempC
        val max = weather.maxTempC
        return when {
            max != null && max <= 0 -> "하루 종일 영하예요 · 최고 ${max}°, 따뜻하게 입으세요"
            min != null && min <= -5 -> "아침 최저 ${min}°로 추워요 · 따뜻하게 입으세요"
            min != null && max != null && max - min >= 10 ->
                "일교차가 ${max - min}°로 커요 · 겉옷을 챙기세요"
            max != null && max >= 33 -> "낮 최고 ${max}°로 더워요 · 물을 자주 드세요"
            else -> null
        }
    }
}
