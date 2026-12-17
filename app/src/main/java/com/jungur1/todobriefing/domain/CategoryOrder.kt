package com.jungur1.todobriefing.domain

import com.jungur1.todobriefing.model.BriefingTodo
import org.json.JSONArray
import kotlin.math.roundToInt

internal fun reconcileOrder(saved: List<String>, names: Collection<String>): List<String> {
    val live = names.toMutableSet()
    return saved.filter { live.remove(it) } + live
}

internal fun readOrder(raw: String?): List<String> = runCatching {
    val a = JSONArray(raw ?: "[]")
    List(a.length()) { a.getString(it) }
}.getOrDefault(emptyList())

internal fun writeOrder(names: List<String>) = JSONArray(names).toString()

internal fun orderedRows(rows: List<BriefingTodo>, order: List<String>): List<BriefingTodo> {
    val rank = order.withIndex().associate { it.value to it.index }
    return rows.sortedBy { (rank[it.categoryName] ?: rank.size) * 2 + if (it.isDone) 1 else 0 }
}

internal fun targetSlot(start: Int, distance: Float, height: Float, last: Int) =
    (start + (distance / height).roundToInt()).coerceIn(0, last)

internal fun <T> List<T>.moved(from: Int, to: Int) =
    toMutableList().apply { add(to, removeAt(from)) }.toList()


internal fun orderedCounts(counts: Map<String, Int>, rank: Map<String, Int>): Map<String, Int> {
    if (rank.isEmpty() || counts.size < 2) return counts
    return counts.entries.sortedBy { rank[it.key] ?: rank.size }.associate { it.key to it.value }
}
