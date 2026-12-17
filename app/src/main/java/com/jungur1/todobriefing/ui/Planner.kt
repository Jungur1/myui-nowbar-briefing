package com.jungur1.todobriefing.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.jungur1.todobriefing.model.*
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.delay

private fun today() = LocalDate.now(ZoneId.of("Asia/Seoul"))
internal fun validPlan(t:BriefingTodo) = t.date == null || t.date == "backlog" ||
    runCatching { LocalDate.parse(t.date) }.isSuccess

internal fun summaryTitle(t:BriefingTodo) = with(t.details) {
    listOf(emoji,t.title,if(t.isDone) "" else status,
        if(steps.isEmpty()) "" else "${steps.count { it.checked }}/${steps.size}",
        if(started>0) "⏱" else "").filter { it.isNotBlank() }.joinToString("  ")
}

@Composable
internal fun Choices(labels:List<String>, selected:(String)->Boolean, choose:(String)->Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        labels.forEach { s -> FilterChip(selected(s),{ choose(s) },{ Text(s) }) }
    }
}

@Composable
internal fun TaskFields(t:BriefingTodo, showElapsed:Boolean, change:(BriefingTodo)->Unit) {
    val d=t.details
    fun update(v:TaskDetails) = change(t.copy(details=v))
    OutlinedTextField(t.memo.orEmpty(),{ if(it.length<=2000) change(t.copy(memo=it)) },
        Modifier.fillMaxWidth(), label={ Text("메모") })
    Choices(listOf("없음","🌱","🔥","📚","💪","✨","💼"),{ it==d.emoji }) {
        update(d.copy(emoji=if(it=="없음") "" else it))
    }
    Choices(listOf("미시작","진행 중","일부 완료","완료하지 못함"),{ it==d.status.ifEmpty{"미시작"} }) {
        update(d.copy(status=if(it=="미시작") "" else it))
    }
    val day=today()
    if(d.rule!=null) {
        Text("${d.rule.cadence.label} · ${d.rule.start} ~ ${d.rule.end}")
        TextButton({change(t.copy(isDailyRoutine=false, details=d.copy(rule=null)))}) { Text("반복 해제 후 날짜 편집") }
    } else {
    Choices(listOf("오늘","내일","백로그"),{ false }) {
        change(t.copy(date=when(it) { "백로그"->"backlog"; "내일"->day.plusDays(1).toString(); else->day.toString() }))
    }
    if(t.date!="backlog") OutlinedTextField(t.date ?: day.toString(),{ change(t.copy(date=it)) },
        label={ Text("날짜 · YYYY-MM-DD") },isError=!validPlan(t))
    else Text("날짜 없는 백로그")
    val mode=when { !t.isDailyRoutine->"한 번"; d.monthDay>0->"매월"; d.weekdays.isNotEmpty()->"매주"; else->"매일" }
    Choices(listOf("한 번","매일","매주","매월"),{ it==mode }) {
        change(t.copy(isDailyRoutine=it!="한 번", details=d.copy(skip="",
            weekdays=if(it=="매주") setOf(day.dayOfWeek.value) else emptySet(),
            monthDay=if(it=="매월") day.dayOfMonth else 0)))
    }
    if(mode=="매주") {
        val names="월화수목금토일".map { it.toString() }
        Choices(names,{ names.indexOf(it)+1 in d.weekdays }) {
            val n=names.indexOf(it)+1
            val days=if(n in d.weekdays) d.weekdays-n else d.weekdays+n
            if(days.isNotEmpty()) update(d.copy(weekdays=days))
        }
    }
    if(mode=="매월") Choices((1..31).map { "$it" },{ it.toInt()==d.monthDay }) {
        update(d.copy(monthDay=it.toInt()))
    }
    if(t.isDailyRoutine && t.date!="backlog" && validPlan(t)) {
        val next=generateSequence(maxOf(day,t.date?.let { LocalDate.parse(it) } ?: day)){ it.plusDays(1) }
            .first { d.copy(skip="").matches(it.toString()) }.toString()
        TextButton({ update(d.copy(skip=if(d.skip==next) "" else next)) }) {
            Text(if(d.skip==next) "$next 건너뛰기 취소" else "$next 회차만 건너뛰기")
        }
    }
    }
    if(showElapsed || d.started>0) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(d.started) { while(d.started>0) { now=System.currentTimeMillis(); delay(1000) } }
    val seconds=d.duration(now)/1000
    TextButton({
        now=System.currentTimeMillis()
        update(if(d.started==0L) d.copy(started=now) else d.copy(elapsed=d.duration(now),started=0))
    }) { Text("⏱ ${seconds/60}분 ${seconds%60}초 · "+if(d.started==0L) "시작 후 저장" else "정지 후 저장") }
    }
    Text("하위 작업 · ≡ 끌어서 정렬")
    val latest by rememberUpdatedState(d)
    val save by rememberUpdatedState(change)
    val current by rememberUpdatedState(t)
    d.steps.forEachIndexed { i,s ->
        Row(Modifier.height(56.dp)) {
            Checkbox(s.checked,{ checked -> update(d.copy(steps=d.steps.toMutableList().apply { set(i,s.copy(checked=checked)) })) })
            Text(s.label,Modifier.weight(1f).padding(top=12.dp),maxLines=2)
            TextButton({ update(d.copy(steps=d.steps.toMutableList().apply { removeAt(i) })) }) { Text("빼기") }
            Text("≡",Modifier.pointerInput(i) {
                var offset=0f
                var pos=i
                detectVerticalDragGestures(onDragStart={ pos=i; offset=0f }) { event,dy ->
                    event.consume()
                    offset+=dy
                    val delta=(offset/56.dp.toPx()).toInt()
                    val list=latest.steps.toMutableList()
                    val dest=(pos+delta).coerceIn(list.indices)
                    if(dest!=pos) {
                        list.add(dest,list.removeAt(pos))
                        offset-=(dest-pos)*56.dp.toPx()
                        pos=dest
                        save(current.copy(details=latest.copy(steps=list)))
                    }
                }
            }.padding(14.dp))
        }
    }
    var label by remember { mutableStateOf("") }
    OutlinedTextField(label,{ label=it },label={ Text("새 하위 작업") },trailingIcon={
        TextButton({ update(d.copy(steps=d.steps+Step(label.trim()))); label="" },enabled=label.isNotBlank()) { Text("추가") }
    })
}

