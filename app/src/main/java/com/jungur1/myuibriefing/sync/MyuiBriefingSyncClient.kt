package com.jungur1.myuibriefing.sync

import android.content.Context
import android.net.Uri
import com.jungur1.myuibriefing.BuildConfig
import com.jungur1.myuibriefing.model.BriefingAuthMode
import com.jungur1.myuibriefing.model.ParsedBriefing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

sealed class BriefingSyncOutcome {
    data class Success(val briefing: ParsedBriefing) : BriefingSyncOutcome()
    data class Error(val message: String) : BriefingSyncOutcome()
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
                "보안을 위해 https:// 주소만 허용됩니다."
            )
        }

        val parsedUrl = runCatching { URL(cleanUrl) }.getOrNull()
            ?: return@withContext BriefingSyncOutcome.Error("올바른 URL 형식이 아닙니다.")

        runCatching {
            val conn = (parsedUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = 10_000
                readTimeout = 12_000
                setRequestProperty("Accept", "application/json, text/markdown, text/plain;q=0.9")
                setRequestProperty("User-Agent", "MyuiNowBarBriefing/${BuildConfig.VERSION_NAME}")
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
                            "Cloudflare Access 인증이 필요합니다. CF Access Service Token을 입력하거나 Drive 파일 연동을 사용해 주세요."
                        )
                    } else {
                        BriefingSyncOutcome.Error("리다이렉트(HTTP $code)가 발생했습니다. 최종 브리핑 API 주소를 확인해 주세요.")
                    }
                }
                if (code == HttpURLConnection.HTTP_UNAUTHORIZED || code == HttpURLConnection.HTTP_FORBIDDEN) {
                    return@withContext BriefingSyncOutcome.Error(
                        "인증 실패 (HTTP $code). 토큰을 확인해 주세요."
                    )
                }
                if (code !in 200..299) {
                    return@withContext BriefingSyncOutcome.Error("브리핑 서버 오류 (HTTP $code)")
                }

                val contentType = conn.contentType.orEmpty().lowercase()
                val body = readBoundedUtf8(conn.inputStream)
                if (contentType.contains("text/html") || body.trimStart().startsWith("<!DOCTYPE html", ignoreCase = true)) {
                    return@withContext BriefingSyncOutcome.Error(
                        "로그인 HTML 페이지가 반환되었습니다. 인증 토큰을 확인하거나 Drive 파일 연동을 사용해 주세요."
                    )
                }

                BriefingFeedParser.parse(body, nowMillis).fold(
                    onSuccess = { BriefingSyncOutcome.Success(it) },
                    onFailure = { BriefingSyncOutcome.Error(it.message ?: "브리핑 형식 해석 실패") }
                )
            } finally {
                conn.disconnect()
            }
        }.getOrElse { ex ->
            BriefingSyncOutcome.Error("브리핑 동기화 실패: ${ex.javaClass.simpleName}")
        }
    }

    suspend fun importFromDocumentUri(
        context: Context,
        uri: Uri,
        nowMillis: Long = System.currentTimeMillis()
    ): BriefingSyncOutcome = withContext(Dispatchers.IO) {
        runCatching {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return@withContext BriefingSyncOutcome.Error("선택한 파일을 열 수 없습니다. 다시 선택해 주세요.")
            val body = stream.use { readBoundedUtf8(it) }
            BriefingFeedParser.parse(body, nowMillis).fold(
                onSuccess = { BriefingSyncOutcome.Success(it) },
                onFailure = { BriefingSyncOutcome.Error(it.message ?: "브리핑 파일 해석 실패") }
            )
        }.getOrElse { ex ->
            BriefingSyncOutcome.Error("파일 읽기 실패: ${ex.javaClass.simpleName}")
        }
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
