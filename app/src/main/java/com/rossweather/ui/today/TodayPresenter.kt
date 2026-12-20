package com.rossweather.ui.today

import com.rossweather.ui.climate.ClimatePresenter
import com.rossweather.weather.ClimateData
import com.rossweather.ui.air.AirPresenter
import com.rossweather.ui.air.AirUi
import com.rossweather.ui.common.deg
import com.rossweather.ui.common.degDelta
import com.rossweather.ui.common.rainText
import com.rossweather.ui.common.windText
import com.rossweather.ui.common.percent
import com.rossweather.ui.common.shortWeekday
import com.rossweather.weather.Forecast
import com.rossweather.weather.RainIntensity
import com.rossweather.weather.Reliability
import com.rossweather.weather.ReliabilityLevel
import com.rossweather.weather.WeatherCodes
import com.rossweather.weather.WeatherIconKind
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/** Tutto ciò che la schermata Oggi mostra, già calcolato e formattato. Logica pura, testabile. */
data class TodayUi(
    val temperature: String,
    val condition: String,
    val conditionIcon: WeatherIconKind,
    val feelsLine: String,
    val reliability: ReliabilityUi,
    val rain: RainUi,
    val hours: List<HourUi>,
    val days: List<DayUi>,
    val details: List<DetailUi>,
    val air: AirUi? = null,
    /** "2° above normal for 20 December"; null senza storico. */
    val climateLine: String? = null,
    /** Testo della scheda Climate ("December so far: …"); null senza storico. */
    val climateCard: String? = null,
)

data class ReliabilityUi(val title: String, val subtitle: String, val dots: Int)

data class RainUi(
    val title: String,
    val amount: String,
    /** Valori 0..1 per l'altezza delle barre; null = barra vuota. */
    val bars: List<Float>,
    val labels: List<String>,
)

data class HourUi(val label: String, val temperature: String, val icon: WeatherIconKind?, val probability: Float, val probabilityText: String)

data class DayUi(
    /** "2026-12-26": per aprire il confronto tra modelli su quel giorno. */
    val date: String,
    val label: String,
    val dayOfMonth: String,
    val min: String,
    val max: String,
    /** Inizio e ampiezza della barra min-max, come frazione dell'intervallo dei 14 giorni. */
    val barStart: Float,
    val barWidth: Float,
    val reliability: ReliabilityLevel?,
)

data class DetailUi(val kind: DetailKind, val label: String, val value: String)

enum class DetailKind { WIND, UV, HUMIDITY, PRESSURE, SUNRISE, SUNSET }

object TodayPresenter {

    /** Sotto questa soglia (mm in 15 minuti) la pioggia non si considera. */
    const val RAIN_THRESHOLD_MM_15 = 0.05

    fun present(f: Forecast, now: LocalDateTime, nowMillis: Long = System.currentTimeMillis(), climate: ClimateData? = null): TodayUi {
        val c = f.current
        val today = f.daily.firstOrNull { it.date == now.toLocalDate().toString() } ?: f.daily.firstOrNull()
        return TodayUi(
            temperature = c.temperature.deg(),
            condition = WeatherCodes.description(c.weatherCode),
            conditionIcon = WeatherCodes.icon(c.weatherCode),
            feelsLine = "Feels like ${c.apparentTemperature.deg()} · High ${today?.temperatureMax.deg()} · Low ${today?.temperatureMin.deg()}",
            reliability = reliability(f, now.toLocalDate()),
            rain = rain(f, now),
            hours = hours(f, now),
            days = days(f, now.toLocalDate()),
            details = details(f, today),
            air = AirPresenter.present(f.air, now, nowMillis),
            climateLine = ClimatePresenter.todayLine(f, climate, now.toLocalDate()),
            climateCard = climate?.let { ClimatePresenter.cardLine(it, now.toLocalDate()) },
        )
    }

    fun reliability(f: Forecast, date: LocalDate): ReliabilityUi {
        val r = Reliability.forDay(f.models, date.toString())
            ?: return ReliabilityUi("Reliability not available", "Model comparison not downloaded yet", 0)
        val tol = Reliability.AGREEMENT_TOLERANCE.degDelta()
        return ReliabilityUi(
            title = "${r.level.label} reliability",
            subtitle = "${r.agreeingCount} of ${r.modelCount} models agree within ±$tol",
            dots = when (r.level) { ReliabilityLevel.HIGH -> 3; ReliabilityLevel.MEDIUM -> 2; ReliabilityLevel.LOW -> 1 },
        )
    }

    /** Precipitazione (mm per 15 min) delle prossime 2 ore, dal quarto d'ora in corso. */
    fun next2h(f: Forecast, now: LocalDateTime): List<Double> {
        val slotStart = now.truncatedTo(ChronoUnit.HOURS).plusMinutes((now.minute / 15) * 15L)
        return f.minutely15
            .filter { runCatching { !LocalDateTime.parse(it.time).isBefore(slotStart) }.getOrDefault(false) }
            .take(8)
            .map { it.precipitationMm ?: 0.0 }
    }

    /** Sopra questa probabilità oraria la pioggia si dà come possibile anche se i quarti d'ora sono a zero. */
    const val POSSIBLE_RAIN_PROBABILITY = 50.0

