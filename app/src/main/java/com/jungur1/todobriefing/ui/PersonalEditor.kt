package com.jungur1.todobriefing.ui

import android.content.Intent
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.jungur1.todobriefing.model.*
import com.jungur1.todobriefing.ui.theme.TimeGlassPalette
import kotlinx.coroutines.*

@Composable
internal fun PhotoBackdrop(photo: String) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(null, photo) {
        value = null
        if (photo.startsWith("content://")) value = withContext(Dispatchers.IO) {
            runCatching {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, Uri.parse(photo))) { decoder, info, _ ->
                    decoder.setTargetSampleSize((maxOf(info.size.width, info.size.height) / 1500).coerceAtLeast(1))
                }.asImageBitmap()
            }.getOrNull()
        }
    }
    bitmap?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = .34f) }
}

@Composable
internal fun <T> StyleOptions(label: String, current: T, options: List<Pair<T,String>>, apply: (T) -> Unit) {
    Text(label, modifier = Modifier.padding(top = 10.dp))
    Choices(options.map { it.second }, { name -> options.any { it.first == current && it.second == name } }) { name ->
        apply(options.first { it.second == name }.first)
    }
}

@Composable
internal fun PersonalEditor(s: BriefingSettings, p: TimeGlassPalette, update: ((BriefingSettings) -> BriefingSettings) -> Unit) {
    val context = LocalContext.current
    val a = s.personal
    fun edit(f: (PersonalStyle) -> PersonalStyle) = update { it.copy(personal = f(it.personal)) }
    var section by rememberSaveable { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            edit { it.copy(photo = uri.toString(), backdrop = "photo") }
        }.onFailure { android.widget.Toast.makeText(context, "사진을 다시 선택하세요.", 0).show() }
    }
    for (name in listOf("색상과 카드", "글자와 간격", "배경과 움직임", "자동 전환", "내 테마와 프리셋")) {
        TextButton({ section = if (section == name) "" else name }, Modifier.fillMaxWidth()) {
            Text(name, Modifier.weight(1f), color = p.textPrimary)
            Text(if (section == name) "접기" else "열기")
        }
        if (section != name) continue
        when (name) {
            "색상과 카드" -> {
                StyleOptions("포인트 색상", a.accent, listOf("" to "기본", "087F75" to "민트", "5960D6" to "보라", "C54767" to "로즈", "B47200" to "앰버")) { v -> edit { it.copy(accent=v) } }
                var hex by remember(a.accent) { mutableStateOf(a.accent) }
                OutlinedTextField(hex, { hex=it.removePrefix("#").take(6) }, label={ Text("직접 입력 · RGB 6자리") }, singleLine=true)
                TextButton({ edit { it.copy(accent=hex) } }, enabled=hex.matches(Regex("[a-fA-F0-9]{6}"))) { Text("색상 적용 · 대비 자동 보정") }
                StyleOptions("카드 불투명도", a.alpha, listOf(0 to "기본",65 to "65%",80 to "80%",95 to "95%",100 to "100%")) { v -> edit { it.copy(alpha=v) } }
                StyleOptions("모서리", a.radius, listOf(-1 to "기본",0 to "직각",12 to "작게",22 to "보통",32 to "둥글게")) { v -> edit { it.copy(radius=v) } }
                StyleOptions("그림자", a.shadow, listOf(-1 to "기본",0 to "없음",4 to "옅게",10 to "진하게")) { v -> edit { it.copy(shadow=v) } }
            }
            "글자와 간격" -> {
                StyleOptions("글자 크기", a.scale, listOf(90,100,110,120,130).map { it to "$it%" }) { v -> edit { it.copy(scale=v) } }
                ToggleRow("본문 굵게","기본 본문에 적용합니다.",a.bold,p) { v -> edit { it.copy(bold=v) } }
                StyleOptions("홈 카드 간격", a.gap, listOf(0 to "기본",4 to "좁게",12 to "보통",20 to "넓게")) { v -> edit { it.copy(gap=v) } }
            }
            "배경과 움직임" -> {
                StyleOptions("배경", a.backdrop, listOf("" to "기본","plain" to "단색","gradient" to "그라데이션","hills" to "풍경")) { v -> edit { it.copy(backdrop=v) } }
                TextButton({ picker.launch(arrayOf("image/*")) }) { Text(if(a.backdrop=="photo") "배경 사진 변경" else "기기 사진을 배경으로") }
                if (a.photo.isNotBlank()) TextButton({ edit { it.copy(photo="", backdrop="") } }) { Text("사진 연결 해제") }
                if (p.appearance.backdrop == com.jungur1.todobriefing.ui.theme.Backdrop.HILLS && s.weatherScene) {
                    StyleOptions("풍경 효과", a.weather, listOf("" to "실제 날씨","구름" to "구름","비" to "비","눈" to "눈")) { v -> edit { it.copy(weather=v) } }
                    StyleOptions("비·눈의 양", a.intensity, listOf(8 to "적게",18 to "보통",36 to "많이")) { v -> edit { it.copy(intensity=v) } }
                }
                StyleOptions("진행률과 스와이프 애니메이션", a.motion, listOf(0 to "즉시",60 to "빠르게",100 to "기본",150 to "느리게")) { v -> edit { it.copy(motion=v) } }
            }
            "자동 전환" -> {
                ToggleRow("시간별 밝기","야간에는 다크, 낮에는 라이트로 표시합니다.",a.autoDark,p) { v -> edit { it.copy(autoDark=v) } }
                StyleOptions("야간 시간", a.nightStart, listOf(18 to "18~06시",20 to "20~07시",22 to "22~08시")) { v -> edit { it.copy(nightStart=v,dayStart=v/2-3) } }
                val options = listOf("" to "사용 안 함") + VisualTheme.entries.map { it.key to it.label }
                StyleOptions("야간 테마 · 주말보다 우선", a.night, options) { v -> edit { it.copy(night=v) } }
                StyleOptions("토요일과 일요일", a.weekend, options) { v -> edit { it.copy(weekend=v) } }
            }
            else -> StylePresets(s,update)
        }
    }
}
