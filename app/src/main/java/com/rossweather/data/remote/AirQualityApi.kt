package com.rossweather.data.remote

import com.rossweather.weather.AirHour
import com.rossweather.weather.AirQuality
import com.rossweather.weather.Pollen
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Open-Meteo Air Quality: dati CAMS (Copernicus), gratuito per uso non commerciale, senza chiave.
 * https://open-meteo.com/en/docs/air-quality-api
 * Gli inquinanti arrivano a circa 4-5 giorni, i pollini a circa 3 e solo in Europa.
 */
interface AirQualityApi {
    @GET("v1/air-quality")
    suspend fun airQuality(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("hourly") hourly: String = HOURLY,
        @Query("forecast_days") forecastDays: Int = 5,
        @Query("timezone") timezone: String = "auto",
    ): JsonObject

    companion object {
        const val BASE_URL = "https://air-quality-api.open-meteo.com/"
        val HOURLY = (
            listOf(
                "european_aqi", "european_aqi_pm2_5", "european_aqi_pm10", "european_aqi_nitrogen_dioxide", "european_aqi_ozone",
                "pm2_5", "pm10", "nitrogen_dioxide", "ozone",
            ) + Pollen.entries.map { it.apiId }
            ).joinToString(",")
    }
}

object AirQualityParser {
    fun parse(o: JsonObject, fetchedAtMillis: Long): AirQuality {
        val h = o["hourly"] as? JsonObject ?: error("Risposta senza 'hourly'")
        fun doubles(k: String): List<Double?> = ((h[k] as? JsonArray) ?: JsonArray(emptyList()))
            .map { (it as? JsonPrimitive)?.takeUnless { p -> p is JsonNull }?.doubleOrNull }
        val time = ((h["time"] as? JsonArray) ?: JsonArray(emptyList())).map { (it as? JsonPrimitive)?.content.orEmpty() }
        val aqi = doubles("european_aqi")
        val aPm25 = doubles("european_aqi_pm2_5")
        val aPm10 = doubles("european_aqi_pm10")
        val aNo2 = doubles("european_aqi_nitrogen_dioxide")
        val aO3 = doubles("european_aqi_ozone")
        val pm25 = doubles("pm2_5")
        val pm10 = doubles("pm10")
        val no2 = doubles("nitrogen_dioxide")
        val o3 = doubles("ozone")
        val pollen = Pollen.entries.associateWith { doubles(it.apiId) }
        val hours = time.indices.map { i ->
            AirHour(
                time = time[i],
                aqi = aqi.getOrNull(i)?.toInt(),
                aqiPm25 = aPm25.getOrNull(i)?.toInt(),
                aqiPm10 = aPm10.getOrNull(i)?.toInt(),
                aqiNo2 = aNo2.getOrNull(i)?.toInt(),
                aqiO3 = aO3.getOrNull(i)?.toInt(),
                pm25 = pm25.getOrNull(i),
                pm10 = pm10.getOrNull(i),
                no2 = no2.getOrNull(i),
                o3 = o3.getOrNull(i),
                pollen = pollen.mapNotNull { (p, v) -> v.getOrNull(i)?.let { p to it } }.toMap(),
            )
        }
        // Le ultime ore della risposta possono essere tutte vuote: si tolgono.
        return AirQuality(fetchedAtMillis, hours.dropLastWhile { it.aqi == null && it.pollen.isEmpty() })
    }
}
