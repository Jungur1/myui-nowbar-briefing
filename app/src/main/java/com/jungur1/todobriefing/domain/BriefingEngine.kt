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
     * 시간대와 할 일 처리량에 따라 아침(할 일 많음 안내), 오후(페이스 점검),
     * 저녁·밤(처리량 기준 격려 또는 재촉) 문구를 생성한다.
     */
    fun buildTimeBasedBriefingMessage(
        slot: TimeOfDaySlot,
        todos: List<BriefingTodo>,
        events: List<CalendarEvent> = emptyList(),
        tomorrowEvents: List<CalendarEvent> = emptyList()
    ): TimeBriefingCopy {
        val total = todos.size
        val completed = todos.count { it.isDone }
        val remaining = total - completed
        val priorityRemaining = todos.count { !it.isDone && it.isPriority }
        val percent = calculateTodoCompletionPercent(todos)

        return when (slot) {
            TimeOfDaySlot.MORNING -> when {
                total == 0 -> TimeBriefingCopy(
                    headline = "가볍게 시작하는 아침이에요",
                    subtext = if (events.isNotEmpty()) {
                        "오늘 예정된 일정 ${events.size}건을 확인하고 할 일을 적어 보세요."
                    } else {
                        "오늘 할 일을 추가하면 진행률이 Now Bar에 바로 반영돼요."
                    },
                    toneLabel = "아침 시작"
                )
                remaining == 0 -> TimeBriefingCopy(
                    headline = "아침부터 오늘 할 일을 모두 끝냈어요!",
                    subtext = "여유 있게 하루를 보내세요.",
                    toneLabel = "완료"
                )
                remaining >= 5 || priorityRemaining >= 3 -> TimeBriefingCopy(
                    headline = "오늘 할 일이 ${remaining}개로 꽤 많아요",
                    subtext = if (priorityRemaining > 0) {
                        "우선 할 일 ${priorityRemaining}건부터 먼저 쳐내 볼까요?"
                    } else {
                        "오전에 한두 개만 먼저 끝내 두면 오후가 훨씬 수월해져요."
                    },
                    toneLabel = "바쁜 아침"
                )
                else -> TimeBriefingCopy(
                    headline = "오늘 챙길 할 일이 ${remaining}개 있어요",
                    subtext = if (priorityRemaining > 0) {
                        "우선 할 일 ${priorityRemaining}건부터 차근차근 시작해 보세요."
                    } else {
                        "오전에 가볍게 하나 먼저 체크하고 하루를 열어 보세요."
                    },
                    toneLabel = "아침 브리핑"
                )
            }

            TimeOfDaySlot.AFTERNOON -> when {
                total == 0 -> TimeBriefingCopy(
                    headline = "집중하기 좋은 오후예요",
                    subtext = "남은 오후에 처리할 일을 적어 두면 놓치지 않아요.",
                    toneLabel = "오후"
                )
                remaining == 0 -> TimeBriefingCopy(
                    headline = "벌써 오늘 할 일을 모두 마쳤어요!",
                    subtext = "남은 오후는 여유롭게 보내세요.",
                    toneLabel = "완료"
                )
                percent >= 60 -> TimeBriefingCopy(
                    headline = "벌써 ${percent}% 해냈어요",
                    subtext = "남은 ${remaining}개도 이 흐름으로 마무리해 봐요.",
                    toneLabel = "순항 중"
                )
                else -> TimeBriefingCopy(
                    headline = "오후에 속도를 올려볼 시간이에요",
                    subtext = "아직 ${remaining}개 남았어요. 가장 쉬운 일부터 하나 체크해 보세요.",
                    toneLabel = "오후 집중"
                )
            }

            TimeOfDaySlot.EVENING -> when {
                total == 0 -> TimeBriefingCopy(
                    headline = "하루를 정리하는 저녁이에요",
                    subtext = if (tomorrowEvents.isNotEmpty()) {
                        "내일 일정 ${tomorrowEvents.size}건이 예정돼 있어요. 미리 살펴보세요."
                    } else {
                        "오늘 하루를 가볍게 돌아보고 편히 쉬세요."
                    },
                    toneLabel = "저녁 정리"
                )
                remaining == 0 -> TimeBriefingCopy(
                    headline = "오늘 할 일을 전부 끝냈어요! 정말 수고 많았어요",
                    subtext = if (tomorrowEvents.isNotEmpty()) {
                        "내일 일정 ${tomorrowEvents.size}건만 가볍게 확인하고 편히 쉬세요."
                    } else {
                        "완벽한 하루였어요. 이제 푹 쉬세요."
                    },
                    toneLabel = "완벽 달성"
                )
                percent >= 70 -> TimeBriefingCopy(
                    headline = "오늘 ${completed}/${total}개나 해냈어요! 아주 잘했어요",
                    subtext = "남은 ${remaining}개만 가볍게 정리하면 오늘 목표 달성이에요.",
                    toneLabel = "격려"
                )
                percent >= 40 -> TimeBriefingCopy(
                    headline = "절반 가까이 처리했어요 (${percent}%)",
                    subtext = "저녁 안에 남은 ${remaining}개 중 하나만 더 끝내 볼까요?",
                    toneLabel = "마무리"
                )
                else -> TimeBriefingCopy(
                    headline = "아직 ${remaining}개 남았어요 (${percent}%)",
                    subtext = "잠들기 전에 꼭 끝낼 1~2개만 지금 바로 처리해 봐요!",
                    toneLabel = "재촉"
                )
            }

            TimeOfDaySlot.NIGHT -> when {
                total == 0 -> TimeBriefingCopy(
                    headline = "편안하게 하루를 마무리하세요",
                    subtext = if (tomorrowEvents.isNotEmpty()) {
                        "내일 일정 ${tomorrowEvents.size}건이 있어요. 준비물만 챙기고 푹 쉬세요."
                    } else {
                        "충분히 쉬고 내일을 준비하세요."
                    },
                    toneLabel = "밤"
                )
                remaining == 0 -> TimeBriefingCopy(
                    headline = "오늘 목표 100% 달성! 푹 쉬어도 좋아요",
                    subtext = if (tomorrowEvents.isNotEmpty()) {
                        "내일 일정은 ${tomorrowEvents.size}건이에요. 오늘도 고생 많았어요."
                    } else {
                        "오늘도 고생 많았어요. 편안한 밤 보내세요."
                    },
                    toneLabel = "완료"
                )
                percent >= 70 -> TimeBriefingCopy(
                    headline = "오늘 충분히 많이 해냈어요 (${percent}%)",
                    subtext = "남은 ${remaining}개는 내일로 넘기고 푹 쉬세요.",
                    toneLabel = "격려"
                )
                else -> TimeBriefingCopy(
                    headline = "아직 ${remaining}개가 남아 있어요",
                    subtext = "지금 10분만 써서 급한 일 하나만 끝내고 쉬어 볼까요?",
                    toneLabel = "마감 재촉"
                )
            }
        }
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
            todos.isEmpty() -> "$baseTitle (${slot.label})"
            remainingCount == 0 -> "오늘 할 일 완료 · 100%"
            else -> "$baseTitle · $completedCount/${todos.size} 완료"
        }

        // ProgressStyle 알림은 본문이 1줄로 보일 수 있으므로 핵심 1줄 요약으로 압축한다.
        val autoBody = when {
            nextEvent != null && nextTodo != null -> {
                val timeTag = if (nextEvent.isAllDay) "종일" else formatTimeHm(nextEvent.startMillis)
                "다음 $timeTag ${nextEvent.title} · 할 일: ${nextTodo.title}"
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
