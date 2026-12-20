package com.rossweather.ui.day

import com.rossweather.ui.climate.ClimatePresenter
import com.rossweather.ui.climate.DayClimateUi
import com.rossweather.weather.ClimateData
import com.rossweather.ui.air.AirDayUi
import com.rossweather.ui.air.AirPresenter
import com.rossweather.ui.common.AppLocale
import com.rossweather.ui.common.deg
import com.rossweather.ui.common.degDelta
import com.rossweather.ui.common.isoTime
import com.rossweather.ui.common.percent
import com.rossweather.ui.common.rainText
import com.rossweather.ui.common.windText
import com.rossweather.weather.Forecast
import com.rossweather.weather.Reliability
import com.rossweather.weather.ReliabilityLevel
import com.rossweather.weather.WeatherCodes
import com.rossweather.weather.WeatherIconKind
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** Schermata Dettaglio giorno, già calcolata e formattata. */
data class DayDetailUi(
    val date: String,
    /** "Today", "Tomorrow" o "Saturday". */
    val title: String,
    /** "19 December". */
    val subtitle: String,
    val icon: WeatherIconKind?,
    val condition: String,
    val high: String,
    val low: String,
    /** "2.4 mm of rain · 70% chance" o "No rain expected · 10% chance". */
    val rainLine: String,
    val reliability: DayReliabilityUi?,
    val hours: List<DayHourUi>,
    /** Spiega perché mancano le ore (giorno ormai passato); null se ci sono. */
    val hoursNote: String?,
    val details: List<Pair<String, String>>,
    val previous: String?,
    val next: String?,
    val air: AirDayUi? = null,
    val climate: DayClimateUi? = null,
)

data class DayReliabilityUi(val level: ReliabilityLevel, val title: String, val text: String, val dots: Int)

data class DayHourUi(
    val label: String,
    val icon: WeatherIconKind?,
    val temperature: String,
    /** 0..1 per la barra. */
    val probability: Float,
    val probabilityText: String,
    /** "0.4 mm", vuoto sotto 0,1 mm. */
    val rain: String,
    val wind: String,
)

/** Logica pura del dettaglio giorno: tutto da [Forecast], nessuna chiamata di rete. */
object DayPresenter {
    private val dayMonth = DateTimeFormatter.ofPattern("d MMMM", AppLocale)
    private val weekday = DateTimeFormatter.ofPattern("EEEE", AppLocale)

    /** Giorni che si possono aprire: da oggi in poi (nel fuso della località). */
    fun days(f: Forecast, today: LocalDate): List<String> =
        f.daily.map { it.date }.filter { runCatching { !LocalDate.parse(it).isBefore(today) }.getOrDefault(false) }

    fun present(f: Forecast, date: String, now: LocalDateTime, nowMillis: Long = System.currentTimeMillis(), climate: ClimateData? = null): DayDetailUi? {
        val day = f.daily.firstOrNull { it.date == date } ?: return null
        val d = LocalDate.parse(date)
        val today = now.toLocalDate()
        val days = days(f, today)
        val index = days.indexOf(date)

        val hourStart = now.truncatedTo(ChronoUnit.HOURS)
        val hourly = f.hourly.filter { it.time.startsWith(date) }
        // Oggi si parte dall'ora in corso: le ore passate non servono.
        val shown = if (d == today) hourly.filter { h -> runCatching { !LocalDateTime.parse(h.time).isBefore(hourStart) }.getOrDefault(true) } else hourly
        val hours = shown.map { h ->
            val start = h.time == hourStart.toString().take(16)
            DayHourUi(
                label = if (start) "Now" else h.time.substring(11, 16),
                icon = h.weatherCode?.let { WeatherCodes.icon(it) },
                temperature = h.temperature.deg(),
                probability = ((h.precipitationProbability ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f),
                probabilityText = h.precipitationProbability.percent(),
                rain = h.precipitationMm?.takeIf { it >= 0.1 }?.rainText() ?: "",
                wind = h.windSpeedKmh.windText(),
            )
        }

        val sum = day.precipitationSumMm ?: 0.0
        val chance = day.precipitationProbabilityMax?.let { " · ${it.percent()} chance" } ?: ""
        val rainLine = if (sum >= 0.1) "${sum.rainText()} of rain$chance" else "No rain expected$chance"

        val details = buildList {
            add("Sunrise" to isoTime(day.sunrise))
            add("Sunset" to isoTime(day.sunset))
            daylight(day.sunrise, day.sunset)?.let { add("Daylight" to it) }
            add("Max UV" to (day.uvIndexMax?.let { kotlin.math.round(it).toInt().toString() } ?: "—"))
            hourly.mapNotNull { it.windSpeedKmh }.maxOrNull()?.let { add("Max wind" to it.windText()) }
            hourly.mapNotNull { it.precipitationProbability }.takeIf { it.isNotEmpty() }?.let { probs ->
                add("Rainy hours" to "${probs.count { it >= 50 }} of ${probs.size}")
            }
        }

        return DayDetailUi(
            date = date,
            title = when (d) {
                today -> "Today"
                today.plusDays(1) -> "Tomorrow"
                else -> d.format(weekday)
            },
            subtitle = if (d == today || d == today.plusDays(1)) "${d.format(weekday)} ${d.format(dayMonth)}" else d.format(dayMonth),
            icon = day.weatherCode?.let { WeatherCodes.icon(it) },
            condition = day.weatherCode?.let { WeatherCodes.description(it) } ?: "—",
            high = day.temperatureMax.deg(),
            low = day.temperatureMin.deg(),
            rainLine = rainLine,
            reliability = reliability(f, date),
            hours = hours,
            hoursNote = if (hours.isEmpty()) "No hourly forecast for this day." else null,
            details = details,
            previous = days.getOrNull(index - 1),
            next = if (index >= 0) days.getOrNull(index + 1) else null,
            air = AirPresenter.day(f.air, date, nowMillis),
            climate = ClimatePresenter.day(f, climate, d),
        )
    }

    /** Affidabilità del giorno e forbice delle massime tra i modelli. */
    fun reliability(f: Forecast, date: String): DayReliabilityUi? {
        val r = Reliability.forDay(f.models, date) ?: return null
        val highs = f.models.mapNotNull { m -> m.dailyTemperatureMax.getOrNull(m.dailyDate.indexOf(date)) }
        val range = if (highs.size >= 2) "Model highs from ${highs.min().deg()} to ${highs.max().deg()}. " else ""
        return DayReliabilityUi(
            level = r.level,
            title = "${r.level.label} reliability",
            text = "$range${r.agreeingCount} of ${r.modelCount} models agree within ±${Reliability.AGREEMENT_TOLERANCE.degDelta()}.",
            dots = when (r.level) { ReliabilityLevel.HIGH -> 3; ReliabilityLevel.MEDIUM -> 2; ReliabilityLevel.LOW -> 1 },
        )
    }

    /** "9 h 12 min" tra alba e tramonto. */
    fun daylight(sunrise: String?, sunset: String?): String? {
        val a = sunrise?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() } ?: return null
        val b = sunset?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() } ?: return null
        val m = Duration.between(a, b).toMinutes().takeIf { it > 0 } ?: return null
        return "${m / 60} h ${m % 60} min"
    }
}
