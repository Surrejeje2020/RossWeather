package com.rossweather.ui.climate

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
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class ClimateState(
    val locationName: String? = null,
    val ui: ClimateUi? = null,
    /** true mentre si scarica lo storico la prima volta. */
    val downloading: Boolean = false,
    val loading: Boolean = true,
)

/** Schermata Climate per la località selezionata. */
@OptIn(ExperimentalCoroutinesApi::class)
class ClimateViewModel(locations: LocationRepository, weather: WeatherRepository, private val climate: ClimateRepository) : ViewModel() {
    private val downloading = MutableStateFlow(false)

    val state: StateFlow<ClimateState> = locations.selected.flatMapLatest { loc ->
        if (loc == null) {
            flowOf(ClimateState(loading = false))
        } else {
            combine(weather.observe(loc.id), climate.observe(loc.id), Units.flow, downloading) { f, c, _, busy ->
                val today = f?.let { nowAt(it.timezone, it.utcOffsetSeconds).toLocalDate() } ?: LocalDate.now()
                ClimateState(loc.name, ClimatePresenter.month(f, c, today), downloading = busy && c == null, loading = false)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ClimateState())

    init {
        viewModelScope.launch {
            val loc = locations.selected.filterNotNull().first()
            downloading.value = true
            try {
                climate.ensure(loc)
            } finally {
                downloading.value = false
            }
        }
    }
}
