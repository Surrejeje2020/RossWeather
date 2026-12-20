package com.rossweather.rivers

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.math.cos
import kotlin.math.sqrt

/** Stazione idrometrica di Arpa Piemonte (dall'elenco incluso nell'app). */
@Serializable
data class RiverStation(val id: String, val river: String, val place: String, val lat: Double, val lon: Double)

@Serializable
private data class StationList(val stations: List<RiverStation>)

/**
 * Livelli di una stazione (metri sopra lo zero idrometrico), uno all'ora, con le soglie ufficiali.
 * [times] sono in UTC, come li dà Arpa ("2026-12-20T09:00").
 */
@Serializable
data class RiverReading(
    val stationId: String,
    val fetchedAtMillis: Long,
    val preAlert: Double?,
    val warning: Double?,
    val danger: Double?,
    val times: List<String>,
    val values: List<Float?>,
) {
    fun instant(i: Int): Instant = LocalDateTime.parse(times[i]).toInstant(ZoneOffset.UTC)

    /** Ultimo valore valido. */
    val latestIndex: Int? get() = values.indexOfLast { it != null }.takeIf { it >= 0 }
}

/** Livelli di Arpa: presoglia, soglia di guardia, soglia di pericolo. */
enum class RiverLevel(val label: String) {
    NORMAL("Normal"),
    PRE_ALERT("Pre-alert"),
    WARNING("Warning level"),
    DANGER("Danger level"),
}

enum class RiverTrend(val label: String) { RISING("Rising"), STEADY("Steady"), FALLING("Falling") }

object Rivers {
    /** Stazioni mostrate: entro questa distanza dalla località, al massimo [MAX]. */
    const val NEAR_KM = 15.0
    const val MAX = 3
    /** Oltre questo tempo dall'ultima misura la stazione si considera ferma. */
    const val STALE_MS = 6 * 60 * 60 * 1000L
    /** Il segnale oscilla di circa ±10 cm ora per ora: sotto questa variazione è stabile. */
    const val TREND_M = 0.10

    fun parseStations(text: String, json: kotlinx.serialization.json.Json): List<RiverStation> =
        json.decodeFromString(StationList.serializer(), text).stations

    /** La località è in Piemonte se cade in una zona di allerta piemontese ("Piem-L"...). */
    fun inPiedmont(zoneCode: String?): Boolean = zoneCode?.startsWith("Piem") == true

    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val kx = cos(Math.toRadians((lat1 + lat2) / 2)) * 111.32
        val dx = (lon2 - lon1) * kx
        val dy = (lat2 - lat1) * 110.57
        return sqrt(dx * dx + dy * dy)
    }

    /** Stazioni vicine, dalla più vicina; se nessuna è entro [NEAR_KM], la più vicina entro il doppio. */
    fun near(stations: List<RiverStation>, lat: Double, lon: Double): List<Pair<RiverStation, Double>> {
        val all = stations.map { it to distanceKm(lat, lon, it.lat, it.lon) }.sortedBy { it.second }
        val close = all.filter { it.second <= NEAR_KM }.take(MAX)
        return close.ifEmpty { all.take(1).filter { it.second <= 2 * NEAR_KM } }
    }

    fun level(value: Double, r: RiverReading): RiverLevel = when {
        r.danger != null && value >= r.danger -> RiverLevel.DANGER
        r.warning != null && value >= r.warning -> RiverLevel.WARNING
        r.preAlert != null && value >= r.preAlert -> RiverLevel.PRE_ALERT
        else -> RiverLevel.NORMAL
    }

    /** Media delle ultime 6 ore contro le 6 precedenti. */
    fun trend(r: RiverReading): RiverTrend? {
        val last = r.latestIndex ?: return null
        val end = r.instant(last)
        fun mean(fromH: Long, toH: Long): Double? {
            val v = r.values.indices.filter { i ->
                val t = r.instant(i)
                r.values[i] != null && t > end.minusSeconds(toH * 3600) && t <= end.minusSeconds(fromH * 3600)
            }.map { r.values[it]!!.toDouble() }
            return if (v.size >= 3) v.average() else null
        }
        val recent = mean(0, 6) ?: return null
        val before = mean(6, 12) ?: return null
        val d = recent - before
        return when {
            d >= TREND_M -> RiverTrend.RISING
            d <= -TREND_M -> RiverTrend.FALLING
            else -> RiverTrend.STEADY
        }
    }

    fun isStale(r: RiverReading, nowMillis: Long): Boolean {
        val last = r.latestIndex ?: return true
        return nowMillis - r.instant(last).toEpochMilli() > STALE_MS
    }

    /** GeoJSON di Arpa (rischi_naturali/data/tr/idro/<id>.geojson). */
    fun parse(o: JsonObject, fetchedAtMillis: Long): RiverReading? {
        val p = o["properties"]?.jsonObject ?: return null
        val id = p["sensor"]?.jsonPrimitive?.contentOrNull ?: return null
        val series = p["idro"] as? JsonObject ?: return null
        val keys = series.keys.sorted()
        val values = keys.map { k ->
            val e = series[k] as? JsonObject
            val bad = e?.get("valid_type")?.jsonPrimitive?.contentOrNull == "MMM" // dato mancante
            if (bad) null else e?.get("value")?.jsonPrimitive?.doubleOrNull?.toFloat()
        }
        fun threshold(name: String) = p[name]?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0 }
        return RiverReading(
            stationId = id,
            fetchedAtMillis = fetchedAtMillis,
            preAlert = threshold("pre-alarm_threshold"),
            warning = threshold("guard_threshold"),
            danger = threshold("danger_threshold"),
            times = keys,
            values = values,
        )
    }
}
