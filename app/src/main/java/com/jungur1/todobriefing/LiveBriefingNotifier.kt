package com.jungur1.todobriefing

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.PowerManager
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.jungur1.todobriefing.data.CalendarRepository
import com.jungur1.todobriefing.domain.BriefingEngine
import com.jungur1.todobriefing.model.BriefingPayload
import com.jungur1.todobriefing.model.BriefingSettings
import com.jungur1.todobriefing.model.BriefingTodo
import com.jungur1.todobriefing.model.CalendarEvent
import com.jungur1.todobriefing.model.TimeOfDaySlot
import com.jungur1.todobriefing.model.WeatherInfo
import com.jungur1.todobriefing.scheduler.BriefingActionReceiver

data class PostResult(
    val notification: Notification,
    val hasPromotableCharacteristics: Boolean?,
    val canPostPromoted: Boolean?,
    val isActuallyPromoted: Boolean?
)

data class LiveDiagnostics(
    val apiLevel: Int,
    val releaseName: String,
    val targetSdk: Int,
    val apiSupported: Boolean,
    val hasPostNotificationPermission: Boolean,
    val areNotificationsEnabled: Boolean,
    val channelImportance: Int,
    val channelImportanceLabel: String,
    val channelOkForPromotion: Boolean,
    val canPostPromoted: Boolean?,
    val previewHasPromotableCharacteristics: Boolean?,
    val isActiveNotificationPosted: Boolean,
    val isActuallyPromotedFlag: Boolean?,
    val isIgnoringBatteryOptimizations: Boolean,
    val hasCalendarPermission: Boolean
)

object LiveBriefingNotifier {
    const val CHANNEL_ID = "todo_briefing_live"
    const val CHANNEL_ID_MORNING_ALARM = "todo_briefing_morning_alarm"
    const val CHANNEL_ID_MORNING_SILENT = "todo_briefing_morning_silent"
    const val NOTIFICATION_ID = 1001
    const val MORNING_ALARM_NOTIFICATION_ID = 1002
    const val UNDO_NOTIFICATION_ID = 1003
    const val CHANNEL_ID_UNDO = "todo_briefing_undo"
    const val UNDO_TIMEOUT_MILLIS = 5_000L

    private fun segmentColorsFor(slot: TimeOfDaySlot): Triple<Int, Int, Int> {
        return when (slot) {
            TimeOfDaySlot.DAWN -> Triple(
                0xFF818CF8.toInt(),
                0xFF6366F1.toInt(),
                0xFF4338CA.toInt()
            )
            TimeOfDaySlot.MORNING -> Triple(
                0xFF3B82F6.toInt(),
                0xFF60A5FA.toInt(),
                0xFF93C5FD.toInt()
            )
            TimeOfDaySlot.LUNCH -> Triple(
                0xFF34D399.toInt(),
                0xFF2DD4BF.toInt(),
                0xFF14B8A6.toInt()
            )
            TimeOfDaySlot.AFTERNOON -> Triple(
                0xFF7DD3FC.toInt(),
                0xFF38BDF8.toInt(),
                0xFF0EA5E9.toInt()
            )
            TimeOfDaySlot.EVENING -> Triple(
                0xFFC4B5FD.toInt(),
                0xFFA78BFA.toInt(),
                0xFF8B5CF6.toInt()
            )
            TimeOfDaySlot.NIGHT -> Triple(
                0xFF93C5FD.toInt(),
                0xFF60A5FA.toInt(),
                0xFF64748B.toInt()
            )
        }
    }

