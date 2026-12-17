package com.jungur1.todobriefing.updater

import org.junit.Assert.*
import org.junit.Test

class ReleasePolicyTest {
    @Test fun onlyStableVersionTags() {
        assertTrue(isPublishedVersion("v1.9.2"))
        listOf("v1.2.3-rc1","https://example.org","v1.2.3/../","1.2","v9999999999.0.0").forEach {
            assertFalse(isPublishedVersion(it))
        }
    }
    @Test fun cacheExpiresAtFiveMinutesAndRejectsClockRollback() {
        assertTrue(isFresh(300000, 1))
        assertFalse(isFresh(300001, 1))
        assertFalse(isFresh(1, 2))
    }

    @Test fun retryAfterTakesPriorityOverQuotaReset() {
        assertEquals(31000L, retryTime(1000, 30, 90, "0"))
        assertEquals(90000L, retryTime(1000, null, 90, "0"))
        assertEquals(61000L, retryTime(1000, null, 90, "1"))
    }
}