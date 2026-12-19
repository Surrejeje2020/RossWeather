package com.rossweather.ui.models

import com.rossweather.ui.common.AppLocale
import com.rossweather.ui.common.deg
import com.rossweather.ui.common.rainNumber
import com.rossweather.ui.common.rainText
import com.rossweather.ui.common.shortWeekday
import com.rossweather.weather.Forecast
import com.rossweather.weather.ModelForecast
import com.rossweather.weather.Reliability
import com.rossweather.weather.Units
import com.rossweather.weather.WeatherModel
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

enum class Variable(val label: String) {
    TEMPERATURE("Temperature"),
    RAIN("Rain"),
    WIND("Wind"),
    ;

    /** Unità mostrata dopo il numero, secondo le impostazioni: "°", " mm", " in", " km/h"... */
    val unit: String get() = when (this) {
        TEMPERATURE -> "°"
        RAIN -> " ${Units.current.rain.label}"
        WIND -> " ${Units.current.wind.label}"
    }

    /** Decimali dei valori: solo la pioggia ne ha (1 in mm, 2 in pollici). */
    val decimals: Int get() = if (this == RAIN) Units.current.rain.decimals else 0

    /** Da °C, mm, km/h (dati) all'unità scelta. */
    fun display(v: Double): Double = when (this) {
        TEMPERATURE -> Units.temperature(v)
        RAIN -> Units.rain(v)
        WIND -> Units.wind(v)
    }

    /** Come [display], ma per differenze e soglie (per la temperatura senza lo spostamento di 32°). */
    fun displayDelta(v: Double): Double = when (this) {
        TEMPERATURE -> Units.temperatureDelta(v)
        RAIN -> Units.rain(v)
        WIND -> Units.wind(v)
    }
}

enum class Horizon(val label: String) { HOURS_48("48 hours"), DAYS_14("14 days") }

/** Un punto del grafico: valore di ogni modello (null se fuori dal suo orizzonte) e statistiche tra modelli. */
data class ChartPoint(
    /** "2026-12-18T14:00" per l'orario, "2026-12-18" per il giornaliero. */
    val time: String,
    val label: String,
    val values: Map<WeatherModel, Double?>,
    val median: Double?,
    val min: Double?,
    val max: Double?,
)

data class ChartUi(
    val title: String,
    val legend: String,
    val points: List<ChartPoint>,
    /** Indice del punto → etichetta sull'asse x. */
    val xLabels: List<Pair<Int, String>>,
    val yTicks: List<Double>,
    val unit: String,
    /** Decimali per i valori del grafico (0 tranne la pioggia). */
    val decimals: Int,
    val models: List<WeatherModel>,
)

data class DivergenceUi(val title: String, val text: String, val diverges: Boolean)

data class ModelRowUi(val model: WeatherModel, val max: String, val rain: String)

data class ModelsUi(
    val subtitle: String,
    val chart: ChartUi,
    val divergence: DivergenceUi,
    val tableTitle: String,
    val rows: List<ModelRowUi>,
)

/** Logica pura della schermata Modelli. */
object ModelsPresenter {

    /** Oltre questa dispersione (°C e km/h, temperatura e vento) i modelli si considerano discordi. */
    private val THRESHOLD = mapOf(Variable.TEMPERATURE to 3.0, Variable.WIND to 15.0)

    fun present(
        f: Forecast,
        locationName: String,
        variable: Variable,
        horizon: Horizon,
        now: LocalDateTime,
        selectedIndex: Int?,
    ): ModelsUi? {
        if (f.models.size < 2) return null
        val points = when (horizon) {
            Horizon.HOURS_48 -> hourlyPoints(f.models, variable, now)
            Horizon.DAYS_14 -> dailyPoints(f.models, variable, now.toLocalDate())
        }
        if (points.isEmpty()) return null
        val chart = ChartUi(
            title = when {
                horizon == Horizon.DAYS_14 && variable == Variable.TEMPERATURE -> "Daily high"
                horizon == Horizon.DAYS_14 && variable == Variable.RAIN -> "Daily rain"
                horizon == Horizon.DAYS_14 && variable == Variable.WIND -> "Max wind"
                variable == Variable.RAIN -> "Hourly rain"
                else -> variable.label
            },
            legend = "line = median · band = min–max",
            points = points,
            xLabels = xLabels(points, horizon, now.toLocalDate()),
            yTicks = ticks(points, variable),
            unit = variable.unit,
            decimals = variable.decimals,
            models = f.models.map { it.model },
        )
        val windowLabel = if (horizon == Horizon.HOURS_48) "next 48 hours" else "next 14 days"
        val selectedDate = selectedIndex?.let { points.getOrNull(it) }?.time?.take(10)?.let(LocalDate::parse) ?: now.toLocalDate()
        return ModelsUi(
            subtitle = "$locationName · $windowLabel",
            chart = chart,
            divergence = divergence(points, variable, horizon, now.toLocalDate()),
            tableTitle = "Model · ${dayName(selectedDate, now.toLocalDate())}",
            rows = table(f.models, selectedDate),
        )
    }

