package com.jungur1.todobriefing.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 기기 재부팅, 앱 업데이트 교체(MY_PACKAGE_REPLACED), 시각/타임존 변경 시
 * WorkManager·AlarmManager와 Now Bar 알림을 자동 복구한다.
 */
class BriefingBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val supported = action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED

        if (!supported) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // 업데이트 직후에는 알림 복구까지 강제 재게시
                val forceRestore = action == Intent.ACTION_MY_PACKAGE_REPLACED
                BriefingScheduler.enqueueRefresh(context)
                if (forceRestore) BriefingScheduler.refreshNotifications(context.applicationContext, true)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
