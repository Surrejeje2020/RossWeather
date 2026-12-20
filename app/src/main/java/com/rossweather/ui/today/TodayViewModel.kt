package com.rossweather.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rossweather.alerts.AlertLevel
import com.rossweather.alerts.AlertsRepository
import com.rossweather.alerts.AlertsText
import com.rossweather.data.ClimateRepository
import com.rossweather.data.DeviceLocator
import com.rossweather.observations.ObservationsRepository
import com.rossweather.rivers.RiversRepository
import com.rossweather.ui.observations.ObservationsPresenter
import com.rossweather.ui.observations.ObservationsUi
import com.rossweather.ui.rivers.RiverRowUi
import com.rossweather.ui.rivers.RiversPresenter
import com.rossweather.data.LocationRepository
import com.rossweather.data.WeatherRepository
import com.rossweather.ui.common.nowAt
import com.rossweather.weather.ClimateData
import com.rossweather.weather.Forecast
import com.rossweather.weather.SavedLocation
import com.rossweather.weather.Units
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId

data class TodayState(
    val locations: List<SavedLocation> = emptyList(),
    val selected: SavedLocation? = null,
    val ui: TodayUi? = null,
    val fetchedAtMillis: Long? = null,
    val refreshing: Boolean = false,
    val error: String? = null,
    /** true finché non si sa se c'è una cache: evita di mostrare "nessun dato" al primo frame. */
    val loading: Boolean = true,
    /** Allerte della Protezione Civile per la località, da oggi in poi; null se non ce ne sono. */
    val alerts: TodayAlerts? = null,
    /** Lo storico climatico si sta scaricando (la scheda Climate mostra l'attesa invece del pulsante "riprova"). */
    val climateDownloading: Boolean = false,
    /** Fiumi vicini (solo in Piemonte); vuoto altrove. */
    val rivers: List<RiverRowUi> = emptyList(),
    /** Misure della stazione Arpa più vicina (solo in Piemonte). */
    val observed: ObservationsUi? = null,
)

private data class Loaded(val forecast: Forecast?, val climate: ClimateData?, val waiting: Boolean)

