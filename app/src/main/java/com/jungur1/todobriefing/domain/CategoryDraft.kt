package com.jungur1.todobriefing.domain

import com.jungur1.todobriefing.model.BriefingTodo

/** Named lists are independent of priority and repeat flags on their existing items. */
internal data class CategoryDraft(
    val name: String? = null,
    val color: Int? = null,
    val priority: Boolean = false,
    val daily: Boolean = false
)

internal fun BriefingTodo.categoryDraft() = when {
    listName != null -> CategoryDraft(listName, listColor)
    isDailyRoutine -> CategoryDraft(daily = true)
    isPriority -> CategoryDraft(priority = true)
    else -> CategoryDraft()
}
