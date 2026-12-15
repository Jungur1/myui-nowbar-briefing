package com.jungur1.myuibriefing

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.jungur1.myuibriefing.data.CalendarRepository
import com.jungur1.myuibriefing.model.BriefingPayload
import com.jungur1.myuibriefing.model.TimeOfDaySlot
import com.jungur1.myuibriefing.scheduler.BriefingActionReceiver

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
    const val CHANNEL_ID = "myui_daily_briefing_live"
    const val NOTIFICATION_ID = 1001

    private fun segmentColorsFor(slot: TimeOfDaySlot): Triple<Int, Int, Int> {
        return when (slot) {
            TimeOfDaySlot.MORNING -> Triple(
                0xFFF59E0B.toInt(),
                0xFFFB923C.toInt(),
                0xFF38BDF8.toInt()
            )
            TimeOfDaySlot.AFTERNOON -> Triple(
                0xFF0EA5E9.toInt(),
                0xFF2563EB.toInt(),
                0xFF06B6D4.toInt()
            )
            TimeOfDaySlot.EVENING -> Triple(
                0xFFEC4899.toInt(),
                0xFF8B5CF6.toInt(),
                0xFF6366F1.toInt()
            )
            TimeOfDaySlot.NIGHT -> Triple(
                0xFF6366F1.toInt(),
                0xFF4F46E5.toInt(),
                0xFF38BDF8.toInt()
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
        if (manager.getNotificationChannel(CHANNEL_ID) != null) {
            // 기존 채널의 중요도는 앱이 올릴 수 없으므로 덮어쓰지 않고 진단에서 안내한다.
            return
        }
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

    fun buildNotification(context: Context, payload: BriefingPayload): Notification {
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
        if (!payload.nextTodoTitle.isNullOrBlank()) {
            val completeNextIntent = PendingIntent.getBroadcast(
                context,
                2002,
                Intent(context, BriefingActionReceiver::class.java).apply {
                    action = BriefingActionReceiver.ACTION_COMPLETE_NEXT_TODO
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val action = Notification.Action.Builder(
                null,
                "다음 할 일 완료",
                completeNextIntent
            ).build()
            builder.addAction(action)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            applyAndroid16LiveUpdateStyle(builder, safeChip, safeProgress, payload)
        } else {
            builder.setProgress(100, safeProgress, false)
        }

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

    fun postOrUpdate(context: Context, payload: BriefingPayload): PostResult? {
        if (!hasNotificationPermission(context)) return null
        val manager = context.getSystemService(NotificationManager::class.java)
        val notification = buildNotification(context, payload)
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

    fun dismiss(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.cancel(NOTIFICATION_ID)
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
