package com.jungur1.todobriefing.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.jungur1.todobriefing.MainActivity
import com.jungur1.todobriefing.data.BriefingStore
import com.jungur1.todobriefing.domain.BriefingEngine
import com.jungur1.todobriefing.model.BriefingTodo
import com.jungur1.todobriefing.scheduler.BriefingScheduler

private val KEY_TODO_ID = ActionParameters.Key<String>("todo_id")

class TodoBriefingWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val store = BriefingStore(context.applicationContext)
        val state = store.ensureInitializedAndRollover()
        val todos = state.todos
        val completed = todos.count { it.isDone }
        val percent = BriefingEngine.calculateTodoCompletionPercent(todos)
        val nowMillis = System.currentTimeMillis()
        val imminent = BriefingEngine.findImminentDueTodo(todos, nowMillis)
        val todayKey = BriefingEngine.formatTodayDateKey(nowMillis)
        val streakDays = BriefingEngine.calculateStreakDays(state.completionHistory, todayKey, todos)

        val visibleTodos = todos
            .filter { !it.isDone }
            .sortedWith(
                compareByDescending<BriefingTodo> { it.id == imminent?.first?.id }
                    .thenByDescending { it.isPriority }
                    .thenBy { it.createdAt }
            )
            .take(4)

        val today = java.time.LocalDate.parse(todayKey)
        val badge = if (state.settings.widgetMilestone && state.settings.showMilestones)
            com.jungur1.todobriefing.ui.milestones(context)
                .filter { it.occurrence(today) >= today }.minByOrNull { it.occurrence(today) }
                ?.let { it.badge(today)+" "+it.title.take(10) } else null
        provideContent {
            GlanceTheme {
                WidgetBody(
                    options=state.settings.alerts,
                    context = context,
                    badge = badge,
                    totalCount = todos.size,
                    completedCount = completed,
                    percent = percent,
                    streakDays = streakDays,
                    imminentTodoId = imminent?.first?.id,
                    visibleTodos = visibleTodos
                )
            }
        }
    }
}

@Composable
private fun WidgetBody(
    options: com.jungur1.todobriefing.model.AlertPrefs,
    badge:String?,
    context: Context,
    totalCount: Int,
    completedCount: Int,
    percent: Int,
    streakDays: Int,
    imminentTodoId: String?,
    visibleTodos: List<BriefingTodo>
) {
    val surface=when(options.widgetTheme) {
        "oled" -> Color.Black
        "forest" -> Color(0xFF103B34)
        "plum" -> Color(0xFF43253B)
        else -> Color(0xFF141B30)
    }
    val bgColor = ColorProvider(surface.copy(alpha=options.opacity.coerceIn(60,100)/100f))
    val cardColor = ColorProvider(Color(0xFF1E2944))
    val textPrimary = ColorProvider(Color(0xFFF8FAFC))
    val textSecondary = ColorProvider(Color(0xFF94A3B8))
    val accent = ColorProvider(Color(0xFF38BDF8))
    val warning = ColorProvider(Color(0xFFFBBF24))
    val success = ColorProvider(Color(0xFF34D399))

    val openAppIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
    }
    val quickAddIntent = Intent(context, MainActivity::class.java).apply {
        action = MainActivity.ACTION_QUICK_ADD_TODO
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(bgColor)
            .cornerRadius(20.dp)
            .padding(14.dp)
    ) {
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .clickable(actionStartActivity(openAppIntent)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = badge ?: "투두브리핑",
                    maxLines = 1,
                    style = TextStyle(
                        color = textPrimary,
                        fontSize = (15 * options.scale / 100f).sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                val sub = buildString {
                    if (totalCount == 0) {
                        append("등록된 할 일 없음")
                    } else {
                        append("$completedCount/$totalCount 완료 · $percent%")
                    }
                    if (streakDays > 0) {
                        append(" · ${streakDays}일 연속")
                    }
                }
                Text(
                    text = sub,
                    style = TextStyle(
                        color = textSecondary,
                        fontSize = (11 * options.scale / 100f).sp
                    )
                )
            }
            Text(
                text = "+ 추가",
                style = TextStyle(
                    color = accent,
                    fontSize = (12 * options.scale / 100f).sp,
                    fontWeight = FontWeight.Bold
                ),
                modifier = GlanceModifier
                    .background(cardColor)
                    .cornerRadius(12.dp)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .clickable(actionStartActivity(quickAddIntent))
            )
        }

        Spacer(modifier = GlanceModifier.height(10.dp))

        if (visibleTodos.isEmpty()) {
            Column(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .defaultWeight()
                    .background(cardColor)
                    .cornerRadius(14.dp)
                    .padding(12.dp)
                    .clickable(actionStartActivity(quickAddIntent)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (totalCount > 0) "오늘 할 일을 모두 마쳤어요!" else "탭해서 오늘 할 일을 추가해 보세요",
                    style = TextStyle(
                        color = if (totalCount > 0) success else textSecondary,
                        fontSize = (13 * options.scale / 100f).sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
        } else {
            Column(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                visibleTodos.forEach { todo ->
                    val isImminent = todo.id == imminentTodoId
                    val prefix = when {
                        isImminent -> "⏰ "
                        todo.isPriority -> "★ "
                        todo.isDailyRoutine -> "↻ "
                        else -> "○ "
                    }
                    val meta = buildString {
                        if (todo.isDailyRoutine) append("매일")
                        if (!todo.due.isNullOrBlank()) {
                            if (isNotEmpty()) append(" · ")
                            append(todo.due)
                        }
                    }
                    Row(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .background(cardColor)
                            .cornerRadius(10.dp)
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                            .clickable(
                                actionRunCallback<ToggleTodoWidgetAction>(
                                    actionParametersOf(KEY_TODO_ID to todo.id)
                                )
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = prefix + todo.title,
                            style = TextStyle(
                                color = textPrimary,
                                fontSize = (13 * options.scale / 100f).sp,
                                fontWeight = if (todo.isPriority || isImminent) FontWeight.Bold else FontWeight.Normal
                            ),
                            maxLines = 1,
                            modifier = GlanceModifier.defaultWeight()
                        )
                        if (meta.isNotEmpty()) {
                            Spacer(modifier = GlanceModifier.width(6.dp))
                            Text(
                                text = meta,
                                style = TextStyle(
                                    color = if (isImminent) warning else accent,
                                    fontSize = (11 * options.scale / 100f).sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

class ToggleTodoWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val todoId = parameters[KEY_TODO_ID] ?: return
        val appContext = context.applicationContext
        val store = BriefingStore(appContext)
        store.toggleTodo(todoId)
        BriefingScheduler.enqueueRefresh(appContext, mutation = true)
        BriefingScheduler.refreshNotifications(appContext, forceIfDismissed = false)
        TodoBriefingWidgetUpdater.updateAll(appContext)
    }
}

class TodoBriefingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodoBriefingWidget()
}

object TodoBriefingWidgetUpdater {
    suspend fun updateAll(context: Context) {
        runCatching {
            TodoBriefingWidget().updateAll(context.applicationContext)
        }
    }
}
