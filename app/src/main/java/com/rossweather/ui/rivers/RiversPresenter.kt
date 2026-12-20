package com.rossweather.ui.rivers

import com.rossweather.rivers.RiverLevel
import com.rossweather.rivers.RiverReading
import com.rossweather.rivers.RiverStation
import com.rossweather.rivers.RiverTrend
import com.rossweather.rivers.Rivers
import com.rossweather.ui.common.AppLocale
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Una stazione nella scheda di Oggi e in testa alla sua scheda nella schermata Rivers. */
data class RiverRowUi(
    val stationId: String,
    /** "Po" */
    val river: String,
    /** "Torino Murazzi · 1 km" */
    val place: String,
    /** "0.34 m" o "—". */
    val level: String,
    /** null se non ci sono misure recenti. */
    val status: RiverLevel?,
    val trend: RiverTrend?,
    /** "Updated 10:00", "No data since 6 July" o "No data yet". */
    val updated: String,
    /** Ultime 24 ore, 0..1 sulla scala da 0 alla soglia più alta (o al massimo). */
    val spark: List<Float?>,
)

data class RiverChartUi(
    /** Valori in metri, uno all'ora. */
    val values: List<Float?>,
    val preAlert: Double?,
    val warning: Double?,
    val danger: Double?,
    val yTicks: List<Double>,
    /** (indice, "Mon 14") a mezzanotte, ora italiana. */
    val xLabels: List<Pair<Int, String>>,
)

data class RiverDetailUi(
    val row: RiverRowUi,
    val chart: RiverChartUi?,
    /** "Pre-alert 2.9 m", "Warning level 3.7 m", "Danger level 5.0 m"; vuoto se Arpa non le dà. */
    val thresholds: List<Pair<RiverLevel, String>>,
    /** Distanza dalla prima soglia ("2.56 m below the pre-alert level"). */
    val margin: String?,
)

/** Notifica da mandare (chiave per non ripeterla). */
data class RiverNotice(val key: String, val level: RiverLevel, val title: String, val text: String)

object RiversPresenter {
    val ZONE: ZoneId = ZoneId.of("Europe/Rome")
    private val hour = DateTimeFormatter.ofPattern("HH:mm", AppLocale)
    private val dayMonth = DateTimeFormatter.ofPattern("d MMMM", AppLocale)
    private val dayLabel = DateTimeFormatter.ofPattern("EEE d", AppLocale)

    fun meters(v: Double): String = String.format(AppLocale, "%.2f m", v)
    private fun metersShort(v: Double): String = String.format(AppLocale, "%.1f m", v)

    fun row(station: RiverStation, distanceKm: Double?, r: RiverReading?, nowMillis: Long): RiverRowUi {
        val place = listOfNotNull(station.place.takeIf { it.isNotBlank() }, distanceKm?.let { "${it.roundToInt().coerceAtLeast(1)} km" }).joinToString(" · ")
        val last = r?.latestIndex
        if (r == null || last == null) {
            return RiverRowUi(station.id, station.river, place, "—", null, null, "No data yet", emptyList())
        }
        val at = r.instant(last)
        if (Rivers.isStale(r, nowMillis)) {
            val local = at.atZone(ZONE)
            val sameDay = local.toLocalDate() == Instant.ofEpochMilli(nowMillis).atZone(ZONE).toLocalDate()
            val since = if (sameDay) local.format(hour) else local.format(dayMonth)
            return RiverRowUi(station.id, station.river, place, "—", null, null, "No data since $since", emptyList())
        }
        val v = r.values[last]!!.toDouble()
        val trend = Rivers.trend(r)
        val top = scaleTop(r)
        val spark = r.values.takeLast(24).map { it?.let { x -> (x / top).toFloat().coerceIn(0f, 1f) } }
        return RiverRowUi(
            stationId = station.id,
            river = station.river,
            place = place,
            level = meters(v),
            status = Rivers.level(v, r),
            trend = trend,
            updated = "Updated ${at.atZone(ZONE).format(hour)}",
            spark = spark,
        )
    }

