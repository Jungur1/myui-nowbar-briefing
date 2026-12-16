package com.jungur1.todobriefing.sync

import com.jungur1.todobriefing.model.BriefingSyncErrorKind
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncErrorClassificationTest {
    @Test
    fun httpStatusRetriesOnlyTemporaryFailures() {
        assertEquals(BriefingSyncErrorKind.TRANSIENT, MyuiBriefingSyncClient.classifyHttpStatus(503))
        assertEquals(BriefingSyncErrorKind.TRANSIENT, MyuiBriefingSyncClient.classifyHttpStatus(500))
        assertEquals(BriefingSyncErrorKind.TRANSIENT, MyuiBriefingSyncClient.classifyHttpStatus(429))
        assertEquals(BriefingSyncErrorKind.TRANSIENT, MyuiBriefingSyncClient.classifyHttpStatus(408))
        assertEquals(BriefingSyncErrorKind.CONFIG, MyuiBriefingSyncClient.classifyHttpStatus(404))
    }

    @Test
    fun exceptionsSplitOfflineFromBrokenSetup() {
        assertEquals(BriefingSyncErrorKind.TRANSIENT, MyuiBriefingSyncClient.classifyException(java.net.UnknownHostException("x")))
        assertEquals(BriefingSyncErrorKind.TRANSIENT, MyuiBriefingSyncClient.classifyException(java.net.SocketTimeoutException("x")))
        assertEquals(BriefingSyncErrorKind.CONFIG, MyuiBriefingSyncClient.classifyException(java.io.FileNotFoundException("x")))
        assertEquals(BriefingSyncErrorKind.CONFIG, MyuiBriefingSyncClient.classifyException(SecurityException("x")))
        assertEquals(BriefingSyncErrorKind.FORMAT, MyuiBriefingSyncClient.classifyException(IllegalStateException("too big")))
    }
}
