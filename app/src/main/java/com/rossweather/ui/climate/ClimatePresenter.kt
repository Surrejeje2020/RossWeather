package com.rossweather.ui.climate

import com.rossweather.ui.common.AppLocale
import com.rossweather.ui.common.deg
import com.rossweather.ui.common.degDelta
import com.rossweather.ui.common.oneDecimal
import com.rossweather.ui.common.rainText
import com.rossweather.weather.Climate
import com.rossweather.weather.ClimateData
import com.rossweather.weather.DayNormal
import com.rossweather.weather.Forecast
import com.rossweather.weather.Units
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

/** Scheda del dettaglio giorno. */
data class DayClimateUi(
    /** "Normal for 20 December: 7° / 1°" */
    val normal: String,
    /** "3° warmer than normal" o null se il giorno non ha una massima prevista. */
    val anomaly: String?,
    /** "Records since 1991: 16° (2015) · -8° (2001)" */
    val records: String?,
)

/** Un giorno del grafico del mese: valori già nell'unità scelta. */
data class ClimateDay(
    val day: Int,
    val p10: Double?,
    val p90: Double?,
    val normal: Double?,
    /** Massima osservata (giorni passati). */
    val observed: Double?,
    /** Massima prevista (oggi e giorni a venire). */
    val forecast: Double?,
)

data class YearRow(val year: String, val meanMax: String, val rain: String, val current: Boolean)

/** Schermata Climate: il mese in corso confrontato con il 1991-2020 e con gli anni passati. */
data class ClimateUi(
    /** "December 2026" */
    val title: String,
    val days: List<ClimateDay>,
    /** Etichette dell'asse y (valori nell'unità scelta). */
    val yTicks: List<Double>,
    val summary: String?,
    val rain: String?,
    val rank: String?,
    /** "1–19 December in past years" */
    val tableTitle: String?,
    val years: List<YearRow>,
    val note: String,
)

object ClimatePresenter {
    private val dayMonth = DateTimeFormatter.ofPattern("d MMMM", AppLocale)
    private val monthYear = DateTimeFormatter.ofPattern("MMMM yyyy", AppLocale)
    private val monthName = DateTimeFormatter.ofPattern("MMMM", AppLocale)

    /** Riga sotto la temperatura in Oggi: la massima di oggi rispetto alla normale del giorno. */
    fun todayLine(f: Forecast, climate: ClimateData?, today: LocalDate): String? {
        val c = climate ?: return null
        val max = f.daily.firstOrNull { it.date == today.toString() }?.temperatureMax ?: return null
        val n = Climate.normal(c.archive, today) ?: return null
        return anomalyText(max, n, " for ${today.format(dayMonth)}")
    }

    /** "3° above normal for 20 December"; "Unusually warm..." oltre il 90° percentile. */
    private fun anomalyText(max: Double, n: DayNormal, suffix: String): String {
        val diff = max - n.maxMean
        // Scarto in gradi interi: un decimale qui sarebbe precisione finta.
        val amount = "${Units.temperatureDelta(abs(diff)).roundToInt()}°"
        return when {
            max > n.maxP90 -> "Unusually warm$suffix ($amount above normal)"
            max < n.maxP10 -> "Unusually cold$suffix ($amount below normal)"
            abs(diff) < 1.0 -> "Close to normal$suffix"
            diff > 0 -> "$amount above normal$suffix"
            else -> "$amount below normal$suffix"
        }
    }

    /** Riga della scheda in Oggi: il riepilogo del mese se c'è, altrimenti un invito generico. */
    fun cardLine(climate: ClimateData, today: LocalDate): String =
        month(null, climate, today)?.summary ?: "This month against the 1991–2020 normal and past years"

    fun day(f: Forecast, climate: ClimateData?, date: LocalDate): DayClimateUi? {
        val c = climate ?: return null
        val n = Climate.normal(c.archive, date) ?: return null
        val max = f.daily.firstOrNull { it.date == date.toString() }?.temperatureMax
        val r = Climate.records(c.archive, date)
        return DayClimateUi(
            normal = "Normal for ${date.format(dayMonth)}: ${n.maxMean.deg()} / ${n.minMean.deg()}",
            anomaly = max?.let { anomalyText(it, n, "") },
            records = r?.let { "Records since ${it.since}: ${it.highest.deg()} (${it.highestYear}) · ${it.lowest.deg()} (${it.lowestYear})" },
        )
    }

