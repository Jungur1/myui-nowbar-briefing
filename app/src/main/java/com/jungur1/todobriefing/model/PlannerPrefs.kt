package com.jungur1.todobriefing.model

import com.google.gson.Gson
import java.time.LocalDate
import com.jungur1.todobriefing.domain.canReschedule

data class PlannerPrefs(
    val calendar: CalendarStyle = CalendarStyle(),
    val trash:Boolean=false, val defaultList: String = "", val sort: String = "", val carry: Boolean = false, val start: Int = 0,
    val haptic: Boolean = true, val steps: Boolean = false, val quick: Boolean = false,
    val templates: List<String> = emptyList(), val monday: Boolean = false, val week: Boolean = false,
    val percent: Boolean = false, val hidden: Set<String> = emptySet(), val stats: String = "",
    val showWeek: Boolean = true, val showMonth: Boolean = true, val grass: Boolean = true,
    val icons: Map<String,String> = emptyMap(), val colors: Map<String,Int> = emptyMap()
) {
    fun encode() = Gson().toJson(this)
    fun carryTo(today: LocalDate, rows: List<BriefingTodo>): List<BriefingTodo> {
        if (!carry) return rows
        val previous=today.minusDays(1).toString()
        return rows.map { if(it.date==previous && it.canReschedule() && it.details.rule==null) it.copy(date=today.toString()) else it }
    }
    companion object {
        fun decode(value: String?): PlannerPrefs = runCatching { Gson().fromJson(value,PlannerPrefs::class.java)?.copy() }.getOrNull() ?: PlannerPrefs()
    }
}

internal data class QuickTask(val title:String,val date:String,val due:String?,val priority:Boolean)
internal fun parseQuick(text:String,base:LocalDate): QuickTask {
    var date=base
    var due:String?=null
    var priority=false
    val words=text.trim().split(Regex("\\s+")).toMutableList()
    while(words.size>1) {
        val token=words.first()
        when {
            token=="!" -> priority=true
            token=="내일" -> date=base.plusDays(1)
            token=="모레" -> date=base.plusDays(2)
            token.matches(Regex("(?:[01]?[0-9]|2[0-3]):[0-5][0-9]")) -> due=token.padStart(5,'0')
            else -> date=runCatching { LocalDate.parse(token) }.getOrNull() ?: break
        }
        words.removeAt(0)
    }
    return QuickTask(words.joinToString(" "), date.toString(),due,priority)
}
