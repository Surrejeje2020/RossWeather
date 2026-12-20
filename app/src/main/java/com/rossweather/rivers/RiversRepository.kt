package com.rossweather.rivers

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
 * Livelli dei fiumi di Arpa Piemonte: un file GeoJSON per stazione (circa 18 KB, ultimi 7 giorni ora per ora).
 * Si mostrano solo per le località in Piemonte; l'ultima risposta resta salvata in un file per stazione.
 */
class RiversRepository(
    private val http: OkHttpClient,
    private val json: Json,
    private val dir: File,
    private val stationsLoader: () -> String,
    /** Codice della zona di allerta della località ("Piem-L"), o null. */
    private val zoneAt: (Double, Double) -> String?,
    private val clock: () -> Long = System::currentTimeMillis,
    private val baseUrl: String = BASE_URL,
) {
    val stations: List<RiverStation> by lazy { Rivers.parseStations(stationsLoader(), json) }

    private val cache = MutableStateFlow<Map<String, RiverReading>>(emptyMap())
    private val loaded = mutableSetOf<String>()
    private val mutex = Mutex()

    /** Stazioni da mostrare per una località, con la distanza in km; vuoto fuori dal Piemonte. */
    suspend fun stationsFor(lat: Double, lon: Double): List<Pair<RiverStation, Double>> = withContext(Dispatchers.Default) {
        if (!Rivers.inPiedmont(zoneAt(lat, lon))) emptyList() else Rivers.near(stations, lat, lon)
    }

    fun observe(ids: List<String>): Flow<Map<String, RiverReading>> =
        cache.map { all -> all.filterKeys { it in ids } }
            .onStart { load(ids) }
            .distinctUntilChanged()

    private suspend fun load(ids: List<String>) = mutex.withLock {
        val missing = ids.filter { it !in loaded }
        if (missing.isEmpty()) return@withLock
        val read = withContext(Dispatchers.IO) {
            missing.mapNotNull { id ->
                file(id).takeIf { it.exists() }?.let { f -> runCatching { json.decodeFromString(RiverReading.serializer(), f.readText()) }.getOrNull() }
            }
        }
        loaded += missing
        cache.value = cache.value + read.associateBy { it.stationId }.filterKeys { it !in cache.value }
    }

    /** Scarica le stazioni con dati più vecchi di [maxAgeMs]. Gli errori lasciano i dati precedenti. */
    suspend fun refresh(ids: List<String>, maxAgeMs: Long = MAX_AGE_MS): Map<String, RiverReading> {
        load(ids)
        for (id in ids) {
            val old = cache.value[id]
            if (old != null && clock() - old.fetchedAtMillis < maxAgeMs) continue
            try {
                val fresh = fetch(id) ?: continue
                withContext(Dispatchers.IO) {
                    dir.mkdirs()
                    file(id).writeText(json.encodeToString(RiverReading.serializer(), fresh))
                }
                cache.value = cache.value + (id to fresh)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
        return cache.value.filterKeys { it in ids }
    }

    private suspend fun fetch(id: String): RiverReading? = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("$baseUrl$id.geojson").build()
        http.newCall(request).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            val o = json.parseToJsonElement(r.body.string()) as? JsonObject ?: return@use null
            Rivers.parse(o, clock())
        }
    }

    private fun file(id: String) = File(dir, "river_$id.json")

    companion object {
        const val BASE_URL = "https://www.arpa.piemonte.it/rischi_naturali/data/tr/idro/"
        /** I dati sono orari: più spesso di così non serve. */
        const val MAX_AGE_MS = 20 * 60 * 1000L
    }
}