    // ---- Serie ----

    fun hourlyPoints(models: List<ModelForecast>, variable: Variable, now: LocalDateTime, count: Int = 48): List<ChartPoint> {
        val times = models.first().hourlyTime
        val hourStart = now.truncatedTo(ChronoUnit.HOURS)
        val start = times.indexOfFirst { runCatching { !LocalDateTime.parse(it).isBefore(hourStart) }.getOrDefault(false) }
        if (start < 0) return emptyList()
        return (start until minOf(times.size, start + count)).mapIndexed { i, idx ->
            val values = models.associate { m ->
                m.model to when (variable) {
                    Variable.TEMPERATURE -> m.hourlyTemperature.getOrNull(idx)
                    Variable.RAIN -> m.hourlyPrecipitation.getOrNull(idx)
                    Variable.WIND -> m.hourlyWindSpeed.getOrNull(idx)
                }?.let(variable::display)
            }
            point(times[idx], if (i == 0) "Now" else times[idx].substring(11, 16), values)
        }
    }

    fun dailyPoints(models: List<ModelForecast>, variable: Variable, today: LocalDate): List<ChartPoint> {
        val dates = models.first().dailyDate.filter { runCatching { !LocalDate.parse(it).isBefore(today) }.getOrDefault(false) }
        return dates.map { date ->
            val values = models.associate { m ->
                val i = m.dailyDate.indexOf(date)
                m.model to when (variable) {
                    Variable.TEMPERATURE -> m.dailyTemperatureMax.getOrNull(i)
                    Variable.RAIN -> m.dailyPrecipitationSum.getOrNull(i)
                    // Il vento giornaliero non è nella risposta: massimo delle ore di quel giorno.
                    Variable.WIND -> m.hourlyTime.indices
                        .filter { m.hourlyTime[it].startsWith(date) }
                        .mapNotNull { m.hourlyWindSpeed.getOrNull(it) }
                        .maxOrNull()
                }?.let(variable::display)
            }
            point(date, dayName(LocalDate.parse(date), today), values)
        }
    }

    private fun point(time: String, label: String, values: Map<WeatherModel, Double?>): ChartPoint {
        val present = values.values.filterNotNull()
        return ChartPoint(
            time = time,
            label = label,
            values = values,
            median = present.takeIf { it.isNotEmpty() }?.let { Reliability.median(it) },
            // La fascia ha senso solo con almeno due modelli.
            min = present.takeIf { it.size >= 2 }?.min(),
            max = present.takeIf { it.size >= 2 }?.max(),
        )
    }

    private fun xLabels(points: List<ChartPoint>, horizon: Horizon, today: LocalDate): List<Pair<Int, String>> =
        when (horizon) {
            Horizon.HOURS_48 -> buildList {
                add(0 to "Now")
                points.forEachIndexed { i, p ->
                    if (i < 3) return@forEachIndexed // evita di sovrapporsi a "Now"
                    val hour = p.time.substring(11, 13)
                    if (hour == "00") add(i to "00")
                    if (hour == "12") add(i to "${shortWeekday(LocalDate.parse(p.time.take(10)))} 12")
                }
            }
            Horizon.DAYS_14 -> points.indices.filter { it % 3 == 0 }.map { i ->
                val d = LocalDate.parse(points[i].time)
                i to if (d == today) "Today" else "${shortWeekday(d)} ${d.dayOfMonth}"
            }
        }

