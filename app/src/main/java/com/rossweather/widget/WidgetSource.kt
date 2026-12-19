package com.rossweather.widget

import android.content.Context
import com.rossweather.RossWeatherApp
import com.rossweather.ui.common.nowAt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import com.rossweather.weather.Units
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

/** Dati dei widget dalla cache della località selezionata nell'app. */
object WidgetSource {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(context: Context): Flow<WidgetData?> {
        val c = (context.applicationContext as RossWeatherApp).container
        // Anche le unità: cambiarle ridisegna i widget (il confronto dei dati in RossWeatherApp vede testi diversi).
        return c.locations.selected.flatMapLatest { loc ->
            if (loc == null) flowOf(null) else combine(c.weather.observe(loc.id), c.settings.units) { f, units ->
                Units.set(units)
                f?.let { WidgetPresenter.present(it, loc.name, nowAt(it.timezone, it.utcOffsetSeconds), System.currentTimeMillis()) }
            }
        }
    }

    suspend fun load(context: Context): WidgetData? = observe(context).first()
}
