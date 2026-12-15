package com.jungur1.todobriefing.scheduler

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class BriefingRefreshWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return runCatching {
            BriefingScheduler.syncAndPost(applicationContext, forceIfDismissed = false)
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }
}
