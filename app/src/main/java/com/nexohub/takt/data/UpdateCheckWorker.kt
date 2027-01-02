package com.nexohub.takt.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nexohub.takt.MainActivity
import com.nexohub.takt.R
import java.util.concurrent.TimeUnit

class UpdateCheckWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val check = AppUpdater.checkForUpdate(ctx).getOrNull() ?: return Result.success()

        // Silently download the APK if we haven't downloaded this version yet
        var readyFile = AppUpdater.getReadyApkFile(ctx, check.versionCode)
        if (readyFile == null) {
            val dl = AppUpdater.downloadApk(
                context = ctx,
                apkUrl = check.apkUrl,
                versionCode = check.versionCode,
                onProgress = {}
            )
            readyFile = dl.getOrNull()
        }

        if (readyFile != null && AppUpdater.shouldNotify(ctx, check.versionCode)) {
            showUpdateReadyNotification(ctx, check)
            AppUpdater.markNotified(ctx, check.versionCode)
        }
        return Result.success()
    }

    private fun showUpdateReadyNotification(context: Context, update: RemoteAppUpdate) {
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "App Updates",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Notifications when a new Takt update is downloaded and ready to install"
                }
                nm.createNotificationChannel(channel)
            }

            val isAr = TaktRepository(context).loadState().settings.language == "ar"
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val pi = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val title = if (isAr) {
                "التحديث جاهز للتثبيت (v${update.versionName})"
            } else {
                "Update ready to install (v${update.versionName})"
            }
            val body = update.changelog.ifBlank {
                if (isAr) "اضغط لتثبيت الإصدار الجديد من Takt فوراً" else "Tap to install the new Takt version now"
            }

            val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.takt_logo)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build()

            nm.notify(NOTIFICATION_ID, notif)
        }
    }

    companion object {
        private const val WORK_NAME = "takt_remote_update_check"
        private const val CHANNEL_ID = "takt_updates"
        private const val NOTIFICATION_ID = 9416

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = PeriodicWorkRequestBuilder<UpdateCheckWorker>(6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                req
            )
        }
    }
}
