package com.jungur1.todobriefing.updater

import com.jungur1.todobriefing.model.BriefingSettings
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.net.HttpURLConnection
import java.net.URL

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ManualUpdateTest {
    @Test fun manualRefreshIgnoresFreshCacheAndEtag() = runBlocking {
        val ctx = RuntimeEnvironment.getApplication()
        val repo = BriefingSettings.DEFAULT_GITHUB_REPO
        val api = "https://api.github.com/repos/$repo/releases/latest"
        val prefs = ctx.getSharedPreferences("github_update", 0)
        prefs.edit().clear().putString(api, """{"tag_name":"v1.0.0"}""").putString("etag", "old")
            .putLong("checked", System.currentTimeMillis()).commit()
        var requests = 0
        val fake = object : HttpURLConnection(URL(api)) {
            override fun connect() {}
            override fun disconnect() {}
            override fun usingProxy() = false
            override fun getResponseCode(): Int { requests++; return 200 }
            override fun getInputStream() = """{"tag_name":"v2.0.0"}""".byteInputStream()
            override fun getHeaderField(name: String?) = "new"
        }
        suspend fun check(manual: Boolean) =
            (GitHubReleaseUpdater.checkLatestRelease(ctx, repo, "1.0.0", manual) { fake } as UpdateCheckOutcome.Success).release
        assertFalse(check(false).isNewerAvailable)
        assertEquals(0, requests)
        assertTrue(check(true).isNewerAvailable)
        assertEquals(1, requests)
        assertNull(fake.getRequestProperty("If-None-Match"))
        assertEquals("no-cache", fake.getRequestProperty("Cache-Control"))
        assertFalse(fake.useCaches)
        assertTrue(check(false).isNewerAvailable)
        assertEquals(1, requests)
    }
}
