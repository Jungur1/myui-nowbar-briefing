package com.jungur1.todobriefing.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.jungur1.todobriefing.data.BriefingStore
import com.jungur1.todobriefing.domain.BriefingEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BriefingActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_COMPLETE_NEXT_TODO = "com.jungur1.todobriefing.ACTION_COMPLETE_NEXT_TODO"
        const val ACTION_NOTIFICATION_DISMISSED = "com.jungur1.todobriefing.ACTION_NOTIFICATION_DISMISSED"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val appContext = context.applicationContext
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val store = BriefingStore(appContext)
                when (action) {
                    ACTION_COMPLETE_NEXT_TODO -> {
                        store.completeNextIncompleteTodo()
                        BriefingScheduler.syncAndPost(appContext, forceIfDismissed = true)
                    }
                    ACTION_NOTIFICATION_DISMISSED -> {
                        val today = BriefingEngine.formatTodayDateKey()
                        store.updateSettings { it.copy(dismissedDate = today) }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
