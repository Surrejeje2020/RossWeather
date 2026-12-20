package com.rossweather.data

import com.rossweather.data.remote.ArchiveApi
import com.rossweather.data.remote.DailySeriesParser
import com.rossweather.data.remote.OpenMeteoApi
import com.rossweather.weather.ClimateData
import com.rossweather.weather.DailySeries
import com.rossweather.weather.SavedLocation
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
import java.io.File
import java.time.LocalDate
import kotlin.math.abs

/**
 * Storico climatico per località, in file JSON (uno per località) nella cartella dell'app.
 * L'archivio (1991 → fine dell'anno scorso) si scarica una volta sola, poi solo l'anno nuovo a gennaio;
 * i giorni recenti si riprendono al massimo ogni 6 ore. Solo dall'app in primo piano, mai in background.
 */
class ClimateRepository(
    private val archiveApi: ArchiveApi,
    private val forecastApi: OpenMeteoApi,
    private val dir: File,
    private val json: Json,
    private val clock: () -> Long = System::currentTimeMillis,
    private val today: () -> LocalDate = LocalDate::now,
) {
    private val cache = MutableStateFlow<Map<Long, ClimateData?>>(emptyMap())
    private val mutex = Mutex()

    fun observe(locationId: Long): Flow<ClimateData?> =
        cache.map { it[locationId] }
            .onStart { if (!cache.value.containsKey(locationId)) load(locationId) }
            .distinctUntilChanged()

    private suspend fun load(id: Long) {
        val data = withContext(Dispatchers.IO) {
            file(id).takeIf { it.exists() }?.let { f -> runCatching { json.decodeFromString(ClimateData.serializer(), f.readText()) }.getOrNull() }
        }
        cache.value = cache.value + (id to data)
    }

    /** Scarica quello che manca. Senza rete o con errori resta quello che c'è: nessuna eccezione. */
    suspend fun ensure(location: SavedLocation) = mutex.withLock {
        if (!cache.value.containsKey(location.id)) load(location.id)
        val old = cache.value[location.id]
        val lastYearEnd = LocalDate.of(today().year - 1, 12, 31)
        // "La mia posizione" può spostarsi: oltre ~15 km si ricomincia (ERA5 ha celle di ~25 km).
        val samePlace = old != null && near(old.archive, location)

        var archive = old?.archive?.takeIf { samePlace }
        try {
            archive = when {
                archive == null -> fetchArchive(location, LocalDate.of(START_YEAR, 1, 1), lastYearEnd)
                archive.endDate < lastYearEnd -> fetchArchive(location, archive.endDate.plusDays(1), lastYearEnd)?.let { append(archive!!, it) } ?: archive
                else -> archive
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
        if (archive == null) return@withLock

        var recent = old?.recent?.takeIf { samePlace }
        if (recent == null || clock() - recent.fetchedAtMillis > RECENT_MAX_AGE_MS) {
            try {
                recent = DailySeriesParser.parse(forecastApi.recentDays(location.latitude, location.longitude), clock()) ?: recent
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
        val data = ClimateData(archive, recent)
        if (data != old) {
            withContext(Dispatchers.IO) {
                dir.mkdirs()
                file(location.id).writeText(json.encodeToString(ClimateData.serializer(), data))
            }
            cache.value = cache.value + (location.id to data)
        }
    }

    fun forget(locationId: Long) {
        file(locationId).delete()
        cache.value = cache.value - locationId
    }

    private suspend fun fetchArchive(location: SavedLocation, from: LocalDate, to: LocalDate): DailySeries? {
        if (from > to) return null
        val o = archiveApi.daily(location.latitude, location.longitude, from.toString(), to.toString())
        // Le coordinate salvate sono quelle della località (quelle della risposta sono il centro della cella).
        return DailySeriesParser.parse(o, clock())?.copy(latitude = location.latitude, longitude = location.longitude)
    }

    private fun near(a: DailySeries, l: SavedLocation) = abs(a.latitude - l.latitude) < 0.15 && abs(a.longitude - l.longitude) < 0.2

    companion object {
        const val START_YEAR = 1991
        private const val RECENT_MAX_AGE_MS = 6 * 60 * 60 * 1000L

        /** Accoda [b] ad [a] (b comincia il giorno dopo la fine di a). */
        fun append(a: DailySeries, b: DailySeries): DailySeries {
            if (b.start != a.endDate.plusDays(1)) return a
            return a.copy(tMax = a.tMax + b.tMax, tMin = a.tMin + b.tMin, rain = a.rain + b.rain, fetchedAtMillis = b.fetchedAtMillis)
        }
    }

    private fun file(id: Long) = File(dir, "climate_$id.json")
}
