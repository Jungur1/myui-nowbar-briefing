package com.jungur1.todobriefing.updater

import android.content.Context
import com.jungur1.todobriefing.domain.BriefingEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseName: String,
    val releaseNotes: String,
    val isNewerAvailable: Boolean,
    val asset: UpdateAsset? = null
)

sealed class UpdateCheckOutcome {
    data class Success(val release: ReleaseInfo) : UpdateCheckOutcome()
    data class NoReleaseYet(val message: String) : UpdateCheckOutcome()
    data class Error(val message: String) : UpdateCheckOutcome()
}

object GitHubReleaseUpdater {

    suspend fun checkLatestRelease(
        context: Context,
        repo: String,
        currentVersion: String,
        manual: Boolean = false,
        connect: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection }
    ): UpdateCheckOutcome = withContext(Dispatchers.IO) {
        val normalizedRepo = repo.trim().removePrefix("https://github.com/").trim('/')
        if (normalizedRepo != com.jungur1.todobriefing.model.BriefingSettings.DEFAULT_GITHUB_REPO) {
            return@withContext UpdateCheckOutcome.Error("업데이트 서버 설정이 올바르지 않습니다.")
        }

        val apiUrl = "https://api.github.com/repos/$normalizedRepo/releases/latest"
        runCatching {
            val store = ReleaseStore(context)
            val token = runCatching { store.token() }.getOrElse {
                return@withContext UpdateCheckOutcome.Error("저장된 토큰을 다시 입력하거나 인증을 해제해 주세요.")
            }
            val cache = context.getSharedPreferences("github_update", Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            val cached = if (manual) null else cache.getString(apiUrl, null)
            val retry = cache.getLong("retry", 0)
            if (retry > now) {
                return@withContext UpdateCheckOutcome.Error("GitHub 요청 제한으로 약 ${(retry - now) / 60000 + 1}분 후 다시 확인해 주세요.")
            }
            val fresh = cached != null && isFresh(now, cache.getLong("checked", 0))
            val conn = connect(URL(apiUrl)).apply {
                instanceFollowRedirects = false
                useCaches = false
                if (manual) setRequestProperty("Cache-Control", "no-cache")
                if (token != null) setRequestProperty("Authorization", "Bearer $token")
                if (!fresh && cached != null) cache.getString("etag", null)?.let { setRequestProperty("If-None-Match", it) }
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 12_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "TodoBriefing/$currentVersion")
            }

            try {
                val code = if (fresh) 304 else conn.responseCode
                if (code == 401) return@withContext UpdateCheckOutcome.Error("GitHub 토큰을 확인하거나 인증을 해제해 주세요.")
                if (code == 429 || code == 403) {
                    val seconds = conn.getHeaderField("Retry-After")?.toLongOrNull()
                    val reset = conn.getHeaderField("X-RateLimit-Reset")?.toLongOrNull()
                    val until = retryTime(now, seconds, reset, conn.getHeaderField("X-RateLimit-Remaining"))
                    cache.edit().putLong("retry", until.coerceAtLeast(now + 1000)).apply()
                    return@withContext UpdateCheckOutcome.Error("GitHub 요청 제한 또는 권한 오류입니다. 잠시 후 다시 확인해 주세요.")
                }
                if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                    return@withContext UpdateCheckOutcome.NoReleaseYet(
                        "아직 게시된 업데이트가 없습니다."
                    )
                }
                if (code != 304 && code !in 200..299) {
                    return@withContext UpdateCheckOutcome.Error(
                        "업데이트 서버 오류 (HTTP $code)"
                    )
                }

                val body = if (code == 304) requireNotNull(cached) else conn.inputStream.use {
                    val bytes = it.readNBytes(524289)
                    require(bytes.size <= 524288)
                    String(bytes, Charsets.UTF_8)
                }
                val json = JSONObject(body)
                val tagName = json.optString("tag_name").trim()
                require(isPublishedVersion(tagName) && !json.optBoolean("draft") && !json.optBoolean("prerelease"))
                if (!fresh) {
                    val edit = cache.edit().putLong("checked", now)
                    if (code != 304) edit.putString(apiUrl, body).putString("etag", conn.getHeaderField("ETag"))
                    edit.apply()
                }
                val cleanVersion = tagName.removePrefix("v").removePrefix("V")
                val releaseName = json.optString("name").ifBlank { tagName }
                val notes = json.optString("body").trim()
                val isNewer = BriefingEngine.compareSemVer(cleanVersion, currentVersion) > 0
                UpdateCheckOutcome.Success(
                    ReleaseInfo(
                        tagName = tagName,
                        versionName = cleanVersion,
                        releaseName = releaseName,
                        releaseNotes = notes,
                        isNewerAvailable = isNewer,
                        asset = findUpdateAsset(json, tagName)
                    )
                )
            } finally {
                conn.disconnect()
            }
        }.getOrElse {
            UpdateCheckOutcome.Error("업데이트 확인 실패. 네트워크와 인증 설정을 확인해 주세요.")
        }
    }

}

internal fun isPublishedVersion(tag: String): Boolean =
    tag.matches(Regex("[vV]?[0-9]{1,8}[.][0-9]{1,8}[.][0-9]{1,8}"))

internal fun isFresh(now: Long, checked: Long) = now - checked in 0L until 300_000L

internal fun retryTime(now: Long, seconds: Long?, reset: Long?, remaining: String?) = when {
    seconds != null -> now + seconds * 1000
    remaining == "0" && reset != null -> reset * 1000
    else -> now + 60_000
}
