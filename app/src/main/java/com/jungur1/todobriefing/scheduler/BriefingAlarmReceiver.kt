package com.jungur1.todobriefing.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BriefingAlarmReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_SCHEDULED_REFRESH = "com.jungur1.todobriefing.ACTION_SCHEDULED_REFRESH"
        const val EXTRA_REASON = "reason"
        const val REASON_MORNING_BRIEFING = "morning_briefing"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_SCHEDULED_REFRESH) return
        val reason = intent.getStringExtra(EXTRA_REASON)
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                BriefingScheduler.enqueueRefresh(context)
                if (reason == REASON_MORNING_BRIEFING) {
                    BriefingScheduler.triggerMorningBriefingAlarm(context.applicationContext)
                } else {
                    com.jungur1.todobriefing.data.BriefingStore(context.applicationContext).ensureInitializedAndRollover()
                    BriefingScheduler.refreshNotifications(context.applicationContext)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
