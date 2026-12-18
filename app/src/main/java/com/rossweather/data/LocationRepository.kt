package com.rossweather.data

import com.rossweather.data.local.LocationDao
import com.rossweather.data.local.LocationEntity
import com.rossweather.data.local.SettingsStore
import com.rossweather.weather.SavedLocation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class LocationRepository(
    private val dao: LocationDao,
    private val settings: SettingsStore,
) {
    val locations: Flow<List<SavedLocation>> = dao.observeAll().map { list -> list.map { it.toModel() } }

    /** Località selezionata; se nessuna è selezionata, la prima dell'elenco. */
    val selected: Flow<SavedLocation?> = combine(locations, settings.selectedLocationId) { list, id ->
        list.firstOrNull { it.id == id } ?: list.firstOrNull()
    }

    suspend fun select(id: Long) = settings.setSelectedLocationId(id)

    /** Al primo avvio inserisce la località di partenza (Torino). */
    suspend fun ensureDefault() {
        if (dao.count() == 0) {
            val id = dao.insert(
                LocationEntity(name = "Torino", region = "Piemonte", latitude = 45.0703, longitude = 7.6869, position = 0),
            )
            settings.setSelectedLocationId(id)
        }
    }

    private fun LocationEntity.toModel() = SavedLocation(id, name, region, latitude, longitude)
}
