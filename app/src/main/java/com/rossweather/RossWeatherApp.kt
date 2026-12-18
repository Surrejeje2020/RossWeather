package com.rossweather

import android.app.Application
import com.rossweather.update.UpdateWorker
import org.maplibre.android.MapLibre
import org.maplibre.android.module.http.HttpRequestUtil

class RossWeatherApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        MapLibre.getInstance(this)
        HttpRequestUtil.setOkHttpClient(container.mapOkHttp)
        if (container.updates.enabled) {
            container.updates.onAppStart()
            UpdateWorker.schedule(this)
        }
    }
}
