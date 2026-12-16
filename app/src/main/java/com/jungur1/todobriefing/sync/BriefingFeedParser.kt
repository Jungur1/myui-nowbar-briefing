package com.jungur1.todobriefing.sync

import com.jungur1.todobriefing.domain.BriefingEngine
import com.jungur1.todobriefing.model.CalendarEvent
import com.jungur1.todobriefing.model.ParsedBriefing
import com.jungur1.todobriefing.model.SyncedBriefingTodo
import com.jungur1.todobriefing.model.WeatherInfo
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import kotlin.math.abs

/**
 * 투두브리핑 v1.0.0 JSON(투두 중심 스키마 및 구형 myui-briefing/myui-status 래핑 호환) 및 Markdown 파서.
 * 순수 Kotlin + org.json 기반으로 JVM 단위 테스트가 가능하다.
 */
object BriefingFeedParser {

    private val TIME_RANGE_REGEX = Regex("^(\\d{1,2}):(\\d{2})(?:\\s*[~\\-]\\s*(\\d{1,2}):(\\d{2}))?\\s+(.+)$")
    private val ALL_DAY_EVENT_REGEX = Regex("^(?:종일|전일|all[- ]?day)[:\\s·\\-]+(.+)$", RegexOption.IGNORE_CASE)
    private val BULLET_PREFIX_REGEX = Regex("^([-*•·]|\\d+[.)])\\s*")
    private val CHECKBOX_REGEX = Regex("^\\[([ xX])]\\s*(.+)$")
    private val WIKILINK_REGEX = Regex("\\[\\[([^|\\]]+)(?:\\|([^\\]]+))?]]")
    private val MD_LINK_REGEX = Regex("\\[([^\\]]+)]\\(([^)]+)\\)")
    private val BR_TAG_REGEX = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
    private val MULTI_SPACE_REGEX = Regex("[ \\t]{2,}")

