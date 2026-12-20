package com.rossweather.ui.air

import com.rossweather.weather.AirHour
import com.rossweather.weather.AirQuality
import com.rossweather.weather.AqiLevel
import com.rossweather.weather.Pollen
import com.rossweather.weather.PollenLevel
import com.rossweather.weather.Pollutant
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/** Scheda "Air quality" di Oggi, già calcolata e formattata. */
data class AirUi(
    val index: Int,
    val level: AqiLevel,
    /** "Moderate air quality" */
    val title: String,
    /** "Main pollutant: nitrogen dioxide" */
    val subtitle: String,
    /** "Poor from around 19:00 (PM2.5)" o "No worse for the rest of the day". */
    val outlook: String?,
    /** Indice delle prossime 24 ore (null = ora senza dato), per la striscia colorata. */
    val next24h: List<Int?>,
    /** Valori attuali: "PM2.5" to "21 µg/m³". */
    val pollutants: List<Pair<String, String>>,
    val pollen: List<PollenUi>,
    /** Quando non ci sono righe di polline: perché. */
    val pollenNote: String,
)

data class PollenUi(val pollen: Pollen, val level: PollenLevel, val label: String)

/** Riassunto di un giorno per il dettaglio giorno. */
data class AirDayUi(val index: Int, val level: AqiLevel, val text: String, val pollen: List<PollenUi>)

object AirPresenter {

    /** Dati più vecchi di così non si mostrano: meglio niente che un valore di ieri spacciato per attuale. */
    private const val MAX_AGE_MS = 6 * 60 * 60 * 1000L

    private fun time(h: AirHour): LocalDateTime? = runCatching { LocalDateTime.parse(h.time) }.getOrNull()

    fun present(air: AirQuality?, now: LocalDateTime, nowMillis: Long): AirUi? {
        if (air == null || nowMillis - air.fetchedAtMillis > MAX_AGE_MS) return null
        val hour = now.truncatedTo(ChronoUnit.HOURS)
        val start = air.hourly.indexOfFirst { time(it)?.let { t -> !t.isBefore(hour) } == true }
        if (start < 0) return null
        val current = air.hourly[start]
        val aqi = current.aqi ?: return null
        val level = AqiLevel.of(aqi)

        val restOfDay = air.hourly.drop(start + 1).filter { time(it)?.toLocalDate() == now.toLocalDate() && it.aqi != null }
        val worst = restOfDay.maxByOrNull { it.aqi!! }
        val outlook = when {
            restOfDay.isEmpty() -> null
            worst != null && AqiLevel.of(worst.aqi!!) > level -> {
                // Da quando si arriva al livello peggiore della giornata (più utile dell'ora del picco).
                val worstLevel = AqiLevel.of(worst.aqi)
                val from = restOfDay.first { AqiLevel.of(it.aqi!!) == worstLevel }
                "${worstLevel.label} from around ${from.time.substring(11, 16)}" + (mainPollutant(from)?.let { " (${it.short})" } ?: "")
            }
            else -> "No worse for the rest of the day"
        }

        val pollutants = listOfNotNull(
            current.pm25?.let { "PM2.5" to ugm3(it) },
            current.pm10?.let { "PM10" to ugm3(it) },
            current.no2?.let { "NO₂" to ugm3(it) },
            current.o3?.let { "Ozone" to ugm3(it) },
        )

        val today = air.hourly.filter { time(it)?.toLocalDate() == now.toLocalDate() }
        val pollen = pollenFor(today)
        val covered = today.any { it.pollen.isNotEmpty() }
        return AirUi(
            index = aqi,
            level = level,
            title = "${level.label} air quality",
            subtitle = mainPollutant(current)?.let { "Main pollutant: ${it.label}" } ?: "European air quality index",
            outlook = outlook,
            next24h = air.hourly.drop(start).take(24).map { it.aqi },
            pollutants = pollutants,
            pollen = pollen,
            pollenNote = if (covered) "No pollen in the air today" else "No pollen forecast for this place",
        )
    }

    /** Il sotto-indice più alto indica l'inquinante principale. */
    fun mainPollutant(h: AirHour): Pollutant? = listOfNotNull(
        h.aqiPm25?.let { Pollutant.PM25 to it },
        h.aqiPm10?.let { Pollutant.PM10 to it },
        h.aqiNo2?.let { Pollutant.NO2 to it },
        h.aqiO3?.let { Pollutant.O3 to it },
    ).maxByOrNull { it.second }?.first

    /** Pollini presenti nelle ore date: il picco di ogni tipo, dal più alto. */
    fun pollenFor(hours: List<AirHour>): List<PollenUi> =
        Pollen.entries.mapNotNull { p ->
            val peak = hours.mapNotNull { it.pollen[p] }.maxOrNull() ?: return@mapNotNull null
            p.level(peak)?.let { PollenUi(p, it, "${p.label} · ${it.label.lowercase()}") }
        }.sortedByDescending { it.level }

    /** Giorno del dettaglio: indice peggiore della giornata e pollini; null oltre l'orizzonte della previsione. */
    fun day(air: AirQuality?, date: String, nowMillis: Long): AirDayUi? {
        if (air == null || nowMillis - air.fetchedAtMillis > MAX_AGE_MS) return null
        val hours = air.hourly.filter { it.time.startsWith(date) }
        // Un giorno coperto solo in parte (le prime ore) darebbe un massimo falso.
        if (hours.count { it.aqi != null } < 12) return null
        val worst = hours.filter { it.aqi != null }.maxBy { it.aqi!! }
        val level = AqiLevel.of(worst.aqi!!)
        val text = "Worst around ${worst.time.substring(11, 16)}" + (mainPollutant(worst)?.let { ", mainly ${it.label}" } ?: "")
        return AirDayUi(worst.aqi, level, text, pollenFor(hours))
    }

    private fun ugm3(v: Double) = "${v.roundToInt()} µg/m³"
}
