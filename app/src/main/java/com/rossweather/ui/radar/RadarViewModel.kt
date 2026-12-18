package com.rossweather.ui.radar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rossweather.data.LocationRepository
import com.rossweather.data.WeatherRepository
import com.rossweather.ui.common.nowAt
import com.rossweather.ui.today.TodayPresenter
import com.rossweather.weather.SavedLocation
import com.rossweather.weather.radar.RadarFrames
import com.rossweather.weather.radar.RadarProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class RadarState(
    val frames: RadarFrames? = null,
    val index: Int = 0,
    val playing: Boolean = false,
    val loading: Boolean = true,
    val error: String? = null,
    val location: SavedLocation? = null,
    /** Dalla previsione Open-Meteo (minutely_15): il radar non ha più dati futuri. */
    val rainEta: String? = null,
    val loadedAtMillis: Long? = null,
)

private data class RadarCore(
    val frames: RadarFrames? = null,
    val index: Int = 0,
    val playing: Boolean = false,
    val loading: Boolean = true,
    val error: String? = null,
    val loadedAtMillis: Long? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class RadarViewModel(
    private val provider: RadarProvider,
    locations: LocationRepository,
    weather: WeatherRepository,
) : ViewModel() {

    private val core = MutableStateFlow(RadarCore())
    private var playJob: Job? = null

    private val forecast = locations.selected.flatMapLatest { loc ->
        if (loc == null) flowOf(null) else weather.observe(loc.id)
    }

    val state: StateFlow<RadarState> = combine(core, locations.selected, forecast) { c, loc, f ->
        RadarState(
            frames = c.frames,
            index = c.index,
            playing = c.playing,
            loading = c.loading,
            error = c.error,
            location = loc,
            rainEta = f?.let { TodayPresenter.rainEta(it, nowAt(it.timezone, it.utcOffsetSeconds)) },
            loadedAtMillis = c.loadedAtMillis,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RadarState())

    init {
        reload()
    }

    /** Ricarica se i fotogrammi hanno più del passo di aggiornamento della fonte. */
    fun reloadIfStale() {
        val c = core.value
        val loadedAt = c.loadedAtMillis ?: return reload()
        val maxAge = (c.frames?.source?.updateMinutes ?: 5) * 60_000L
        if (System.currentTimeMillis() - loadedAt > maxAge) reload()
    }

    fun reload() {
        viewModelScope.launch {
            core.value = core.value.copy(loading = true, error = null)
            try {
                val frames = provider.loadFrames()
                core.value = core.value.copy(
                    frames = frames,
                    index = frames.frames.lastIndex,
                    loading = false,
                    loadedAtMillis = System.currentTimeMillis(),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                core.value = core.value.copy(loading = false, error = "Radar non disponibile")
            }
        }
    }

    fun seek(index: Int) {
        stop()
        val n = core.value.frames?.frames?.size ?: return
        core.value = core.value.copy(index = index.coerceIn(0, n - 1))
    }

    fun togglePlay() {
        if (core.value.playing) stop() else play()
    }

    private fun play() {
        val n = core.value.frames?.frames?.size ?: return
        if (n < 2) return
        playJob?.cancel()
        core.value = core.value.copy(playing = true, index = if (core.value.index == n - 1) 0 else core.value.index)
        playJob = viewModelScope.launch {
            while (isActive) {
                val c = core.value
                val last = (c.frames?.frames?.size ?: 1) - 1
                // Pausa più lunga sull'ultimo fotogramma, poi si ricomincia.
                delay(if (c.index == last) 1_500 else 500)
                core.value = core.value.copy(index = if (c.index >= last) 0 else c.index + 1)
            }
        }
    }

    private fun stop() {
        playJob?.cancel()
        playJob = null
        core.value = core.value.copy(playing = false)
    }
}
