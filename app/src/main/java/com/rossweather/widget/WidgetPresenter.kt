package com.rossweather.widget

import com.rossweather.ui.common.clockTime
import com.rossweather.ui.common.deg
import com.rossweather.ui.common.oneDecimal
import com.rossweather.ui.today.TodayPresenter
import com.rossweather.weather.Forecast
import com.rossweather.weather.HourlyPoint
import com.rossweather.weather.Reliability
import com.rossweather.weather.ReliabilityLevel
import com.rossweather.weather.WeatherCodes
import com.rossweather.weather.WeatherIconKind
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

data class WidgetHour(val label: String, val temperature: String, val icon: WeatherIconKind?, val probability: Float)

data class WidgetData(
    val location: String,
    val temperature: String,
    val condition: String,
    val icon: WeatherIconKind,
    /** "Pioggia tra 40 min", "Pioggia in corso", "Niente pioggia in 2 h"… */
    val rainLine: String,
    val rainSoon: Boolean,
    /** "Alta", "Media", "Bassa"; null se il confronto tra modelli manca. */
    val reliability: String?,
    val reliabilityText: String,
    val reliabilityDots: Int,
    val maxMin: String,
    /** Ore successive a quella in corso (fino a 12). */
    val hours: List<WidgetHour>,
    /** "Dati delle 08:30" se la cache è vecchia (oltre 2 ore); altrimenti null. */
    val staleNote: String?,
)

/** Dati dei widget, calcolati dalla cache senza rete: restano sensati anche se l'ultimo download è di ore fa. */
object WidgetPresenter {
    private const val STALE_CURRENT_MS = 60 * 60 * 1000L
    private const val STALE_NOTE_MS = 2 * 60 * 60 * 1000L

    fun present(f: Forecast, locationName: String, now: LocalDateTime, nowMillis: Long): WidgetData {
        val age = nowMillis - f.fetchedAtMillis
        val hourStart = now.truncatedTo(ChronoUnit.HOURS)
        val idx = f.hourly.indexOfFirst { time(it)?.let { t -> !t.isBefore(hourStart) } ?: false }
        // Dati vecchi: le condizioni "attuali" del download non valgono più, meglio la previsione per quest'ora.
        val thisHour = f.hourly.getOrNull(idx)?.takeIf { age > STALE_CURRENT_MS && time(it) == hourStart }
        val temperature = thisHour?.temperature ?: f.current.temperature
        val code = thisHour?.weatherCode ?: f.current.weatherCode

        val (rainLine, rainSoon) = rain(f, now, if (idx >= 0) f.hourly.drop(idx) else emptyList())
        val today = f.daily.firstOrNull { it.date == now.toLocalDate().toString() }
        val rel = Reliability.forDay(f.models, now.toLocalDate().toString())

        return WidgetData(
            location = locationName,
            temperature = temperature.deg(),
            condition = WeatherCodes.description(code),
            icon = WeatherCodes.icon(code),
            rainLine = rainLine,
            rainSoon = rainSoon,
            reliability = rel?.level?.label,
            reliabilityText = rel?.let {
                "${it.agreeingCount} modelli su ${it.modelCount} concordi entro ±${Reliability.AGREEMENT_TOLERANCE.oneDecimal()}°"
            } ?: "Confronto tra modelli non ancora scaricato",
            reliabilityDots = when (rel?.level) {
                ReliabilityLevel.HIGH -> 3
                ReliabilityLevel.MEDIUM -> 2
                ReliabilityLevel.LOW -> 1
                null -> 0
            },
            maxMin = "Max ${today?.temperatureMax.deg()} · Min ${today?.temperatureMin.deg()}",
            hours = if (idx < 0) emptyList() else f.hourly.drop(idx + 1).take(12).map { h ->
                WidgetHour(
                    label = h.time.substring(11, 13),
                    temperature = h.temperature.deg(),
                    icon = h.weatherCode?.let { WeatherCodes.icon(it) },
                    probability = ((h.precipitationProbability ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f),
                )
            },
            staleNote = if (age > STALE_NOTE_MS) "Dati delle ${clockTime(f.fetchedAtMillis)}" else null,
        )
    }

    /** Testo breve: prima i dati a 15 minuti (2 ore), poi, se mancano, le prossime 6 ore. */
    private fun rain(f: Forecast, now: LocalDateTime, nextHours: List<HourlyPoint>): Pair<String, Boolean> {
        val q = TodayPresenter.next2h(f, now)
        if (q.size >= 4) {
            val first = q.indexOfFirst { it >= TodayPresenter.RAIN_THRESHOLD_MM_15 }
            return when {
                first == 0 -> "Pioggia in corso" to true
                first > 0 -> "Pioggia tra ${first * 15} min" to true
                else -> TodayPresenter.possibleRain(f, now)?.let { "Pioggia possibile ($it%)" to true }
                    ?: ("Niente pioggia in 2 h" to false)
            }
        }
        val wet = nextHours.take(6).indexOfFirst { (it.precipitationMm ?: 0.0) >= 0.2 }
        return when {
            wet == 0 -> "Pioggia in corso" to true
            wet > 0 -> "Pioggia verso le ${nextHours[wet].time.substring(11, 13)}" to true
            nextHours.isEmpty() -> "Previsione non disponibile" to false
            else -> "Niente pioggia in 6 h" to false
        }
    }

    private fun time(h: HourlyPoint): LocalDateTime? = runCatching { LocalDateTime.parse(h.time) }.getOrNull()
}
