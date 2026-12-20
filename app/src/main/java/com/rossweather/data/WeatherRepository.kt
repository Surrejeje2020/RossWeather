package com.rossweather.data

import com.rossweather.data.local.ForecastCacheDao
import com.rossweather.data.local.ForecastCacheEntity
import com.rossweather.data.remote.AirQualityApi
import com.rossweather.data.remote.AirQualityParser
import com.rossweather.data.remote.OpenMeteoApi
import com.rossweather.data.remote.OpenMeteoParser
import com.rossweather.weather.Forecast
import com.rossweather.weather.SavedLocation
import com.rossweather.weather.WeatherModel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/**
 * Previsioni: la UI osserva sempre la cache (Room); [refresh] scarica da Open-Meteo
 * e aggiorna la cache. Così la schermata parte subito dagli ultimi dati e funziona offline.
 */
class WeatherRepository(
    private val api: OpenMeteoApi,
    private val cacheDao: ForecastCacheDao,
    private val json: Json,
    private val airApi: AirQualityApi? = null,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    val models: List<WeatherModel> = WeatherModel.entries

    fun observe(locationId: Long): Flow<Forecast?> =
        cacheDao.observe(locationId).map { entity -> entity?.let { decode(it.json) } }

    suspend fun cachedAt(locationId: Long): Long? = cacheDao.get(locationId)?.fetchedAtMillis

    /**
     * Due chiamate in parallelo: "best match" per il meteo attuale e le probabilità di pioggia
     * (non tutti i modelli singoli le forniscono), più una chiamata con il parametro `models`
     * per il confronto. Se fallisce solo quella multi-modello, si salva comunque il resto.
     *
     * [withModels] false (lavori in background, ogni mezz'ora): solo la prima chiamata, i modelli restano
     * quelli della cache. Meno dati e batteria; il confronto si aggiorna quando si apre l'app.
     */
    suspend fun refresh(location: SavedLocation, withModels: Boolean = true) = coroutineScope {
        val main = async {
            api.forecast(
                latitude = location.latitude,
                longitude = location.longitude,
                current = OpenMeteoApi.CURRENT,
                hourly = OpenMeteoApi.HOURLY,
                daily = OpenMeteoApi.DAILY,
                minutely15 = OpenMeteoApi.MINUTELY_15,
                forecastMinutely15 = 8, // prossime 2 ore
            )
        }
        val multi = async {
            if (!withModels) return@async null
            runCatching<JsonObject> {
                api.multiModel(
                    latitude = location.latitude,
                    longitude = location.longitude,
                    hourly = OpenMeteoApi.MULTI_HOURLY,
                    daily = OpenMeteoApi.MULTI_DAILY,
                    models = models.joinToString(",") { it.apiId },
                )
            }.getOrNull()
        }
        val previous = cacheDao.get(location.id)?.let { decode(it.json) }
        // Aria: si aggiorna ogni ora (i dati CAMS sono orari); se il servizio non risponde resta quella in cache.
        val air = async {
            val old = previous?.air
            if (airApi == null || (old != null && clock() - old.fetchedAtMillis < AIR_MAX_AGE_MS)) return@async old
            runCatching { AirQualityParser.parse(airApi.airQuality(location.latitude, location.longitude), clock()) }
                .getOrNull()?.takeIf { it.hourly.isNotEmpty() } ?: old
        }
        val now = clock()
        val forecast = OpenMeteoParser.parse(main.await(), multi.await(), models, now).copy(air = air.await())
        // Se la chiamata multi-modello è fallita, si tengono i modelli della cache precedente.
        val merged = when {
            forecast.models.isNotEmpty() -> forecast.copy(modelsFetchedAtMillis = now)
            previous != null -> forecast.copy(models = previous.models, modelsFetchedAtMillis = previous.modelsFetchedAtMillis)
            else -> forecast
        }
        cacheDao.upsert(ForecastCacheEntity(location.id, json.encodeToString(Forecast.serializer(), merged), now))
    }

    /**
     * Per i lavori in background: scarica solo se la cache ha più di [maxAgeMs]. Il confronto tra modelli
     * si riscarica solo se ha più di 6 ore. Senza rete restano i dati in cache (nessuna eccezione).
     */
    suspend fun refreshIfStale(location: SavedLocation, maxAgeMs: Long) {
        val cached = cacheDao.get(location.id)
        val now = clock()
        if (cached != null && now - cached.fetchedAtMillis <= maxAgeMs) return
        val modelsAt = cached?.let { decode(it.json) }?.modelsFetchedAtMillis ?: 0L
        try {
            refresh(location, withModels = now - modelsAt > MODELS_MAX_AGE_MS)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            // Senza rete restano i dati in cache.
        }
    }

    companion object {
        private const val MODELS_MAX_AGE_MS = 6 * 60 * 60 * 1000L
        private const val AIR_MAX_AGE_MS = 55 * 60 * 1000L
    }

    private fun decode(text: String): Forecast? =
        runCatching { json.decodeFromString(Forecast.serializer(), text) }.getOrNull()
}
