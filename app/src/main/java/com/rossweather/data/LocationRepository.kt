package com.rossweather.data

import com.rossweather.data.local.ForecastCacheDao
import com.rossweather.data.local.LocationDao
import com.rossweather.data.local.LocationEntity
import com.rossweather.data.local.SelectionStore
import com.rossweather.data.remote.GeocodingApi
import com.rossweather.data.remote.GeocodingParser
import com.rossweather.weather.PlaceResult
import com.rossweather.weather.SavedLocation
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

class LocationRepository(
    private val dao: LocationDao,
    private val cacheDao: ForecastCacheDao,
    private val settings: SelectionStore,
    private val geocoding: GeocodingApi,
) {
    val locations: Flow<List<SavedLocation>> = dao.observeAll().map { list -> list.map { it.toModel() } }

    /** Località selezionata; se nessuna è selezionata, la prima dell'elenco. */
    val selected: Flow<SavedLocation?> = combine(locations, settings.selectedLocationId) { list, id ->
        list.firstOrNull { it.id == id } ?: list.firstOrNull()
    }

    suspend fun select(id: Long) = settings.setSelectedLocationId(id)

    suspend fun get(id: Long): SavedLocation? = dao.get(id)?.toModel()

    /** Al primo avvio inserisce la località di partenza (Torino). */
    suspend fun ensureDefault() {
        if (dao.count() == 0) {
            val id = dao.insert(
                LocationEntity(name = "Torino", region = "Piemonte", latitude = 45.0703, longitude = 7.6869, position = 0),
            )
            settings.setSelectedLocationId(id)
        }
    }

    /** Ricerca per nome: risultati italiani prima, poi esteri. */
    suspend fun search(query: String): List<PlaceResult> = coroutineScope {
        val italian = async { GeocodingParser.parse(geocoding.search(query, count = 8, countryCode = "IT")) }
        val global = async { GeocodingParser.parse(geocoding.search(query, count = 6)) }
        GeocodingParser.merge(italian.await(), global.await())
    }

    /** Aggiunge in fondo all'elenco e restituisce l'id. Se c'è già una località a meno di 1 km, restituisce quella. */
    suspend fun add(place: PlaceResult): Long {
        val all = dao.getAll()
        all.firstOrNull { !it.isDevice && distanceKm(it.latitude, it.longitude, place.latitude, place.longitude) < 1.0 }
            ?.let { return it.id }
        return dao.insert(
            LocationEntity(
                name = place.name,
                region = place.subtitle.ifBlank { null },
                latitude = place.latitude,
                longitude = place.longitude,
                position = (all.maxOfOrNull { it.position } ?: -1) + 1,
            ),
        )
    }

    /** Elimina una località (mai l'ultima rimasta) e la sua cache. Se era selezionata, passa alla prima. */
    suspend fun remove(id: Long) {
        val all = dao.getAll()
        if (all.size <= 1) return
        dao.delete(id)
        cacheDao.delete(id)
        normalizePositions()
    }

    /** Sposta di [delta] posizioni nell'elenco (-1 su, +1 giù). */
    suspend fun move(id: Long, delta: Int) {
        val list = dao.getAll().toMutableList()
        val from = list.indexOfFirst { it.id == id }
        if (from < 0) return
        val to = (from + delta).coerceIn(0, list.lastIndex)
        if (to == from) return
        list.add(to, list.removeAt(from))
        dao.update(list.mapIndexed { i, e -> e.copy(position = i) })
    }

    /**
     * Crea o aggiorna "La mia posizione". Il nome si aggiorna solo se le coordinate cambiano
     * di più di [MOVE_THRESHOLD_KM], per non riscrivere il database a ogni aggiornamento.
     * Restituisce l'id, oppure null se la posizione non è disponibile.
     */
    suspend fun updateDevice(locator: DeviceLocator): Long? {
        val (lat, lon) = locator.currentPosition() ?: return null
        val existing = dao.getDevice()
        if (existing != null && distanceKm(existing.latitude, existing.longitude, lat, lon) < MOVE_THRESHOLD_KM) {
            return existing.id
        }
        val name = locator.placeName(lat, lon)
        return if (existing == null) {
            // In cima all'elenco: le altre scalano di uno.
            val others = dao.getAll()
            dao.update(others.map { it.copy(position = it.position + 1) })
            dao.insert(LocationEntity(name = name ?: DEVICE_NAME, region = DEVICE_REGION, latitude = lat, longitude = lon, position = 0, isDevice = true))
        } else {
            dao.update(listOf(existing.copy(name = name ?: existing.name, latitude = lat, longitude = lon)))
            existing.id
        }
    }

    private suspend fun normalizePositions() {
        dao.update(dao.getAll().mapIndexed { i, e -> e.copy(position = i) })
    }

    private fun LocationEntity.toModel() = SavedLocation(id, name, region, latitude, longitude, isDevice)

    companion object {
        const val DEVICE_NAME = "La mia posizione"
        const val DEVICE_REGION = "Posizione attuale"
        private const val MOVE_THRESHOLD_KM = 1.0

        /** Distanza ortodromica (haversine). */
        fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            if (abs(lat1 - lat2) < 1e-9 && abs(lon1 - lon2) < 1e-9) return 0.0
            val r = 6371.0
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
            return 2 * r * asin(sqrt(a))
        }
    }
}
