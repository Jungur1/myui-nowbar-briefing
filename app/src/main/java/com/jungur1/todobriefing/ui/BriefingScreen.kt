package com.jungur1.todobriefing.ui

import android.content.ContentUris
import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jungur1.todobriefing.LiveDiagnostics
import com.jungur1.todobriefing.domain.BriefingEngine
import com.jungur1.todobriefing.domain.KoreanLineBreak
import com.jungur1.todobriefing.model.BriefingSettings
import com.jungur1.todobriefing.model.BriefingTodo
import com.jungur1.todobriefing.model.CalendarEvent
import com.jungur1.todobriefing.model.HomeSection
import com.jungur1.todobriefing.model.SyncedBriefingSnapshot
import com.jungur1.todobriefing.model.WeatherInfo
import com.jungur1.todobriefing.ui.components.GlassCard
import com.jungur1.todobriefing.ui.theme.TimeGlassPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BriefingScreen(
    todos: List<BriefingTodo>,
    events: List<CalendarEvent>,
    tomorrowEvents: List<CalendarEvent>,
    weather: WeatherInfo?,
    settings: BriefingSettings,
    syncedSnapshot: SyncedBriefingSnapshot,
    diagnostics: LiveDiagnostics?,
    palette: TimeGlassPalette,
    reduceTransparency: Boolean,
    lastSyncLabel: String,
    onToggleLive: (Boolean) -> Unit,
    onRefreshNow: () -> Unit,
    onRefreshWeather: () -> Unit,
    onRequestCalendarPermission: () -> Unit,
    onToggleTodo: (String) -> Unit,
    onTogglePriority: (String) -> Unit,
    onDeleteTodo: (String) -> Unit,
    onAddTodo: (String, Boolean) -> Unit,
    onAddBulkTodos: (String) -> Unit,
    onOpenScreen: (AppScreen) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var showAddSheet by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }

    val nowMillis = System.currentTimeMillis()
    val dateLabel = remember(nowMillis) {
        SimpleDateFormat("M월 d일 (E)", Locale.KOREA).format(Date(nowMillis))
    }
    val completionPercent = remember(todos) {
        BriefingEngine.calculateTodoCompletionPercent(todos)
    }
    val animatedProgress by animateFloatAsState(
        targetValue = completionPercent / 100f,
        animationSpec = tween(durationMillis = 450),
        label = "todo_progress"
    )
    val completedCount = todos.count { it.isDone }
    val remainingCount = todos.size - completedCount
    val priorityRemaining = todos.count { !it.isDone && it.isPriority }

    val timeCopy = remember(palette.slot, todos, events, tomorrowEvents, weather) {
        BriefingEngine.buildTimeBasedBriefingMessage(
            slot = palette.slot,
            todos = todos,
            events = events,
            tomorrowEvents = tomorrowEvents,
            weather = weather
        )
    }
    val chipPreview = remember(todos, events, settings, nowMillis, syncedSnapshot.chipText) {
        BriefingEngine.buildChipText(todos, events, settings, nowMillis, syncedSnapshot.chipText)
    }
    val orderedSections = remember(settings.homeSectionOrder) {
        HomeSection.normalizeOrder(settings.homeSectionOrder)
    }

    val needsSetupWarning = diagnostics != null && (
        !diagnostics.hasPostNotificationPermission ||
            !diagnostics.channelOkForPromotion ||
            diagnostics.canPostPromoted == false
        )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. 상단 시간대별 인사 문구 및 Live 제어 헤더
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "$dateLabel · ${palette.slot.label}",
                            color = palette.textSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.accentSoft)
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = timeCopy.toneLabel,
                                color = palette.accent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = kw(timeCopy.headline),
                        color = palette.textPrimary,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 40.sp
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = kw(timeCopy.subtext),
                        color = palette.textSecondary,
                        fontSize = 16.sp,
                        lineHeight = 22.sp
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (settings.isLiveEnabled) palette.accent else palette.accentSoft)
                            .clickable { onToggleLive(!settings.isLiveEnabled) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (settings.isLiveEnabled) {
                                Icons.Rounded.NotificationsActive
                            } else {
                                Icons.Rounded.NotificationsOff
                            },
                            contentDescription = "Now Bar 켜기/끄기",
                            tint = if (settings.isLiveEnabled) Color.White else palette.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (settings.isLiveEnabled) "LIVE" else "OFF",
                            color = if (settings.isLiveEnabled) Color.White else palette.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(palette.accentSoft)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "메뉴 (설정 · 진단 · 배치)",
                                tint = palette.accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("지금 새로고침") },
                                leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onRefreshNow()
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("배치 커스터마이징") },
                                leadingIcon = { Icon(Icons.Rounded.Dashboard, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onOpenScreen(AppScreen.LAYOUT)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("설정") },
                                leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onOpenScreen(AppScreen.SETTINGS)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("진단") },
                                leadingIcon = { Icon(Icons.Rounded.MonitorHeart, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onOpenScreen(AppScreen.DIAGNOSTICS)
                                }
                            )
                        }
                    }
                }
            }
        }

        // 1-1. 비 예보 시 우산 안내 (날씨 카드 표시 여부와 무관하게 브리핑에 포함)
        timeCopy.umbrellaLine?.let { umbrella ->
            item(key = "umbrella") {
                GlassCard(
                    palette = palette,
                    reduceTransparency = reduceTransparency,
                    cornerRadius = 18.dp,
                    contentPadding = 12.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Umbrella,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = kw(umbrella),
                            color = palette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 19.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 2. 권한/승격 미충족 시에만 노출되는 1줄 경고 배너
        if (needsSetupWarning) {
            item(key = "setup_warning") {
                GlassCard(
                    palette = palette,
                    reduceTransparency = reduceTransparency,
                    cornerRadius = 18.dp,
                    contentPadding = 12.dp,
                    modifier = Modifier.clickable { onOpenScreen(AppScreen.DIAGNOSTICS) }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = palette.warning,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = kw("Now Bar 승격 또는 알림 권한 설정이 필요해요. 탭해서 진단 열기"),
                            color = palette.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 3. 투두 중심 진행률 히어로 카드 (핵심 3줄 제거)
        item(key = "hero_progress") {
            GlassCard(
                palette = palette,
                reduceTransparency = reduceTransparency
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = syncedSnapshot.title.ifBlank { "오늘 투두브리핑" },
                                color = palette.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (syncedSnapshot.sourceLabel.isNotBlank()) {
                                Text(
                                    text = "· ${syncedSnapshot.sourceLabel}",
                                    color = palette.accent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "$completionPercent%",
                                color = palette.textPrimary,
                                fontSize = 34.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (todos.isEmpty()) "할 일 없음" else "$completedCount/${todos.size} 완료",
                                color = palette.accent,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(bottom = 5.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.accentSoft)
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "칩 · $chipPreview",
                            color = palette.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(CircleShape),
                    color = palette.accent,
                    trackColor = palette.accentSoft,
                    strokeCap = StrokeCap.Round
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val statusSummary = when {
                        todos.isEmpty() -> "할 일을 추가하면 진행률이 반영돼요"
                        remainingCount == 0 -> "오늘 할 일 완료"
                        priorityRemaining > 0 -> "남은 ${remainingCount}건 (우선 ${priorityRemaining}건)"
                        else -> "남은 할 일 ${remainingCount}건"
                    }
                    Text(
                        text = kw("$statusSummary · $lastSyncLabel"),
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        modifier = Modifier.weight(1f)
                    )
                    if (settings.morningAlarmEnabled) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Alarm,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = BriefingEngine.formatAlarmTimeKorean(
                                    settings.morningAlarmHour,
                                    settings.morningAlarmMinute
                                ),
                                color = palette.accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // 4. 사용자 커스터마이징 순서에 따른 홈 섹션 렌더링
        orderedSections.forEach { section ->
            when (section) {
                HomeSection.TODOS -> {
                    todoSectionItems(
                        todos = todos,
                        completedCount = completedCount,
                        compact = settings.compactTodoLayout,
                        palette = palette,
                        reduceTransparency = reduceTransparency,
                        onOpenAddSheet = { showAddSheet = true },
                        onToggleTodo = { id ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleTodo(id)
                        },
                        onTogglePriority = onTogglePriority,
                        onDeleteTodo = onDeleteTodo
                    )
                }

                HomeSection.WEATHER -> {
                    if (settings.showWeather) {
                        item(key = "narrative_weather") {
                            Text(
                                text = kw(
                                    when {
                                        weather?.isRainExpected() == true -> "비 소식이 있습니다. 나갈 때 우산을 챙기세요."
                                        weather?.isSnowExpected() == true -> "눈 소식이 있습니다. 미끄럼에 조심하세요."
                                        weather != null -> "오늘 날씨를 확인해 보세요."
                                        else -> "날씨 정보를 불러오는 중입니다."
                                    }
                                ),
                                color = palette.textPrimary,
                                fontSize = 16.sp,
                                lineHeight = 23.sp,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                        item(key = "section_weather") {
                            WeatherSectionCard(
                                weather = weather,
                                regionLabel = settings.weatherRegion.label,
                                palette = palette,
                                reduceTransparency = reduceTransparency,
                                onRefreshWeather = onRefreshWeather
                            )
                        }
                    }
                }

                HomeSection.TODAY_EVENTS -> {
                    if (settings.showTodayEvents) {
                        item(key = "narrative_today_events") {
                            val upcoming = events.count { it.isAllDay || it.endMillis > nowMillis }
                            Text(
                                text = kw(
                                    if (upcoming > 0) "오늘 일정이 ${upcoming}개 남았습니다."
                                    else "오늘 남은 일정은 없습니다."
                                ),
                                color = palette.textPrimary,
                                fontSize = 16.sp,
                                lineHeight = 23.sp,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                        item(key = "section_today_events") {
                            EventsSectionCard(
                                title = "오늘 일정",
                                emptyText = "오늘은 등록된 캘린더 일정이 없어요.",
                                events = events,
                                nowMillis = nowMillis,
                                highlightStatus = true,
                                hasCalendarPermission = diagnostics?.hasCalendarPermission == true,
                                icon = Icons.Rounded.CalendarMonth,
                                palette = palette,
                                reduceTransparency = reduceTransparency,
                                onRequestCalendarPermission = onRequestCalendarPermission
                            )
                        }
                    }
                }

                HomeSection.TOMORROW_EVENTS -> {
                    if (settings.showTomorrowEvents) {
                        item(key = "section_tomorrow_events") {
                            EventsSectionCard(
                                title = "내일 일정",
                                emptyText = "내일 예정된 일정이 없어요.",
                                events = tomorrowEvents,
                                nowMillis = nowMillis,
                                highlightStatus = false,
                                hasCalendarPermission = diagnostics?.hasCalendarPermission == true,
                                icon = Icons.AutoMirrored.Rounded.EventNote,
                                palette = palette,
                                reduceTransparency = reduceTransparency,
                                onRequestCalendarPermission = onRequestCalendarPermission
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        AddTodoBottomSheet(
            onDismiss = { showAddSheet = false },
            onAddSingle = { title, priority ->
                onAddTodo(title, priority)
                showAddSheet = false
            },
            onAddBulk = { bulk ->
                onAddBulkTodos(bulk)
                showAddSheet = false
            }
        )
    }
}

private fun LazyListScope.todoSectionItems(
    todos: List<BriefingTodo>,
    completedCount: Int,
    compact: Boolean,
    palette: TimeGlassPalette,
    reduceTransparency: Boolean,
    onOpenAddSheet: () -> Unit,
    onToggleTodo: (String) -> Unit,
    onTogglePriority: (String) -> Unit,
    onDeleteTodo: (String) -> Unit
) {
    item(key = "todo_header") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "오늘 할 일 체크",
                color = palette.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            FilledTonalButton(
                onClick = onOpenAddSheet,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("할 일 추가", fontSize = 13.sp)
            }
        }
    }

    if (todos.isEmpty()) {
        item(key = "todo_empty") {
            GlassCard(
                palette = palette,
                reduceTransparency = reduceTransparency
            ) {
                Text(
                    text = "등록된 할 일이 없어요",
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = kw("'할 일 추가'로 오늘 할 일을 넣으면 완료할 때마다 Now Bar 진행률이 올라가요."),
                    color = palette.textSecondary,
                    fontSize = 13.sp
                )
            }
        }
    } else {
        if (completedCount == todos.size) {
            item(key = "todo_all_done") {
                GlassCard(
                    palette = palette,
                    reduceTransparency = reduceTransparency,
                    cornerRadius = 18.dp,
                    contentPadding = 14.dp
                ) {
                    Text(
                        text = "오늘 할 일을 모두 완료했어요! (100%)",
                        color = palette.success,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        items(todos, key = { it.id }) { todo ->
            GlassCard(
                palette = palette,
                reduceTransparency = reduceTransparency,
                cornerRadius = if (compact) 16.dp else 20.dp,
                contentPadding = if (compact) 9.dp else 12.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleTodo(todo.id) },
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = if (todo.isDone) {
                            Icons.Rounded.CheckCircle
                        } else {
                            Icons.Rounded.RadioButtonUnchecked
                        },
                        contentDescription = if (todo.isDone) "완료됨" else "미완료",
                        tint = if (todo.isDone) palette.success else palette.accent,
                        modifier = Modifier.size(if (compact) 21.dp else 24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = kw(todo.title),
                            color = if (todo.isDone) palette.textSecondary else palette.textPrimary,
                            fontSize = if (compact) 14.sp else 15.sp,
                            fontWeight = if (todo.isPriority && !todo.isDone) FontWeight.SemiBold else FontWeight.Normal,
                            textDecoration = if (todo.isDone) TextDecoration.LineThrough else TextDecoration.None
                        )
                        if (!todo.due.isNullOrBlank()) {
                            Text(
                                text = "마감 ${todo.due}",
                                color = if (todo.isDone) palette.textSecondary else palette.accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    IconButton(
                        onClick = { onTogglePriority(todo.id) },
                        modifier = Modifier.size(if (compact) 30.dp else 34.dp)
                    ) {
                        Icon(
                            imageVector = if (todo.isPriority) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                            contentDescription = "우선 지정",
                            tint = if (todo.isPriority) palette.warning else palette.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = { onDeleteTodo(todo.id) },
                        modifier = Modifier.size(if (compact) 30.dp else 34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "삭제",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WeatherSectionCard(
    weather: WeatherInfo?,
    regionLabel: String,
    palette: TimeGlassPalette,
    reduceTransparency: Boolean,
    onRefreshWeather: () -> Unit
) {
    GlassCard(
        palette = palette,
        reduceTransparency = reduceTransparency
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WbSunny,
                    contentDescription = null,
                    tint = palette.warning,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "오늘 날씨",
                    color = palette.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = weather?.locationName?.ifBlank { regionLabel } ?: regionLabel,
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                IconButton(
                    onClick = onRefreshWeather,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "날씨 새로고침",
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (weather == null || !weather.hasData()) {
            Text(
                text = "날씨 정보를 아직 불러오지 못했어요.",
                color = palette.textSecondary,
                fontSize = 13.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            FilledTonalButton(
                onClick = onRefreshWeather,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("날씨 불러오기", fontSize = 12.sp)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    if (weather.currentTempC != null) {
                        Text(
                            text = "${weather.currentTempC}°",
                            color = palette.textPrimary,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        text = weather.conditionText.ifBlank { "날씨" },
                        color = palette.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }

                if (weather.minTempC != null && weather.maxTempC != null) {
                    Text(
                        text = "최저 ${weather.minTempC}° / 최고 ${weather.maxTempC}°",
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
            }

            if (weather.detail.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = kw(weather.detail),
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
        }
    }
}

@Composable
private fun EventsSectionCard(
    title: String,
    emptyText: String,
    events: List<CalendarEvent>,
    nowMillis: Long,
    highlightStatus: Boolean,
    hasCalendarPermission: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    palette: TimeGlassPalette,
    reduceTransparency: Boolean,
    onRequestCalendarPermission: () -> Unit
) {
    GlassCard(
        palette = palette,
        reduceTransparency = reduceTransparency
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    color = palette.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = when {
                    events.isNotEmpty() -> "${events.size}건"
                    hasCalendarPermission -> "0건"
                    else -> "미연동"
                },
                color = palette.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (events.isEmpty() && !hasCalendarPermission) {
            Text(
                text = kw("기기에 동기화된 캘린더를 읽거나 설정에서 브리핑 파일을 연동하면 일정이 자동으로 채워져요."),
                color = palette.textSecondary,
                fontSize = 13.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
            FilledTonalButton(
                onClick = onRequestCalendarPermission,
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("캘린더 연동하기")
            }
        } else if (events.isEmpty()) {
            Text(
                text = emptyText,
                color = palette.textSecondary,
                fontSize = 13.sp
            )
        } else {
            var expanded by remember(title) { mutableStateOf(false) }
            val visibleEvents = if (expanded) events else events.take(3)
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                visibleEvents.forEach { event ->
                    val isPassed = highlightStatus && !event.isAllDay && event.endMillis <= nowMillis
                    val isOngoing = highlightStatus && !event.isAllDay && event.startMillis <= nowMillis && event.endMillis > nowMillis
                    val timeText = if (event.isAllDay) {
                        "종일"
                    } else {
                        "${BriefingEngine.formatTimeHm(event.startMillis)} - ${BriefingEngine.formatTimeHm(event.endMillis)}"
                    }
                    val context = LocalContext.current
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.id)
                                val intent = Intent(Intent.ACTION_VIEW, uri)
                                    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.startMillis)
                                    .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.endMillis)
                                runCatching { context.startActivity(intent) }
                            },
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(38.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(
                                    when {
                                        isOngoing -> palette.danger
                                        isPassed -> palette.textSecondary.copy(alpha = 0.35f)
                                        else -> palette.accent
                                    }
                                )
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = kw(event.title),
                                color = if (isPassed) palette.textSecondary else palette.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                textDecoration = if (isPassed) TextDecoration.LineThrough else TextDecoration.None,
                                lineHeight = 21.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append(timeText)
                                    if (!event.location.isNullOrBlank()) append("  ${event.location}")
                                },
                                color = palette.textSecondary,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            if (events.size > 3) {
                Spacer(modifier = Modifier.height(14.dp))
                val context = LocalContext.current
                FilledTonalButton(
                    onClick = {
                        val builder = CalendarContract.CONTENT_URI.buildUpon().appendPath("time")
                        ContentUris.appendId(builder, nowMillis)
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, builder.build()))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text("일정 모두 보기")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BriefingScreen(
    todos: List<BriefingTodo>,
    events: List<CalendarEvent>,
    tomorrowEvents: List<CalendarEvent>,
    weather: WeatherInfo?,
    settings: BriefingSettings,
    syncedSnapshot: SyncedBriefingSnapshot,
    diagnostics: LiveDiagnostics?,
    palette: TimeGlassPalette,
    reduceTransparency: Boolean,
    lastSyncLabel: String,
    onToggleLive: (Boolean) -> Unit,
    onRefreshNow: () -> Unit,
    onRefreshWeather: () -> Unit,
    onRequestCalendarPermission: () -> Unit,
    onToggleTodo: (String) -> Unit,
    onTogglePriority: (String) -> Unit,
    onDeleteTodo: (String) -> Unit,
    onAddTodo: (String, Boolean) -> Unit,
    onAddBulkTodos: (String) -> Unit,
    onOpenScreen: (AppScreen) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var showAddSheet by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }

    val nowMillis = System.currentTimeMillis()
    val dateLabel = remember(nowMillis) {
        SimpleDateFormat("M월 d일 (E)", Locale.KOREA).format(Date(nowMillis))
    }
    val completionPercent = remember(todos) {
        BriefingEngine.calculateTodoCompletionPercent(todos)
    }
    val animatedProgress by animateFloatAsState(
        targetValue = completionPercent / 100f,
        animationSpec = tween(durationMillis = 450),
        label = "todo_progress"
    )
    val completedCount = todos.count { it.isDone }
    val remainingCount = todos.size - completedCount
    val priorityRemaining = todos.count { !it.isDone && it.isPriority }

    val timeCopy = remember(palette.slot, todos, events, tomorrowEvents, weather) {
        BriefingEngine.buildTimeBasedBriefingMessage(
            slot = palette.slot,
            todos = todos,
            events = events,
            tomorrowEvents = tomorrowEvents,
            weather = weather
        )
    }
    val chipPreview = remember(todos, events, settings, nowMillis, syncedSnapshot.chipText) {
        BriefingEngine.buildChipText(todos, events, settings, nowMillis, syncedSnapshot.chipText)
    }
    val orderedSections = remember(settings.homeSectionOrder) {
        HomeSection.normalizeOrder(settings.homeSectionOrder)
    }

    val needsSetupWarning = diagnostics != null && (
        !diagnostics.hasPostNotificationPermission ||
            !diagnostics.channelOkForPromotion ||
            diagnostics.canPostPromoted == false
        )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. 상단 시간대별 인사 문구 및 Live 제어 헤더
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "$dateLabel · ${palette.slot.label}",
                            color = palette.textSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.accentSoft)
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = timeCopy.toneLabel,
                                color = palette.accent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = kw(timeCopy.headline),
                        color = palette.textPrimary,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 40.sp
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = kw(timeCopy.subtext),
                        color = palette.textSecondary,
                        fontSize = 16.sp,
                        lineHeight = 22.sp
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (settings.isLiveEnabled) palette.accent else palette.accentSoft)
                            .clickable { onToggleLive(!settings.isLiveEnabled) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (settings.isLiveEnabled) {
                                Icons.Rounded.NotificationsActive
                            } else {
                                Icons.Rounded.NotificationsOff
                            },
                            contentDescription = "Now Bar 켜기/끄기",
                            tint = if (settings.isLiveEnabled) Color.White else palette.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (settings.isLiveEnabled) "LIVE" else "OFF",
                            color = if (settings.isLiveEnabled) Color.White else palette.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(palette.accentSoft)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "메뉴 (설정 · 진단 · 배치)",
                                tint = palette.accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("지금 새로고침") },
                                leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onRefreshNow()
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("배치 커스터마이징") },
                                leadingIcon = { Icon(Icons.Rounded.Dashboard, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onOpenScreen(AppScreen.LAYOUT)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("설정") },
                                leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onOpenScreen(AppScreen.SETTINGS)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("진단") },
                                leadingIcon = { Icon(Icons.Rounded.MonitorHeart, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onOpenScreen(AppScreen.DIAGNOSTICS)
                                }
                            )
                        }
                    }
                }
            }
        }

        // 1-1. 비 예보 시 우산 안내 (날씨 카드 표시 여부와 무관하게 브리핑에 포함)
        timeCopy.umbrellaLine?.let { umbrella ->
            item(key = "umbrella") {
                GlassCard(
                    palette = palette,
                    reduceTransparency = reduceTransparency,
                    cornerRadius = 18.dp,
                    contentPadding = 12.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Umbrella,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = kw(umbrella),
                            color = palette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 19.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 2. 권한/승격 미충족 시에만 노출되는 1줄 경고 배너
        if (needsSetupWarning) {
            item(key = "setup_warning") {
                GlassCard(
                    palette = palette,
                    reduceTransparency = reduceTransparency,
                    cornerRadius = 18.dp,
                    contentPadding = 12.dp,
                    modifier = Modifier.clickable { onOpenScreen(AppScreen.DIAGNOSTICS) }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = palette.warning,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = kw("Now Bar 승격 또는 알림 권한 설정이 필요해요. 탭해서 진단 열기"),
                            color = palette.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 3. 투두 중심 진행률 히어로 카드 (핵심 3줄 제거)
        item(key = "hero_progress") {
            GlassCard(
                palette = palette,
                reduceTransparency = reduceTransparency
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = syncedSnapshot.title.ifBlank { "오늘 투두브리핑" },
                                color = palette.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (syncedSnapshot.sourceLabel.isNotBlank()) {
                                Text(
                                    text = "· ${syncedSnapshot.sourceLabel}",
                                    color = palette.accent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "$completionPercent%",
                                color = palette.textPrimary,
                                fontSize = 34.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (todos.isEmpty()) "할 일 없음" else "$completedCount/${todos.size} 완료",
                                color = palette.accent,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(bottom = 5.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.accentSoft)
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "칩 · $chipPreview",
                            color = palette.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(CircleShape),
                    color = palette.accent,
                    trackColor = palette.accentSoft,
                    strokeCap = StrokeCap.Round
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val statusSummary = when {
                        todos.isEmpty() -> "할 일을 추가하면 진행률이 반영돼요"
                        remainingCount == 0 -> "오늘 할 일 완료"
                        priorityRemaining > 0 -> "남은 ${remainingCount}건 (우선 ${priorityRemaining}건)"
                        else -> "남은 할 일 ${remainingCount}건"
                    }
                    Text(
                        text = kw("$statusSummary · $lastSyncLabel"),
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        modifier = Modifier.weight(1f)
                    )
                    if (settings.morningAlarmEnabled) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Alarm,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = BriefingEngine.formatAlarmTimeKorean(
                                    settings.morningAlarmHour,
                                    settings.morningAlarmMinute
                                ),
                                color = palette.accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // 4. 사용자 커스터마이징 순서에 따른 홈 섹션 렌더링
        orderedSections.forEach { section ->
            when (section) {
                HomeSection.TODOS -> {
                    todoSectionItems(
                        todos = todos,
                        completedCount = completedCount,
                        compact = settings.compactTodoLayout,
                        palette = palette,
                        reduceTransparency = reduceTransparency,
                        onOpenAddSheet = { showAddSheet = true },
                        onToggleTodo = { id ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleTodo(id)
                        },
                        onTogglePriority = onTogglePriority,
                        onDeleteTodo = onDeleteTodo
                    )
                }

                HomeSection.WEATHER -> {
                    if (settings.showWeather) {
                        item(key = "narrative_weather") {
                            Text(
                                text = kw(
                                    when {
                                        weather?.isRainExpected() == true -> "비 소식이 있습니다. 나갈 때 우산을 챙기세요."
                                        weather?.isSnowExpected() == true -> "눈 소식이 있습니다. 미끄럼에 조심하세요."
                                        weather != null -> "오늘 날씨를 확인해 보세요."
                                        else -> "날씨 정보를 불러오는 중입니다."
                                    }
                                ),
                                color = palette.textPrimary,
                                fontSize = 16.sp,
                                lineHeight = 23.sp,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                        item(key = "section_weather") {
                            WeatherSectionCard(
                                weather = weather,
                                regionLabel = settings.weatherRegion.label,
                                palette = palette,
                                reduceTransparency = reduceTransparency,
                                onRefreshWeather = onRefreshWeather
                            )
                        }
                    }
                }

                HomeSection.TODAY_EVENTS -> {
                    if (settings.showTodayEvents) {
                        item(key = "narrative_today_events") {
                            val upcoming = events.count { it.isAllDay || it.endMillis > nowMillis }
                            Text(
                                text = kw(
                                    if (upcoming > 0) "오늘 일정이 ${upcoming}개 남았습니다."
                                    else "오늘 남은 일정은 없습니다."
                                ),
                                color = palette.textPrimary,
                                fontSize = 16.sp,
                                lineHeight = 23.sp,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                        item(key = "section_today_events") {
                            EventsSectionCard(
                                title = "오늘 일정",
                                emptyText = "오늘은 등록된 캘린더 일정이 없어요.",
                                events = events,
                                nowMillis = nowMillis,
                                highlightStatus = true,
                                hasCalendarPermission = diagnostics?.hasCalendarPermission == true,
                                icon = Icons.Rounded.CalendarMonth,
                                palette = palette,
                                reduceTransparency = reduceTransparency,
                                onRequestCalendarPermission = onRequestCalendarPermission
                            )
                        }
                    }
                }

                HomeSection.TOMORROW_EVENTS -> {
                    if (settings.showTomorrowEvents) {
                        item(key = "section_tomorrow_events") {
                            EventsSectionCard(
                                title = "내일 일정",
                                emptyText = "내일 예정된 일정이 없어요.",
                                events = tomorrowEvents,
                                nowMillis = nowMillis,
                                highlightStatus = false,
                                hasCalendarPermission = diagnostics?.hasCalendarPermission == true,
                                icon = Icons.AutoMirrored.Rounded.EventNote,
                                palette = palette,
                                reduceTransparency = reduceTransparency,
                                onRequestCalendarPermission = onRequestCalendarPermission
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        AddTodoBottomSheet(
            onDismiss = { showAddSheet = false },
            onAddSingle = { title, priority ->
                onAddTodo(title, priority)
                showAddSheet = false
            },
            onAddBulk = { bulk ->
                onAddBulkTodos(bulk)
                showAddSheet = false
            }
        )
    }
}

private fun LazyListScope.todoSectionItems(
    todos: List<BriefingTodo>,
    completedCount: Int,
    compact: Boolean,
    palette: TimeGlassPalette,
    reduceTransparency: Boolean,
    onOpenAddSheet: () -> Unit,
    onToggleTodo: (String) -> Unit,
    onTogglePriority: (String) -> Unit,
    onDeleteTodo: (String) -> Unit
) {
    item(key = "todo_header") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "오늘 할 일 체크",
                color = palette.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            FilledTonalButton(
                onClick = onOpenAddSheet,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("할 일 추가", fontSize = 13.sp)
            }
        }
    }

    if (todos.isEmpty()) {
        item(key = "todo_empty") {
            GlassCard(
                palette = palette,
                reduceTransparency = reduceTransparency
            ) {
                Text(
                    text = "등록된 할 일이 없어요",
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = kw("'할 일 추가'로 오늘 할 일을 넣으면 완료할 때마다 Now Bar 진행률이 올라가요."),
                    color = palette.textSecondary,
                    fontSize = 13.sp
                )
            }
        }
    } else {
        if (completedCount == todos.size) {
            item(key = "todo_all_done") {
                GlassCard(
                    palette = palette,
                    reduceTransparency = reduceTransparency,
                    cornerRadius = 18.dp,
                    contentPadding = 14.dp
                ) {
                    Text(
                        text = "오늘 할 일을 모두 완료했어요! (100%)",
                        color = palette.success,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        items(todos, key = { it.id }) { todo ->
            GlassCard(
                palette = palette,
                reduceTransparency = reduceTransparency,
                cornerRadius = if (compact) 16.dp else 20.dp,
                contentPadding = if (compact) 9.dp else 12.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleTodo(todo.id) },
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = if (todo.isDone) {
                            Icons.Rounded.CheckCircle
                        } else {
                            Icons.Rounded.RadioButtonUnchecked
                        },
                        contentDescription = if (todo.isDone) "완료됨" else "미완료",
                        tint = if (todo.isDone) palette.success else palette.accent,
                        modifier = Modifier.size(if (compact) 21.dp else 24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = kw(todo.title),
                            color = if (todo.isDone) palette.textSecondary else palette.textPrimary,
                            fontSize = if (compact) 14.sp else 15.sp,
                            fontWeight = if (todo.isPriority && !todo.isDone) FontWeight.SemiBold else FontWeight.Normal,
                            textDecoration = if (todo.isDone) TextDecoration.LineThrough else TextDecoration.None
                        )
                        if (!todo.due.isNullOrBlank()) {
                            Text(
                                text = "마감 ${todo.due}",
                                color = if (todo.isDone) palette.textSecondary else palette.accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    IconButton(
                        onClick = { onTogglePriority(todo.id) },
                        modifier = Modifier.size(if (compact) 30.dp else 34.dp)
                    ) {
                        Icon(
                            imageVector = if (todo.isPriority) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                            contentDescription = "우선 지정",
                            tint = if (todo.isPriority) palette.warning else palette.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = { onDeleteTodo(todo.id) },
                        modifier = Modifier.size(if (compact) 30.dp else 34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "삭제",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WeatherSectionCard(
    weather: WeatherInfo?,
    regionLabel: String,
    palette: TimeGlassPalette,
    reduceTransparency: Boolean,
    onRefreshWeather: () -> Unit
) {
    GlassCard(
        palette = palette,
        reduceTransparency = reduceTransparency
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WbSunny,
                    contentDescription = null,
                    tint = palette.warning,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "오늘 날씨",
                    color = palette.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = weather?.locationName?.ifBlank { regionLabel } ?: regionLabel,
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                IconButton(
                    onClick = onRefreshWeather,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "날씨 새로고침",
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (weather == null || !weather.hasData()) {
            Text(
                text = "날씨 정보를 아직 불러오지 못했어요.",
                color = palette.textSecondary,
                fontSize = 13.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            FilledTonalButton(
                onClick = onRefreshWeather,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("날씨 불러오기", fontSize = 12.sp)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    if (weather.currentTempC != null) {
                        Text(
                            text = "${weather.currentTempC}°",
                            color = palette.textPrimary,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        text = weather.conditionText.ifBlank { "날씨" },
                        color = palette.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }

                if (weather.minTempC != null && weather.maxTempC != null) {
                    Text(
                        text = "최저 ${weather.minTempC}° / 최고 ${weather.maxTempC}°",
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
            }

            if (weather.detail.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = kw(weather.detail),
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
        }
    }
}

@Composable
private fun EventsSectionCard(
    title: String,
    emptyText: String,
    events: List<CalendarEvent>,
    nowMillis: Long,
    highlightStatus: Boolean,
    hasCalendarPermission: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    palette: TimeGlassPalette,
    reduceTransparency: Boolean,
    onRequestCalendarPermission: () -> Unit
) {
    GlassCard(
        palette = palette,
        reduceTransparency = reduceTransparency
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    color = palette.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = when {
                    events.isNotEmpty() -> "${events.size}건"
                    hasCalendarPermission -> "0건"
                    else -> "미연동"
                },
                color = palette.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (events.isEmpty() && !hasCalendarPermission) {
            Text(
                text = kw("기기에 동기화된 캘린더를 읽거나 설정에서 브리핑 파일을 연동하면 일정이 자동으로 채워져요."),
                color = palette.textSecondary,
                fontSize = 13.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
            FilledTonalButton(
                onClick = onRequestCalendarPermission,
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("캘린더 연동하기")
            }
        } else if (events.isEmpty()) {
            Text(
                text = emptyText,
                color = palette.textSecondary,
                fontSize = 13.sp
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                events.take(6).forEach { event ->
                    val isPassed = highlightStatus && !event.isAllDay && event.endMillis <= nowMillis
                    val isOngoing = highlightStatus && !event.isAllDay && event.startMillis <= nowMillis && event.endMillis > nowMillis
                    val timeText = if (event.isAllDay) {
                        "종일"
                    } else {
                        BriefingEngine.formatTimeHm(event.startMillis)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    when {
                                        isOngoing -> palette.accent
                                        isPassed -> palette.accentSoft.copy(alpha = 0.45f)
                                        else -> palette.accentSoft
                                    }
                                )
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = timeText,
                                color = if (isOngoing) Color.White else palette.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = kw(event.title),
                                color = if (isPassed) palette.textSecondary else palette.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = if (isOngoing) FontWeight.Bold else FontWeight.Medium,
                                textDecoration = if (isPassed) TextDecoration.LineThrough else TextDecoration.None,
                                lineHeight = 19.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!event.location.isNullOrBlank()) {
                                Text(
                                    text = event.location,
                                    color = palette.textSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddTodoBottomSheet(
    onDismiss: () -> Unit,
    onAddSingle: (String, Boolean) -> Unit,
    onAddBulk: (String) -> Unit
) {
    var modeTab by remember { mutableIntStateOf(0) }
    var singleTitle by remember { mutableStateOf("") }
    var isPriority by remember { mutableStateOf(false) }
    var bulkText by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Text(
                text = "할 일 추가",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(10.dp))

            TabRow(selectedTabIndex = modeTab) {
                Tab(selected = modeTab == 0, onClick = { modeTab = 0 }, text = { Text("한 건 추가") })
                Tab(selected = modeTab == 1, onClick = { modeTab = 1 }, text = { Text("텍스트 붙여넣기") })
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (modeTab == 0) {
                OutlinedTextField(
                    value = singleTitle,
                    onValueChange = { singleTitle = it },
                    label = { Text("할 일 내용") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("우선 할 일로 지정", fontSize = 14.sp)
                    Switch(checked = isPriority, onCheckedChange = { isPriority = it })
                }
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = { onAddSingle(singleTitle, isPriority) },
                    enabled = singleTitle.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors()
                ) {
                    Text("추가하고 Now Bar 반영")
                }
            } else {
                OutlinedTextField(
                    value = bulkText,
                    onValueChange = { bulkText = it },
                    label = { Text("브리핑/할 일 목록 붙여넣기 (줄바꿈 구분)") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = { onAddBulk(bulkText) },
                    enabled = bulkText.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("여러 건 한 번에 추가")
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

/** 한국어 어절 단위 줄바꿈 (단어 중간에서 끊기지 않게) */
private fun kw(text: String): String = KoreanLineBreak.keepWords(text)
