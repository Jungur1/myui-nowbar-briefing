package com.jungur1.todobriefing.ui

import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jungur1.todobriefing.domain.periodSummary
import com.jungur1.todobriefing.model.BriefingTodo
import com.jungur1.todobriefing.model.DailyCompletionRecord
import com.jungur1.todobriefing.ui.theme.TimeGlassPalette
import java.time.LocalDate

internal enum class DayTab(val title:String) { HOME("오늘"), CALENDAR("달력"), LOG("기록") }

@Composable
internal fun DayNavigation(c:com.jungur1.todobriefing.model.Controls, p:TimeGlassPalette, tab:DayTab, select:(DayTab)->Unit, add:()->Unit) {
    Surface(color=p.solidFallbackFill, shape=RoundedCornerShape(30.dp),
        modifier=Modifier.padding(horizontal=14.dp, vertical=6.dp),shadowElevation=4.dp) {
        Row(Modifier.fillMaxWidth().padding(6.dp).selectableGroup(),
            verticalAlignment=Alignment.CenterVertically) {
            @Composable fun AddButton() {
                IconButton(onClick=add,modifier=Modifier.size(50.dp).background(p.accent,CircleShape)) {
                    Icon(Icons.Rounded.Add,"할 일 추가",tint=choiceTextColor(p.accent))
                }
            }
            if(c.leftHand) AddButton()
            c.tabs.mapNotNull { key -> DayTab.entries.find { it.name == key } }.forEach { dest ->
                val active=dest==tab
                val ink=if(active) p.accent else p.textSecondary
                Column(Modifier.weight(1f).clip(RoundedCornerShape(23.dp))
                    .background(if(active) p.accentSoft else Color.Transparent)
                    .selectable(active,role=Role.Tab,onClick={select(dest)})
                    .heightIn(min=50.dp).padding(vertical=4.dp),
                    verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally) {
                    Icon(when(dest) {
                        DayTab.HOME -> Icons.Rounded.Home
                        DayTab.CALENDAR -> Icons.Rounded.CalendarMonth
                        DayTab.LOG -> Icons.Rounded.AutoStories
                    },null,tint=ink,modifier=Modifier.size(21.dp))
                    Text(dest.title,color=ink,fontSize=12.sp,lineHeight=17.sp,
                        fontWeight=if(active) FontWeight.Bold else FontWeight.Medium)
                }
            }
            if(!c.leftHand) AddButton()
        }
    }
}

@Composable
internal fun writtenDays():Set<String> {
    val prefs=LocalContext.current.getSharedPreferences("journal",0)
    fun load()=prefs.all.filter { (key, value) ->
        key.length==10 && value is String && value.isNotBlank()
    }.keys.toSet()
    var days by remember(prefs) { mutableStateOf(load()) }
    DisposableEffect(prefs) {
        val listener=SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if(key==null) days=load()
            else if(key.length==10) days=if(prefs.getString(key,null).isNullOrBlank()) days-key else days+key
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {prefs.unregisterOnSharedPreferenceChangeListener(listener)}
    }
    return days
}

@Composable
internal fun ReportBars(today:LocalDate,tasks:List<BriefingTodo>,history:List<DailyCompletionRecord>,p:TimeGlassPalette) {
    val week=today.minusDays(today.dayOfWeek.value-1L)
    listOf("이번 주" to week,"이번 달" to today.withDayOfMonth(1)).forEach { (label,start) ->
        val record=periodSummary(history,today,tasks,start)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            Text(label,color=p.textPrimary,fontWeight=FontWeight.Bold)
            Text("${record.completedCount} / ${record.totalCount}  ·  ${record.completionPercent}%",color=p.accent)
        }
        LinearProgressIndicator(progress={record.completionPercent/100f},color=p.accent,trackColor=p.accentSoft,
            modifier=Modifier.padding(top=6.dp,bottom=14.dp).fillMaxWidth().height(8.dp).clip(CircleShape))
    }
    Text("오늘까지 이 기기에 기록된 할 일 기준",color=p.textSecondary,fontSize=12.sp)
}
