package com.rossweather.notify

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.rossweather.R
import com.rossweather.RossWeatherApp
import com.rossweather.alerts.AlertsText
import com.rossweather.alerts.Bulletin
import com.rossweather.data.local.NotificationSettings
import com.rossweather.ui.common.nowAt
import com.rossweather.ui.rivers.RiversPresenter
import com.rossweather.weather.WeatherCodes
import com.rossweather.widget.weatherIcon
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/** Avvia o ferma i controlli in base alle impostazioni. */
object NotificationScheduler {
    private const val RAIN_WORK = "controllo-pioggia"
    private const val ALERTS_WORK = "controllo-allerte"
    private const val ALERTS_NOW_WORK = "controllo-allerte-subito"
    private const val SUMMARY_WORK = "riepilogo-mattutino"
    private const val RIVERS_WORK = "controllo-fiumi"

    /** [firstRun]: all'avvio dell'app si tiene ciò che è già in coda; dopo un cambio si ripianifica. */
    fun apply(context: Context, s: NotificationSettings, firstRun: Boolean) {
        val wm = WorkManager.getInstance(context)
        if (s.rain) {
            val request = PeriodicWorkRequestBuilder<RainWorker>(30, TimeUnit.MINUTES).build()
            wm.enqueueUniquePeriodicWork(RAIN_WORK, ExistingPeriodicWorkPolicy.KEEP, request)
        } else {
            wm.cancelUniqueWork(RAIN_WORK)
        }
        if (s.alerts) {
            val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            val request = PeriodicWorkRequestBuilder<AlertsWorker>(3, TimeUnit.HOURS).setConstraints(network).build()
            wm.enqueueUniquePeriodicWork(ALERTS_WORK, ExistingPeriodicWorkPolicy.KEEP, request)
            // Subito, così la schermata Oggi ha il bollettino senza aspettare il primo giro.
            wm.enqueueUniqueWork(ALERTS_NOW_WORK, ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<AlertsWorker>().setConstraints(network).build())
        } else {
            wm.cancelUniqueWork(ALERTS_WORK)
        }
        if (s.rivers) {
            val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            val request = PeriodicWorkRequestBuilder<RiversWorker>(1, TimeUnit.HOURS).setConstraints(network).build()
            wm.enqueueUniquePeriodicWork(RIVERS_WORK, ExistingPeriodicWorkPolicy.KEEP, request)
        } else {
            wm.cancelUniqueWork(RIVERS_WORK)
        }
        if (s.summary) {
            scheduleSummary(context, s.summaryMinutes, if (firstRun) ExistingWorkPolicy.KEEP else ExistingWorkPolicy.REPLACE)
        } else {
            wm.cancelUniqueWork(SUMMARY_WORK)
        }
    }

    /** Prossimo riepilogo all'ora scelta (ora del telefono). Dal worker stesso: APPEND_OR_REPLACE, non si cancella da solo. */
    fun scheduleSummary(context: Context, minutes: Int, policy: ExistingWorkPolicy) {
        val delay = delayUntil(LocalDateTime.now(), minutes)
        val request = OneTimeWorkRequestBuilder<MorningSummaryWorker>().setInitialDelay(delay.toMillis(), TimeUnit.MILLISECONDS).build()
        WorkManager.getInstance(context).enqueueUniqueWork(SUMMARY_WORK, policy, request)
    }

    fun delayUntil(now: LocalDateTime, minutes: Int): Duration {
        var next = now.toLocalDate().atTime(LocalTime.of(minutes / 60, minutes % 60))
        if (!next.isAfter(now)) next = next.plusDays(1)
        return Duration.between(now, next)
    }
}

/** Ogni mezz'ora: dati a 15 minuti aggiornati (chiamata leggera) e notifica se la pioggia arriva entro un'ora. */
class RainWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as RossWeatherApp).container
        c.settings.loadUnits()
        if (!c.settings.notifications.first().rain) return Result.success()
        val loc = c.locations.selected.first() ?: return Result.success()
        c.weather.refreshIfStale(loc, TimeUnit.MINUTES.toMillis(25))
        val f = c.weather.observe(loc.id).first() ?: return Result.success()
        val nowMillis = System.currentTimeMillis()
        val notice = RainCheck.check(f, nowAt(f.timezone, f.utcOffsetSeconds), loc.name)
        if (RainCheck.shouldNotify(notice, c.settings.rainNotifiedAt.first(), nowMillis, nowMillis - f.fetchedAtMillis, LocalTime.now())) {
            Notifications.post(applicationContext, Notifications.CHANNEL_RAIN, Notifications.ID_RAIN, R.drawable.ic_w_rain, notice!!.title, notice.text)
            c.settings.setRainNotifiedAt(nowMillis)
        }
        return Result.success()
    }
}