@Composable
internal fun Planner(selected:String, showPhotos:Boolean,scheduled:List<BriefingTodo>,tasks:List<BriefingTodo>,edit:(BriefingTodo)->Unit) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        TextButton({ open=!open }) { Text("백로그 · 예정 및 반복 ${scheduled.size}  /  일기") }
        if(!open) return@Column
        scheduled.sortedBy { it.date }.forEach { t ->
            TextButton({ edit(t) }) { Text("● ", color = t.tint()); Text((if(t.date=="backlog") "백로그" else t.date.orEmpty())+"  "+summaryTitle(t)) }
        }
        var day by remember(selected) { mutableStateOf(LocalDate.parse(selected)) }
        Journal(day,showPhotos,tasks) {day=it}
    }
}

@Composable
internal fun Journal(date:LocalDate,showPhotos:Boolean,tasks:List<BriefingTodo>,change:(LocalDate)->Unit) {
    ScreenGate("journal") { JournalBody(date,showPhotos,tasks,change) }
}

@Composable
private fun JournalBody(date:LocalDate,showPhotos:Boolean,tasks:List<BriefingTodo>,change:(LocalDate)->Unit) {
    Column {
        val context=LocalContext.current
        val prefs=remember { context.getSharedPreferences("journal",0) }
        Row {
            TextButton({ change(date.minusDays(1)) }) { Text("이전") }
            DayButton(date.toString()) { change(LocalDate.parse(it)) }
            TextButton({ change(date.plusDays(1)) }) { Text("다음") }
        }
        key(date) {
            var note by remember { mutableStateOf(prefs.getString("$date","").orEmpty()) }
            DisposableEffect(date) {
                val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { p,k ->
                    if (k == date.toString()) note=p.getString(k,"").orEmpty()
                }
                prefs.registerOnSharedPreferenceChangeListener(listener)
                onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
            }
            fun record(s:String) { note=s; prefs.edit().putString("$date",s).apply() }
            Choices(listOf("😄","🙂","😐","😢","😤"),{ false }) { record(note+it) }
            OutlinedTextField(note,{ record(it) },Modifier.fillMaxWidth(),label={ Text("일기 · 자동 저장") })
            if(showPhotos) {
                val old=prefs.getString("photo$date",null)
                var photos by remember { mutableStateOf(prefs.getStringSet("photos$date",setOfNotNull(old)).orEmpty().toList()) }
                val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
                    val ok=uris.distinct().filterNot{it.toString() in photos}.take(10-photos.size).filter { uri ->
                        runCatching { context.contentResolver.takePersistableUriPermission(uri,android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }.isSuccess
                    }
                    photos=photos+ok.map { it.toString() }
                    prefs.edit().putStringSet("photos$date",photos.toSet()).apply()
                }
                TextButton({picker.launch(arrayOf("image/*"))},enabled=photos.size<10){ Text("기기 사진 연결 ${photos.size}/10") }
                photos.forEachIndexed { i,uri ->
                    Row {
                        TextButton({runCatching {
                            context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW)
                                .setDataAndType(android.net.Uri.parse(uri),"image/*")
                                .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION))
                        }.onFailure{android.widget.Toast.makeText(context,"사진을 다시 연결하세요",0).show()} }){Text("사진 ${i+1} 보기")}
                        TextButton({photos=photos-uri;prefs.edit().putStringSet("photos$date",photos.toSet()).apply()}){Text("연결 해제")}
                    }
                }
            }
            if(date==today()) TextButton({
                val done=tasks.filter { it.isDone }.joinToString { it.title }
                val next=tasks.filterNot { it.isDone }.maxByOrNull { it.isPriority.compareTo(false)*10000+it.details.steps.count { s->s.checked } }
                record(listOfNotNull(note,done.takeIf { it.isNotEmpty() }?.let { "오늘 마친 일은 $it." },
                    next?.let { "다음에는 ${it.title}부터 이어가자." }).joinToString("\n").trim())
            }) { Text("오늘 기록으로 초안 덧붙이기") }
        }
    }
}
