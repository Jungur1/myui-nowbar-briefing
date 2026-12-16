package com.jungur1.todobriefing.domain

import com.jungur1.todobriefing.sync.TodoServerClient
import org.junit.Assert.*
import org.junit.Test

class SyncStreamTest {
    @Test fun fullHistory() {
        val rows = (1..4313).joinToString(",") {
            """{"id":"$it","title":"${"일".repeat(90)}","date":null,"listColor":3}"""
        }
        val body = """{"todos":[$rows],"calendar":true,"applied":{"errors":[{"id":"x"}]}}"""
        val (todos, errors, calendar) = TodoServerClient.readSync(body.byteInputStream())
        assertEquals(4313, todos.size)
        assertEquals("backlog", todos.last().date)
        assertEquals(3, todos.last().listColor)
        assertTrue(calendar)
        assertEquals(setOf("x"), errors)
    }

    @Test(expected = TodoServerClient.ResponseTooLarge::class)
    fun bounded() {
        TodoServerClient.readSync((" ".repeat(16 * 1024 * 1024) + "{}").byteInputStream())
    }
}