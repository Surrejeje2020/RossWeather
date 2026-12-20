package com.rossweather.data.remote

import com.rossweather.weather.DailySeries
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Archivio storico di Open-Meteo (rianalisi ERA5 di Copernicus, griglia ~25 km, qualche giorno di ritardo).
 * https://open-meteo.com/en/docs/historical-weather-api
 *
 * Attenzione al costo: Open-Meteo conta una richiesta lunga come più chiamate (circa una ogni 14 giorni di dati),
 * con un limite di 10.000 al giorno. Per questo si scarica una volta sola per località e solo dal 1991.
 */
interface ArchiveApi {
    @GET("v1/archive")
    suspend fun daily(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("start_date") startDate: String,
        @Query("end_date") endDate: String,
        @Query("daily") daily: String = DAILY,
        @Query("models") models: String = "era5",
        @Query("timezone") timezone: String = "auto",
    ): JsonObject

    companion object {
        const val BASE_URL = "https://archive-api.open-meteo.com/"
        const val DAILY = "temperature_2m_max,temperature_2m_min,precipitation_sum"
    }
}

/** Risposta "daily" (archivio o previsioni con past_days) → [DailySeries]. I giorni senza massima in coda si tolgono. */
object DailySeriesParser {
    fun parse(o: JsonObject, fetchedAtMillis: Long): DailySeries? {
        val d = o["daily"] as? JsonObject ?: return null
        fun floats(k: String): List<Float?> = ((d[k] as? JsonArray) ?: JsonArray(emptyList()))
            .map { (it as? JsonPrimitive)?.takeUnless { p -> p is JsonNull }?.doubleOrNull?.toFloat() }
        val time = ((d["time"] as? JsonArray) ?: return null).map { (it as JsonPrimitive).content }
        if (time.isEmpty()) return null
        var max = floats("temperature_2m_max")
        val last = max.indexOfLast { it != null }
        if (last < 0) return null
        max = max.take(last + 1)
        return DailySeries(
            latitude = (o["latitude"] as? JsonPrimitive)?.doubleOrNull ?: 0.0,
            longitude = (o["longitude"] as? JsonPrimitive)?.doubleOrNull ?: 0.0,
            startDate = time.first(),
            tMax = max,
            tMin = floats("temperature_2m_min").take(last + 1),
            rain = floats("precipitation_sum").take(last + 1),
            fetchedAtMillis = fetchedAtMillis,
        )
    }
}
