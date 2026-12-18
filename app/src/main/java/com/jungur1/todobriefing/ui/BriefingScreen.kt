package com.jungur1.todobriefing.ui

import android.app.TimePickerDialog
import android.content.ContentUris
import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import kotlin.math.abs
import kotlin.math.sign
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import java.time.LocalDate
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch

import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import com.jungur1.todobriefing.domain.canReschedule
import com.jungur1.todobriefing.domain.forDate
import com.jungur1.todobriefing.domain.todoIndex
import com.jungur1.todobriefing.domain.categoryName
import com.jungur1.todobriefing.domain.categoryDraft
import com.jungur1.todobriefing.domain.CategoryDraft
import com.jungur1.todobriefing.domain.reconcileOrder
import com.jungur1.todobriefing.domain.orderedRows
import com.jungur1.todobriefing.model.RowAction
import com.jungur1.todobriefing.model.BriefingSettings
import com.jungur1.todobriefing.model.BriefingTodo
import com.jungur1.todobriefing.model.CalendarEvent
import com.jungur1.todobriefing.model.DailyCompletionRecord
import com.jungur1.todobriefing.model.HomeSection
import com.jungur1.todobriefing.model.CalendarLoadStatus
import com.jungur1.todobriefing.model.SyncedBriefingSnapshot
import com.jungur1.todobriefing.model.WeatherInfo
import com.jungur1.todobriefing.model.WeeklyCompletionDay
import com.jungur1.todobriefing.ui.components.GlassCard
import com.jungur1.todobriefing.ui.theme.ProgressShape
import com.jungur1.todobriefing.ui.theme.TimeGlassPalette
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class QuickCaptureRequest(
    val id: Long,
    val isBulk: Boolean,
    val initialText: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BriefingScreen(
    saveRows: (List<String>) -> Unit,
    saveOrder: (List<String>, List<HomeSection>) -> Unit,
    allTodos: List<BriefingTodo>,
    onMoveList: (Set<String>, String?, Int?) -> Unit,
    pendingDone: Map<String, Boolean>, scheduled: List<BriefingTodo>, todos: List<BriefingTodo>,
    events: List<CalendarEvent>,
    tomorrowEvents: List<CalendarEvent>,
    weather: WeatherInfo?,
    settings: BriefingSettings,
    syncedSnapshot: SyncedBriefingSnapshot,
    completionHistory: List<DailyCompletionRecord> = emptyList(),
    diagnostics: LiveDiagnostics?,
    palette: TimeGlassPalette,
    reduceTransparency: Boolean,
    lastSyncLabel: String,
    todayCalendarStatus: CalendarLoadStatus = CalendarLoadStatus.OK,
    tomorrowCalendarStatus: CalendarLoadStatus = CalendarLoadStatus.OK,
    nowMillis: Long = System.currentTimeMillis(),
    quickCaptureRequest: QuickCaptureRequest? = null,
    onQuickCaptureConsumed: () -> Unit = {},
    onToggleLive: (Boolean) -> Unit,
    onRefreshNow: () -> Unit,
    onRefreshWeather: () -> Unit,
    onRequestCalendarPermission: () -> Unit,
    onToggleTodo: (String) -> Unit,
    onTogglePriority: (String) -> Unit,
    onDeleteTodo: (String) -> Unit,
    onCreateRows: (List<BriefingTodo>)->Unit,
    onShift: (Set<String>,String)->Unit,
    onEditTodo: (BriefingTodo) -> Unit,
    onAddTodo: (String, Boolean, String?, Boolean, String, String?, Int?) -> Unit,
    onAddBulkTodos: (String, String, String?, Int?, Boolean, Boolean) -> Unit,
    onCloseOutDay: (Set<String>) -> Unit = {},
    onOpenScreen: (AppScreen) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var addCategory by remember { mutableStateOf<CategoryDraft?>(null) }
    var changeCategory by remember { mutableStateOf<String?>(null) }
    var showAddSheet by remember { mutableStateOf(false) }
    var addSheetInitialBulk by remember { mutableStateOf(false) }
    var addSheetInitialText by remember { mutableStateOf("") }
    var menuExpanded by remember { mutableStateOf(false) }
    var tab by androidx.compose.runtime.saveable.rememberSaveable(settings.bottomTabs) { mutableStateOf(DayTab.entries.find { settings.bottomTabs && it.name == settings.controls.start && it.name in settings.controls.tabs } ?: DayTab.HOME) }
    val todoExpanded = tab == DayTab.CALENDAR
    var editingTodo by remember { mutableStateOf<BriefingTodo?>(null) }

    LaunchedEffect(quickCaptureRequest?.id) {
        if (quickCaptureRequest != null) {
            tab = DayTab.HOME
            addCategory = null
            addSheetInitialBulk = quickCaptureRequest.isBulk
            addSheetInitialText = quickCaptureRequest.initialText
            showAddSheet = true
            onQuickCaptureConsumed()
        }
    }

    val currentHour = remember(nowMillis) {
        Calendar.getInstance().apply { timeInMillis = nowMillis }.get(Calendar.HOUR_OF_DAY)
    }
    val todayDateKey = remember(nowMillis) {
        BriefingEngine.formatTodayDateKey(nowMillis)
    }
    var selected by androidx.compose.runtime.saveable.rememberSaveable(todayDateKey) { mutableStateOf(todayDateKey) }
    LaunchedEffect(tab, todayDateKey) { if(tab==DayTab.HOME) selected=todayDateKey }
    fun switch(dest:DayTab) {
        if (dest == DayTab.HOME) selected = todayDateKey
        tab = dest
    }
    var marked by remember(selected, todoExpanded) { mutableStateOf(setOf<String>()) }
    var folded by remember(selected,settings.controls.folded) { mutableStateOf(settings.controls.folded) }
    val context = LocalContext.current
    val visibleMonth = selected.take(7)
    var summary by remember(visibleMonth, todoExpanded) { mutableStateOf<org.json.JSONObject?>(null) }
    androidx.compose.runtime.LaunchedEffect(todoExpanded, selected, settings.todoServerEnabled) {
        if (todoExpanded && settings.todoServerEnabled) {
            val result = com.jungur1.todobriefing.scheduler.BriefingScheduler.syncTodoServer(
                context, selected = selected, month = visibleMonth.takeIf { summary == null })
            if (result is com.jungur1.todobriefing.sync.TodoServerOutcome.Success)
                result.meta.days?.let { summary = it }
        }
    }
    val index = remember(allTodos) { todoIndex(allTodos) }
    val calendarIndex = remember(index, settings.planner.hidden) {
        if (settings.planner.hidden.isEmpty()) index else todoIndex(allTodos.filterNot { it.categoryName in settings.planner.hidden })
    }
    val dayItems = remember(calendarIndex, selected, todayDateKey) { calendarIndex.day(selected, todayDateKey) }


    val dateLabel = remember(nowMillis) {
        SimpleDateFormat("M월 d일 (E)", Locale.KOREA).format(Date(nowMillis))
    }
    val completionPercent = remember(todos) {
        BriefingEngine.calculateTodoCompletionPercent(todos)
    }
    val animatedProgress by animateFloatAsState(
        targetValue = completionPercent / 100f,
        animationSpec = tween(durationMillis = settings.personal.duration(450)),
        label = "todo_progress"
    )
    val completedCount = todos.count { it.isDone }
    val remainingCount = todos.size - completedCount
    val priorityRemaining = todos.count { !it.isDone && it.isPriority }

    val showDayCloseCard = remember(currentHour, todayDateKey, settings.dayClosedDate, todos) {
        BriefingEngine.shouldShowDayCloseCard(currentHour, todayDateKey, settings.dayClosedDate, todos)
    }
    val streakDays = remember(completionHistory, todayDateKey, todos) {
        BriefingEngine.calculateStreakDays(completionHistory, todayDateKey, todos)
    }
    val weeklyBars = remember(completionHistory, todayDateKey, todos) {
        BriefingEngine.buildWeeklyCompletionBars(completionHistory, todayDateKey, todos)
    }

    val timeCopy = remember(palette.slot, todos, events, tomorrowEvents, weather) {
        BriefingEngine.buildTimeBasedBriefingMessage(
            slot = palette.slot,
            todos = todos,
            events = events,
            tomorrowEvents = tomorrowEvents,
            weather = weather
        )
    }
    val next = BriefingEngine.findNextUpcomingEvent(events, nowMillis)
    val headerHint = timeCopy.umbrellaLine ?: when {
        next != null && next.startMillis > nowMillis ->
            "다음 일정 · " + java.text.SimpleDateFormat("HH:mm", Locale.KOREA).format(java.util.Date(next.startMillis)) + " " + next.title
        tomorrowEvents.isNotEmpty() -> "내일 일정 · " + tomorrowEvents.minBy { it.startMillis }.title
        else -> ""
    }
    val focusLines = remember(todos, events, nowMillis, syncedSnapshot.summaryLines, headerHint) {
        BriefingEngine.buildFocusLines(todos, events, nowMillis, syncedSnapshot.summaryLines, headerHint)
    }
    val orderedSections = remember(settings.homeSectionOrder) {
        HomeSection.normalizeOrder(settings.homeSectionOrder)
    }

    val needsSetupWarning = diagnostics != null && (
        !diagnostics.hasPostNotificationPermission ||
            !diagnostics.channelOkForPromotion ||
            diagnostics.canPostPromoted == false
        )

    val freshnessLabel = remember(syncedSnapshot.date, settings.lastBriefingSyncAt, nowMillis) {
        BriefingEngine.buildBriefingFreshnessLabel(syncedSnapshot.date, settings.lastBriefingSyncAt, nowMillis)
    }

    val categories = remember(settings.categoryOrder, allTodos) {
        reconcileOrder(settings.categoryOrder, index.categories.keys)
    }
    val homeScroll = androidx.compose.foundation.lazy.rememberLazyListState()
    val todoScroll = androidx.compose.foundation.lazy.rememberLazyListState()
    var arranging by remember { mutableStateOf(false) }
    if (arranging) {
        val rank = settings.controls.taskOrder.withIndex().associate { it.value to it.index }
        val rows = orderedRows(dayItems, categories).sortedBy { rank[it.id] ?: Int.MAX_VALUE }
        OrderEditor(categories, orderedSections, palette, rows, { arranging = false }) { names, cards, ids ->
            if (ids != rows.map { it.id }) saveRows(ids)
            saveOrder(names, cards)
            arranging = false
        }
        return
    }
    val openTodo = remember { mutableStateOf<String?>(null) }
    val logScroll = androidx.compose.foundation.lazy.rememberLazyListState()
    androidx.activity.compose.BackHandler(enabled = tab != DayTab.HOME) { switch(DayTab.HOME) }
    var refreshing by remember { mutableStateOf(false) }
    LaunchedEffect(refreshing) { if (refreshing) { kotlinx.coroutines.delay(950); refreshing=false } }
    Column(Modifier.fillMaxSize()) {
    OptionalRefresh(
        isRefreshing=refreshing, onRefresh={ if (!refreshing) { refreshing=true; onRefreshNow() } },
        enabled=settings.controls.pull, modifier=Modifier.fillMaxWidth().weight(1f)
    ) {
    LazyColumn(
        state = when(tab) { DayTab.CALENDAR -> todoScroll; DayTab.HOME -> homeScroll; DayTab.LOG -> logScroll },
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = if(settings.bottomTabs) 24.dp else 104.dp),
        verticalArrangement = Arrangement.spacedBy(palette.appearance.gap)
    ) {
        if (tab == DayTab.LOG) {
            item("records_title") {
                Text("나의 기록", fontSize=28.sp, fontWeight=FontWeight.Bold, color=palette.textPrimary)
            }
            item("journal") {
                GlassCard(palette,reduceTransparency) {
                    Journal(LocalDate.parse(selected),settings.showPhotos,todos) { selected=it.toString() }
                    TextButton({switch(DayTab.CALENDAR)}) { Text("이 날짜의 할 일 보기") }
                }
            }
            if(settings.showReports) item("records_stats") {
                GlassCard(palette,reduceTransparency) {
                    ReportBars(LocalDate.parse(todayDateKey),todos,completionHistory,palette,settings.planner,allTodos)
                }
            }
        } else if (todoExpanded) {
            item(key = "today_calendar") {
                Column {
                    var dx by remember { mutableStateOf(0f) }
                    val minDrag = with(androidx.compose.ui.platform.LocalDensity.current) { 55.dp.toPx() }
                    Row(Modifier.fillMaxWidth().draggable(rememberDraggableState { dx+=it }, Orientation.Horizontal,
                        enabled=settings.controls.dateSwipe,onDragStarted={dx=0f},onDragStopped={
                            if(abs(dx)>=minDrag) selected=LocalDate.parse(selected).plusDays(if(dx<0) 1L else -1L).toString()
                        }), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        if(!settings.bottomTabs) TextButton(onClick = { switch(DayTab.HOME) }) { Text("‹ 브리핑") }
                        else TextButton(onClick = { selected=todayDateKey }) { Text("오늘") }
                        TextButton(onClick = { arranging = true }) { Text("편집") }
                        DayButton(selected) { selected = it }
                        if(settings.bottomTabs) IconButton(onClick={switch(DayTab.LOG)}) {
                            Icon(Icons.Rounded.AutoStories, "선택한 날의 일기",tint=palette.accent)
                        }
                    }
                    TodoMonthGrid(
                        plan=settings.planner,
                        order = categories,
                        selectedDate = LocalDate.parse(selected), summary = summary.takeIf { settings.planner.hidden.isEmpty() },
                        today = LocalDate.parse(todayDateKey),
                        index = calendarIndex,
                        palette = palette,
                        onSelect = { selected = it.toString() }
                    )
                }
            }
        } else {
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
                    if (headerHint.isNotEmpty()) Text(
                        text = kw(headerHint),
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

                    TextButton(onClick = { arranging = true }) { Text("편집", color = palette.accent) }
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

        // 1-1. 우산 안내는 헤드라인 아래 보조 문장 한 줄로만 보여준다(중복 카드 제거).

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

        if(settings.showMilestones) item(key="milestone") {
            val date = LocalDate.parse(todayDateKey)
            milestones(LocalContext.current).filter { it.occurrence(date) >= date }
                .minByOrNull { it.occurrence(date) }?.let {
                    Text(it.badge(date)+"   "+it.title, color=palette.accent, fontWeight=FontWeight.Bold)
                }
        }
        // 진행률과 지금 할 일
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
                    Column(modifier = Modifier.weight(1f)) {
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
                            if (freshnessLabel.isNotBlank()) {
                                Text(
                                    text = "· $freshnessLabel",
                                    color = palette.warning,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        if (palette.appearance.progress == ProgressShape.RING) {
                            Text(
                                text = when {
                                    todos.isEmpty() -> "오늘 할 일"
                                    remainingCount == 0 -> "모두 완료했어요"
                                    else -> "오늘 ${remainingCount}개 남았어요"
                                },
                                color = palette.textPrimary,
                                fontSize = 23.sp,
                                fontWeight = FontWeight.Bold
                            )
                        } else Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "$completionPercent%",
                                color = palette.textPrimary,
                                fontSize = 26.sp,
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
                    if (palette.appearance.progress == ProgressShape.RING) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(start = 8.dp)) {
                            androidx.compose.material3.CircularProgressIndicator(
                                progress = { animatedProgress },
                                modifier = Modifier.size(68.dp),
                                strokeWidth = 5.dp,
                                color = palette.accent,
                                trackColor = palette.accentSoft,
                                strokeCap = StrokeCap.Round
                            )
                            Text("$completionPercent%", color = palette.textPrimary,
                                fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (palette.appearance.progress == ProgressShape.LINE) LinearProgressIndicator(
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
                if (focusLines.isNotEmpty()) {
                    var expanded by remember(focusLines) { mutableStateOf(false) }
                    Text(
                        text = if (expanded) focusLines.joinToString("\n") else focusLines.first(),
                        maxLines = if (expanded) 3 else 1,
                        overflow = TextOverflow.Ellipsis,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.fillMaxWidth().clickable(
                            onClickLabel = if (expanded) "한 줄로 접기" else "핵심 내용 펼치기"
                        ) { expanded = !expanded }.padding(vertical = 8.dp)
                    )
                }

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
                    // 뮤이 브리핑 동기화가 실패했으면 "최근 갱신" 대신 실패와 마지막 성공 시각을 빨간 글씨로 보인다.
                    val syncErrorLabel = BriefingEngine.buildSyncErrorLabel(
                        syncSourceMode = settings.syncSourceMode,
                        errorKind = settings.lastBriefingSyncErrorKind,
                        lastSuccessAtMillis = settings.lastBriefingSyncAt,
                        nowMillis = nowMillis
                    )
                    val syncNeedsAction = settings.lastBriefingSyncErrorKind?.needsUserAction == true
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = kw(statusSummary),
                            color = palette.textSecondary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                        if (syncErrorLabel != null) {
                            Text(
                                text = kw(syncErrorLabel),
                                color = palette.danger,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = if (syncNeedsAction) {
                                    Modifier.clickable(onClickLabel = "브리핑 연동 설정 열기") {
                                        onOpenScreen(AppScreen.SETTINGS)
                                    }
                                } else {
                                    Modifier.clickable(onClickLabel = "다시 동기화") { onRefreshNow() }
                                }
                            )
                        } else {
                            Text(
                                text = kw(lastSyncLabel),
                                color = palette.textSecondary,
                                fontSize = 13.sp,
                                lineHeight = 18.sp
                            )
                        }
                    }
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
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // 3-1. 하루 마감 카드 (22~02시, 오늘 마감 전)
        if (showDayCloseCard) {
            item(key = "day_close_card") {
                DayCloseSummaryCard(
                    todos = todos,
                    completedCount = completedCount,
                    palette = palette,
                    reduceTransparency = reduceTransparency,
                    onCloseOutDay = onCloseOutDay
                )
            }
        }

        // 4. 사용자 커스터마이징 순서에 따른 홈 섹션 렌더링
        }
        (if (tab == DayTab.LOG) emptyList() else if (todoExpanded) listOf(HomeSection.TODOS) else orderedSections.filterNot { it.name in settings.controls.hidden }).forEach { section ->
            when (section) {
                HomeSection.WEEKLY -> {
                    if (todos.isNotEmpty() || completionHistory.isNotEmpty()) {
                        item(key = "weekly_completion_card") {
                            WeeklyCompletionCard(
                                streakDays = streakDays,
                                weeklyBars = weeklyBars,
                                palette = palette,
                                reduceTransparency = reduceTransparency
                            )
                        }
                    }
                }
                HomeSection.TODOS -> {
                    if (todoExpanded) item(key="planner") {
                        GlassCard(palette,reduceTransparency) {
                            PlannerTools(settings,selected,LocalDate.parse(todayDateKey),todos,allTodos,completionHistory,onCreateRows){editingTodo=it}
                            Planner(selected,settings.showPhotos,scheduled,todos) { editingTodo=it }
                        }
                    }
                    todoSectionItems(
                        folded=folded, fold={ name -> folded=if(name in folded) folded-name else folded+name },
                        settings=settings, today=todayDateKey,
                        shift={ids,date->onShift(ids,date);marked=emptySet()},
                        duplicate={ids->
                            onCreateRows(dayItems.filter { it.id in ids }.map { it.forDate(selected,java.util.UUID.randomUUID().toString(),System.currentTimeMillis()) })
                            marked=emptySet()
                        },
                        openTodo = openTodo,
                        selected = selected,
                        marked = marked, mark = { marked = if (it in marked) marked - it else marked + it },
                        order = categories, allTodos = allTodos, move = { name, color ->
                            onMoveList(marked, name, color)
                            marked = emptySet()
                        },
                        todos = (if (todoExpanded) dayItems else todos).let { visible ->
                            if (pendingDone.isEmpty()) visible else visible.map { item ->
                                pendingDone[item.id]?.let { item.copy(isDone = it) } ?: item
                            }
                        },
                        nowMillis = nowMillis,
                        expanded = todoExpanded,
                        onToggleExpanded = { switch(if(todoExpanded) DayTab.HOME else DayTab.CALENDAR) },
                        completedCount = completedCount,
                        compact = settings.compactTodoLayout,
                        palette = palette,
                        reduceTransparency = reduceTransparency,
                        onChangeCategory = { changeCategory = it },
                        onOpenAddSheet = { category ->
                            addCategory = category
                            addSheetInitialBulk = false
                            addSheetInitialText = ""
                            showAddSheet = true
                        },
                        onToggleTodo = { id ->
                            if(settings.controls.feedback!=0 && settings.planner.haptic) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (selected != todayDateKey && dayItems.any { it.id == id && it.isDailyRoutine }) {
                                android.widget.Toast.makeText(context, "반복 할 일은 오늘만 체크할 수 있어요", android.widget.Toast.LENGTH_SHORT).show()
                            } else onToggleTodo(id)
                        },
                        onTogglePriority = onTogglePriority,
                        onDeleteTodo = { id ->
                            if(settings.controls.feedback!=0) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onDeleteTodo(id)
                        },
                        onLongPressTodo = { todo ->
                            if(settings.controls.feedback!=0) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            editingTodo = todo
                        }
                    )
                }

                HomeSection.WEATHER -> {
                    if (settings.showWeather) {
                        val weatherLine = BriefingEngine.buildWeatherNarrative(weather)
                        if (weatherLine != null) item(key = "narrative_weather") {
                            Text(
                                text = kw(weatherLine),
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
                            Text(
                                text = kw(
                                    BriefingEngine.buildTodayEventsNarrative(events, todayCalendarStatus, nowMillis)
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
                                calendarStatus = todayCalendarStatus,
                                icon = Icons.Rounded.CalendarMonth,
                                palette = palette,
                                reduceTransparency = reduceTransparency,
                                onRequestCalendarPermission = onRequestCalendarPermission,
                                onRetry = onRefreshNow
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
                                calendarStatus = tomorrowCalendarStatus,
                                icon = Icons.AutoMirrored.Rounded.EventNote,
                                palette = palette,
                                reduceTransparency = reduceTransparency,
                                onRequestCalendarPermission = onRequestCalendarPermission,
                                onRetry = onRefreshNow
                            )
                        }
                    }
                }
            }
        }
    }

    }
    if (settings.bottomTabs) DayNavigation(settings.controls,palette,tab,{openTodo.value=null; switch(it)}) {
        addCategory = null
        addSheetInitialBulk=false
        addSheetInitialText=""
        showAddSheet=true
    }
    }
    editingTodo?.let { target ->
        EditTodoBottomSheet(
            showElapsed=settings.showElapsed, todo = target, order = categories, all = allTodos,
            onDismiss = { editingTodo = null },
            onSave = { draft ->
                onEditTodo(draft)
                editingTodo = null
            }
        )
    }

    changeCategory?.let { id ->
        val target = allTodos.firstOrNull { it.id == id }
        if (target == null) {
            LaunchedEffect(id) { changeCategory = null }
        } else {
            val choice = remember(id) { ListChoice(target.listName.orEmpty(), target.listColor) }
            ModalBottomSheet(onDismissRequest = { changeCategory = null },
                sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp)) {
                    Text("카테고리 변경", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(target.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(16.dp))
                    ListPicker(categories, allTodos, choice)
                    TextButton({ choice.text = ""; choice.picked = null }) { Text("기본 분류로 되돌리기") }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TextButton({ changeCategory = null }, Modifier.weight(1f)) { Text("취소") }
                        Button({
                            onMoveList(setOf(id), choice.name, choice.color)
                            folded = folded - (choice.name ?: target.copy(listName = null).categoryName)
                            changeCategory = null
                        }, Modifier.weight(1f)) { Text("변경") }
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        AddTodoBottomSheet(plan=settings.planner, category = addCategory,
            initialIsBulk = addSheetInitialBulk, order = categories, all = allTodos, day = selected,
            initialText = addSheetInitialText,
            onDismiss = { showAddSheet = false },
            onAddSingle = { title, priority, due, isDailyRoutine, name, color ->
                val parsed=if(settings.planner.quick && !isDailyRoutine) com.jungur1.todobriefing.model.parseQuick(title,LocalDate.parse(selected)) else null
                folded = folded - (name ?: if (isDailyRoutine) "매일" else if (priority || parsed?.priority == true) "중요" else "할 일")
                onAddTodo(parsed?.title ?: title, priority || parsed?.priority == true, due ?: parsed?.due, isDailyRoutine, parsed?.date ?: selected, name, color)
                showAddSheet = false
            },
            onAddBulk = { bulk, name, color, priority, daily ->
                folded = folded - (name ?: if (daily) "매일" else if (priority) "중요" else "할 일")
                onAddBulkTodos(bulk, selected, name, color, priority, daily)
                showAddSheet = false
            }
        )
    }
}

internal fun choiceTextColor(background: Color): Color {
    val luminance = background.luminance()
    val ink = Color(0xFF1C1917)
    return when {
        (luminance + 0.05f) / (ink.luminance() + 0.05f) >= 4.5f -> ink
        1.05f / (luminance + 0.05f) >= 4.5f -> Color.White
        else -> Color.Black
    }
}

@Composable
private fun DayCloseSummaryCard(
    todos: List<BriefingTodo>,
    completedCount: Int,
    palette: TimeGlassPalette,
    reduceTransparency: Boolean,
    onCloseOutDay: (Set<String>) -> Unit
) {
    val incompleteTodos = remember(todos) { todos.filter { !it.isDone } }
    // true = 버리기, false = 내일로 (기본값: 내일로)
    val discardChoices = remember(incompleteTodos) { mutableStateMapOf<String, Boolean>() }
    var expanded by remember { mutableStateOf(false) }

    GlassCard(
        palette = palette,
        reduceTransparency = reduceTransparency
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.NightsStay,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = "하루 마감",
                color = palette.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "미완료 ${incompleteTodos.size}개 · 완료 ${completedCount}개",
            color = palette.textSecondary,
            fontSize = 13.sp,
            lineHeight = 18.sp
        )
        if (incompleteTodos.isNotEmpty()) {
            FilledTonalButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Text(if (expanded) "접기" else "정리하기")
            }
            if (!expanded) return@GlassCard
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (incompleteTodos.isEmpty()) {
            Text(
                text = kw("오늘 할 일을 모두 마쳤어요! 완료 기록을 저장하고 하루를 마무리할까요?"),
                color = palette.success,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        } else {
            Text(
                text = kw("남은 ${incompleteTodos.size}개를 내일로 넘길지, 버릴지 골라 주세요."),
                color = palette.textSecondary,
                fontSize = 13.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                incompleteTodos.forEach { todo ->
                    val isDiscard = discardChoices[todo.id] == true
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = kw(todo.title),
                            color = if (isDiscard) palette.textSecondary else palette.textPrimary,
                            fontSize = 14.sp,
                            textDecoration = if (isDiscard) TextDecoration.LineThrough else TextDecoration.None
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().selectableGroup(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            for (discard in listOf(false, true)) {
                                val chosen = discard == isDiscard
                                val fill = if (discard) palette.danger else palette.accent
                                val label = if (discard) "버리기" else "내일로"
                                Box(
                                    modifier = Modifier.weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (chosen) fill else palette.accentSoft)
                                        .selectable(selected = chosen, role = Role.RadioButton) {
                                            discardChoices[todo.id] = discard
                                        }
                                        .heightIn(min = 48.dp)
                                        .padding(4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (chosen) "✓ $label" else label,
                                        color = if (chosen) choiceTextColor(fill) else palette.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = {
                val discardIds = incompleteTodos
                    .filter { discardChoices[it.id] == true }
                    .map { it.id }
                    .toSet()
                onCloseOutDay(discardIds)
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("오늘 마감하기")
        }
    }
}

@Composable
private fun WeeklyCompletionCard(
    streakDays: Int,
    weeklyBars: List<WeeklyCompletionDay>,
    palette: TimeGlassPalette,
    reduceTransparency: Boolean
) {
    GlassCard(
        palette = palette,
        reduceTransparency = reduceTransparency,
        cornerRadius = 20.dp,
        contentPadding = 14.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "최근 7일 완료 기록",
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.accentSoft)
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocalFireDepartment,
                    contentDescription = null,
                    tint = if (streakDays > 0) palette.warning else palette.textSecondary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = if (streakDays > 0) "${streakDays}일 연속" else "연속 기록 시작",
                    color = if (streakDays > 0) palette.accent else palette.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            weeklyBars.forEach { day ->
                val barFraction = (day.completionPercent / 100f).coerceIn(0f, 1f)
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Text(
                        text = if (day.totalCount > 0) "${day.completedCount}/${day.totalCount}" else "-",
                        color = if (day.isToday) palette.accent else palette.textSecondary,
                        fontSize = 10.sp,
                        fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Normal
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .width(16.dp)
                            .height(44.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(palette.accentSoft),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        if (day.completedCount > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height((44f * barFraction.coerceAtLeast(0.14f)).dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        when {
                                            day.completionPercent >= 100 -> palette.success
                                            day.isToday -> palette.accent
                                            else -> palette.accent.copy(alpha = 0.72f)
                                        }
                                    )
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (day.isToday) "오늘" else day.dayOfWeekLabel,
                        color = if (day.isToday) palette.accent else palette.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

private fun LazyListScope.todoSectionItems(
    folded:Set<String>, fold:(String)->Unit,
    settings:BriefingSettings, today:String, shift:(Set<String>,String)->Unit, duplicate:(Set<String>)->Unit,
    selected: String, marked: Set<String>, mark: (String) -> Unit,
    order: List<String>, allTodos: List<BriefingTodo>, move: (String?, Int?) -> Unit,
    openTodo: androidx.compose.runtime.MutableState<String?>,
    todos: List<BriefingTodo>,
    nowMillis: Long,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    completedCount: Int,
    compact: Boolean,
    palette: TimeGlassPalette,
    reduceTransparency: Boolean,
    onChangeCategory: (String) -> Unit,
    onOpenAddSheet: (CategoryDraft?) -> Unit,
    onToggleTodo: (String) -> Unit,
    onTogglePriority: (String) -> Unit,
    onDeleteTodo: (String) -> Unit,
    onLongPressTodo: (BriefingTodo) -> Unit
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
                text = if (expanded) "$selected · ${todos.size}건" else "오늘 할 일 · ${BriefingEngine.calculateTodoCompletionPercent(todos)}%",
                color = palette.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            FilledTonalButton(
                onClick = { onOpenAddSheet(null) },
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

    if (expanded && marked.isNotEmpty()) item {
        GlassCard(palette = palette, reduceTransparency = reduceTransparency) {
            val choice = remember { ListChoice() }
            ListPicker(order, allTodos, choice)
            val movable = todos.filter { it.id in marked && it.canReschedule() }.map { it.id }.toSet()
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                TextButton({duplicate(marked)}) {Text("복사")}
                TextButton({shift(movable,LocalDate.parse(today).plusDays(1).toString())},enabled=movable.isNotEmpty()){Text("내일로 ${movable.size}건")}
                TextButton({shift(movable,"backlog")},enabled=movable.isNotEmpty()){Text("보관 ${movable.size}건")}
            }
            TextButton(onClick = { move(choice.name, choice.color) }) { Text("선택 ${marked.size}건 목록 이동") }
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
                    text = if (expanded) "선택한 날짜에 할 일을 추가해 보세요." else kw("'할 일 추가'로 오늘 할 일을 넣으면 완료할 때마다 Now Bar 진행률이 올라가요."),
                    color = palette.textSecondary,
                    fontSize = 13.sp
                )
            }
        }
    } else {
        if (!expanded && completedCount == todos.size) {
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

        val c = settings.controls
        val rank = c.taskOrder.withIndex().associate { it.value to it.index }
        val base = orderedRows(todos, order)
        val sortedTodos = when(settings.planner.sort) {
            "due" -> base.sortedBy { it.due ?: "99:99" }
            "recent" -> base.sortedByDescending { it.createdAt }
            "name" -> base.sortedBy { it.title }
            "star" -> base.sortedByDescending { it.isPriority }
            else -> base.sortedBy { rank[it.id] ?: Int.MAX_VALUE }
        }
        val visibleTodos = if (expanded) sortedTodos else sortedTodos.filter { !c.done || !it.isDone }
            .sortedBy { it.isDone }.take(c.limit.coerceIn(1,30))
        val groups = if (expanded) visibleTodos.groupBy {
            it.categoryName
        } else mapOf("" to visibleTodos)
        groups.entries.forEachIndexed { index, (name, group) ->
            if (expanded) item(key = "category_$name") {
                val tint = listTints.getOrNull(settings.planner.colors[name] ?: -1) ?: group.first().tint()
                val sample = group.firstOrNull { it.listName == name } ?: group.first()
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { fold(name) }) {
                        Icon(if (name in folded) Icons.Rounded.ChevronRight else Icons.Rounded.ExpandMore,
                            if (name in folded) "$name 펼치기" else "$name 접기", tint = palette.textSecondary)
                    }
                    Row(Modifier.weight(1f).background(tint.copy(alpha = .12f), CircleShape)
                        .clickable(onClickLabel = "$name 카테고리에 할 일 추가") { onOpenAddSheet(sample.categoryDraft()) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(settings.planner.icons[name].orEmpty() + name, Modifier.weight(1f),
                            color = palette.textPrimary, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${group.count { it.isDone }}/${group.size}", color = palette.textSecondary, fontSize = 13.sp)
                        Spacer(Modifier.width(12.dp))
                        Icon(Icons.Rounded.Add, "${name}에 추가", tint = palette.textPrimary)
                    }
                }
            }
        if(!expanded || name !in folded) items(group, key = { it.id }) { todo ->
            val tomorrow=LocalDate.parse(today).plusDays(1).toString()
            val canMove=todo.canReschedule() && selected==today
            val ctx = androidx.compose.ui.platform.LocalContext.current
            fun perform(action: RowAction) {
                openTodo.value = null
                when (action) {
                    RowAction.NONE -> Unit
                    RowAction.CHECK -> onToggleTodo(todo.id)
                    RowAction.EDIT -> onLongPressTodo(todo)
                    RowAction.CATEGORY -> onChangeCategory(todo.id)
                    RowAction.STAR -> onTogglePriority(todo.id)
                    RowAction.DELETE -> onDeleteTodo(todo.id)
                    RowAction.TOMORROW -> if (canMove) shift(setOf(todo.id),tomorrow) else
                        android.widget.Toast.makeText(ctx,"오늘의 미완료 일반 할 일만 이월할 수 있어요.",0).show()
                    RowAction.DATE -> if (todo.canReschedule()) {
                        val date=LocalDate.parse(selected)
                        android.app.DatePickerDialog(ctx,{ _,y,m,d ->
                            shift(setOf(todo.id), LocalDate.of(y,m+1,d).toString())
                        },date.year,date.monthValue-1,date.dayOfMonth).show()
                    } else android.widget.Toast.makeText(ctx,"이 항목은 날짜를 옮길 수 없어요.",0).show()
                }
            }
            TodoSwipeRow(todo, palette, openTodo, settings, ::perform) {
                GlassCard(
                    palette = palette,
                    reduceTransparency = reduceTransparency,
                    task = true,
                    cornerRadius = if (compact) 16.dp else palette.appearance.taskRadius,
                    contentPadding = if (compact) 9.dp else 12.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClickLabel = if (c.tap == RowAction.CHECK) "완료 전환" else c.tap.label,
                                onLongClickLabel = c.hold.label,
                                onDoubleClick = if(c.double == RowAction.NONE) null else ({ perform(c.double) }),
                                onClick = { if (openTodo.value == todo.id) openTodo.value = null else perform(c.tap) },
                                onLongClick = if(c.hold == RowAction.NONE) null else ({ perform(c.hold) })
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (expanded) androidx.compose.material3.Checkbox(
                            checked = todo.id in marked, onCheckedChange = { mark(todo.id) }, modifier = Modifier.size(28.dp)
                        )
                        Icon(
                            imageVector = if (todo.isDone) {
                                Icons.Rounded.CheckCircle
                            } else {
                                Icons.Rounded.RadioButtonUnchecked
                            },
                            contentDescription = if (todo.isDone) "완료됨" else "미완료",
                            tint = todo.tint(),
                            modifier = (if (c.tap != RowAction.CHECK) Modifier.size(48.dp)
                                .clickable(onClickLabel = "완료 전환") { perform(RowAction.CHECK) }.padding(12.dp)
                                else Modifier.size(if (compact) 21.dp else 24.dp))
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = kw(summaryTitle(todo)),
                                color = if (todo.isDone) palette.textSecondary else palette.textPrimary,
                                fontSize = if (compact) 14.sp else 15.sp,
                                fontWeight = if (todo.isPriority && !todo.isDone) FontWeight.SemiBold else FontWeight.Normal,
                                textDecoration = if (todo.isDone) TextDecoration.LineThrough else TextDecoration.None
                            )
                            if (settings.planner.steps) todo.details.steps.forEach { step ->
                                Text((if (step.checked) "✓ " else "○ ")+step.label,color=palette.textSecondary,fontSize=12.sp)
                            }
                            if (todo.isDailyRoutine || !todo.due.isNullOrBlank()) {
                                val dueMillis = BriefingEngine.parseDueTimeMillis(todo.due, nowMillis)
                                val isOverdue = !todo.isDone && dueMillis != null && dueMillis < nowMillis
                                val isSoon = !todo.isDone && dueMillis != null &&
                                    (dueMillis - nowMillis) in 0..(BriefingEngine.DUE_SOON_WINDOW_MINUTES * 60_000L)
                                Spacer(modifier = Modifier.height(3.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (todo.isDailyRoutine) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Repeat,
                                                contentDescription = "매일 반복",
                                                tint = if (todo.isDone) palette.textSecondary else palette.accent,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                text = "매일 루틴",
                                                color = if (todo.isDone) palette.textSecondary else palette.accent,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                    if (!todo.due.isNullOrBlank()) {
                                        val dueColor = when {
                                            todo.isDone -> palette.textSecondary
                                            isOverdue -> palette.danger
                                            isSoon -> palette.warning
                                            else -> palette.accent
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Schedule,
                                                contentDescription = "마감 시각",
                                                tint = dueColor,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                text = BriefingEngine.formatDueBadge(
                                                    due = todo.due,
                                                    dueMillis = dueMillis,
                                                    nowMillis = nowMillis,
                                                    isDone = todo.isDone
                                                ),
                                                color = dueColor,
                                                fontSize = 11.sp,
                                                fontWeight = if (isOverdue || isSoon) FontWeight.Bold else FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        IconButton(
                            onClick = { onTogglePriority(todo.id) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = if (todo.isPriority) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                contentDescription = if (todo.isPriority) "우선 해제" else "우선 지정",
                                tint = if (todo.isPriority) palette.warning else palette.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        var menuOpen by remember(todo.id) { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "할 일 메뉴", tint = palette.textSecondary)
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text("카테고리 변경") },
                                    onClick = { menuOpen = false; perform(RowAction.CATEGORY) }
                                )
                                if (canMove) DropdownMenuItem(
                                    text={Text("내일로")}, onClick={menuOpen=false;shift(setOf(todo.id),tomorrow)})
                                DropdownMenuItem(text={Text("삭제")}, onClick={menuOpen=false;onDeleteTodo(todo.id)})
                                DropdownMenuItem(
                                    text = { Text("날짜·목록·제목 편집") },
                                    onClick = {
                                        menuOpen = false
                                        onLongPressTodo(todo)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
        }
    }
        if (!expanded) {
            item(key = "todo_more") {
                FilledTonalButton(
                    onClick = onToggleExpanded,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text("모두보기")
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
    calendarStatus: CalendarLoadStatus,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    palette: TimeGlassPalette,
    reduceTransparency: Boolean,
    onRequestCalendarPermission: () -> Unit,
    onRetry: () -> Unit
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
                    calendarStatus == CalendarLoadStatus.OK -> "0건"
                    calendarStatus == CalendarLoadStatus.FAILED -> "읽기 실패"
                    else -> "미연동"
                },
                color = if (events.isEmpty() && calendarStatus == CalendarLoadStatus.FAILED) palette.danger else palette.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (events.isNotEmpty() && calendarStatus == CalendarLoadStatus.FAILED) {
            Text(
                text = kw("기기 캘린더를 읽지 못해 브리핑에 들어온 일정만 보여요."),
                color = palette.danger,
                fontSize = 12.sp,
                modifier = Modifier
                    .clickable(onClickLabel = "캘린더 다시 불러오기") { onRetry() }
                    .padding(bottom = 8.dp)
            )
        }

        if (events.isEmpty() && calendarStatus == CalendarLoadStatus.FAILED) {
            // 권한은 있는데 조회가 실패한 경우: "일정 없음"과 구분해서 알리고 다시 시도하게 한다.
            Text(
                text = kw("캘린더를 읽지 못했어요. 일정이 없는 게 아니라 불러오기에 실패한 거예요."),
                color = palette.textSecondary,
                fontSize = 13.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
            FilledTonalButton(
                onClick = onRetry,
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("다시 불러오기")
            }
        } else if (events.isEmpty() && calendarStatus == CalendarLoadStatus.NO_PERMISSION) {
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
            val orderedEvents = if (highlightStatus) BriefingEngine.orderEventsForDisplay(events, nowMillis) else events
            val visibleEvents = orderedEvents.take(3)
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
private fun AddTodoBottomSheet(plan:com.jungur1.todobriefing.model.PlannerPrefs, order: List<String>, all: List<BriefingTodo>, day: String,
    category: CategoryDraft?,
    initialIsBulk: Boolean = false,
    initialText: String = "",
    onDismiss: () -> Unit,
    onAddSingle: (String, Boolean, String?, Boolean, String?, Int?) -> Unit,
    onAddBulk: (String, String?, Int?, Boolean, Boolean) -> Unit
) {
    val context = LocalContext.current
    var modeTab by remember(initialIsBulk) { mutableIntStateOf(if (initialIsBulk) 1 else 0) }
    var singleTitle by remember(initialText, initialIsBulk) {
        mutableStateOf(if (!initialIsBulk) initialText else "")
    }
    var isPriority by remember { mutableStateOf(category?.priority == true) }
    var isDailyRoutine by remember { mutableStateOf(category?.daily == true) }
    var selectedDueTime by remember { mutableStateOf<String?>(null) }
    var bulkText by remember(initialText, initialIsBulk) {
        mutableStateOf(if (initialIsBulk) initialText else "")
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState())
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Text(
                text = "$day 할 일 추가",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(10.dp))

            val choice = remember {
                val name = if (category == null) plan.defaultList.takeIf { it in order } else category.name
                ListChoice(name.orEmpty(), category?.color ?: all.firstOrNull { it.listName == name }?.listColor)
            }
            ListPicker(order, all, choice)
            if (modeTab==0 && plan.templates.isNotEmpty()) Choices(plan.templates,{it==singleTitle}) { singleTitle=it }
            if (modeTab==0 && plan.quick && !isDailyRoutine && singleTitle.isNotBlank()) {
                val parsed=com.jungur1.todobriefing.model.parseQuick(singleTitle,LocalDate.parse(day))
                Text(listOfNotNull(parsed.date,selectedDueTime ?: parsed.due,parsed.title).joinToString(" · "))
            }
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("매일 반복 (루틴)", fontSize = 14.sp)
                        Text(
                            text = "자정이 지나면 자동으로 미완료 상태로 다시 시작해요",
                            fontSize = 11.sp,
                            color = Color.Gray
                        )
                    }
                    Switch(checked = isDailyRoutine, onCheckedChange = { isDailyRoutine = it })
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "시간형 마감 (임박 시 Now Bar 칩에 표시)",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("12:00", "18:00", "21:00").forEach { preset ->
                        FilterChip(
                            selected = selectedDueTime == preset,
                            onClick = {
                                selectedDueTime = if (selectedDueTime == preset) null else preset
                            },
                            label = { Text(preset, fontSize = 12.sp) }
                        )
                    }
                    FilterChip(
                        selected = selectedDueTime != null && selectedDueTime !in listOf("12:00", "18:00", "21:00"),
                        onClick = {
                            val cal = Calendar.getInstance()
                            TimePickerDialog(
                                context,
                                { _, h, m ->
                                    selectedDueTime = String.format(Locale.US, "%02d:%02d", h, m)
                                },
                                cal.get(Calendar.HOUR_OF_DAY),
                                cal.get(Calendar.MINUTE),
                                true
                            ).show()
                        },
                        label = {
                            val customLabel = selectedDueTime?.takeIf { it !in listOf("12:00", "18:00", "21:00") }
                            Text(customLabel ?: "직접 선택", fontSize = 12.sp)
                        }
                    )
                }
                if (selectedDueTime != null) {
                    Text(
                        text = "선택된 마감: $selectedDueTime (다시 탭하면 해제)",
                        fontSize = 11.sp,
                        color = Color.Gray
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = { onAddSingle(singleTitle, isPriority, selectedDueTime, isDailyRoutine, choice.name, choice.color) },
                    enabled = singleTitle.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors()
                ) {
                    Text("추가하고 Now Bar 반영")
                }
            } else {
                if (isPriority || isDailyRoutine) Text("전체 항목에 적용 · " +
                    listOfNotNull(if (isPriority) "중요" else null, if (isDailyRoutine) "매일 반복" else null).joinToString(" · "))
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
                    onClick = { onAddBulk(bulkText, choice.name, choice.color, isPriority, isDailyRoutine) },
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditTodoBottomSheet(showElapsed:Boolean, order: List<String>, all: List<BriefingTodo>,
    todo: BriefingTodo,
    onDismiss: () -> Unit,
    onSave: (BriefingTodo) -> Unit
) {
    var draft by remember(todo.id) { mutableStateOf(todo) }
    val choice = remember(todo.id) { ListChoice(todo.listName.orEmpty(), todo.listColor) }
    var title by remember(todo.id) { mutableStateOf(todo.title) }
    var due by remember(todo.id) { mutableStateOf(todo.due.orEmpty()) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState())
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            val day = runCatching { LocalDate.parse(draft.date).toString() }.getOrDefault(LocalDate.now().toString())
            Row {
                DayButton(day) { draft = draft.copy(date = it) }
                TextButton(onClick = { draft = draft.copy(date = maxOf(LocalDate.now(), LocalDate.parse(day)).plusDays(1).toString()) }) { Text("하루 미루기") }
            }
            ListPicker(order, all, choice)
            Text(
                text = "할 일 편집",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(14.dp))
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("제목") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = due,
                onValueChange = { due = it },
                label = { Text("마감 (예: 18:00, 12/20 23:59)") },
                singleLine = true,
                trailingIcon = if (due.isNotEmpty()) {
                    { TextButton(onClick = { due = "" }) { Text("지우기") } }
                } else {
                    null
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(16.dp))
            TaskFields(draft,showElapsed) { draft=it }
            Button(
                onClick = { onSave(draft.copy(title=title,due=due, listName=choice.name, listColor=choice.color)) },
                enabled = title.isNotBlank() && validPlan(draft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("저장")
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

/** 한국어 어절 단위 줄바꿈 (단어 중간에서 끊기지 않게) */
private fun kw(text: String): String = KoreanLineBreak.keepWords(text)

@Composable
private fun TodoSwipeRow(
    todo: BriefingTodo,
    palette: TimeGlassPalette,
    openTodo: androidx.compose.runtime.MutableState<String?>,
    settings: BriefingSettings, perform: (RowAction) -> Unit,
    content: @Composable () -> Unit
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val haptic = LocalHapticFeedback.current
    var width by remember { mutableIntStateOf(0) }
    var drag by remember { mutableStateOf<Float?>(null) }
    androidx.compose.runtime.DisposableEffect(todo.id) {
        onDispose { if (openTodo.value == todo.id) openTodo.value = null }
    }
    var side by remember { mutableStateOf(0f) }
    var committing by remember { mutableStateOf(0f) }
    val buzzed = remember(todo.id) { mutableSetOf<Float>() }
    val reveal = minOf(with(density) { 44.dp.toPx() + 64.sp.toPx() }, width * .45f)
    val c = settings.controls
    val threshold = width * c.distance.coerceIn(45,90) / 100f
    var pending by remember { mutableStateOf(RowAction.NONE) }
    fun action(dir: Float, far: Boolean) = c.action(dir < 0, far, settings.swipeTomorrow)
    val target = when {
        committing != 0f -> committing * width
        openTodo.value == todo.id -> side * reveal
        else -> 0f
    }
    val animated by animateFloatAsState(
        targetValue = drag ?: target,
        animationSpec = when {
            drag != null -> snap()
            committing != 0f -> tween(settings.personal.duration(145))
            else -> spring(dampingRatio = .82f, stiffness = 540f)
        },
        label = "todoSwipe"
    )
    val x = drag ?: animated
    val distance = abs(x)
    fun commit(direction: Float, far: Boolean = false) {
        if (committing != 0f || direction == 0f) return
        openTodo.value = null
        pending = action(direction,far)
        if(pending != RowAction.NONE) committing = direction
    }
    LaunchedEffect(committing, animated == target) {
        if (committing != 0f && animated == target) {
            committing = 0f
            perform(pending)
        }
    }
    Box(Modifier.fillMaxWidth().onSizeChanged { width = it.width }.clipToBounds()
        .draggable(
            orientation = Orientation.Horizontal,
            enabled = settings.allowSwipe && committing == 0f && width > 0,
            state = rememberDraggableState { delta ->
                val previous = drag ?: animated
                val next = (previous + delta).coerceIn(-width.toFloat(), width.toFloat())
                if (settings.swipeCommit && abs(next) >= threshold && buzzed.add(next.sign)) {
                    if(c.feedback!=0) haptic.performHapticFeedback(if(c.feedback==2) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
                }
                drag = next
            },
            onDragStarted = {
                drag = animated
                buzzed.clear()
                openTodo.value = null
            },
            onDragStopped = { velocity ->
                val end = drag ?: 0f
                drag = null
                // 속도는 버튼 열기와 닫기에만 반영한다.
                val projected = end + velocity * .075f
                if (settings.swipeCommit && abs(end) >= threshold) {
                    commit(end.sign, true)
                } else if (action(end,false)!=RowAction.NONE && projected * end > 0 && abs(projected) >= reveal * .4f) {
                    side = end.sign
                    openTodo.value = todo.id
                }
            }
        )
    ) {
        if (distance > 0 && reveal > 0) {
            val deleting = x < 0
            val progress = (distance / reveal).coerceAtMost(1f)
            val armed = settings.swipeCommit && drag != null && distance >= threshold
            val choice = if (committing != 0f) pending else action(x,armed)
            val icon = when (choice) {
                RowAction.DELETE -> Icons.Rounded.DeleteOutline
                RowAction.TOMORROW -> Icons.Rounded.Schedule
                RowAction.DATE -> Icons.Rounded.CalendarMonth
                RowAction.STAR -> Icons.Rounded.Star
                RowAction.CATEGORY -> Icons.Rounded.FolderOpen
                RowAction.EDIT -> Icons.Rounded.Edit
                else -> if(todo.isDone) Icons.Rounded.RadioButtonUnchecked else Icons.Rounded.Check
            }
            val actionColor = if(choice==RowAction.DELETE) palette.danger else listTints.getOrNull(c.color)
                ?: if(choice==RowAction.CHECK) palette.success else palette.accent
            val actionInk = choiceTextColor(actionColor)
            val action = if(choice==RowAction.CHECK && todo.isDone) "완료 취소" else choice.label
            val label = if (armed) "놓으면 $action" else action
            val emphasis by animateFloatAsState(if (armed) 1.18f else 1f, tween(settings.personal.duration(100)), label = "action")
            Box(Modifier.matchParentSize(), contentAlignment = if (deleting) Alignment.CenterEnd else Alignment.CenterStart) {
                Row(
                    Modifier.width(with(density) { distance.toDp() }).padding(horizontal = 4.dp)
                        .height(48.dp).graphicsLayer {
                            alpha = progress
                            scaleY = .55f + .45f * progress
                        }.clip(CircleShape)
                        .background(actionColor)
                        .clickable(enabled = committing == 0f && drag == null, onClickLabel = label) { commit(x.sign) },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if(c.icons) Icon(icon, label, tint = actionInk, modifier = Modifier.size(20.dp)
                        .graphicsLayer { scaleX = emphasis; scaleY = emphasis })
                    Spacer(Modifier.width(5.dp))
                    Text(label, color = actionInk, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.graphicsLayer { alpha = ((progress - .8f) * 5f).coerceIn(0f, 1f) })
                }
            }
        }
        Box(Modifier.graphicsLayer { translationX = x }) { content() }
    }
}

internal val listTints = listOf(0xFF5189EB, 0xFF219D88, 0xFFDB6774, 0xFF9673E2,
    0xFFE58A39, 0xFFD360A0, 0xFF749B40, 0xFF778897).map { Color(it) }

internal fun BriefingTodo.tint() = listTints[listColor ?: (listName.orEmpty().hashCode() and 7)]

private class ListChoice(initial: String = "", tint: Int? = null) {
    var text by mutableStateOf(initial)
    val name get() = text.trim().ifEmpty { null }
    var picked by mutableStateOf(tint)
    val color get() = name?.let { picked ?: (it.hashCode() and 7) }
}

@Composable
private fun ListPicker(order: List<String>, all: List<BriefingTodo>, choice: ListChoice) {
    val names = remember(order, all) { all.mapNotNullTo(hashSetOf()) { it.listName }.let { live -> order.filter { it in live } } }
    fun select(s: String) {
        choice.text = s.take(40)
        choice.picked = all.firstOrNull { it.listName == choice.name }?.listColor
    }
    OutlinedTextField(choice.text, { select(it) }, label = { Text("카테고리 · 비우면 기본") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        names.forEach { name -> TextButton(onClick = { select(name) }) { Text(name) } }
    }
    if (choice.name != null) {
        Text("목록 전체 색상", fontSize = 12.sp)
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            listTints.forEachIndexed { i, tint ->
                Box(Modifier.padding(3.dp).size(32.dp).background(tint, CircleShape).clickable { choice.picked = i },
                    contentAlignment = Alignment.Center) {
                    if (choice.color == i) Text("✓", color = choiceTextColor(tint))
                }
            }
        }
    }
}

@Composable
internal fun DayButton(day: String, change: (String) -> Unit) {
    val context = LocalContext.current
    TextButton(onClick = {
        val d = LocalDate.parse(day)
        android.app.DatePickerDialog(context, { _, y, m, n -> change(LocalDate.of(y, m + 1, n).toString()) },
            d.year, d.monthValue - 1, d.dayOfMonth).show()
    }) { Text("$day ▾") }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OptionalRefresh(isRefreshing: Boolean, onRefresh: () -> Unit, enabled: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    if (enabled) androidx.compose.material3.pulltorefresh.PullToRefreshBox(isRefreshing,onRefresh,modifier) { content() }
    else Box(modifier) { content() }
}
