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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import com.jungur1.todobriefing.model.HomeSection
import com.jungur1.todobriefing.model.WeatherRegion
import com.jungur1.todobriefing.ui.components.GlassCard
import com.jungur1.todobriefing.ui.theme.TimeGlassPalette
import com.jungur1.todobriefing.updater.ReleaseInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class UpdaterUiState(
    val isChecking: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val statusMessage: String? = null,
    val latestRelease: ReleaseInfo? = null,
    val needsInstallPermission: Boolean = false
)

data class BriefingSyncUiState(
    val isSyncing: Boolean = false,
    val hasSavedSecrets: Boolean = false,
    val bearerTokenPreview: String = "",
    val cfClientIdPreview: String = "",
    val cfClientSecretPreview: String = ""
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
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
    onRefreshWeather: () -> Unit,
    onSaveApiSyncAndPull: (url: String, authMode: BriefingAuthMode, bearer: String, cfId: String, cfSecret: String) -> Unit,
    onClearSyncSecrets: () -> Unit,
    onPickBriefingDocument: () -> Unit,
    onSyncBriefingNow: () -> Unit,
    onClearSyncedBriefing: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRequestCalendarPermission: () -> Unit,
    onOpenPromotionSettings: () -> Unit,
    onOpenChannelSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onRefreshDiagnostics: () -> Unit,
    onCheckUpdate: () -> Unit,
    onDownloadAndInstallUpdate: (ReleaseInfo) -> Unit,
    onOpenUnknownSourcesSettings: () -> Unit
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

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text(
                    text = "설정 및 진단",
                    color = palette.textPrimary,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "화면 구성, 아침 브리핑 알람, 칩 문구, 업데이트, Now Bar 승격 진단을 관리합니다.",
                    color = palette.textSecondary,
                    fontSize = 13.sp
                )
            }
        }

        // 0-1. 화면 구성 커스터마이징 (날씨 · 다음날 일정 토글 + 카드 순서)
        item {
            val orderedSections = HomeSection.normalizeOrder(settings.homeSectionOrder)
            GlassCard(palette = palette, reduceTransparency = reduceTransparency) {
                SectionHeader("화면 구성 커스터마이징", palette)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "투두 중심으로 보고 싶은 카드만 켜고 순서를 자유롭게 바꿀 수 있습니다.",
                    color = palette.textSecondary,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(10.dp))

                ToggleRow(
                    title = "오늘 날씨 카드 표시",
                    subtitle = "브리핑 화면에 현재 기온과 최저·최고 기온 카드를 표시합니다.",
                    checked = settings.showWeather,
                    palette = palette,
                    onCheckedChange = { show ->
                        onUpdateSettings { it.copy(showWeather = show) }
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                ToggleRow(
                    title = "오늘 일정 카드 표시",
                    subtitle = "캘린더와 연동된 오늘 일정을 브리핑 화면에 표시합니다.",
                    checked = settings.showTodayEvents,
                    palette = palette,
                    onCheckedChange = { show ->
                        onUpdateSettings { it.copy(showTodayEvents = show) }
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                ToggleRow(
                    title = "내일 일정 카드 표시",
                    subtitle = "다음날 예정된 일정을 미리 확인할 수 있는 카드를 표시합니다.",
                    checked = settings.showTomorrowEvents,
                    palette = palette,
                    onCheckedChange = { show ->
                        onUpdateSettings { it.copy(showTomorrowEvents = show) }
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                ToggleRow(
                    title = "할 일 컴팩트 보기",
                    subtitle = "할 일 카드 여백을 줄여 한 화면에 더 많은 투두를 표시합니다.",
                    checked = settings.compactTodoLayout,
                    palette = palette,
                    onCheckedChange = { compact ->
                        onUpdateSettings { it.copy(compactTodoLayout = compact) }
                    }
                )

                if (settings.showWeather) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "기본 날씨 지역 (외부 브리핑에 날씨 없을 때)",
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        OutlinedButton(
                            onClick = onRefreshWeather,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("갱신", fontSize = 11.sp)
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WeatherRegion.entries.forEach { region ->
                            FilterChip(
                                selected = settings.weatherRegion == region,
                                onClick = {
                                    onUpdateSettings { it.copy(weatherRegion = region) }
                                    onRefreshWeather()
                                },
                                label = { Text(region.label, fontSize = 12.sp) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "홈 카드 배치 순서",
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (orderedSections != HomeSection.defaultOrder) {
                        OutlinedButton(
                            onClick = {
                                onUpdateSettings { it.copy(homeSectionOrder = HomeSection.defaultOrder) }
                            },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("기본 순서", fontSize = 11.sp)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    orderedSections.forEachIndexed { index, section ->
                        val isEnabled = when (section) {
                            HomeSection.TODOS -> true
                            HomeSection.WEATHER -> settings.showWeather
                            HomeSection.TODAY_EVENTS -> settings.showTodayEvents
                            HomeSection.TOMORROW_EVENTS -> settings.showTomorrowEvents
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${index + 1}. ${section.label}" + if (!isEnabled) " (숨김)" else "",
                                color = if (isEnabled) palette.textPrimary else palette.textSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            Row {
                                IconButton(
                                    onClick = {
                                        if (index > 0) {
                                            val nextOrder = orderedSections.toMutableList()
                                            val item = nextOrder.removeAt(index)
                                            nextOrder.add(index - 1, item)
                                            onUpdateSettings { it.copy(homeSectionOrder = nextOrder) }
                                        }
                                    },
                                    enabled = index > 0,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowUpward,
                                        contentDescription = "위로 이동",
                                        tint = if (index > 0) palette.accent else palette.textSecondary.copy(alpha = 0.35f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (index < orderedSections.lastIndex) {
                                            val nextOrder = orderedSections.toMutableList()
                                            val item = nextOrder.removeAt(index)
                                            nextOrder.add(index + 1, item)
                                            onUpdateSettings { it.copy(homeSectionOrder = nextOrder) }
                                        }
                                    },
                                    enabled = index < orderedSections.lastIndex,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowDownward,
                                        contentDescription = "아래로 이동",
                                        tint = if (index < orderedSections.lastIndex) palette.accent else palette.textSecondary.copy(alpha = 0.35f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 0-2. 아침 브리핑 알람 (원하는 시간에 브리핑 알람 대체)
        item {
            val presets = listOf(6 to 30, 7 to 0, 7 to 30, 8 to 0, 8 to 30, 9 to 0)
            GlassCard(palette = palette, reduceTransparency = reduceTransparency) {
                SectionHeader("아침 브리핑 알람", palette)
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
                        "매일 ${BriefingEngine.formatAlarmTimeKorean(settings.morningAlarmHour, settings.morningAlarmMinute)}에 브리핑 알람이 울립니다."
                    } else {
                        "켜면 설정한 아침 시간에 브리핑 알람을 보냅니다."
                    },
                    checked = settings.morningAlarmEnabled,
                    palette = palette,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(morningAlarmEnabled = enabled) }
                    }
                )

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
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { (h, m) ->
                        val selected = settings.morningAlarmHour == h && settings.morningAlarmMinute == m
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onUpdateSettings {
                                    it.copy(
                                        morningAlarmEnabled = true,
                                        morningAlarmHour = h,
                                        morningAlarmMinute = m
                                    )
                                }
                            },
                            label = { Text(String.format(Locale.KOREA, "%02d:%02d", h, m), fontSize = 12.sp) }
                        )
                    }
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

        // 1. 칩 문구 · 제목 · 본문 설정
        item {
            GlassCard(palette = palette, reduceTransparency = reduceTransparency) {
                SectionHeader("Now Bar 칩 문구 · 제목 · 본문", palette)
                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "자동 칩 문구 형식 (7자 이내 자동 축약)",
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ChipFormat.entries.forEach { format ->
                        FilterChip(
                            selected = settings.chipFormat == format,
                            onClick = {
                                onUpdateSettings {
                                    it.copy(
                                        chipFormat = format,
                                        useManualOverride = if (format == ChipFormat.MANUAL) true else it.useManualOverride
                                    )
                                }
                            },
                            label = { Text("${format.label} (${format.example})", fontSize = 12.sp) }
                        )
                    }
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

                Spacer(modifier = Modifier.height(12.dp))
                ToggleRow(
                    title = "잠금화면 개인정보 요약 모드",
                    subtitle = "잠금화면에서는 일정 제목 대신 '남은 할 일 · 진행률'만 표시합니다.",
                    checked = settings.hideDetailsOnLockscreen,
                    palette = palette,
                    onCheckedChange = { hide ->
                        onUpdateSettings { it.copy(hideDetailsOnLockscreen = hide) }
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "표시 시간대 정책",
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DisplayWindowPolicy.entries.forEach { policy ->
                        FilterChip(
                            selected = settings.displayWindowPolicy == policy,
                            onClick = {
                                onUpdateSettings { it.copy(displayWindowPolicy = policy) }
                            },
                            label = { Text(policy.label, fontSize = 12.sp) }
                        )
                    }
                }
            }
        }

        // 2. 뮤이 아침 브리핑 연동 (HTTPS API / Drive SAF 파일)
        item {
            GlassCard(palette = palette, reduceTransparency = reduceTransparency) {
                SectionHeader("뮤이 아침 브리핑 연동", palette)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "할 일·일정·날씨를 HTTPS API(myui-status 등) 또는 Google Drive 파일(.json/.md)에서 받아옵니다.",
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                Spacer(modifier = Modifier.height(8.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BriefingSyncSourceMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.syncSourceMode == mode,
                            onClick = {
                                onUpdateSettings { it.copy(syncSourceMode = mode) }
                            },
                            label = { Text(mode.label, fontSize = 12.sp) }
                        )
                    }
                }

                when (settings.syncSourceMode) {
                    BriefingSyncSourceMode.NONE -> {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "현재 외부 연동 없이 기기 캘린더와 직접 입력한 할 일만 사용 중입니다.",
                            color = palette.textSecondary,
                            fontSize = 12.sp
                        )
                    }

                    BriefingSyncSourceMode.HTTPS_API -> {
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

                        Text(
                            text = "인증 방식 (토큰은 이 기기 비공개 저장소에만 보관)",
                            color = palette.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            BriefingAuthMode.entries.forEach { auth ->
                                FilterChip(
                                    selected = settings.syncAuthMode == auth,
                                    onClick = {
                                        onUpdateSettings { it.copy(syncAuthMode = auth) }
                                    },
                                    label = { Text(auth.label, fontSize = 12.sp) }
                                )
                            }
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
                    }

                    BriefingSyncSourceMode.DOCUMENT_FILE -> {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (settings.syncDocumentName.isNotBlank()) {
                                "선택된 파일: ${settings.syncDocumentName}"
                            } else {
                                "선택된 파일이 없습니다. Google Drive 볼트 또는 기기의 .json/.md 브리핑 파일을 선택하세요."
                            },
                            color = palette.textPrimary,
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onPickBriefingDocument,
                                enabled = !briefingSyncState.isSyncing,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Drive / 파일 선택")
                            }
                            if (settings.syncDocumentUri.isNotBlank()) {
                                FilledTonalButton(
                                    onClick = onSyncBriefingNow,
                                    enabled = !briefingSyncState.isSyncing,
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(if (briefingSyncState.isSyncing) "불러오는 중..." else "지금 다시 불러오기")
                                }
                            }
                        }
                    }
                }

                if (settings.syncSourceMode != BriefingSyncSourceMode.NONE) {
                    Spacer(modifier = Modifier.height(10.dp))
                    ToggleRow(
                        title = "15분 주기 자동 브리핑 동기화",
                        subtitle = "WorkManager 갱신 시 최신 브리핑을 자동으로 받아와 병합합니다. 이미 체크한 할 일은 유지됩니다.",
                        checked = settings.syncAutoRefresh,
                        palette = palette,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(syncAutoRefresh = enabled) }
                        }
                    )
                }

                if (settings.lastBriefingSyncStatus.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    val timePrefix = if (settings.lastBriefingSyncAt > 0L) {
                        val formatted = SimpleDateFormat("HH:mm", Locale.KOREA).format(Date(settings.lastBriefingSyncAt))
                        "[$formatted] "
                    } else {
                        ""
                    }
                    Text(
                        text = "$timePrefix${settings.lastBriefingSyncStatus}",
                        color = palette.textPrimary,
                        fontSize = 12.sp
                    )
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

        // 3. 실데이터 · 자동 갱신 · 화면 설정
        item {
            GlassCard(palette = palette, reduceTransparency = reduceTransparency) {
                SectionHeader("자동 갱신 · 실데이터 · 화면", palette)
                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "• 15분 주기 WorkManager 자동 동기화 + 다음 일정/자정 롤오버 AlarmManager 예약\n" +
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

        // 3. 앱 업데이트
        item {
            GlassCard(palette = palette, reduceTransparency = reduceTransparency) {
                SectionHeader("앱 업데이트", palette)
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
                        enabled = !updaterState.isChecking && !updaterState.isDownloading,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(if (updaterState.isChecking) "확인 중..." else "업데이트 확인")
                    }

                    val rel = updaterState.latestRelease
                    if (rel != null && rel.isNewerAvailable && rel.apkDownloadUrl != null) {
                        FilledTonalButton(
                            onClick = { onDownloadAndInstallUpdate(rel) },
                            enabled = !updaterState.isDownloading,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(if (updaterState.isDownloading) "다운로드 중..." else "v${rel.versionName} 설치")
                        }
                    }
                }

                if (updaterState.isDownloading) {
                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { updaterState.downloadProgress },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "APK 다운로드 중 ${(updaterState.downloadProgress * 100).toInt()}%",
                        color = palette.textSecondary,
                        fontSize = 11.sp
                    )
                }

                if (updaterState.needsInstallPermission) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onOpenUnknownSourcesSettings,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("출처를 알 수 없는 앱 설치 허용 열기")
                    }
                }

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

        // 4. Live Update 실시간 진단
        item {
            GlassCard(palette = palette, reduceTransparency = reduceTransparency) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeader("Live Update 실시간 진단", palette)
                    OutlinedButton(
                        onClick = onRefreshDiagnostics,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("새로고침", fontSize = 11.sp)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (diagnostics == null) {
                    Text("진단 정보를 불러오는 중...", color = palette.textSecondary, fontSize = 13.sp)
                } else {
                    DiagnosticRow(
                        label = "기기 API / targetSdk",
                        value = "API ${diagnostics.apiLevel} (Android ${diagnostics.releaseName}) / target ${diagnostics.targetSdk}",
                        ok = diagnostics.apiSupported,
                        palette = palette
                    )
                    DiagnosticRow(
                        label = "알림 권한 / 앱 알림",
                        value = "${if (diagnostics.hasPostNotificationPermission) "허용" else "거부"} · 활성화 ${diagnostics.areNotificationsEnabled}",
                        ok = diagnostics.hasPostNotificationPermission && diagnostics.areNotificationsEnabled,
                        palette = palette
                    )
                    DiagnosticRow(
                        label = "알림 채널 중요도",
                        value = diagnostics.channelImportanceLabel,
                        ok = diagnostics.channelOkForPromotion,
                        palette = palette
                    )
                    DiagnosticRow(
                        label = "canPostPromotedNotifications()",
                        value = diagnostics.canPostPromoted?.toString() ?: "N/A (API < 36)",
                        ok = diagnostics.canPostPromoted == true,
                        palette = palette
                    )
                    DiagnosticRow(
                        label = "hasPromotableCharacteristics()",
                        value = diagnostics.previewHasPromotableCharacteristics?.toString() ?: "N/A",
                        ok = diagnostics.previewHasPromotableCharacteristics == true,
                        palette = palette
                    )
                    DiagnosticRow(
                        label = "실제 승격(FLAG_PROMOTED_ONGOING)",
                        value = when {
                            !diagnostics.isActiveNotificationPosted -> "게시된 알림 없음"
                            diagnostics.isActuallyPromotedFlag == true -> "승격됨 (true)"
                            diagnostics.isActuallyPromotedFlag == false -> "미승격 (false · 개발자 옵션 확인)"
                            else -> "N/A (API < 36)"
                        },
                        ok = diagnostics.isActuallyPromotedFlag == true,
                        palette = palette
                    )
                    DiagnosticRow(
                        label = "배터리 최적화 제외",
                        value = if (diagnostics.isIgnoringBatteryOptimizations) "제외됨 (권장)" else "제한 가능 (절전 해제 권장)",
                        ok = diagnostics.isIgnoringBatteryOptimizations,
                        palette = palette
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onRequestNotificationPermission,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("알림 권한 요청", fontSize = 12.sp)
                    }
                    FilledTonalButton(
                        onClick = onOpenPromotionSettings,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("승격 설정 열기", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = onOpenChannelSettings,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("채널 설정", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = onOpenBatterySettings,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("배터리 최적화 설정", fontSize = 12.sp)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Galaxy S25(One UI 8) 사이드로드 빌드는 개발자 옵션 'Live notifications for all apps'를 켜야 Now Bar에 승격됩니다.",
                    color = palette.textSecondary,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
            }
        }

        // 5. 제품 타깃 및 개인정보 안내
        item {
            GlassCard(palette = palette, reduceTransparency = reduceTransparency) {
                SectionHeader("제품 소개 및 개인정보", palette)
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
                    text = "모든 캘린더 일정과 할 일 데이터는 외부 서버로 전송되지 않고 기기 안에서만 처리됩니다.",
                    color = palette.textSecondary,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, palette: TimeGlassPalette) {
    Text(
        text = title,
        color = palette.textPrimary,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    palette: TimeGlassPalette,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                color = palette.textSecondary,
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun DiagnosticRow(
    label: String,
    value: String,
    ok: Boolean,
    palette: TimeGlassPalette
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = palette.textSecondary,
            fontSize = 12.sp,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            color = if (ok) palette.success else palette.warning,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
