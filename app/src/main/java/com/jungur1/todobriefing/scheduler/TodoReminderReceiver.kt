package com.jungur1.todobriefing.scheduler

import android.app.*
import android.content.*
import android.net.Uri
import com.jungur1.todobriefing.MainActivity
import com.jungur1.todobriefing.data.BriefingStore
import com.jungur1.todobriefing.model.BriefingTodo
import kotlinx.coroutines.*
import java.time.*

class TodoReminderReceiver : BroadcastReceiver() {
    companion object {
        private const val CHANNEL = "todo_reminders"
        private fun millis(time: String) = runCatching {
            LocalDateTime.parse(time.replace(' ', 'T')).atZone(ZoneId.of("Asia/Seoul")).toInstant().toEpochMilli()
        }.getOrNull()

        @Synchronized
        fun schedule(context: Context, todos: List<BriefingTodo>) {
            val manager = context.getSystemService(AlarmManager::class.java) ?: return
            val prefs = context.getSharedPreferences(CHANNEL, Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            val times = todos.flatMap { it.reminder }.distinct().filterTo(mutableSetOf()) { time ->
                (millis(time) ?: 0L) > now && todos.any { time in it.reminder && eligible(it, time, now) }
            }
            val old = prefs.getStringSet("times", emptySet()).orEmpty()
            for (time in old + times) {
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
                for (todo in store.getState().allTodos) {
                    if (todo.isDone || time !in todo.reminder) continue
                    val note = Notification.Builder(context, CHANNEL)
                        .setSmallIcon(android.R.drawable.ic_popup_reminder)
                        .setContentTitle(todo.title).setContentText(time)
                        .setContentIntent(open).setAutoCancel(true).build()
                    manager.notify(todo.id + time, 1, note)
                }
            } finally {
                result.finish()
            }
        }
    }
}