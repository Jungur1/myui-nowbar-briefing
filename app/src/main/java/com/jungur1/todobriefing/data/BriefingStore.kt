package com.jungur1.todobriefing.data

import com.jungur1.todobriefing.domain.reconcileOrder
import com.jungur1.todobriefing.domain.readOrder
import com.jungur1.todobriefing.domain.writeOrder
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit as editPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.flowOn
import com.jungur1.todobriefing.domain.todoIndex
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.jungur1.todobriefing.domain.BriefingEngine
import com.jungur1.todobriefing.model.BriefingAuthMode
import com.jungur1.todobriefing.model.BriefingSettings
import com.jungur1.todobriefing.model.BriefingSyncErrorKind
import com.jungur1.todobriefing.model.BriefingSyncSourceMode
import com.jungur1.todobriefing.model.TaskDetails
import com.jungur1.todobriefing.model.Step
import com.jungur1.todobriefing.model.BriefingTodo
import com.jungur1.todobriefing.domain.ruleJson
import com.jungur1.todobriefing.domain.canReschedule
import com.jungur1.todobriefing.domain.readRule
import com.jungur1.todobriefing.model.CalendarEvent
import com.jungur1.todobriefing.model.ChipFormat
import com.jungur1.todobriefing.model.DailyCompletionRecord
import com.jungur1.todobriefing.model.DisplayWindowPolicy
import com.jungur1.todobriefing.model.HomeSection
import com.jungur1.todobriefing.model.ParsedBriefing
import com.jungur1.todobriefing.model.ThemeMode
import com.jungur1.todobriefing.model.SyncedBriefingSnapshot
import com.jungur1.todobriefing.model.WeatherInfo
import com.jungur1.todobriefing.model.WeatherRegion
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Context.briefingDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "todo_briefing_store"
)

data class StoredBriefingState(
    val todos: List<BriefingTodo>,
    val settings: BriefingSettings,
    val syncedSnapshot: SyncedBriefingSnapshot = SyncedBriefingSnapshot(),
    val cachedWeather: WeatherInfo? = null,
    val allTodos: List<BriefingTodo> = todos,
    val completionHistory: List<DailyCompletionRecord> = emptyList(),
    val trash: List<BriefingTodo> = emptyList(),
    val scheduled: List<BriefingTodo> = emptyList()
)

class BriefingStore(private val context: Context) {

