package com.rossweather.notify

import com.rossweather.ui.common.deg
import com.rossweather.ui.common.oneDecimal
import com.rossweather.ui.today.TodayPresenter
import com.rossweather.weather.Forecast
import com.rossweather.weather.Reliability
import com.rossweather.weather.WeatherCodes
import java.time.LocalDateTime
import kotlin.math.roundToInt

data class Summary(val title: String, val text: String, val weatherCode: Int?)

/** Riepilogo del mattino: "Turin today: 3° to 9°" e una riga con cielo, pioggia, affidabilità, allerta. */
object MorningSummary {
    /** Un'ora conta come piovosa da qui in su (mm) o con probabilità almeno [TodayPresenter.POSSIBLE_RAIN_PROBABILITY]. */
    private const val RAIN_HOUR_MM = 0.2

    fun build(f: Forecast, now: LocalDateTime, locationName: String, alertLine: String?): Summary? {
        val date = now.toLocalDate().toString()
        val day = f.daily.firstOrNull { it.date == date } ?: return null
        val rest = f.hourly.filter { h ->
            h.time.startsWith(date) && runCatching { LocalDateTime.parse(h.time) }.getOrNull()?.let { it.hour >= now.hour } == true
        }
        val rainy = rest.firstOrNull { (it.precipitationProbability ?: 0.0) >= TodayPresenter.POSSIBLE_RAIN_PROBABILITY || (it.precipitationMm ?: 0.0) >= RAIN_HOUR_MM }
        val rain = when {
            rainy != null -> {
                val p = rest.dropWhile { it !== rainy }.mapNotNull { it.precipitationProbability }.maxOrNull()?.roundToInt()
                val from = rainy.time.substring(11, 16)
                val start = if (from.substring(0, 2).toInt() <= now.hour) "Rain likely now" else "Rain likely from $from"
                if (p != null) "$start ($p%)." else "$start."
            }
            (day.precipitationSumMm ?: 0.0) >= RAIN_HOUR_MM -> "Some rain possible (${day.precipitationSumMm!!.oneDecimal()} mm)."
            else -> "No rain expected."
        }
        val reliability = Reliability.forDay(f.models, date)?.let { "Reliability: ${it.level.label.lowercase()}." }
        val sky = day.weatherCode?.let { "${WeatherCodes.description(it)}." }
        val text = listOfNotNull(alertLine, sky, rain, reliability).joinToString(" ")
        return Summary("$locationName today: ${day.temperatureMin.deg()} to ${day.temperatureMax.deg()}", text, day.weatherCode)
    }
}