    /** Circa 4 tacche "tonde" che contengono la fascia. La pioggia parte sempre da 0. */
    fun ticks(points: List<ChartPoint>, variable: Variable): List<Double> {
        val all = points.flatMap { listOfNotNull(it.min, it.max, it.median) }
        if (all.isEmpty()) return listOf(0.0, 1.0)
        var lo = all.min()
        var hi = all.max()
        if (variable != Variable.TEMPERATURE) lo = 0.0
        // Le soglie sono in °C, mm, km/h e si convertono nell'unità del grafico.
        if (variable == Variable.RAIN) hi = maxOf(hi, variable.displayDelta(1.0))
        val minSpan = if (variable == Variable.RAIN) variable.displayDelta(1.0) else variable.displayDelta(2.0)
        if (hi - lo < minSpan) { hi += minSpan / 2; lo -= if (variable == Variable.TEMPERATURE) minSpan / 2 else 0.0 }
        val raw = (hi - lo) / 3
        val step = STEPS.firstOrNull { it >= raw } ?: STEPS.last()
        val start = floor(lo / step + 1e-9)
        val end = ceil(hi / step - 1e-9)
        // Multipli interi del passo: niente errori di somma come 0.30000000000000004.
        return (start.toInt()..end.toInt()).map { (it * step * 1000).roundToInt() / 1000.0 }
    }

    private val STEPS = listOf(0.01, 0.02, 0.05, 0.1, 0.2, 0.5, 1.0, 2.0, 5.0, 10.0, 20.0, 50.0, 100.0)

    // ---- Dove i modelli divergono ----

    fun divergence(points: List<ChartPoint>, variable: Variable, horizon: Horizon, today: LocalDate): DivergenceUi =
        if (variable == Variable.RAIN) rainDivergence(points, horizon) else spreadDivergence(points, variable, horizon, today)

    private fun spreadDivergence(points: List<ChartPoint>, variable: Variable, horizon: Horizon, today: LocalDate): DivergenceUi {
        val threshold = variable.displayDelta(THRESHOLD.getValue(variable))
        val unit = variable.unit
        val spreads = points.map { p -> if (p.values.values.count { it != null } >= 3 && p.max != null) p.max - p.min!! else null }
        val persist = if (horizon == Horizon.HOURS_48) 3 else 1
        val start = spreads.indices.firstOrNull { i ->
            (i until i + persist).all { j -> (spreads.getOrNull(j) ?: 0.0) > threshold }
        }
        val window = if (horizon == Horizon.HOURS_48) "in the next 48 hours" else "in the next 14 days"
        val maxSpread = spreads.filterNotNull().maxOrNull() ?: 0.0
        if (start == null) {
            return DivergenceUi(
                "The models agree",
                "Differences within ${fmt(maxSpread, variable)}$unit $window.",
                false,
            )
        }
        val divergent = points.indices.filter { it >= start && (spreads[it] ?: 0.0) > threshold }
        // Per ogni modello: scarto medio dalla mediana degli altri nei punti discordi.
        val deviations = points[start].values.keys.mapNotNull { m ->
            val devs = divergent.mapNotNull { i ->
                val v = points[i].values[m] ?: return@mapNotNull null
                val others = points[i].values.filterKeys { it != m }.values.filterNotNull()
                if (others.size < 2) null else v - Reliability.median(others)
            }
            if (devs.isEmpty()) null else m to devs.average()
        }
        val (outlier, dev) = deviations.maxByOrNull { abs(it.second) } ?: return DivergenceUi(
            "Where the models disagree", "The models disagree $window.", true,
        )
        val othersCount = points[start].values.count { it.key != outlier && it.value != null }
        val time = whenPhrase(points[start].time, horizon, today)
        val text = buildString {
            if (abs(dev) >= threshold * 0.6) {
                append("$time ${outlier.label} forecasts about ${fmt(abs(dev), variable)}$unit ")
                append(if (dev < 0) "less" else "more")
                append(" than ${others(othersCount)}.")
            } else {
                append("$time the models disagree by up to ${fmt(maxSpread, variable)}$unit.")
            }
            if (start > 0) append(" Until then they agree.")
        }
        return DivergenceUi("Where the models disagree", text, true)
    }

