package com.rossweather.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.rossweather.MainActivity
import com.rossweather.update.UpdateWorker

/** Canali e invio delle notifiche meteo (gli aggiornamenti dell'app hanno il loro, in UpdateWorker). */
object Notifications {
    const val CHANNEL_RAIN = "pioggia"
    const val CHANNEL_SUMMARY = "riepilogo"
    const val CHANNEL_ALERTS = "allerte"
    const val CHANNEL_RIVERS = "fiumi"

    const val ID_RAIN = 2001
    const val ID_SUMMARY = 2002
    private const val ID_ALERTS_BASE = 2100
    private const val ID_RIVERS_BASE = 2600

    /** Una notifica per stazione: un livello più alto sostituisce quella precedente. */
    fun riverId(stationId: String): Int = ID_RIVERS_BASE + (stationId.toLongOrNull()?.rem(300)?.toInt() ?: 0)

    /** Una notifica di allerta per giorno: un bollettino corretto la sostituisce invece di aggiungerne un'altra. */
    fun alertId(date: String): Int = ID_ALERTS_BASE + (date.replace("-", "").toIntOrNull()?.rem(400) ?: 0)

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(CHANNEL_RAIN, "Rain on the way", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Rain expected within the hour at the selected place"
                },
                NotificationChannel(CHANNEL_SUMMARY, "Morning summary", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "The day's forecast, once in the morning"
                },
                NotificationChannel(CHANNEL_ALERTS, "Official alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Italian Civil Protection weather alerts for the selected place"
                },
                NotificationChannel(CHANNEL_RIVERS, "River levels", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Arpa Piemonte river gauges near the selected place reaching an alert threshold"
                },
            ),
        )
    }

    @android.annotation.SuppressLint("MissingPermission") // controllato da canNotify
    fun post(context: Context, channel: String, id: Int, icon: Int, title: String, text: String) {
        if (!UpdateWorker.canNotify(context)) return
        createChannels(context)
        val open = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(context, id, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(icon)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(id, notification)
    }
}
