package com.rossweather.ui.observations

import com.rossweather.observations.ObsKey
import com.rossweather.observations.ObsParam
import com.rossweather.observations.ObsSeries
import com.rossweather.observations.Observations
import com.rossweather.observations.StationPick
import com.rossweather.ui.common.AppLocale
import com.rossweather.ui.common.oneDecimal
import com.rossweather.ui.common.rainText
import com.rossweather.ui.common.windText
import com.rossweather.weather.Units
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Misure della stazione Arpa più vicina, per Oggi. */
data class ObservationsUi(
    /** "Measured now: 6.8° at Torino Giardini Reali"; null senza temperatura recente. */
    val heroLine: String?,
    /** "Measured at Torino Giardini Reali" */
    val title: String,
    /** "Updated 10:00" */
    val updated: String,
    val details: List<Pair<String, String>>,
    /** Da quali altre stazioni vengono pioggia e vento, se diverse; null se tutto viene dalla stessa. */
    val note: String?,
)

object ObservationsPresenter {
    private val ZONE: ZoneId = ZoneId.of("Europe/Rome")
    private val hour = DateTimeFormatter.ofPattern("HH:mm", AppLocale)

    /** Temperatura misurata con un decimale: qui la precisione è vera. */
    private fun measuredDeg(c: Double) = "${Units.temperature(c).oneDecimal()}°"

    fun present(pick: StationPick?, series: Map<String, ObsSeries>, nowMillis: Long): ObservationsUi? {
        if (pick == null) return null
        fun s(station: com.rossweather.observations.WeatherStation?, p: ObsParam) = station?.let { series[ObsKey(it.id, p).id] }
        val windParam = if (pick.wind != null && "velv" in pick.wind.sensors) ObsParam.WIND else ObsParam.WIND_SCALAR

        val temp = s(pick.temperature, ObsParam.TEMPERATURE)
        val humidity = s(pick.humidity, ObsParam.HUMIDITY)
        val rain = s(pick.rain, ObsParam.RAIN)
        val wind = s(pick.wind, windParam)
        val gust = s(pick.wind, ObsParam.GUST)
        val direction = s(pick.wind, ObsParam.DIRECTION)

        val tNow = Observations.latest(temp, nowMillis)
        val hNow = Observations.latest(humidity, nowMillis)
        val rNow = Observations.latest(rain, nowMillis)
        val wNow = Observations.latest(wind, nowMillis)
        val gNow = Observations.latest(gust, nowMillis)
        val dNow = Observations.latest(direction, nowMillis)
        if (tNow == null && rNow == null && wNow == null) return null

        val now = Instant.ofEpochMilli(nowMillis)
        val midnight = now.atZone(ZONE).toLocalDate().atStartOfDay(ZONE).toInstant()
        val details = buildList {
            tNow?.let { add("Temperature" to measuredDeg(it.second)) }
            Observations.minMax(temp, midnight, now)?.let { (lo, hi) -> add("Today low / high" to "${measuredDeg(lo)} / ${measuredDeg(hi)}") }
            hNow?.let { add("Humidity" to "${it.second.toInt()}%") }
            rNow?.let { add("Rain last hour" to it.second.rainText()) }
            rNow?.let { (at, _) -> Observations.rainSum(rain, midnight, at)?.let { add("Rain today" to it.rainText()) } }
            rNow?.let { (at, _) -> Observations.rainSum(rain, at.minusSeconds(24 * 3600), at)?.let { add("Rain last 24 h" to it.rainText()) } }
            wNow?.let { (_, ms) ->
                val dir = dNow?.second?.takeIf { ms >= 0.5 }?.let { " ${Observations.compass(it)}" }.orEmpty()
                add("Wind" to (ms * 3.6).windText() + dir)
            }
            gNow?.let { add("Gusts" to (it.second * 3.6).windText()) }
        }

        val main = pick.temperature ?: pick.rain ?: pick.wind!!
        val latest = listOfNotNull(tNow?.first, rNow?.first, wNow?.first).maxOrNull()!!
        val others = buildList {
            if (pick.rain != null && pick.rain.id != main.id && rNow != null) add("rain from ${pick.rain.name}")
            if (pick.wind != null && pick.wind.id != main.id && wNow != null) add("wind from ${pick.wind.name}")
        }
        return ObservationsUi(
            heroLine = tNow?.let { "Measured now: ${measuredDeg(it.second)} at ${main.name}" },
            title = "Measured at ${main.name}",
            updated = "Updated ${latest.atZone(ZONE).format(hour)}",
            details = details,
            note = others.takeIf { it.isNotEmpty() }?.joinToString(", ")?.replaceFirstChar { it.uppercase() },
        )
    }
}
