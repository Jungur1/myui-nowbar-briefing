package com.jungur1.todobriefing.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.Manifest
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.jungur1.todobriefing.LiveBriefingNotifier
import com.jungur1.todobriefing.MainActivity
import com.jungur1.todobriefing.PostResult
import com.jungur1.todobriefing.data.BriefingStore
import com.jungur1.todobriefing.data.CalendarRepository
import com.jungur1.todobriefing.data.WeatherRepository
import com.jungur1.todobriefing.domain.BriefingEngine
import com.jungur1.todobriefing.model.BriefingSettings
import com.jungur1.todobriefing.model.BriefingSyncErrorKind
import com.jungur1.todobriefing.model.BriefingSyncSourceMode
import com.jungur1.todobriefing.model.CalendarEvent
import com.jungur1.todobriefing.model.WeatherInfo
import com.jungur1.todobriefing.sync.BriefingSyncOutcome
import com.jungur1.todobriefing.sync.BriefingSyncSecretStore
import com.jungur1.todobriefing.sync.MyuiBriefingSyncClient
import com.jungur1.todobriefing.sync.TodoServerClient
import com.jungur1.todobriefing.sync.TodoServerOutcome
import com.jungur1.todobriefing.domain.TodoServerMerge
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.withLock
import com.jungur1.todobriefing.widget.TodoBriefingWidgetUpdater
import java.util.Calendar
import java.util.concurrent.TimeUnit

object BriefingScheduler {

