package com.rossweather.observations

import com.rossweather.rivers.Rivers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

/**
 * Misure delle stazioni meteo di Arpa Piemonte (un GeoJSON per stazione e grandezza, circa 20 KB,
 * ultimi 7 giorni ora per ora). Solo per le località in Piemonte e solo dall'app in primo piano.
 */
class ObservationsRepository(
    private val http: OkHttpClient,
    private val json: Json,
    private val dir: File,
    private val stationsLoader: () -> String,
    /** Codice della zona di allerta della località ("Piem-L"), o null. */
    private val zoneAt: (Double, Double) -> String?,
    private val clock: () -> Long = System::currentTimeMillis,
    private val baseUrl: String = BASE_URL,
) {
    val stations: List<WeatherStation> by lazy { Observations.parseStations(stationsLoader(), json) }

    private val cache = MutableStateFlow<Map<String, ObsSeries>>(emptyMap())
    private val loaded = mutableSetOf<String>()
    private val mutex = Mutex()

    /** Stazioni per la località; null fuori dal Piemonte o senza stazioni utili. */
    suspend fun pickFor(lat: Double, lon: Double, elevation: Double?): StationPick? = withContext(Dispatchers.Default) {
        if (!Rivers.inPiedmont(zoneAt(lat, lon))) return@withContext null
        Observations.pick(stations, lat, lon, elevation).takeIf { !it.isEmpty }
    }

    fun observe(keys: List<ObsKey>): Flow<Map<String, ObsSeries>> {
        val ids = keys.map { it.id }.toSet()
        return cache.map { all -> all.filterKeys { it in ids } }
            .onStart { load(ids) }
            .distinctUntilChanged()
    }

    private suspend fun load(ids: Set<String>) = mutex.withLock {
        val missing = ids.filter { it !in loaded }
        if (missing.isEmpty()) return@withLock
        val read = withContext(Dispatchers.IO) {
            missing.mapNotNull { id ->
                file(id).takeIf { it.exists() }?.let { f -> runCatching { json.decodeFromString(ObsSeries.serializer(), f.readText()) }.getOrNull() }
                    ?.let { id to it }
            }
        }
        loaded += missing
        cache.value = cache.value + read.toMap().filterKeys { it !in cache.value }
    }

    /** Scarica in parallelo le serie più vecchie di [maxAgeMs]; gli errori lasciano i dati precedenti. */
    suspend fun refresh(keys: List<ObsKey>, maxAgeMs: Long = MAX_AGE_MS) {
        load(keys.map { it.id }.toSet())
        val stale = keys.filter { k -> cache.value[k.id]?.let { clock() - it.fetchedAtMillis >= maxAgeMs } ?: true }
        val fresh = coroutineScope {
            stale.map { k ->
                async {
                    try {
                        fetch(k)?.let { k.id to it }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                }
            }.awaitAll().filterNotNull().toMap()
        }
        if (fresh.isEmpty()) return
        withContext(Dispatchers.IO) {
            dir.mkdirs()
            fresh.forEach { (id, s) -> file(id).writeText(json.encodeToString(ObsSeries.serializer(), s)) }
        }
        cache.value = cache.value + fresh
    }

    private suspend fun fetch(k: ObsKey): ObsSeries? = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("$baseUrl${k.param.path}/${k.stationId}.geojson").build()
        http.newCall(request).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            val o = json.parseToJsonElement(r.body.string()) as? JsonObject ?: return@use null
            Observations.parse(o, k.param.path, clock())
        }
    }

    private fun file(id: String) = File(dir, "obs_" + id.replace('/', '_') + ".json")

    companion object {
        const val BASE_URL = "https://www.arpa.piemonte.it/rischi_naturali/data/tr/"
        /** I dati sono orari: più spesso di così non serve. */
        const val MAX_AGE_MS = 20 * 60 * 1000L
    }
}
