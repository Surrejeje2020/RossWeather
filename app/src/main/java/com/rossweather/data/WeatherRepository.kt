package com.rossweather.data

import com.rossweather.data.local.ForecastCacheDao
import com.rossweather.data.local.ForecastCacheEntity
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
     */
    suspend fun refresh(location: SavedLocation) = coroutineScope {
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
        val now = clock()
        val forecast = OpenMeteoParser.parse(main.await(), multi.await(), models, now)
        val previous = cacheDao.get(location.id)?.let { decode(it.json) }
        // Se la chiamata multi-modello è fallita, si tengono i modelli della cache precedente.
        val merged = if (forecast.models.isEmpty() && previous != null) forecast.copy(models = previous.models) else forecast
        cacheDao.upsert(ForecastCacheEntity(location.id, json.encodeToString(Forecast.serializer(), merged), now))
    }

    private fun decode(text: String): Forecast? =
        runCatching { json.decodeFromString(Forecast.serializer(), text) }.getOrNull()
}