    private const val PERIODIC_WORK_NAME = "todo_briefing_periodic_refresh"
    private const val ALARM_REQ_NEXT_EVENT = 3101
    private const val ALARM_REQ_ROLLOVER = 3102
    private const val ALARM_REQ_MORNING_BRIEFING = 3103
    private const val WEATHER_CACHE_TTL_MS = 45 * 60_000L

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return false
        return alarmManager.canScheduleExactAlarms()
    }

    // Never keep a broadcast pending across HTTP calls or the server sync mutex.
    fun enqueueRefresh(context: Context, mutation: Boolean = false) {
        val request = androidx.work.OneTimeWorkRequestBuilder<BriefingRefreshWorker>()
            .setInputData(androidx.work.workDataOf("todoOnly" to mutation))
            .build()
        val policy = if (mutation) androidx.work.ExistingWorkPolicy.APPEND_OR_REPLACE
            else androidx.work.ExistingWorkPolicy.KEEP
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            if (mutation) "briefing_action_refresh" else "briefing_alarm_refresh", policy, request)
    }

    fun schedulePeriodicRefresh(context: Context, minutes:Int=15) {
        val request = PeriodicWorkRequestBuilder<BriefingRefreshWorker>(
            minutes.coerceIn(15,180).toLong(),
            TimeUnit.MINUTES
        ).build()

        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun scheduleNextAlarms(
        context: Context,
        events: List<CalendarEvent>,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return

        val next = (BriefingEngine.liveWindows(events).flatMap { listOf(it.first, it.last + 1) } +
            events.filterNot { it.isAllDay }.map { it.startMillis })
            .filter { it > nowMillis }.minOrNull()
        val pending = buildAlarmPendingIntent(context, ALARM_REQ_NEXT_EVENT, "next_event")
        if (next == null) {
            alarmManager.cancel(pending)
        } else {
            val exact = canScheduleExactAlarms(context) && runCatching {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending)
            }.isSuccess
            if (!exact) alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending)
        }

        // 2) 다음 날 00:05 날짜 전환(Day Rollover) 알람
        val nextMidnight = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 5)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val rolloverPending = buildAlarmPendingIntent(context, ALARM_REQ_ROLLOVER, "rollover")
        alarmManager.setWindow(
            AlarmManager.RTC_WAKEUP,
            nextMidnight,
            10 * 60_000L,
            rolloverPending
        )
    }

    fun scheduleMorningAlarm(
        context: Context,
        settings: BriefingSettings,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val morningPending = buildAlarmPendingIntent(
            context,
            ALARM_REQ_MORNING_BRIEFING,
            BriefingAlarmReceiver.REASON_MORNING_BRIEFING
        )
        if (!settings.morningAlarmEnabled) {
            alarmManager.cancel(morningPending)
            return
        }

        val triggerMillis = settings.alerts.next(
            java.time.Instant.ofEpochMilli(nowMillis).atZone(java.time.ZoneId.systemDefault()),
            settings.morningAlarmHour*60+settings.morningAlarmMinute
        ) ?: run { alarmManager.cancel(morningPending); return }

        val scheduledExact = if (canScheduleExactAlarms(context)) {
            runCatching {
                val showIntent = PendingIntent.getActivity(
                    context,
                    ALARM_REQ_MORNING_BRIEFING,
                    Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                alarmManager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(triggerMillis, showIntent),
                    morningPending
                )
            }.isSuccess
        } else {
            false
        }

        if (!scheduledExact) {
            alarmManager.setWindow(
                AlarmManager.RTC_WAKEUP,
                triggerMillis,
                5 * 60_000L,
                morningPending
            )
        }
    }

    suspend fun refreshWeatherIfNeeded(
        context: Context,
        force: Boolean = false,
        nowMillis: Long = System.currentTimeMillis()
    ): WeatherInfo? {
        val appContext = context.applicationContext
        val store = BriefingStore(appContext)
        val state = store.getState()
        val settings = state.settings
        // 날씨 카드를 숨겨도 비 예보(우산 안내)는 브리핑에 넣어야 하므로 날씨는 항상 갱신한다.

        val syncedWeather = state.syncedSnapshot.weather
        if (syncedWeather != null && syncedWeather.hasData()) {
            return syncedWeather
        }

        val deviceLocation = currentDeviceLocation(appContext)
        val expectedLabel = if (deviceLocation != null) "현재 위치" else settings.weatherRegion.label
        val cached = state.cachedWeather
        val cacheFresh = cached != null &&
            cached.hasData() &&
            cached.locationName == expectedLabel &&
            (nowMillis - cached.updatedAtMillis) in 0..WEATHER_CACHE_TTL_MS

        if (!force && cacheFresh) {
            return cached
        }

        val fetched = if (deviceLocation != null) {
            WeatherRepository.fetchTodayWeather(
                deviceLocation.first, deviceLocation.second, "현재 위치", nowMillis
            ).getOrNull()
        } else {
            WeatherRepository.fetchTodayWeather(settings.weatherRegion, nowMillis).getOrNull()
        }
        if (fetched != null) {
            store.saveCachedWeather(fetched)
            return fetched
        }
        return cached
    }

    /** 위치 권한이 있으면 마지막으로 알려진 기기 위치를 돌려준다. 없으면 null(수동 지역 폴백). */
    private fun currentDeviceLocation(context: Context): Pair<Double, Double>? {
        if (context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED
        ) return null
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        val providers = listOf(
            LocationManager.NETWORK_PROVIDER,
            LocationManager.GPS_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )
        for (provider in providers) {
            val loc = runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
            if (loc != null) return loc.latitude to loc.longitude
        }
        return null
    }

    suspend fun triggerMorningBriefingAlarm(context: Context): Boolean {
        val appContext = context.applicationContext
        val nowMillis = System.currentTimeMillis()
        val store = BriefingStore(appContext)
        val state = store.ensureInitializedAndRollover(nowMillis)
        val settings = state.settings
        val calendarEvents = CalendarRepository.loadTodayEvents(appContext, nowMillis)
        val events = BriefingEngine.mergeEvents(calendarEvents, state.syncedSnapshot.events)
        val weather = state.syncedSnapshot.weather ?: state.cachedWeather

        // 내일 같은 시각의 아침 알람을 다시 예약한다.
        scheduleMorningAlarm(appContext, settings, nowMillis + 60_000L)

        return notificationMutex.withLock {
            LiveBriefingNotifier.postMorningBriefingAlarm(
            context = appContext,
            todos = store.notificationState().todos,
            events = events,
            weather = weather,
            settings = settings,
            nowMillis = nowMillis
            )
        }
    }

    private fun buildAlarmPendingIntent(
        context: Context,
        requestCode: Int,
        reason: String
    ): PendingIntent {
        val intent = Intent(context, BriefingAlarmReceiver::class.java).apply {
            action = BriefingAlarmReceiver.ACTION_SCHEDULED_REFRESH
            putExtra(BriefingAlarmReceiver.EXTRA_REASON, reason)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /**
     * 설정된 뮤이 브리핑 연동 소스(HTTPS API 또는 Drive/로컬 SAF 파일)에서 최신 브리핑을 받아와 병합한다.
     */
    private val feedMutex = Mutex()

    suspend fun connectDocument(context: Context, uri: Uri, displayName: String): BriefingSyncOutcome = feedMutex.withLock {
        val store = BriefingStore(context.applicationContext)
        if (store.getState().settings.offline) {
            return@withLock BriefingSyncOutcome.Error("오프라인 모드를 끈 뒤 파일을 선택하세요.", BriefingSyncErrorKind.CONFIG)
        }
        val outcome = MyuiBriefingSyncClient.importFromDocumentUri(context, uri, newlySelected = true)
        if (outcome is BriefingSyncOutcome.Success) {
            store.applySyncedBriefing(outcome.briefing, selectedDocument = uri.toString(), displayName = displayName)
        }
        outcome
    }

    suspend fun syncExternalBriefing(context: Context, forceManual: Boolean = false): BriefingSyncOutcome? =
        feedMutex.withLock { readCurrentFeed(context, forceManual) }

    private suspend fun readCurrentFeed(
        context: Context,
        forceManual: Boolean = false
    ): BriefingSyncOutcome? {
        val appContext = context.applicationContext
        val store = BriefingStore(appContext)
        val nowMillis = System.currentTimeMillis()
        val state = store.ensureInitializedAndRollover(nowMillis)
        val settings = state.settings

        if (settings.offline || settings.syncSourceMode == BriefingSyncSourceMode.NONE) {
            return null
        }
        if (!forceManual && !settings.syncAutoRefresh) {
            return null
        }

        val outcome = when (settings.syncSourceMode) {
            BriefingSyncSourceMode.NONE -> return null
            BriefingSyncSourceMode.HTTPS_API -> {
                if (settings.syncFeedUrl.isBlank()) {
                    if (forceManual) {
                        BriefingSyncOutcome.Error("브리핑 피드 HTTPS URL을 입력해 주세요.", BriefingSyncErrorKind.CONFIG)
                    } else {
                        return null
                    }
                } else {
                    val secretStore = BriefingSyncSecretStore(appContext)
                    MyuiBriefingSyncClient.fetchFromHttpsApi(
                        url = settings.syncFeedUrl,
                        authMode = settings.syncAuthMode,
                        bearerToken = secretStore.getBearerToken(),
                        cfClientId = secretStore.getCfAccessClientId(),
                        cfClientSecret = secretStore.getCfAccessClientSecret(),
                        nowMillis = nowMillis
                    )
                }
            }
            BriefingSyncSourceMode.DOCUMENT_FILE -> {
                if (settings.syncDocumentUri.isBlank()) {
                    if (forceManual) {
                        BriefingSyncOutcome.Error("Drive 또는 로컬 브리핑 파일을 먼저 선택해 주세요.", BriefingSyncErrorKind.CONFIG)
                    } else {
                        return null
                    }
                } else {
                    MyuiBriefingSyncClient.importFromDocumentUri(
                        context = appContext,
                        uri = Uri.parse(settings.syncDocumentUri),
                        nowMillis = nowMillis
                    )
                }
            }
        }

        when (outcome) {
            is BriefingSyncOutcome.Success -> store.applySyncedBriefing(outcome.briefing, nowMillis)
            is BriefingSyncOutcome.Error -> store.recordBriefingSyncFailure(outcome.message, outcome.kind, nowMillis)
        }
        return outcome
    }

    /**
     * 전용 투두 서버와 할 일을 맞춘다(바뀐 항목 올리기 → 오늘 목록 받기).
     * 연동이 꺼져 있으면 null. 실패해도 앱 할 일은 그대로 두고 상태 문구만 남긴다.
     */
    suspend fun syncTodoServer(context: Context, manual: Boolean = false, selected: String? = null, month: String? = null): TodoServerOutcome? {
        val appContext = context.applicationContext
        val store = BriefingStore(appContext)
        return todoServerMutex.withLock {
            val settings = store.getState().settings
            if (settings.offline || !settings.todoServerEnabled) return null
            val token = BriefingSyncSecretStore(appContext).getTodoServerToken()
            if (settings.todoServerUrl.isBlank() || token.isBlank()) {
                val error = TodoServerOutcome.Error("투두 서버 주소와 토큰을 입력해 주세요.", retryable = false)
                if (manual) store.recordTodoServerStatus(error.message, failed = true)
                return error
            }
            val outcome = syncBatches(store::readTodoServerLocalState, selected != null,
                send = { start, today, push ->
                    val scope = settings.todoServerUrl + "|" + today
                    TodoServerClient.sync(settings.todoServerUrl, token, today, push,
                        start.cursor.takeIf { start.scope?.substringBeforeLast("|") == settings.todoServerUrl && selected == null },
                        start.scope != scope, selected, month)
                },
                save = { start, scopeDay, push, outcome, protectedIds, pushed, received, failures, last ->
                    val today = scopeDay
                    val scope = settings.todoServerUrl + "|" + today
                    val journalNote = if (!last || selected != null) "" else runCatching {
                        com.jungur1.todobriefing.sync.syncJournal(appContext, settings.todoServerUrl, token)
                    }.getOrElse { " · 일기 동기화 대기" }
                    val failedNote = journalNote + if (failures.isEmpty()) "" else " · 못 올린 항목 ${failures.size}건"
                    store.applyTodoServerResult(
                        start = start,
                        serverTodos = if (outcome.calendar) outcome.todos else {
                            val ids = outcome.todos.mapTo(hashSetOf()) { it.id }
                            outcome.todos + start.todos.filter { it.id !in ids && it.date != null &&
                                (it.date > today || (it.isDone && it.date < today)) }
                        },
                        failedIds = protectedIds, meta = outcome.meta, scope = scope,
                        sent = push,
                        completedSync = selected == null && last && failures.isEmpty(),
                        failedSync = last && failures.isNotEmpty(),
                        statusMessage = if (!last) "투두 서버 동기화 중 · ${pushed}건 처리"
                            else if (selected != null) "달력 조회 완료 · 수신 ${received}건"
                            else "투두 서버 동기화 완료 (처리 ${pushed}건 · 수신 ${received}건$failedNote)"
                    )
                })
            if (outcome is TodoServerOutcome.Error) store.recordTodoServerStatus(outcome.message, failed = true)

            outcome
        }
    }

    private val todoServerMutex = Mutex()

    /**
     * WorkManager 주기 갱신용. 외부 동기화 결과를 돌려줘서 Worker가 일시 오류일 때만 재시도할 수 있게 한다.
     * 외부 동기화 중 예기치 못한 예외는 일시 오류로 기록한다(실패를 성공처럼 숨기지 않음).
     */
    suspend fun refreshInBackground(context: Context): BriefingSyncOutcome? {
        val appContext = context.applicationContext
        val outcome = runCatching { syncExternalBriefing(appContext, forceManual = false) }
            .getOrElse { ex ->
                val error = BriefingSyncOutcome.Error(
                    "브리핑 동기화 실패: ${ex.javaClass.simpleName}",
                    BriefingSyncErrorKind.TRANSIENT
                )
                runCatching {
                    BriefingStore(appContext).recordBriefingSyncFailure(error.message, error.kind)
                }
                error
            }
        syncAndPost(appContext, forceIfDismissed = false, includeExternalSync = false)
        return outcome
    }

    /**
     * 날짜 롤오버 -> (선택) 뮤이 브리핑 외부 동기화 -> 캘린더 실데이터 병합 -> 표시 시간대/해제 여부 확인 -> Live 알림 갱신 + 다음 알람 예약.
     */
    suspend fun syncAndPost(
        context: Context,
        forceIfDismissed: Boolean = false,
        includeExternalSync: Boolean = true,
        includeTodoSync: Boolean = true
    ): PostResult? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val appContext = context.applicationContext
        val store = BriefingStore(appContext)
        val nowMillis = System.currentTimeMillis()
        store.ensureInitializedAndRollover(nowMillis)

        if (includeExternalSync) {
            runCatching { syncExternalBriefing(appContext, forceManual = false) }
        }

        if (includeTodoSync) runCatching { syncTodoServer(appContext) }
        kotlinx.coroutines.currentCoroutineContext().ensureActive()

        val state = store.getState()
        val settings = state.settings
        val calendarEvents = CalendarRepository.loadTodayEvents(appContext, nowMillis)
        val events = BriefingEngine.mergeEvents(calendarEvents, state.syncedSnapshot.events)

        if (state.syncedSnapshot.weather == null) {
            runCatching { refreshWeatherIfNeeded(appContext, force = false, nowMillis = nowMillis) }
        }

        schedulePeriodicRefresh(appContext,settings.interval)
        runCatching { LiveBriefingNotifier.eveningIfDue(appContext,settings,state.todos,nowMillis) }
        val displayTime = System.currentTimeMillis()
        scheduleNextAlarms(appContext, events, displayTime)
        scheduleMorningAlarm(appContext, settings, nowMillis)
        TodoBriefingWidgetUpdater.updateAll(appContext)

        refreshNotifications(appContext, forceIfDismissed, restore = true)
    }

    internal val notificationMutex = Mutex()

    internal suspend fun refreshNotifications(appContext: Context, forceIfDismissed: Boolean = false, restore: Boolean = false): PostResult? =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            notificationMutex.withLock { renderNotifications(appContext, forceIfDismissed, restore) }
        }

    private suspend fun renderNotifications(appContext: Context, forceIfDismissed: Boolean, restore: Boolean): PostResult? {
        val store = BriefingStore(appContext)
        val state = store.notificationState()
        val settings = state.settings
        val nowMillis = System.currentTimeMillis()
        runCatching { TodoReminderReceiver.schedule(appContext, state.allTodos, restore) }
        val manager = appContext.getSystemService(android.app.NotificationManager::class.java)
        if (state.todos.none { !it.isDone }) {
            manager.cancel(LiveBriefingNotifier.MORNING_ALARM_NOTIFICATION_ID)
            LiveBriefingNotifier.dismiss(appContext)
            return null
        }
        val events = BriefingEngine.mergeEvents(CalendarRepository.loadTodayEvents(appContext, nowMillis), state.syncedSnapshot.events)
        if (manager.activeNotifications.any { it.id == LiveBriefingNotifier.MORNING_ALARM_NOTIFICATION_ID }) {
            LiveBriefingNotifier.postMorningBriefingAlarm(appContext, state.todos, events,
                state.syncedSnapshot.weather ?: state.cachedWeather, settings, nowMillis, updating = true)
        }
        val active = BriefingEngine.liveWindows(events).firstOrNull { nowMillis in it }
        if (!settings.isLiveEnabled || (settings.eventOnly && active == null)) {
            LiveBriefingNotifier.dismiss(appContext)
            return null
        }

        val todayKey = BriefingEngine.formatTodayDateKey(nowMillis)
        if (!forceIfDismissed && settings.dismissedDate == todayKey) {
            return null
        }
        if (forceIfDismissed && settings.dismissedDate.isNotEmpty()) {
            store.updateSettings { it.copy(dismissedDate = "") }
        }

        val hour = Calendar.getInstance().apply { timeInMillis = nowMillis }.get(Calendar.HOUR_OF_DAY)
        if (!BriefingEngine.isWithinDisplayWindow(hour, settings.displayWindowPolicy)) {
            LiveBriefingNotifier.dismiss(appContext)
            return null
        }

        val payload = BriefingEngine.buildNotificationPayload(
            todos = state.todos,
            events = events,
            settings = settings,
            nowMillis = nowMillis,
            hourOfDay = hour,
            syncedSummaryLines = state.syncedSnapshot.summaryLines,
            syncedTitle = state.syncedSnapshot.title,
            syncedChipText = state.syncedSnapshot.chipText
        )
        val expiresAt = if (settings.eventOnly) active?.last?.plus(1L) else null
        return LiveBriefingNotifier.postOrUpdate(appContext, payload, expiresAt)
    }
}
