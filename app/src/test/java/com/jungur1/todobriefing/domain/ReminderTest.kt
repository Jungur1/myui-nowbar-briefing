package com.jungur1.todobriefing.domain

import com.jungur1.todobriefing.model.BriefingTodo
import com.jungur1.todobriefing.model.BriefingSettings
import com.jungur1.todobriefing.scheduler.TodoReminderReceiver as Receiver
import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class ReminderTest {
    private val now = Instant.parse("2026-12-17T03:00:00Z").toEpochMilli()
    private val past = "2026-12-17 10:00"
    private val future = "2026-12-17 13:00"
    private val a = BriefingTodo("a", "first", reminder = listOf(past, future))
    private val b = a.copy(id = "ab", title = "second")
    private val done = a.copy(isDone = true)

    @Test fun sharedAlarmAndDistinctTags() {
        val rows = listOf(done, b)
        assertEquals(setOf(b.id + past, b.id + future), Receiver.liveTags(rows))
        assertEquals(setOf(future), Receiver.pendingTimes(rows, now))
        val payload = BriefingEngine.buildNotificationPayload(rows, emptyList(), BriefingSettings(), now, 12)
        assertEquals(b.id, payload.nextTodoId)
        assertFalse(payload.body.contains(a.title))
    }

    @Test fun undoOnlySchedulesFuture() {
        assertTrue(Receiver.pendingTimes(listOf(done), now).isEmpty())
        assertEquals(setOf(future), Receiver.pendingTimes(listOf(done.copy(isDone = false)), now))
    }

    @Test fun serverCompletionClearsLastItem() {
        val local = listOf(a)
        val rows = TodoServerMerge.merge(local, local, listOf(done),
            mapOf(a.id to TodoServerMerge.fingerprint(a)), emptySet()).todos
        assertTrue(rows.single().isDone)
        assertTrue(Receiver.liveTags(rows).isEmpty())
        assertTrue(Receiver.pendingTimes(rows, now).isEmpty())
        assertTrue(rows.none { !it.isDone })
    }
}