package com.jungur1.todobriefing.domain

import com.jungur1.todobriefing.model.BriefingTodo

/**
 * 전용 투두 서버(todo-server)와 앱 할 일을 맞추는 순수 로직. 네트워크·저장소와 분리해 단위 테스트한다.
 *
 * 방식: 앱은 마지막으로 서버와 맞춘 상태(base: id → 지문)를 기억한다.
 * - 올리기: 지문이 base와 다른 항목(새로 만들었거나 바꾼 것)만 올리고, base에 있었는데 앱에서 지운(툼스톤) 항목은 삭제로 올린다.
 * - 받기: 서버가 돌려준 "오늘 목록"으로 맞춘다. 단, 요청이 오가는 사이 앱에서 또 바뀐 항목은 앱 쪽을 남겨 다음에 올린다.
 */
object TodoServerMerge {

    data class Push(
        val upserts: List<BriefingTodo>,
        val deletes: List<String>,
        /** 하루가 넘어가며 목록에서 빠진 완료 항목. 서버에 완료로만 알린다. */
        val doneOnly: List<String>
    ) {
        val size get() = upserts.size + deletes.size + doneOnly.size
        val isEmpty: Boolean get() = upserts.isEmpty() && deletes.isEmpty() && doneOnly.isEmpty()
    }

    data class Result(
        val todos: List<BriefingTodo>,
        val base: Map<String, String>
    )

    fun fingerprint(todo: BriefingTodo): String = listOf(
        todo.title.trim(),
        todo.isDone.toString(),
        todo.isPriority.toString(),
        todo.due?.trim().orEmpty(),
        todo.isDailyRoutine.toString(), todo.date.orEmpty(), todo.listName.orEmpty(), todo.listColor?.toString().orEmpty(), todo.memo.orEmpty()
    ).joinToString("\u0001") + if (todo.details == com.jungur1.todobriefing.model.TaskDetails()) "" else
        "\u0001" + todo.details.run { copy(weekdays=weekdays.toSortedSet(), completedDates=completedDates.toSortedSet(), skippedDates=skippedDates.toSortedSet(), rule=rule?.copy(days=rule.days.toSortedSet())).toString()
            .let { if (rule == null) it.removeSuffix(", rule=null)") + ")" else it } }


    // Only upgrade when added fields are empty. A populated new field may be a local edit.
    fun upgradedFingerprint(todo: BriefingTodo, old: String?): String? {
        if (old == null || todo.details != com.jungur1.todobriefing.model.TaskDetails()) return old
        val fp = fingerprint(todo)
        if (fp == old) return old
        val parts = fp.split('\u0001')
        if (parts.size != 9) return old
        val legacy = when (old.count { it == '\u0001' }) {
            4 -> if (parts[8].isEmpty()) parts.take(5) else null
            6 -> if (parts[6].isEmpty() && parts[7].isEmpty()) parts.take(6) + parts[8] else null
            7 -> if (parts[8].isEmpty()) parts.take(8) else null
            else -> null
        }
        return if (legacy?.joinToString("\u0001") == old) fp else old
    }

    fun computePush(
        local: List<BriefingTodo>,
        base: Map<String, String>,
        tombstoneKeys: Set<String>,
        pendingDoneIds: Set<String> = emptySet()
    ): Push {
        val localIds = local.mapTo(HashSet()) { it.id }
        val upserts = local.filter {
            val old = base[it.id]
            val current = fingerprint(it)
            old != current && upgradedFingerprint(it, old) != current
        }
        val deletes = base.keys.filter { it !in localIds && "id:$it" in tombstoneKeys }
        val doneOnly = pendingDoneIds.filter { it !in localIds && "id:$it" !in tombstoneKeys }
        return Push(upserts, deletes, doneOnly)
    }

    /**
     * @param start 올리기 직전에 읽은 앱 목록
     * @param now 응답을 받은 뒤 다시 읽은 앱 목록(그사이 사용자가 바꿨을 수 있음)
     * @param server 서버가 돌려준 오늘 목록
     * @param failedIds 서버가 반영하지 못한 항목. 지우지 않고 앱 쪽을 남긴다.
     */
    fun merge(
        start: List<BriefingTodo>,
        now: List<BriefingTodo>,
        server: List<BriefingTodo>,
        baseOld: Map<String, String>,
        tombstoneKeys: Set<String>,
        failedIds: Set<String> = emptySet(),
        deletedIds: Set<String> = emptySet(),
        sent: Push = Push(emptyList(), emptyList(), emptyList())
    ): Result {
        val startById = start.associateBy { it.id }
        val serverById = server.associateBy { it.id }
        val nowIds = now.mapTo(HashSet()) { it.id }
        val result = mutableListOf<BriefingTodo>()
        val newBase = mutableMapOf<String, String>()


        // A scoped response may omit accepted rows. Keep outstanding tombstones across batches.
        for (id in baseOld.keys) {
            if ("id:$id" in tombstoneKeys && (id !in sent.deletes || id in failedIds))
                newBase[id] = baseOld.getValue(id)
        }
        for (item in sent.upserts) {
            if (item.id !in failedIds && item.id !in deletedIds &&
                (item.id !in serverById || item.id !in nowIds)) newBase[item.id] = fingerprint(item)
        }
        for (item in now) {
            val before = startById[item.id]
            val changedInFlight = before == null || fingerprint(before) != fingerprint(item)
            if (changedInFlight || item.id in failedIds) {
                result += item
                baseOld[item.id]?.let { newBase.putIfAbsent(item.id, it) }
                continue
            }
            if (item.id in deletedIds) continue
            val remote = serverById[item.id]
            if (remote == null) {
                result += item
                baseOld[item.id]?.let { newBase.putIfAbsent(item.id, it) }
                continue
            }
            result += item.copy(
                title = remote.title,
                isDone = remote.isDone,
                isPriority = remote.isPriority,
                due = remote.due,
                isDailyRoutine = remote.isDailyRoutine,
                listName = remote.listName, listColor = remote.listColor,
                reminder = remote.reminder,
                details = if (remote.hasServerDetails) remote.details else item.details,
                memo = remote.memo, date = remote.date ?: item.date
            )
            newBase[item.id] = fingerprint(result.last())
        }
        // 요청 중에 앱에서 지운 항목: base를 남겨 다음 동기화 때 삭제를 올린다.
        for (gone in start) {
            if (gone.id !in nowIds && gone.id !in deletedIds) baseOld[gone.id]?.let { newBase[gone.id] = it }
        }
        // 서버에만 있는 새 항목(뮤이·요이가 추가한 것)
        for (remote in server) {
            if (remote.id in deletedIds || remote.id in nowIds || remote.id in startById) continue
            if ("id:${remote.id}" in tombstoneKeys) continue
            result += remote
            newBase[remote.id] = fingerprint(remote)
        }
        return Result(result, newBase)
    }
}
