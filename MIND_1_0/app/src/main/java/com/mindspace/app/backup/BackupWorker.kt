package com.mindspace.app.backup

import android.content.Context
import androidx.work.*
import java.util.concurrent.TimeUnit

/**
 * Weekly scheduling is wired here. Drive upload is intentionally gated until the
 * user configures OAuth in Google Cloud and the app receives a valid Drive token.
 * This worker never pretends an upload succeeded.
 */
class WeeklyBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences("mind_settings", Context.MODE_PRIVATE)
        val token = prefs.getString("drive_access_token", null)
        if (token.isNullOrBlank()) {
            // Keep the schedule alive; Settings UI must prompt the user to connect Drive.
            return Result.success(workDataOf("status" to "drive_not_connected"))
        }
        // TODO: Add Drive API upload/list/delete once OAuth is configured.
        return Result.failure(workDataOf("status" to "drive_upload_not_configured"))
    }
}

object BackupSchedule {
    fun enable(context: Context) {
        val request = PeriodicWorkRequestBuilder<WeeklyBackupWorker>(7, TimeUnit.DAYS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "mind_weekly_drive_backup",
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }
}