data class TodayAlerts(val zone: String, val lines: List<Pair<AlertLevel, String>>)

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModel(
    private val locations: LocationRepository,
    private val weather: WeatherRepository,
    private val locator: DeviceLocator,
    private val alertsRepo: AlertsRepository,
    private val climate: ClimateRepository,
    private val rivers: RiversRepository,
    private val observations: ObservationsRepository,
) : ViewModel() {

    private val refreshing = MutableStateFlow(false)
    private val error = MutableStateFlow<String?>(null)
    private val climateBusy = MutableStateFlow(false)

    private val forecast = locations.selected
        .map { it?.id }
        .distinctUntilChanged()
        .flatMapLatest { id ->
            if (id == null) flowOf(Loaded(null, null, true))
            else combine(weather.observe(id), climate.observe(id), Units.flow) { f, c, _ -> Loaded(f, c, false) }
        }

    private val alerts = combine(locations.selected, alertsRepo.bulletin) { sel, b ->
        if (sel == null || b == null) return@combine null
        val la = alertsRepo.alertsAt(b, sel.latitude, sel.longitude) ?: return@combine null
        AlertsText.lines(la, LocalDate.now(ZoneId.of("Europe/Rome"))).takeIf { it.isNotEmpty() }?.let { TodayAlerts(la.zoneName, it) }
    }.flowOn(Dispatchers.Default) // la prima volta legge le zone (~400 KB)

    /** Stazioni vicine alla località; cambia con le coordinate ("La mia posizione" si sposta). */
    private val nearStations = locations.selected
        .map { it?.let { l -> Triple(l.id, l.latitude, l.longitude) } }
        .distinctUntilChanged()
        .map { key -> key?.let { (_, lat, lon) -> rivers.stationsFor(lat, lon) }.orEmpty() }

    private val riverRows = nearStations.flatMapLatest { near ->
        if (near.isEmpty()) flowOf(emptyList())
        else rivers.observe(near.map { it.first.id }).map { readings ->
            val now = System.currentTimeMillis()
            near.map { (s, km) -> RiversPresenter.row(s, km, readings[s.id], now) }
        }
    }

    /** Stazioni meteo per la località: servono anche la quota (dalle previsioni) per non scegliere una stazione di montagna. */
    private val obsPick = locations.selected
        .flatMapLatest { loc ->
            if (loc == null) flowOf(null)
            else weather.observe(loc.id).map { f -> Triple(loc.latitude, loc.longitude, f?.elevation) }
        }
        .distinctUntilChanged()
        .map { key -> key?.let { (lat, lon, elev) -> observations.pickFor(lat, lon, elev) } }
        .distinctUntilChanged()

    private val observed = obsPick.flatMapLatest { pick ->
        if (pick == null) flowOf(null)
        else combine(observations.observe(pick.keys), Units.flow) { series, _ -> ObservationsPresenter.present(pick, series, System.currentTimeMillis()) }
    }

    val state: StateFlow<TodayState> = combine(
        locations.locations, locations.selected, forecast, refreshing, error,
    ) { list, sel, (f, c, waiting), busy, err ->
        TodayState(
            locations = list,
            selected = sel,
            ui = f?.let { TodayPresenter.present(it, nowAt(it.timezone, it.utcOffsetSeconds), climate = c) },
            fetchedAtMillis = f?.fetchedAtMillis,
            refreshing = busy,
            error = err,
            loading = waiting && f == null,
        )
    }.combine(alerts) { s, a -> s.copy(alerts = a) }
        .combine(climateBusy) { s, busy -> s.copy(climateDownloading = busy) }
        .combine(riverRows) { s, rows -> s.copy(rivers = rows) }
        .combine(observed) { s, o -> s.copy(observed = o) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayState())

    init {
        viewModelScope.launch { locations.ensureDefault() }
        // A ogni cambio di località: dati dalla cache subito, aggiornamento in background se vecchi.
        viewModelScope.launch {
            locations.selected.filterNotNull().distinctUntilChanged { a, b -> a.id == b.id }.collect { loc ->
                val age = weather.cachedAt(loc.id)?.let { System.currentTimeMillis() - it }
                if (age == null || age > STALE_AFTER_MS) refresh(loc)
                // Storico climatico: la prima volta scarica l'archivio, poi solo i giorni recenti ogni tanto.
                launch { ensureClimate(loc) }
                launch { refreshRivers(loc) }
                launch { refreshObservations(loc) }
            }
        }
    }

    /** Dalla scheda Climate quando lo storico manca: nuovo tentativo di download. */
    fun retryClimate() {
        val loc = state.value.selected ?: return
        viewModelScope.launch { ensureClimate(loc) }
    }

    private suspend fun ensureClimate(loc: SavedLocation) {
        climateBusy.value = true
        try {
            climate.ensure(loc)
        } finally {
            climateBusy.value = false
        }
    }

    private suspend fun refreshRivers(loc: SavedLocation) {
        val ids = rivers.stationsFor(loc.latitude, loc.longitude).map { it.first.id }
        if (ids.isNotEmpty()) rivers.refresh(ids)
    }

    private suspend fun refreshObservations(loc: SavedLocation) {
        val elevation = weather.observe(loc.id).first()?.elevation
        observations.pickFor(loc.latitude, loc.longitude, elevation)?.let { observations.refresh(it.keys) }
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
            viewModelScope.launch { ensureClimate(target) }
            viewModelScope.launch { refreshRivers(target) }
            viewModelScope.launch { refreshObservations(target) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            error.value = "No connection"
        } catch (e: Exception) {
            error.value = "Update failed"
        } finally {
            refreshing.value = false
        }
    }

    companion object {
        private const val STALE_AFTER_MS = 15 * 60 * 1000L
    }
}
