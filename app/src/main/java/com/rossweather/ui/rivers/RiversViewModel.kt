package com.rossweather.ui.rivers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rossweather.data.LocationRepository
import com.rossweather.rivers.RiversRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RiversState(
    val locationName: String? = null,
    val stations: List<RiverDetailUi> = emptyList(),
    val refreshing: Boolean = false,
    val loading: Boolean = true,
)

/** Schermata Rivers: le stazioni vicine alla località selezionata, con grafico e soglie. */
@OptIn(ExperimentalCoroutinesApi::class)
class RiversViewModel(private val locations: LocationRepository, private val rivers: RiversRepository) : ViewModel() {
    private val refreshing = MutableStateFlow(false)

    val state: StateFlow<RiversState> = locations.selected.flatMapLatest { loc ->
        if (loc == null) return@flatMapLatest flowOf(RiversState(loading = false))
        val near = rivers.stationsFor(loc.latitude, loc.longitude)
        if (near.isEmpty()) return@flatMapLatest flowOf(RiversState(loc.name, loading = false))
        combine(rivers.observe(near.map { it.first.id }), refreshing) { readings, busy ->
            val now = System.currentTimeMillis()
            RiversState(loc.name, near.map { (s, km) -> RiversPresenter.detail(s, km, readings[s.id], now) }, busy, loading = false)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RiversState())

    init { refresh() }

    fun refresh() {
        if (refreshing.value) return
        viewModelScope.launch {
            refreshing.value = true
            try {
                val loc = locations.selected.first() ?: return@launch
                val ids = rivers.stationsFor(loc.latitude, loc.longitude).map { it.first.id }
                if (ids.isNotEmpty()) rivers.refresh(ids, maxAgeMs = 5 * 60 * 1000L)
            } finally {
                refreshing.value = false
            }
        }
    }
}
