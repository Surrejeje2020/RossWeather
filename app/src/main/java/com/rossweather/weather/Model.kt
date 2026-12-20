package com.rossweather.weather

import kotlinx.serialization.Serializable

/**
 * Modello dati unico, indipendente dalla fonte. I repository traducono le
 * risposte dei fornitori (oggi Open-Meteo) in queste classi; la UI e la cache
 * conoscono solo queste.
 *
 * Gli orari sono stringhe ISO locali ("2026-12-18T14:00") nel fuso della località,
 * come le restituisce Open-Meteo con timezone=auto.
 */
@Serializable
data class Forecast(
    val latitude: Double,
    val longitude: Double,
    val timezone: String,
    val utcOffsetSeconds: Int,
    /** Istante (epoch ms) in cui i dati sono stati scaricati. */
    val fetchedAtMillis: Long,
    val current: CurrentConditions,
    val hourly: List<HourlyPoint>,
    val daily: List<DailyPoint>,
    /** Precipitazione a passi di 15 minuti: base del "nowcast" breve. */
    val minutely15: List<MinutelyPoint>,
    /** Serie per singolo modello, usate per incertezza e affidabilità. */
    val models: List<ModelForecast>,
    /** Quando è stato scaricato il confronto tra modelli (i lavori in background a volte non lo riscaricano). */
    val modelsFetchedAtMillis: Long? = null,
    /** Qualità dell'aria e pollini; null se non ancora scaricati (o se il servizio non ha risposto). */
    val air: AirQuality? = null,
    /** Quota del punto di previsione in metri (dato di Open-Meteo). */
    val elevation: Double? = null,
)

@Serializable
data class CurrentConditions(
    val time: String,
    val temperature: Double,
    val apparentTemperature: Double,
    val weatherCode: Int,
    val isDay: Boolean,
    val windSpeedKmh: Double,
    val windGustsKmh: Double?,
    val windDirectionDeg: Double?,
    val humidityPercent: Double?,
    val pressureHpa: Double?,
    val precipitationMm: Double?,
)

@Serializable
data class HourlyPoint(
    val time: String,
    val temperature: Double?,
    val precipitationProbability: Double?,
    val precipitationMm: Double?,
    val weatherCode: Int?,
    val isDay: Boolean?,
    val windSpeedKmh: Double?,
    val uvIndex: Double?,
)

@Serializable
data class DailyPoint(
    /** "2026-12-18" */
    val date: String,
    val temperatureMax: Double?,
    val temperatureMin: Double?,
    val weatherCode: Int?,
    val precipitationSumMm: Double?,
    val precipitationProbabilityMax: Double?,
    val sunrise: String?,
    val sunset: String?,
    val uvIndexMax: Double?,
)

@Serializable
data class MinutelyPoint(
    val time: String,
    val precipitationMm: Double?,
)

/** Previsione di un singolo modello numerico. I valori mancanti (oltre l'orizzonte del modello) sono null. */
@Serializable
data class ModelForecast(
    val model: WeatherModel,
    val hourlyTime: List<String>,
    val hourlyTemperature: List<Double?>,
    val hourlyPrecipitation: List<Double?>,
    val hourlyWindSpeed: List<Double?>,
    val dailyDate: List<String>,
    val dailyTemperatureMax: List<Double?>,
    val dailyTemperatureMin: List<Double?>,
    val dailyPrecipitationSum: List<Double?>,
)

/**
 * Modelli confrontati. [apiId] è il nome usato nel parametro `models` di Open-Meteo:
 * se Open-Meteo rinomina un modello, basta cambiarlo qui.
 */
@Serializable
enum class WeatherModel(val apiId: String, val label: String, val description: String) {
    ECMWF("ecmwf_ifs", "ECMWF IFS", "European, 9 km"),
    ICON("icon_seamless", "ICON", "German (DWD)"),
    GFS("gfs_seamless", "GFS", "American (NOAA)"),
    METEO_FRANCE("meteofrance_seamless", "Météo-France", "AROME / ARPEGE"),
}

@Serializable
data class SavedLocation(
    val id: Long,
    val name: String,
    val region: String?,
    val latitude: Double,
    val longitude: Double,
    /** true per "La mia posizione": coordinate aggiornate dal GPS a ogni aggiornamento. */
    val isDevice: Boolean = false,
)

/** Risultato della ricerca di una località per nome. */
data class PlaceResult(
    val id: Long,
    val name: String,
    val admin1: String?,
    val admin2: String?,
    val country: String?,
    val countryCode: String?,
    val latitude: Double,
    val longitude: Double,
) {
    /** "Provincia di Cuneo, Piemonte" per l'Italia, "Romania" per l'estero. */
    val subtitle: String
        get() = if (countryCode == "IT") listOfNotNull(admin2, admin1).distinct().joinToString(", ")
        else listOfNotNull(admin1, country).distinct().joinToString(", ")
}
