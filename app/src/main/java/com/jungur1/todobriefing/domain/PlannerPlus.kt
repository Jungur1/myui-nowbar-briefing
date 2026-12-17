package com.jungur1.todobriefing.domain

import com.jungur1.todobriefing.model.*
import java.time.LocalDate
import java.time.temporal.ChronoUnit.DAYS

enum class Cadence(val label:String) {
    INTERVAL("N일마다"), WEEKLY("매주"), BIWEEKLY("격주"), MONTHLY("매월"), YEARLY("매년")
}

data class Series(val start:LocalDate, val end:LocalDate, val cadence:Cadence,
                  val interval:Int = 1, val days:Set<Int> = emptySet()) {
    fun dates():List<LocalDate> {
        if (DAYS.between(start,end) !in 0L..3660L || interval !in 1..3660) return emptyList()
        return generateSequence(start) { it.plusDays(1) }.takeWhile { it <= end }.filter(::matches).toList()
    }
    fun matches(it:LocalDate):Boolean {
        if (it < start || it > end || interval < 1) return false
        val monday = start.minusDays(start.dayOfWeek.value - 1L)
        return when (cadence) {
                Cadence.INTERVAL -> DAYS.between(start,it) % interval == 0L
                Cadence.WEEKLY -> it.dayOfWeek.value in days
                Cadence.BIWEEKLY -> it.dayOfWeek.value in days && DAYS.between(monday,it)/7%2 == 0L
                Cadence.MONTHLY -> it.dayOfMonth in days
                Cadence.YEARLY -> start.month == it.month && start.dayOfMonth == it.dayOfMonth
            }
    }
}

enum class Anniversary(val label:String) { ONCE("한 번"), MONTH("매월"), YEAR("매년") }
data class Milestone(val title:String, val day:LocalDate, val repeat:Anniversary) {
    fun occurrence(today:LocalDate):LocalDate {
        if (day >= today || repeat == Anniversary.ONCE) return day
        val month = java.time.YearMonth.from(today)
        // Start from the original day number each time, never clamp 29/30/31.
        return generateSequence(month) { it.plusMonths(1) }
            .filter { repeat == Anniversary.MONTH || it.month == day.month }
            .filter { it.isValidDay(day.dayOfMonth) }
            .map { it.atDay(day.dayOfMonth) }.first { it >= today }
    }
    fun badge(today:LocalDate):String {
        val n = DAYS.between(today, occurrence(today))
        return when { n == 0L -> "D-Day"; n > 0 -> "D-$n"; else -> "D+${-n}" }
    }
}

fun periodSummary(history:List<DailyCompletionRecord>, today:LocalDate, tasks:List<BriefingTodo>, start:LocalDate):DailyCompletionRecord {
    val prior = history.associateBy { it.date }.values.filter { it.date >= start.toString() && it.date < today.toString() }
    return DailyCompletionRecord(today.toString(), prior.sumOf { it.totalCount } + tasks.size,
        prior.sumOf { it.completedCount } + tasks.count { it.isDone })
}

fun BriefingTodo.canReschedule() = !isDailyRoutine && !isDone && reminder.isEmpty() &&
    due.isNullOrBlank() && details.started == 0L

fun BriefingTodo.forDate(day:String, newId:String, created:Long) = copy(
    id=newId, date=day, createdAt=created, isDailyRoutine=false, isDone=false, due=null,
    reminder=emptyList(), hasServerDetails=false, details=TaskDetails(
        steps=details.steps.map { it.copy(checked=false) }, emoji=details.emoji
    )
)
