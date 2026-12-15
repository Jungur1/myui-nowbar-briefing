package com.jungur1.todobriefing.ui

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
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
import androidx.compose.material3.Button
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.jungur1.todobriefing.model.BriefingSettings
import com.jungur1.todobriefing.model.BriefingTodo
import com.jungur1.todobriefing.model.CalendarEvent
import com.jungur1.todobriefing.model.SyncedBriefingSnapshot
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
    settings: BriefingSettings,
    syncedSnapshot: SyncedBriefingSnapshot,
    diagnostics: LiveDiagnostics?,
    palette: TimeGlassPalette,
    reduceTransparency: Boolean,
    lastSyncLabel: String,
    onToggleLive: (Boolean) -> Unit,
    onRefreshNow: () -> Unit,
    onRequestCalendarPermission: () -> Unit,
    onToggleTodo: (String) -> Unit,
    onTogglePriority: (String) -> Unit,
    onDeleteTodo: (String) -> Unit,
    onAddTodo: (String, Boolean) -> Unit,
    onAddBulkTodos: (String) -> Unit,
    onOpenSettingsDiagnostics: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var showAddSheet by remember { mutableStateOf(false) }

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
    val keyThreeLines = remember(todos, events, nowMillis, syncedSnapshot.summaryLines) {
        BriefingEngine.buildKeyThreeLines(
            todos = todos,
            events = events,
            nowMillis = nowMillis,
            syncedSummaryLines = syncedSnapshot.summaryLines
        )
    }
    val chipPreview = remember(todos, events, settings, nowMillis, syncedSnapshot.chipText) {
        BriefingEngine.buildChipText(todos, events, settings, nowMillis, syncedSnapshot.chipText)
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
        // 1. 상단 인사 및 Live 제어 헤더
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$dateLabel · ${palette.slot.label}",
                        color = palette.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = palette.slot.greeting,
                        color = palette.textPrimary,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onRefreshNow,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(palette.accentSoft)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "지금 동기화",
                            tint = palette.accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }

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
                }
            }
        }

        // 2. 권한/승격 미충족 시에만 노출되는 1줄 경고 배너
        if (needsSetupWarning) {
            item {
                GlassCard(
                    palette = palette,
                    reduceTransparency = reduceTransparency,
                    cornerRadius = 18.dp,
                    contentPadding = 12.dp,
                    modifier = Modifier.clickable(onClick = onOpenSettingsDiagnostics)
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
                            text = "Now Bar 승격 또는 알림 권한 설정이 필요해요. 탭해서 바로 해결하기",
                            color = palette.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 3. 메인 데일리 브리핑 히어로 카드 (할 일 완료율 진행률 + 핵심 3줄)
        item {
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
                        Text(
                            text = syncedSnapshot.title.ifBlank { "오늘 투두브리핑" },
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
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

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "할 일 완료율에 따라 Now Bar 진행률이 자동으로 올라가요 · $lastSyncLabel",
                    color = palette.textSecondary,
                    fontSize = 11.sp
                )

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "핵심 3줄",
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (syncedSnapshot.summaryLines.isNotEmpty() || syncedSnapshot.events.isNotEmpty()) {
                        val badgeLabel = syncedSnapshot.sourceLabel.ifBlank { "뮤이 브리핑" }
                        Text(
                            text = "연동 · $badgeLabel",
                            color = palette.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))

                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    keyThreeLines.forEachIndexed { idx, line ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(palette.accentSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    color = palette.accent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = line,
                                color = palette.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 4. 오늘의 일정 카드 (CalendarContract 실데이터)
        item {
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
                            imageVector = Icons.Rounded.CalendarMonth,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "오늘 일정",
                            color = palette.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = when {
                            events.isNotEmpty() -> "${events.size}건"
                            diagnostics?.hasCalendarPermission == true -> "0건"
                            else -> "미연동"
                        },
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (events.isEmpty() && diagnostics?.hasCalendarPermission != true) {
                    Text(
                        text = "기기에 동기화된 캘린더를 읽거나 설정에서 뮤이 아침 브리핑을 연동하면 오늘 일정이 자동으로 채워져요.",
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
                        text = "오늘은 등록된 캘린더 일정이 없어요.",
                        color = palette.textSecondary,
                        fontSize = 13.sp
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        events.take(6).forEach { event ->
                            val isPassed = !event.isAllDay && event.endMillis <= nowMillis
                            val isOngoing = !event.isAllDay && event.startMillis <= nowMillis && event.endMillis > nowMillis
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
                                        text = event.title,
                                        color = if (isPassed) palette.textSecondary else palette.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = if (isOngoing) FontWeight.Bold else FontWeight.Medium,
                                        textDecoration = if (isPassed) TextDecoration.LineThrough else TextDecoration.None,
                                        maxLines = 1,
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

        // 5. 할 일 체크 헤더
        item {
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
                    onClick = { showAddSheet = true },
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
            item {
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
                        text = "우측 상단 '할 일 추가'로 오늘 할 일을 넣으면 완료할 때마다 Now Bar 진행률이 올라가요.",
                        color = palette.textSecondary,
                        fontSize = 13.sp
                    )
                }
            }
        } else {
            if (completedCount == todos.size) {
                item {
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
                    cornerRadius = 20.dp,
                    contentPadding = 12.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleTodo(todo.id)
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (todo.isDone) {
                                Icons.Rounded.CheckCircle
                            } else {
                                Icons.Rounded.RadioButtonUnchecked
                            },
                            contentDescription = if (todo.isDone) "완료됨" else "미완료",
                            tint = if (todo.isDone) palette.success else palette.accent,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = todo.title,
                                color = if (todo.isDone) palette.textSecondary else palette.textPrimary,
                                fontSize = 15.sp,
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
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = if (todo.isPriority) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                contentDescription = "핵심 지정",
                                tint = if (todo.isPriority) palette.warning else palette.textSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = { onDeleteTodo(todo.id) },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "삭제",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(19.dp)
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
                    Text("핵심 3줄에 우선 표시", fontSize = 14.sp)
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
