package com.rossweather

import com.rossweather.data.DeviceLocator
import com.rossweather.data.LocationRepository
import com.rossweather.data.local.ForecastCacheDao
import com.rossweather.data.local.ForecastCacheEntity
import com.rossweather.data.local.LocationDao
import com.rossweather.data.local.LocationEntity
import com.rossweather.data.local.SelectionStore
import com.rossweather.data.remote.GeocodingApi
import com.rossweather.data.remote.GeocodingParser
import com.rossweather.weather.PlaceResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationRepositoryTest {

    private class FakeLocationDao : LocationDao {
        val rows = MutableStateFlow<List<LocationEntity>>(emptyList())
        private var nextId = 1L
        private fun sorted() = rows.value.sortedWith(compareBy({ it.position }, { it.id }))
        override fun observeAll(): Flow<List<LocationEntity>> = rows.map { sorted() }
        override suspend fun getAll() = sorted()
        override suspend fun get(id: Long) = rows.value.firstOrNull { it.id == id }
        override suspend fun insert(location: LocationEntity): Long {
            val id = nextId++
            rows.value = rows.value + location.copy(id = id)
            return id
        }
        override suspend fun count() = rows.value.size
        override suspend fun getDevice() = rows.value.firstOrNull { it.isDevice }
        override suspend fun update(locations: List<LocationEntity>) {
            val byId = locations.associateBy { it.id }
            rows.value = rows.value.map { byId[it.id] ?: it }
        }
        override suspend fun delete(id: Long) { rows.value = rows.value.filter { it.id != id } }
    }

    private class FakeCacheDao : ForecastCacheDao {
        val deleted = mutableListOf<Long>()
        override fun observe(locationId: Long): Flow<ForecastCacheEntity?> = MutableStateFlow(null)
        override suspend fun get(locationId: Long): ForecastCacheEntity? = null
        override suspend fun upsert(entity: ForecastCacheEntity) = Unit
        override suspend fun delete(locationId: Long) { deleted += locationId }
    }

    private class FakeSelection : SelectionStore {
        override val selectedLocationId = MutableStateFlow<Long?>(null)
        override suspend fun setSelectedLocationId(id: Long) { selectedLocationId.value = id }
    }

    private val braJson = Json.parseToJsonElement(javaClass.classLoader!!.getResource("geocoding_bra_it.json")!!.readText()) as JsonObject

    private class FakeGeocoding(val italian: JsonObject, val global: JsonObject) : GeocodingApi {
        override suspend fun search(name: String, count: Int, countryCode: String?, language: String, format: String) =
            if (countryCode == "IT") italian else global
    }

    private class FakeLocator(var position: Pair<Double, Double>?, var name: String? = "Moncalieri") : DeviceLocator {
        var nameCalls = 0
        override fun hasPermission() = true
        override suspend fun currentPosition() = position
        override suspend fun placeName(latitude: Double, longitude: Double): String? { nameCalls++; return name }
    }

    private val dao = FakeLocationDao()
    private val cache = FakeCacheDao()
    private val selection = FakeSelection()
    private val globalJson = Json.parseToJsonElement(
        """{"results":[{"id":683844,"name":"Braşov","latitude":45.64861,"longitude":25.60613,"country_code":"RO","country":"Romania","admin1":"distretto di Brașov"},
           {"id":3181913,"name":"Bra","latitude":44.69901,"longitude":7.85203,"country_code":"IT","country":"Italia","admin1":"Piemonte","admin2":"Provincia di Cuneo"}]}""",
    ) as JsonObject
    private val repo = LocationRepository(dao, cache, selection, FakeGeocoding(braJson, globalJson))

    private fun place(name: String, lat: Double, lon: Double) = PlaceResult(0, name, "Piemonte", null, "Italia", "IT", lat, lon)

    @Test fun searchPutsItalyFirstWithoutDuplicates() = runBlocking {
        val r = repo.search("Bra")
        assertEquals("Bra", r.first().name)
        assertEquals("Provincia di Cuneo, Piemonte", r.first().subtitle)
        assertEquals(1, r.count { it.name == "Bra" && it.countryCode == "IT" && it.admin2 == "Provincia di Cuneo" })
        assertEquals("Braşov", r.last().name)
        assertEquals("distretto di Brașov, Romania", r.last().subtitle)
    }

    @Test fun parserIgnoresEmptyResponse() {
        assertTrue(GeocodingParser.parse(Json.parseToJsonElement("""{"generationtime_ms":1.2}""") as JsonObject).isEmpty())
    }

    @Test fun addAppendsAndDeduplicates() = runBlocking {
        repo.ensureDefault() // Torino
        val bra = repo.add(place("Bra", 44.699, 7.852))
        val again = repo.add(place("Bra", 44.7, 7.853)) // a ~100 m
        assertEquals(bra, again)
        assertEquals(listOf("Torino", "Bra"), dao.getAll().map { it.name })
        assertEquals("Piemonte", dao.get(bra)!!.region)
    }

    @Test fun moveAndRemove() = runBlocking {
        repo.ensureDefault()
        val bra = repo.add(place("Bra", 44.699, 7.852))
        val carpi = repo.add(place("Carpi", 44.78, 10.88))
        repo.move(carpi, -1)
        assertEquals(listOf("Torino", "Carpi", "Bra"), dao.getAll().map { it.name })
        repo.move(carpi, -5) // si ferma in cima
        assertEquals(listOf("Carpi", "Torino", "Bra"), dao.getAll().map { it.name })

        selection.setSelectedLocationId(carpi)
        repo.remove(carpi)
        assertEquals(listOf("Torino", "Bra"), dao.getAll().map { it.name })
        assertEquals(listOf(0, 1), dao.getAll().map { it.position })
        assertEquals(listOf(carpi), cache.deleted)
        assertEquals("Torino", repo.selected.first()!!.name) // la selezione passa alla prima

        repo.remove(bra)
        val last = dao.getAll().single().id
        repo.remove(last) // l'ultima non si elimina
        assertEquals(1, dao.count())
    }

    @Test fun deviceLocationCreatedOnTopAndUpdatedOnlyWhenMoved() = runBlocking {
        repo.ensureDefault()
        val locator = FakeLocator(45.001 to 7.682)
        val id = repo.updateDevice(locator)!!
        assertEquals(listOf("Moncalieri", "Torino"), dao.getAll().map { it.name })
        assertTrue(dao.get(id)!!.isDevice)

        locator.position = 45.003 to 7.683 // ~200 m: nessuna scrittura, nessun nuovo nome
        assertEquals(id, repo.updateDevice(locator))
        assertEquals(1, locator.nameCalls)
        assertEquals(45.001, dao.get(id)!!.latitude, 0.0)

        locator.position = 44.699 to 7.852; locator.name = "Bra"
        assertEquals(id, repo.updateDevice(locator))
        assertEquals("Bra", dao.get(id)!!.name)
        assertEquals(1, dao.getAll().count { it.isDevice })

        locator.position = null
        assertNull(repo.updateDevice(locator))
    }

    @Test fun distance() {
        // Torino - Bra: circa 50 km in linea d'aria.
        val d = LocationRepository.distanceKm(45.0703, 7.6869, 44.699, 7.852)
        assertTrue(d in 40.0..50.0)
    }
}
