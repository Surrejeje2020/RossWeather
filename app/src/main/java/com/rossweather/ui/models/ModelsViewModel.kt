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
import com.rossweather.weather.Units
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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
    /** Giorno chiesto dalla schermata Oggi ("2026-12-26"): diventa l'indice selezionato appena ci sono i dati. */
    val focusDate: String? = null,
)

/** Legge solo la cache: i dati multi-modello arrivano con l'aggiornamento della schermata Oggi. */
@OptIn(ExperimentalCoroutinesApi::class)
class ModelsViewModel(
    locations: LocationRepository,
    weather: WeatherRepository,
    focusRequests: MutableStateFlow<String?> = MutableStateFlow(null),
) : ViewModel() {

    private val choices = MutableStateFlow(Choices())

    private val forecast = locations.selected.flatMapLatest { loc ->
        if (loc == null) flowOf(null to "") else // Le unità entrano nel calcolo: cambiarle rifà il grafico.
        combine(weather.observe(loc.id), Units.flow) { a, _ -> a to loc.name }
    }

    init {
        viewModelScope.launch {
            focusRequests.filterNotNull().collect { date ->
                showDay(date)
                focusRequests.value = null
            }
        }
    }

    val state: StateFlow<ModelsState> = combine(choices, forecast) { c, (f, name) ->
        val now = f?.let { nowAt(it.timezone, it.utcOffsetSeconds) }
        // Giorno chiesto da Oggi: indice del punto giornaliero con quella data.
        val selected = c.focusDate?.takeIf { f != null && f.models.size >= 2 && c.horizon == Horizon.DAYS_14 }?.let { date ->
            ModelsPresenter.dailyPoints(f!!.models, c.variable, now!!.toLocalDate()).indexOfFirst { it.time == date }.takeIf { it >= 0 }
        } ?: c.selectedIndex
        ModelsState(
            variable = c.variable,
            horizon = c.horizon,
            selectedIndex = selected,
            highlighted = c.highlighted,
            ui = f?.let { ModelsPresenter.present(it, name, c.variable, c.horizon, now!!, selected) },
            locationName = name,
            loading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ModelsState())

    // Cambiando variabile il giorno chiesto resta selezionato; cambiando orizzonte o toccando il grafico no.
    fun setVariable(v: Variable) { choices.value = choices.value.copy(variable = v, selectedIndex = null) }
    fun setHorizon(h: Horizon) { choices.value = choices.value.copy(horizon = h, selectedIndex = null, focusDate = null) }
    fun select(index: Int?) { choices.value = choices.value.copy(selectedIndex = index, focusDate = null) }

    /** Apre il confronto su un giorno: 14 giorni, temperatura, giorno selezionato nel grafico e nella tabella. */
    fun showDay(date: String) {
        choices.value = choices.value.copy(variable = Variable.TEMPERATURE, horizon = Horizon.DAYS_14, selectedIndex = null, focusDate = date)
    }
    fun toggleHighlight(m: WeatherModel) {
        choices.value = choices.value.copy(highlighted = if (choices.value.highlighted == m) null else m)
    }
}
