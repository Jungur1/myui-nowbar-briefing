package com.jungur1.myuibriefing.sync

import com.jungur1.myuibriefing.domain.BriefingEngine
import com.jungur1.myuibriefing.model.CalendarEvent
import com.jungur1.myuibriefing.model.ParsedBriefing
import com.jungur1.myuibriefing.model.SyncedBriefingTodo
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import kotlin.math.abs

/**
 * 뮤이 아침 브리핑 JSON(myui-briefing/v1 또는 myui-status 래핑 스냅샷) 및 Markdown 파서.
 * 순수 Kotlin + org.json 기반으로 JVM 단위 테스트가 가능하다.
 */
object BriefingFeedParser {

    private val TIME_RANGE_REGEX = Regex("^(\\d{1,2}):(\\d{2})(?:\\s*[~\\-]\\s*(\\d{1,2}):(\\d{2}))?\\s+(.+)$")
    private val ALL_DAY_EVENT_REGEX = Regex("^(?:종일|전일|all[- ]?day)[:\\s·\\-]+(.+)$", RegexOption.IGNORE_CASE)
    private val BULLET_PREFIX_REGEX = Regex("^([-*•·]|\\d+[.)])\\s*")
    private val CHECKBOX_REGEX = Regex("^\\[([ xX])]\\s*(.+)$")
    private val WIKILINK_REGEX = Regex("\\[\\[([^|\\]]+)(?:\\|([^\\]]+))?]]")
    private val MD_LINK_REGEX = Regex("\\[([^\\]]+)]\\(([^)]+)\\)")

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
            val generatedAt = node.optString("generatedAt").trim().ifEmpty {
                root.optString("updatedAt").trim()
            }
            val sourceLabel = node.optString("source").trim().ifEmpty {
                node.optString("sourceLabel").trim().ifEmpty { defaultSourceLabel }
            }

            val summaryArray = node.optJSONArray("summaryLines")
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

            if (summaryLines.isEmpty() && todos.isEmpty() && events.isEmpty()) {
                error("브리핑 JSON에서 핵심 3줄·할 일·일정 데이터를 찾지 못했습니다.")
            }

            ParsedBriefing(
                date = date,
                generatedAt = generatedAt,
                sourceLabel = sourceLabel,
                summaryLines = summaryLines,
                todos = todos,
                events = events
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
                        val title = cleanMarkdownInline(item.optString("title").trim())
                        if (title.isNotEmpty()) {
                            val id = item.optString("id").trim().ifEmpty { null }
                            val priority = item.optBoolean("priority", item.optBoolean("isPriority", false))
                            val done = item.optBoolean("done", item.optBoolean("isDone", false))
                            add(
                                SyncedBriefingTodo(
                                    id = id,
                                    title = title,
                                    isPriority = priority,
                                    isDone = done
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
                        val title = cleanMarkdownInline(item.optString("title").trim())
                        if (title.isEmpty()) continue
                        val allDay = item.optBoolean("allDay", item.optBoolean("isAllDay", false))
                        val location = item.optString("location").trim().ifEmpty { null }

                        val startMillis = resolveEventTimeMillis(
                            dateKey = dateKey,
                            rawMillis = item.optLong("startMillis", 0L),
                            rawTimeStr = item.optString("startTime").trim().ifEmpty { item.optString("time").trim() },
                            fallbackMillis = startOfDayMillis(dateKey, nowMillis)
                        )
                        val endMillis = resolveEventTimeMillis(
                            dateKey = dateKey,
                            rawMillis = item.optLong("endMillis", 0L),
                            rawTimeStr = item.optString("endTime").trim(),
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

    private fun cleanMarkdownInline(text: String): String {
        var result = text
        result = WIKILINK_REGEX.replace(result) { match ->
            match.groupValues[2].ifEmpty { match.groupValues[1] }
        }
        result = MD_LINK_REGEX.replace(result) { match ->
            match.groupValues[1]
        }
        return result
            .replace("**", "")
            .replace("__", "")
            .replace("`", "")
            .trim()
    }
}