    private suspend fun DataStore<Preferences>.edit(
        transform: suspend (androidx.datastore.preferences.core.MutablePreferences) -> Unit
    ): Preferences {
        var changed = false
        val result = editPreferences { prefs ->
            withContext(Dispatchers.Default) {
                val before = prefs[Keys.TODOS_JSON]
                transform(prefs)
                changed = before != prefs[Keys.TODOS_JSON]
                if (changed || prefs[Keys.CATEGORY_ORDER] == null) {
                    val rows = decodeTodos(prefs[Keys.TODOS_JSON].orEmpty())
                    prefs[Keys.CATEGORY_ORDER] = writeOrder(reconcileOrder(readOrder(prefs[Keys.CATEGORY_ORDER]), todoIndex(rows).categories.keys))
                }
            }
        }
        if (changed) withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) {
            runCatching { com.jungur1.todobriefing.scheduler.BriefingScheduler.refreshNotifications(context.applicationContext) }
        }
        return result
    }

    suspend fun notificationState() = decodeState(context.briefingDataStore.data.first(), false)

    private object Keys {
        val INITIALIZED = booleanPreferencesKey("initialized_v2")
        val TODOS_JSON = stringPreferencesKey("todos_json")
        val EVENT_ONLY = booleanPreferencesKey("event_only")
        val IS_LIVE_ENABLED = booleanPreferencesKey("is_live_enabled")
        val CHIP_FORMAT = stringPreferencesKey("chip_format")
        val USE_MANUAL_OVERRIDE = booleanPreferencesKey("use_manual_override")
        val MANUAL_CHIP_TEXT = stringPreferencesKey("manual_chip_text")
        val MANUAL_TITLE = stringPreferencesKey("manual_title")
        val MANUAL_BODY = stringPreferencesKey("manual_body")
        val HIDE_DETAILS_LOCKSCREEN = booleanPreferencesKey("hide_details_lockscreen")
        val DISPLAY_WINDOW_POLICY = stringPreferencesKey("display_window_policy")
        val REDUCE_TRANSPARENCY = booleanPreferencesKey("reduce_transparency")
        val GITHUB_REPO = stringPreferencesKey("github_repo")
        val DISMISSED_DATE = stringPreferencesKey("dismissed_date")
        val ACTIVE_DATE = stringPreferencesKey("active_date")
        val DAY_CLOSED_DATE = stringPreferencesKey("day_closed_date")
        val COMPLETION_HISTORY_JSON = stringPreferencesKey("completion_history_json")
        val SYNC_SOURCE_MODE = stringPreferencesKey("sync_source_mode")
        val SYNC_FEED_URL = stringPreferencesKey("sync_feed_url")
        val SYNC_AUTH_MODE = stringPreferencesKey("sync_auth_mode")
        val SYNC_AUTO_REFRESH = booleanPreferencesKey("sync_auto_refresh")
        val SYNC_DOCUMENT_URI = stringPreferencesKey("sync_document_uri")
        val SYNC_DOCUMENT_NAME = stringPreferencesKey("sync_document_name")
        val LAST_BRIEFING_SYNC_AT = longPreferencesKey("last_briefing_sync_at")
        val LAST_BRIEFING_SYNC_STATUS = stringPreferencesKey("last_briefing_sync_status")
        val LAST_BRIEFING_SYNC_ATTEMPT_AT = longPreferencesKey("last_briefing_sync_attempt_at")
        val LAST_BRIEFING_SYNC_ERROR_KIND = stringPreferencesKey("last_briefing_sync_error_kind")
        val SYNCED_SNAPSHOT_JSON = stringPreferencesKey("synced_snapshot_json")
        val SHOW_WEATHER = booleanPreferencesKey("show_weather")
        val SHOW_TODAY_EVENTS = booleanPreferencesKey("show_today_events")
        val SHOW_TOMORROW_EVENTS = booleanPreferencesKey("show_tomorrow_events")
        val COMPACT_TODO_LAYOUT = booleanPreferencesKey("compact_todo_layout")
        val CATEGORY_ORDER = stringPreferencesKey("category_order")
        val HOME_SECTION_ORDER = stringPreferencesKey("home_section_order")
        val WEATHER_REGION = stringPreferencesKey("weather_region")
        val MORNING_ALARM_ENABLED = booleanPreferencesKey("morning_alarm_enabled")
        val MORNING_ALARM_HOUR = intPreferencesKey("morning_alarm_hour")
        val MORNING_ALARM_MINUTE = intPreferencesKey("morning_alarm_minute")
        val MORNING_ALARM_PLAY_SOUND = booleanPreferencesKey("morning_alarm_play_sound")
        val BOTTOM_TABS = booleanPreferencesKey("show_bottom_tabs")
        val WEATHER_SCENE = booleanPreferencesKey("weather_scene")
        val SHOWMILESTONES = booleanPreferencesKey("planner_showMilestones")
        val WIDGETMILESTONE = booleanPreferencesKey("planner_widgetMilestone")
        val SHOWREPORTS = booleanPreferencesKey("planner_showReports")
        val SHOWSERIES = booleanPreferencesKey("planner_showSeries")
        val SHOWPHOTOS = booleanPreferencesKey("planner_showPhotos")
        val SHOWELAPSED = booleanPreferencesKey("planner_showElapsed")
        val ALLOWSWIPE = booleanPreferencesKey("planner_allowSwipe")
        val SWIPETOMORROW = booleanPreferencesKey("planner_swipeTomorrow")
        val SWIPECOMMIT = booleanPreferencesKey("planner_swipeCommit")
        val INTERVAL=intPreferencesKey("refresh_interval")
        val OFFLINE=booleanPreferencesKey("sync_offline")
        val ALERTS = stringPreferencesKey("alert_prefs")
        val PLANNER = stringPreferencesKey("planner_prefs")
        val TRASH = stringPreferencesKey("local_trash")
        val CARRIED = stringPreferencesKey("carried_day")
        val CONTROLS = stringPreferencesKey("row_controls")
        val PERSONAL = stringPreferencesKey("personal_style")
        val VISUAL_THEME = stringPreferencesKey("visual_theme")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val CACHED_WEATHER_JSON = stringPreferencesKey("cached_weather_json")
        val TODO_TOMBSTONES_JSON = stringPreferencesKey("todo_tombstones_json")
        val TODO_SERVER_ENABLED = booleanPreferencesKey("todo_server_enabled")
        val TODO_SERVER_URL = stringPreferencesKey("todo_server_url")
        val SYNC_CURSOR = longPreferencesKey("todo_cursor")
        val SYNC_SCOPE = stringPreferencesKey("todo_scope")
        val TODO_SERVER_BASE_JSON = stringPreferencesKey("todo_server_base_json")
        val TODO_SERVER_PENDING_DONE_JSON = stringPreferencesKey("todo_server_pending_done_json")
        val LAST_TODO_SERVER_SYNC_AT = longPreferencesKey("last_todo_server_sync_at")
        val LAST_TODO_SERVER_SYNC_STATUS = stringPreferencesKey("last_todo_server_sync_status")
        val LAST_TODO_SERVER_SYNC_FAILED = booleanPreferencesKey("last_todo_server_sync_failed")
    }

    companion object {
        /** 삭제 툼스톤 보관 기간. 뮤이가 미완료 할 일을 며칠 이월해도 되살아나지 않게 넉넉히 둔다. */
        const val TOMBSTONE_TTL_MILLIS = 7L * 24 * 60 * 60 * 1000
    }

    /** 삭제 직후 되돌리기에 쓰는 정보: 지운 항목과 원래 위치. */
    data class DeletedTodo(val todo: BriefingTodo, val index: Int)

    val stateFlow: Flow<StoredBriefingState> = context.briefingDataStore.data.map { prefs ->
        decodeState(prefs)
    }.flowOn(Dispatchers.Default)

    suspend fun getState(): StoredBriefingState {
        return stateFlow.first()
    }

    suspend fun ensureInitializedAndRollover(nowMillis: Long = System.currentTimeMillis()): StoredBriefingState {
        val today = BriefingEngine.formatTodayDateKey(nowMillis)
        context.briefingDataStore.edit { prefs ->
            val oldBase = decodeStringMap(prefs[Keys.TODO_SERVER_BASE_JSON].orEmpty())
            if (oldBase.values.any { it.count { c -> c == '\u0001' } in setOf(4, 6, 7) }) {
                val upgraded = oldBase.toMutableMap()
                for (todo in decodeTodos(prefs[Keys.TODOS_JSON].orEmpty())) {
                    com.jungur1.todobriefing.domain.TodoServerMerge.upgradedFingerprint(todo, oldBase[todo.id])
                        ?.let { upgraded[todo.id] = it }
                }
                prefs[Keys.TODO_SERVER_BASE_JSON] = encodeStringMap(upgraded)
            }
            val initialized = prefs[Keys.INITIALIZED] ?: false
            if (!initialized) {
                prefs[Keys.INITIALIZED] = true
                prefs[Keys.ACTIVE_DATE] = today
                prefs[Keys.TODOS_JSON] = encodeTodos(defaultStarterTodos(nowMillis))
            } else {
                val activeDate = prefs[Keys.ACTIVE_DATE].orEmpty()
                if (activeDate != today) {
                    val currentTodos = decodeTodos(prefs[Keys.TODOS_JSON].orEmpty())
                    if (activeDate.isNotBlank() && currentTodos.isNotEmpty()) {
                        val existingHistory = decodeCompletionHistory(prefs[Keys.COMPLETION_HISTORY_JSON].orEmpty())
                        val updatedHistory = BriefingEngine.upsertCompletionRecord(maxDays = 93,
                            history = existingHistory,
                            date = activeDate,
                            totalCount = BriefingEngine.todosForDay(currentTodos, activeDate).size,
                            completedCount = BriefingEngine.todosForDay(currentTodos, activeDate).count { it.isDone }
                        )
                        prefs[Keys.COMPLETION_HISTORY_JSON] = encodeCompletionHistory(updatedHistory)
                    }
                    val (newDate, rolledTodos) = BriefingEngine.rolloverIfNeeded(
                        activeDate = activeDate,
                        todayDate = today,
                        todos = currentTodos
                    )
                    if (prefs[Keys.TODO_SERVER_ENABLED] == true) {
                        // 하루가 넘어가며 빠진 완료 항목: 아직 서버에 완료로 못 올렸을 수 있으니 다음 동기화 때 완료로 알린다.
                        val keptIds = rolledTodos.mapTo(HashSet()) { it.id }
                        val dropped = currentTodos.filter { it.isDone && it.id !in keptIds }.map { it.id }
                        if (dropped.isNotEmpty()) {
                            val pending = decodeStringSet(prefs[Keys.TODO_SERVER_PENDING_DONE_JSON].orEmpty())
                            pending.addAll(dropped)
                            prefs[Keys.TODO_SERVER_PENDING_DONE_JSON] = encodeStringSet(pending.toList().takeLast(300).toSet())
                        }
                    }
                    prefs[Keys.ACTIVE_DATE] = newDate
                    // 날짜 필드가 없던 버전의 완료 항목도 날짜 목록과 같은 생성일 기준으로 보존한다.
                    val pastDone = currentTodos.filter {
                        it.isDone && !it.isDailyRoutine && (it.date ?: "") < today
                    }.map { if (it.date == null) it.copy(date = BriefingEngine.formatTodayDateKey(it.createdAt)) else it }
                    prefs[Keys.TODOS_JSON] = encodeTodos(rolledTodos + pastDone)
                    val snapshot = decodeSnapshot(prefs[Keys.SYNCED_SNAPSHOT_JSON].orEmpty())
                    if (snapshot.date.isNotBlank() && snapshot.date != today) {
                        prefs[Keys.SYNCED_SNAPSHOT_JSON] = ""
                    }
                    if (prefs[Keys.DISMISSED_DATE] != today) {
                        prefs[Keys.DISMISSED_DATE] = ""
                    }
                    if (prefs[Keys.DAY_CLOSED_DATE] != today) {
                        prefs[Keys.DAY_CLOSED_DATE] = ""
                    }
                }
            }
            val plan = com.jungur1.todobriefing.model.PlannerPrefs.decode(prefs[Keys.PLANNER])
            if (plan.carry && prefs[Keys.CARRIED] != today &&
                java.time.Instant.ofEpochMilli(nowMillis).atZone(java.time.ZoneId.systemDefault()).hour >= plan.start) {
                val before = decodeTodos(prefs[Keys.TODOS_JSON].orEmpty())
                val after = plan.carryTo(java.time.LocalDate.parse(today),before)
                if (after != before) prefs[Keys.TODOS_JSON] = encodeTodos(after)
                prefs[Keys.CARRIED] = today
            }
        }
        return getState()
    }

    suspend fun addTodo(
        title: String,
        isPriority: Boolean = false,
        due: String? = null,
        isDailyRoutine: Boolean = false, day: String? = null, name: String? = null, color: Int? = null
    ) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        val cleanDue = due?.trim()?.ifEmpty { null }
        val today = BriefingEngine.formatTodayDateKey()
        context.briefingDataStore.edit { prefs ->
            val list = decodeTodos(prefs[Keys.TODOS_JSON].orEmpty()).toMutableList()
            list.add(
                BriefingTodo(
                    id = UUID.randomUUID().toString(),
                    title = clean,
                    isDone = false,
                    isPriority = isPriority,
                    due = cleanDue,
                    isDailyRoutine = isDailyRoutine,
                    createdAt = System.currentTimeMillis(),
                    date = day ?: today, listName = name, listColor = color
                )
            )
            prefs[Keys.TODOS_JSON] = encodeTodos(list.recolor(name, color))
            syncTodayHistoryInPrefs(prefs, today, list)
        }
    }

    suspend fun addRows(rows: List<BriefingTodo>) {
        if (rows.isEmpty()) return
        val today = BriefingEngine.formatTodayDateKey()
        context.briefingDataStore.edit { prefs ->
            val list = (decodeTodos(prefs[Keys.TODOS_JSON].orEmpty()) + rows).distinctBy { it.id }
            prefs[Keys.TODOS_JSON] = encodeTodos(list)
            syncTodayHistoryInPrefs(prefs, today, list)
        }
    }

    suspend fun shift(ids:Set<String>, target:String, expected:Map<String,String?>? = null):Map<String,String?> {
        val previous = mutableMapOf<String,String?>()
        context.briefingDataStore.edit { prefs ->
            val list = decodeTodos(prefs[Keys.TODOS_JSON].orEmpty()).map { item ->
                if (item.id !in ids || !item.canReschedule() || (expected != null && item.date != target)) item
                else {
                    previous[item.id] = item.date
                    item.copy(date = if (expected == null) target else expected[item.id])
                }
            }
            prefs[Keys.TODOS_JSON] = encodeTodos(list)
            syncTodayHistoryInPrefs(prefs, BriefingEngine.formatTodayDateKey(), list)
        }
        return previous
    }

    suspend fun addTodosBulk(titles: List<String>, day: String? = null, name: String? = null, color: Int? = null,
                             priority: Boolean = false, daily: Boolean = false) {
        if (titles.isEmpty()) return
        val today = BriefingEngine.formatTodayDateKey()
        context.briefingDataStore.edit { prefs ->
            val list = decodeTodos(prefs[Keys.TODOS_JSON].orEmpty()).toMutableList()
            val now = System.currentTimeMillis()
            titles.forEachIndexed { index, raw ->
                val clean = raw.trim()
                if (clean.isNotEmpty()) {
                    list.add(
                        BriefingTodo(
                            id = UUID.randomUUID().toString(),
                            title = clean,
                            isDone = false,
                            isPriority = priority, isDailyRoutine = daily,
                            createdAt = now + index,
                            date = day ?: today, listName = name, listColor = color
                        )
                    )
                }
            }
            prefs[Keys.TODOS_JSON] = encodeTodos(list.recolor(name, color))
            syncTodayHistoryInPrefs(prefs, today, list)
        }
    }

    suspend fun toggleTodo(id: String) {
        val today = BriefingEngine.formatTodayDateKey()
        context.briefingDataStore.edit { prefs ->
            val list = decodeTodos(prefs[Keys.TODOS_JSON].orEmpty()).map { item ->
                if (item.id == id) item.copy(isDone = !item.isDone) else item
            }
            prefs[Keys.TODOS_JSON] = encodeTodos(list)
            syncTodayHistoryInPrefs(prefs, today, list)
        }
    }

    suspend fun togglePriority(id: String) {
        context.briefingDataStore.edit { prefs ->
            val list = decodeTodos(prefs[Keys.TODOS_JSON].orEmpty()).map { item ->
                if (item.id == id) item.copy(isPriority = !item.isPriority) else item
            }
            prefs[Keys.TODOS_JSON] = encodeTodos(list)
        }
    }

    /**
     * 할 일을 지우고 툼스톤(삭제 키 목록)을 남긴다. 연동 할 일이 다음 동기화 때 되살아나지 않게 한다.
     * 되돌리기용으로 지운 항목과 위치를 돌려준다.
     */
    suspend fun deleteTodo(id: String, nowMillis: Long = System.currentTimeMillis()): DeletedTodo? {
        var deleted: DeletedTodo? = null
        context.briefingDataStore.edit { prefs ->
            val list = decodeTodos(prefs[Keys.TODOS_JSON].orEmpty())
            val index = list.indexOfFirst { it.id == id }
            if (index < 0) return@edit
            val target = list[index]
            deleted = DeletedTodo(target, index)
            if (com.jungur1.todobriefing.model.PlannerPrefs.decode(prefs[Keys.PLANNER]).trash) {
                val recent=decodeTodos(prefs[Keys.TRASH].orEmpty()).filterNot { it.id==id }
                prefs[Keys.TRASH] = encodeTodos((listOf(target)+recent).take(30))
            }
            val remaining = list.filterNot { it.id == id }
            prefs[Keys.TODOS_JSON] = encodeTodos(remaining)
            syncTodayHistoryInPrefs(prefs, BriefingEngine.formatTodayDateKey(nowMillis), remaining)
            val tombstones = pruneTombstones(decodeTombstones(prefs[Keys.TODO_TOMBSTONES_JSON].orEmpty()), nowMillis)
            BriefingEngine.todoTombstoneKeys(target.id, target.title).forEach { tombstones[it] = nowMillis }
            prefs[Keys.TODO_TOMBSTONES_JSON] = encodeTombstones(tombstones)
        }
        return deleted
    }

    /**
     * 하루 마감 처리: 오늘 완료 기록을 7일 보관함에 확정 저장하고,
     * 버리기로 선택한 미완료 항목을 정리한 뒤 오늘 마감 완료 날짜를 기록한다.
     */
    suspend fun closeOutDay(
        discardIds: Set<String>,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val today = BriefingEngine.formatTodayDateKey(nowMillis)
        context.briefingDataStore.edit { prefs ->
            val currentList = decodeTodos(prefs[Keys.TODOS_JSON].orEmpty())
            syncTodayHistoryInPrefs(prefs, today, currentList)
            val remaining = if (discardIds.isEmpty()) {
                currentList
            } else {
                currentList.filterNot { it.id in discardIds }
            }
            // 버린 연동 할 일도 다음 동기화 때 되살아나지 않게 툼스톤을 남긴다.
            if (discardIds.isNotEmpty()) {
                val tombstones = pruneTombstones(decodeTombstones(prefs[Keys.TODO_TOMBSTONES_JSON].orEmpty()), nowMillis)
                currentList.filter { it.id in discardIds }.forEach { todo ->
                    BriefingEngine.todoTombstoneKeys(todo.id, todo.title).forEach { tombstones[it] = nowMillis }
                }
                prefs[Keys.TODO_TOMBSTONES_JSON] = encodeTombstones(tombstones)
            }
            prefs[Keys.TODOS_JSON] = encodeTodos(remaining)
            prefs[Keys.DAY_CLOSED_DATE] = today
        }
    }

    /** 삭제 되돌리기: 원래 위치에 다시 넣고 툼스톤을 지운다. */
    suspend fun restoreTodo(deleted: DeletedTodo) {
        context.briefingDataStore.edit { prefs ->
            val list = decodeTodos(prefs[Keys.TODOS_JSON].orEmpty()).toMutableList()
            prefs[Keys.TRASH] = encodeTodos(decodeTodos(prefs[Keys.TRASH].orEmpty()).filterNot { it.id==deleted.todo.id })
            if (list.none { it.id == deleted.todo.id }) {
                list.add(deleted.index.coerceIn(0, list.size), deleted.todo)
                prefs[Keys.TODOS_JSON] = encodeTodos(list)
                syncTodayHistoryInPrefs(prefs, BriefingEngine.formatTodayDateKey(), list)
            }
            val tombstones = decodeTombstones(prefs[Keys.TODO_TOMBSTONES_JSON].orEmpty())
            BriefingEngine.todoTombstoneKeys(deleted.todo.id, deleted.todo.title).forEach { tombstones.remove(it) }
            prefs[Keys.TODO_TOMBSTONES_JSON] = encodeTombstones(tombstones)
        }
    }

    /**
     * 제목·마감 편집. 연동 할 일의 제목을 바꾸면 옛 제목으로 다시 들어오는 항목이
     * 중복으로 생기지 않도록 옛 제목 키를 툼스톤에 남긴다.
     */
    private fun List<BriefingTodo>.recolor(name: String?, color: Int?) =
        map { if (name != null && it.listName == name) it.copy(listColor = color) else it }

    suspend fun moveList(ids: Set<String>, name: String?, color: Int?) {
        context.briefingDataStore.edit { prefs ->
            val items = decodeTodos(prefs[Keys.TODOS_JSON].orEmpty())
            prefs[Keys.TODOS_JSON] = encodeTodos(items.map {
                if (it.id in ids) it.copy(listName = name, listColor = color) else it
            }.recolor(name, color))
        }
    }

    suspend fun editTodo(draft: BriefingTodo, nowMillis: Long = System.currentTimeMillis()) {
        val id = draft.id
        val cleanTitle = draft.title.trim()
        if (cleanTitle.isEmpty()) return
        val cleanDue = draft.due?.trim()?.ifEmpty { null }
        context.briefingDataStore.edit { prefs ->
            val list = decodeTodos(prefs[Keys.TODOS_JSON].orEmpty())
            val target = list.firstOrNull { it.id == id } ?: return@edit
            val updated = list.map { if (it.id == id) it.copy(title = cleanTitle, due = cleanDue, date=draft.date, memo=draft.memo,
                isDailyRoutine=draft.isDailyRoutine, details=draft.details, listName=draft.listName, listColor=draft.listColor) else it }.recolor(draft.listName, draft.listColor)
            prefs[Keys.TODOS_JSON] = encodeTodos(updated)
            syncTodayHistoryInPrefs(prefs, BriefingEngine.formatTodayDateKey(nowMillis), updated)
            if (!target.title.trim().equals(cleanTitle, ignoreCase = true)) {
                val tombstones = pruneTombstones(decodeTombstones(prefs[Keys.TODO_TOMBSTONES_JSON].orEmpty()), nowMillis)
                BriefingEngine.todoTombstoneKeys(null, target.title).forEach { tombstones[it] = nowMillis }
                // 새 제목이 예전에 지운 제목과 같으면 그 툼스톤은 풀어 준다.
                BriefingEngine.todoTombstoneKeys(null, cleanTitle).forEach { tombstones.remove(it) }
                prefs[Keys.TODO_TOMBSTONES_JSON] = encodeTombstones(tombstones)
            }
        }
    }

    /** 특정 할 일의 완료 상태를 지정한다. 바뀐 항목을 돌려준다(없거나 이미 그 상태면 null). */
    suspend fun setTodoDone(id: String, done: Boolean): BriefingTodo? {
        var changed: BriefingTodo? = null
        context.briefingDataStore.edit { prefs ->
            val list = decodeTodos(prefs[Keys.TODOS_JSON].orEmpty())
            val target = list.firstOrNull { it.id == id } ?: return@edit
            if (target.isDone == done) return@edit
            changed = target.copy(isDone = done)
            val updated = list.map { if (it.id == id) it.copy(isDone = done) else it }
            prefs[Keys.TODOS_JSON] = encodeTodos(updated)
            syncTodayHistoryInPrefs(prefs, BriefingEngine.formatTodayDateKey(), updated)
        }
        return changed
    }

    suspend fun completeNextIncompleteTodo(): BriefingTodo? {
        var completedItem: BriefingTodo? = null
        val today = BriefingEngine.formatTodayDateKey()
        context.briefingDataStore.edit { prefs ->
            val list = decodeTodos(prefs[Keys.TODOS_JSON].orEmpty())
            val next = BriefingEngine.todosForDay(list, today)
                .filter { !it.isDone }
                .sortedWith(compareByDescending<BriefingTodo> { it.isPriority }.thenBy { it.createdAt })
                .firstOrNull()
            if (next != null) {
                completedItem = next
                val updated = list.map { if (it.id == next.id) it.copy(isDone = true) else it }
                prefs[Keys.TODOS_JSON] = encodeTodos(updated)
                syncTodayHistoryInPrefs(prefs, today, updated)
            }
        }
        return completedItem
    }

    private fun syncTodayHistoryInPrefs(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        today: String,
        todos: List<BriefingTodo>
    ) {
        val existingHistory = decodeCompletionHistory(prefs[Keys.COMPLETION_HISTORY_JSON].orEmpty())
        val updatedHistory = BriefingEngine.upsertCompletionRecord(maxDays = 93,
            history = existingHistory,
            date = today,
            totalCount = todoIndex(todos).day(today, today).size,
            completedCount = todoIndex(todos).day(today, today).count { it.isDone }
        )
        prefs[Keys.COMPLETION_HISTORY_JSON] = encodeCompletionHistory(updatedHistory)
    }

    suspend fun saveOrder(names: List<String>, sections: List<com.jungur1.todobriefing.model.HomeSection>) {
        context.briefingDataStore.edit { prefs ->
            val rows = decodeTodos(prefs[Keys.TODOS_JSON].orEmpty())
            prefs[Keys.CATEGORY_ORDER] = writeOrder(reconcileOrder(names, todoIndex(rows).categories.keys))
            prefs[Keys.HOME_SECTION_ORDER] = sections.joinToString(",") { it.name }
        }
    }

    suspend fun updateSettings(transform: (BriefingSettings) -> BriefingSettings) {
        context.briefingDataStore.edit { prefs ->
            val current = decodeState(prefs).settings
            val next = transform(current)
            prefs[Keys.EVENT_ONLY] = next.eventOnly
            prefs[Keys.IS_LIVE_ENABLED] = next.isLiveEnabled
            prefs[Keys.CHIP_FORMAT] = next.chipFormat.name
            prefs[Keys.USE_MANUAL_OVERRIDE] = next.useManualOverride
            prefs[Keys.MANUAL_CHIP_TEXT] = next.manualChipText
            prefs[Keys.MANUAL_TITLE] = next.manualTitle
            prefs[Keys.MANUAL_BODY] = next.manualBody
            prefs[Keys.HIDE_DETAILS_LOCKSCREEN] = next.hideDetailsOnLockscreen
            prefs[Keys.DISPLAY_WINDOW_POLICY] = next.displayWindowPolicy.name
            prefs[Keys.REDUCE_TRANSPARENCY] = next.reduceTransparency
            prefs[Keys.GITHUB_REPO] = next.githubRepo.trim().ifEmpty { BriefingSettings.DEFAULT_GITHUB_REPO }
            prefs[Keys.DISMISSED_DATE] = next.dismissedDate
            prefs[Keys.ACTIVE_DATE] = next.activeDate
            prefs[Keys.DAY_CLOSED_DATE] = next.dayClosedDate
            prefs[Keys.SYNC_SOURCE_MODE] = next.syncSourceMode.name
            prefs[Keys.SYNC_FEED_URL] = next.syncFeedUrl.trim()
            prefs[Keys.SYNC_AUTH_MODE] = next.syncAuthMode.name
            prefs[Keys.SYNC_AUTO_REFRESH] = next.syncAutoRefresh
            prefs[Keys.SYNC_DOCUMENT_URI] = next.syncDocumentUri.trim()
            prefs[Keys.SYNC_DOCUMENT_NAME] = next.syncDocumentName.trim()
            prefs[Keys.LAST_BRIEFING_SYNC_AT] = next.lastBriefingSyncAt
            prefs[Keys.LAST_BRIEFING_SYNC_STATUS] = next.lastBriefingSyncStatus
            prefs[Keys.SHOW_WEATHER] = next.showWeather
            prefs[Keys.SHOW_TODAY_EVENTS] = next.showTodayEvents
            prefs[Keys.SHOW_TOMORROW_EVENTS] = next.showTomorrowEvents
            prefs[Keys.COMPACT_TODO_LAYOUT] = next.compactTodoLayout
            prefs[Keys.HOME_SECTION_ORDER] = HomeSection.normalizeOrder(next.homeSectionOrder).joinToString(",") { it.name }
            prefs[Keys.WEATHER_REGION] = next.weatherRegion.name
            prefs[Keys.BOTTOM_TABS] = next.bottomTabs
            prefs[Keys.WEATHER_SCENE] = next.weatherScene
            prefs[Keys.SHOWMILESTONES] = next.showMilestones
            prefs[Keys.WIDGETMILESTONE] = next.widgetMilestone
            prefs[Keys.SHOWREPORTS] = next.showReports
            prefs[Keys.SHOWSERIES] = next.showSeries
            prefs[Keys.SHOWPHOTOS] = next.showPhotos
            prefs[Keys.SHOWELAPSED] = next.showElapsed
            prefs[Keys.ALLOWSWIPE] = next.allowSwipe
            prefs[Keys.SWIPETOMORROW] = next.swipeTomorrow
            prefs[Keys.SWIPECOMMIT] = next.swipeCommit
            prefs[Keys.OFFLINE]=next.offline
            prefs[Keys.INTERVAL]=next.interval
            prefs[Keys.ALERTS] = next.alerts.encode()
            prefs[Keys.PLANNER] = next.planner.encode()
            prefs[Keys.CONTROLS] = next.controls.encode()
            prefs[Keys.PERSONAL] = next.personal.encode()
            prefs[Keys.VISUAL_THEME] = next.visualTheme.key
            prefs[Keys.THEME_MODE] = next.themeMode.name
            prefs[Keys.MORNING_ALARM_ENABLED] = next.morningAlarmEnabled
            prefs[Keys.MORNING_ALARM_HOUR] = next.morningAlarmHour.coerceIn(0, 23)
            prefs[Keys.MORNING_ALARM_MINUTE] = next.morningAlarmMinute.coerceIn(0, 59)
            prefs[Keys.MORNING_ALARM_PLAY_SOUND] = next.morningAlarmPlaySound
            prefs[Keys.TODO_SERVER_ENABLED] = next.todoServerEnabled
            prefs[Keys.TODO_SERVER_URL] = next.todoServerUrl.trim()
        }
    }

    suspend fun saveCachedWeather(weather: WeatherInfo) {
        context.briefingDataStore.edit { prefs ->
            prefs[Keys.CACHED_WEATHER_JSON] = encodeWeather(weather)
        }
    }

    suspend fun applySyncedBriefing(
        parsed: ParsedBriefing,
        nowMillis: Long = System.currentTimeMillis(),
        selectedDocument: String? = null,
        displayName: String = ""
    ) {
        context.briefingDataStore.edit { prefs ->
            if (selectedDocument != null) {
                prefs[Keys.SYNC_SOURCE_MODE] = BriefingSyncSourceMode.DOCUMENT_FILE.name
                prefs[Keys.SYNC_DOCUMENT_URI] = selectedDocument
                prefs[Keys.SYNC_DOCUMENT_NAME] = displayName
            }
            val currentTodos = decodeTodos(prefs[Keys.TODOS_JSON].orEmpty())
            val tombstones = pruneTombstones(decodeTombstones(prefs[Keys.TODO_TOMBSTONES_JSON].orEmpty()), nowMillis)
            val mergedTodos = BriefingEngine.mergeTodos(
                existing = currentTodos,
                incoming = if (parsed.date == BriefingEngine.formatTodayDateKey(nowMillis)) parsed.todos else emptyList(),
                nowMillis = nowMillis,
                tombstones = tombstones.keys
            )
            prefs[Keys.TODOS_JSON] = encodeTodos(mergedTodos)
            prefs[Keys.TODO_TOMBSTONES_JSON] = encodeTombstones(tombstones)
            val snapshot = SyncedBriefingSnapshot(
                date = parsed.date,
                sourceLabel = parsed.sourceLabel,
                summaryLines = parsed.summaryLines,
                events = parsed.events,
                title = parsed.title,
                chipText = parsed.chipText,
                tomorrowEvents = parsed.tomorrowEvents,
                weather = parsed.weather
            )
            prefs[Keys.SYNCED_SNAPSHOT_JSON] = encodeSnapshot(snapshot)
            prefs[Keys.LAST_BRIEFING_SYNC_AT] = nowMillis
            prefs[Keys.LAST_BRIEFING_SYNC_ATTEMPT_AT] = nowMillis
            prefs[Keys.LAST_BRIEFING_SYNC_ERROR_KIND] = ""
            prefs[Keys.LAST_BRIEFING_SYNC_STATUS] =
                "동기화 성공 (${parsed.sourceLabel} · 할 일 ${parsed.todos.size}건 · 일정 ${parsed.events.size}건)"
        }
    }

    /**
     * 동기화 실패를 기록한다. 마지막 성공 시각([Keys.LAST_BRIEFING_SYNC_AT])은 건드리지 않고
     * 시도 시각과 오류 종류만 바꾼다. 그래야 화면이 실패를 "방금 갱신"으로 보이지 않는다.
     */
    suspend fun recordBriefingSyncFailure(
        message: String,
        kind: BriefingSyncErrorKind,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        context.briefingDataStore.edit { prefs ->
            prefs[Keys.LAST_BRIEFING_SYNC_STATUS] = message
            prefs[Keys.LAST_BRIEFING_SYNC_ATTEMPT_AT] = nowMillis
            prefs[Keys.LAST_BRIEFING_SYNC_ERROR_KIND] = kind.name
        }
    }

    suspend fun clearSyncedBriefing() {
        context.briefingDataStore.edit { prefs ->
            prefs[Keys.SYNCED_SNAPSHOT_JSON] = ""
            prefs[Keys.LAST_BRIEFING_SYNC_STATUS] = "연동된 브리핑 데이터를 초기화했습니다."
            prefs[Keys.LAST_BRIEFING_SYNC_ERROR_KIND] = ""
        }
    }

    /** 전용 투두 서버 동기화 직전에 읽는 앱 쪽 상태. */
    data class TodoServerLocalState(
        val cursor: Long?, val scope: String?,
        val todos: List<BriefingTodo>,
        val base: Map<String, String>,
        val tombstoneKeys: Set<String>,
        val pendingDoneIds: Set<String>,
        val activeDate: String
    )

    suspend fun readTodoServerLocalState(): TodoServerLocalState = withContext(Dispatchers.Default) {
        val prefs = context.briefingDataStore.data.first()
        TodoServerLocalState(
            cursor = prefs[Keys.SYNC_CURSOR], scope = prefs[Keys.SYNC_SCOPE],
            todos = decodeTodos(prefs[Keys.TODOS_JSON].orEmpty()),
            base = decodeStringMap(prefs[Keys.TODO_SERVER_BASE_JSON].orEmpty()),
            tombstoneKeys = decodeTombstones(prefs[Keys.TODO_TOMBSTONES_JSON].orEmpty()).keys,
            pendingDoneIds = decodeStringSet(prefs[Keys.TODO_SERVER_PENDING_DONE_JSON].orEmpty()),
            activeDate = prefs[Keys.ACTIVE_DATE].orEmpty()
        )
    }

    /**
     * 서버 응답을 반영한다. 요청 중에 사용자가 바꾼 항목은 [TodoServerMerge.merge]가 앱 쪽을 남긴다.
     */
    suspend fun applyTodoServerResult(
        start: TodoServerLocalState,
        serverTodos: List<BriefingTodo>,
        failedIds: Set<String>,
        sent: com.jungur1.todobriefing.domain.TodoServerMerge.Push,
        meta: com.jungur1.todobriefing.sync.SyncMeta, scope: String,
        statusMessage: String,
        completedSync: Boolean = true, failedSync: Boolean = false,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        context.briefingDataStore.edit { prefs ->
            val nowTodos = decodeTodos(prefs[Keys.TODOS_JSON].orEmpty())
            val tombstones = decodeTombstones(prefs[Keys.TODO_TOMBSTONES_JSON].orEmpty())
            val merged = com.jungur1.todobriefing.domain.TodoServerMerge.merge(
                start = start.todos,
                now = nowTodos,
                server = serverTodos.filterNot { it.id in start.pendingDoneIds && (it.id !in sent.doneOnly || it.id in failedIds) },
                baseOld = start.base,
                tombstoneKeys = tombstones.keys,
                failedIds = failedIds, deletedIds = meta.deleted, sent = sent
            )
            meta.cursor?.let {
                prefs[Keys.SYNC_CURSOR] = it
                prefs[Keys.SYNC_SCOPE] = scope
            }
            prefs[Keys.TODOS_JSON] = encodeTodos(merged.todos)
            prefs[Keys.TODO_SERVER_BASE_JSON] = encodeStringMap(merged.base)
            val pending = decodeStringSet(prefs[Keys.TODO_SERVER_PENDING_DONE_JSON].orEmpty())
            pending.removeAll(sent.doneOnly.toSet() - failedIds)
            prefs[Keys.TODO_SERVER_PENDING_DONE_JSON] = encodeStringSet(pending)
            syncTodayHistoryInPrefs(prefs, BriefingEngine.formatTodayDateKey(nowMillis), merged.todos)
            if (completedSync) prefs[Keys.LAST_TODO_SERVER_SYNC_AT] = nowMillis
            prefs[Keys.LAST_TODO_SERVER_SYNC_STATUS] = statusMessage
            prefs[Keys.LAST_TODO_SERVER_SYNC_FAILED] = failedSync
        }
    }

    suspend fun recordTodoServerStatus(message: String, failed: Boolean) {
        context.briefingDataStore.edit { prefs ->
            prefs[Keys.LAST_TODO_SERVER_SYNC_STATUS] = message
            prefs[Keys.LAST_TODO_SERVER_SYNC_FAILED] = failed
        }
    }

    /** 다른 서버로 바꾸거나 연동을 끌 때: 맞춘 기록을 지워 다음 연결 때 앱 할 일을 새로 올린다. */
    suspend fun resetTodoServerBase() {
        context.briefingDataStore.edit { prefs ->
            prefs.remove(Keys.SYNC_CURSOR)
            prefs[Keys.TODO_SERVER_BASE_JSON] = ""
            prefs[Keys.TODO_SERVER_PENDING_DONE_JSON] = ""
        }
    }

    private fun decodeState(prefs: Preferences, history: Boolean = true): StoredBriefingState {
        val todos = decodeTodos(prefs[Keys.TODOS_JSON].orEmpty())
        val chipFormat = prefs[Keys.CHIP_FORMAT]
            ?.let { runCatching { ChipFormat.valueOf(it) }.getOrNull() }
            ?: ChipFormat.REMAINING_TODOS
        val displayWindow = prefs[Keys.DISPLAY_WINDOW_POLICY]
            ?.let { runCatching { DisplayWindowPolicy.valueOf(it) }.getOrNull() }
            ?: DisplayWindowPolicy.ALWAYS
        val syncSourceMode = prefs[Keys.SYNC_SOURCE_MODE]
            ?.let { runCatching { BriefingSyncSourceMode.valueOf(it) }.getOrNull() }
            ?: BriefingSyncSourceMode.NONE
        val syncAuthMode = prefs[Keys.SYNC_AUTH_MODE]
            ?.let { runCatching { BriefingAuthMode.valueOf(it) }.getOrNull() }
            ?: BriefingAuthMode.NONE

        val sectionOrderRaw = prefs[Keys.HOME_SECTION_ORDER].orEmpty()
        val parsedSectionOrder = if (sectionOrderRaw.isBlank()) {
            HomeSection.defaultOrder
        } else {
            HomeSection.normalizeOrder(
                sectionOrderRaw.split(",").mapNotNull { token ->
                    runCatching { HomeSection.valueOf(token.trim()) }.getOrNull()
                }
            )
        }
        val weatherRegion = prefs[Keys.WEATHER_REGION]
            ?.let { runCatching { WeatherRegion.valueOf(it) }.getOrNull() }
            ?: WeatherRegion.SEOUL

        val settings = BriefingSettings(
            eventOnly = prefs[Keys.EVENT_ONLY] ?: true,
            isLiveEnabled = prefs[Keys.IS_LIVE_ENABLED] ?: true,
            chipFormat = chipFormat,
            useManualOverride = prefs[Keys.USE_MANUAL_OVERRIDE] ?: false,
            manualChipText = prefs[Keys.MANUAL_CHIP_TEXT].orEmpty(),
            manualTitle = prefs[Keys.MANUAL_TITLE].orEmpty(),
            manualBody = prefs[Keys.MANUAL_BODY].orEmpty(),
            hideDetailsOnLockscreen = prefs[Keys.HIDE_DETAILS_LOCKSCREEN] ?: false,
            displayWindowPolicy = displayWindow,
            reduceTransparency = prefs[Keys.REDUCE_TRANSPARENCY] ?: false,
            githubRepo = prefs[Keys.GITHUB_REPO].orEmpty().ifBlank { BriefingSettings.DEFAULT_GITHUB_REPO },
            dismissedDate = prefs[Keys.DISMISSED_DATE].orEmpty(),
            activeDate = prefs[Keys.ACTIVE_DATE].orEmpty(),
            dayClosedDate = prefs[Keys.DAY_CLOSED_DATE].orEmpty(),
            syncSourceMode = syncSourceMode,
            syncFeedUrl = prefs[Keys.SYNC_FEED_URL].orEmpty(),
            syncAuthMode = syncAuthMode,
            syncAutoRefresh = prefs[Keys.SYNC_AUTO_REFRESH] ?: true,
            syncDocumentUri = prefs[Keys.SYNC_DOCUMENT_URI].orEmpty(),
            syncDocumentName = prefs[Keys.SYNC_DOCUMENT_NAME].orEmpty(),
            lastBriefingSyncAt = prefs[Keys.LAST_BRIEFING_SYNC_AT] ?: 0L,
            lastBriefingSyncStatus = prefs[Keys.LAST_BRIEFING_SYNC_STATUS].orEmpty(),
            lastBriefingSyncAttemptAt = prefs[Keys.LAST_BRIEFING_SYNC_ATTEMPT_AT] ?: 0L,
            lastBriefingSyncErrorKind = prefs[Keys.LAST_BRIEFING_SYNC_ERROR_KIND]
                ?.takeIf { it.isNotBlank() }
                ?.let { runCatching { BriefingSyncErrorKind.valueOf(it) }.getOrNull() },
            showWeather = prefs[Keys.SHOW_WEATHER] ?: true,
            showTodayEvents = prefs[Keys.SHOW_TODAY_EVENTS] ?: true,
            showTomorrowEvents = prefs[Keys.SHOW_TOMORROW_EVENTS] ?: true,
            compactTodoLayout = prefs[Keys.COMPACT_TODO_LAYOUT] ?: false,
            categoryOrder = readOrder(prefs[Keys.CATEGORY_ORDER]),
            homeSectionOrder = parsedSectionOrder,
            weatherRegion = weatherRegion,
            morningAlarmEnabled = prefs[Keys.MORNING_ALARM_ENABLED] ?: false,
            morningAlarmHour = (prefs[Keys.MORNING_ALARM_HOUR] ?: 7).coerceIn(0, 23),
            morningAlarmMinute = (prefs[Keys.MORNING_ALARM_MINUTE] ?: 30).coerceIn(0, 59),
            morningAlarmPlaySound = prefs[Keys.MORNING_ALARM_PLAY_SOUND] ?: true,
            bottomTabs = prefs[Keys.BOTTOM_TABS] ?: true,
            weatherScene = prefs[Keys.WEATHER_SCENE] ?: true,
            showMilestones = prefs[Keys.SHOWMILESTONES] ?: true,
            widgetMilestone = prefs[Keys.WIDGETMILESTONE] ?: false,
            showReports = prefs[Keys.SHOWREPORTS] ?: true,
            showSeries = prefs[Keys.SHOWSERIES] ?: true,
            showPhotos = prefs[Keys.SHOWPHOTOS] ?: true,
            showElapsed = prefs[Keys.SHOWELAPSED] ?: false,
            allowSwipe = prefs[Keys.ALLOWSWIPE] ?: true,
            swipeTomorrow = prefs[Keys.SWIPETOMORROW] ?: false,
            swipeCommit = prefs[Keys.SWIPECOMMIT] ?: true,
            offline=prefs[Keys.OFFLINE] ?: false, interval=prefs[Keys.INTERVAL] ?: 15,
            alerts = com.jungur1.todobriefing.model.AlertPrefs.decode(prefs[Keys.ALERTS]),
            planner = com.jungur1.todobriefing.model.PlannerPrefs.decode(prefs[Keys.PLANNER]),
            controls = com.jungur1.todobriefing.model.Controls.decode(prefs[Keys.CONTROLS]),
            personal = com.jungur1.todobriefing.model.PersonalStyle.decode(prefs[Keys.PERSONAL]),
            visualTheme = com.jungur1.todobriefing.model.VisualTheme.restore(prefs[Keys.VISUAL_THEME]),
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
            todoServerEnabled = prefs[Keys.TODO_SERVER_ENABLED] ?: false,
            todoServerUrl = prefs[Keys.TODO_SERVER_URL].orEmpty(),
            lastTodoServerSyncAt = prefs[Keys.LAST_TODO_SERVER_SYNC_AT] ?: 0L,
            lastTodoServerSyncStatus = prefs[Keys.LAST_TODO_SERVER_SYNC_STATUS].orEmpty(),
            lastTodoServerSyncFailed = prefs[Keys.LAST_TODO_SERVER_SYNC_FAILED] ?: false
        )
        val snapshot = decodeSnapshot(prefs[Keys.SYNCED_SNAPSHOT_JSON].orEmpty())
        val cachedWeather = decodeWeather(prefs[Keys.CACHED_WEATHER_JSON].orEmpty())
        val completionHistory = if (!history) emptyList() else decodeCompletionHistory(prefs[Keys.COMPLETION_HISTORY_JSON].orEmpty())
        val today = BriefingEngine.formatTodayDateKey()
        val index = todoIndex(todos)
        return StoredBriefingState(allTodos = todos, trash = decodeTodos(prefs[Keys.TRASH].orEmpty()),
            todos = index.day(today, today),
            scheduled = index.scheduled(today),
            settings = settings,
            syncedSnapshot = snapshot,
            cachedWeather = cachedWeather,
            completionHistory = completionHistory
        )
    }

    private fun defaultStarterTodos(nowMillis: Long): List<BriefingTodo> {
        return listOf(
            BriefingTodo(
                id = UUID.randomUUID().toString(),
                title = "오늘 핵심 우선순위 3가지 정리하기",
                isDone = false,
                isPriority = true,
                createdAt = nowMillis
            ),
            BriefingTodo(
                id = UUID.randomUUID().toString(),
                title = "예정된 일정 자료 및 준비물 점검",
                isDone = false,
                isPriority = true,
                createdAt = nowMillis + 1
            ),
            BriefingTodo(
                id = UUID.randomUUID().toString(),
                title = "하루 마무리 및 내일 일정 확인",
                isDone = false,
                isPriority = false,
                createdAt = nowMillis + 2
            )
        )
    }

    private fun pruneTombstones(tombstones: MutableMap<String, Long>, nowMillis: Long): MutableMap<String, Long> {
        tombstones.entries.removeAll { nowMillis - it.value > TOMBSTONE_TTL_MILLIS }
        return tombstones
    }

    private fun encodeTombstones(tombstones: Map<String, Long>): String {
        return JSONObject().apply {
            tombstones.forEach { (key, at) -> put(key, at) }
        }.toString()
    }

    private fun decodeTombstones(json: String): MutableMap<String, Long> {
        if (json.isBlank()) return mutableMapOf()
        return runCatching {
            val obj = JSONObject(json)
            val map = mutableMapOf<String, Long>()
            obj.keys().forEach { key -> map[key] = obj.optLong(key, 0L) }
            map
        }.getOrDefault(mutableMapOf())
    }

    private fun encodeStringMap(map: Map<String, String>): String =
        JSONObject().apply { map.forEach { (k, v) -> put(k, v) } }.toString()

    private fun decodeStringMap(json: String): Map<String, String> {
        if (json.isBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(json)
            buildMap { obj.keys().forEach { key -> put(key, obj.optString(key)) } }
        }.getOrDefault(emptyMap())
    }

    private fun encodeStringSet(set: Set<String>): String = JSONArray(set.toList()).toString()



    private fun encodeCompletionHistory(records: List<DailyCompletionRecord>): String {
        val array = JSONArray()
        for (record in records.takeLast(93)) {
            array.put(
                JSONObject().apply {
                    put("date", record.date)
                    put("totalCount", record.totalCount)
                    put("completedCount", record.completedCount)
                }
            )
        }
        return array.toString()
    }

    private fun decodeCompletionHistory(json: String): List<DailyCompletionRecord> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val date = obj.optString("date").trim()
                    if (date.isEmpty()) continue
                    add(
                        DailyCompletionRecord(
                            date = date,
                            totalCount = obj.optInt("totalCount", 0).coerceAtLeast(0),
                            completedCount = obj.optInt("completedCount", 0).coerceAtLeast(0)
                        )
                    )
                }
            }.sortedBy { it.date }.takeLast(93)
        }.getOrDefault(emptyList())
    }

    private fun encodeEvents(events: List<CalendarEvent>): JSONArray {
        return JSONArray().apply {
            events.forEach { event ->
                put(
                    JSONObject().apply {
                        put("id", event.id)
                        put("title", event.title)
                        put("startMillis", event.startMillis)
                        put("endMillis", event.endMillis)
                        put("isAllDay", event.isAllDay)
                        if (!event.location.isNullOrBlank()) {
                            put("location", event.location)
                        }
                    }
                )
            }
        }
    }

    private fun decodeEvents(eventsArray: JSONArray?): List<CalendarEvent> {
        return buildList {
            if (eventsArray != null) {
                for (i in 0 until eventsArray.length()) {
                    val ev = eventsArray.optJSONObject(i) ?: continue
                    val title = ev.optString("title").trim()
                    if (title.isEmpty()) continue
                    add(
                        CalendarEvent(
                            id = ev.optLong("id", -1000L - i),
                            title = title,
                            startMillis = ev.optLong("startMillis", 0L),
                            endMillis = ev.optLong("endMillis", 0L),
                            isAllDay = ev.optBoolean("isAllDay", false),
                            location = ev.optString("location").trim().ifEmpty { null }
                        )
                    )
                }
            }
        }
    }

    private fun encodeWeather(weather: WeatherInfo): String {
        return JSONObject().apply {
            put("locationName", weather.locationName)
            put("conditionText", weather.conditionText)
            weather.currentTempC?.let { put("currentTempC", it) }
            weather.minTempC?.let { put("minTempC", it) }
            weather.maxTempC?.let { put("maxTempC", it) }
            put("detail", weather.detail)
            put("updatedAtMillis", weather.updatedAtMillis)
            put("sourceLabel", weather.sourceLabel)
            weather.precipitationProbability?.let { put("precipitationProbability", it) }
            weather.rainExpected?.let { put("rainExpected", it) }
        }.toString()
    }

    private fun decodeWeather(json: String): WeatherInfo? {
        if (json.isBlank()) return null
        return runCatching {
            val obj = JSONObject(json)
            val info = WeatherInfo(
                locationName = obj.optString("locationName").trim(),
                conditionText = obj.optString("conditionText").trim(),
                currentTempC = if (obj.has("currentTempC")) obj.optInt("currentTempC") else null,
                minTempC = if (obj.has("minTempC")) obj.optInt("minTempC") else null,
                maxTempC = if (obj.has("maxTempC")) obj.optInt("maxTempC") else null,
                detail = obj.optString("detail").trim(),
                updatedAtMillis = obj.optLong("updatedAtMillis", 0L),
                sourceLabel = obj.optString("sourceLabel").trim(),
                precipitationProbability = if (obj.has("precipitationProbability")) obj.optInt("precipitationProbability") else null,
                rainExpected = if (obj.has("rainExpected")) obj.optBoolean("rainExpected") else null
            )
            if (info.hasData()) info else null
        }.getOrNull()
    }

    private fun encodeSnapshot(snapshot: SyncedBriefingSnapshot): String {
        val summaryArray = JSONArray().apply {
            snapshot.summaryLines.forEach { put(it) }
        }
        return JSONObject().apply {
            put("date", snapshot.date)
            put("sourceLabel", snapshot.sourceLabel)
            put("summaryLines", summaryArray)
            put("events", encodeEvents(snapshot.events))
            put("tomorrowEvents", encodeEvents(snapshot.tomorrowEvents))
            if (snapshot.title.isNotBlank()) {
                put("title", snapshot.title)
            }
            if (snapshot.chipText.isNotBlank()) {
                put("chipText", snapshot.chipText)
            }
            snapshot.weather?.let {
                put("weather", JSONObject(encodeWeather(it)))
            }
        }.toString()
    }

    private fun decodeSnapshot(json: String): SyncedBriefingSnapshot {
        if (json.isBlank()) return SyncedBriefingSnapshot()
        return runCatching {
            val obj = JSONObject(json)
            val summaryArray = obj.optJSONArray("summaryLines")
            val summaryLines = buildList {
                if (summaryArray != null) {
                    for (i in 0 until summaryArray.length()) {
                        val line = summaryArray.optString(i).trim()
                        if (line.isNotEmpty()) add(line)
                    }
                }
            }
            val weatherObj = obj.optJSONObject("weather")
            val weather = weatherObj?.let { decodeWeather(it.toString()) }
            SyncedBriefingSnapshot(
                date = obj.optString("date").trim(),
                sourceLabel = obj.optString("sourceLabel").trim(),
                summaryLines = summaryLines,
                events = decodeEvents(obj.optJSONArray("events")),
                title = obj.optString("title").trim(),
                chipText = obj.optString("chipText").trim(),
                tomorrowEvents = decodeEvents(obj.optJSONArray("tomorrowEvents")),
                weather = weather
            )
        }.getOrDefault(SyncedBriefingSnapshot())
    }
}

