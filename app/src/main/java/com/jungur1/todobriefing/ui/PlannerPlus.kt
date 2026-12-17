package com.jungur1.todobriefing.ui

import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.jungur1.todobriefing.domain.*
import com.jungur1.todobriefing.model.*
import com.jungur1.todobriefing.widget.TodoBriefingWidgetUpdater
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

internal fun milestones(context:Context):List<Milestone> = runCatching {
    val a=JSONArray(context.getSharedPreferences("milestones",0).getString("list","[]"))
    List(a.length()) { i -> a.getJSONObject(i).run {
        Milestone(getString("title"), LocalDate.parse(getString("date")), Anniversary.valueOf(getString("repeat")))
    }}
}.getOrDefault(emptyList())

@Composable
internal fun PlannerTools(settings:BriefingSettings, selected:String, today:LocalDate,
                          tasks:List<BriefingTodo>, all:List<BriefingTodo>, history:List<DailyCompletionRecord>,
                          add:(List<BriefingTodo>)->Unit, edit:(BriefingTodo)->Unit) {
    var tab by remember { mutableStateOf("") }
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val options=listOfNotNull("검색", "빠른 입력", if(settings.showSeries) "반복" else null,
        if(settings.showMilestones) "디데이" else null, if(settings.showReports) "통계" else null)
    Choices(options,{it==tab}) { tab=if(tab==it) "" else it }
    if(tab !in options) return
    Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement=Arrangement.spacedBy(6.dp)) {
        when(tab) {
            "검색" -> {
                var query by remember { mutableStateOf("") }
                var filter by remember { mutableStateOf("전체") }
                OutlinedTextField(query,{query=it},label={Text("제목 · 목록 · 메모 · 하위 작업")})
                Choices(listOf("전체","미완료","완료","중요","반복","보관함"),{it==filter}) {filter=it}
                val results=remember(all,query,filter) {
                    all.filter { t ->
                        val q=query.trim()
                        (t.title.contains(q,true) || t.memo.orEmpty().contains(q,true) ||
                         t.listName.orEmpty().contains(q,true) || t.details.steps.any { it.label.contains(q,true) }) &&
                        when(filter) {
                            "미완료" -> !t.isDone
                            "완료" -> t.isDone
                            "중요" -> t.isPriority
                            "반복" -> t.isDailyRoutine
                            "보관함" -> t.date=="backlog"
                            else -> true
                        }
                    }
                }
                var page by remember(query,filter,all) { mutableIntStateOf(0) }
                Text("기기 내 ${results.size}건")
                results.drop(page*10).take(10).forEach { t ->
                    TextButton({edit(t)}) { Text("${if(t.date=="backlog") "보관함" else t.date.orEmpty()}  ${t.title}") }
                }
                Row {
                    TextButton({page--},enabled=page>0){ Text("이전") }
                    TextButton({page++},enabled=(page+1)*10<results.size){ Text("다음") }
                }
            }
            "통계" -> {
                val week=today.minusDays(today.dayOfWeek.value-1L)
                for((label,start) in listOf("이번 주" to week,"이번 달" to today.withDayOfMonth(1))) {
                    val stat=periodSummary(history,today,tasks,start)
                    Text("$label   ${stat.completedCount} / ${stat.totalCount}   ·   ${stat.completionPercent}%")
                    LinearProgressIndicator(progress={stat.completionPercent/100f},modifier=Modifier.fillMaxWidth())
                }
                Text("이 기기에 남은 기록 기준 · 오늘 목록별 완료")
                tasks.groupBy { it.categoryName }.forEach { (name,list) -> Text("$name   ${list.count { it.isDone }} / ${list.size}") }
                val routines=tasks.filter { it.isDailyRoutine }
                Text("오늘 루틴   ${routines.count { it.isDone }} / ${routines.size}")
            }
            "디데이" -> {
                var items by remember { mutableStateOf(milestones(context)) }
                fun save(next:List<Milestone>) {
                    items=next
                    context.getSharedPreferences("milestones",0).edit().putString("list",JSONArray(next.map {
                        JSONObject().put("date",it.day.toString()).put("title",it.title).put("repeat",it.repeat.name)
                    }).toString()).apply()
                    scope.launch { TodoBriefingWidgetUpdater.updateAll(context) }
                }
                var title by remember { mutableStateOf("") }
                var date by remember(selected) { mutableStateOf(selected) }
                var repeat by remember { mutableStateOf(Anniversary.ONCE) }
                OutlinedTextField(title,{title=it.take(40)},label={Text("기념일 이름 · 이 기기에만 저장")})
                DayButton(date){date=it}
                Choices(Anniversary.entries.map { it.label },{it==repeat.label}) { label -> repeat=Anniversary.entries.first {it.label==label} }
                Button({ save((items+Milestone(title.trim(),LocalDate.parse(date),repeat)).distinct());title="" },enabled=title.isNotBlank()){Text("추가")}
                var confirm by remember { mutableStateOf<Milestone?>(null) }
                items.sortedBy { it.occurrence(today) }.forEach { item ->
                    Row {
                        Text("${item.badge(today)}  ${item.title}\n${item.occurrence(today)} · ${item.repeat.label}",Modifier.weight(1f))
                        TextButton({confirm=item}) {Text("삭제")}
                    }
                }
                confirm?.let { d -> AlertDialog(onDismissRequest={confirm=null},title={Text("${d.title} 삭제할까요?")},
                    confirmButton={TextButton({save(items-d);confirm=null}){Text("삭제")}},
                    dismissButton={TextButton({confirm=null}){Text("취소")}}) }
            }
            else -> key(tab,selected) { SeriesEntry(selected,tab=="반복",all,add) }
        }
    }
}

