package com.jungur1.todobriefing.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jungur1.todobriefing.sync.BackupDownloads
import com.jungur1.todobriefing.sync.TodoBackup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

@Composable
internal fun TodoBackupControls(base: String, token: String, syncing: Boolean, color: Color, sync: () -> Unit) {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf<Pair<ByteArray, String>?>(null) }
    var dateInput by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableStateOf<ByteArray?>(null) }

    fun runTransfer(operation: () -> Pair<String, ByteArray?>, after: () -> Unit = {}) {
        retry = null
        busy = true
        scope.launch {
            try {
                val (result, file) = withContext(Dispatchers.IO) { operation() }
                if (file == null) message = result else preview = file to result
                after()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: BackupDownloads.SaveFailure) {
                message = error.reason
                retry = error.bytes
            } catch (error: Exception) {
                message = (error as? TodoBackup.Failure)?.reason ?: "서버 연결과 파일 접근 권한을 확인해 주세요."
            } finally {
                busy = false
            }
        }
    }

    val saveAs = rememberLauncherForActivityResult(CreateDocument(BackupDownloads.MIME)) { uri ->
        val bytes = retry
        when {
            uri == null -> retry = null
            bytes == null -> message = "백업을 다시 내보내 주세요."
            else -> runTransfer({
                "백업 저장 완료\n${BackupDownloads.saveAs(resolver, uri, bytes)}" to null
            })
        }
    }
    val open = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) runTransfer({
            val bytes = checkNotNull(resolver.openInputStream(uri)).use { TodoBackup.read(it) }
            val result = TodoBackup.request(base, token, bytes)
            TodoBackup.summary(result, false) to bytes
        })
    }
    val enabled = !busy && !syncing && token.isNotBlank()
    Column(Modifier.fillMaxWidth().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("서버 백업", fontSize = 14.sp, color = color)
        Text("동기화된 할 일과 일기가 ${BackupDownloads.folder} 폴더에 평문으로 저장됩니다. 파일을 공유하지 마세요. 가져오면 저장된 서버로 파일을 보내 추가할 항목을 먼저 확인합니다.",
            fontSize = 12.sp, lineHeight = 17.sp, color = color)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                runTransfer({
                    val bytes = TodoBackup.request(base, token)
                    "백업 저장 완료\n${BackupDownloads.save(resolver, bytes)}" to null
                })
            }, enabled = enabled) {
                Text("JSON 내보내기", fontSize = 12.sp)
            }
            OutlinedButton(onClick = { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, enabled = enabled) {
                Text("가져오기", fontSize = 12.sp)
            }
        }
        TextButton(enabled = enabled, onClick = {
            dateInput = LocalDate.now(ZoneId.of("Asia/Seoul")).minusDays(1).toString()
        }) { Text("날짜별 자동 백업에서 복원", fontSize = 12.sp) }
        if (busy || message.isNotBlank()) Text(if (busy) "백업 처리 중…" else message, color = color, fontSize = 12.sp)
        if (retry != null) {
            TextButton(enabled = enabled, onClick = {
                try {
                    saveAs.launch(BackupDownloads.fileName())
                } catch (_: android.content.ActivityNotFoundException) {
                    message = "저장 위치를 선택할 파일 앱이 없습니다."
                    retry = null
                }
            }) { Text("다른 위치에 저장") }
        }
    }
    dateInput?.let { input ->
        val day = runCatching { LocalDate.parse(input) }.getOrNull()
        AlertDialog(
            onDismissRequest = { dateInput = null },
            title = { Text("자동 백업 선택") },
            text = {
                OutlinedTextField(value = input, onValueChange = { dateInput = it.take(10) },
                    label = { Text("서울 날짜 (YYYY-MM-DD)") }, singleLine = true,
                    supportingText = { Text("매일 오전 3시 15분에 백업하며 30일간 보관합니다.") })
            },
            confirmButton = {
                TextButton(enabled = enabled && day != null, onClick = {
                    dateInput = null
                    runTransfer({
                        val bytes = TodoBackup.request(base, token, day = checkNotNull(day))
                        TodoBackup.summary(TodoBackup.request(base, token, bytes), false) to bytes
                    })
                }) { Text("미리보기") }
            },
            dismissButton = { TextButton(onClick = { dateInput = null }) { Text("취소") } }
        )
    }
    preview?.let { (bytes, counts) ->
        AlertDialog(
            onDismissRequest = { preview = null },
            title = { Text("서버에 추가할 항목") },
            text = { Text("$counts\n\n기존 항목은 덮어쓰지 않으며 삭제된 할 일은 복원하지 않습니다.") },
            confirmButton = {
                TextButton(enabled = enabled, onClick = {
                    preview = null
                    runTransfer({
                        val result = TodoBackup.request(base, token, bytes, apply = true)
                        "가져오기 완료\n" + TodoBackup.summary(result, true) to null
                    }, sync)
                }) { Text("추가하기") }
            },
            dismissButton = { TextButton(onClick = { preview = null }) { Text("취소") } }
        )
    }
}
