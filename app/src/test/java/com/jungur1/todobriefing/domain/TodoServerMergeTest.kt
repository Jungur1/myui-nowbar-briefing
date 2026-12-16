package com.jungur1.todobriefing.domain

import com.jungur1.todobriefing.model.BriefingTodo
import com.jungur1.todobriefing.sync.TodoServerClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TodoServerMergeTest {
    @Test fun localDetailsUpgradeAndRoundTrip() {
        val old = todo("old")
        val base = mapOf(old.id to TodoServerMerge.fingerprint(old))
        val local = old.copy(details = old.details.copy(weekdays=setOf(2,5), status="진행", elapsed=3400))
        val push = TodoServerMerge.computePush(listOf(local),base,emptySet())
        assertEquals(listOf(local),push.upserts)
        val body = TodoServerClient.buildRequestBody("2026-12-17",push)
        val remote = TodoServerClient.parseResponse("""{"todos":${body.getJSONArray("upserts")}}""").first.single()
        assertEquals(local.details,remote.details)
        fun merge(row: BriefingTodo) = TodoServerMerge.merge(listOf(local),listOf(local),listOf(row),base,emptySet())
        assertEquals(local.details,merge(old).todos.single().details)
        val updated = remote.copy(details=remote.details.copy(status="완료"))
        assertEquals(updated.details,merge(updated).todos.single().details)
        assertEquals(old.details,merge(remote.copy(details=old.details)).todos.single().details)
    }

    private fun todo(id: String, title: String = "할 일 $id", done: Boolean = false, priority: Boolean = false) =
        BriefingTodo(id = id, title = title, isDone = done, isPriority = priority, createdAt = 1L)

    private fun baseOf(vararg todos: BriefingTodo) = todos.associate { it.id to TodoServerMerge.fingerprint(it) }

    @Test
    fun push_sendsOnlyNewOrChangedItems() {
        val synced = todo("a")
        val changed = todo("b")
        val base = baseOf(synced, changed)
        val local = listOf(synced, changed.copy(isDone = true), todo("c"))
        val push = TodoServerMerge.computePush(local, base, emptySet())
        assertEquals(listOf("b", "c"), push.upserts.map { it.id })
        assertTrue(push.deletes.isEmpty())
    }

    @Test
    fun push_deletesOnlyTombstonedItems_notRolloverDrops() {
        val base = baseOf(todo("deleted"), todo("rolledOver", done = true))
        val push = TodoServerMerge.computePush(
            local = emptyList(),
            base = base,
            tombstoneKeys = setOf("id:deleted"),
            pendingDoneIds = setOf("rolledOver")
        )
        assertEquals(listOf("deleted"), push.deletes)
        assertEquals(listOf("rolledOver"), push.doneOnly)
    }

    @Test
    fun merge_takesServerVersionAndAddsServerOnlyItems() {
        val a = todo("a")
        val start = listOf(a)
        val server = listOf(a.copy(title = "뮤이가 고친 제목", isDone = true), todo("fromMyui", "뮤이가 넣은 일"))
        val result = TodoServerMerge.merge(start, start, server, baseOf(a), emptySet())
        assertEquals(listOf("a", "fromMyui"), result.todos.map { it.id })
        assertEquals("뮤이가 고친 제목", result.todos[0].title)
        assertTrue(result.todos[0].isDone)
        assertEquals(TodoServerMerge.fingerprint(server[1]), result.base["fromMyui"])
    }

    @Test
    fun merge_keepsLocalEditMadeDuringRequest() {
        val a = todo("a")
        val start = listOf(a)
        val now = listOf(a.copy(isDone = true)) // 응답을 기다리는 사이 체크함
        val server = listOf(a.copy(title = "서버 제목"))
        val baseOld = baseOf(a)
        val result = TodoServerMerge.merge(start, now, server, baseOld, emptySet())
        assertTrue(result.todos.single().isDone)
        assertEquals("할 일 a", result.todos.single().title)
        // base는 옛값 그대로라 다음 동기화 때 다시 올라간다.
        assertEquals(baseOld["a"], result.base["a"])
        val nextPush = TodoServerMerge.computePush(result.todos, result.base, emptySet())
        assertEquals(listOf("a"), nextPush.upserts.map { it.id })
    }

    @Test
    fun partialTodayResponseKeepsPastUnfinished() {
        val old = todo("old").copy(date = "2026-12-16", isDone = false)
        val now = todo("today").copy(date = "2026-12-17", isDone = true)
        val start = listOf(old, now)
        val merged = TodoServerMerge.merge(start, start, listOf(now), baseOf(old, now), emptySet())
        val today = BriefingEngine.todosForDay(merged.todos, "2026-12-17")
        assertEquals(listOf(now), today)
        assertEquals(100, BriefingEngine.calculateTodoCompletionPercent(today))
        assertEquals(listOf(old), calendarTodosForDay(merged.todos, "2026-12-16", "2026-12-17"))
        assertTrue(merged.base.containsKey("old"))
    }

    @Test
    fun merge_requiresExplicitTombstone() {
        val gone = todo("gone")
        val failed = todo("failed")
        val start = listOf(gone, failed)
        val result = TodoServerMerge.merge(start, start, emptyList(), baseOf(gone), emptySet(), failedIds = setOf("failed"), deletedIds = setOf("gone", "failed"))
        val partial = TodoServerMerge.merge(start, start, emptyList(), baseOf(gone), emptySet())
        assertEquals(start, partial.todos)
        assertEquals(baseOf(gone), partial.base)
        assertEquals(listOf("failed"), result.todos.map { it.id })
        assertFalse(result.base.containsKey("gone"))
    }

    @Test
    fun merge_doesNotResurrectItemDeletedDuringRequest() {
        val a = todo("a")
        val result = TodoServerMerge.merge(
            start = listOf(a),
            now = emptyList(),
            server = listOf(a),
            baseOld = baseOf(a),
            tombstoneKeys = setOf("id:a")
        )
        assertTrue(result.todos.isEmpty())
        // base를 남겨 다음 동기화에서 삭제를 올린다.
        val push = TodoServerMerge.computePush(result.todos, result.base, setOf("id:a"))
        assertEquals(listOf("a"), push.deletes)
    }

    @Test
    fun afterSync_nothingLeftToPush() {
        val a = todo("a", done = true)
        val result = TodoServerMerge.merge(listOf(a), listOf(a), listOf(a), emptyMap(), emptySet())
        assertTrue(TodoServerMerge.computePush(result.todos, result.base, emptySet()).isEmpty)
    }

    @Test
    fun calendarChangesAndRemindersSurviveSync() {
        val original = todo("calendar").copy(date = "2026-12-17", reminder = listOf("2026-12-18 09:00"))
        for (changed in listOf(original.copy(date = "2026-12-20"), original.copy(listName = "업무"), original.copy(listColor = 3))) {
            val push = TodoServerMerge.computePush(listOf(changed), baseOf(original), emptySet())
            assertEquals(listOf(changed), push.upserts)
            val result = TodoServerMerge.merge(listOf(original), listOf(original), listOf(changed), baseOf(original), emptySet())
            assertEquals(changed, result.todos.single())
        }
    }

    @Test
    fun client_normalizesBaseUrl() {
        assertEquals("https://x.workers.dev", TodoServerClient.normalizeBaseUrl(" https://x.workers.dev/mcp/ "))
        assertEquals("https://x.workers.dev", TodoServerClient.normalizeBaseUrl("https://x.workers.dev/api/sync"))
        assertEquals("https://x.workers.dev", TodoServerClient.normalizeBaseUrl("https://x.workers.dev"))
    }

    @Test
    fun client_parsesServerResponse() {
        val body = """
            {"today":"2026-12-16","applied":{"upserted":1,"deleted":0,"errors":[{"id":"bad","error":"x"}]},
             "todos":[{"id":"t1","title":"리포트 제출","done":false,"priority":true,"date":"2026-12-15",
                       "due":"2026-12-16 18:00","routine":false,"createdAt":5},
                      {"id":"t2","title":"물 마시기","done":true,"priority":false,"date":"2026-12-01",
                       "due":null,"routine":true,"createdAt":6}]}
        """.trimIndent()
        val (todos, failed) = TodoServerClient.parseResponse(body)
        assertEquals(setOf("bad"), failed)
        assertEquals(2, todos.size)
        assertEquals("2026-12-16 18:00", todos[0].due)
        assertTrue(todos[0].isPriority)
        assertEquals(null, todos[1].due)
        assertTrue(todos[1].isDailyRoutine && todos[1].isDone)
    }
}
