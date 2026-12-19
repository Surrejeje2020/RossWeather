package com.rossweather.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.rossweather.RossWeatherApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

object WidgetUpdater {
    private const val WORK = "aggiorna-widget"
    const val INTERVAL_MINUTES = 30L

    suspend fun hasWidgets(context: Context): Boolean {
        val manager = GlanceAppWidgetManager(context)
        return listOf(CurrentWidget::class.java, ReliabilityWidget::class.java, HoursWidget::class.java)
            .any { manager.getGlanceIds(it).isNotEmpty() }
    }

    suspend fun updateAll(context: Context) {
        CurrentWidget().updateAll(context)
        ReliabilityWidget().updateAll(context)
        HoursWidget().updateAll(context)
    }

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(INTERVAL_MINUTES, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
    }
}

/**
 * Ogni 30 minuti: scarica dati nuovi solo se quelli in cache hanno più di 25 minuti (e c'è rete),
 * poi ridisegna i widget, che ricalcolano "ora" e pioggia imminente anche senza rete.
 * La posizione del telefono non viene richiesta in background: si usa l'ultima salvata.
 */
class WidgetRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!WidgetUpdater.hasWidgets(applicationContext)) {
            WidgetUpdater.cancel(applicationContext)
            return Result.success()
        }
        val c = (applicationContext as RossWeatherApp).container
        c.locations.selected.first()?.let { loc ->
            val age = System.currentTimeMillis() - (c.weather.cachedAt(loc.id) ?: 0L)
            if (age > TimeUnit.MINUTES.toMillis(25)) {
                try {
                    c.weather.refresh(loc)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Senza rete restano i dati in cache.
                }
            }
        }
        WidgetUpdater.updateAll(applicationContext)
        return Result.success()
    }
}
