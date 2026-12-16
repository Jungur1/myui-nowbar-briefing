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
): List<TodoCalendarDay> = (1..month.lengthOfMonth()).map { day ->
    val date = month.atDay(day)
    val items = calendarTodosForDay(todos, date.toString(), today.toString())
    TodoCalendarDay(
        date = date,
        today = today,
        remaining = items.count { !it.isDone },
        categories = items.groupingBy { it.categoryName }.eachCount().toSortedMap()
    )
}
