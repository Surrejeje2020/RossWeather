package com.rossweather

import android.app.Application
import com.rossweather.notify.NotificationScheduler
import com.rossweather.update.UpdateWorker
import com.rossweather.widget.WidgetSource
import com.rossweather.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import org.maplibre.android.MapLibre
import org.maplibre.android.module.http.HttpRequestUtil

class RossWeatherApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        MapLibre.getInstance(this)
        HttpRequestUtil.setOkHttpClient(container.mapOkHttp)
        keepWidgetsInSync()
        keepNotificationsScheduled()
        if (container.updates.enabled) {
            container.updates.onAppStart()
            UpdateWorker.schedule(this)
        }
    }

    /** Controlli in background (pioggia, riepilogo, allerte) accesi o spenti come nelle impostazioni. */
    private fun keepNotificationsScheduled() {
        appScope.launch {
            var first = true
            container.settings.notifications.distinctUntilChanged().collect {
                NotificationScheduler.apply(this@RossWeatherApp, it, first)
                first = false
            }
        }
    }

    /** Widget allineati all'app: nuovi dati o cambio di località li ridisegnano subito. */
    @OptIn(FlowPreview::class)
    private fun keepWidgetsInSync() {
        appScope.launch {
            if (WidgetUpdater.hasWidgets(this@RossWeatherApp)) WidgetUpdater.schedule(this@RossWeatherApp)
            WidgetSource.observe(this@RossWeatherApp)
                .distinctUntilChanged()
                .drop(1)
                .debounce(1_000)
                .collect {
                    if (WidgetUpdater.hasWidgets(this@RossWeatherApp)) runCatching { WidgetUpdater.updateAll(this@RossWeatherApp) }
                }
        }
    }
}
