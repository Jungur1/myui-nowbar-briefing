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
                listName = "list ${i%24}", memo = "x".repeat(100))
        }
        val json = encodeTodos(rows)
        val day = today.toString()
        fun bench(name: String, op: () -> Any) {
            repeat(10) { op() }
            val ns = List(21) { measureNanoTime { op() } }.sorted()[10]
            println("$name median us = ${ns/1000}")
        }
        check(decodeTodos(json).size == rows.size)
        val index = todoIndex(rows)
        check(decodeTodos(json) === decodeTodos(String(json.toCharArray())))
        for (n in 1..31) {
            val key = month.atDay(n).toString()
            check(index.day(key, day) == calendarTodosForDay(rows, key, day))
        }
        for (summary in todoMonth(month, today, index)) {
            val items = index.day(summary.date.toString(), day)
            check(summary.remaining == items.count { !it.isDone })
            check(summary.categories == items.groupingBy { it.categoryName }.eachCount())
        }
        bench("start") { TodoIndex(parseTodos(json)) }
        val keys = listOf(today.minusDays(1).toString(), today.minusDays(2).toString())
        var offset = 0
        bench("switch") { index.day(keys[offset++ % 2], day) }
        bench("toggle") { encodeTodos(rows.map { if(it.id=="10") it.copy(isDone=!it.isDone) else it }) }
        val names = index.categories.keys.toList()
        val rank = names.withIndex().associate { it.value to it.index }
        bench("edit") { reconcileOrder(names, index.categories.keys).toList() }
        bench("reconcile") { reconcileOrder(names, index.categories.keys) }
        bench("drag1000") { var sum = 0; repeat(1000) { sum += targetSlot(0,it.toFloat(),52f,names.lastIndex) }; sum }
        bench("cold") { parseTodos(json) }
        bench("decode") { decodeTodos(json) }
        bench("build") { TodoIndex(rows) }
        bench("month") { todoMonth(month, today, index, rank) }
        bench("day") { index.day(day, day) }
    }
}
