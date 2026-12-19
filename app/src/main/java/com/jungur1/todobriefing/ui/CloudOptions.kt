package com.jungur1.todobriefing.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.jungur1.todobriefing.model.*
import com.jungur1.todobriefing.sync.*
import com.jungur1.todobriefing.ui.theme.TimeGlassPalette
import kotlinx.coroutines.*

@Composable
internal fun CloudOptions(group: SettingGroup, s:BriefingSettings,p:TimeGlassPalette,update:((BriefingSettings)->BriefingSettings)->Unit) {
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    var server by remember(s.todoServerUrl,s.todoServerEnabled) { mutableStateOf<RemoteProfile?>(null) }
    var pending by remember { mutableStateOf<PortableProfile?>(null) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var cadence by remember { mutableIntStateOf(1) }
    var retention by remember { mutableIntStateOf(30) }
    val local=PortableProfile.from(s)
    fun connect(push:RemoteProfile?=null) {
        if (busy || s.offline) return
        busy=true
        scope.launch {
            try {
                val result=profileRequest(s.todoServerUrl,BriefingSyncSecretStore(ctx).getTodoServerToken(),push)
                server=result
                cadence=result.cadence
                retention=result.retention
                message=when {
                    result.conflict -> "다른 기기에서 먼저 저장했습니다. 최신 설정을 비교한 뒤 다시 선택하세요."
                    push!=null -> "서버에 저장했습니다."
                    result.profile==null -> "연결 성공 · 아직 서버 설정이 없습니다."
                    else -> "연결 성공 · 서버 설정을 불러왔습니다."
                }
            } catch(e:Exception) { message="설정을 동기화하지 못했습니다. 앱 토큰과 연결을 확인하세요." }
            finally { busy=false }
        }
    }
    val write=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if(uri!=null) scope.launch {
            message=runCatching {
                withContext(Dispatchers.IO) { requireNotNull(ctx.contentResolver.openOutputStream(uri,"wt")).use { it.write(local.encode().toByteArray()) } }
                "파일을 저장했습니다."
            }.getOrDefault("파일 저장 실패")
        }
    }
    val read=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    requireNotNull(ctx.contentResolver.openInputStream(uri)).use {
                        PortableProfile.decode(String(it.readNBytes(8193),Charsets.UTF_8))
                    }
                }
            }.onSuccess { pending=it }.onFailure { message="지원하지 않거나 손상된 설정 파일입니다." }
        }
    }
    if (group == SettingGroup.SYNC) {
        ToggleRow("투두·브리핑 오프라인","새 투두 서버 및 브리핑 동기화를 중지합니다. 날씨와 앱 업데이트에는 적용되지 않습니다.",s.offline,p) { v -> update { it.copy(offline=v) } }
        StyleOptions("백그라운드 갱신 간격",s.interval,listOf(15,30,60,180).map { it to "${it}분" }) { v -> update { it.copy(interval=v) } }
        Text("앱 열기·할 일 변경·알람에 따른 갱신은 별도입니다.")
        Spacer(Modifier.height(12.dp))
        Text(if(s.todoServerEnabled) "투두 서버 연결 설정됨" else "투두 서버 미연결",color=p.accent)
        if(s.lastTodoServerSyncAt>0) Text("최근 성공 · "+java.text.SimpleDateFormat("M/d HH:mm",java.util.Locale.KOREA).format(java.util.Date(s.lastTodoServerSyncAt)))
        if(s.lastTodoServerSyncStatus.isNotBlank()) Text(s.lastTodoServerSyncStatus,color=if(s.lastTodoServerSyncFailed) p.danger else p.textSecondary)
        if(s.lastBriefingSyncStatus.isNotBlank()) Text("브리핑 · "+s.lastBriefingSyncStatus)
        return
    }
    Text("기기 간 설정 전송",color=p.accent)
    Text("테마·홈·달력 등 표시 옵션 18개만 수동 전송합니다. 인증 정보, 사진, 할 일, 일기, 잠금과 제스처는 포함하지 않습니다.")
    TextButton({write.launch("todo-briefing-settings.json")}) { Text("설정 파일 내보내기") }
    TextButton({read.launch(arrayOf("application/json","text/plain"))}) { Text("파일에서 설정 가져오기") }
    Button({ connect() },enabled=!busy && !s.offline && s.todoServerEnabled) { Text(if(busy) "확인 중…" else "연결 테스트 · 서버 설정 조회") }
    if(message.isNotEmpty()) Text(message)
    server?.let { remote ->
        Text("서버 버전 ${remote.revision} · "+if(remote.profile==local) "현재 설정과 동일" else "현재 설정과 다름")
        remote.profile?.let { profile ->
            TextButton({ pending=profile },enabled=!busy && profile!=local) { Text("서버 설정 미리보기 및 적용") }
        }
        StyleOptions("서버 데이터 자동 백업",cadence,listOf(1,3,7).map{ it to "${it}일마다" }) { cadence=it }
        StyleOptions("새 백업 보관 기간",retention,listOf(7,14,30,60).map{ it to "${it}일" }) { retention=it }
        Button({ confirm=true },enabled=!s.offline && !busy) { Text("현재 설정과 백업 정책 올리기") }
        if(confirm) AlertDialog(onDismissRequest={confirm=false},title={Text("서버 설정 변경")},
            text={Text("이 기기의 표시 설정으로 서버 버전 ${remote.revision}을 갱신합니다. 새 백업은 ${cadence}일마다 생성하고 ${retention}일 보관합니다.")},
            confirmButton={TextButton({confirm=false;connect(RemoteProfile(remote.revision,local,cadence,retention,false))}){Text("올리기")}},
            dismissButton={TextButton({confirm=false}){Text("취소")}})
    }
    pending?.let { profile ->
        val next=profile.applyTo(s)
        val old=org.json.JSONObject(local.encode())
        val new=org.json.JSONObject(profile.encode())
        val labels=mapOf("theme" to "테마","mode" to "밝기","compact" to "컴팩트","bottomTabs" to "하단 탭",
            "weather" to "날씨","scene" to "날씨 효과","reports" to "통계","accent" to "강조색","scale" to "글자",
            "radius" to "모서리","gap" to "간격","shadow" to "그림자","alpha" to "불투명도","motion" to "애니메이션",
            "week" to "주간","monday" to "월요일 시작","limit" to "항목 수","steps" to "하위 항목")
        val diff=labels.filterKeys { old.get(it)!=new.get(it) }.map { (key,name) -> "$name · ${old.get(key)} → ${new.get(key)}" }
        AlertDialog(onDismissRequest={pending=null},title={Text("적용 전 변경 사항")},
            text={androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max=320.dp)) {
                if(diff.isEmpty()) item { Text("현재 설정과 같습니다.") }
                items(diff.size) { Text(diff[it]) }
            }},
            confirmButton={TextButton({ update { profile.applyTo(it) };pending=null },enabled=next!=s){Text("적용")}},
            dismissButton={TextButton({pending=null}){Text("닫기")}})
    }
}
