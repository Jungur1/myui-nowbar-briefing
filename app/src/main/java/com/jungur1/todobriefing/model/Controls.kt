package com.jungur1.todobriefing.model

import com.google.gson.Gson

enum class RowAction(val label: String) {
    CHECK("완료"), STAR("중요"), TOMORROW("내일로"), DATE("날짜 선택"), EDIT("편집"), CATEGORY("카테고리 변경"), DELETE("삭제"), NONE("없음")
}

data class Controls(
    val left: RowAction? = null, val right: RowAction = RowAction.CHECK,
    val farLeft: RowAction? = null, val farRight: RowAction? = null,
    val tap: RowAction = RowAction.CHECK,
    val hold: RowAction = RowAction.EDIT, val double: RowAction = RowAction.NONE,
    val distance: Int = 62, val feedback: Int = 1, val color: Int = -1, val icons: Boolean = true,
    val dateSwipe: Boolean = true, val pull: Boolean = true, val leftHand: Boolean = false,
    val undo: Int = 6, val tabs: List<String> = listOf("HOME","CALENDAR","LOG"),
    val start: String = "HOME", val hidden: Set<String> = emptySet(), val limit: Int = 5,
    val done: Boolean = false, val folded: Set<String> = emptySet(), val taskOrder: List<String> = emptyList()
) {
    fun action(leftward: Boolean, far: Boolean, legacyTomorrow: Boolean): RowAction {
        val near = if (leftward) left ?: if (legacyTomorrow) RowAction.TOMORROW else RowAction.DELETE else right
        return if (!far) near else (if (leftward) farLeft else farRight) ?: near
    }
    fun encode() = Gson().toJson(this)
    companion object {
        fun decode(value: String?): Controls = runCatching { Gson().fromJson(value,Controls::class.java)?.copy() }.getOrNull() ?: Controls()
    }
}