/** All'ora scelta: dati freschi, una notifica col riepilogo della giornata, poi si ripianifica per domani. */
class MorningSummaryWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as RossWeatherApp).container
        c.settings.loadUnits()
        val s = c.settings.notifications.first()
        if (!s.summary) return Result.success()
        try {
            send(c, s)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Un riepilogo saltato non deve fermare quelli dei giorni dopo.
        }
        NotificationScheduler.scheduleSummary(applicationContext, s.summaryMinutes, ExistingWorkPolicy.APPEND_OR_REPLACE)
        return Result.success()
    }

    private suspend fun send(c: com.rossweather.AppContainer, s: NotificationSettings) {
        val now = LocalDateTime.now()
        val target = LocalTime.of(s.summaryMinutes / 60, s.summaryMinutes % 60)
        // Troppo presto (lavoro anticipato) o troppo tardi (telefono in sospensione per ore): niente.
        if (now.toLocalTime().isBefore(target.minusMinutes(15)) || now.toLocalTime().isAfter(target.plusHours(3))) return
        val today = now.toLocalDate().toString()
        if (c.settings.summarySentDate.first() == today) return
        val loc = c.locations.selected.first() ?: return
        c.weather.refreshIfStale(loc, TimeUnit.MINUTES.toMillis(20))
        val f = c.weather.observe(loc.id).first() ?: return
        val locNow = nowAt(f.timezone, f.utcOffsetSeconds)
        val alerts = c.alerts.bulletin.first()?.let { c.alerts.alertsAt(it, loc.latitude, loc.longitude) }
        val summary = MorningSummary.build(f, locNow, loc.name, AlertsText.summaryLine(alerts, locNow.toLocalDate())) ?: return
        val icon = summary.weatherCode?.let { weatherIcon(WeatherCodes.icon(it)) } ?: R.drawable.ic_w_partly_cloudy
        Notifications.post(applicationContext, Notifications.CHANNEL_SUMMARY, Notifications.ID_SUMMARY, icon, summary.title, summary.text)
        c.settings.setSummarySentDate(today)
    }
}

/**
 * Ogni 3 ore (con rete): bollettino della Protezione Civile se ne è uscito uno nuovo, poi una notifica
 * per oggi e una per domani se c'è un'allerta nuova (rischio o livello) per la zona della località.
 */
class AlertsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as RossWeatherApp).container
        c.settings.loadUnits()
        val s = c.settings.notifications.first()
        if (!s.alerts) return Result.success()
        val current = c.alerts.bulletin.first()
        val bulletin: Bulletin = try {
            c.alerts.refresh(current)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            current ?: return Result.retry()
        }
        val loc = c.locations.selected.first() ?: return Result.success()
        val alerts = c.alerts.alertsAt(bulletin, loc.latitude, loc.longitude) ?: return Result.success()
        val today = LocalDate.now(ZoneId.of("Europe/Rome"))
        val old = c.settings.alertsNotified.first()
        val keep = old.filter { it.substringBefore('|') >= today.toString() }.toMutableSet()
        for (date in listOf(today, today.plusDays(1)).map { it.toString() }) {
            val keys = alerts.on(date).filter { it.level >= s.alertMinLevel }.map { "$date|${loc.id}|${it.hazard}|${it.level}" }
            if (keys.isEmpty() || keep.containsAll(keys)) continue
            val notice = AlertsText.notice(alerts, date, today, s.alertMinLevel) ?: continue
            Notifications.post(applicationContext, Notifications.CHANNEL_ALERTS, Notifications.alertId(date), R.drawable.ic_stat_alert, notice.title, notice.text)
            keep += keys
        }
        if (keep != old) c.settings.setAlertsNotified(keep)
        return Result.success()
    }
}

/**
 * Ogni ora (con rete), solo se la località selezionata è in Piemonte: livelli delle stazioni vicine
 * e una notifica quando una supera la soglia scelta (una per stazione, livello e giorno).
 */
class RiversWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as RossWeatherApp).container
        val s = c.settings.notifications.first()
        if (!s.rivers) return Result.success()
        val loc = c.locations.selected.first() ?: return Result.success()
        val stations = c.rivers.stationsFor(loc.latitude, loc.longitude).map { it.first }
        if (stations.isEmpty()) return Result.success()
        val readings = c.rivers.refresh(stations.map { it.id })
        val nowMillis = System.currentTimeMillis()
        val today = java.time.LocalDate.now(ZoneId.of("Europe/Rome")).toString()
        val old = c.settings.riversNotified.first()
        val keep = old.filter { it.substringBefore('|') >= today }.toMutableSet()
        for (n in RiversPresenter.notices(stations, readings, s.riverMinLevel, nowMillis)) {
            if (n.key in keep) continue
            val stationId = n.key.split('|')[1]
            Notifications.post(applicationContext, Notifications.CHANNEL_RIVERS, Notifications.riverId(stationId), R.drawable.ic_stat_alert, n.title, n.text)
            keep += n.key
        }
        if (keep != old) c.settings.setRiversNotified(keep)
        return Result.success()
    }
}
