package com.rossweather.data.remote

import kotlinx.serialization.json.JsonObject
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Open-Meteo: gratuito per uso non commerciale, nessuna chiave, attribuzione CC BY 4.0.
 * https://open-meteo.com/en/docs
 *
 * Le risposte si leggono come [JsonObject]: con più modelli i nomi dei campi
 * cambiano (es. `temperature_2m_icon_seamless`), quindi una classe fissa non basta.
 */
interface OpenMeteoApi {

    @GET("v1/forecast")
    suspend fun forecast(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("current") current: String,
        @Query("hourly") hourly: String,
        @Query("daily") daily: String,
        @Query("minutely_15") minutely15: String? = null,
        @Query("forecast_days") forecastDays: Int = 14,
        @Query("forecast_minutely_15") forecastMinutely15: Int? = null,
        @Query("timezone") timezone: String = "auto",
        @Query("wind_speed_unit") windSpeedUnit: String = "kmh",
    ): JsonObject

    /** Variante senza `current`/`minutely_15`, per la chiamata multi-modello. */
    @GET("v1/forecast")
    suspend fun multiModel(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("hourly") hourly: String,
        @Query("daily") daily: String,
        @Query("models") models: String,
        @Query("forecast_days") forecastDays: Int = 14,
        @Query("timezone") timezone: String = "auto",
        @Query("wind_speed_unit") windSpeedUnit: String = "kmh",
    ): JsonObject

    /** Giorni passati (mese in corso) per il confronto con lo storico: chiamata leggera, al massimo ogni 6 ore. */
    @GET("v1/forecast")
    suspend fun recentDays(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("daily") daily: String = "temperature_2m_max,temperature_2m_min,precipitation_sum",
        @Query("past_days") pastDays: Int = 31,
        @Query("forecast_days") forecastDays: Int = 1,
        @Query("timezone") timezone: String = "auto",
    ): JsonObject

    companion object {
        const val BASE_URL = "https://api.open-meteo.com/"

        const val CURRENT = "temperature_2m,apparent_temperature,relative_humidity_2m,is_day," +
            "precipitation,weather_code,pressure_msl,wind_speed_10m,wind_direction_10m,wind_gusts_10m"
        const val HOURLY = "temperature_2m,precipitation_probability,precipitation,weather_code," +
            "is_day,wind_speed_10m,uv_index"
        const val DAILY = "weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum," +
            "precipitation_probability_max,sunrise,sunset,uv_index_max"
        const val MINUTELY_15 = "precipitation"

        const val MULTI_HOURLY = "temperature_2m,precipitation,wind_speed_10m"
        const val MULTI_DAILY = "temperature_2m_max,temperature_2m_min,precipitation_sum"
    }
}
