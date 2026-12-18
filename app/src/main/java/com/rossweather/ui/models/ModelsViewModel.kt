package com.rossweather.ui.models

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rossweather.data.LocationRepository
import com.rossweather.data.WeatherRepository
import com.rossweather.ui.common.nowAt
import com.rossweather.weather.WeatherModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

data class ModelsState(
    val variable: Variable = Variable.TEMPERATURE,
    val horizon: Horizon = Horizon.HOURS_48,
    val selectedIndex: Int? = null,
    val highlighted: WeatherModel? = null,
    val ui: ModelsUi? = null,
    val locationName: String = "",
    val loading: Boolean = true,
)

private data class Choices(
    val variable: Variable = Variable.TEMPERATURE,
    val horizon: Horizon = Horizon.HOURS_48,
    val selectedIndex: Int? = null,
    val highlighted: WeatherModel? = null,
)

/** Legge solo la cache: i dati multi-modello arrivano con l'aggiornamento della schermata Oggi. */
@OptIn(ExperimentalCoroutinesApi::class)
class ModelsViewModel(locations: LocationRepository, weather: WeatherRepository) : ViewModel() {

    private val choices = MutableStateFlow(Choices())

    private val forecast = locations.selected.flatMapLatest { loc ->
        if (loc == null) flowOf(null to "") else weather.observe(loc.id).let { f -> combine(f, flowOf(loc.name)) { a, b -> a to b } }
    }

    val state: StateFlow<ModelsState> = combine(choices, forecast) { c, (f, name) ->
        ModelsState(
            variable = c.variable,
            horizon = c.horizon,
            selectedIndex = c.selectedIndex,
            highlighted = c.highlighted,
            ui = f?.let { ModelsPresenter.present(it, name, c.variable, c.horizon, nowAt(it.timezone, it.utcOffsetSeconds), c.selectedIndex) },
            locationName = name,
            loading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ModelsState())

    fun setVariable(v: Variable) { choices.value = choices.value.copy(variable = v, selectedIndex = null) }
    fun setHorizon(h: Horizon) { choices.value = choices.value.copy(horizon = h, selectedIndex = null) }
    fun select(index: Int?) { choices.value = choices.value.copy(selectedIndex = index) }
    fun toggleHighlight(m: WeatherModel) {
        choices.value = choices.value.copy(highlighted = if (choices.value.highlighted == m) null else m)
    }
}
