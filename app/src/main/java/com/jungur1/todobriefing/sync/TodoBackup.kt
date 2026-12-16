package com.jungur1.todobriefing.sync

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

internal object TodoBackup {
    const val MAX_BYTES = 16 * 1024 * 1024

    class Failure(val reason: String) : Exception(reason)

    fun read(input: InputStream, limit: Int = MAX_BYTES): ByteArray {
        val result = ByteArrayOutputStream()
        val buffer = ByteArray(16384)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (count > limit - result.size()) throw Failure("백업 파일은 최대 16 MiB까지 지원합니다.")
            result.write(buffer, 0, count)
        }
        return result.toByteArray()
    }

    // Check the original bytes locally before uploading a user-selected file or saving a response.
    fun verify(bytes: ByteArray, token: String) {
        val raw = bytes.decodeToString(throwOnInvalidSequence = true)
        val prefix = "{\"data\":"
        val marker = ",\"sha256\":\""
        val end = raw.lastIndexOf(marker)
        if (!raw.startsWith(prefix + "{\"format\":\"todo-briefing/v1\",") ||
            end <= prefix.length || !raw.endsWith("\"}") || raw.length != end + marker.length + 66 ||
            token.isBlank() || raw.contains(token)
        ) throw Failure("투두브리핑 백업 파일을 확인해 주세요.")
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(raw.substring(prefix.length, end).toByteArray())
            .joinToString("") { "%02x".format(it) }
        if (!raw.regionMatches(end + marker.length, digest, 0, digest.length)) {
            throw Failure("백업이 손상되어 중단했습니다.")
        }
    }

    fun request(base: String, token: String, file: ByteArray? = null, apply: Boolean = false,
                day: java.time.LocalDate? = null): ByteArray {
        val server = URL(TodoServerClient.normalizeBaseUrl(base))
        require(server.protocol == "https" && server.host.isNotBlank() && server.userInfo == null &&
            server.query == null && server.ref == null && token.isNotBlank())
        val suffix = when {
            file != null -> if (apply) "?mode=import" else "?mode=preview"
            day != null -> "?day=$day"
            else -> ""
        }
        val connection = URL("$server/api/backup$suffix").openConnection() as HttpsURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.connectTimeout = 10000
            connection.readTimeout = 60000
            connection.setRequestProperty("Authorization", "Bearer $token")
            if (file != null) {
                verify(file, token)
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setFixedLengthStreamingMode(file.size)
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(file) }
            }
            when (val status = connection.responseCode) {
                200 -> Unit
                401, 403 -> throw Failure("저장된 앱 토큰과 권한을 확인해 주세요.")
                404 -> throw Failure(if (day == null) "서버의 백업 기능을 사용할 수 없습니다." else "선택한 날짜의 자동 백업이 없습니다.")
                409 -> throw Failure("서버 데이터베이스를 먼저 업데이트해 주세요.")
                413 -> throw Failure("서버가 지원하는 백업 크기를 초과했습니다.")
                422 -> throw Failure("비밀값으로 보이는 내용이 있어 중단했습니다.")
                else -> throw Failure("백업 처리 실패 (HTTP $status)")
            }
            val result = connection.inputStream.use { read(it, if (file == null) MAX_BYTES else 4096) }
            if (file == null) verify(result, token)
            return result
        } finally {
            connection.disconnect()
        }
    }

    fun summary(response: ByteArray, applied: Boolean): String {
        val obj = JSONObject(response.decodeToString())
        require(obj.getBoolean("applied") == applied)
        return "할 일 ${obj.getInt("todos")}건 · 목록 색상 ${obj.getInt("list_colors")}건 · 일기 ${obj.getInt("journals")}건\n" +
            "기존 항목 ${obj.getInt("skipped")}건 제외"
    }
}