    /**
     * Probabilità massima di pioggia nell'ora in corso e nelle due successive, se supera la soglia.
     * Open-Meteo può dare codice "pioggia debole" e probabilità alta con quantità 0,0 mm: meglio non dire "niente pioggia".
     */
    fun possibleRain(f: Forecast, now: LocalDateTime): Int? {
        val start = now.truncatedTo(ChronoUnit.HOURS)
        val end = start.plusHours(2)
        return f.hourly
            .filter { h -> runCatching { LocalDateTime.parse(h.time) }.getOrNull()?.let { !it.isBefore(start) && !it.isAfter(end) } == true }
            .mapNotNull { it.precipitationProbability }
            .maxOrNull()
            ?.takeIf { it >= POSSIBLE_RAIN_PROBABILITY }
            ?.roundToInt()
    }

    /** Testo breve per il radar: "Arriva in ~30 min", "In corso", "Niente in 2 h"; null se mancano dati. */
    fun rainEta(f: Forecast, now: LocalDateTime): String? {
        val values = next2h(f, now)
        if (values.isEmpty()) return null
        val first = values.indexOfFirst { it >= RAIN_THRESHOLD_MM_15 }
        return when {
            first < 0 -> possibleRain(f, now)?.let { "Possible ($it%)" } ?: "None in 2 h"
            first == 0 -> "Raining now"
            else -> "Arriving in ~${first * 15} min"
        }
    }

    fun rain(f: Forecast, now: LocalDateTime): RainUi {
        val values = next2h(f, now)
        if (values.isEmpty()) {
            return RainUi("Rain for the next hours not available", "", emptyList(), listOf("Now", "+1 h", "+2 h"))
        }
        val first = values.indexOfFirst { it >= RAIN_THRESHOLD_MM_15 }
        val title = when {
            first < 0 -> possibleRain(f, now)?.let { "Rain possible in the next 2 hours ($it%)" }
                ?: "No rain in the next 2 hours"
            else -> {
                // Intensità: picco dei 15 minuti successivi all'inizio, convertito in mm/h.
                val peak = values.drop(first).take(4).max() * 4
                val kind = RainIntensity.label(peak)
                if (first == 0) "${kind.replaceFirstChar { it.uppercase() }} rain now" else "${kind.replaceFirstChar { it.uppercase() }} rain in ${first * 15} min"
            }
        }
        val nextHour = values.take(4).sum()
        val max = values.max().coerceAtLeast(0.5)
        return RainUi(
            title = title,
            amount = if (nextHour >= 0.1) "${nextHour.rainText()} in 1 h" else "",
            bars = values.map { (it / max).toFloat().coerceIn(0f, 1f) },
            labels = listOf("Now", "+1 h", "+2 h"),
        )
    }

    fun hours(f: Forecast, now: LocalDateTime, count: Int = 48): List<HourUi> {
        val hourStart = now.truncatedTo(ChronoUnit.HOURS)
        val start = f.hourly.indexOfFirst {
            runCatching { !LocalDateTime.parse(it.time).isBefore(hourStart) }.getOrDefault(false)
        }
        if (start < 0) return emptyList()
        return f.hourly.drop(start).take(count).mapIndexed { i, h ->
            HourUi(
                label = if (i == 0) "Now" else h.time.substring(11, 13),
                temperature = h.temperature.deg(),
                icon = h.weatherCode?.let { WeatherCodes.icon(it) },
                probability = ((h.precipitationProbability ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f),
                probabilityText = h.precipitationProbability.percent(),
            )
        }
    }

    fun days(f: Forecast, today: LocalDate): List<DayUi> {
        val days = f.daily.filter { runCatching { !LocalDate.parse(it.date).isBefore(today) }.getOrDefault(false) }
        val lo = days.mapNotNull { it.temperatureMin }.minOrNull() ?: return emptyList()
        val hi = days.mapNotNull { it.temperatureMax }.maxOrNull() ?: return emptyList()
        val range = (hi - lo).coerceAtLeast(1.0)
        return days.map { d ->
            val date = LocalDate.parse(d.date)
            val min = d.temperatureMin ?: lo
            val max = d.temperatureMax ?: min
            DayUi(
                date = d.date,
                label = if (date == today) "Today" else shortWeekday(date),
                dayOfMonth = date.dayOfMonth.toString(),
                min = d.temperatureMin.deg(),
                max = d.temperatureMax.deg(),
                barStart = ((min - lo) / range).toFloat(),
                barWidth = ((max - min) / range).toFloat().coerceAtLeast(0.04f),
                reliability = Reliability.forDay(f.models, d.date)?.level,
            )
        }
    }

    fun details(f: Forecast, today: com.rossweather.weather.DailyPoint?): List<DetailUi> {
        val c = f.current
        val wind = buildString {
            append(c.windSpeedKmh.windText())
            c.windDirectionDeg?.let { append(" ${compass(it)}") }
        }
        return listOf(
            DetailUi(DetailKind.WIND, "Wind", wind),
            DetailUi(DetailKind.UV, "Max UV", today?.uvIndexMax?.let { kotlin.math.round(it).toInt().toString() } ?: "—"),
            DetailUi(DetailKind.HUMIDITY, "Humidity", c.humidityPercent.percent()),
            DetailUi(DetailKind.PRESSURE, "Pressure", c.pressureHpa?.let { "${it.toInt()} hPa" } ?: "—"),
            DetailUi(DetailKind.SUNRISE, "Sunrise", com.rossweather.ui.common.isoTime(today?.sunrise)),
            DetailUi(DetailKind.SUNSET, "Sunset", com.rossweather.ui.common.isoTime(today?.sunset)),
        )
    }

    /** Direzione di provenienza del vento in 8 settori. */
    fun compass(deg: Double): String {
        val names = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        return names[(((deg % 360) + 360) % 360 / 45.0 + 0.5).toInt() % 8]
    }
}
