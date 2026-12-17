package com.jungur1.todobriefing.scheduler

import com.jungur1.todobriefing.data.BriefingStore.TodoServerLocalState
import com.jungur1.todobriefing.domain.BriefingEngine
import com.jungur1.todobriefing.domain.TodoServerMerge
import com.jungur1.todobriefing.domain.TodoServerMerge.Push
import com.jungur1.todobriefing.sync.TodoServerOutcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal suspend fun syncBatches(
    read: suspend () -> TodoServerLocalState,
    pullOnly: Boolean,
    send: suspend (TodoServerLocalState, String, Push) -> TodoServerOutcome,
    save: suspend (TodoServerLocalState, String, Push, TodoServerOutcome.Success, Set<String>,
                   Int, Int, Set<String>, Boolean) -> Unit
): TodoServerOutcome = withContext(Dispatchers.Default) {
    // D1 reads and writes each item serially. Bound per-request work and retain
    // the reduced size for the rest of this sync, including after a successful retry.
    var limit = 40
    var timeoutRetries = 0
    val attempted = mutableSetOf<String>()
    val failures = mutableSetOf<String>()
    var pushed = 0
    var received = 0
    var result: TodoServerOutcome.Success? = null
    do {
        val state = read()
        val today = state.activeDate.ifBlank { BriefingEngine.formatTodayDateKey() }
        val pending = TodoServerMerge.computePush(state.todos, state.base, state.tombstoneKeys, state.pendingDoneIds)
        val rows = pending.upserts.filter { it.id !in attempted }.sortedWith(
            compareByDescending<com.jungur1.todobriefing.model.BriefingTodo> { it.date == today }
                .thenByDescending { it.date?.takeIf { date -> date <= today } }
                .thenByDescending { it.createdAt })
        val deletes = pending.deletes.filterNot { it in attempted }
        val done = pending.doneOnly.filterNot { it in attempted }
        val count = rows.size + deletes.size + done.size
        if (count == 0 && result != null) break
        val upserts = rows.take(if (pullOnly) 0 else limit)
        val removed = deletes.take(if (pullOnly) 0 else limit - upserts.size)
        val batch = Push(upserts, removed, done.take(if (pullOnly) 0 else limit - upserts.size - removed.size))
        when (val response = send(state, today, batch)) {
            is TodoServerOutcome.Error -> {
                if (response.httpCode == 413 && batch.size > 1) {
                    limit = batch.size / 2
                    continue
                }
                if ((response.timedOut || response.httpCode == 504) && batch.size > 5 && timeoutRetries < 2) {
                    limit = maxOf(5, batch.size / 2)
                    timeoutRetries++
                    kotlinx.coroutines.delay(400L * timeoutRetries)
                    continue
                }
                val progress = if (batch.size == 0) "" else " (이전 묶음 처리 ${pushed}건 · 이번 요청 ${batch.size}건)"
                return@withContext response.copy(message = response.message + progress)
            }
            is TodoServerOutcome.Success -> {
                attempted.addAll(upserts.map { it.id })
                attempted.addAll(removed)
                attempted.addAll(batch.doneOnly)
                failures.addAll(response.failedIds)
                val protectedIds = pending.upserts.mapTo(hashSetOf()) { it.id }
                protectedIds.removeAll(upserts.map { it.id }.toSet())
                protectedIds.addAll(failures)
                pushed += response.pushed
                received += response.todos.size
                val last = pullOnly || batch.size == count
                save(state, today, batch, response, protectedIds, pushed, received, failures, last)
                result = response.copy(pushed = pushed, failedIds = failures.toSet())
                if (last) break
            }
        }
    } while (true)
    checkNotNull(result)
}