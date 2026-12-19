package com.rossweather.weather

/** Codici WMO usati da Open-Meteo, con descrizione italiana e icona. */
enum class WeatherIconKind { CLEAR, PARTLY_CLOUDY, CLOUDY, FOG, DRIZZLE, RAIN, SNOW, THUNDER }

object WeatherCodes {
    fun description(code: Int): String = when (code) {
        0 -> "Clear"
        1 -> "Mainly clear"
        2 -> "Partly cloudy"
        3 -> "Overcast"
        45 -> "Fog"
        48 -> "Freezing fog"
        51 -> "Light drizzle"
        53 -> "Drizzle"
        55 -> "Heavy drizzle"
        56, 57 -> "Freezing drizzle"
        61 -> "Light rain"
        63 -> "Moderate rain"
        65 -> "Heavy rain"
        66, 67 -> "Freezing rain"
        71 -> "Light snow"
        73 -> "Moderate snow"
        75 -> "Heavy snow"
        77 -> "Snow grains"
        80 -> "Light showers"
        81 -> "Showers"
        82 -> "Violent showers"
        85 -> "Light snow showers"
        86 -> "Heavy snow showers"
        95 -> "Thunderstorm"
        96, 99 -> "Thunderstorm with hail"
        else -> "—"
    }

    fun icon(code: Int): WeatherIconKind = when (code) {
        0, 1 -> WeatherIconKind.CLEAR
        2 -> WeatherIconKind.PARTLY_CLOUDY
        3 -> WeatherIconKind.CLOUDY
        45, 48 -> WeatherIconKind.FOG
        51, 53, 55, 56, 57 -> WeatherIconKind.DRIZZLE
        61, 63, 65, 66, 67, 80, 81, 82 -> WeatherIconKind.RAIN
        71, 73, 75, 77, 85, 86 -> WeatherIconKind.SNOW
        95, 96, 99 -> WeatherIconKind.THUNDER
        else -> WeatherIconKind.CLOUDY
    }
}

/** Intensità di precipitazione in mm/h (soglie WMO approssimate). */
object RainIntensity {
    fun label(mmPerHour: Double): String = when {
        mmPerHour < 2.5 -> "light"
        mmPerHour < 7.6 -> "moderate"
        else -> "heavy"
    }
}
