package com.jungur1.todobriefing.sync

import android.content.Context
import android.net.Uri
import com.jungur1.todobriefing.BuildConfig
import com.jungur1.todobriefing.model.BriefingAuthMode
import com.jungur1.todobriefing.model.BriefingSyncErrorKind
import com.jungur1.todobriefing.model.ParsedBriefing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

sealed class BriefingSyncOutcome {
    data class Success(val briefing: ParsedBriefing) : BriefingSyncOutcome()
    data class Error(
        val message: String,
        val kind: BriefingSyncErrorKind = BriefingSyncErrorKind.TRANSIENT
    ) : BriefingSyncOutcome()
}

/**
 * 뮤이 아침 브리핑 데이터를 안전하게 가져오는 클라이언트.
 * - HTTPS API(예: myui-status Worker): HTTPS 전용, 선택적 Bearer / Cloudflare Access Service Token 헤더 지원
 * - Google Drive / 로컬 파일(Android SAF): OAuth 키·토큰 없이 기기 파일 선택기로 .json / .md 읽기
 */
object MyuiBriefingSyncClient {

    private const val MAX_PAYLOAD_BYTES = 512 * 1024 // 512 KB

    suspend fun fetchFromHttpsApi(
        url: String,
        authMode: BriefingAuthMode,
        bearerToken: String,
        cfClientId: String,
        cfClientSecret: String,
        nowMillis: Long = System.currentTimeMillis()
    ): BriefingSyncOutcome = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("https://", ignoreCase = true)) {
            return@withContext BriefingSyncOutcome.Error(
                "보안을 위해 https:// 주소만 허용됩니다.",
                BriefingSyncErrorKind.CONFIG
            )
        }

        val parsedUrl = runCatching { URL(cleanUrl) }.getOrNull()
            ?: return@withContext BriefingSyncOutcome.Error("올바른 URL 형식이 아닙니다.", BriefingSyncErrorKind.CONFIG)

        runCatching {
            val conn = (parsedUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = 10_000
                readTimeout = 12_000
                setRequestProperty("Accept", "application/json, text/markdown, text/plain;q=0.9")
                setRequestProperty("User-Agent", "TodoBriefing/${BuildConfig.VERSION_NAME}")
                when (authMode) {
                    BriefingAuthMode.NONE -> Unit
                    BriefingAuthMode.BEARER_TOKEN -> {
                        if (bearerToken.isNotBlank()) {
                            setRequestProperty("Authorization", "Bearer ${bearerToken.trim()}")
                        }
                    }
                    BriefingAuthMode.CF_ACCESS_SERVICE_TOKEN -> {
                        if (cfClientId.isNotBlank()) {
                            setRequestProperty("CF-Access-Client-Id", cfClientId.trim())
                        }
                        if (cfClientSecret.isNotBlank()) {
                            setRequestProperty("CF-Access-Client-Secret", cfClientSecret.trim())
                        }
                    }
                }
            }

            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location").orEmpty()
                    return@withContext if (location.contains("cloudflareaccess.com", ignoreCase = true)) {
                        BriefingSyncOutcome.Error(
                            "Cloudflare Access 인증이 필요합니다. CF Access Service Token을 입력하거나 Drive 파일 연동을 사용해 주세요.",
                            BriefingSyncErrorKind.AUTH
                        )
                    } else {
                        BriefingSyncOutcome.Error(
                            "리다이렉트(HTTP $code)가 발생했습니다. 최종 브리핑 API 주소를 확인해 주세요.",
                            BriefingSyncErrorKind.CONFIG
                        )
                    }
                }
                if (code == HttpURLConnection.HTTP_UNAUTHORIZED || code == HttpURLConnection.HTTP_FORBIDDEN) {
                    return@withContext BriefingSyncOutcome.Error(
                        "인증 실패 (HTTP $code). 토큰을 확인해 주세요.",
                        BriefingSyncErrorKind.AUTH
                    )
                }
                if (code !in 200..299) {
                    return@withContext BriefingSyncOutcome.Error(
                        "브리핑 서버 오류 (HTTP $code)",
                        classifyHttpStatus(code)
                    )
                }

                val contentType = conn.contentType.orEmpty().lowercase()
                val body = readBoundedUtf8(conn.inputStream)
                if (contentType.contains("text/html") || body.trimStart().startsWith("<!DOCTYPE html", ignoreCase = true)) {
                    return@withContext BriefingSyncOutcome.Error(
                        "로그인 HTML 페이지가 반환되었습니다. 인증 토큰을 확인하거나 Drive 파일 연동을 사용해 주세요.",
                        BriefingSyncErrorKind.AUTH
                    )
                }

                BriefingFeedParser.parse(body, nowMillis).fold(
                    onSuccess = { BriefingSyncOutcome.Success(it) },
                    onFailure = { BriefingSyncOutcome.Error(it.message ?: "브리핑 형식 해석 실패", BriefingSyncErrorKind.FORMAT) }
                )
            } finally {
                conn.disconnect()
            }
        }.getOrElse { ex ->
            BriefingSyncOutcome.Error("브리핑 동기화 실패: ${ex.javaClass.simpleName}", classifyException(ex))
        }
    }

    suspend fun importFromDocumentUri(
        context: Context,
        uri: Uri,
        nowMillis: Long = System.currentTimeMillis(),
        newlySelected: Boolean = false
    ): BriefingSyncOutcome = withContext(Dispatchers.IO) {
        if (uri.scheme != "content" || uri.authority.isNullOrBlank()) {
            return@withContext BriefingSyncOutcome.Error("파일 선택기에서 브리핑 파일을 다시 선택해 주세요.", BriefingSyncErrorKind.CONFIG)
        }
        val resolver = context.contentResolver
        readDocument(nowMillis, open = { resolver.openInputStream(uri) }, retain = {
            if (newlySelected) {
                fun retained() = resolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }
                if (!retained()) resolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (!retained()) throw SecurityException()
            }
        })
    }

    internal fun readDocument(now: Long, open: () -> java.io.InputStream?, retain: () -> Unit): BriefingSyncOutcome {
        var saving = false
        return try {
            val body = open()?.use { readBoundedUtf8(it) }
                ?: return BriefingSyncOutcome.Error("파일을 열 수 없습니다. 잠시 후 다시 시도하세요.", BriefingSyncErrorKind.TRANSIENT)
            val parsed = BriefingFeedParser.parse(body, now).getOrElse {
                return BriefingSyncOutcome.Error(it.message ?: "브리핑 파일 해석 실패", BriefingSyncErrorKind.FORMAT)
            }
            saving = true
            retain()
            BriefingSyncOutcome.Success(parsed)
        } catch (ex: kotlinx.coroutines.CancellationException) {
            throw ex
        } catch (ex: Exception) {
            val message = when {
                saving -> "읽기 권한을 저장할 수 없습니다. Drive에서 원본을 다시 선택하거나 기기에 저장한 파일을 선택하세요."
                ex is SecurityException -> "파일 읽기 권한이 없습니다. Drive 계정과 공유 권한을 확인하고 파일을 다시 선택하세요."
                ex is java.io.FileNotFoundException -> "파일을 찾을 수 없습니다. Drive에서 현재 파일을 다시 선택하세요."
                ex is java.io.IOException -> "파일을 읽지 못했습니다. 연결 상태를 확인하고 다시 시도하세요."
                else -> "파일을 읽지 못했습니다. 파일 형식과 크기(최대 512KB)를 확인하세요."
            }
            BriefingSyncOutcome.Error(message, if (saving) BriefingSyncErrorKind.CONFIG else classifyException(ex))
        }
    }

    /** 2xx·401·403 밖의 HTTP 상태. 408·429·5xx는 잠시 뒤 재시도, 나머지 4xx(404 등)는 주소 설정 문제. */
    internal fun classifyHttpStatus(code: Int): BriefingSyncErrorKind = when {
        code == 408 || code == 429 || code >= 500 -> BriefingSyncErrorKind.TRANSIENT
        else -> BriefingSyncErrorKind.CONFIG
    }

    /**
     * 예외 분류. 파일이 사라졌거나 접근 권한을 잃은 경우는 다시 선택해야 하므로 CONFIG,
     * 네트워크 끊김·시간 초과 같은 입출력 오류는 TRANSIENT, 크기 초과 등 나머지는 FORMAT.
     */
    internal fun classifyException(ex: Throwable): BriefingSyncErrorKind = when (ex) {
        is SecurityException, is java.io.FileNotFoundException -> BriefingSyncErrorKind.CONFIG
        is java.io.IOException -> BriefingSyncErrorKind.TRANSIENT
        else -> BriefingSyncErrorKind.FORMAT
    }

    private fun readBoundedUtf8(stream: java.io.InputStream): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val read = stream.read(buffer)
            if (read <= 0) break
            total += read
            if (total > MAX_PAYLOAD_BYTES) {
                error("브리핑 크기가 허용 한도(512KB)를 초과했습니다.")
            }
            out.write(buffer, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }
}