    private fun rainDivergence(points: List<ChartPoint>, horizon: Horizon): DivergenceUi {
        val window = if (horizon == Horizon.HOURS_48) "in the next 48 hours" else "in the next 14 days"
        // Si confrontano i totali dei modelli che coprono quasi tutto il periodo (Météo-France e ICON
        // finiscono prima): sommare periodi diversi falserebbe il confronto.
        val all = points.flatMap { it.values.keys }.distinct()
        val covering = all.filter { m -> points.count { it.values[m] != null } >= points.size * 0.8 }
        val totals = covering.associateWith { m -> points.sumOf { it.values[m] ?: 0.0 } }
        if (totals.size < 2) return DivergenceUi("Rain", "Not enough model data.", false)
        val lo = totals.values.min()
        val hi = totals.values.max()
        val excluded = all.size - covering.size
        val note = when (excluded) {
            0 -> ""
            1 -> " The other model does not reach that far."
            else -> " The other models do not reach that far."
        }
        val unit = Variable.RAIN.unit
        fun r(v: Double) = rainNumber(v)
        if (hi < Variable.RAIN.displayDelta(0.5)) return DivergenceUi("The models agree", "No model forecasts significant rain $window.$note", false)
        val med = Reliability.median(totals.values.toList())
        if (hi - lo < maxOf(Variable.RAIN.displayDelta(2.0), med * 0.5)) {
            return DivergenceUi("The models agree", "Between ${r(lo)} and ${r(hi)}$unit $window.$note", false)
        }
        if (totals.size == 2) {
            val (a, b) = totals.entries.sortedByDescending { it.value }
            return DivergenceUi(
                "Where the models disagree",
                "${a.key.label} forecasts ${r(a.value)}$unit $window, ${b.key.label} ${r(b.value)}$unit.$note",
                true,
            )
        }
        val (outlier, total) = totals.maxByOrNull { (m, t) -> abs(t - Reliability.median(totals.filterKeys { it != m }.values.toList())) }!!
        val rest = totals.filterKeys { it != outlier }.values
        val restText = if (r(rest.min()) == r(rest.max())) "${r(rest.min())}$unit"
        else "between ${r(rest.min())} and ${r(rest.max())}$unit"
        return DivergenceUi(
            "Where the models disagree",
            "${outlier.label} forecasts ${r(total)}$unit $window, the others $restText.$note",
            true,
        )
    }

    private fun others(n: Int) = when (n) {
        1 -> "the other one"
        2 -> "the other two"
        3 -> "the other three"
        else -> "the others"
    }

    private fun fmt(v: Double, variable: Variable): String =
        if (variable == Variable.RAIN) rainNumber(v) else v.roundToInt().toString()

    /** "From this evening", "From tomorrow afternoon", "From Saturday morning"; per il giornaliero "From Saturday 26". */
    fun whenPhrase(time: String, horizon: Horizon, today: LocalDate): String {
        val date = LocalDate.parse(time.take(10))
        val day = date.dayOfWeek.getDisplayName(TextStyle.FULL, AppLocale)
        if (horizon == Horizon.DAYS_14) {
            return when (date) {
                today -> "From today"
                today.plusDays(1) -> "From tomorrow"
                else -> "From $day ${date.dayOfMonth}"
            }
        }
        val hour = time.substring(11, 13).toInt()
        if (hour < 6) {
            // Le ore piccole appartengono alla notte che inizia il giorno prima: le 2 di sabato sono "Friday night".
            val night = date.minusDays(1)
            return when {
                night <= today -> "From tonight"
                night == today.plusDays(1) -> "From tomorrow night"
                else -> "From ${night.dayOfWeek.getDisplayName(TextStyle.FULL, AppLocale)} night"
            }
        }
        val part = when (hour) {
            in 6..11 -> "morning"
            in 12..17 -> "afternoon"
            else -> "evening"
        }
        return when (date) {
            today -> when (part) {
                "morning" -> "From this morning"
                "afternoon" -> "From this afternoon"
                else -> "From this evening"
            }
            today.plusDays(1) -> "From tomorrow $part"
            else -> "From $day $part"
        }
    }

    private fun dayName(date: LocalDate, today: LocalDate) = when (date) {
        today -> "today"
        today.plusDays(1) -> "tomorrow"
        else -> "${shortWeekday(date)} ${date.dayOfMonth}"
    }

    // ---- Tabella ----

    fun table(models: List<ModelForecast>, date: LocalDate): List<ModelRowUi> = models.map { m ->
        val i = m.dailyDate.indexOf(date.toString())
        val max = m.dailyTemperatureMax.getOrNull(i)
        val rain = m.dailyPrecipitationSum.getOrNull(i)
        ModelRowUi(
            model = m.model,
            max = max.deg(),
            rain = rain.rainText(),
        )
    }
}