    private fun scaleTop(r: RiverReading): Double =
        maxOf(listOfNotNull(r.danger, r.warning, r.preAlert).maxOrNull() ?: 0.0, r.values.filterNotNull().maxOrNull()?.toDouble() ?: 0.0, 0.5)

    fun detail(station: RiverStation, distanceKm: Double?, r: RiverReading?, nowMillis: Long): RiverDetailUi {
        val row = row(station, distanceKm, r, nowMillis)
        if (r == null) return RiverDetailUi(row, null, emptyList(), null)
        val thresholds = listOfNotNull(
            r.preAlert?.let { RiverLevel.PRE_ALERT to "${RiverLevel.PRE_ALERT.label} ${metersShort(it)}" },
            r.warning?.let { RiverLevel.WARNING to "${RiverLevel.WARNING.label} ${metersShort(it)}" },
            r.danger?.let { RiverLevel.DANGER to "${RiverLevel.DANGER.label} ${metersShort(it)}" },
        )
        val last = r.latestIndex
        val margin = if (last != null && row.status != null) {
            val v = r.values[last]!!.toDouble()
            val next = listOfNotNull(
                r.preAlert?.let { it to "pre-alert" },
                r.warning?.let { it to "warning" },
                r.danger?.let { it to "danger" },
            ).firstOrNull { v < it.first }
            when {
                next != null -> "${meters(next.first - v)} below the ${next.second} level"
                thresholds.isNotEmpty() -> "Above the danger level"
                else -> null
            }
        } else {
            null
        }
        return RiverDetailUi(row, chart(r), thresholds, margin)
    }

    fun chart(r: RiverReading): RiverChartUi? {
        if (r.values.count { it != null } < 2) return null
        val top = scaleTop(r)
        val step = listOf(0.5, 1.0, 2.0, 5.0, 10.0).first { top / it <= 6 }
        val ticks = (0..ceil(top / step).toInt()).map { it * step }
        val labels = r.times.indices.mapNotNull { i ->
            val local = r.instant(i).atZone(ZONE)
            if (local.hour == 0) i to local.format(dayLabel) else null
        }
        return RiverChartUi(r.values, r.preAlert, r.warning, r.danger, ticks, labels)
    }

    /**
     * Notifiche per le stazioni al livello scelto o oltre. Una per stazione, livello e giorno:
     * se il fiume sale alla soglia successiva arriva una notifica nuova.
     */
    fun notices(
        stations: List<RiverStation>,
        readings: Map<String, RiverReading>,
        minLevel: RiverLevel,
        nowMillis: Long,
    ): List<RiverNotice> {
        val today = Instant.ofEpochMilli(nowMillis).atZone(ZONE).toLocalDate()
        return stations.mapNotNull { s ->
            val r = readings[s.id] ?: return@mapNotNull null
            if (Rivers.isStale(r, nowMillis)) return@mapNotNull null
            val last = r.latestIndex ?: return@mapNotNull null
            val v = r.values[last]!!.toDouble()
            val level = Rivers.level(v, r)
            if (level == RiverLevel.NORMAL || level < minLevel) return@mapNotNull null
            val threshold = when (level) {
                RiverLevel.DANGER -> r.danger
                RiverLevel.WARNING -> r.warning
                else -> r.preAlert
            }
            val trend = Rivers.trend(r)
            val time = r.instant(last).atZone(ZONE).format(hour)
            val where = if (s.place.isBlank()) s.river else "${s.river} at ${s.place}"
            val trendText = when (trend) {
                RiverTrend.RISING -> " and rising"
                RiverTrend.FALLING -> " and falling"
                else -> ""
            }
            val next = when (level) {
                RiverLevel.PRE_ALERT -> r.warning?.let { " Warning level is ${metersShort(it)}." }
                RiverLevel.WARNING -> r.danger?.let { " Danger level is ${metersShort(it)}." }
                else -> null
            }.orEmpty()
            RiverNotice(
                key = "$today|${s.id}|${level.name}",
                level = level,
                title = "$where: ${level.label.lowercase()}",
                text = "Level ${meters(v)}$trendText at $time, above the ${level.label.lowercase()} of ${threshold?.let(::metersShort) ?: "—"}.$next Data: Arpa Piemonte.",
            )
        }
    }
}
