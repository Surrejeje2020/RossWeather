package com.rossweather.ui.locations

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rossweather.data.DeviceLocator
import com.rossweather.data.LocationRepository
import com.rossweather.weather.PlaceResult
import com.rossweather.weather.SavedLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

sealed interface SearchState {
    data object Idle : SearchState
    data object Loading : SearchState
    data class Results(val places: List<PlaceResult>) : SearchState
    data class Error(val message: String) : SearchState
}

data class LocationsState(
    val saved: List<SavedLocation> = emptyList(),
    val selectedId: Long? = null,
    val query: String = "",
    val search: SearchState = SearchState.Idle,
    val locating: Boolean = false,
    val locateError: String? = null,
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class LocationsViewModel(
    private val repo: LocationRepository,
    private val locator: DeviceLocator,
    /** Per cancellare lo storico climatico di una località rimossa. */
    private val forgetClimate: (Long) -> Unit = {},
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val locating = MutableStateFlow(false)
    private val locateError = MutableStateFlow<String?>(null)

    private val search = query
        .map { it.trim() }
        .distinctUntilChanged()
        .debounce(350)
        .mapLatest { q ->
            if (q.length < 2) return@mapLatest SearchState.Idle
            try {
                SearchState.Results(repo.search(q))
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                SearchState.Error("No connection")
            } catch (e: Exception) {
                SearchState.Error("Search failed")
            }
        }

    private val searching = combine(query, search) { q, s ->
        // Mentre il testo cambia e la ricerca non è ancora partita, mostra il caricamento.
        if (q.trim().length >= 2 && s == SearchState.Idle) SearchState.Loading else s
    }

    val state: StateFlow<LocationsState> = combine(
        repo.locations, repo.selected, query, searching, combine(locating, locateError) { a, b -> a to b },
    ) { saved, sel, q, s, (loc, err) ->
        LocationsState(saved, sel?.id, q, s, loc, err)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LocationsState())

    fun onQuery(text: String) {
        query.value = text
    }

    /** Aggiunge e seleziona; [done] chiude la schermata. */
    fun add(place: PlaceResult, done: () -> Unit) = viewModelScope.launch {
        val id = repo.add(place)
        repo.select(id)
        query.value = ""
        done()
    }

    fun select(id: Long, done: () -> Unit) = viewModelScope.launch {
        repo.select(id)
        done()
    }

    fun remove(id: Long) = viewModelScope.launch {
        repo.remove(id)
        withContext(Dispatchers.IO) { forgetClimate(id) }
    }

    fun move(id: Long, delta: Int) = viewModelScope.launch { repo.move(id, delta) }

    /** Da chiamare dopo la richiesta del permesso. */
    fun useDeviceLocation(granted: Boolean, done: () -> Unit) {
        if (!granted) {
            locateError.value = "Location permission denied. You can grant it in Android settings."
            return
        }
        viewModelScope.launch {
            locating.value = true
            locateError.value = null
            try {
                val id = repo.updateDevice(locator)
                if (id == null) {
                    locateError.value = "Location not available: check that location is turned on."
                } else {
                    repo.select(id)
                    done()
                }
            } finally {
                locating.value = false
            }
        }
    }
}
