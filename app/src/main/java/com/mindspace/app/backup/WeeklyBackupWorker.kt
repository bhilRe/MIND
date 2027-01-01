package com.mindspace.app.backup

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.android.gms.auth.UserRecoverableAuthException
import com.google.android.gms.auth.api.signin.GoogleSignIn
import java.util.concurrent.TimeUnit as JavaTimeUnit

class WeeklyBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val account = GoogleSignIn.getLastSignedInAccount(applicationContext) ?: return Result.success()
        return try {
            val token = DriveBackup.accessToken(applicationContext, account)
            DriveBackup.backup(applicationContext, token)
            Result.success()
        } catch (_: UserRecoverableAuthException) {
            Result.failure()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}

object BackupSchedule {
    fun enable(context: Context) {
        val request = PeriodicWorkRequestBuilder<WeeklyBackupWorker>(7, JavaTimeUnit.DAYS)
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
