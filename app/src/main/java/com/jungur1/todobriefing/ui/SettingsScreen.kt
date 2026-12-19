package com.jungur1.todobriefing.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jungur1.todobriefing.BuildConfig
import com.jungur1.todobriefing.LiveDiagnostics
import com.jungur1.todobriefing.R
import com.jungur1.todobriefing.domain.BriefingEngine
import com.jungur1.todobriefing.model.BriefingAuthMode
import com.jungur1.todobriefing.model.BriefingSettings
import com.jungur1.todobriefing.model.BriefingSyncSourceMode
import com.jungur1.todobriefing.model.ChipFormat
import com.jungur1.todobriefing.model.DisplayWindowPolicy
import com.jungur1.todobriefing.model.ThemeMode
import com.jungur1.todobriefing.ui.components.GlassCard
import com.jungur1.todobriefing.ui.theme.TimeGlassPalette
import com.jungur1.todobriefing.updater.ReleaseInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class UpdaterUiState(
    val isChecking: Boolean = false,
    val statusMessage: String? = null,
    val latestRelease: ReleaseInfo? = null,
    val downloading: Boolean = false,
)

data class BriefingSyncUiState(
    val isSyncing: Boolean = false,
    val documentError: String? = null,
    val hasSavedSecrets: Boolean = false,
    val bearerTokenPreview: String = "",
    val cfClientIdPreview: String = "",
    val cfClientSecretPreview: String = "",
    val isTodoServerSyncing: Boolean = false,
    val todoServerTokenPreview: String = ""
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    openDiagnostics:()->Unit,
    trash:List<com.jungur1.todobriefing.model.BriefingTodo>,
    restore:(com.jungur1.todobriefing.model.BriefingTodo)->Unit,
    settings: BriefingSettings,
    diagnostics: LiveDiagnostics?,
    updaterState: UpdaterUiState,
    briefingSyncState: BriefingSyncUiState,
    palette: TimeGlassPalette,
    reduceTransparency: Boolean,
    isPowerSaveMode: Boolean,
    canScheduleExactAlarms: Boolean,
    onUpdateSettings: ((BriefingSettings) -> BriefingSettings) -> Unit,
    onApplyAndPostNow: () -> Unit,
    onPickMorningAlarmTime: () -> Unit,
    onTestMorningAlarm: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onSaveApiSyncAndPull: (url: String, authMode: BriefingAuthMode, bearer: String, cfId: String, cfSecret: String) -> Unit,
    onClearSyncSecrets: () -> Unit,
    onPickBriefingDocument: () -> Unit,
    onSyncBriefingNow: () -> Unit,
    onClearSyncedBriefing: () -> Unit,
    onSaveTodoServer: (url: String, token: String) -> Unit,
    onSyncTodoServerNow: () -> Unit,
    onDisableTodoServer: () -> Unit,
    onRequestCalendarPermission: () -> Unit,
    onCheckUpdate: () -> Unit,
    onOpenReleases: () -> Unit,
    onBack: () -> Unit,
    onInstallUpdate: () -> Unit = {}
) {
    var manualChip by remember(settings.manualChipText) { mutableStateOf(settings.manualChipText) }
    var manualTitle by remember(settings.manualTitle) { mutableStateOf(settings.manualTitle) }
    var manualBody by remember(settings.manualBody) { mutableStateOf(settings.manualBody) }
    var feedUrlInput by remember(settings.syncFeedUrl) { mutableStateOf(settings.syncFeedUrl) }
    var bearerTokenInput by remember(briefingSyncState.bearerTokenPreview) {
        mutableStateOf(briefingSyncState.bearerTokenPreview)
    }
    var cfClientIdInput by remember(briefingSyncState.cfClientIdPreview) {
        mutableStateOf(briefingSyncState.cfClientIdPreview)
    }
    var cfClientSecretInput by remember(briefingSyncState.cfClientSecretPreview) {
        mutableStateOf(briefingSyncState.cfClientSecretPreview)
    }
    var todoServerUrlInput by remember(settings.todoServerUrl) { mutableStateOf(settings.todoServerUrl) }
    var todoServerTokenInput by remember(briefingSyncState.todoServerTokenPreview) {
        mutableStateOf(briefingSyncState.todoServerTokenPreview)
    }


    var current by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<SettingPage?>(null) }
    var parentPage by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<SettingPage?>(null) }
    var detail by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<SettingGroup?>(null) }
    fun advanced(section: SettingGroup) {
        parentPage = current
        detail = section
        current = SettingPage.ADVANCED
    }
    fun goBack() {
        if (detail != null && current != SettingPage.ADVANCED) {
            detail = null
            return
        }
        if (detail == null || parentPage != null) current = parentPage
        detail = null
        parentPage = null
    }
    SettingsHub(settings, palette, reduceTransparency, current == null, { current = it }, onBack)
    val page = current ?: return
    var confirm by remember(page) { mutableStateOf(false) }
    androidx.activity.compose.BackHandler { goBack() }
    if (confirm) androidx.compose.material3.AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(page.title + " 기본값 복원") },
        text = { Text("이 화면의 옵션만 기본값으로 되돌립니다. 할 일과 일기, 직접 입력한 문구는 유지됩니다.") },
        confirmButton = { TextButton({
            onUpdateSettings { page.defaults(it) }
            confirm = false
        }) { Text("복원") } },
        dismissButton = { TextButton({ confirm = false }) { Text("취소") } }
    )
    val group = detail?.takeIf { it.page == page }
    val groups = SettingGroup.entries.filter { it.page == page }
    val listState = androidx.compose.runtime.key(page, group) {
        androidx.compose.foundation.lazy.rememberLazyListState()
    }
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides palette.textPrimary,
        LocalOptionAccent provides palette.accent) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SubScreenHeader(group?.title ?: page.title, group?.hint ?: page.hint, palette) { goBack() }
        }
        if (group == null && groups.isNotEmpty()) {
            groups.chunked(3).forEach { rows ->
                item {
                    GlassCard(palette, reduceTransparency, cornerRadius = 26.dp, contentPadding = 4.dp) {
                        GroupMenu(settings, rows, palette) {
                            if (it == SettingGroup.PLAN_CALENDAR) {
                                parentPage = page
                                current = SettingPage.CALENDAR
                            } else detail = it
                        }
                    }
                }
            }
            if (page.defaults(settings) != settings) item {
                TextButton({ confirm = true }) { Text("이 화면의 기본값 복원") }
            }
            return@LazyColumn
        }
        if (group == SettingGroup.CLOCK) item {
            val presets = listOf(6 to 30, 7 to 0, 7 to 30, 8 to 0, 8 to 30, 9 to 0)
            GlassCard(palette = palette, reduceTransparency = reduceTransparency) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "원하는 아침 시간에 오늘 할 일·일정·날씨 요약 브리핑 알람을 울리고 Now Bar를 자동으로 갱신합니다.",
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                Spacer(modifier = Modifier.height(10.dp))

                ToggleRow(
                    title = "아침 브리핑 알람 사용",
                    subtitle = if (settings.morningAlarmEnabled) {
                        "기본 ${BriefingEngine.formatAlarmTimeKorean(settings.morningAlarmHour, settings.morningAlarmMinute)}에 브리핑 알람이 울립니다."
                    } else {
                        "켜면 설정한 아침 시간에 브리핑 알람을 보냅니다."
                    },
                    checked = settings.morningAlarmEnabled,
                    palette = palette,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(morningAlarmEnabled = enabled) }
                    }
                )
                if (settings.morningAlarmEnabled) {

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "알람 시각",
                                color = palette.textSecondary,
                                fontSize = 11.sp
                            )
                            Text(
                                text = BriefingEngine.formatAlarmTimeKorean(
                                    settings.morningAlarmHour,
                                    settings.morningAlarmMinute
                                ),
                                color = palette.textPrimary,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        FilledTonalButton(
                            onClick = onPickMorningAlarmTime,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("시간 변경", fontSize = 13.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    val alarmTime = settings.morningAlarmHour to settings.morningAlarmMinute
                    OptionPicker("추천 시각", presets.map { (h,m) -> String.format(Locale.KOREA, "%02d:%02d", h,m) },
                        presets.indexOf(alarmTime), palette.textPrimary, palette.accent, "직접 설정") { index ->
                        val (hour, minute) = presets[index]
                        onUpdateSettings { it.copy(morningAlarmEnabled = true, morningAlarmHour = hour, morningAlarmMinute = minute) }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    ToggleRow(
                        title = "알람 소리·진동으로 알림",
                        subtitle = "끄면 소리 없이 상단 브리핑 알림만 조용히 띄웁니다.",
                        checked = settings.morningAlarmPlaySound,
                        palette = palette,
                        onCheckedChange = { sound ->
                            onUpdateSettings { it.copy(morningAlarmPlaySound = sound) }
                        }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onTestMorningAlarm,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("아침 브리핑 알림 테스트", fontSize = 12.sp)
                    }
                    if (!canScheduleExactAlarms) {
                        FilledTonalButton(
                            onClick = onOpenExactAlarmSettings,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("정확한 알람 권한 허용", fontSize = 12.sp)
                        }
                    }
                }
            }
         }
        if (group == SettingGroup.EXCEPTIONS || page == SettingPage.WIDGET) item {
            GlassCard(palette,reduceTransparency) { AlertOptions(page,settings,palette,onUpdateSettings) }
        }
        if (group == SettingGroup.CHIP) item {
            GlassCard(palette = palette, reduceTransparency = reduceTransparency) {
                Spacer(modifier = Modifier.height(8.dp))

                OptionPicker("자동 칩 문구 · 최대 7자", ChipFormat.entries.map { "${it.label} (${it.example})" },
                    settings.chipFormat.ordinal, palette.textPrimary, palette.accent) { index ->
                    val format = ChipFormat.entries[index]
                    onUpdateSettings { it.copy(chipFormat = format,
                        useManualOverride = format == ChipFormat.MANUAL || it.useManualOverride) }
                }
                Spacer(modifier = Modifier.height(10.dp))
                ToggleRow(
                    title = "수동 문구 오버라이드 사용",
                    subtitle = "켜면 아래 입력한 칩 문구·제목·본문으로 알림을 표시합니다.",
                    checked = settings.useManualOverride,
                    palette = palette,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(useManualOverride = enabled) }
                    }
                )

                if (settings.useManualOverride || settings.chipFormat == ChipFormat.MANUAL) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = manualChip,
                        onValueChange = { manualChip = it },
                        label = { Text("상태바 칩 문구 (7자 이내 권장)") },
                        supportingText = {
                            val trimmed = manualChip.trim()
                            val text = if (trimmed.length > BriefingEngine.MAX_CHIP_LENGTH) {
                                "7자 초과(${trimmed.length}자): 실제 칩에는 '${BriefingEngine.truncateChip(trimmed)}'로 축약됩니다."
                            } else {
                                "현재 ${trimmed.length}/7자"
                            }
                            Text(text)
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = manualTitle,
                        onValueChange = { manualTitle = it },
                        label = { Text("알림 제목 (비우면 자동 생성)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = manualBody,
                        onValueChange = { manualBody = it },
                        label = { Text("알림 본문 1줄 요약 (비우면 자동 생성)") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            onUpdateSettings {
                                it.copy(
                                    manualChipText = manualChip.trim(),
                                    manualTitle = manualTitle.trim(),
                                    manualBody = manualBody.trim()
                                )
                            }
                            onApplyAndPostNow()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("문구 저장하고 Now Bar 즉시 갱신")
                    }
                }
            }
        }
        if (group == SettingGroup.BODY) item {
            GlassCard(palette, reduceTransparency) {
                AlertOptions(page,settings,palette,onUpdateSettings)
                val settingsContext = LocalContext.current
                Text(
                    text = "Now Bar에 앱 이름만 뜨면 잠금화면 내용 표시가 꺼진 것입니다. 아래 버튼에서 이 앱의 알림 설정을 열어 '잠금화면에 표시'와 내용 표시를 켜세요.",
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = {
                        val intent = android.content.Intent(
                            android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS
                        ).apply {
                            putExtra(
                                android.provider.Settings.EXTRA_APP_PACKAGE,
                                settingsContext.packageName
                            )
                        }
                        settingsContext.startActivity(intent)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("잠금화면 알림 표시 설정 열기")
                }
            }
        }
        if (group == SettingGroup.WINDOW) item {
            GlassCard(palette, reduceTransparency) {
                ToggleRow(
                    title = "일정이 있을 때만 Now Bar 알림 표시",
                    subtitle = "시작 15분 전부터 종료 5분 후까지 표시합니다. 종일 일정은 제외하며, 끄면 아래 시간대 내내 표시합니다.",
                    checked = settings.eventOnly,
                    palette = palette,
                    onCheckedChange = { value -> onUpdateSettings { it.copy(eventOnly = value) } }
                )
                Spacer(modifier = Modifier.height(10.dp))
                OptionPicker("표시 시간대 정책", DisplayWindowPolicy.entries.map { it.label },
                    settings.displayWindowPolicy.ordinal, palette.textPrimary, palette.accent) { index ->
                    onUpdateSettings { it.copy(displayWindowPolicy = DisplayWindowPolicy.entries[index]) }
                }
            }
        }
        if (group == SettingGroup.THEME) item {
            GlassCard(palette, reduceTransparency) {
                Text(
                    text = "화면 스타일",
                    color = palette.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                ThemeGallery(settings, palette, reduceTransparency) { style ->
                    onUpdateSettings { it.copy(visualTheme = style) }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "화면 밝기",
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                ModeTabs(ThemeMode.entries.map { it.label }, settings.themeMode.ordinal, palette.textPrimary) { index ->
                    onUpdateSettings { it.copy(themeMode = ThemeMode.entries[index]) }
                }
                if (settings.personal.backdrop == "hills" || (settings.personal.backdrop.isEmpty() && settings.visualTheme == com.jungur1.todobriefing.model.VisualTheme.HORIZON)) {
                    ToggleRow("풍경에 날씨 표시", "하루 풍경 배경에 기존 날씨 정보로 구름·비·눈을 표시합니다.",
                        settings.weatherScene, palette) { value -> onUpdateSettings { it.copy(weatherScene=value) } }
                }
                Spacer(modifier = Modifier.height(10.dp))
                ToggleRow(
                    title = "투명도 줄이기 (고대비 카드)",
                    subtitle = if (isPowerSaveMode) {
                        "기기 절전 모드가 켜져 있어 자동으로 고대비 불투명 카드가 적용 중입니다."
                    } else {
                        "리퀴드 글래스 반투명 효과를 끄고 불투명 카드로 표시합니다."
                    },
                    checked = settings.reduceTransparency || isPowerSaveMode,
                    palette = palette,
                    onCheckedChange = { reduce ->
                        onUpdateSettings { it.copy(reduceTransparency = reduce) }
                    }
                )
            }
        }
        else if (page == SettingPage.STYLE && group != null) item {
            GlassCard(palette, reduceTransparency) { PersonalEditor(group, settings, palette, onUpdateSettings) }
        }
        if (page == SettingPage.HOME && group != null) item {
            GlassCard(palette, reduceTransparency) {
                if (group == SettingGroup.TABS) {
                    ToggleRow("하단 탭", "오늘·달력·기록을 바로 엽니다. 끄면 기존 모두보기 방식을 사용합니다.",
                        settings.bottomTabs, palette) { value -> onUpdateSettings { it.copy(bottomTabs=value) } }
                }
                if (group == SettingGroup.CARDS) {
                    ToggleRow("날씨 카드", "오늘 기온과 예보", settings.showWeather, palette) { v ->
                        onUpdateSettings { it.copy(showWeather = v) }
                    }
                    ToggleRow("오늘 일정", "오늘의 캘린더 카드", settings.showTodayEvents, palette) { v ->
                        onUpdateSettings { it.copy(showTodayEvents = v) }
                    }
                    ToggleRow("내일 일정", "내일의 캘린더 카드", settings.showTomorrowEvents, palette) { v ->
                        onUpdateSettings { it.copy(showTomorrowEvents = v) }
                    }
                    ToggleRow("할 일 컴팩트 보기", "카드 여백을 줄여 더 많이 표시합니다.", settings.compactTodoLayout, palette) { v ->
                        onUpdateSettings { it.copy(compactTodoLayout = v) }
                    }
                }
                ControlEditor(settings, palette, group, onUpdateSettings)
            }
        }
        if (page == SettingPage.CALENDAR && group != null) item {
            GlassCard(palette,reduceTransparency) { CalendarOptions(group,settings,palette,onUpdateSettings) }
        }
        if (page == SettingPage.PLAN && group != null) item {
            GlassCard(palette, reduceTransparency) {
                if (group != SettingGroup.EXTRAS) PlannerOptions(group,settings,palette,trash,restore,onUpdateSettings)
                else {
                    ToggleRow(title = "디데이", subtitle = "오늘 화면과 기록에서 기념일 관리",
                        checked = settings.showMilestones, palette = palette,
                        onCheckedChange = { value -> onUpdateSettings { it.copy(showMilestones = value) } })
                    ToggleRow(title = "위젯에 디데이 표시", subtitle = "홈 화면에 가장 가까운 기념일과 이름 표시",
                        checked = settings.widgetMilestone, palette = palette,
                        onCheckedChange = { value -> onUpdateSettings { it.copy(widgetMilestone = value) } })
                    ToggleRow(title = "기록과 통계", subtitle = "주간·월간 완료율과 카테고리별 현황",
                        checked = settings.showReports, palette = palette,
                        onCheckedChange = { value -> onUpdateSettings { it.copy(showReports = value) } })
                    ToggleRow(title = "고급 반복", subtitle = "기간과 반복 주기를 지정해 날짜별 할 일 생성",
                        checked = settings.showSeries, palette = palette,
                        onCheckedChange = { value -> onUpdateSettings { it.copy(showSeries = value) } })
                    ToggleRow(title = "일기 사진", subtitle = "기기에 저장된 사진 여러 장 연결",
                        checked = settings.showPhotos, palette = palette,
                        onCheckedChange = { value -> onUpdateSettings { it.copy(showPhotos = value) } })
                    ToggleRow(title = "기존 스톱워치 표시", subtitle = "기존 누적 기록 유지, 실행 중이면 항상 정지 가능",
                        checked = settings.showElapsed, palette = palette,
                        onCheckedChange = { value -> onUpdateSettings { it.copy(showElapsed = value) } })
                }
            }
        }
        if (page == SettingPage.SWIPE && group != null) item {
            GlassCard(palette, reduceTransparency) {
                if (group == SettingGroup.SLIDE) {
                    ToggleRow(title = "할 일 스와이프", subtitle = "끌어서 완료 또는 왼쪽 동작 실행",
                        checked = settings.allowSwipe, palette = palette,
                        onCheckedChange = { value -> onUpdateSettings { it.copy(allowSwipe = value) } })
                }
                ControlEditor(settings, palette, group, onUpdateSettings)
            }
        }
        if (page == SettingPage.FEED) item {
            GlassCard(palette = palette, reduceTransparency = reduceTransparency) {
                Spacer(modifier = Modifier.height(6.dp))
                ModeTabs(BriefingSyncSourceMode.entries.map { it.label }, settings.syncSourceMode.ordinal, palette.textPrimary, enabled = !briefingSyncState.isSyncing) { index ->
                    if (!briefingSyncState.isSyncing) onUpdateSettings {
                        it.copy(syncSourceMode = BriefingSyncSourceMode.entries[index])
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(settings.syncSourceMode.description, color = palette.textSecondary, fontSize = 14.sp)
                if (settings.offline) Text("오프라인 모드가 켜져 있어 동기화가 중지됐습니다.", color = palette.danger)
                when (settings.syncSourceMode) {
                    BriefingSyncSourceMode.NONE -> Unit

                    BriefingSyncSourceMode.HTTPS_API -> {
                        Spacer(Modifier.height(10.dp))
                        DetailRow("API 주소와 인증", settings.syncAuthMode.label, palette.textPrimary, palette.accent) {
                            advanced(SettingGroup.API)
                        }
                    }

                    BriefingSyncSourceMode.DOCUMENT_FILE -> {
                        briefingSyncState.documentError?.let { Text(it, color = palette.danger) }
                        Spacer(modifier = Modifier.height(10.dp))
                        val linked = settings.syncDocumentUri.isNotBlank()
                        if (linked) {
                            Text(settings.syncDocumentName.ifBlank { "연결된 파일" }, color = palette.accent, fontSize = 16.sp)
                        }
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onPickBriefingDocument,
                                enabled = !briefingSyncState.isSyncing && !settings.offline,
                                shape = RoundedCornerShape(24.dp)
                            ) {
                                Text(if (!linked) "Drive / 파일 선택" else "파일 다시 선택")
                            }
                            if (linked) {
                                FilledTonalButton(
                                    onClick = onSyncBriefingNow,
                                    enabled = !briefingSyncState.isSyncing && !settings.offline,
                                    shape = RoundedCornerShape(24.dp)
                                ) {
                                    Text(if (briefingSyncState.isSyncing) "불러오는 중..." else "지금 다시 불러오기")
                                }
                            }
                        }
                    }
                }

            }
        }
        if (page == SettingPage.FEED && settings.syncSourceMode != BriefingSyncSourceMode.NONE) item {
            GlassCard(palette, reduceTransparency) {
                if (settings.syncSourceMode != BriefingSyncSourceMode.DOCUMENT_FILE || settings.syncDocumentUri.isNotBlank()) {
                    ToggleRow(
                        title = "자동 동기화",
                        subtitle = "약 ${settings.interval}분마다 새 브리핑을 가져옵니다. 완료한 할 일은 유지됩니다.",
                        checked = settings.syncAutoRefresh,
                        palette = palette,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(syncAutoRefresh = enabled) }
                        }
                    )
                }

                if (settings.lastBriefingSyncStatus.isNotBlank()) {
                    SectionHeader("최근 동기화", palette)
                    Spacer(modifier = Modifier.height(8.dp))
                    // 시각은 마지막 "시도" 기준. 실패면 빨간 글씨와 함께 마지막 성공 시각을 따로 붙인다.
                    val isError = settings.lastBriefingSyncErrorKind != null
                    val shownAt = settings.lastBriefingSyncAttemptAt.takeIf { it > 0L }
                        ?: settings.lastBriefingSyncAt
                    val fmt = SimpleDateFormat("M/d HH:mm", Locale.KOREA)
                    val timePrefix = if (shownAt > 0L) "[${fmt.format(Date(shownAt))}] " else ""
                    val successSuffix = if (isError) {
                        if (settings.lastBriefingSyncAt > 0L) {
                            "\n마지막 성공: ${fmt.format(Date(settings.lastBriefingSyncAt))}"
                        } else {
                            "\n아직 성공한 동기화가 없습니다."
                        }
                    } else {
                        ""
                    }
                    Text(
                        text = timePrefix + when (settings.lastBriefingSyncStatus) {
                            "파일 읽기 실패: SecurityException" -> "파일 읽기 권한을 확인하고 파일을 다시 선택하세요."
                            else -> settings.lastBriefingSyncStatus
                        } + successSuffix,
                        color = if (isError) palette.danger else palette.textPrimary,
                        fontSize = 12.sp
                    )
                }

            }
        }

        if (page == SettingPage.CLOUD && group != null) item {
            GlassCard(palette,reduceTransparency) { CloudOptions(group,settings,palette,onUpdateSettings) }
        }
        if (page == SettingPage.SERVER) item {
            GlassCard(palette = palette, reduceTransparency = reduceTransparency) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "앱 할 일을 개인 투두 서버와 맞춥니다. 뮤이·요이가 MCP로 넣은 할 일이 여기 뜨고, 앱에서 체크·편집·삭제한 내용이 서버에도 반영됩니다. 앱을 열 때와 할 일을 바꿀 때, ${settings.interval}분마다 맞춥니다.",
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                if (settings.todoServerEnabled) {
                    OutlinedButton(
                        onClick = onSyncTodoServerNow,
                        enabled = !briefingSyncState.isTodoServerSyncing,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("지금 동기화", fontSize = 12.sp)
                    }
                }
                TextButton({ advanced(SettingGroup.SERVER) }) {
                    Text(if (settings.todoServerEnabled) "고급 옵션에서 연결 관리" else "고급 옵션에서 서버 연결")
                }
                if (settings.lastTodoServerSyncStatus.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    val fmt = SimpleDateFormat("M/d HH:mm", Locale.KOREA)
                    val lastOk = if (settings.lastTodoServerSyncAt > 0L) {
                        "\n마지막 성공: ${fmt.format(Date(settings.lastTodoServerSyncAt))}"
                    } else {
                        ""
                    }
                    Text(
                        text = settings.lastTodoServerSyncStatus + lastOk,
                        color = if (settings.lastTodoServerSyncFailed) palette.danger else palette.textPrimary,
                        fontSize = 12.sp
                    )
                }
                if (settings.todoServerEnabled) {
                    androidx.compose.runtime.key(settings.todoServerUrl, briefingSyncState.todoServerTokenPreview) {
                        TodoBackupControls(settings.todoServerUrl, briefingSyncState.todoServerTokenPreview,
                            briefingSyncState.isTodoServerSyncing, palette.textPrimary, onSyncTodoServerNow)
                    }
                }
            }
        }

        if (page == SettingPage.REFRESH) item {
            GlassCard(palette = palette, reduceTransparency = reduceTransparency) {
                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "• ${settings.interval}분 주기 WorkManager 자동 동기화 + 다음 일정/자정 롤오버 AlarmManager 예약\n" +
                        "• 재부팅(BOOT_COMPLETED) 및 앱 업데이트(MY_PACKAGE_REPLACED) 후 Now Bar 자동 복구",
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
                Spacer(modifier = Modifier.height(10.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = onRequestCalendarPermission,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            if (diagnostics?.hasCalendarPermission == true) "캘린더 연동됨" else "캘린더 권한 허용",
                            fontSize = 12.sp
                        )
                    }
                    OutlinedButton(
                        onClick = onApplyAndPostNow,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("지금 강제 갱신", fontSize = 12.sp)
                    }
                }

            }
        }
        if (page == SettingPage.UPDATE) item {
            GlassCard(palette = palette, reduceTransparency = reduceTransparency) {
                val ctx = LocalContext.current
                StyleOptions("앱 시작 시 새 버전 확인",settings.alerts.updates,
                    listOf(0 to "수동",1 to "하루",3 to "3일",7 to "매주")) { days ->
                    onUpdateSettings { it.copy(alerts=it.alerts.copy(updates=days)) }
                }
                val store = remember(ctx) { com.jungur1.todobriefing.updater.ReleaseStore(ctx) }
                Text(if (store.configured) "GitHub 인증 사용 중" else "익명으로 조회 중", color = palette.textSecondary)
                TextButton({ advanced(SettingGroup.GITHUB) }) { Text("고급 옵션에서 GitHub 인증 관리") }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "현재 설치 버전: v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})",
                    color = palette.textSecondary,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(10.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onCheckUpdate,
                        enabled = !updaterState.isChecking && !updaterState.downloading,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(if (updaterState.isChecking) "확인 중..." else "업데이트 확인")
                    }

                    OutlinedButton(onClick = onOpenReleases) { Text("릴리스 보기") }
                }
                val release = updaterState.latestRelease
                if (release?.isNewerAvailable == true) {
                    if (release.asset != null) {
                        Button(onClick = onInstallUpdate, enabled = !updaterState.downloading && !updaterState.isChecking) {
                            Text(if (updaterState.downloading) "다운로드 및 검증 중…" else "${release.tagName} 다운로드 및 설치")
                        }
                    } else {
                        Text("검증 가능한 APK가 없습니다. 릴리스 정보를 확인하세요.", color = palette.textSecondary)
                    }
                }
                Text("수동 확인은 캐시를 건너뜁니다. 설치는 Android에서 직접 승인하세요. Play 프로텍트 경고가 뜨면 설치를 중단하세요.",
                    color = palette.textSecondary, fontSize = 12.sp)
                if (!updaterState.statusMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = updaterState.statusMessage,
                        color = palette.textPrimary,
                        fontSize = 12.sp
                    )
                }

                val notes = updaterState.latestRelease?.releaseNotes
                if (!notes.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = notes.take(300),
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )
                }
            }
        }

        if (page == SettingPage.PERMISSION) item {
            GlassCard(palette,reduceTransparency) {
                TextButton(openDiagnostics) { Text("알림·Now Bar·배터리 진단 열기") }
                TextButton(onTestMorningAlarm) { Text("브리핑 알림 테스트") }
                TextButton(onRequestCalendarPermission, enabled=diagnostics?.hasCalendarPermission!=true) {
                    Text(if(diagnostics?.hasCalendarPermission==true) "캘린더 허용됨" else "캘린더 권한 요청")
                }
                TextButton(onOpenExactAlarmSettings, enabled=!canScheduleExactAlarms) {
                    Text(if(canScheduleExactAlarms) "정확한 알람 허용됨" else "정확한 알람 설정")
                }
            }
        }
        if (page == SettingPage.LOCK) item { GlassCard(palette,reduceTransparency) { LockOptions(palette) } }
        if (page == SettingPage.ABOUT) item {
            GlassCard(palette = palette, reduceTransparency = reduceTransparency) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.target_statement),
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 19.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "투두 서버 연동을 켜면 할 일과 일기 내용이 설정한 서버와 동기화됩니다. 일기에 연결한 사진은 기기에 남습니다.",
                    color = palette.textSecondary,
                    fontSize = 12.sp
                )
            }
        }


        if (page == SettingPage.ADVANCED) {
            if (group == SettingGroup.SERVER) item {
                GlassCard(palette, true, cornerRadius = 24.dp) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = todoServerUrlInput,
                        onValueChange = { todoServerUrlInput = it },
                        label = { Text("투두 서버 주소 (https:// 전용)") },
                        placeholder = { Text("https://todo-mcp.example.workers.dev") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = todoServerTokenInput,
                        onValueChange = { todoServerTokenInput = it },
                        label = { Text("앱 토큰 (이 기기 비공개 저장소에만 보관)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onSaveTodoServer(todoServerUrlInput.trim(), todoServerTokenInput.trim()) },
                            enabled = !briefingSyncState.isTodoServerSyncing,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                when {
                                    briefingSyncState.isTodoServerSyncing -> "동기화 중..."
                                    settings.todoServerEnabled -> "저장 및 지금 동기화"
                                    else -> "연결하고 동기화"
                                }
                            )
                        }
                        if (settings.todoServerEnabled) {
                            OutlinedButton(
                                onClick = {
                                    todoServerTokenInput = ""
                                    onDisableTodoServer()
                                },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("연동 끄기", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
            if (group == SettingGroup.API) item {
                GlassCard(palette, true, cornerRadius = 24.dp) {
                    if (settings.syncSourceMode == BriefingSyncSourceMode.HTTPS_API) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = feedUrlInput,
                            onValueChange = { feedUrlInput = it },
                            label = { Text("브리핑 피드 URL (https:// 전용)") },
                            placeholder = { Text("https://example.workers.dev/api/briefing") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OptionPicker("인증 방식", BriefingAuthMode.entries.map { it.label },
                            settings.syncAuthMode.ordinal, palette.textPrimary, palette.accent) { index ->
                            onUpdateSettings { it.copy(syncAuthMode = BriefingAuthMode.entries[index]) }
                        }
                        if (settings.syncAuthMode == BriefingAuthMode.BEARER_TOKEN) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = bearerTokenInput,
                                onValueChange = { bearerTokenInput = it },
                                label = { Text("Bearer 토큰") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else if (settings.syncAuthMode == BriefingAuthMode.CF_ACCESS_SERVICE_TOKEN) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = cfClientIdInput,
                                onValueChange = { cfClientIdInput = it },
                                label = { Text("CF-Access-Client-Id") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = cfClientSecretInput,
                                onValueChange = { cfClientSecretInput = it },
                                label = { Text("CF-Access-Client-Secret") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    onSaveApiSyncAndPull(
                                        feedUrlInput.trim(),
                                        settings.syncAuthMode,
                                        bearerTokenInput,
                                        cfClientIdInput,
                                        cfClientSecretInput
                                    )
                                },
                                enabled = !briefingSyncState.isSyncing,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(if (briefingSyncState.isSyncing) "동기화 중..." else "저장 및 지금 동기화")
                            }
                            if (briefingSyncState.hasSavedSecrets) {
                                OutlinedButton(
                                    onClick = {
                                        bearerTokenInput = ""
                                        cfClientIdInput = ""
                                        cfClientSecretInput = ""
                                        onClearSyncSecrets()
                                    },
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("토큰 지우기", fontSize = 12.sp)
                                }
                            }
                        }
                    } else {
                        Text("뮤이 브리핑에서 HTTPS API를 선택하면 주소와 인증을 설정할 수 있어요.",
                            color = palette.textSecondary)
                        TextButton(onClick = { current = SettingPage.FEED; detail = null; parentPage = null }) { Text("브리핑 연동 선택") }
                    }
                    if (settings.lastBriefingSyncAt > 0L) {
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = onClearSyncedBriefing,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("연동된 브리핑 데이터 초기화", fontSize = 12.sp)
                        }
                    }
                }
            }
            if (group == SettingGroup.GITHUB) item {
                GlassCard(palette, true, cornerRadius = 24.dp) {
                    val ctx = LocalContext.current
                    val store = remember(ctx) { com.jungur1.todobriefing.updater.ReleaseStore(ctx) }
                    var draft by remember { mutableStateOf("") }
                    var message by remember { mutableStateOf(if (store.configured) "토큰 저장됨" else "익명 조회") }
                    Text("$message · 자동 확인만 5분 캐시", color = palette.textSecondary)
                    OutlinedTextField(
                        value = draft, onValueChange = { draft = it.trim() }, singleLine = true,
                        label = { Text("GitHub 읽기 전용 토큰 (선택)") },
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Password)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(enabled = !updaterState.isChecking && draft.isNotBlank(), onClick = {
                            message = runCatching { store.save(draft); draft = ""; "토큰 저장됨" }
                                .getOrDefault("토큰 저장 실패")
                        }) { Text("토큰 저장") }
                        Button(enabled = !updaterState.isChecking && store.configured, onClick = {
                            message = runCatching { store.save(""); draft = ""; "익명 조회" }
                                .getOrDefault("설정 변경 실패")
                        }) { Text("인증 해제") }
                    }
                }
            }
        }
        if (group == null && page.defaults(settings) != settings) item {
            TextButton({ confirm = true }) { Text("이 화면의 기본값 복원") }
        }
    }
    }
}
