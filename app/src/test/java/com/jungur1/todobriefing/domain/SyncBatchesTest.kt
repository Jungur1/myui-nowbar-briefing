package com.jungur1.todobriefing.domain

import com.jungur1.todobriefing.data.BriefingStore.TodoServerLocalState
import com.jungur1.todobriefing.model.BriefingTodo
import com.jungur1.todobriefing.scheduler.syncBatches
import com.jungur1.todobriefing.sync.TodoServerOutcome
import kotlinx.coroutines.runBlocking
import org.junit.Test

class SyncBatchesTest {
    private val today = "2026-12-17"
    private val rows = List(4313) { i ->
        BriefingTodo("$i", "task $i", createdAt = i.toLong(), date = if (i == 0) today else "2026-12-16")
    }

    @Test fun migrations() {
        for (fields in listOf(5, 7, 8)) {
            val base = rows.associate { it.id to TodoServerMerge.fingerprint(it).split('\u0001').take(fields).joinToString("\u0001") }
            check(rows.count { base[it.id] != TodoServerMerge.fingerprint(it) } == 4313)
            check(TodoServerMerge.computePush(rows, base, emptySet()).isEmpty)
            check(TodoServerMerge.computePush(listOf(rows.first().copy(memo = "edit")), base, emptySet()).size == 1)
        }
    }

    @Test fun restartAndShrink() = runBlocking {
        var state = TodoServerLocalState(null, null, rows, mapOf("gone" to "old"), setOf("id:gone"), setOf("done"), today)
        val accepted = mutableSetOf<String>()
        val sizes = mutableListOf<Int>()
        var interrupt = true
        var cursor = 0L
        suspend fun runSync() = syncBatches({ state }, false, { start, _, push ->
            check((start.cursor ?: 0L) == cursor)
            sizes.add(push.size)
            if (accepted.isEmpty()) check(push.upserts.first().id == "0")
            when {
                push.size > 25 -> TodoServerOutcome.Error("too large", false, 413)
                interrupt && cursor == 2L -> TodoServerOutcome.Error("disconnect", true)
                else -> {
                    (push.upserts.map { it.id } + push.deletes + push.doneOnly).forEach { check(accepted.add(it)) }
                    TodoServerOutcome.Success(if (cursor == 0L) listOf(rows[1].copy(title = "stale")) else emptyList(),
                        emptySet(), push.size).also { it.meta.cursor = ++cursor }
                }
            }
        }, { start, _, push, response, protected, _, _, _, _ ->
            val merged = TodoServerMerge.merge(start.todos, start.todos, response.todos, start.base,
                start.tombstoneKeys, protected, sent = push)
            state = start.copy(todos = merged.todos, base = merged.base, cursor = response.meta.cursor,
                pendingDoneIds = start.pendingDoneIds - push.doneOnly.toSet())
        })
        check(runSync() is TodoServerOutcome.Error && accepted.size == 40)
        interrupt = false
        check(runSync() is TodoServerOutcome.Success)
        check(sizes.take(2) == listOf(40, 20))
        check(accepted.size == 4315 && state.todos == rows)
        check(TodoServerMerge.computePush(rows, state.base, state.tombstoneKeys, state.pendingDoneIds).isEmpty)
    }

    @Test fun timeoutShrinksWithoutSkippingAnyOf350() = runBlocking {
        val pending = rows.take(350)
        var state = TodoServerLocalState(null,null,pending,emptyMap(),emptySet(),emptySet(),today)
        val sizes = mutableListOf<Int>()
        val accepted = mutableSetOf<String>()
        val result = syncBatches({ state }, false, { _, _, push ->
            sizes.add(push.size)
            if (push.size > 10) TodoServerOutcome.Error("timeout",true,timedOut=true)
            else TodoServerOutcome.Success(emptyList(), emptySet(),push.size)
        }, { start, _, push, _, _, _, _, _, _ ->
            push.upserts.forEach { check(accepted.add(it.id)) }
            state=start.copy(base=start.base + push.upserts.associate { it.id to TodoServerMerge.fingerprint(it) })
        })
        check(sizes.take(3)==listOf(40,20,10))
        check(result is TodoServerOutcome.Success && result.pushed==350 && accepted.size==350)
    }

    @Test fun noRetryStormOnTimeoutOrInvalidToken() = runBlocking {
        val state=TodoServerLocalState(null,null,rows.take(350),emptyMap(),emptySet(),emptySet(),today)
        for ((error,expected) in listOf(TodoServerOutcome.Error("timeout",true,timedOut=true) to 3,
            TodoServerOutcome.Error("auth",false,401) to 1)) {
            var calls=0
            val result=syncBatches({state},false,{_,_,_->calls++;error},
                {_,_,_,_,_,_,_,_,_-> kotlin.error("failed request saved") })
            check(result is TodoServerOutcome.Error && calls==expected)
        }
    }
}
