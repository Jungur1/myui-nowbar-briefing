package com.jungur1.todobriefing.domain

import com.jungur1.todobriefing.model.BriefingTodo
import org.junit.Test
import org.junit.Assert.assertEquals

class CategoryOrderTest {
    private fun categoryOrder(saved: List<String>, data: List<BriefingTodo>) =
        reconcileOrder(saved, TodoIndex(data).categories.keys)

    private fun rows(vararg names: String) = names.mapIndexed { i, n -> BriefingTodo("$i", n, listName = n) }
    @Test fun restart() {
        val names = listOf("회사,일", "집")
        assertEquals(names, categoryOrder(readOrder(writeOrder(names)), rows("집", "회사,일")))
    }
    @Test fun reconcile() {
        assertEquals(listOf("B","A","D"), categoryOrder(listOf("B","C","A"), rows("D","A","B","B")))
    }
    @Test fun drag() {
        val data = rows("A","B","C","A")
        val order = categoryOrder(emptyList(), data).moved(0, targetSlot(0, 90f, 52f, 2))
        assertEquals(listOf("B","C","A","A"), orderedRows(data, order).map { it.categoryName })
        assertEquals(order, orderedCounts(mapOf("A" to 2,"B" to 1,"C" to 1),
            order.withIndex().associate { it.value to it.index }).keys.toList())
        assertEquals(0, targetSlot(2, -500f, 52f, 2))
    }
}
