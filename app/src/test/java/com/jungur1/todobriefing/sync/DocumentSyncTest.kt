package com.jungur1.todobriefing.sync

import com.jungur1.todobriefing.model.BriefingSyncErrorKind
import org.junit.Assert.*
import org.junit.Test
import java.io.FileNotFoundException
import java.io.IOException
import java.util.concurrent.CancellationException

class DocumentSyncTest {
    private val sample = """{"date":"2026-12-16","title":"브리핑","lines":["일정 확인"]}"""
    private fun read(open: () -> java.io.InputStream?, retain: () -> Unit = {}) =
        MyuiBriefingSyncClient.readDocument(1797408000000L, open, retain)

    @Test fun deniedReadDoesNotAttemptToPersist() {
        val failure = read({ throw SecurityException("private URI") }, { fail() }) as BriefingSyncOutcome.Error
        assertEquals(BriefingSyncErrorKind.CONFIG, failure.kind)
        assertTrue(failure.message.contains("다시 선택"))
        assertFalse(failure.message.contains("private URI"))
    }

    @Test fun temporaryGrantCannotBecomeSavedConnection() {
        val failure = read({ sample.byteInputStream() }, { throw SecurityException() }) as BriefingSyncOutcome.Error
        assertEquals(BriefingSyncErrorKind.CONFIG, failure.kind)
        assertTrue(failure.message.contains("저장"))
    }

    @Test fun malformedFileNeverRequestsGrant() {
        assertTrue(read({ "".byteInputStream() }, { fail() }) is BriefingSyncOutcome.Error)
    }

    @Test fun validDocumentRetainsExactlyOnce() {
        var count = 0
        val result = read({ sample.byteInputStream() }) { count++ }
        assertTrue(result is BriefingSyncOutcome.Success)
        assertEquals(1, count)
    }

    @Test fun missingFileAndTemporaryFailureAreDistinct() {
        assertEquals(BriefingSyncErrorKind.CONFIG, (read({ throw FileNotFoundException() }) as BriefingSyncOutcome.Error).kind)
        assertEquals(BriefingSyncErrorKind.TRANSIENT, (read({ throw IOException() }) as BriefingSyncOutcome.Error).kind)
        assertEquals(BriefingSyncErrorKind.TRANSIENT, (read({ null }) as BriefingSyncOutcome.Error).kind)
    }

    @Test(expected = CancellationException::class)
    fun cancellationIsNotAFileError() {
        read({ throw CancellationException() })
    }
}
