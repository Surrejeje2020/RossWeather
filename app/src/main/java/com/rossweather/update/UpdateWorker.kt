package com.rossweather.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.rossweather.MainActivity
import com.rossweather.R
import com.rossweather.RossWeatherApp
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/** Controllo una volta al giorno, solo con rete; notifica una sola volta per versione. */
class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as RossWeatherApp).container
        val info = try {
            container.updates.check()
        } catch (e: UpdateException) {
            return if (e.kind == UpdateError.NETWORK) Result.retry() else Result.success()
        } ?: return Result.success()
        val notified = container.settings.updateNotified.first() ?: 0
        if (info.versionCode > notified && canNotify(applicationContext)) {
            notify(applicationContext, info)
            container.settings.setUpdateNotified(info.versionCode)
        }
        return Result.success()
    }

    companion object {
        private const val WORK = "controllo-aggiornamenti"
        private const val CHANNEL = "aggiornamenti"
        private const val NOTIFICATION_ID = 1001

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<UpdateWorker>(24, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun canNotify(context: Context): Boolean =
            (Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
                NotificationManagerCompat.from(context).areNotificationsEnabled()

        @android.annotation.SuppressLint("MissingPermission") // controllato da canNotify
        private fun notify(context: Context, info: UpdateInfo) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Aggiornamenti dell'app", NotificationManager.IMPORTANCE_DEFAULT),
            )
            val open = Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_MORE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val pending = PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val notification = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_update)
                .setContentTitle("RossWeather ${info.versionName} disponibile")
                .setContentText(info.notes.lineSequence().firstOrNull { it.isNotBlank() }?.trimStart('-', '*', ' ') ?: "Tocca per aggiornare")
                .setContentIntent(pending)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }
    }
}
