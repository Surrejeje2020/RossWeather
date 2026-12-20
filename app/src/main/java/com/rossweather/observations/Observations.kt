package com.rossweather.observations

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sqrt

/** Stazione meteo di Arpa Piemonte (dall'elenco incluso nell'app). */
@Serializable
data class WeatherStation(
    val id: String,
    val name: String,
    val lat: Double,
    val lon: Double,
    val alt: Double? = null,
    /** Sensori presenti: terma, igro, pluv, velv, vels, velr, dirv. */
    val sensors: List<String>,
)

@Serializable
private data class WeatherStationList(val stations: List<WeatherStation>)

/** Grandezze lette, con il nome della cartella di Arpa (rischi_naturali/data/tr/<path>/<id>.geojson). */
enum class ObsParam(val path: String) {
    TEMPERATURE("terma"),
    HUMIDITY("igro"),
    /** Pioggia oraria (mm nell'ora); "pluv" sarebbe solo il campione di 10 minuti. */
    RAIN("pluv_hh"),
    /** Vento medio, m/s: "velv" (vettoriale) o, dove manca, "vels" (scalare). */
    WIND("velv"),
    WIND_SCALAR("vels"),
    GUST("velr"),
    DIRECTION("dirv"),
}

/** Una serie oraria di una stazione: orari in UTC come li dà Arpa ("2026-12-20T09:00"). */
@Serializable
data class ObsSeries(
    val stationId: String,
    val path: String,
    val fetchedAtMillis: Long,
    val times: List<String>,
    val values: List<Float?>,
) {
    fun instant(i: Int): Instant = LocalDateTime.parse(times[i]).toInstant(ZoneOffset.UTC)
    val latestIndex: Int? get() = values.indexOfLast { it != null }.takeIf { it >= 0 }
}

/** Una serie da scaricare: stazione e grandezza. */
data class ObsKey(val stationId: String, val param: ObsParam) {
    val id: String get() = "${param.path}/$stationId"
}

/** Stazioni scelte per una località: non sempre la più vicina ha tutti i sensori. */
data class StationPick(
    val temperature: WeatherStation?,
    val humidity: WeatherStation?,
    val rain: WeatherStation?,
    val wind: WeatherStation?,
) {
    val isEmpty: Boolean get() = temperature == null && rain == null && wind == null

    /** Serie da scaricare. */
    val keys: List<ObsKey>
        get() = buildList {
            temperature?.let { add(ObsKey(it.id, ObsParam.TEMPERATURE)) }
            humidity?.let { add(ObsKey(it.id, ObsParam.HUMIDITY)) }
            rain?.let { add(ObsKey(it.id, ObsParam.RAIN)) }
            wind?.let { w ->
                add(ObsKey(w.id, if ("velv" in w.sensors) ObsParam.WIND else ObsParam.WIND_SCALAR))
                if ("velr" in w.sensors) add(ObsKey(w.id, ObsParam.GUST))
                if ("dirv" in w.sensors) add(ObsKey(w.id, ObsParam.DIRECTION))
            }
        }
}

object Observations {
    /** Stazione utile entro questa distanza... */
    const val MAX_KM = 12.0
    /** ...e con una quota non troppo diversa: in Piemonte 10 km possono voler dire 1000 m di dislivello. */
    const val MAX_ALT_DIFF_M = 250.0
    /** Una misura più vecchia di così non si mostra come "adesso". */
    const val STALE_MS = 3 * 60 * 60 * 1000L

    fun parseStations(text: String, json: Json): List<WeatherStation> =
        json.decodeFromString(WeatherStationList.serializer(), text).stations

    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val kx = cos(Math.toRadians((lat1 + lat2) / 2)) * 111.32
        val dx = (lon2 - lon1) * kx
        val dy = (lat2 - lat1) * 110.57
        return sqrt(dx * dx + dy * dy)
    }

    fun pick(stations: List<WeatherStation>, lat: Double, lon: Double, elevation: Double?): StationPick {
        fun nearest(has: (WeatherStation) -> Boolean): WeatherStation? = stations
            .asSequence()
            .filter(has)
            .filter { s -> elevation == null || s.alt == null || abs(s.alt - elevation) <= MAX_ALT_DIFF_M }
            .map { it to distanceKm(lat, lon, it.lat, it.lon) }
            .filter { it.second <= MAX_KM }
            .minByOrNull { it.second }
            ?.first
        val temperature = nearest { "terma" in it.sensors }
        // L'umidità dalla stessa stazione della temperatura, se ce l'ha: sono misure che vanno insieme.
        val humidity = temperature?.takeIf { "igro" in it.sensors } ?: nearest { "igro" in it.sensors }
        val rain = nearest { "pluv" in it.sensors }
        val wind = nearest { "velv" in it.sensors || "vels" in it.sensors }
        return StationPick(temperature, humidity, rain, wind)
    }

    fun parse(o: JsonObject, path: String, fetchedAtMillis: Long): ObsSeries? {
        val p = o["properties"]?.jsonObject ?: return null
        val id = p["sensor"]?.jsonPrimitive?.contentOrNull ?: return null
        val series = p[path] as? JsonObject ?: return null
        val keys = series.keys.sorted()
        val values = keys.map { k ->
            val e = series[k] as? JsonObject
            if (e?.get("valid_type")?.jsonPrimitive?.contentOrNull == "MMM") null
            else e?.get("value")?.jsonPrimitive?.doubleOrNull?.toFloat()
        }
        return ObsSeries(id, path, fetchedAtMillis, keys, values)
    }

    /** Ultimo valore se non più vecchio di [STALE_MS]. */
    fun latest(s: ObsSeries?, nowMillis: Long): Pair<Instant, Double>? {
        val i = s?.latestIndex ?: return null
        val at = s.instant(i)
        if (nowMillis - at.toEpochMilli() > STALE_MS) return null
        return at to s.values[i]!!.toDouble()
    }

    /** Valori nell'intervallo (from, to]. */
    private fun window(s: ObsSeries, from: Instant, to: Instant): List<Double?> =
        s.times.indices.filter { s.instant(it) > from && s.instant(it) <= to }.map { s.values[it]?.toDouble() }

    /** Somma della pioggia oraria nell'intervallo; null se manca più di un'ora su cinque. */
    fun rainSum(s: ObsSeries?, from: Instant, to: Instant): Double? {
        if (s == null) return null
        val hours = ((to.epochSecond - from.epochSecond) / 3600).toInt()
        if (hours <= 0) return 0.0
        val v = window(s, from, to)
        if (v.count { it != null } < hours * 0.8) return null
        return v.filterNotNull().sum()
    }

    /** Minima e massima nell'intervallo (almeno un valore). */
    fun minMax(s: ObsSeries?, from: Instant, to: Instant): Pair<Double, Double>? {
        val v = s?.let { window(it, from, to).filterNotNull() }.orEmpty()
        if (v.isEmpty()) return null
        return v.min() to v.max()
    }

    /** "N", "NE"... da gradi (da dove soffia il vento). */
    fun compass(degrees: Double): String {
        val points = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        return points[(((degrees % 360) + 360) % 360 / 45.0 + 0.5).toInt() % 8]
    }
}
