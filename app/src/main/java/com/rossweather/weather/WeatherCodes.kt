package com.rossweather.weather

/** Codici WMO usati da Open-Meteo, con descrizione italiana e icona. */
enum class WeatherIconKind { CLEAR, PARTLY_CLOUDY, CLOUDY, FOG, DRIZZLE, RAIN, SNOW, THUNDER }

object WeatherCodes {
    fun description(code: Int): String = when (code) {
        0 -> "Sereno"
        1 -> "Prevalentemente sereno"
        2 -> "Parzialmente nuvoloso"
        3 -> "Coperto"
        45 -> "Nebbia"
        48 -> "Nebbia con brina"
        51 -> "Pioviggine leggera"
        53 -> "Pioviggine"
        55 -> "Pioviggine intensa"
        56, 57 -> "Pioviggine gelata"
        61 -> "Pioggia debole"
        63 -> "Pioggia moderata"
        65 -> "Pioggia forte"
        66, 67 -> "Pioggia gelata"
        71 -> "Neve debole"
        73 -> "Neve moderata"
        75 -> "Neve forte"
        77 -> "Granelli di neve"
        80 -> "Rovesci deboli"
        81 -> "Rovesci"
        82 -> "Rovesci violenti"
        85 -> "Rovesci di neve deboli"
        86 -> "Rovesci di neve forti"
        95 -> "Temporale"
        96, 99 -> "Temporale con grandine"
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
        mmPerHour < 2.5 -> "debole"
        mmPerHour < 7.6 -> "moderata"
        else -> "forte"
    }
}
