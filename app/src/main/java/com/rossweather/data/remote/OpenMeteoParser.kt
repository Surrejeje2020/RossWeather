package com.rossweather.data.remote

import com.rossweather.weather.CurrentConditions
import com.rossweather.weather.DailyPoint
import com.rossweather.weather.Forecast
import com.rossweather.weather.HourlyPoint
import com.rossweather.weather.MinutelyPoint
import com.rossweather.weather.ModelForecast
import com.rossweather.weather.WeatherModel
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

/** Traduce le risposte JSON di Open-Meteo nel modello dati unico. */
object OpenMeteoParser {

    /**
     * @param main risposta "best match" (current, hourly, daily, minutely_15)
     * @param multi risposta con il parametro `models`, oppure null se non disponibile
     */
    fun parse(main: JsonObject, multi: JsonObject?, models: List<WeatherModel>, fetchedAtMillis: Long): Forecast {
        val current = main.obj("current") ?: error("Risposta senza 'current'")
        val hourly = main.obj("hourly") ?: error("Risposta senza 'hourly'")
        val daily = main.obj("daily") ?: error("Risposta senza 'daily'")
        val minutely = main.obj("minutely_15")

        val hTime = hourly.strings("time")
        val hTemp = hourly.doubles("temperature_2m")
        val hProb = hourly.doubles("precipitation_probability")
        val hPrec = hourly.doubles("precipitation")
        val hCode = hourly.doubles("weather_code")
        val hDay = hourly.doubles("is_day")
        val hWind = hourly.doubles("wind_speed_10m")
        val hUv = hourly.doubles("uv_index")

        val dDate = daily.strings("time")
        val dMax = daily.doubles("temperature_2m_max")
        val dMin = daily.doubles("temperature_2m_min")
        val dCode = daily.doubles("weather_code")
        val dSum = daily.doubles("precipitation_sum")
        val dProb = daily.doubles("precipitation_probability_max")
        val dRise = daily.strings("sunrise")
        val dSet = daily.strings("sunset")
        val dUv = daily.doubles("uv_index_max")

        return Forecast(
            latitude = main.double("latitude") ?: 0.0,
            longitude = main.double("longitude") ?: 0.0,
            timezone = main.string("timezone") ?: "UTC",
            utcOffsetSeconds = main.int("utc_offset_seconds") ?: 0,
            fetchedAtMillis = fetchedAtMillis,
            elevation = main.double("elevation"),
            current = CurrentConditions(
                time = current.string("time") ?: "",
                temperature = current.double("temperature_2m") ?: Double.NaN,
                apparentTemperature = current.double("apparent_temperature") ?: Double.NaN,
                weatherCode = current.int("weather_code") ?: -1,
                isDay = (current.int("is_day") ?: 1) == 1,
                windSpeedKmh = current.double("wind_speed_10m") ?: 0.0,
                windGustsKmh = current.double("wind_gusts_10m"),
                windDirectionDeg = current.double("wind_direction_10m"),
                humidityPercent = current.double("relative_humidity_2m"),
                pressureHpa = current.double("pressure_msl"),
                precipitationMm = current.double("precipitation"),
            ),
            hourly = hTime.mapIndexed { i, t ->
                HourlyPoint(
                    time = t ?: "",
                    temperature = hTemp.getOrNull(i),
                    precipitationProbability = hProb.getOrNull(i),
                    precipitationMm = hPrec.getOrNull(i),
                    weatherCode = hCode.getOrNull(i)?.toInt(),
                    isDay = hDay.getOrNull(i)?.let { it >= 1.0 },
                    windSpeedKmh = hWind.getOrNull(i),
                    uvIndex = hUv.getOrNull(i),
                )
            },
            daily = dDate.mapIndexed { i, d ->
                DailyPoint(
                    date = d ?: "",
                    temperatureMax = dMax.getOrNull(i),
                    temperatureMin = dMin.getOrNull(i),
                    weatherCode = dCode.getOrNull(i)?.toInt(),
                    precipitationSumMm = dSum.getOrNull(i),
                    precipitationProbabilityMax = dProb.getOrNull(i),
                    sunrise = dRise.getOrNull(i),
                    sunset = dSet.getOrNull(i),
                    uvIndexMax = dUv.getOrNull(i),
                )
            },
            minutely15 = minutely?.let { m ->
                val t = m.strings("time")
                val p = m.doubles("precipitation")
                t.mapIndexed { i, s -> MinutelyPoint(s ?: "", p.getOrNull(i)) }
            } ?: emptyList(),
            models = multi?.let { parseModels(it, models) } ?: emptyList(),
        )
    }

    /**
     * Con più modelli Open-Meteo aggiunge il nome del modello come suffisso:
     * `temperature_2m_max_ecmwf_ifs025`. Un modello assente dalla risposta viene scartato.
     */
    fun parseModels(multi: JsonObject, models: List<WeatherModel>): List<ModelForecast> {
        val hourly = multi.obj("hourly") ?: return emptyList()
        val daily = multi.obj("daily") ?: return emptyList()
        val hTime = hourly.strings("time").map { it ?: "" }
        val dDate = daily.strings("time").map { it ?: "" }
        return models.mapNotNull { m ->
            val s = "_" + m.apiId
            val hTemp = hourly.doubles("temperature_2m$s")
            val dMax = daily.doubles("temperature_2m_max$s")
            if (hTemp.all { it == null } && dMax.all { it == null }) return@mapNotNull null
            ModelForecast(
                model = m,
                hourlyTime = hTime,
                hourlyTemperature = hTemp,
                hourlyPrecipitation = hourly.doubles("precipitation$s"),
                hourlyWindSpeed = hourly.doubles("wind_speed_10m$s"),
                dailyDate = dDate,
                dailyTemperatureMax = dMax,
                dailyTemperatureMin = daily.doubles("temperature_2m_min$s"),
                dailyPrecipitationSum = daily.doubles("precipitation_sum$s"),
            )
        }
    }

    private fun JsonObject.obj(key: String): JsonObject? = (this[key] as? JsonObject)
    private fun JsonObject.prim(key: String): JsonPrimitive? = (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }
    private fun JsonObject.string(key: String): String? = prim(key)?.content
    private fun JsonObject.double(key: String): Double? = prim(key)?.doubleOrNull
    private fun JsonObject.int(key: String): Int? = prim(key)?.let { it.intOrNull ?: it.doubleOrNull?.toInt() }

    private fun JsonObject.array(key: String): JsonArray = (this[key] as? JsonArray) ?: JsonArray(emptyList())
    private fun JsonObject.doubles(key: String): List<Double?> =
        array(key).map { (it as? JsonPrimitive)?.takeUnless { p -> p is JsonNull }?.doubleOrNull }
    private fun JsonObject.strings(key: String): List<String?> =
        array(key).map { (it as? JsonPrimitive)?.takeUnless { p -> p is JsonNull }?.content }

}