    fun parse(
        rawContent: String,
        nowMillis: Long = System.currentTimeMillis(),
        defaultSourceLabel: String = "뮤이 아침 브리핑"
    ): Result<ParsedBriefing> {
        val trimmed = rawContent.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("브리핑 내용이 비어 있습니다."))
        }
        return if (trimmed.startsWith("{")) {
            parseJson(trimmed, nowMillis, defaultSourceLabel)
        } else {
            parseMarkdown(trimmed, nowMillis, defaultSourceLabel)
        }
    }

    fun parseJson(
        rawJson: String,
        nowMillis: Long = System.currentTimeMillis(),
        defaultSourceLabel: String = "뮤이 아침 브리핑"
    ): Result<ParsedBriefing> {
        return runCatching {
            val root = JSONObject(rawJson)
            // myui-status 스냅샷처럼 {"briefing": {...}} 로 중첩된 형태도 호환 지원
            val node = root.optJSONObject("briefing")
                ?: root.optJSONObject("morningBriefing")
                ?: root.optJSONObject("dailyBriefing")
                ?: root

            val fallbackDate = BriefingEngine.formatTodayDateKey(nowMillis)
            val date = node.optString("date").trim().ifEmpty {
                root.optString("date").trim().ifEmpty { fallbackDate }
            }
            val generatedAt = node.optString("updated").trim().ifEmpty {
                node.optString("generatedAt").trim().ifEmpty {
                    root.optString("updated").trim().ifEmpty {
                        root.optString("updatedAt").trim()
                    }
                }
            }
            val sourceLabel = node.optString("source").trim().ifEmpty {
                node.optString("sourceLabel").trim().ifEmpty { defaultSourceLabel }
            }
            val title = cleanMarkdownInline(node.optString("title").trim())
            val chipText = cleanMarkdownInline(
                node.optString("chip").trim().ifEmpty { node.optString("chipText").trim() }
            )

            val summaryArray = node.optJSONArray("lines")
                ?: node.optJSONArray("summaryLines")
                ?: node.optJSONArray("keyLines")
                ?: node.optJSONArray("highlights")
            val summaryLines = parseStringArray(summaryArray).take(3)

            val todosArray = node.optJSONArray("todos")
                ?: node.optJSONArray("tasks")
                ?: node.optJSONArray("waiting")
            val todos = parseTodosArray(todosArray)

            val eventsArray = node.optJSONArray("events")
                ?: node.optJSONArray("schedule")
                ?: node.optJSONArray("calendar")
            val events = parseEventsArray(eventsArray, date, nowMillis)

            val tomorrowDate = nextDayDateKey(date, nowMillis)
            val tomorrowEventsArray = node.optJSONArray("tomorrowEvents")
                ?: node.optJSONArray("nextDayEvents")
                ?: node.optJSONArray("tomorrow")
            val tomorrowEvents = parseEventsArray(tomorrowEventsArray, tomorrowDate, nowMillis + 24 * 60 * 60_000L)

            val weather = parseWeatherNode(node.opt("weather"), nowMillis, sourceLabel)

            if (summaryLines.isEmpty() && todos.isEmpty() && events.isEmpty() && tomorrowEvents.isEmpty() && weather == null) {
                error("브리핑 JSON에서 할 일·일정·날씨 데이터를 찾지 못했습니다.")
            }

            ParsedBriefing(
                date = date,
                generatedAt = generatedAt,
                sourceLabel = sourceLabel,
                summaryLines = summaryLines,
                todos = todos,
                events = events,
                title = title,
                chipText = chipText,
                tomorrowEvents = tomorrowEvents,
                weather = weather
            )
        }
    }

    fun parseMarkdown(
        rawMarkdown: String,
        nowMillis: Long = System.currentTimeMillis(),
        defaultSourceLabel: String = "뮤이 아침 브리핑"
    ): Result<ParsedBriefing> {
        return runCatching {
            val fallbackDate = BriefingEngine.formatTodayDateKey(nowMillis)
            var date = fallbackDate
            val summaryLines = mutableListOf<String>()
            val todos = mutableListOf<SyncedBriefingTodo>()
            val events = mutableListOf<CalendarEvent>()

            var inFrontmatter = false
            var currentSection = Section.NONE
            var eventIndex = 0

            val lines = rawMarkdown.lines()
            for ((idx, rawLine) in lines.withIndex()) {
                val trimmed = rawLine.trim()
                if (idx == 0 && trimmed == "---") {
                    inFrontmatter = true
                    continue
                }
                if (inFrontmatter) {
                    if (trimmed == "---") {
                        inFrontmatter = false
                    } else if (trimmed.startsWith("date:", ignoreCase = true) ||
                        trimmed.startsWith("created:", ignoreCase = true)
                    ) {
                        val candidate = trimmed.substringAfter(":").trim().take(10)
                        if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(candidate)) {
                            date = candidate
                        }
                    }
                    continue
                }

                if (trimmed.startsWith("#")) {
                    val heading = trimmed.trimStart('#').trim().lowercase()
                    currentSection = when {
                        heading.contains("핵심") || heading.contains("요약") || heading.contains("summary") -> Section.SUMMARY
                        heading.contains("일정") || heading.contains("캘린더") || heading.contains("schedule") -> Section.EVENTS
                        heading.contains("할 일") || heading.contains("할일") || heading.contains("투두") ||
                            heading.contains("기다리는 것") || heading.contains("todo") || heading.contains("task") -> Section.TODOS
                        heading.contains("안 된 것") || heading.contains("참고") -> Section.OTHER
                        else -> Section.OTHER
                    }
                    continue
                }

                if (trimmed.isEmpty()) continue
                if (!BULLET_PREFIX_REGEX.containsMatchIn(trimmed)) continue

                var itemText = BULLET_PREFIX_REGEX.replaceFirst(trimmed, "").trim()
                var isDone = false
                val checkboxMatch = CHECKBOX_REGEX.matchEntire(itemText)
                if (checkboxMatch != null) {
                    isDone = checkboxMatch.groupValues[1].equals("x", ignoreCase = true)
                    itemText = checkboxMatch.groupValues[2].trim()
                }
                itemText = cleanMarkdownInline(itemText)
                if (itemText.isEmpty()) continue

                when (currentSection) {
                    Section.SUMMARY -> {
                        if (summaryLines.size < 3) {
                            summaryLines += itemText
                        }
                    }
                    Section.EVENTS -> {
                        eventIndex++
                        parseEventLine(itemText, date, nowMillis, eventIndex)?.let { events += it }
                    }
                    Section.TODOS -> {
                        val isPriority = itemText.startsWith("⭐") ||
                            itemText.startsWith("[핵심]") ||
                            itemText.startsWith("핵심:") ||
                            itemText.startsWith("핵심 ·")
                        val cleanTitle = itemText
                            .removePrefix("⭐")
                            .removePrefix("[핵심]")
                            .removePrefix("핵심:")
                            .removePrefix("핵심 ·")
                            .trim()
                        if (cleanTitle.isNotEmpty()) {
                            todos += SyncedBriefingTodo(
                                title = cleanTitle,
                                isPriority = isPriority,
                                isDone = isDone
                            )
                        }
                    }
                    else -> {
                        // 섹션 헤더 없는 단순 목록에서 시간 표기 일정은 일정으로, 나머지는 할 일로 분류
                        val maybeEvent = parseEventLine(itemText, date, nowMillis, ++eventIndex)
                        if (maybeEvent != null && TIME_RANGE_REGEX.containsMatchIn(itemText)) {
                            events += maybeEvent
                        }
                    }
                }
            }

            if (summaryLines.isEmpty() && todos.isEmpty() && events.isEmpty()) {
                error("Markdown 브리핑에서 핵심 3줄·할 일·일정 항목을 찾지 못했습니다.")
            }

            ParsedBriefing(
                date = date,
                generatedAt = "",
                sourceLabel = defaultSourceLabel,
                summaryLines = summaryLines.distinct().take(3),
                todos = todos.distinctBy { it.title.lowercase() },
                events = events
            )
        }
    }

    private enum class Section {
        NONE, SUMMARY, TODOS, EVENTS, OTHER
    }

    private fun parseStringArray(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val text = cleanMarkdownInline(array.optString(i).trim())
                if (text.isNotEmpty()) add(text)
            }
        }.distinct()
    }

    private fun parseTodosArray(array: JSONArray?): List<SyncedBriefingTodo> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.opt(i) ?: continue
                when (item) {
                    is String -> {
                        val title = cleanMarkdownInline(item.trim())
                        if (title.isNotEmpty()) {
                            add(SyncedBriefingTodo(title = title))
                        }
                    }
                    is JSONObject -> {
                        val rawTitle = item.optString("text").trim()
                            .ifEmpty { item.optString("title").trim() }
                            .ifEmpty { item.optString("name").trim() }
                        val title = cleanMarkdownInline(rawTitle)
                        if (title.isNotEmpty()) {
                            val id = item.optString("id").trim().takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                            val priority = parsePriorityFlag(item)
                            val done = item.optBoolean(
                                "done",
                                item.optBoolean("isDone", item.optBoolean("completed", false))
                            )
                            val due = parseOptionalString(item, "due", "deadline", "dueTime", "dueAt")
                            val repeatText = parseOptionalString(item, "repeat", "recurrence")?.lowercase()
                            val isDailyRoutine = item.optBoolean(
                                "isDailyRoutine",
                                item.optBoolean("daily", repeatText in setOf("daily", "매일", "everyday"))
                            )
                            add(
                                SyncedBriefingTodo(
                                    id = id,
                                    title = title,
                                    isPriority = priority,
                                    isDone = done,
                                    due = due,
                                    isDailyRoutine = isDailyRoutine
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    private fun parseEventsArray(
        array: JSONArray?,
        dateKey: String,
        nowMillis: Long
    ): List<CalendarEvent> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.opt(i) ?: continue
                when (item) {
                    is String -> {
                        parseEventLine(cleanMarkdownInline(item), dateKey, nowMillis, i + 1)?.let { add(it) }
                    }
                    is JSONObject -> {
                        val rawTitle = item.optString("title").trim()
                            .ifEmpty { item.optString("text").trim() }
                        val title = cleanMarkdownInline(rawTitle)
                        if (title.isEmpty()) continue
                        val allDay = item.optBoolean("allDay", item.optBoolean("isAllDay", false))
                        val location = parseOptionalString(item, "location")

                        val startMillis = resolveEventTimeMillis(
                            dateKey = dateKey,
                            rawMillis = item.optLong("startMillis", 0L),
                            rawTimeStr = item.optString("startTime").trim()
                                .ifEmpty { item.optString("start").trim() }
                                .ifEmpty { item.optString("time").trim() },
                            fallbackMillis = startOfDayMillis(dateKey, nowMillis)
                        )
                        val endMillis = resolveEventTimeMillis(
                            dateKey = dateKey,
                            rawMillis = item.optLong("endMillis", 0L),
                            rawTimeStr = item.optString("endTime").trim()
                                .ifEmpty { item.optString("end").trim() },
                            fallbackMillis = if (allDay) startMillis + 24 * 60 * 60_000L else startMillis + 60 * 60_000L
                        ).coerceAtLeast(startMillis + 15 * 60_000L)

                        val stableId = -abs("${dateKey}_${title}_$startMillis".hashCode().toLong()) - 1000L
                        add(
                            CalendarEvent(
                                id = stableId,
                                title = title,
                                startMillis = startMillis,
                                endMillis = endMillis,
                                isAllDay = allDay,
                                location = location
                            )
                        )
                    }
                }
            }
        }.sortedWith(compareBy<CalendarEvent> { it.isAllDay }.thenBy { it.startMillis })
    }

    private fun parseEventLine(
        line: String,
        dateKey: String,
        nowMillis: Long,
        index: Int
    ): CalendarEvent? {
        val clean = line.trim()
        if (clean.isEmpty()) return null

        val allDayMatch = ALL_DAY_EVENT_REGEX.matchEntire(clean)
        if (allDayMatch != null) {
            val title = allDayMatch.groupValues[1].trim()
            if (title.isEmpty()) return null
            val dayStart = startOfDayMillis(dateKey, nowMillis)
            return CalendarEvent(
                id = -10_000L - index,
                title = title,
                startMillis = dayStart,
                endMillis = dayStart + 24 * 60 * 60_000L,
                isAllDay = true,
                location = null
            )
        }

        val timeMatch = TIME_RANGE_REGEX.matchEntire(clean)
        if (timeMatch != null) {
            val startHour = timeMatch.groupValues[1].toIntOrNull() ?: return null
            val startMin = timeMatch.groupValues[2].toIntOrNull() ?: return null
            val endHour = timeMatch.groupValues[3].toIntOrNull()
            val endMin = timeMatch.groupValues[4].toIntOrNull()
            val title = timeMatch.groupValues[5].trim()
            if (title.isEmpty()) return null

            val startMillis = timeOnDateMillis(dateKey, startHour, startMin, nowMillis)
            val endMillis = if (endHour != null && endMin != null) {
                timeOnDateMillis(dateKey, endHour, endMin, nowMillis).coerceAtLeast(startMillis + 15 * 60_000L)
            } else {
                startMillis + 60 * 60_000L
            }
            val stableId = -abs("${dateKey}_${title}_$startMillis".hashCode().toLong()) - 1000L
            return CalendarEvent(
                id = stableId,
                title = title,
                startMillis = startMillis,
                endMillis = endMillis,
                isAllDay = false,
                location = null
            )
        }

        val dayStart = startOfDayMillis(dateKey, nowMillis)
        return CalendarEvent(
            id = -20_000L - index,
            title = clean,
            startMillis = dayStart,
            endMillis = dayStart + 24 * 60 * 60_000L,
            isAllDay = true,
            location = null
        )
    }

    private fun resolveEventTimeMillis(
        dateKey: String,
        rawMillis: Long,
        rawTimeStr: String,
        fallbackMillis: Long
    ): Long {
        if (rawMillis > 0L) return rawMillis
        if (rawTimeStr.isEmpty()) return fallbackMillis

        // "HH:mm" 또는 ISO-8601 "...THH:mm..."에서 시각 추출
        val hmMatch = Regex("(\\d{1,2}):(\\d{2})").find(rawTimeStr) ?: return fallbackMillis
        val hour = hmMatch.groupValues[1].toIntOrNull()?.coerceIn(0, 23) ?: return fallbackMillis
        val minute = hmMatch.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: return fallbackMillis
        return timeOnDateMillis(dateKey, hour, minute, fallbackMillis)
    }

    private fun startOfDayMillis(dateKey: String, fallbackMillis: Long): Long {
        return timeOnDateMillis(dateKey, 0, 0, fallbackMillis)
    }

    private fun timeOnDateMillis(dateKey: String, hour: Int, minute: Int, fallbackMillis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = fallbackMillis
            val parts = dateKey.split("-")
            if (parts.size == 3) {
                val y = parts[0].toIntOrNull()
                val m = parts[1].toIntOrNull()
                val d = parts[2].toIntOrNull()
                if (y != null && m != null && d != null) {
                    set(Calendar.YEAR, y)
                    set(Calendar.MONTH, m - 1)
                    set(Calendar.DAY_OF_MONTH, d)
                }
            }
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    private fun parsePriorityFlag(item: JSONObject): Boolean {
        val raw = item.opt("priority")
        return when (raw) {
            is Boolean -> raw
            is String -> raw.trim().lowercase() in setOf(
                "high", "urgent", "critical", "p1", "1", "핵심", "높음", "긴급"
            )
            else -> item.optBoolean("isPriority", false)
        }
    }

    private fun parseOptionalString(item: JSONObject, vararg keys: String): String? {
        for (key in keys) {
            if (!item.has(key) || item.isNull(key)) continue
            val value = item.optString(key).trim()
            if (value.isNotEmpty() && !value.equals("null", ignoreCase = true)) {
                return cleanMarkdownInline(value)
            }
        }
        return null
    }

    private fun parseWeatherNode(
        raw: Any?,
        nowMillis: Long,
        sourceLabel: String
    ): WeatherInfo? {
        return when (raw) {
            is String -> {
                val text = cleanMarkdownInline(raw.trim())
                if (text.isEmpty()) null else WeatherInfo(
                    locationName = "",
                    conditionText = text,
                    updatedAtMillis = nowMillis,
                    sourceLabel = sourceLabel
                )
            }
            is JSONObject -> {
                val location = parseOptionalString(raw, "location", "city", "region").orEmpty()
                val condition = parseOptionalString(raw, "condition", "summary", "text", "sky").orEmpty()
                val detail = parseOptionalString(raw, "detail", "advice", "note", "message").orEmpty()
                val currentTemp = parseOptionalInt(raw, "tempC", "temp", "currentTempC", "temperature")
                val minTemp = parseOptionalInt(raw, "minTempC", "minTemp", "low")
                val maxTemp = parseOptionalInt(raw, "maxTempC", "maxTemp", "high")
                val precipProb = parseOptionalInt(
                    raw, "precipitationProbability", "precipProb", "rainChance", "rainProbability", "pop"
                )?.coerceIn(0, 100)
                val rainFlag = parseOptionalBoolean(raw, "rainExpected", "rain", "umbrella")
                val info = WeatherInfo(
                    locationName = location,
                    conditionText = condition,
                    currentTempC = currentTemp,
                    minTempC = minTemp,
                    maxTempC = maxTemp,
                    detail = detail,
                    updatedAtMillis = nowMillis,
                    sourceLabel = sourceLabel,
                    precipitationProbability = precipProb,
                    rainExpected = rainFlag
                )
                if (info.hasData()) info else null
            }
            else -> null
        }
    }

    private fun parseOptionalBoolean(item: JSONObject, vararg keys: String): Boolean? {
        for (key in keys) {
            if (!item.has(key) || item.isNull(key)) continue
            when (val value = item.opt(key)) {
                is Boolean -> return value
                is Number -> return value.toInt() != 0
                is String -> when (value.trim().lowercase()) {
                    "true", "yes", "y", "1", "예", "있음" -> return true
                    "false", "no", "n", "0", "아니오", "없음" -> return false
                }
            }
        }
        return null
    }

    private fun parseOptionalInt(item: JSONObject, vararg keys: String): Int? {
        for (key in keys) {
            if (!item.has(key) || item.isNull(key)) continue
            val value = item.opt(key)
            when (value) {
                is Number -> return value.toDouble().toInt()
                is String -> value.trim().removeSuffix("%").removeSuffix("°C").removeSuffix("°").trim().toDoubleOrNull()?.toInt()?.let { return it }
            }
        }
        return null
    }

    private fun nextDayDateKey(dateKey: String, fallbackMillis: Long): String {
        val cal = Calendar.getInstance().apply {
            timeInMillis = startOfDayMillis(dateKey, fallbackMillis)
            add(Calendar.DAY_OF_YEAR, 1)
        }
        return BriefingEngine.formatTodayDateKey(cal.timeInMillis)
    }

    private fun cleanMarkdownInline(text: String): String {
        var result = text
        result = WIKILINK_REGEX.replace(result) { match ->
            match.groupValues[2].ifEmpty { match.groupValues[1] }
        }
        result = MD_LINK_REGEX.replace(result) { match ->
            match.groupValues[1]
        }
        return result
            .replace("\\n", " ")
            .replace(BR_TAG_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .replace("**", "")
            .replace("__", "")
            .replace("`", "")
            .trim()
    }
}