    private val pointPalette = listOf(
        0xFF38BDF8.toInt(),
        0xFF10B981.toInt(),
        0xFFF59E0B.toInt(),
        0xFFEC4899.toInt(),
        0xFF8B5CF6.toInt()
    )

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.channel_description)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        }

        if (manager.getNotificationChannel(CHANNEL_ID_MORNING_ALARM) == null) {
            val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val morningChannel = NotificationChannel(
                CHANNEL_ID_MORNING_ALARM,
                context.getString(R.string.morning_alarm_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.morning_alarm_channel_description)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 350, 200, 350)
                setSound(alarmUri, attrs)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(morningChannel)
        }

        if (manager.getNotificationChannel(CHANNEL_ID_UNDO) == null) {
            val undoChannel = NotificationChannel(
                CHANNEL_ID_UNDO,
                "완료 되돌리기",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "알림에서 할 일을 완료한 직후 5초 동안 되돌리기 버튼을 보여줍니다."
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(undoChannel)
        }

        if (manager.getNotificationChannel(CHANNEL_ID_MORNING_SILENT) == null) {
            val silentChannel = NotificationChannel(
                CHANNEL_ID_MORNING_SILENT,
                context.getString(R.string.morning_alarm_silent_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.morning_alarm_channel_description)
                enableVibration(false)
                setSound(null, null)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(silentChannel)
        }
    }

    fun buildNotification(context: Context, payload: BriefingPayload, expiresAt: Long? = null): Notification {
        ensureChannel(context)

        val safeTitle = payload.title.trim().ifEmpty { context.getString(R.string.default_title) }
        val safeBody = payload.body.trim().ifEmpty { context.getString(R.string.default_body) }
        val safeChip = payload.chipText.trim().ifEmpty { context.getString(R.string.default_chip_text) }
        val safeProgress = payload.progress.coerceIn(0, 100)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val deleteIntent = PendingIntent.getBroadcast(
            context,
            2001,
            Intent(context, BriefingActionReceiver::class.java).apply {
                action = BriefingActionReceiver.ACTION_NOTIFICATION_DISMISSED
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_briefing_status)
            .setContentTitle(safeTitle)
            .setContentText(safeBody)
            .setSubText("$safeProgress%")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setContentIntent(contentIntent)
            .setDeleteIntent(deleteIntent)

        if (payload.hideDetailsOnLockscreen) {
            val publicVersion = Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_briefing_status)
                .setContentTitle(payload.publicSummaryTitle)
                .setContentText(payload.publicSummaryBody)
                .setSubText("$safeProgress%")
                .setCategory(Notification.CATEGORY_PROGRESS)
                .build()
            builder
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setPublicVersion(publicVersion)
        } else {
            builder.setVisibility(Notification.VISIBILITY_PUBLIC)
        }

        // 미완료 할 일이 있으면 알림에서 바로 완료 체크할 수 있는 인라인 액션 제공
        // 버튼 문구에 끌 할 일 제목을 넣고("○○ 완료"), 그 항목 id를 실어 보낸다.
        if (!payload.nextTodoTitle.isNullOrBlank()) {
            val completeNextIntent = PendingIntent.getBroadcast(
                context,
                2002,
                Intent(context, BriefingActionReceiver::class.java).apply {
                    action = BriefingActionReceiver.ACTION_COMPLETE_TODO
                    payload.nextTodoId?.let { putExtra(BriefingActionReceiver.EXTRA_TODO_ID, it) }
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val action = Notification.Action.Builder(
                null,
                BriefingEngine.buildCompleteActionLabel(payload.nextTodoTitle),
                completeNextIntent
            ).build()
            builder.addAction(action)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            applyAndroid16LiveUpdateStyle(builder, safeChip, safeProgress, payload)
        } else {
            builder.setProgress(100, safeProgress, false)
        }

        expiresAt?.let { builder.setTimeoutAfter((it - System.currentTimeMillis()).coerceAtLeast(1L)) }
        return builder.build()
    }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun applyAndroid16LiveUpdateStyle(
        builder: Notification.Builder,
        chipText: String,
        progress: Int,
        payload: BriefingPayload
    ) {
        val (c1, c2, c3) = segmentColorsFor(payload.timeOfDaySlot)
        val progressStyle = Notification.ProgressStyle()
            .setStyledByProgress(true)
            .setProgress(progress)
            .setProgressSegments(
                listOf(
                    Notification.ProgressStyle.Segment(34).setColor(c1),
                    Notification.ProgressStyle.Segment(33).setColor(c2),
                    Notification.ProgressStyle.Segment(33).setColor(c3)
                )
            )

        if (payload.milestonePoints.isNotEmpty()) {
            val points = payload.milestonePoints.mapIndexed { index, pos ->
                Notification.ProgressStyle.Point(pos.coerceIn(1, 100))
                    .setColor(pointPalette[index % pointPalette.size])
            }
            progressStyle.setProgressPoints(points)
        }

        builder
            .setStyle(progressStyle)
            .setShortCriticalText(chipText)
            .setRequestPromotedOngoing(true)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun postOrUpdate(context: Context, payload: BriefingPayload, expiresAt: Long? = null): PostResult? {
        if (!hasNotificationPermission(context)) return null
        val manager = context.getSystemService(NotificationManager::class.java)
        val notification = buildNotification(context, payload, expiresAt)
        manager.notify(NOTIFICATION_ID, notification)

        val hasCharacteristics = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            notification.hasPromotableCharacteristics()
        } else {
            null
        }
        val canPromote = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            manager.canPostPromotedNotifications()
        } else {
            null
        }
        val actuallyPromoted = checkActivePromotedFlag(manager)

        return PostResult(
            notification = notification,
            hasPromotableCharacteristics = hasCharacteristics,
            canPostPromoted = canPromote,
            isActuallyPromoted = actuallyPromoted
        )
    }

    /** 알림에서 완료한 직후 5초 동안 보이는 되돌리기 알림. */
    fun postUndoComplete(context: Context, todo: BriefingTodo) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        val undoIntent = PendingIntent.getBroadcast(
            context,
            2003,
            Intent(context, BriefingActionReceiver::class.java).apply {
                action = BriefingActionReceiver.ACTION_UNDO_COMPLETE
                putExtra(BriefingActionReceiver.EXTRA_TODO_ID, todo.id)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(context, CHANNEL_ID_UNDO)
            .setSmallIcon(R.drawable.ic_briefing_status)
            .setContentTitle("${todo.title} 완료")
            .setContentText("잘못 눌렀다면 5초 안에 되돌리세요.")
            .setCategory(Notification.CATEGORY_STATUS)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setTimeoutAfter(UNDO_TIMEOUT_MILLIS)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(Notification.Action.Builder(null, "되돌리기", undoIntent).build())
            .build()
        manager.notify(UNDO_NOTIFICATION_ID, notification)
    }

    fun cancelUndoComplete(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(UNDO_NOTIFICATION_ID)
    }

    fun dismiss(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.cancel(NOTIFICATION_ID)
    }

    fun postMorningBriefingAlarm(
        context: Context,
        todos: List<BriefingTodo>,
        events: List<CalendarEvent>,
        weather: WeatherInfo?,
        settings: BriefingSettings,
        nowMillis: Long = System.currentTimeMillis(),
        updating: Boolean = false
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannel(context)

        val channelId = if (settings.morningAlarmPlaySound && !settings.alerts.quiet(java.time.Instant.ofEpochMilli(nowMillis).atZone(java.time.ZoneId.systemDefault()).hour)) {
            CHANNEL_ID_MORNING_ALARM
        } else {
            CHANNEL_ID_MORNING_SILENT
        }

        if (todos.none { !it.isDone }) {
            context.getSystemService(NotificationManager::class.java).cancel(MORNING_ALARM_NOTIFICATION_ID)
            return false
        }
        val morningCopy = BriefingEngine.buildTimeBasedBriefingMessage(
            slot = TimeOfDaySlot.MORNING,
            todos = todos,
            events = events,
            weather = weather
        )
        val incomplete = todos
            .filter { !it.isDone }
            .sortedWith(compareByDescending<BriefingTodo> { it.isPriority }.thenBy { it.createdAt })

        val title = if (incomplete.isEmpty() && todos.isNotEmpty()) {
            "아침 투두브리핑 · 오늘 할 일 완료"
        } else {
            "아침 투두브리핑 · 할 일 ${incomplete.size}개"
        }

        val bigText = buildString {
            append(morningCopy.headline)
            append("\n")
            // 우산 안내는 subtext 첫 줄(헤드라인 아래 한 줄)에 이미 들어 있어 따로 붙이지 않는다.
            append(morningCopy.subtext)
            if (settings.showWeather && weather != null && weather.hasData()) {
                append("\n\n날씨: ")
                append(weather.formatCompactSummary())
            }
            if (incomplete.isNotEmpty()) {
                append("\n\n오늘 할 일")
                incomplete.take(3).forEach { todo ->
                    val prefix = if (todo.isPriority) "★ " else "• "
                    val dueSuffix = todo.due?.takeIf { it.isNotBlank() }?.let { " (마감 $it)" }.orEmpty()
                    append("\n")
                    append(prefix)
                    append(todo.title)
                    append(dueSuffix)
                }
                if (incomplete.size > 3) {
                    append("\n외 ${incomplete.size - 3}건")
                }
            }
            if (settings.showTodayEvents && events.isNotEmpty()) {
                val firstEvent = BriefingEngine.findNextUpcomingEvent(events, nowMillis) ?: events.first()
                val timeTag = if (firstEvent.isAllDay) "종일" else BriefingEngine.formatTimeHm(firstEvent.startMillis)
                append("\n\n오늘 일정: $timeTag ${firstEvent.title}")
                if (events.size > 1) {
                    append(" 외 ${events.size - 1}건")
                }
            }
        }

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            1002,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = Notification.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_briefing_status)
            .setContentTitle(title)
            .setOnlyAlertOnce(updating)
            .setContentText(morningCopy.headline)
            .setStyle(Notification.BigTextStyle().bigText(bigText))
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(if(settings.hideDetailsOnLockscreen) Notification.VISIBILITY_PRIVATE else Notification.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        val manager = context.getSystemService(NotificationManager::class.java)
        manager.notify(MORNING_ALARM_NOTIFICATION_ID, notification)
        return true
    }

    @Synchronized
    fun eveningIfDue(context:Context,settings:BriefingSettings,todos:List<BriefingTodo>,now:Long) {
        val a=settings.alerts
        val at=java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault())
        val prefs=context.getSharedPreferences("evening",0)
        val date=at.toLocalDate().toString()
        val count=todos.count { !it.isDone }
        val manager=context.getSystemService(NotificationManager::class.java)
        if(a.evening<0 || count==0 || at.hour !in a.evening..22 || a.quiet(at.hour)) {
            manager.cancel(8731)
            return
        }
        if(prefs.getString("sent","")==date || !hasNotificationPermission(context)) return
        ensureChannel(context)
        val intent=PendingIntent.getActivity(context,8731,Intent(context,MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        manager.notify(8731,Notification.Builder(context,CHANNEL_ID_MORNING_SILENT)
            .setSmallIcon(R.drawable.ic_briefing_status).setContentTitle("저녁 투두브리핑")
            .setContentText("오늘 남은 할 일 ${count}개").setContentIntent(intent).setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setTimeoutAfter(7200000L).build())
        prefs.edit().putString("sent",date).apply()
    }

    fun readDiagnostics(context: Context, payload: BriefingPayload): LiveDiagnostics {
        ensureChannel(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        val powerManager = context.getSystemService(PowerManager::class.java)

        val apiSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA
        val channel = manager.getNotificationChannel(CHANNEL_ID)
        val importance = channel?.importance ?: NotificationManager.IMPORTANCE_NONE
        val importanceLabel = when (importance) {
            NotificationManager.IMPORTANCE_NONE -> "차단됨 (NONE)"
            NotificationManager.IMPORTANCE_MIN -> "최소 (MIN · 승격 불가)"
            NotificationManager.IMPORTANCE_LOW -> "낮음 (LOW)"
            NotificationManager.IMPORTANCE_DEFAULT -> "기본 (DEFAULT · 권장)"
            NotificationManager.IMPORTANCE_HIGH -> "높음 (HIGH)"
            else -> "기타 ($importance)"
        }
        val channelOk = importance >= NotificationManager.IMPORTANCE_LOW

        val canPromote = if (apiSupported) manager.canPostPromotedNotifications() else null
        val previewCharacteristics = if (apiSupported) {
            buildNotification(context, payload).hasPromotableCharacteristics()
        } else {
            null
        }

        val activeNotification = runCatching {
            manager.activeNotifications.firstOrNull { it.id == NOTIFICATION_ID }
        }.getOrNull()

        val actuallyPromoted = if (apiSupported && activeNotification != null) {
            (activeNotification.notification.flags and Notification.FLAG_PROMOTED_ONGOING) != 0
        } else {
            null
        }

        return LiveDiagnostics(
            apiLevel = Build.VERSION.SDK_INT,
            releaseName = Build.VERSION.RELEASE.orEmpty(),
            targetSdk = context.applicationInfo.targetSdkVersion,
            apiSupported = apiSupported,
            hasPostNotificationPermission = hasNotificationPermission(context),
            areNotificationsEnabled = manager.areNotificationsEnabled(),
            channelImportance = importance,
            channelImportanceLabel = importanceLabel,
            channelOkForPromotion = channelOk,
            canPostPromoted = canPromote,
            previewHasPromotableCharacteristics = previewCharacteristics,
            isActiveNotificationPosted = activeNotification != null,
            isActuallyPromotedFlag = actuallyPromoted,
            isIgnoringBatteryOptimizations = powerManager.isIgnoringBatteryOptimizations(context.packageName),
            hasCalendarPermission = CalendarRepository.hasCalendarPermission(context)
        )
    }

    private fun checkActivePromotedFlag(manager: NotificationManager): Boolean? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) return null
        val active = runCatching {
            manager.activeNotifications.firstOrNull { it.id == NOTIFICATION_ID }
        }.getOrNull() ?: return null
        return (active.notification.flags and Notification.FLAG_PROMOTED_ONGOING) != 0
    }
}
