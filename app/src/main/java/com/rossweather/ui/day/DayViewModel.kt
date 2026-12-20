package com.rossweather.ui.day

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rossweather.data.ClimateRepository
import com.rossweather.data.LocationRepository
import com.rossweather.data.WeatherRepository
import com.rossweather.ui.common.nowAt
import com.rossweather.weather.Units
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

data class DayState(
    val locationName: String? = null,
    val ui: DayDetailUi? = null,
    val loading: Boolean = true,
)

/** Dettaglio di un giorno della località selezionata, dalla cache; le frecce cambiano giorno qui dentro. */
@OptIn(ExperimentalCoroutinesApi::class)
class DayViewModel(locations: LocationRepository, weather: WeatherRepository, climate: ClimateRepository, initialDate: String) : ViewModel() {
    private val date = MutableStateFlow(initialDate)

    private val forecast = locations.selected.flatMapLatest { loc ->
        if (loc == null) flowOf(null) else combine(weather.observe(loc.id), climate.observe(loc.id), Units.flow) { f, c, _ -> Triple(loc.name, f, c) }
    }

    val state: StateFlow<DayState> = combine(forecast, date) { pair, d ->
        val f = pair?.second
        DayState(
            locationName = pair?.first,
            ui = f?.let { DayPresenter.present(it, d, nowAt(it.timezone, it.utcOffsetSeconds), climate = pair.third) },
            loading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DayState())

    val currentDate: String get() = date.value

    fun show(d: String) { date.value = d }
}
