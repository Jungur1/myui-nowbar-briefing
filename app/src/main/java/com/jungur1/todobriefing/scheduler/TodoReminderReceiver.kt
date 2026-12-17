package com.jungur1.todobriefing.scheduler

import android.app.*
import android.content.*
import android.net.Uri
import com.jungur1.todobriefing.MainActivity
import com.jungur1.todobriefing.data.BriefingStore
import com.jungur1.todobriefing.model.BriefingTodo
import kotlinx.coroutines.*
import java.time.*
import kotlinx.coroutines.sync.withLock

class TodoReminderReceiver : BroadcastReceiver() {
    companion object {
        private const val CHANNEL = "todo_reminders"
        private fun millis(time: String) = runCatching {
            LocalDateTime.parse(time.replace(' ', 'T')).atZone(ZoneId.of("Asia/Seoul")).toInstant().toEpochMilli()
        }.getOrNull()

        internal fun pendingTimes(todos: List<BriefingTodo>, now: Long) = todos.flatMap { todo ->
            todo.reminder.filter { (millis(it) ?: 0L) > now && eligible(todo, it, now) }
        }.toSet()

        internal fun liveTags(todos: List<BriefingTodo>) = todos.filterNot { it.isDone }
            .flatMap { todo -> todo.reminder.map { todo.id + it } }.toSet()

        @Synchronized
        fun schedule(context: Context, todos: List<BriefingTodo>, restore: Boolean) {
            val manager = context.getSystemService(AlarmManager::class.java) ?: return
            val prefs = context.getSharedPreferences(CHANNEL, Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            val times = pendingTimes(todos, now)
            val notes = context.getSystemService(NotificationManager::class.java)
            val keep = liveTags(todos)
            notes.activeNotifications.filter { it.id == 1 && it.notification.channelId == CHANNEL && it.tag !in keep }
                .forEach { notes.cancel(it.tag, it.id) }
            val old = prefs.getStringSet("times", emptySet()).orEmpty()
            for (time in old + times) {
                if (!restore && time in old && time in times) continue
                val at = millis(time) ?: continue
                val intent = Intent(context, TodoReminderReceiver::class.java).setData(Uri.parse("todo://alarm/$at"))
                    .putExtra("time", time)
                val pending = PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
                if (time !in times) {
                    if (at > now) manager.cancel(pending)
                } else if (!manager.canScheduleExactAlarms() || runCatching {
                    manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
                }.isFailure) {
                    manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
                }
            }
            prefs.edit().putStringSet("times", times).apply()
        }

        private fun eligible(todo: BriefingTodo, time: String, now: Long) =
            !todo.isDone || (todo.isDailyRoutine &&
                time.take(10) > Instant.ofEpochMilli(now).atZone(ZoneId.of("Asia/Seoul")).toLocalDate().toString())
    }

    override fun onReceive(context: Context, intent: Intent) {
        val time = intent.getStringExtra("time") ?: return
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val store = BriefingStore(context)
                store.ensureInitializedAndRollover(System.currentTimeMillis())
                val manager = context.getSystemService(NotificationManager::class.java) ?: return@launch
                if (!manager.areNotificationsEnabled()) return@launch
                manager.createNotificationChannel(NotificationChannel(CHANNEL, "할 일 알림", NotificationManager.IMPORTANCE_HIGH))
                val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
                BriefingScheduler.notificationMutex.withLock {
                    for (todo in store.notificationState().allTodos) {
                        if (todo.isDone || time !in todo.reminder) continue
                        val note = Notification.Builder(context, CHANNEL)
                            .setSmallIcon(android.R.drawable.ic_popup_reminder)
                            .setContentTitle(todo.title).setContentText(time)
                            .setContentIntent(open).setAutoCancel(true).build()
                        manager.notify(todo.id + time, 1, note)
                    }
                }
            } finally {
                result.finish()
            }
        }
    }
}