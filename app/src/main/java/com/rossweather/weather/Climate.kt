package com.rossweather.weather

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.MonthDay

/**
 * Serie giornaliera (massima, minima in °C, pioggia in mm) a partire da [startDate], un valore per giorno.
 * Usata per l'archivio ERA5 (dal 1991 all'anno scorso) e per i giorni recenti (mese in corso).
 */
@Serializable
data class DailySeries(
    val latitude: Double,
    val longitude: Double,
    /** "1991-01-01" */
    val startDate: String,
    val tMax: List<Float?>,
    val tMin: List<Float?>,
    val rain: List<Float?>,
    val fetchedAtMillis: Long,
) {
    val start: LocalDate get() = LocalDate.parse(startDate)
    val size: Int get() = tMax.size
    val endDate: LocalDate get() = start.plusDays(size - 1L)

    fun date(i: Int): LocalDate = start.plusDays(i.toLong())
    fun indexOf(d: LocalDate): Int = (d.toEpochDay() - start.toEpochDay()).toInt()
}

/** Dati climatici di una località: archivio e giorni recenti (questi ultimi dalla chiamata delle previsioni con past_days). */
@Serializable
data class ClimateData(val archive: DailySeries, val recent: DailySeries? = null)

/** Normale di un giorno dell'anno (1991-2020, finestra di ±7 giorni). */
data class DayNormal(
    val maxMean: Double,
    val minMean: Double,
    /** 10° e 90° percentile della massima: sotto o sopra è "insolito". */
    val maxP10: Double,
    val maxP90: Double,
    val rainMeanPerDay: Double,
)

data class Records(val highest: Double, val highestYear: Int, val lowest: Double, val lowestYear: Int, val since: Int, val until: Int)

/** Logica pura sui dati climatici. */
object Climate {
    const val NORMAL_FROM = 1991
    const val NORMAL_TO = 2020
    const val WINDOW_DAYS = 7

    /** Il 29 febbraio conta come 28: troppo pochi anni per una normale a parte. */
    private fun key(d: LocalDate): MonthDay = MonthDay.from(d).let { if (it == MonthDay.of(2, 29)) MonthDay.of(2, 28) else it }

    fun normal(a: DailySeries, day: MonthDay): DayNormal? {
        val maxes = mutableListOf<Double>()
        val mins = mutableListOf<Double>()
        val rains = mutableListOf<Double>()
        for (year in NORMAL_FROM..NORMAL_TO) {
            val center = runCatching { day.atYear(year) }.getOrNull() ?: continue
            for (off in -WINDOW_DAYS..WINDOW_DAYS) {
                val i = a.indexOf(center.plusDays(off.toLong()))
                if (i !in 0 until a.size) continue
                a.tMax[i]?.let { maxes += it.toDouble() }
                a.tMin[i]?.let { mins += it.toDouble() }
                a.rain.getOrNull(i)?.let { rains += it.toDouble() }
            }
        }
        // Almeno 20 anni su 30 per parlare di normale.
        if (maxes.size < 20 * (2 * WINDOW_DAYS + 1) || mins.isEmpty()) return null
        val sorted = maxes.sorted()
        return DayNormal(
            maxMean = maxes.average(),
            minMean = mins.average(),
            maxP10 = percentile(sorted, 0.10),
            maxP90 = percentile(sorted, 0.90),
            rainMeanPerDay = if (rains.isEmpty()) 0.0 else rains.average(),
        )
    }

    fun normal(a: DailySeries, date: LocalDate): DayNormal? = normal(a, key(date))

    /** Record di quella data (stesso giorno e mese) negli anni dell'archivio. */
    fun records(a: DailySeries, date: LocalDate): Records? {
        val k = key(date)
        var hi: Pair<Double, Int>? = null
        var lo: Pair<Double, Int>? = null
        for (year in a.start.year..a.endDate.year) {
            val d = runCatching { k.atYear(year) }.getOrNull() ?: continue
            val i = a.indexOf(d)
            if (i !in 0 until a.size) continue
            a.tMax[i]?.toDouble()?.let { v -> if (hi == null || v > hi!!.first) hi = v to year }
            a.tMin[i]?.toDouble()?.let { v -> if (lo == null || v < lo!!.first) lo = v to year }
        }
        val h = hi ?: return null
        val l = lo ?: return null
        return Records(h.first, h.second, l.first, l.second, a.start.year, a.endDate.year)
    }

    fun percentile(sorted: List<Double>, p: Double): Double {
        if (sorted.size == 1) return sorted[0]
        val pos = p * (sorted.size - 1)
        val lo = pos.toInt()
        val hi = minOf(lo + 1, sorted.size - 1)
        return sorted[lo] + (sorted[hi] - sorted[lo]) * (pos - lo)
    }

    /** Media delle massime e pioggia totale dal giorno [fromDay] al giorno [toDay] del mese, per un anno dell'archivio. */
    fun period(s: DailySeries, year: Int, month: Int, fromDay: Int, toDay: Int): Pair<Double, Double>? {
        val maxes = mutableListOf<Double>()
        var rain = 0.0
        for (day in fromDay..toDay) {
            val d = runCatching { LocalDate.of(year, month, day) }.getOrNull() ?: continue
            val i = s.indexOf(d)
            if (i !in 0 until s.size) continue
            s.tMax[i]?.let { maxes += it.toDouble() }
            s.rain.getOrNull(i)?.let { rain += it }
        }
        if (maxes.size < (toDay - fromDay + 1) * 0.8) return null
        return maxes.average() to rain
    }
}
