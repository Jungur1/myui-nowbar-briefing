package com.jungur1.todobriefing.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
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
    val colors = remember(index, summary) {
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
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth()) {
            (if(plan.monday) "월화수목금토일" else "일월화수목금토").forEach {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(it.toString(), fontSize = 12.sp, color = palette.textSecondary)
                }
            }
        }
        repeat((offset + days.size + 6) / 7) { week ->
            if(plan.week && week!=chosenWeek) return@repeat
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { column ->
                    val position = week * 7 + column - offset
                    val day = if (position == selectedDate.dayOfMonth - 1) localDays[position] else days.getOrNull(position)
                    if (day == null) Spacer(Modifier.weight(1f))
                    else DayCell(plan.percent, day, day.date == selectedDate, day.date.toString() in notes, palette, colors, Modifier.weight(1f)) {
                        onSelect(day.date)
                    }
                }
            }
        }
        Text(
            "날짜 옆 점은 일기, ✓는 모두 완료, 원은 지난날 전체 할 일의 목록별 비율이에요.\n숫자는 오늘까지 남은 개수, 내일부터 예정 개수예요.",
            color = palette.textSecondary, fontSize = 12.sp, lineHeight = 17.sp
        )
        if (plan.week) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            androidx.compose.material3.TextButton({ onSelect(selectedDate.minusWeeks(1)) }) { Text("이전 주") }
            androidx.compose.material3.TextButton({ onSelect(selectedDate.plusWeeks(1)) }) { Text("다음 주") }
        }
        val chosen = days[selectedDate.dayOfMonth - 1]
        if (chosen.total > 0) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${selectedDate.dayOfMonth}일 · 전체 ${chosen.total}개", color = palette.textPrimary,
                    fontSize = 13.sp, fontWeight = FontWeight.Bold)
                chosen.categories.forEach { (name, count) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.size(9.dp).background((colors[name] ?: palette.accent), CircleShape))
                        Text("$name ${count}개", modifier = Modifier.padding(start = 4.dp),
                            fontSize = 13.sp, color = palette.textPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    percent:Boolean,
    day: TodoCalendarDay,
    isSelected: Boolean,
    hasNote: Boolean,
    palette: TimeGlassPalette,
    colors: Map<String, Color>,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val isToday = day.date == day.today
    Column(
        modifier.clip(RoundedCornerShape(14.dp))
            .background(if (isSelected) palette.accentSoft else Color.Transparent)
            .clickable(role = Role.Button, onClickLabel = "할 일 보기", onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = day.description + if(hasNote) ", 일기 있음" else ""
                selected = isSelected
            }
            .padding(vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            day.date.dayOfMonth.toString() + if(hasNote) "·" else "", fontSize = 14.sp, lineHeight = 18.sp,
            color = if (isToday) palette.accent else palette.textPrimary,
            fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Normal
        )
        Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
            if (day.showRing) {
                Canvas(Modifier.matchParentSize()) {
                    val width = 3.5.dp.toPx()
                    val diameter = size.minDimension - width
                    var start = -90f
                    day.categories.forEach { (name, count) ->
                        val sweep = 360f * count / day.total
                        drawArc(
                            color = (colors[name] ?: palette.accent).copy(alpha = 0.72f),
                            startAngle = start, sweepAngle = sweep, useCenter = false,
                            topLeft = Offset(center.x - diameter / 2, center.y - diameter / 2),
                            size = Size(diameter, diameter), style = Stroke(width)
                        )
                        start += sweep
                    }
                }
            }
            if (day.showCheck) Text("✓", color = palette.accent, fontWeight = FontWeight.Bold)
            else BasicText(
                if(percent && day.date<=day.today && day.total>0) "${(day.total-day.remaining)*100/day.total}%" else day.count.toString(), modifier = Modifier.padding(if (day.showRing) 5.dp else 1.dp),
                style = TextStyle(
                    color = if (day.total == 0) palette.textSecondary else palette.textPrimary,
                    fontWeight = if (day.total == 0) FontWeight.Normal else FontWeight.Bold
                ),
                autoSize = TextAutoSize.StepBased(minFontSize = 7.sp, maxFontSize = 13.sp),
                maxLines = 1
            )
        }
    }
}
