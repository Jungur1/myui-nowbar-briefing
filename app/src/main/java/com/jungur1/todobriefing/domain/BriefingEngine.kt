package com.jungur1.todobriefing.domain

import com.jungur1.todobriefing.model.BriefingPayload
import com.jungur1.todobriefing.model.BriefingSettings
import com.jungur1.todobriefing.model.BriefingTodo
import com.jungur1.todobriefing.model.CalendarEvent
import com.jungur1.todobriefing.model.ChipFormat
import com.jungur1.todobriefing.model.DisplayWindowPolicy
import com.jungur1.todobriefing.model.SyncedBriefingTodo
import com.jungur1.todobriefing.model.TimeBriefingCopy
import com.jungur1.todobriefing.model.TimeOfDaySlot
import com.jungur1.todobriefing.model.WeatherInfo
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

object BriefingEngine {

    const val MAX_CHIP_LENGTH = 7

    /**
     * 진행률은 시간 기준이 아닌 할 일 완료율(%)로 자동 계산한다.
     */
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
            in 5..11 -> TimeOfDaySlot.MORNING
            in 12..16 -> TimeOfDaySlot.AFTERNOON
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
            TimeOfDaySlot.MORNING -> "아침"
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
            weather?.isRainExpected() == true || weather?.isSnowExpected() == true -> pickDailyPhrase(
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

    fun findNextUpcomingEvent(events: List<CalendarEvent>, nowMillis: Long): CalendarEvent? {
        return events
            .filter { !it.isAllDay && it.endMillis > nowMillis }
            .minByOrNull { it.startMillis }
            ?: events.firstOrNull { it.isAllDay }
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

    /**
     * 뮤이 브리핑에서 받은 할 일을 기존 할 일 목록과 병합한다.
     * 사용자가 이미 완료 체크한 항목(isDone = true)은 덮어쓰지 않고 보존한다.
     */
    fun mergeTodos(
        existing: List<BriefingTodo>,
        incoming: List<SyncedBriefingTodo>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<BriefingTodo> {
        if (incoming.isEmpty()) return existing
        val result = existing.toMutableList()
        var offset = 0L
        for (item in incoming) {
            val cleanTitle = item.title.trim()
            if (cleanTitle.isEmpty()) continue
            val matchIndex = result.indexOfFirst { cur ->
                (!item.id.isNullOrBlank() && cur.id == item.id) ||
                    cur.title.trim().equals(cleanTitle, ignoreCase = true)
            }
            if (matchIndex >= 0) {
                val cur = result[matchIndex]
                result[matchIndex] = cur.copy(
                    isDone = cur.isDone || item.isDone,
                    isPriority = cur.isPriority || item.isPriority,
                    due = item.due ?: cur.due
                )
            } else {
                result += BriefingTodo(
                    id = item.id?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString(),
                    title = cleanTitle,
                    isDone = item.isDone,
                    isPriority = item.isPriority,
                    due = item.due,
                    createdAt = nowMillis + offset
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
     * 상태바 칩 짧은 텍스트를 자동 생성하고 7자 이내로 안전하게 축약한다.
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
        val nextTodo = todos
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

        val publicTitle = "오늘 브리핑"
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
            body = finalBody,
            publicSummaryTitle = publicTitle,
            publicSummaryBody = publicBody,
            progress = progress,
            milestonePoints = buildMilestonePoints(todos),
            timeOfDaySlot = slot,
            hideDetailsOnLockscreen = settings.hideDetailsOnLockscreen,
            nextTodoTitle = nextTodo?.title
        )
    }

    /**
     * 날짜가 바뀌면 완료된 어제 할 일은 정리하고 미완료 할 일만 오늘로 이월한다.
     */
    fun rolloverIfNeeded(
        activeDate: String,
        todayDate: String,
        todos: List<BriefingTodo>
    ): Pair<String, List<BriefingTodo>> {
        if (activeDate.isBlank() || activeDate == todayDate) {
            return todayDate to todos
        }
        val carriedOver = todos.filter { !it.isDone }
        return todayDate to carriedOver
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
}
