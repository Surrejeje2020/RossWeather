package com.rossweather.ui.models

import com.rossweather.ui.common.Italian
import com.rossweather.ui.common.oneDecimal
import com.rossweather.ui.common.shortWeekday
import com.rossweather.weather.Forecast
import com.rossweather.weather.ModelForecast
import com.rossweather.weather.Reliability
import com.rossweather.weather.WeatherModel
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

enum class Variable(val label: String, val unit: String) {
    TEMPERATURE("Temperatura", "°"),
    RAIN("Pioggia", " mm"),
    WIND("Vento", " km/h"),
}

enum class Horizon(val label: String) { HOURS_48("48 ore"), DAYS_14("14 giorni") }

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

    /** Oltre questa dispersione (per temperatura e vento) i modelli si considerano discordi. */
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
                horizon == Horizon.DAYS_14 && variable == Variable.TEMPERATURE -> "Temperatura massima"
                horizon == Horizon.DAYS_14 && variable == Variable.RAIN -> "Pioggia giornaliera"
                horizon == Horizon.DAYS_14 && variable == Variable.WIND -> "Vento massimo"
                variable == Variable.RAIN -> "Pioggia oraria"
                else -> variable.label
            },
            legend = "linea = mediana · fascia = min-max",
            points = points,
            xLabels = xLabels(points, horizon, now.toLocalDate()),
            yTicks = ticks(points, variable),
            unit = variable.unit,
            models = f.models.map { it.model },
        )
        val windowLabel = if (horizon == Horizon.HOURS_48) "prossime 48 ore" else "prossimi 14 giorni"
        val selectedDate = selectedIndex?.let { points.getOrNull(it) }?.time?.take(10)?.let(LocalDate::parse) ?: now.toLocalDate()
        return ModelsUi(
            subtitle = "$locationName · $windowLabel",
            chart = chart,
            divergence = divergence(points, variable, horizon, now.toLocalDate()),
            tableTitle = "Modello · ${dayName(selectedDate, now.toLocalDate())}",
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
                }
            }
            point(times[idx], if (i == 0) "Ora" else times[idx].substring(11, 16), values)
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
                }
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
                add(0 to "Ora")
                points.forEachIndexed { i, p ->
                    if (i < 3) return@forEachIndexed // evita di sovrapporsi a "Ora"
                    val hour = p.time.substring(11, 13)
                    if (hour == "00") add(i to "00")
                    if (hour == "12") add(i to "${shortWeekday(LocalDate.parse(p.time.take(10)))} 12")
                }
            }
            Horizon.DAYS_14 -> points.indices.filter { it % 3 == 0 }.map { i ->
                val d = LocalDate.parse(points[i].time)
                i to if (d == today) "Oggi" else "${shortWeekday(d)} ${d.dayOfMonth}"
            }
        }

    /** Circa 4 tacche "tonde" che contengono la fascia. La pioggia parte sempre da 0. */
    fun ticks(points: List<ChartPoint>, variable: Variable): List<Double> {
        val all = points.flatMap { listOfNotNull(it.min, it.max, it.median) }
        if (all.isEmpty()) return listOf(0.0, 1.0)
        var lo = all.min()
        var hi = all.max()
        if (variable != Variable.TEMPERATURE) lo = 0.0
        if (variable == Variable.RAIN) hi = maxOf(hi, 1.0)
        if (hi - lo < 2) { hi += 1; lo -= if (variable == Variable.TEMPERATURE) 1.0 else 0.0 }
        val raw = (hi - lo) / 3
        val step = listOf(0.5, 1.0, 2.0, 5.0, 10.0, 20.0, 50.0).first { it >= raw }
        val start = floor(lo / step) * step
        val end = ceil(hi / step) * step
        return generateSequence(start) { it + step }.takeWhile { it <= end + 1e-9 }.toList()
    }

    // ---- Dove i modelli divergono ----

    fun divergence(points: List<ChartPoint>, variable: Variable, horizon: Horizon, today: LocalDate): DivergenceUi =
        if (variable == Variable.RAIN) rainDivergence(points, horizon) else spreadDivergence(points, variable, horizon, today)

    private fun spreadDivergence(points: List<ChartPoint>, variable: Variable, horizon: Horizon, today: LocalDate): DivergenceUi {
        val threshold = THRESHOLD.getValue(variable)
        val unit = variable.unit
        val spreads = points.map { p -> if (p.values.values.count { it != null } >= 3 && p.max != null) p.max - p.min!! else null }
        val persist = if (horizon == Horizon.HOURS_48) 3 else 1
        val start = spreads.indices.firstOrNull { i ->
            (i until i + persist).all { j -> (spreads.getOrNull(j) ?: 0.0) > threshold }
        }
        val window = if (horizon == Horizon.HOURS_48) "nelle prossime 48 ore" else "nei prossimi 14 giorni"
        val maxSpread = spreads.filterNotNull().maxOrNull() ?: 0.0
        if (start == null) {
            return DivergenceUi(
                "I modelli sono concordi",
                "Differenze entro ${fmt(maxSpread, variable)}$unit $window.",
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
            "Dove i modelli divergono", "I modelli divergono $window.", true,
        )
        val othersCount = points[start].values.count { it.key != outlier && it.value != null }
        val time = whenPhrase(points[start].time, horizon, today)
        val text = buildString {
            if (abs(dev) >= threshold * 0.6) {
                append("$time ${outlier.label} prevede circa ${fmt(abs(dev), variable)}$unit ")
                append(if (dev < 0) "in meno" else "in più")
                append(" rispetto ${others(othersCount)}.")
            } else {
                append("$time i modelli divergono: fino a ${fmt(maxSpread, variable)}$unit di differenza.")
            }
            if (start > 0) append(" Fino ad allora sono concordi.")
        }
        return DivergenceUi("Dove i modelli divergono", text, true)
    }

    private fun rainDivergence(points: List<ChartPoint>, horizon: Horizon): DivergenceUi {
        val window = if (horizon == Horizon.HOURS_48) "nelle prossime 48 ore" else "nei prossimi 14 giorni"
        // Si confrontano i totali dei modelli che coprono quasi tutto il periodo (Météo-France e ICON
        // finiscono prima): sommare periodi diversi falserebbe il confronto.
        val all = points.flatMap { it.values.keys }.distinct()
        val covering = all.filter { m -> points.count { it.values[m] != null } >= points.size * 0.8 }
        val totals = covering.associateWith { m -> points.sumOf { it.values[m] ?: 0.0 } }
        if (totals.size < 2) return DivergenceUi("Pioggia", "Dati dei modelli insufficienti.", false)
        val lo = totals.values.min()
        val hi = totals.values.max()
        val excluded = all.size - covering.size
        val note = when (excluded) {
            0 -> ""
            1 -> " L'altro modello non arriva così lontano."
            else -> " Gli altri modelli non arrivano così lontano."
        }
        if (hi < 0.5) return DivergenceUi("I modelli sono concordi", "Nessun modello prevede pioggia significativa $window.$note", false)
        val med = Reliability.median(totals.values.toList())
        if (hi - lo < maxOf(2.0, med * 0.5)) {
            return DivergenceUi("I modelli sono concordi", "Tra ${lo.oneDecimal()} e ${hi.oneDecimal()} mm $window.$note", false)
        }
        if (totals.size == 2) {
            val (a, b) = totals.entries.sortedByDescending { it.value }
            return DivergenceUi(
                "Dove i modelli divergono",
                "${a.key.label} prevede ${a.value.oneDecimal()} mm $window, ${b.key.label} ${b.value.oneDecimal()} mm.$note",
                true,
            )
        }
        val (outlier, total) = totals.maxByOrNull { (m, t) -> abs(t - Reliability.median(totals.filterKeys { it != m }.values.toList())) }!!
        val rest = totals.filterKeys { it != outlier }.values
        val restText = if (rest.min().oneDecimal() == rest.max().oneDecimal()) "${rest.min().oneDecimal()} mm"
        else "tra ${rest.min().oneDecimal()} e ${rest.max().oneDecimal()} mm"
        return DivergenceUi(
            "Dove i modelli divergono",
            "${outlier.label} prevede ${total.oneDecimal()} mm $window, gli altri $restText.$note",
            true,
        )
    }

    private fun others(n: Int) = when (n) {
        1 -> "all'altro"
        2 -> "agli altri due"
        3 -> "agli altri tre"
        else -> "agli altri"
    }

    private fun fmt(v: Double, variable: Variable): String =
        if (variable == Variable.RAIN) v.oneDecimal() else v.roundToInt().toString()

    /** "Da stasera", "Da domani pomeriggio", "Da sabato mattina"; per il giornaliero "Da sabato 26". */
    fun whenPhrase(time: String, horizon: Horizon, today: LocalDate): String {
        val date = LocalDate.parse(time.take(10))
        val day = date.dayOfWeek.getDisplayName(TextStyle.FULL, Italian)
        if (horizon == Horizon.DAYS_14) {
            return when (date) {
                today -> "Da oggi"
                today.plusDays(1) -> "Da domani"
                else -> "Da $day ${date.dayOfMonth}"
            }
        }
        val hour = time.substring(11, 13).toInt()
        if (hour < 6) {
            // Le ore piccole appartengono alla notte che inizia il giorno prima: le 2 di sabato sono "venerdì notte".
            val night = date.minusDays(1)
            return when {
                night <= today -> "Da stanotte"
                night == today.plusDays(1) -> "Da domani notte"
                else -> "Da ${night.dayOfWeek.getDisplayName(TextStyle.FULL, Italian)} notte"
            }
        }
        val part = when (hour) {
            in 6..11 -> "mattina"
            in 12..17 -> "pomeriggio"
            else -> "sera"
        }
        return when (date) {
            today -> when (part) {
                "mattina" -> "Da stamattina"
                "pomeriggio" -> "Da questo pomeriggio"
                else -> "Da stasera"
            }
            today.plusDays(1) -> "Da domani $part"
            else -> "Da $day $part"
        }
    }

    private fun dayName(date: LocalDate, today: LocalDate) = when (date) {
        today -> "oggi"
        today.plusDays(1) -> "domani"
        else -> "${shortWeekday(date)} ${date.dayOfMonth}"
    }

    // ---- Tabella ----

    fun table(models: List<ModelForecast>, date: LocalDate): List<ModelRowUi> = models.map { m ->
        val i = m.dailyDate.indexOf(date.toString())
        val max = m.dailyTemperatureMax.getOrNull(i)
        val rain = m.dailyPrecipitationSum.getOrNull(i)
        ModelRowUi(
            model = m.model,
            max = max?.let { "${it.roundToInt()}°" } ?: "—",
            rain = rain?.let { "${it.oneDecimal()} mm" } ?: "—",
        )
    }
}
