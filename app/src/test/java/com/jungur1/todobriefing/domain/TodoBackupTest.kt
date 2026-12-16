package com.jungur1.todobriefing.domain

import com.jungur1.todobriefing.sync.BackupDownloads
import com.jungur1.todobriefing.sync.TodoBackup
import java.security.MessageDigest
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Test

class TodoBackupTest {
    @Test fun downloadNamesSortByLocalTimeAndIncludeMilliseconds() {
        val time = LocalDateTime.of(2026, 12, 17, 2, 3, 4, 5000000)
        assertEquals("todo-20261217-020304-005.json", BackupDownloads.fileName(time))
        assertTrue(BackupDownloads.fileName(time) < BackupDownloads.fileName(time.plusNanos(1000000)))
    }

    private val token = "local-only-test-token"
    private fun backup(note: String): ByteArray {
        val data = """{"format":"todo-briefing/v1","createdAt":1,"todos":[],"list_colors":[],"journals":[{"day":"2026-12-17","note":"$note","revision":1}]}"""
        val checksum = MessageDigest.getInstance("SHA-256").digest(data.toByteArray()).joinToString("") { "%02x".format(it) }
        return """{"data":$data,"sha256":"$checksum"}""".toByteArray()
    }

    @Test fun checksKoreanAndRejectsSecretsOrCorruption() {
        val good = backup("오늘 🌱")
        TodoBackup.verify(good, token)
        for (bad in listOf(backup(token), "{}".toByteArray(), good.decodeToString().replace("오늘", "내일").toByteArray())) {
            assertThrows(TodoBackup.Failure::class.java) { TodoBackup.verify(bad, token) }
        }
    }

    @Test fun capsInputAndChecksPreviewMode() {
        val bytes = backup("한글")
        assertArrayEquals(bytes, TodoBackup.read(bytes.inputStream(), bytes.size))
        assertThrows(TodoBackup.Failure::class.java) { TodoBackup.read(bytes.inputStream(), bytes.size - 1) }
        val result = """{"applied":false,"todos":11,"journals":1,"list_colors":2,"skipped":4}""".toByteArray()
        assertTrue(TodoBackup.summary(result, false).contains("할 일 11건"))
        assertThrows(IllegalArgumentException::class.java) { TodoBackup.summary(result, true) }
    }
}
