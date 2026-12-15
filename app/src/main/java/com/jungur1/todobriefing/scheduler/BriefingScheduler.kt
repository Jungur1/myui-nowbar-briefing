package com.jungur1.todobriefing.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.jungur1.todobriefing.LiveBriefingNotifier
import com.jungur1.todobriefing.PostResult
import com.jungur1.todobriefing.data.BriefingStore
import com.jungur1.todobriefing.data.CalendarRepository
import com.jungur1.todobriefing.domain.BriefingEngine
import com.jungur1.todobriefing.model.BriefingSyncSourceMode
import com.jungur1.todobriefing.model.CalendarEvent
import com.jungur1.todobriefing.sync.BriefingSyncOutcome
import com.jungur1.todobriefing.sync.BriefingSyncSecretStore
import com.jungur1.todobriefing.sync.MyuiBriefingSyncClient
import java.util.Calendar
import java.util.concurrent.TimeUnit

object BriefingScheduler {

    private const val PERIODIC_WORK_NAME = "todo_briefing_periodic_refresh"
    private const val ALARM_REQ_NEXT_EVENT = 3101
    private const val ALARM_REQ_ROLLOVER = 3102

    fun schedulePeriodicRefresh(context: Context) {
        val request = PeriodicWorkRequestBuilder<BriefingRefreshWorker>(
            15,
            TimeUnit.MINUTES
        ).build()

        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun scheduleNextAlarms(
        context: Context,
        events: List<CalendarEvent>,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return

        // 1) 다음 예정 일정 시작 시각(비정확 윈도우 알람 - SCHEDULE_EXACT_ALARM 권한 불필요)
        val nextUpcoming = events
            .filter { !it.isAllDay && it.startMillis > nowMillis + 60_000L }
            .minByOrNull { it.startMillis }

        val eventPending = buildAlarmPendingIntent(context, ALARM_REQ_NEXT_EVENT, "next_event")
        if (nextUpcoming != null) {
            alarmManager.setWindow(
                AlarmManager.RTC_WAKEUP,
                nextUpcoming.startMillis,
                5 * 60_000L,
                eventPending
            )
        } else {
            alarmManager.cancel(eventPending)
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
    suspend fun syncExternalBriefing(
        context: Context,
        forceManual: Boolean = false
    ): BriefingSyncOutcome? {
        val appContext = context.applicationContext
        val store = BriefingStore(appContext)
        val nowMillis = System.currentTimeMillis()
        val state = store.ensureInitializedAndRollover(nowMillis)
        val settings = state.settings

        if (settings.syncSourceMode == BriefingSyncSourceMode.NONE) {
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
                        BriefingSyncOutcome.Error("브리핑 피드 HTTPS URL을 입력해 주세요.")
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
                        BriefingSyncOutcome.Error("Drive 또는 로컬 브리핑 파일을 먼저 선택해 주세요.")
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
            is BriefingSyncOutcome.Error -> store.recordBriefingSyncStatus(outcome.message)
        }
        return outcome
    }

    /**
     * 날짜 롤오버 -> (선택) 뮤이 브리핑 외부 동기화 -> 캘린더 실데이터 병합 -> 표시 시간대/해제 여부 확인 -> Live 알림 갱신 + 다음 알람 예약.
     */
    suspend fun syncAndPost(
        context: Context,
        forceIfDismissed: Boolean = false,
        includeExternalSync: Boolean = true
    ): PostResult? {
        val appContext = context.applicationContext
        val store = BriefingStore(appContext)
        val nowMillis = System.currentTimeMillis()
        store.ensureInitializedAndRollover(nowMillis)

        if (includeExternalSync) {
            runCatching { syncExternalBriefing(appContext, forceManual = false) }
        }

        val state = store.getState()
        val calendarEvents = CalendarRepository.loadTodayEvents(appContext, nowMillis)
        val events = BriefingEngine.mergeEvents(calendarEvents, state.syncedSnapshot.events)

        schedulePeriodicRefresh(appContext)
        scheduleNextAlarms(appContext, events, nowMillis)

        val settings = state.settings
        if (!settings.isLiveEnabled) {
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
        return LiveBriefingNotifier.postOrUpdate(appContext, payload)
    }
}
