package com.jungur1.myuibriefing.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BriefingAlarmReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_SCHEDULED_REFRESH = "com.jungur1.myuibriefing.ACTION_SCHEDULED_REFRESH"
        const val EXTRA_REASON = "reason"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_SCHEDULED_REFRESH) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                BriefingScheduler.syncAndPost(context.applicationContext, forceIfDismissed = false)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