internal fun encodeTodos(todos: List<BriefingTodo>): String {
    val array = JSONArray()
    for (todo in todos) {
        val obj = JSONObject().apply {
            put("id", todo.id)
            put("title", todo.title)
            put("isDone", todo.isDone)
            put("isPriority", todo.isPriority)
            if (!todo.due.isNullOrBlank()) {
                put("due", todo.due)
            }
            todo.memo?.let { put("memo",it) }
            with(todo.details) {
                put("week", JSONArray(weekdays.toList()))
                put("month", monthDay)
                put("rule", rule?.ruleJson() ?: JSONObject.NULL); put("skip",skip)
                if (completedDates.isNotEmpty()) put("completedDates", JSONArray(completedDates.toList()))
                if (skippedDates.isNotEmpty()) put("skippedDates", JSONArray(skippedDates.toList()))
                put("status",status)
                put("emoji",emoji)
                put("elapsed",elapsed)
                put("started",started)
                put("steps",JSONArray(steps.map { JSONObject().put("label",it.label).put("checked",it.checked) }))
            }
            if (todo.isDailyRoutine) {
                put("isDailyRoutine", true)
            }
            put("createdAt", todo.createdAt)
            put("list", todo.listName)
                put("listColor", todo.listColor)
            put("reminder", JSONArray(todo.reminder))
            if (!todo.date.isNullOrBlank()) {
                put("date", todo.date)
            }
        }
        array.put(obj)
    }
    return array.toString()
}



