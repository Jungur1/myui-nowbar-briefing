package com.jungur1.todobriefing.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.jungur1.todobriefing.LiveBriefingNotifier
import com.jungur1.todobriefing.data.BriefingStore
import com.jungur1.todobriefing.domain.BriefingEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BriefingActionReceiver : BroadcastReceiver() {

    companion object {
        /** 예전 알림(id 없음) 호환용. 새 알림은 [ACTION_COMPLETE_TODO]를 쓴다. */
        const val ACTION_COMPLETE_NEXT_TODO = "com.jungur1.todobriefing.ACTION_COMPLETE_NEXT_TODO"
        const val ACTION_COMPLETE_TODO = "com.jungur1.todobriefing.ACTION_COMPLETE_TODO"
        const val ACTION_UNDO_COMPLETE = "com.jungur1.todobriefing.ACTION_UNDO_COMPLETE"
        const val EXTRA_TODO_ID = "todo_id"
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
                    ACTION_COMPLETE_TODO, ACTION_COMPLETE_NEXT_TODO -> {
                        val todoId = intent.getStringExtra(EXTRA_TODO_ID)
                        val completed = if (!todoId.isNullOrBlank()) {
                            store.setTodoDone(todoId, true)
                        } else {
                            store.completeNextIncompleteTodo()
                        }
                        BriefingScheduler.enqueueRefresh(appContext, mutation = true)
                        BriefingScheduler.refreshNotifications(appContext, forceIfDismissed = true)
                        completed?.let { LiveBriefingNotifier.postUndoComplete(appContext, it) }
                    }
                    ACTION_UNDO_COMPLETE -> {
                        val todoId = intent.getStringExtra(EXTRA_TODO_ID)
                        LiveBriefingNotifier.cancelUndoComplete(appContext)
                        if (!todoId.isNullOrBlank()) {
                            store.setTodoDone(todoId, false)
                            BriefingScheduler.enqueueRefresh(appContext, mutation = true)
                            BriefingScheduler.refreshNotifications(appContext, forceIfDismissed = true)
                        }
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
