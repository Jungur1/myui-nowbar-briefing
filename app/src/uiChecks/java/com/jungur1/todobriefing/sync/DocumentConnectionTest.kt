package com.jungur1.todobriefing.sync

import android.net.Uri
import com.jungur1.todobriefing.data.BriefingStore
import com.jungur1.todobriefing.model.BriefingSyncErrorKind
import com.jungur1.todobriefing.model.BriefingSyncSourceMode
import com.jungur1.todobriefing.scheduler.BriefingScheduler
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DocumentConnectionTest {
    @Test fun retainReadOnlyAndProtectPreviousConnectionOnFailure() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val store = BriefingStore(app)
        val resolver = app.contentResolver
        val good = Uri.parse("content://test.provider/document/first")
        val bad = Uri.parse("content://test.provider/document/second")
        val fake = shadowOf(resolver)
        fake.registerInputStreamSupplier(good) { """{"title":"오늘","lines":["테스트"]}""".byteInputStream() }
        fake.registerInputStreamSupplier(bad) { "".byteInputStream() }
        assertTrue(BriefingScheduler.connectDocument(app, good, "briefing.json") is BriefingSyncOutcome.Success)
        val grant = resolver.persistedUriPermissions.single { it.uri == good }
        assertTrue(grant.isReadPermission)
        assertFalse(grant.isWritePermission)
        assertTrue(BriefingScheduler.syncExternalBriefing(app) is BriefingSyncOutcome.Success)
        val previous = store.getState().settings
        assertEquals(BriefingSyncSourceMode.DOCUMENT_FILE, previous.syncSourceMode)
        assertEquals(good.toString(), previous.syncDocumentUri)
        assertTrue(previous.lastBriefingSyncAt > 0L)
        assertTrue(BriefingScheduler.connectDocument(app, bad, "wrong.json") is BriefingSyncOutcome.Error)
        assertFalse(resolver.persistedUriPermissions.any { it.uri == bad })
        assertEquals(previous, store.getState().settings)
        fake.registerInputStreamSupplier(good) { throw SecurityException("provider denied read") }
        val failure = BriefingScheduler.syncExternalBriefing(app) as BriefingSyncOutcome.Error
        assertEquals(BriefingSyncErrorKind.CONFIG, failure.kind)
        val after = store.getState().settings
        assertEquals(previous.lastBriefingSyncAt, after.lastBriefingSyncAt)
        assertEquals(previous.syncDocumentUri, after.syncDocumentUri)
        assertTrue(after.lastBriefingSyncStatus.contains("다시 선택"))
        fake.registerInputStreamSupplier(good) { """{"title":"복구","lines":["다시 읽기"]}""".byteInputStream() }
        assertTrue(BriefingScheduler.connectDocument(app, good, "briefing.json") is BriefingSyncOutcome.Success)
        assertNull(store.getState().settings.lastBriefingSyncErrorKind)
    }
}