private var cachedJson: String? = null
private var cachedRows = emptyList<BriefingTodo>()

@Synchronized
internal fun decodeTodos(json: String): List<BriefingTodo> {
    if (cachedJson != json) {
        cachedRows = parseTodos(json)
        cachedJson = json
    }
    return cachedRows
}

internal fun parseTodos(json: String): List<BriefingTodo> {
    if (json.isBlank()) return emptyList()
    return runCatching {
        val array = JSONArray(json)
        buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id").ifBlank { UUID.randomUUID().toString() }
                val title = obj.optString("title").trim()
                if (title.isEmpty()) continue
                add(
                    BriefingTodo(
                        id = id,
                        title = title,
                        isDone = obj.optBoolean("isDone", false),
                        isPriority = obj.optBoolean("isPriority", false),
                        due = obj.optString("due").trim().ifEmpty { null },
                        isDailyRoutine = obj.optBoolean("isDailyRoutine", false),
                        memo = obj.optString("memo").ifBlank { null },
                        details = TaskDetails(
                            completedDates = decodeStringSet(obj.optString("completedDates")),
                            skippedDates = decodeStringSet(obj.optString("skippedDates")),
                            weekdays=obj.optJSONArray("week")?.let { a -> List(a.length()){ a.optInt(it) }.toSet() }.orEmpty(),
                            rule=obj.readRule(), monthDay=obj.optInt("month"), skip=obj.optString("skip"), status=obj.optString("status"),
                            emoji=obj.optString("emoji"), elapsed=obj.optLong("elapsed"), started=obj.optLong("started"),
                            steps=obj.optJSONArray("steps")?.let { a -> List(a.length()){ i ->
                                val step=a.getJSONObject(i)
                                Step(step.getString("label"),step.optBoolean("checked"))
                            } }.orEmpty()),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                        date = obj.optString("date").trim().ifEmpty { null },
                        reminder = obj.optJSONArray("reminder")?.let { times ->
                        List(times.length()) { times.optString(it) }
                    }.orEmpty(),
                    listColor = obj.optInt("listColor", -1).takeIf { it in 0..7 },
                    listName = obj.optString("list").trim().ifEmpty { null }
                    )
                )
            }
        }
    }.getOrDefault(emptyList())
}

internal fun decodeStringSet(json: String): MutableSet<String> {
    if (json.isBlank()) return mutableSetOf()
    return runCatching {
        val array = JSONArray(json)
        (0 until array.length()).mapNotNullTo(mutableSetOf()) { i -> array.optString(i).takeIf { it.isNotBlank() } }
    }.getOrDefault(mutableSetOf())
}