@Composable
private fun SeriesEntry(selected:String, recurring:Boolean, all:List<BriefingTodo>, add:(List<BriefingTodo>)->Unit) {
    var title by remember { mutableStateOf("") }
    var list by remember { mutableStateOf("") }
    var start by remember { mutableStateOf(selected) }
    var end by remember { mutableStateOf(LocalDate.parse(selected).plusYears(1).toString()) }
    var kind by remember { mutableStateOf(Cadence.INTERVAL) }
    var every by remember { mutableStateOf("2") }
    var manual by remember { mutableStateOf(false) }
    var days by remember(kind,start) { mutableStateOf(when(kind){
        Cadence.WEEKLY,Cadence.BIWEEKLY -> setOf(LocalDate.parse(start).dayOfWeek.value)
        Cadence.MONTHLY -> setOf(LocalDate.parse(start).dayOfMonth)
        else -> emptySet()
    }) }
    val rule=Series(LocalDate.parse(start),LocalDate.parse(end),kind,if(kind==Cadence.INTERVAL) every.toIntOrNull()?:0 else 1,days)
    val dates=remember(rule,recurring) { if(recurring) rule.dates() else listOf(rule.start) }
    var chosen by remember(rule) { mutableStateOf(setOf<LocalDate>()) }
    var message by remember { mutableStateOf("") }
    fun submit() {
        if(title.isBlank() || dates.isEmpty()) return
        val auto=recurring && !manual
        val targets=if(auto) listOf(rule.start) else if(recurring) chosen.sorted() else dates
        val rows=targets.map { d -> BriefingTodo(UUID.randomUUID().toString(),title.trim(),date=d.toString(),
            listName=list.ifBlank { null },listColor=all.firstOrNull {it.listName==list}?.listColor,
            isDailyRoutine=auto,details=TaskDetails(rule=if(auto) rule else null)) }
        if(rows.isEmpty()) return
        add(rows);message="등록 요청 · ${title.trim()} (${rows.size}건)";title=""
    }
    OutlinedTextField(title,{title=it.take(200)},Modifier.fillMaxWidth(),singleLine=true,label={Text(if(recurring)"루틴 이름" else "할 일 · Enter로 연속 추가")},
        keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(imeAction=androidx.compose.ui.text.input.ImeAction.Done),
        keyboardActions=androidx.compose.foundation.text.KeyboardActions(onDone={if(!recurring) submit()}))
    Choices(listOf("기본")+all.mapNotNull {it.listName}.distinct(),{it==list.ifEmpty{"기본"}}){list=if(it=="기본") "" else it}
    if(recurring) {
        Text("시작일과 종료일 포함 · 최대 3,660일")
        Row(Modifier.horizontalScroll(rememberScrollState())) { DayButton(start){start=it};DayButton(end){end=it} }
        Choices(Cadence.entries.map { it.label },{it==kind.label}) { label -> kind=Cadence.entries.first {it.label==label} }
        if(kind==Cadence.INTERVAL) OutlinedTextField(every,{every=it.filter(Char::isDigit).take(4)},label={Text("반복 간격 1~3660일")})
        if(kind in listOf(Cadence.WEEKLY,Cadence.BIWEEKLY,Cadence.MONTHLY)) {
            val labels=if(kind==Cadence.MONTHLY) (1..31).map{it.toString()} else "월화수목금토일".map {it.toString()}
            Choices(labels,{labels.indexOf(it)+1 in days}) { val n=labels.indexOf(it)+1; days=if(n in days) days-n else days+n }
        }
        Text(when(kind){
            Cadence.BIWEEKLY -> "시작일이 속한 월요일 기준 주부터 격주"
            Cadence.MONTHLY,Cadence.YEARLY -> "없는 날짜는 건너뜁니다."
            else -> "시작일 기준"
        })
        Text(if(dates.isEmpty()) "기간·간격·선택일을 확인하세요" else "총 ${dates.size}회 · "+dates.take(3).joinToString())
        Choices(listOf("자동 반복","회차 직접 선택"),{(it=="회차 직접 선택")==manual}) {manual=it=="회차 직접 선택"}
        if(manual) {
            Text("선택한 날에 개별 할 일로 저장 · 최대 100건")
            var page by remember(rule){mutableIntStateOf(0)}
            Choices(dates.drop(10*page).take(10).map {it.toString()},{LocalDate.parse(it) in chosen}) {
                val d=LocalDate.parse(it);chosen=if(d in chosen) chosen-d else if(chosen.size<100) chosen+d else chosen
            }
            Row { TextButton({page--},enabled=page>0){Text("이전")};TextButton({page++},enabled=10*(page+1)<dates.size){Text("다음")} }
        }
    }
    Button({submit()},enabled=title.isNotBlank()&&dates.isNotEmpty()&&(!manual||chosen.isNotEmpty())) {
        Text(if(!recurring) "$selected 추가" else if(manual) "${chosen.size}건 추가" else "반복 저장")
    }
    if(message.isNotEmpty()) Text(message)
}
