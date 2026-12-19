package com.rossweather.widget

import android.content.Context
import com.rossweather.RossWeatherApp
import com.rossweather.ui.common.nowAt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** Dati dei widget dalla cache della località selezionata nell'app. */
object WidgetSource {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(context: Context): Flow<WidgetData?> {
        val c = (context.applicationContext as RossWeatherApp).container
        return c.locations.selected.flatMapLatest { loc ->
            if (loc == null) flowOf(null) else c.weather.observe(loc.id).map { f ->
                f?.let { WidgetPresenter.present(it, loc.name, nowAt(it.timezone, it.utcOffsetSeconds), System.currentTimeMillis()) }
            }
        }
    }

    suspend fun load(context: Context): WidgetData? = observe(context).first()
}
