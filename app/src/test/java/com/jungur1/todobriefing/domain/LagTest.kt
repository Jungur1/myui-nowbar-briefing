package com.jungur1.todobriefing.domain

import com.jungur1.todobriefing.data.*
import com.jungur1.todobriefing.model.BriefingTodo
import java.time.LocalDate
import java.time.YearMonth
import kotlin.system.measureNanoTime
import org.junit.Test

class LagTest {
    @Test fun history() {
        val today = LocalDate.parse("2026-12-17")
        val month = YearMonth.from(today)
        val rows = List(4313) { i ->
            BriefingTodo("$i", "task $i", isDone = i%3 == 0, isDailyRoutine = i%500 == 0,
                createdAt = 1797408000000L, date = if (i%10 == 0) null else today.minusDays(i%365L).toString(),
                memo = "x".repeat(100))
        }
        val json = encodeTodos(rows)
        val day = today.toString()
        fun bench(name: String, op: () -> Any) {
            repeat(4) { op() }
            val ns = List(11) { measureNanoTime { op() } }.sorted()[5]
            println("$name median us = ${ns/1000}")
        }
        check(decodeTodos(json).size == rows.size)
        val index = todoIndex(rows)
        check(decodeTodos(json) === decodeTodos(String(json.toCharArray())))
        for (n in 1..31) {
            val key = month.atDay(n).toString()
            check(index.day(key, day) == calendarTodosForDay(rows, key, day))
        }
        bench("cold") { parseTodos(json) }
        bench("decode") { decodeTodos(json) }
        bench("build") { TodoIndex(rows) }
        bench("month") { todoMonth(month, today, index) }
        bench("day") { index.day(day, day) }
    }
}