    fun month(f: Forecast?, climate: ClimateData?, today: LocalDate): ClimateUi? {
        val c = climate ?: return null
        val ym = YearMonth.from(today)
        val month = today.monthValue
        val recent = c.recent
        val days = (1..ym.lengthOfMonth()).map { d ->
            val date = ym.atDay(d)
            val n = Climate.normal(c.archive, date)
            val observed = if (date < today) recent?.let { s -> s.indexOf(date).takeIf { it in 0 until s.size }?.let { s.tMax[it]?.toDouble() } } else null
            val forecast = if (date >= today) f?.daily?.firstOrNull { it.date == date.toString() }?.temperatureMax else null
            ClimateDay(
                day = d,
                p10 = n?.maxP10?.let(Units::temperature),
                p90 = n?.maxP90?.let(Units::temperature),
                normal = n?.maxMean?.let(Units::temperature),
                observed = observed?.let(Units::temperature),
                forecast = forecast?.let(Units::temperature),
            )
        }

        // Giorni già passati del mese (fino a ieri), confrontati con gli stessi giorni degli altri anni.
        val upTo = today.dayOfMonth - 1
        val name = today.format(monthName)
        var summary: String? = null
        var rain: String? = null
        var rank: String? = null
        var tableTitle: String? = null
        var rows = emptyList<YearRow>()
        val thisYear = recent?.let { Climate.period(it, today.year, month, 1, upTo.coerceAtLeast(1)) }
        if (upTo >= 1 && thisYear != null) {
            val normals = (1..upTo).mapNotNull { Climate.normal(c.archive, ym.atDay(it)) }
            if (normals.size == upTo) {
                val diff = thisYear.first - normals.map { it.maxMean }.average()
                val amount = abs(diff).degDelta()
                summary = when {
                    abs(diff) < 0.5 -> "$name so far: highs close to normal"
                    diff > 0 -> "$name so far: highs $amount warmer than normal"
                    else -> "$name so far: highs $amount colder than normal"
                }
                val normalRain = normals.sumOf { it.rainMeanPerDay }
                val monthRain = (1..ym.lengthOfMonth()).mapNotNull { Climate.normal(c.archive, ym.atDay(it)) }.sumOf { it.rainMeanPerDay }
                rain = "Rain so far ${thisYear.second.rainText()}, against ${normalRain.rainText()} normal for these days and ${monthRain.rainText()} for the whole month"
            }
            val past = (c.archive.start.year..c.archive.endDate.year).mapNotNull { y -> Climate.period(c.archive, y, month, 1, upTo)?.let { y to it } }
            if (upTo >= 5 && past.size >= 10) {
                val all = past + (today.year to thisYear)
                val position = all.sortedByDescending { it.second.first }.indexOfFirst { it.first == today.year } + 1
                val span = "since ${past.first().first}"
                rank = when {
                    position <= all.size / 2 -> "The ${ordinal(position, "warmest")} start of $name $span (${all.size} years)"
                    else -> "The ${ordinal(all.size - position + 1, "coldest")} start of $name $span (${all.size} years)"
                }
            }
            tableTitle = if (upTo == 1) "1 $name in past years" else "1–$upTo $name in past years"
            rows = (listOf(today.year to thisYear) + past.takeLast(10).reversed()).map { (y, v) ->
                YearRow(y.toString(), "${Units.temperature(v.first).oneDecimal()}°", v.second.rainText(), y == today.year)
            }
        }

        val values = days.flatMap { listOfNotNull(it.p10, it.p90, it.observed, it.forecast) }
        return ClimateUi(
            title = today.format(monthYear),
            days = days,
            yTicks = ticks(values),
            summary = summary,
            rain = rain,
            rank = rank,
            tableTitle = tableTitle,
            years = rows,
            note = "Normals 1991–2020 (±7 days) from ERA5 reanalysis, a grid of about 25 km: in hilly places they can differ by a degree or two from local stations. Recent days come from Open-Meteo.",
        )
    }

    /** "warmest", "2nd warmest", "11th warmest"... */
    private fun ordinal(n: Int, word: String): String {
        if (n == 1) return word
        val suffix = when {
            n % 100 in 11..13 -> "th"
            n % 10 == 1 -> "st"
            n % 10 == 2 -> "nd"
            n % 10 == 3 -> "rd"
            else -> "th"
        }
        return "$n$suffix $word"
    }

    fun ticks(values: List<Double>): List<Double> {
        if (values.isEmpty()) return listOf(0.0, 10.0)
        val lo = values.min()
        val hi = values.max()
        val step = listOf(1.0, 2.0, 5.0, 10.0, 20.0).first { (hi - lo) / it <= 5 }
        val start = kotlin.math.floor(lo / step).toInt()
        val end = kotlin.math.ceil(hi / step).toInt()
        return (start..end).map { it * step }
    }
}
