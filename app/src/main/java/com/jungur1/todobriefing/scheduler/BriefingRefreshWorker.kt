package com.jungur1.todobriefing.scheduler

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.jungur1.todobriefing.model.BriefingSyncErrorKind
import com.jungur1.todobriefing.sync.BriefingSyncOutcome

class BriefingRefreshWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val outcome = runCatching {
            if (inputData.getBoolean("todoOnly", false)) {
                BriefingScheduler.syncAndPost(applicationContext, includeExternalSync = false)
                null
            } else BriefingScheduler.refreshInBackground(applicationContext)
        }.getOrElse {
            return retryOrGiveUp()
        }
        // 일시 오류(오프라인·시간 초과·5xx)만 백오프 재시도한다.
        // 인증·설정·형식 오류는 다시 해도 같으므로 기록만 하고(화면에 표시) 다음 주기를 기다린다.
        return if (outcome is BriefingSyncOutcome.Error && outcome.kind == BriefingSyncErrorKind.TRANSIENT) {
            retryOrGiveUp()
        } else {
            Result.success()
        }
    }

    private fun retryOrGiveUp(): Result =
        if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.success()

    companion object {
        /** 15분 주기 안에서 백오프(30초→1분→2분) 재시도 횟수 */
        const val MAX_RETRIES = 3
    }
}
