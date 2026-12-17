package com.jungur1.todobriefing.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.foundation.border
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jungur1.todobriefing.domain.TodoCalendarDay
import com.jungur1.todobriefing.domain.categoryName
import com.jungur1.todobriefing.domain.todoMonth
import com.jungur1.todobriefing.domain.TodoIndex
import com.jungur1.todobriefing.ui.theme.TimeGlassPalette
import java.time.LocalDate
import java.time.YearMonth

@Composable
internal fun TodoMonthGrid(
    plan:com.jungur1.todobriefing.model.PlannerPrefs,
    order: List<String>,
    selectedDate: LocalDate,
    summary: org.json.JSONObject?,
    today: LocalDate,
    index: TodoIndex,
    palette: TimeGlassPalette,
    onSelect: (LocalDate) -> Unit
) {
    val notes = writtenDays()
    val month = YearMonth.from(selectedDate)
    val rank = remember(order) { order.withIndex().associate { it.value to it.index } }
    val localDays = remember(month, today, index, rank) { todoMonth(month, today, index, rank) }
    val days = remember(localDays, summary, rank) {
        localDays.map { local ->
            val key = local.date.toString()
            if (summary == null ||
                kotlin.math.abs(local.date.toEpochDay() - today.toEpochDay()) <= 7) local
            else {
                val day = summary.optJSONObject(key)
                val groups = day?.optJSONObject("categories")
                val counts = groups?.keys()?.asSequence()?.associateWith {
                    groups.getJSONObject(it).getInt("total")
                }.orEmpty()
                local.copy(remaining = day?.optInt("remaining") ?: 0, categories = com.jungur1.todobriefing.domain.orderedCounts(counts, rank))
            }
        }
    }
    val colors = remember(index, summary, plan.colors) {
        val result = mutableMapOf<String, Color>()
        summary?.keys()?.forEach { key ->
            val groups = summary.getJSONObject(key).getJSONObject("categories")
            groups.keys().forEach { name ->
                val index = groups.getJSONObject(name).optInt("color", -1)
                result[name] = listTints.getOrNull(index) ?: listTints[name.hashCode() and 7]
            }
        }
        index.categories.values.associateTo(result) { it.categoryName to it.tint() }
    }
    val offset = (days.first().date.dayOfWeek.value + if(plan.monday) 6 else 0) % 7
    val chosenWeek = (selectedDate.dayOfMonth - 1 + offset) / 7
    val jump = if(plan.week) "주" else "달"
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
        .background(palette.solidFallbackFill).padding(horizontal=6.dp,vertical=10.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            IconButton({ onSelect(if(plan.week) selectedDate.minusWeeks(1) else selectedDate.minusMonths(1)) }) {
                Icon(Icons.Rounded.ChevronLeft,"이전 $jump",tint=palette.textPrimary)
            }
            Text("${month.year}년 ${month.monthValue}월",Modifier.weight(1f),
                textAlign=TextAlign.Center,color=palette.textPrimary,fontWeight=FontWeight.Bold,fontSize=20.sp)
            IconButton({ onSelect(if(plan.week) selectedDate.plusWeeks(1) else selectedDate.plusMonths(1)) }) {
                Icon(Icons.Rounded.ChevronRight,"다음 $jump",tint=palette.textPrimary)
            }
        }
        Row(Modifier.fillMaxWidth().padding(bottom=6.dp)) {
            (if(plan.monday) "월화수목금토일" else "일월화수목금토").forEach {
                Text(it.toString(),Modifier.weight(1f),textAlign=TextAlign.Center,fontSize=12.sp,
                    color=when(it) { '일' -> palette.danger; '토' -> palette.accent; else -> palette.textSecondary })
            }
        }
        repeat((offset + days.size + 6) / 7) { week ->
            if(plan.week && week!=chosenWeek) return@repeat
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { column ->
                    val position = week * 7 + column - offset
                    val day = if (position == selectedDate.dayOfMonth - 1) localDays[position] else days.getOrNull(position)
                    if (day == null) Spacer(Modifier.weight(1f))
                    else DayCell(plan, day, day.date == selectedDate, day.date.toString() in notes, palette, colors, Modifier.weight(1f)) {
                        onSelect(day.date)
                    }
                }
            }
        }
        val chosen = localDays[selectedDate.dayOfMonth - 1]
        val completed = (chosen.total - chosen.remaining).coerceAtLeast(0)
        androidx.compose.material3.HorizontalDivider(Modifier.padding(horizontal=10.dp,vertical=10.dp),
            color=palette.textSecondary.copy(alpha=.14f))
        Row(Modifier.fillMaxWidth().padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically) {
            Text("${selectedDate.dayOfMonth}일 ${"월화수목금토일"[selectedDate.dayOfWeek.value-1]}요일",
                Modifier.weight(1f),color=palette.textPrimary,fontWeight=FontWeight.Bold)
            Text(when {
                chosen.total==0 -> "할 일 없음"
                selectedDate>today -> "예정 ${chosen.total}개"
                else -> "$completed / ${chosen.total} 완료"
            },color=palette.accent,fontSize=13.sp,fontWeight=FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun DayCell(
    plan:com.jungur1.todobriefing.model.PlannerPrefs,
    day: TodoCalendarDay,
    isSelected: Boolean,
    hasNote: Boolean,
    palette: TimeGlassPalette,
    colors: Map<String, Color>,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val isToday = day.date == day.today
    val c=plan.calendar
    val label=c.label(day.date.toEpochDay()-day.today.toEpochDay(),day.total,day.remaining,plan.percent)
    val accent=when(day.date.dayOfWeek.value) { 6 -> c.sat; 7 -> c.sun; else -> "default" }
    val ink=if(isSelected) choiceTextColor(palette.accent) else when(accent) {
        "red" -> palette.danger
        "blue" -> if(palette.isDark) Color(0xFF90C9FF) else Color(0xFF2457AD)
        "accent" -> palette.accent
        else -> palette.textPrimary
    }
    Column(modifier.padding(horizontal=1.dp,vertical=2.dp).clip(RoundedCornerShape(15.dp))
        .background(if(isSelected) palette.accent else if(isToday && c.today!="line") palette.accentSoft else Color.Transparent)
        .then(if(isToday && !isSelected && c.today=="border") Modifier.border(1.dp,palette.accent,RoundedCornerShape(15.dp)) else Modifier)
        .clickable(role=Role.Button,onClickLabel="할 일 보기",onClick=onClick)
        .clearAndSetSemantics {
            contentDescription=day.description + (if(hasNote && c.note!="hide") ", 일기 있음" else "") +
                day.categories.entries.joinToString("") { ", ${it.key} ${it.value}개" }
            selected=isSelected
        }.heightIn(min=c.height.dp).padding(vertical=if(c.height<50) 1.dp else 4.dp),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
        Box(contentAlignment=Alignment.Center) {
            Text(day.date.dayOfMonth.toString(),fontSize=14.sp,lineHeight=18.sp,
                fontWeight=if(isSelected || isToday) FontWeight.Bold else FontWeight.Medium,color=ink)
            if(isToday && c.today=="line") Spacer(Modifier.align(Alignment.BottomCenter).width(14.dp).height(2.dp).background(if(isSelected) ink else palette.accent))
            if(hasNote && c.note=="book") Text("📖",Modifier.align(Alignment.TopEnd).offset(x=8.dp,y=(-3).dp),fontSize=8.sp,lineHeight=9.sp)
            if(hasNote && c.note=="dot") Spacer(Modifier.align(Alignment.TopEnd).offset(x=5.dp).size(4.dp).background(ink,CircleShape))
        }
        Box(Modifier.fillMaxWidth().height(23.dp),contentAlignment=Alignment.Center) {
            if(label!=null) {
                if(label.isNotEmpty()) BasicText(label,modifier=if(c.mark=="ring") Modifier.widthIn(max=17.dp).height(15.dp) else Modifier.padding(bottom=6.dp).height(16.dp),maxLines=1,
                    style=TextStyle(color=if(isSelected) ink else if(label=="✓") palette.success else palette.textSecondary,
                        fontWeight=FontWeight.SemiBold,textAlign=TextAlign.Center),
                    autoSize=TextAutoSize.StepBased(minFontSize=6.sp,maxFontSize=11.sp))
                val entries=day.categories.entries.sortedByDescending { it.value }.take(4)
                if(c.mark=="ring") {
                    androidx.compose.foundation.Canvas(Modifier.size(21.dp)) {
                        var start=-90f
                        val sum=entries.sumOf { it.value }.coerceAtLeast(1)
                        entries.forEach { (name,n) ->
                            val arc=360f*n/sum
                            drawArc(colors[name] ?: palette.accent,start,arc,false,
                                style=androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                            start+=arc
                        }
                    }
                } else Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth(.78f).height(4.dp).clip(CircleShape),
                    horizontalArrangement=Arrangement.spacedBy(1.dp,Alignment.CenterHorizontally)) {
                    entries.forEach { (name,n) ->
                        val shape=if(c.mark=="dot") Modifier.size(4.dp).clip(CircleShape)
                            else Modifier.weight(n.coerceAtLeast(1).toFloat()).fillMaxHeight()
                        Spacer(shape.background(colors[name] ?: palette.accent))
                    }
                }
            }
        }
    }
}
