package com.rossweather.widget.clock

import com.rossweather.ui.common.AppLocale
import com.rossweather.ui.common.clockTime
import com.rossweather.ui.common.deg
import com.rossweather.weather.Forecast
import com.rossweather.weather.HourlyPoint
import com.rossweather.weather.WeatherCodes
import com.rossweather.weather.WeatherIconKind
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/**
 * Sei sfondi fotografici, con l'oscuramento nero (0-1) per gli stili 1 e 3 e per lo stile 2 (brief).
 * L'oscuramento più basso dell'analogico lascia vedere la foto attorno alle lancette.
 */
enum class ClockBackground(val dimDigital: Float, val dimAnalog: Float) {
    CLEAR_DAY(0.45f, 0.34f),
    CLEAR_NIGHT(0.25f, 0.22f),
    CLOUDY(0.38f, 0.34f),
    RAIN(0.38f, 0.30f),
    THUNDERSTORM(0.32f, 0.28f),
    SNOW(0.40f, 0.28f),
}

data class ClockData(
    val location: String?,
    val background: ClockBackground,
    /** null: niente dati, niente icona. */
    val temperature: String?,
    val condition: String,
    val low: String,
    val high: String,
    /** "12h 10° · 15h 11° · 18h 7°" (stile pannello); null se mancano le ore. */
    val forecast: String?,
    /** "08:30" se i dati hanno più di 2 ore: segnale discreto che sono vecchi. */
    val staleSince: String?,
)

/** Dati del widget orologio dalla cache: nessuna rete, risultato sempre mostrabile. */
object ClockPresenter {
    private const val STALE_CURRENT_MS = 60 * 60 * 1000L
    private const val STALE_NOTE_MS = 2 * 60 * 60 * 1000L

    /** Senza dati: foto nuvolosa, nessuna temperatura. */
    fun empty(location: String?) = ClockData(location, ClockBackground.CLOUDY, null, "No weather data yet", "—", "—", null, null)

    /**
     * Codice meteo → sfondo. Pioggerella, pioggia gelata e rovesci → pioggia; nebbia, parzialmente nuvoloso e coperto
     * → nuvoloso; nevischio e rovesci di neve → neve. Sereno e quasi sereno (0, 1): giorno o notte da alba e tramonto;
     * se mancano, nuvoloso.
     */
    fun background(code: Int, night: Boolean?): ClockBackground = when (WeatherCodes.icon(code)) {
        WeatherIconKind.CLEAR -> when (night) {
            false -> ClockBackground.CLEAR_DAY
            true -> ClockBackground.CLEAR_NIGHT
            null -> ClockBackground.CLOUDY
        }
        WeatherIconKind.PARTLY_CLOUDY, WeatherIconKind.CLOUDY, WeatherIconKind.FOG -> ClockBackground.CLOUDY
        WeatherIconKind.DRIZZLE, WeatherIconKind.RAIN -> ClockBackground.RAIN
        WeatherIconKind.SNOW -> ClockBackground.SNOW
        WeatherIconKind.THUNDER -> ClockBackground.THUNDERSTORM
    }

    /** Notte se prima dell'alba o dopo il tramonto di oggi nella località; null se mancano. */
    fun isNight(f: Forecast, now: LocalDateTime): Boolean? {
        val today = f.daily.firstOrNull { it.date == now.toLocalDate().toString() } ?: return null
        val rise = today.sunrise?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() } ?: return null
        val set = today.sunset?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() } ?: return null
        return now.isBefore(rise) || !now.isBefore(set)
    }

    fun present(f: Forecast, location: String?, now: LocalDateTime, nowMillis: Long): ClockData {
        val age = nowMillis - f.fetchedAtMillis
        val hourStart = now.truncatedTo(ChronoUnit.HOURS)
        // Dati vecchi: le condizioni "attuali" del download non valgono più, meglio la previsione per quest'ora.
        val thisHour = f.hourly.firstOrNull { time(it) == hourStart }?.takeIf { age > STALE_CURRENT_MS }
        val code = thisHour?.weatherCode ?: f.current.weatherCode
        val temperature = thisHour?.temperature ?: f.current.temperature
        val today = f.daily.firstOrNull { it.date == now.toLocalDate().toString() }
        return ClockData(
            location = location,
            background = background(code, isNight(f, now)),
            temperature = temperature.deg(),
            condition = WeatherCodes.description(code),
            low = today?.temperatureMin.deg(),
            high = today?.temperatureMax.deg(),
            forecast = forecast(f, now),
            staleSince = if (age > STALE_NOTE_MS) clockTime(f.fetchedAtMillis) else null,
        )
    }

    /** Tre ore a passi di 3 dopo adesso: alle 10:48 → 12, 15, 18; alle 22:48 → 00, 03, 06. */
    fun forecast(f: Forecast, now: LocalDateTime): String? {
        val first = now.truncatedTo(ChronoUnit.HOURS).plusHours((3 - now.hour % 3).toLong())
        val slots = (0 until 3).map { first.plusHours(3L * it) }
        val parts = slots.map { t -> f.hourly.firstOrNull { time(it) == t }?.let { String.format(AppLocale, "%02dh %s", t.hour, it.temperature.deg()) } }
        return if (parts.any { it == null }) null else parts.joinToString(" · ")
    }

    private fun time(h: HourlyPoint): LocalDateTime? = runCatching { LocalDateTime.parse(h.time) }.getOrNull()
}
