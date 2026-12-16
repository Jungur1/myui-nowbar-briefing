package com.jungur1.todobriefing.sync

import android.content.Context

/**
 * 브리핑 연동용 인증 토큰을 앱 전용 비공개 저장소(MODE_PRIVATE, allowBackup=false)에만 보관한다.
 * 소스코드·설정 모델·진단 로그에는 토큰 값을 노출하지 않는다.
 */
class BriefingSyncSecretStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun getBearerToken(): String = prefs.getString(KEY_BEARER_TOKEN, "").orEmpty()

    fun getCfAccessClientId(): String = prefs.getString(KEY_CF_CLIENT_ID, "").orEmpty()

    fun getCfAccessClientSecret(): String = prefs.getString(KEY_CF_CLIENT_SECRET, "").orEmpty()

    fun hasAnySecret(): Boolean {
        return getBearerToken().isNotBlank() ||
            getCfAccessClientId().isNotBlank() ||
            getCfAccessClientSecret().isNotBlank()
    }

    fun saveSecrets(
        bearerToken: String,
        cfClientId: String,
        cfClientSecret: String
    ) {
        prefs.edit()
            .putString(KEY_BEARER_TOKEN, bearerToken.trim())
            .putString(KEY_CF_CLIENT_ID, cfClientId.trim())
            .putString(KEY_CF_CLIENT_SECRET, cfClientSecret.trim())
            .apply()
    }

    fun clearSecrets() {
        prefs.edit()
            .remove(KEY_BEARER_TOKEN)
            .remove(KEY_CF_CLIENT_ID)
            .remove(KEY_CF_CLIENT_SECRET)
            .apply()
    }

    /** 전용 투두 서버 토큰(브리핑 피드 토큰과 따로 보관). */
    fun getTodoServerToken(): String = prefs.getString(KEY_TODO_SERVER_TOKEN, "").orEmpty()

    fun saveTodoServerToken(token: String) {
        prefs.edit().putString(KEY_TODO_SERVER_TOKEN, token.trim()).apply()
    }

    fun clearTodoServerToken() {
        prefs.edit().remove(KEY_TODO_SERVER_TOKEN).apply()
    }

    companion object {
        private const val PREFS_NAME = "todo_briefing_sync_secrets"
        private const val KEY_BEARER_TOKEN = "bearer_token"
        private const val KEY_CF_CLIENT_ID = "cf_access_client_id"
        private const val KEY_CF_CLIENT_SECRET = "cf_access_client_secret"
        private const val KEY_TODO_SERVER_TOKEN = "todo_server_token"
    }
}
