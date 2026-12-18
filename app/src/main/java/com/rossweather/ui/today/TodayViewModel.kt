package com.rossweather.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rossweather.data.DeviceLocator
import com.rossweather.data.LocationRepository
import com.rossweather.data.WeatherRepository
import com.rossweather.ui.common.nowAt
import com.rossweather.weather.SavedLocation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException

data class TodayState(
    val locations: List<SavedLocation> = emptyList(),
    val selected: SavedLocation? = null,
    val ui: TodayUi? = null,
    val fetchedAtMillis: Long? = null,
    val refreshing: Boolean = false,
    val error: String? = null,
    /** true finché non si sa se c'è una cache: evita di mostrare "nessun dato" al primo frame. */
    val loading: Boolean = true,
)

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModel(
    private val locations: LocationRepository,
    private val weather: WeatherRepository,
    private val locator: DeviceLocator,
) : ViewModel() {

    private val refreshing = MutableStateFlow(false)
    private val error = MutableStateFlow<String?>(null)

    private val forecast = locations.selected
        .map { it?.id }
        .distinctUntilChanged()
        .flatMapLatest { id -> if (id == null) flowOf(null to true) else weather.observe(id).map { it to false } }

    val state: StateFlow<TodayState> = combine(
        locations.locations, locations.selected, forecast, refreshing, error,
    ) { list, sel, (f, waiting), busy, err ->
        TodayState(
            locations = list,
            selected = sel,
            ui = f?.let { TodayPresenter.present(it, nowAt(it.timezone, it.utcOffsetSeconds)) },
            fetchedAtMillis = f?.fetchedAtMillis,
            refreshing = busy,
            error = err,
            loading = waiting && f == null,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayState())

    init {
        viewModelScope.launch { locations.ensureDefault() }
        // A ogni cambio di località: dati dalla cache subito, aggiornamento in background se vecchi.
        viewModelScope.launch {
            locations.selected.filterNotNull().distinctUntilChanged { a, b -> a.id == b.id }.collect { loc ->
                val age = weather.cachedAt(loc.id)?.let { System.currentTimeMillis() - it }
                if (age == null || age > STALE_AFTER_MS) refresh(loc)
            }
        }
    }

    fun select(id: Long) = viewModelScope.launch { locations.select(id) }

    fun refresh() {
        val loc = state.value.selected ?: return
        viewModelScope.launch { refresh(loc) }
    }

    private suspend fun refresh(loc: SavedLocation) {
        if (refreshing.value) return
        refreshing.value = true
        error.value = null
        try {
            // "La mia posizione": prima si aggiornano le coordinate (se il permesso c'è ancora).
            val target = if (loc.isDevice && locator.hasPermission()) {
                locations.updateDevice(locator)?.let { locations.get(it) } ?: loc
            } else {
                loc
            }
            weather.refresh(target)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            error.value = "Nessuna connessione"
        } catch (e: Exception) {
            error.value = "Aggiornamento non riuscito"
        } finally {
            refreshing.value = false
        }
    }

    companion object {
        private const val STALE_AFTER_MS = 15 * 60 * 1000L
    }
}
