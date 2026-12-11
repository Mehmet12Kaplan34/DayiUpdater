package tr.dayi.updater

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

class UpdateWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            val outdated = mutableListOf<String>()
            for (app in ReleaseHelper.apps) {
                val release = ReleaseHelper.fetchLatestRelease(app)
                if (ReleaseHelper.needsUpdate(applicationContext, app, release)) {
                    outdated.add("${app.title} ${release.versionName}")
                }
            }
            if (outdated.isNotEmpty()) {
                showNotification(outdated.joinToString(", "))
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    private fun showNotification(appsText: String) {
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "dayi_updates"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                applicationContext.getString(R.string.notif_channel),
                NotificationManager.IMPORTANCE_DEFAULT
            )
            nm.createNotificationChannel(channel)
        }

        val intent = Intent(applicationContext, MainActivity::class.java)
        val pi = PendingIntent.getActivity(
            applicationContext, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(applicationContext.getString(R.string.notif_title))
            .setContentText(
                applicationContext.getString(R.string.notif_body, appsText)
            )
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()

        nm.notify(1001, notif)
    }

    companion object {
        private const val WORK_NAME = "dayi_update_check"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<UpdateWorker>(24, TimeUnit.HOURS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }

        fun isEnabled(context: Context): Boolean {
            return context.getSharedPreferences("dayi_prefs", Context.MODE_PRIVATE)
                .getBoolean("bg_check", false)
        }

        fun setEnabled(context: Context, enabled: Boolean) {
            context.getSharedPreferences("dayi_prefs", Context.MODE_PRIVATE)
                .edit().putBoolean("bg_check", enabled).apply()
            if (enabled) schedule(context) else cancel(context)
        }
    }
}
