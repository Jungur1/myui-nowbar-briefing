package com.jungur1.todobriefing.domain

import com.jungur1.todobriefing.model.BriefingTodo
import java.time.LocalDate
import java.time.YearMonth

internal val BriefingTodo.categoryName: String
    get() = listName ?: when {
        isDailyRoutine -> "매일"
        isPriority -> "중요"
        else -> "할 일"
    }

internal fun calendarTodosForDay(todos: List<BriefingTodo>, day: String, today: String): List<BriefingTodo> {
    val items = BriefingEngine.todosForDay(todos, day)
    if (day == today) return items
    return items.map {
        if (it.isDailyRoutine) it.copy(isDone = day in it.details.completedDates) else it
    }
}

internal data class TodoCalendarDay(
    val date: LocalDate,
    val today: LocalDate,
    val remaining: Int,
    val categories: Map<String, Int>
) {
    val total = categories.values.sum()
    val count = if (date > today) total else remaining
    val showCheck = date < today && total > 0 && remaining == 0
    val showRing = date < today && remaining > 0

    val description: String
        get() = buildString {
            append("${date.year}년 ${date.monthValue}월 ${date.dayOfMonth}일")
            if (date == today) append(", 오늘")
            if (showCheck) append(", 모두 완료")
            if (date > today) append(", 예정 ${total}개")
            else append(", 전체 ${total}개 중 남은 할 일 ${remaining}개")
            categories.forEach { (name, number) -> append(", $name ${number}개") }
        }
}

// 날짜별 목록과 같은 규칙으로 집계한다. 색은 저장하지 않고 그릴 때 현재 설정을 읽는다.
internal fun todoMonth(
    month: YearMonth,
    today: LocalDate,
    todos: List<BriefingTodo>
): List<TodoCalendarDay> = todoMonth(month, today, TodoIndex(todos))

@Volatile private var latestIndex: TodoIndex? = null

internal fun todoIndex(rows: List<BriefingTodo>): TodoIndex {
    val current = latestIndex
    return if (current?.rows === rows) current else TodoIndex(rows).also { latestIndex = it }
}

internal class TodoIndex(val rows: List<BriefingTodo>) {
    private val days = mutableMapOf<String, MutableList<IndexedValue<BriefingTodo>>>()
    private val routines = mutableListOf<Pair<String, IndexedValue<BriefingTodo>>>()
    val categories = mutableMapOf<String, BriefingTodo>()

    init {
        val zone = java.time.ZoneId.systemDefault()
        for (entry in rows.withIndex()) {
            val item = entry.value
            categories[item.categoryName] = item
            val date = item.date ?: java.time.Instant.ofEpochMilli(item.createdAt).atZone(zone).toLocalDate().toString()
            if (date == "backlog") continue
            if (item.isDailyRoutine) routines.add(date to entry)
            else days.getOrPut(date) { mutableListOf() }.add(entry)
        }
    }

    @Synchronized
    fun scheduled(today: String): List<BriefingTodo> {
        if (scheduledDate != today) {
            scheduledRows = rows.filter { it.date == "backlog" || (it.date ?: "") > today ||
                (it.isDailyRoutine && !it.details.matches(today)) }
            scheduledDate = today
        }
        return scheduledRows
    }

    private var scheduledDate = ""
    private var scheduledRows = emptyList<BriefingTodo>()

    // An index belongs to one immutable snapshot. Reuse the last selected date.
    @Volatile private var lastDay: Triple<String, String, List<BriefingTodo>>? = null

    fun day(key: String, today: String): List<BriefingTodo> {
        lastDay?.let { if (it.first == key && it.second == today) return it.third }
        return collectDay(key, today).also { lastDay = Triple(key, today, it) }
    }

    private fun collectDay(key: String, today: String): List<BriefingTodo> {
        val regular = days[key].orEmpty()
        val result = ArrayList<BriefingTodo>(regular.size)
        var pos = 0
        for ((start, entry) in routines) {
            val item = entry.value
            if (start > key || !item.details.matches(key)) continue
            while (pos < regular.size && regular[pos].index < entry.index) result.add(regular[pos++].value)
            result.add(if (key == today) item else item.copy(isDone = key in item.details.completedDates))
        }
        while (pos < regular.size) result.add(regular[pos++].value)
        return result
    }
    fun summary(date: LocalDate, today: LocalDate, rank: Map<String, Int>): TodoCalendarDay {
        val key = date.toString()
        val counts = linkedMapOf<String, Int>()
        var remaining = 0
        fun count(item: BriefingTodo, done: Boolean) {
            if (!done) remaining++
            val name = item.categoryName
            counts[name] = (counts[name] ?: 0) + 1
        }
        for (entry in days[key].orEmpty()) count(entry.value, entry.value.isDone)
        for ((start, entry) in routines) {
            val item = entry.value
            if (start <= key && item.details.matches(key)) {
                count(item, if (date == today) item.isDone else key in item.details.completedDates)
            }
        }
        return TodoCalendarDay(date, today, remaining, orderedCounts(counts, rank))
    }
}

internal fun todoMonth(
    month: YearMonth, today: LocalDate, index: TodoIndex, rank: Map<String, Int> = emptyMap()
): List<TodoCalendarDay> = (1..month.lengthOfMonth()).map { index.summary(month.atDay(it), today, rank) }
