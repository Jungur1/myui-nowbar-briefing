package com.jungur1.todobriefing.updater

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.jungur1.todobriefing.domain.BriefingEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class ReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseName: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val apkAssetName: String?,
    val apkDownloadUrl: String?,
    val apkSizeBytes: Long,
    val expectedSha256: String?,
    val isNewerAvailable: Boolean
)

sealed class UpdateCheckOutcome {
    data class Success(val release: ReleaseInfo) : UpdateCheckOutcome()
    data class NoReleaseYet(val message: String) : UpdateCheckOutcome()
    data class Error(val message: String) : UpdateCheckOutcome()
}

sealed class InstallLaunchOutcome {
    data object Launched : InstallLaunchOutcome()
    data object NeedsInstallPermission : InstallLaunchOutcome()
    data class Error(val message: String) : InstallLaunchOutcome()
}

object GitHubReleaseUpdater {

    suspend fun checkLatestRelease(
        repo: String,
        currentVersion: String
    ): UpdateCheckOutcome = withContext(Dispatchers.IO) {
        val normalizedRepo = repo.trim().removePrefix("https://github.com/").trim('/')
        if (!normalizedRepo.contains("/")) {
            return@withContext UpdateCheckOutcome.Error("업데이트 서버 설정이 올바르지 않습니다.")
        }

        val apiUrl = "https://api.github.com/repos/$normalizedRepo/releases/latest"
        runCatching {
            val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 12_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "TodoBriefing/$currentVersion")
            }

            try {
                val code = conn.responseCode
                if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                    return@withContext UpdateCheckOutcome.NoReleaseYet(
                        "아직 게시된 업데이트가 없습니다."
                    )
                }
                if (code !in 200..299) {
                    return@withContext UpdateCheckOutcome.Error(
                        "업데이트 서버 오류 (HTTP $code)"
                    )
                }

                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                val tagName = json.optString("tag_name").trim()
                val cleanVersion = tagName.removePrefix("v").removePrefix("V")
                val releaseName = json.optString("name").ifBlank { tagName }
                val notes = json.optString("body").trim()
                val htmlUrl = json.optString("html_url").trim()

                val assets = json.optJSONArray("assets")
                var apkName: String? = null
                var apkUrl: String? = null
                var apkSize = 0L
                var expectedSha256: String? = null

                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkName = name
                            apkUrl = asset.optString("browser_download_url")
                            apkSize = asset.optLong("size", 0L)
                            val digest = asset.optString("digest").trim()
                            if (digest.startsWith("sha256:", ignoreCase = true)) {
                                expectedSha256 = digest.substringAfter(":").trim().lowercase()
                            }
                            break
                        }
                    }
                }

                val isNewer = BriefingEngine.compareSemVer(cleanVersion, currentVersion) > 0
                UpdateCheckOutcome.Success(
                    ReleaseInfo(
                        tagName = tagName,
                        versionName = cleanVersion,
                        releaseName = releaseName,
                        releaseNotes = notes,
                        htmlUrl = htmlUrl,
                        apkAssetName = apkName,
                        apkDownloadUrl = apkUrl,
                        apkSizeBytes = apkSize,
                        expectedSha256 = expectedSha256,
                        isNewerAvailable = isNewer
                    )
                )
            } finally {
                conn.disconnect()
            }
        }.getOrElse { ex ->
            val rawMsg = ex.localizedMessage.orEmpty()
            val safeMsg = if (rawMsg.isBlank() ||
                rawMsg.contains("github", ignoreCase = true) ||
                rawMsg.contains("http", ignoreCase = true) ||
                rawMsg.contains(normalizedRepo, ignoreCase = true)
            ) {
                "네트워크 연결을 확인해 주세요."
            } else {
                rawMsg
            }
            UpdateCheckOutcome.Error("업데이트 확인 실패: $safeMsg")
        }
    }

    suspend fun downloadApk(
        context: Context,
        release: ReleaseInfo,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val downloadUrl = release.apkDownloadUrl
            ?: return@withContext Result.failure(IllegalStateException("릴리스에 APK 파일이 없습니다."))
        val safeName = (release.apkAssetName ?: "todo-briefing-${release.versionName}.apk")
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")

        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val outFile = File(updatesDir, safeName)

            val conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "TodoBriefing")
            }

            try {
                if (conn.responseCode !in 200..299) {
                    error("APK 다운로드 실패 (HTTP ${conn.responseCode})")
                }
                val totalBytes = conn.contentLengthLong.takeIf { it > 0 } ?: release.apkSizeBytes
                val digest = MessageDigest.getInstance("SHA-256")
                var downloaded = 0L

                conn.inputStream.use { input ->
                    FileOutputStream(outFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0) {
                                onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    }
                }

                val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
                val expected = release.expectedSha256?.lowercase()
                if (!expected.isNullOrBlank() && actualSha256 != expected) {
                    outFile.delete()
                    error("APK SHA-256 무결성 검증 실패 (기대값과 불일치)")
                }
                onProgress(1f)
                outFile
            } finally {
                conn.disconnect()
            }
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): InstallLaunchOutcome {
        if (!context.packageManager.canRequestPackageInstalls()) {
            return InstallLaunchOutcome.NeedsInstallPermission
        }
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            InstallLaunchOutcome.Launched
        }.getOrElse { ex ->
            InstallLaunchOutcome.Error("설치 화면 실행 실패: ${ex.localizedMessage ?: ex.javaClass.simpleName}")
        }
    }
}
